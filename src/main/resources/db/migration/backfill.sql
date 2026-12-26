CREATE INDEX IF NOT EXISTS ix_payment_due ON purchases(state,payment_due_at);

-- 只补待处理消息，保留已有消息的已读状态。
INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
SELECT seller_id,'ORDER:'||id||':'||state,
  CASE state WHEN 'PAID' THEN '订单已付款，请发货' ELSE '收到新订单' END,
  '订单 '||number||' · ¥'||printf('%.2f',total_cents/100.0),
  '/manage/orders#sale-'||id, created_at
FROM purchases WHERE state IN ('PAID','PENDING')
ON CONFLICT(event_key) DO NOTHING;

INSERT INTO notifications(recipient_id,event_key,title,detail,destination,created_at)
SELECT owner_id,'STOCK:'||id,'库存预警',name||' 仅剩 '||stock||' 件，请及时补货。',
       '/manage/items/'||id,datetime('now','localtime')
FROM products WHERE active=1 AND stock<=low_stock_limit
ON CONFLICT(event_key) DO NOTHING;
