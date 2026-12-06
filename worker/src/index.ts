/**
 * GalNook 同步后端（Cloudflare Workers + D1）
 *
 * 只提供用户自己数据的增量同步：作品元数据继续直连 NextMoe，避免把第三方库复制进 D1。
 * 部署命令（本仓库不执行）：
 *   wrangler d1 create galnook
 *   wrangler d1 execute galnook --file=./schema.sql
 *   wrangler deploy
 */

export interface Env {
  DB: D1Database;
  /** 可选的共享密钥；设置后所有请求都要带 x-api-key。 */
  API_KEY?: string;
}

type Json = Record<string, unknown>;

const json = (data: unknown, status = 200): Response =>
  new Response(JSON.stringify(data), {
    status,
    headers: {
      'content-type': 'application/json; charset=utf-8',
      'cache-control': 'no-store',
    },
  });

const bad = (message: string, status = 400) => json({ error: message }, status);

function authed(request: Request, env: Env): boolean {
  if (!env.API_KEY) return true;
  return request.headers.get('x-api-key') === env.API_KEY;
}

/** 增量拉取：since 之后有变更的行，按 updated_at 升序分页。 */
async function pull(env: Env, userId: string, since: number, limit: number): Promise<Json> {
  const [records, reviews, routes, nodes] = await Promise.all([
    env.DB.prepare(
      'SELECT work_id, state, favorite, score, updated_at, deleted FROM records WHERE user_id = ? AND updated_at > ? ORDER BY updated_at LIMIT ?',
    ).bind(userId, since, limit).all(),
    env.DB.prepare(
      'SELECT id, work_id, score, content, spoiler, created_at, updated_at, deleted FROM reviews WHERE user_id = ? AND updated_at > ? ORDER BY updated_at LIMIT ?',
    ).bind(userId, since, limit).all(),
    env.DB.prepare(
      'SELECT id, work_id, character_id, character_name, title, status, updated_at, deleted FROM routes WHERE user_id = ? AND updated_at > ? ORDER BY updated_at LIMIT ?',
    ).bind(userId, since, limit).all(),
    env.DB.prepare(
      'SELECT n.id, n.route_id, n.label, n.kind, n.condition, n.order_index, n.notes, n.updated_at FROM route_nodes n JOIN routes r ON r.id = n.route_id WHERE r.user_id = ? AND n.updated_at > ? ORDER BY n.updated_at LIMIT ?',
    ).bind(userId, since, limit).all(),
  ]);
  return {
    records: records.results ?? [],
    reviews: reviews.results ?? [],
    routes: routes.results ?? [],
    route_nodes: nodes.results ?? [],
    server_time: Date.now(),
  };
}

/** 推送：客户端带上完整行，服务端按 updated_at 做后写胜出（LWW）。 */
async function push(env: Env, userId: string, body: Json): Promise<Json> {
  const now = Date.now();
  const statements: D1PreparedStatement[] = [];

  for (const r of (body.records as Json[] | undefined) ?? []) {
    statements.push(
      env.DB.prepare(
        `INSERT INTO records (user_id, work_id, state, favorite, score, updated_at, deleted)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(user_id, work_id) DO UPDATE SET
           state = excluded.state, favorite = excluded.favorite, score = excluded.score,
           updated_at = excluded.updated_at, deleted = excluded.deleted
         WHERE excluded.updated_at >= records.updated_at`,
      ).bind(
        userId, String(r.work_id), String(r.state ?? 'none'),
        r.favorite ? 1 : 0, r.score ?? null, Number(r.updated_at ?? now), r.deleted ? 1 : 0,
      ),
    );
  }

  for (const r of (body.reviews as Json[] | undefined) ?? []) {
    statements.push(
      env.DB.prepare(
        `INSERT INTO reviews (id, user_id, work_id, score, content, spoiler, created_at, updated_at, deleted)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(id) DO UPDATE SET
           score = excluded.score, content = excluded.content, spoiler = excluded.spoiler,
           updated_at = excluded.updated_at, deleted = excluded.deleted
         WHERE excluded.updated_at >= reviews.updated_at`,
      ).bind(
        String(r.id), userId, String(r.work_id), r.score ?? null, String(r.content ?? ''),
        r.spoiler ? 1 : 0, Number(r.created_at ?? now), Number(r.updated_at ?? now), r.deleted ? 1 : 0,
      ),
    );
  }

  for (const r of (body.routes as Json[] | undefined) ?? []) {
    statements.push(
      env.DB.prepare(
        `INSERT INTO routes (id, user_id, work_id, character_id, character_name, title, status, updated_at, deleted)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(id) DO UPDATE SET
           title = excluded.title, status = excluded.status,
           updated_at = excluded.updated_at, deleted = excluded.deleted
         WHERE excluded.updated_at >= routes.updated_at`,
      ).bind(
        String(r.id), userId, String(r.work_id), r.character_id ?? null,
        String(r.character_name ?? ''), String(r.title ?? ''), String(r.status ?? 'none'),
        Number(r.updated_at ?? now), r.deleted ? 1 : 0,
      ),
    );
  }

  for (const n of (body.route_nodes as Json[] | undefined) ?? []) {
    statements.push(
      env.DB.prepare(
        `INSERT INTO route_nodes (id, route_id, label, kind, condition, order_index, notes, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(id) DO UPDATE SET
           label = excluded.label, kind = excluded.kind, condition = excluded.condition,
           order_index = excluded.order_index, notes = excluded.notes, updated_at = excluded.updated_at
         WHERE excluded.updated_at >= route_nodes.updated_at`,
      ).bind(
        String(n.id), String(n.route_id), String(n.label ?? ''), String(n.kind ?? 'note'),
        String(n.condition ?? ''), Number(n.order_index ?? 0), String(n.notes ?? ''),
        Number(n.updated_at ?? now),
      ),
    );
  }

  if (statements.length > 0) await env.DB.batch(statements);
  return { applied: statements.length, server_time: now };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === '/health') return json({ ok: true, time: Date.now() });
    if (!authed(request, env)) return bad('unauthorized', 401);

    const userId = url.searchParams.get('user') ?? (request.headers.get('x-user-id') || '');
    if (!userId) return bad('missing user id');

    try {
      if (url.pathname === '/sync' && request.method === 'GET') {
        const since = Number(url.searchParams.get('since') ?? 0);
        const limit = Math.min(Number(url.searchParams.get('limit') ?? 200), 500);
        return json(await pull(env, userId, Number.isFinite(since) ? since : 0, limit));
      }
      if (url.pathname === '/sync' && request.method === 'POST') {
        const body = (await request.json()) as Json;
        return json(await push(env, userId, body));
      }
      return bad('not found', 404);
    } catch (e) {
      return bad(e instanceof Error ? e.message : 'internal error', 500);
    }
  },
};
