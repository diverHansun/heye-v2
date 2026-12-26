-- 在 DB Browser for SQLite 的“执行 SQL”页按段选中运行。所有查询均为只读。
-- 01. 全新演示库有 6 个账号、9 个商品批次、70 条生产事件，订单和收藏均为空。
SELECT '账号' AS 项目, count(*) AS 数量 FROM accounts
UNION ALL SELECT '商品批次',count(*) FROM products
UNION ALL SELECT '溯源事件',count(*) FROM trace_events
UNION ALL SELECT '订单',count(*) FROM purchases
UNION ALL SELECT '收藏',count(*) FROM favorites;

-- 02. 按包装溯源码关联商品、农户和生产档案。
SELECT p.code AS 溯源码, p.name AS 商品, p.origin AS 产地, a.nickname AS 农户,
       e.event_date AS 日期, e.stage AS 环节, e.detail AS 记录, u.nickname AS 记录方
FROM products p
JOIN accounts a ON a.id=p.owner_id
JOIN trace_events e ON e.product_id=p.id
JOIN accounts u ON u.id=e.author_id
WHERE p.code='HY202602'
ORDER BY e.event_date, e.id;

-- 比较各批次的起止日期和环节数。一个批次对应一个溯源码。
SELECT p.code AS 批次码, p.name AS 农产品, min(e.event_date) AS 首次记录,
       max(e.event_date) AS 最后记录, count(e.id) AS 记录数
FROM products p LEFT JOIN trace_events e ON e.product_id=p.id
GROUP BY p.id ORDER BY p.id;

-- 03. 一位消费者在不同农户下的订单。成交单价取下单时的快照。
SELECT b.username AS 消费者, o.number AS 订单号, a.nickname AS 发货方, p.name AS 商品,
       p.code AS 商品批次, l.quantity AS 数量, l.unit_cents/100.0 AS 单价,
       l.quantity*l.unit_cents/100.0 AS 小计, o.state AS 状态, o.tracking AS 物流单号
FROM purchases o
JOIN accounts b ON b.id=o.buyer_id
JOIN accounts a ON a.id=o.seller_id
JOIN order_lines l ON l.purchase_id=o.id
JOIN products p ON p.id=l.product_id
ORDER BY o.id DESC,l.id;

-- 04. 仅统计买家已确认收货的订单。没有成交的农户也会显示。
SELECT a.nickname AS 农户,count(o.id) AS 完成订单数,
       coalesce(sum(o.total_cents),0)/100.0 AS 完成交易额
FROM accounts a LEFT JOIN purchases o ON a.id=o.seller_id AND o.state='DONE'
WHERE a.role='FARMER'
GROUP BY a.id,a.nickname ORDER BY 完成交易额 DESC;

-- 05. 核对订单金额和外键，正常均返回零行。
SELECT o.number FROM purchases o LEFT JOIN order_lines l ON o.id=l.purchase_id
GROUP BY o.id HAVING o.total_cents<>coalesce(sum(l.quantity*l.unit_cents),0);
PRAGMA foreign_key_check;

-- 06. 各农户今日下单笔数、今日订单实付与所有日期待发货笔数。
SELECT a.nickname AS 农户,
 count(CASE WHEN substr(o.created_at,1,10)=date('now','localtime') THEN 1 END) AS 今日订单,
 sum(CASE WHEN substr(o.created_at,1,10)=date('now','localtime') AND o.state IN ('PAID','SHIPPED','DONE')
     THEN o.total_cents ELSE 0 END)/100.0 AS 今日订单实付,
 count(CASE WHEN o.state='PAID' THEN 1 END) AS 待发货
FROM accounts a LEFT JOIN purchases o ON a.id=o.seller_id WHERE a.role='FARMER' GROUP BY a.id;

-- 07. 与商品公开评分一致，隐藏的评价不参与计算。
SELECT p.name AS 商品, count(r.id) AS 公开评价数, round(avg(r.rating),1) AS 平均评分
FROM products p LEFT JOIN order_lines l ON p.id=l.product_id
LEFT JOIN reviews r ON l.id=r.line_id AND r.hidden=0 GROUP BY p.id;

-- 08. 未读消息和预警批次。
SELECT a.nickname AS 农户, count(n.id) AS 未读 FROM accounts a
LEFT JOIN notifications n ON n.recipient_id=a.id AND n.seen=0 WHERE a.role='FARMER' GROUP BY a.id;
SELECT name,stock,low_stock_limit FROM products WHERE active=1 AND stock<=low_stock_limit;
