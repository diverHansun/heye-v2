-- SQLite 建表脚本。金额全部以分存储。一条商品记录对应一个不可复用的生产批次。
CREATE TABLE IF NOT EXISTS accounts (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 username TEXT NOT NULL UNIQUE,
 password_hash TEXT NOT NULL,
 nickname TEXT NOT NULL,
 role TEXT NOT NULL CHECK(role IN ('BUYER','FARMER','ADMIN')),
 intro TEXT NOT NULL DEFAULT '',
 enabled INTEGER NOT NULL DEFAULT 1 CHECK(enabled IN (0,1))
);
CREATE TABLE IF NOT EXISTS products (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 owner_id INTEGER NOT NULL REFERENCES accounts(id),
 name TEXT NOT NULL, origin TEXT NOT NULL, category TEXT NOT NULL,
 picture TEXT NOT NULL, spec TEXT NOT NULL, description TEXT NOT NULL,
 price_cents INTEGER NOT NULL CHECK(price_cents > 0),
 stock INTEGER NOT NULL CHECK(stock >= 0),
 code TEXT NOT NULL UNIQUE, active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0,1)),
 low_stock_limit INTEGER NOT NULL DEFAULT 10 CHECK(low_stock_limit BETWEEN 0 AND 999999),
 version INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS trace_events (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 product_id INTEGER NOT NULL REFERENCES products(id),
 event_date TEXT NOT NULL, stage TEXT NOT NULL, detail TEXT NOT NULL,
 author_id INTEGER NOT NULL REFERENCES accounts(id)
);
CREATE TABLE IF NOT EXISTS purchases (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 number TEXT NOT NULL UNIQUE,
 buyer_id INTEGER NOT NULL REFERENCES accounts(id),
 seller_id INTEGER NOT NULL REFERENCES accounts(id),
 created_at TEXT NOT NULL, recipient TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL,
 total_cents INTEGER NOT NULL CHECK(total_cents > 0),
 state TEXT NOT NULL CHECK(state IN ('PENDING','PAID','SHIPPED','DONE','CANCELLED')),
 tracking TEXT,
 payment_due_at INTEGER,
 timed_out INTEGER NOT NULL DEFAULT 0 CHECK(timed_out IN (0,1)),
 version INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS order_lines (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 purchase_id INTEGER NOT NULL REFERENCES purchases(id),
 product_id INTEGER NOT NULL REFERENCES products(id),
 quantity INTEGER NOT NULL CHECK(quantity BETWEEN 1 AND 99),
 unit_cents INTEGER NOT NULL CHECK(unit_cents > 0),
 UNIQUE(purchase_id, product_id)
);
CREATE TABLE IF NOT EXISTS favorites (
 id INTEGER PRIMARY KEY AUTOINCREMENT, buyer_id INTEGER NOT NULL REFERENCES accounts(id),
 product_id INTEGER NOT NULL REFERENCES products(id), UNIQUE(buyer_id,product_id)
);
CREATE INDEX IF NOT EXISTS ix_events_product ON trace_events(product_id,event_date);
CREATE INDEX IF NOT EXISTS ix_products_owner ON products(owner_id);
CREATE INDEX IF NOT EXISTS ix_orders_buyer ON purchases(buyer_id,id);
CREATE INDEX IF NOT EXISTS ix_orders_seller ON purchases(seller_id,id);
CREATE TABLE IF NOT EXISTS reviews (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 line_id INTEGER NOT NULL UNIQUE REFERENCES order_lines(id),
 rating INTEGER NOT NULL CHECK(rating BETWEEN 1 AND 5),
 content TEXT NOT NULL CHECK(length(content) BETWEEN 1 AND 500),
 created_at TEXT NOT NULL, hidden INTEGER NOT NULL DEFAULT 0 CHECK(hidden IN (0,1))
);
CREATE TABLE IF NOT EXISTS notifications (
 id INTEGER PRIMARY KEY AUTOINCREMENT,
 recipient_id INTEGER NOT NULL REFERENCES accounts(id),
 event_key TEXT NOT NULL UNIQUE, title TEXT NOT NULL, detail TEXT NOT NULL,
 destination TEXT NOT NULL, created_at TEXT NOT NULL, seen INTEGER NOT NULL DEFAULT 0 CHECK(seen IN (0,1))
);
CREATE INDEX IF NOT EXISTS ix_inbox ON notifications(recipient_id,seen,id);
CREATE INDEX IF NOT EXISTS ix_line_product ON order_lines(product_id);
