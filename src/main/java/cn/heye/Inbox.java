package cn.heye;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static cn.heye.Problem.*;

@Service
public class Inbox {
    private final JdbcTemplate db;

    public record Event(long recipient, String key, String title, String detail, String destination) {}
    public record Message(long id, String title, String detail, String time, boolean seen) {}
    public record Badge(long count, long latest, String title) {}
    static String now() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")); }

    public Inbox(JdbcTemplate db) { this.db = db; }

    static Event order(Purchase o) {
        String title = switch (o.state) {
            case PENDING -> "收到新订单";
            case PAID -> "订单已付款，请发货";
            case CANCELLED -> o.timedOut ? "订单超时未付款，已取消并返还库存" : "订单已取消，库存已返还";
            case DONE -> "买家已确认收货";
            default -> throw new IllegalArgumentException("非买家操作");
        };
        return new Event(o.seller.id,"ORDER:" + o.id + ":" + o.state,title,
            "订单 " + o.number + " · ¥" + BigDecimal.valueOf(o.totalCents,2),"/manage/orders#sale-" + o.id);
    }

    static Event stock(Product p, int remaining) {
        return new Event(p.owner.id,"STOCK:" + p.id,"库存预警",
            p.name + " 仅剩 " + remaining + " 件，预警值 " + p.lowStockLimit + " 件。","/manage/items/" + p.id);
    }

    // 在发布者事务中同步入库。订单回滚时，站内提醒也随之回滚。
    @EventListener
    public void write(Event event) {
        db.update("""
            INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
            VALUES (?,?,?,?,?,?) ON CONFLICT(event_key) DO NOTHING
            """,event.recipient,event.key,event.title,event.detail,event.destination,now());
    }

    // 库存恢复时释放去重键，保留旧消息，下一次跌破阈值可以再次提醒。
    public void clearStockAlert(long productId) {
        db.update("UPDATE notifications SET event_key='PAST:'||id,seen=1 WHERE event_key=?","STOCK:"+productId);
    }

    public Badge badge(Account user) {
        return db.queryForObject("""
            SELECT count(*) AS n, coalesce(max(id),0) AS newest, coalesce(title,'') AS title
            FROM notifications WHERE recipient_id=? AND seen=0
            """,(r,i)->new Badge(r.getLong("n"),r.getLong("newest"),r.getString("title")),user.id);
    }

    public List<Message> messages(Account user, boolean unread, int limit) {
        return db.query("""
            SELECT id,title,detail,created_at,seen FROM notifications
            WHERE recipient_id=? AND (seen=0 OR ?=0) ORDER BY id DESC LIMIT ?
            """,(r,i)->new Message(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)),
            user.id,unread?1:0,limit);
    }

    @Transactional
    public String read(Account user, long id) {
        var paths = db.queryForList("SELECT destination FROM notifications WHERE recipient_id=? AND id=?",String.class,user.id,id);
        if (paths.isEmpty()) throw missing();
        db.update("UPDATE notifications SET seen=1 WHERE recipient_id=? AND id=?",user.id,id);
        return paths.get(0);
    }

    @Transactional
    public void readAll(Account user) {
        db.update("UPDATE notifications SET seen=1 WHERE recipient_id=? AND seen=0",user.id);
    }
}
