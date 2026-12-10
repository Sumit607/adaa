// Live photo search for any place, monument, event or style (Unsplash API).
// GET /api/photos?q=taj mahal&who=man&page=1
// The key lives only in the Vercel environment variable UNSPLASH_ACCESS_KEY.
// Responses are cached on Vercel's CDN for a week, so each search uses the API once.

const WHO = {
  man: ['man', 'men', 'boy', 'guy', 'groom', 'male'], woman: ['woman', 'women', 'girl', 'bride', 'female'], couple: ['couple', 'couple'],
  friends: ['friends', 'friends'], group: ['group of friends', 'friends'],
};

function clean(s, max = 60) {
  return String(s || '').toLowerCase().replace(/[^\p{L}\p{N}\s'&-]/gu, ' ').replace(/\s+/g, ' ').trim().slice(0, max);
}

async function search(key, query, page, orientation) {
  const u = new URL('https://api.unsplash.com/search/photos');
  u.searchParams.set('query', query);
  u.searchParams.set('per_page', '30');
  u.searchParams.set('page', String(page));
  u.searchParams.set('content_filter', 'high');
  if (orientation) u.searchParams.set('orientation', orientation);
  const r = await fetch(u, { headers: { Authorization: 'Client-ID ' + key, 'Accept-Version': 'v1' } });
  if (!r.ok) throw Object.assign(new Error('unsplash ' + r.status), { status: r.status });
  return r.json();
}

const utm = 'utm_source=adaa&utm_medium=referral';
const withUtm = url => url + (url.includes('?') ? '&' : '?') + utm;

function shape(p) {
  return {
    id: p.id,
    w: p.width, h: p.height,
    color: p.color || '#222',
    alt: p.alt_description || p.description || '',
    thumb: p.urls.small,
    url: p.urls.regular,
    name: p.user.name,
    profile: withUtm(p.user.links.html),
    page: withUtm(p.links.html),
    dl: p.links.download_location,
  };
}

export default async function handler(req, res) {
  const key = process.env.UNSPLASH_ACCESS_KEY;
  const q = clean(req.query.q);
  const who = WHO[req.query.who] ? req.query.who : '';
  const page = Math.min(Math.max(parseInt(req.query.page, 10) || 1, 1), 10);
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  if (!key) { res.status(503).send(JSON.stringify({ error: 'not_configured' })); return; }
  if (!q) { res.status(400).send(JSON.stringify({ error: 'no_query' })); return; }

  // Ask for the place with the person in it first ("taj mahal man"), then fill up with the place alone.
  const tries = [];
  const hasWho = who && WHO[who].some(w => q.includes(w));
  if (who && !hasWho) tries.push([`${q} ${WHO[who][0]}`, 'portrait']);
  tries.push([q, 'portrait']);
  if (page === 1) tries.push([q, null]);

  const seen = new Set();
  const out = [];
  let total = 0, used = [];
  try {
    for (const [query, orientation] of tries) {
      const d = await search(key, query, page, orientation);
      used.push(query);
      total = Math.max(total, d.total_pages || 0);
      for (const p of d.results || []) {
        if (p.premium || p.plus || seen.has(p.id)) continue; // Unsplash+ photos can't be shown for free
        seen.add(p.id);
        out.push(shape(p));
      }
      if (out.length >= 24) break;
    }
  } catch (e) {
    res.setHeader('Cache-Control', 'no-store');
    res.status(e.status === 403 ? 429 : 502).send(JSON.stringify({ error: e.status === 403 ? 'rate_limited' : 'upstream', detail: e.message }));
    return;
  }
  res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=604800, stale-while-revalidate=86400');
  res.status(200).send(JSON.stringify({ q, who, page, more: page < Math.min(total, 10), queries: used, photos: out }));
}
