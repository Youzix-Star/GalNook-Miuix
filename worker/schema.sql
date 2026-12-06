-- GalNook 云端同步 schema (Cloudflare D1 / SQLite 方言)
-- 只存用户自己的数据（记录 / 评论 / 路线），作品元数据仍来自 NextMoe，不复制第三方库。

CREATE TABLE IF NOT EXISTS users (
  id           TEXT PRIMARY KEY,              -- 客户端首次启动生成的 UUID
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS records (
  user_id      TEXT NOT NULL,
  work_id      TEXT NOT NULL,                 -- NextMoe 作品 id 或 'vndb:v17'
  state        TEXT NOT NULL DEFAULT 'none',  -- none|wish|playing|played|dropped
  favorite     INTEGER NOT NULL DEFAULT 0,
  score        REAL,
  updated_at   INTEGER NOT NULL,
  deleted      INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, work_id),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS reviews (
  id           TEXT PRIMARY KEY,              -- 客户端生成 UUID，保证离线可写
  user_id      TEXT NOT NULL,
  work_id      TEXT NOT NULL,
  score        REAL,
  content      TEXT NOT NULL,
  spoiler      INTEGER NOT NULL DEFAULT 0,
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL,
  deleted      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS routes (
  id             TEXT PRIMARY KEY,
  user_id        TEXT NOT NULL,
  work_id        TEXT NOT NULL,
  character_id   TEXT,
  character_name TEXT NOT NULL,
  title          TEXT NOT NULL,
  status         TEXT NOT NULL DEFAULT 'none',
  updated_at     INTEGER NOT NULL,
  deleted        INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS route_nodes (
  id          TEXT PRIMARY KEY,
  route_id    TEXT NOT NULL,
  label       TEXT NOT NULL,
  kind        TEXT NOT NULL,                  -- ending|choice|note
  condition   TEXT NOT NULL DEFAULT '',
  order_index INTEGER NOT NULL,
  notes       TEXT NOT NULL DEFAULT '',
  updated_at  INTEGER NOT NULL,
  FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_reviews_user ON reviews(user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_routes_user  ON routes(user_id, work_id);
CREATE INDEX IF NOT EXISTS idx_nodes_route  ON route_nodes(route_id, order_index);
