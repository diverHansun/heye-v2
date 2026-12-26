package cn.heye.service;

import static cn.heye.exception.BusinessException.*;
import static cn.heye.model.Purchase.State.*;

import cn.heye.cache.ProductCatalogCache;
import cn.heye.config.PaymentConfig;
import cn.heye.dto.request.ShippingRequest;
import cn.heye.exception.BusinessException;
import cn.heye.exception.BusinessException.Reason;
import cn.heye.model.Account;
import cn.heye.model.OrderLine;
import cn.heye.model.Product;
import cn.heye.model.Purchase;
import cn.heye.repository.ProductRepository;
import cn.heye.repository.PurchaseRepository;
import cn.heye.session.ShoppingCart;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class OrderService {
    private final PurchaseRepository orders;
    private final ProductRepository products;
    private final ApplicationEventPublisher publisher;
    private final NotificationService inbox;
    private final PaymentConfig paymentWindow;

    public OrderService(
            PurchaseRepository orders,
            ProductRepository products,
            ApplicationEventPublisher publisher,
            NotificationService inbox,
            PaymentConfig paymentWindow) {
        this.paymentWindow = paymentWindow;
        this.inbox = inbox;
        this.orders = orders;
        this.products = products;
        this.publisher = publisher;
    }

    public int paymentMinutes() {
        return paymentWindow.minutes;
    }

    @Transactional
    public int place(Account buyer, List<ShoppingCart.Row> rows, ShippingRequest shipping) {
        shipping.validate();
        require(!rows.isEmpty(), Reason.CART, "购物车为空。");
        require(
                rows.stream().noneMatch(row -> row.ownedBy(buyer)),
                Reason.CART,
                "不能购买自己店铺的商品，请先移除。");
        Instant placedAt = Instant.now();
        String createdAt =
                placedAt.atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        Map<Long, Purchase> groups = new LinkedHashMap<>();
        for (var row : rows) {
            Product p = row.product();
            require(
                    row.count() > 0
                            && row.count() <= 99
                            && products.reserve(
                                            p.getId(),
                                            row.count(),
                                            p.getPriceCents(),
                                            buyer.getId())
                                    == 1,
                    Reason.CART,
                    p.getName() + " 的库存或价格已变化，请重新确认。");
            // 以条件扣减后的实时库存判断预警，不使用结算页的库存快照。
            var reserved = products.findById(p.getId()).orElseThrow(BusinessException::missing);
            if (reserved.isLow())
                publisher.publishEvent(NotificationService.stock(reserved, reserved.getStock()));
            Purchase order =
                    groups.computeIfAbsent(
                            p.getOwner().getId(),
                            ignored ->
                                    new Purchase(
                                            orderNumber(),
                                            buyer,
                                            p.getOwner(),
                                            createdAt,
                                            placedAt.toEpochMilli() + paymentWindow.millis,
                                            shipping.recipient().strip(),
                                            shipping.phone(),
                                            shipping.address().strip()));
            order.addLine(p, row.count());
        }
        orders.saveAll(groups.values());
        groups.values().forEach(o -> publisher.publishEvent(NotificationService.order(o)));
        publisher.publishEvent(new ProductCatalogCache.Changed());
        return groups.size();
    }

    private static String orderNumber() {
        return "HY"
                + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 14)
                        .toUpperCase(Locale.ROOT);
    }

    public List<Purchase> own(Account me) {
        return orders.findByBuyerIdOrderByIdDesc(me.getId());
    }

    public List<Purchase> sales(Account me) {
        return me.isAdmin()
                ? orders.findAllByOrderByIdDesc()
                : orders.findBySellerIdOrderByIdDesc(me.getId());
    }

    public List<Purchase> sales(Account me, String state, boolean today) {
        String date = java.time.LocalDate.now().toString();
        return sales(me).stream()
                .filter(o -> !today || o.getCreatedAt().startsWith(date))
                .filter(o -> state.isEmpty() || state.equals(o.getState().name()))
                .toList();
    }

    // 仅在待付款状态下调用。取消、回补库存、预警和站内信在同一个事务提交。
    private void cancelPending(Purchase o, boolean timedOut) {
        o.cancel(timedOut);
        for (OrderLine line : o.getLines()) {
            line.getProduct().restoreStock(line.getQuantity());
            if (!line.getProduct().isLow()) inbox.clearStockAlert(line.getProduct().getId());
        }
        publisher.publishEvent(NotificationService.order(o));
        publisher.publishEvent(new ProductCatalogCache.Changed());
    }

    // 启动时补处理停机期间过期的订单。定时任务和买家操作共享版本、事务约束。
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(initialDelay = 15_000, fixedDelay = 15_000)
    @Transactional
    public void expireUnpaid() {
        for (Purchase order :
                orders.findByStateAndPaymentDueAtLessThanEqual(
                        PENDING, System.currentTimeMillis())) {
            cancelPending(order, true);
        }
    }

    @Transactional
    public boolean customerAction(Account me, long id, String action) {
        var o = orders.findById(id).orElseThrow(BusinessException::missing);
        if (!me.getId().equals(o.getBuyer().getId())) throw forbidden();
        if (o.isTimedOut()) return false;
        if (o.overdue(System.currentTimeMillis())) {
            // 过期后点击付款也要立即释放库存，返回结果而非抛异常回滚本次取消。
            cancelPending(o, true);
            return false;
        }
        if (o.getState() == PENDING && "cancel".equals(action)) {
            cancelPending(o, false);
            return true;
        }
        require(!me.getId().equals(o.getSeller().getId()), Reason.ORDER, "不能购买自己店铺的商品。");
        if (o.getState() == PENDING && "pay".equals(action)) {
            o.pay();
        } else if (o.getState() == SHIPPED && "receive".equals(action)) {
            o.receive();
        } else throw new BusinessException(Reason.ORDER, "订单状态已变化，请刷新后重试。");
        publisher.publishEvent(NotificationService.order(o));
        return true;
    }

    @Transactional
    public void ship(Account me, long id, String tracking) {
        var o = orders.findById(id).orElseThrow(BusinessException::missing);
        if (!me.canManage(o.getSeller())) throw forbidden();
        require(!o.getBuyer().getId().equals(o.getSeller().getId()), Reason.SHIPMENT, "不能为自购订单发货。");
        require(o.getState() == PAID, Reason.SHIPMENT, "只有待发货订单可以发货。");
        require(tracking.matches("[0-9A-Za-z-]{6,32}"), Reason.SHIPMENT, "请填写 6 至 32 位物流单号。");
        o.ship(tracking);
    }
}
