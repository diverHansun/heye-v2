package cn.heye.service;

import cn.heye.dto.NotificationBadge;
import cn.heye.dto.NotificationEvent;
import cn.heye.dto.NotificationMessage;
import cn.heye.exception.BusinessException;
import cn.heye.model.Account;
import cn.heye.model.Product;
import cn.heye.model.Purchase;
import cn.heye.repository.NotificationRepository;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository notifications;

    static String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    static NotificationEvent order(Purchase o) {
        String title =
                switch (o.getState()) {
                    case PENDING -> "收到新订单";
                    case PAID -> "订单已付款，请发货";
                    case CANCELLED -> o.isTimedOut() ? "订单超时未付款，已取消并返还库存" : "订单已取消，库存已返还";
                    case DONE -> "买家已确认收货";
                    default -> throw new IllegalArgumentException("非买家操作");
                };
        return new NotificationEvent(
                o.getSeller().getId(),
                "ORDER:" + o.getId() + ":" + o.getState(),
                title,
                "订单 " + o.getNumber() + " · ¥" + BigDecimal.valueOf(o.getTotalCents(), 2),
                "/manage/orders#sale-" + o.getId());
    }

    static NotificationEvent stock(Product p, int remaining) {
        return new NotificationEvent(
                p.getOwner().getId(),
                "STOCK:" + p.getId(),
                "库存预警",
                p.getName() + " 仅剩 " + remaining + " 件，预警值 " + p.getLowStockLimit() + " 件。",
                "/manage/items/" + p.getId());
    }

    // 在发布者事务中同步入库。订单回滚时，站内提醒也随之回滚。
    @EventListener
    public void write(NotificationEvent event) {
        notifications.write(event, now());
    }

    public void clearStockAlert(long productId) {
        notifications.clearStockAlert(productId);
    }

    public NotificationBadge badge(Account user) {
        return notifications.badge(user.getId());
    }

    public List<NotificationMessage> messages(Account user, boolean unread, int limit) {
        return notifications.messages(user.getId(), unread, limit);
    }

    @Transactional
    public String read(Account user, long id) {
        String destination =
                notifications.destination(user.getId(), id).orElseThrow(BusinessException::missing);
        notifications.markRead(user.getId(), id);
        return destination;
    }

    @Transactional
    public void readAll(Account user) {
        notifications.readAll(user.getId());
    }
}
