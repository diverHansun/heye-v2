-- 旧订单时间使用本地时区。重复执行不得延长付款期限。
UPDATE purchases SET payment_due_at = CAST(strftime('%s',created_at,'utc') AS INTEGER)*1000 + ?
WHERE state='PENDING' AND payment_due_at IS NULL;
