package cn.heye;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** SQLite 的 CREATE TABLE IF NOT EXISTS 不会给旧表增加列，按实际表结构增量升级。 */
@Component
class DatabaseUpgrade implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PaymentWindow paymentWindow;
    DatabaseUpgrade(JdbcTemplate db, PaymentWindow paymentWindow) {
        this.db = db;
        this.paymentWindow = paymentWindow;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (missingColumn("accounts","enabled"))
            db.execute("ALTER TABLE accounts ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1 CHECK(enabled IN (0,1))");
        if (missingColumn("products","low_stock_limit"))
            db.execute("ALTER TABLE products ADD COLUMN low_stock_limit INTEGER NOT NULL DEFAULT 10 CHECK(low_stock_limit BETWEEN 0 AND 999999)");
        if (missingColumn("products","version"))
            db.execute("ALTER TABLE products ADD COLUMN version INTEGER NOT NULL DEFAULT 0");
        if (missingColumn("purchases","version"))
            db.execute("ALTER TABLE purchases ADD COLUMN version INTEGER NOT NULL DEFAULT 0");
        if (missingColumn("purchases","payment_due_at"))
            db.execute("ALTER TABLE purchases ADD COLUMN payment_due_at INTEGER");
        if (missingColumn("purchases","timed_out"))
            db.execute("ALTER TABLE purchases ADD COLUMN timed_out INTEGER NOT NULL DEFAULT 0 CHECK(timed_out IN (0,1))");

        // 旧订单的 created_at 为本地时间。仅补齐尚无截止时间的待付款订单，重启不延长时限。
        db.update("""
            UPDATE purchases SET payment_due_at = CAST(strftime('%s',created_at,'utc') AS INTEGER)*1000 + ?
            WHERE state='PENDING' AND payment_due_at IS NULL
            """, paymentWindow.millis);
        db.execute("CREATE INDEX IF NOT EXISTS ix_payment_due ON purchases(state,payment_due_at)");

        // 旧库只补尚需处理的订单。事件键和实时消息共用，重复启动不会重置已读状态。
        db.update("""
            INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
            SELECT seller_id,'ORDER:'||id||':'||state,
              CASE state WHEN 'PAID' THEN '订单已付款，请发货' ELSE '收到新订单' END,
              '订单 '||number||' · ¥'||printf('%.2f',total_cents/100.0),
              '/manage/orders#sale-'||id, created_at
            FROM purchases WHERE state IN ('PAID','PENDING')
            ON CONFLICT(event_key) DO NOTHING
            """);
        db.update("""
            INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
            SELECT owner_id,'STOCK:'||id,'库存预警',name||' 仅剩 '||stock||' 件，请及时补货。',
                   '/manage/items/'||id,datetime('now','localtime')
            FROM products WHERE active=1 AND stock<=low_stock_limit
            ON CONFLICT(event_key) DO NOTHING
            """);
    }

    private boolean missingColumn(String table, String column) {
        return db.queryForObject("SELECT count(*) FROM pragma_table_info(?) WHERE name=?",
            Integer.class,table,column)==0;
    }
}
