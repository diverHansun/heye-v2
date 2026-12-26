package cn.heye;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.heye.Problem.*;
import static cn.heye.Purchase.State.*;

@Service
public class TradeService {
    private final Purchases orders;
    private final Products products;
    private final ApplicationEventPublisher publisher;
    private final Inbox inbox;
    private final PaymentWindow paymentWindow;

    public TradeService(Purchases orders, Products products, ApplicationEventPublisher publisher, Inbox inbox,
                        PaymentWindow paymentWindow) {
        this.paymentWindow = paymentWindow;
        this.inbox = inbox;
        this.orders = orders;
        this.products = products;
        this.publisher = publisher;
    }

    public int paymentMinutes() { return paymentWindow.minutes; }

    public record Shipping(String recipient, String phone, String address) {
        public void validate() {
            require(recipient!=null && !recipient.isBlank() && recipient.length()<=30 &&
                phone!=null && phone.matches("1[3-9][0-9]{9}") &&
                address!=null && address.strip().length()>=5 && address.length()<=160,
                "/checkout","请填写收件人、11 位手机号和至少 5 个字的地址。");
        }
    }

    @Transactional
    public int place(Account buyer, List<Basket.Row> rows, Shipping shipping) {
        shipping.validate();
        require(!rows.isEmpty(),"/cart","购物车为空。");
        require(rows.stream().noneMatch(row -> row.ownedBy(buyer)), "/cart", "不能购买自己店铺的商品，请先移除。");
        Instant placedAt = Instant.now();
        String createdAt = placedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        Map<Long,Purchase> groups = new LinkedHashMap<>();
        for (var row : rows) {
            Product p = row.product();
            require(row.count()>0 && row.count()<=99 && products.reserve(p.id,row.count(),p.priceCents,buyer.id)==1,
                "/cart",p.name + " 的库存或价格已变化，请重新确认。");
            // 以条件扣减后的实时库存判断预警，不使用结算页的库存快照。
            var reserved = products.findById(p.id).orElseThrow(Problem::missing);
            if (reserved.isLow()) publisher.publishEvent(Inbox.stock(reserved,reserved.stock));
            Purchase order = groups.computeIfAbsent(p.owner.id, ignored -> {
                Purchase o = new Purchase();
                o.number = "HY" + UUID.randomUUID().toString().replace("-","").substring(0,14).toUpperCase(Locale.ROOT);
                o.createdAt = createdAt;
                o.paymentDueAt = placedAt.toEpochMilli() + paymentWindow.millis;
                o.buyer = buyer;
                o.seller = p.owner;
                o.state = PENDING;
                o.recipient = shipping.recipient.strip();
                o.address = shipping.address.strip();
                o.phone = shipping.phone;
                return o;
            });
            var line = new OrderLine();
            line.product = p;
            line.purchase = order;
            line.unitCents = p.priceCents;
            line.quantity = row.count();
            order.lines.add(line);
            order.totalCents += (long) line.unitCents * line.quantity;
        }
        orders.saveAll(groups.values());
        groups.values().forEach(o -> publisher.publishEvent(Inbox.order(o)));
        publisher.publishEvent(new MarketCache.Changed());
        return groups.size();
    }

    public List<Purchase> own(Account me) { return orders.findByBuyerIdOrderByIdDesc(me.id); }
    public List<Purchase> sales(Account me) {
        return me.isAdmin() ? orders.findAllByOrderByIdDesc() : orders.findBySellerIdOrderByIdDesc(me.id);
    }

    // 仅在待付款状态下调用。取消、回补库存、预警和站内信在同一个事务提交。
    private void cancelPending(Purchase o, boolean timedOut) {
        o.state = CANCELLED;
        o.timedOut = timedOut;
        for (OrderLine line : o.lines) {
            line.product.stock += line.quantity;
            if (!line.product.isLow()) inbox.clearStockAlert(line.product.id);
        }
        publisher.publishEvent(Inbox.order(o));
        publisher.publishEvent(new MarketCache.Changed());
    }

    // 启动时补处理停机期间过期的订单。定时任务和买家操作共享版本、事务约束。
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(initialDelay = 15_000, fixedDelay = 15_000)
    @Transactional
    public void expireUnpaid() {
        for (Purchase order : orders.findByStateAndPaymentDueAtLessThanEqual(PENDING, System.currentTimeMillis())) {
            cancelPending(order, true);
        }
    }

    @Transactional
    public boolean customerAction(Account me, long id, String action) {
        var o = orders.findById(id).orElseThrow(Problem::missing);
        if (!me.id.equals(o.buyer.id)) throw forbidden();
        if (o.timedOut) return false;
        if (o.overdue(System.currentTimeMillis())) {
            // 过期后点击付款也要立即释放库存，返回结果而非抛异常回滚本次取消。
            cancelPending(o,true);
            return false;
        }
        if (o.state == PENDING && "cancel".equals(action)) {
            cancelPending(o,false);
            return true;
        }
        require(!me.id.equals(o.seller.id),"/orders","不能购买自己店铺的商品。");
        if (o.state == PENDING && "pay".equals(action)) {
            o.state = PAID;
        } else if (o.state == SHIPPED && "receive".equals(action)) {
            o.state = DONE;
        } else throw new Problem("/orders","订单状态已变化，请刷新后重试。");
        publisher.publishEvent(Inbox.order(o));
        return true;
    }

    @Transactional
    public void ship(Account me, long id, String tracking) {
        var o = orders.findById(id).orElseThrow(Problem::missing);
        if (!me.canManage(o.seller)) throw forbidden();
        require(!o.buyer.id.equals(o.seller.id),"/manage/orders","不能为自购订单发货。");
        require(o.state==PAID,"/manage/orders","只有待发货订单可以发货。");
        require(tracking.matches("[0-9A-Za-z-]{6,32}"),"/manage/orders","请填写 6 至 32 位物流单号。");
        o.tracking = tracking;
        o.state = SHIPPED;
    }
}
