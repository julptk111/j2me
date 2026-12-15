const API = "https://api.shinigami.io";
const REFERER = "https://s1.shinigami.mx/";
const UA = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
const BLACK = new Set([
  "josei-genre", "smut", "gender-bender", "boys-love", "bl", "yaoi", "yuri",
  "girls-love", "shounen-ai", "shoujo-ai", "shoujo", "sports", "black-white",
]);
const UUID = /^[0-9a-f-]{36}$/i;

const text = (body, status = 200, cache = 60) =>
  new Response(body, {
    status,
    headers: {
      "content-type": "text/plain; charset=utf-8",
      "cache-control": "public, max-age=" + cache,
    },
  });

const clean = (s) => String(s ?? "").replace(/[\t\r\n]+/g, " ").trim();

async function api(path) {
  const r = await fetch(API + path, {
    headers: { Accept: "application/json", "User-Agent": UA },
  });
  if (!r.ok) throw new Error("API " + r.status);
  return r.json();
}

async function list(u) {
  const p = Math.max(1, parseInt(u.searchParams.get("p"), 10) || 1);
  const q = (u.searchParams.get("q") || "").trim();
  const s = u.searchParams.get("s") === "latest" ? "latest" : "popularity";
  const qs = new URLSearchParams({ offset: String((p - 1) * 30), limit: "30" });
  if (q) qs.set("q", q);
  else qs.set("sort", s);
  const j = await api("/v1/manga/list?" + qs);
  const out = [];
  for (const m of j.data || []) {
    const t = m.taxonomy || {};
    const slugs = ["Genre", "Format", "Subformat"].flatMap((k) =>
      (t[k] || []).map((x) => String(x.slug || "").toLowerCase())
    );
    if (slugs.some((x) => BLACK.has(x))) continue;
    out.push(m.manga_id + "\t" + clean(m.title || m.manga_id));
  }
  const next = j.meta && j.meta.has_next ? 1 : 0;
  return text("META\t" + next + "\n" + out.join("\n"));
}

async function chapters(u) {
  const m = u.searchParams.get("m") || "";
  if (!UUID.test(m)) return text("ERR\tid tidak valid", 400);
  let cursor = null;
  const seen = new Set();
  const out = [];
  for (let i = 0; i < 20; i++) {
    const qs = new URLSearchParams({ limit: "100" });
    if (cursor) qs.set("cursor", cursor);
    const j = await api("/v1/chapter/" + m + "/list?" + qs);
    for (const c of j.data || []) {
      const num = c.chapter_number ?? "";
      const title = c.chapter_title ? " " + c.chapter_title : "";
      out.push(c.chapter_id + "\t" + clean("Chapter " + num + title));
    }
    const meta = j.meta || {};
    cursor = meta.next_cursor || null;
    if (!meta.has_next || !cursor || seen.has(cursor)) break;
    seen.add(cursor);
  }
  return text("META\t0\n" + out.join("\n"));
}

async function pages(u) {
  const c = u.searchParams.get("c") || "";
  if (!UUID.test(c)) return text("ERR\tid tidak valid", 400);
  const j = await api("/v1/chapter/detail/" + c);
  const d = j.data;
  const base = d.base_url + d.chapter.path;
  const lines = d.chapter.data
    .filter((n) => {
      const k = Number(String(n).split("-")[0]);
      const v = Number.isInteger(k) ? k : 0;
      return !(v >= 90 && v <= 999);
    })
    .map((n) => u.origin + "/img?u=" + encodeURIComponent(base + n));
  return text(lines.join("\n"), 200, 300);
}

async function img(u) {
  let t;
  try {
    t = new URL(u.searchParams.get("u") || "");
  } catch {
    return text("ERR\turl tidak valid", 400);
  }
  if (t.protocol !== "https:" || !/(^|\.)shinigami\.[a-z]+$/.test(t.hostname)) {
    return text("ERR\tdilarang", 403);
  }
  const r = await fetch(t.href, {
    headers: {
      Referer: REFERER,
      "User-Agent": UA,
      Accept: "image/jpeg,image/png,image/*;q=0.8",
    },
  });
  return new Response(r.body, {
    status: r.status,
    headers: {
      "content-type": r.headers.get("content-type") || "image/jpeg",
      "cache-control": "public, max-age=86400",
    },
  });
}

export default {
  async fetch(request) {
    const u = new URL(request.url);
    try {
      switch (u.pathname) {
        case "/list": return await list(u);
        case "/chapters": return await chapters(u);
        case "/pages": return await pages(u);
        case "/img": return await img(u);
        case "/": return text("shinigami-j2me ok");
        default: return text("ERR\ttidak ditemukan", 404);
      }
    } catch (e) {
      return text("ERR\t" + clean(e.message), 502, 0);
    }
  },
};
