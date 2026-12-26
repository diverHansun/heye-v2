package cn.heye.repository;

import cn.heye.dto.NotificationBadge;
import cn.heye.dto.NotificationEvent;
import cn.heye.dto.NotificationMessage;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class NotificationRepository {
    private final JdbcTemplate db;

    public NotificationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public void write(NotificationEvent event, String timestamp) {
        db.update(
                """
                INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
                VALUES (?,?,?,?,?,?) ON CONFLICT(event_key) DO NOTHING
                """,
                event.recipient(),
                event.key(),
                event.title(),
                event.detail(),
                event.destination(),
                timestamp);
    }

    // 库存恢复时释放去重键，保留旧消息，下一次跌破阈值可以再次提醒。
    public void clearStockAlert(long productId) {
        db.update(
                "UPDATE notifications SET event_key='PAST:'||id,seen=1 WHERE event_key=?",
                "STOCK:" + productId);
    }

    public NotificationBadge badge(long recipientId) {
        return db.queryForObject(
                """
                SELECT count(*) AS n, coalesce(max(id),0) AS newest, coalesce(title,'') AS title
                FROM notifications WHERE recipient_id=? AND seen=0
                """,
                (r, i) ->
                        new NotificationBadge(
                                r.getLong("n"), r.getLong("newest"), r.getString("title")),
                recipientId);
    }

    public List<NotificationMessage> messages(long recipientId, boolean unread, int limit) {
        return db.query(
                """
                SELECT id,title,detail,created_at,seen FROM notifications
                WHERE recipient_id=? AND (seen=0 OR ?=0) ORDER BY id DESC LIMIT ?
                """,
                (r, i) ->
                        new NotificationMessage(
                                r.getLong(1),
                                r.getString(2),
                                r.getString(3),
                                r.getString(4),
                                r.getBoolean(5)),
                recipientId,
                unread ? 1 : 0,
                limit);
    }

    public Optional<String> destination(long recipientId, long id) {
        var paths =
                db.queryForList(
                        "SELECT destination FROM notifications WHERE recipient_id=? AND id=?",
                        String.class,
                        recipientId,
                        id);
        return paths.stream().findFirst();
    }

    public void markRead(long recipientId, long id) {
        db.update("UPDATE notifications SET seen=1 WHERE recipient_id=? AND id=?", recipientId, id);
    }

    public void readAll(long recipientId) {
        db.update("UPDATE notifications SET seen=1 WHERE recipient_id=? AND seen=0", recipientId);
    }
}
