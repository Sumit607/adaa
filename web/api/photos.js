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

// How well a photo fits, from Unsplash's description of it.
const RX = {
  man: /\b(man|men|boy|boys|guy|guys|groom|male|gentleman|his|he)\b/i,
  woman: /\b(woman|women|girl|girls|lady|bride|female|her|she)\b/i,
  couple: /\b(couple|bride and groom|man and (a )?woman|woman and (a )?man|two people|holding hands)\b/i,
  friends: /\b(friends|group|people|men|women|boys|girls)\b/i,
  person: /\b(person|people|man|men|woman|women|boy|girl|guy|groom|bride|couple|friends|standing|sitting|walking|posing|poses|wearing|portrait|selfie|silhouette)\b/i,
  style: /\b(portrait|posing|poses|wearing|jacket|shirt|suit|sherwani|kurta|outfit|fashion|style|sunglasses|traditional attire|hoodie|blazer)\b/i,
  off: /\b(painting|drawing|statue|sculpture|illustration|working|worker|machine|wheelbarrow|garden tool|vendor|selling|food|plate|dish|cooking|car engine|construction|baby|child|kid|toddler|dog|cat|cow|smoking|cigarette)\b/i,
};
function score(alt, who) {
  let s = 0;
  if (RX.person.test(alt)) s += 2;
  if (RX.style.test(alt)) s += 1.5;
  if (RX.off.test(alt)) s -= 6;
  if (who === 'man') { if (RX.man.test(alt)) s += 4; if (RX.woman.test(alt) && !RX.man.test(alt)) return -99; if (RX.woman.test(alt)) s -= 2; }
  if (who === 'woman') { if (RX.woman.test(alt)) s += 4; if (RX.man.test(alt) && !RX.woman.test(alt)) return -99; if (RX.man.test(alt)) s -= 2; }
  if (who === 'couple' && RX.couple.test(alt)) s += 4;
  if (who === 'friends' && RX.friends.test(alt)) s += 3;
  return s;
}

const utm = 'utm_source=adaa&utm_medium=referral';

// Pixabay: lots of model photoshoots by Indian photographers. Results must be cached for 24 hours.
async function pixabay(key, query, page) {
  const u = new URL('https://pixabay.com/api/');
  u.searchParams.set('key', key);
  u.searchParams.set('q', query.slice(0, 100));
  u.searchParams.set('image_type', 'photo');
  u.searchParams.set('orientation', 'vertical');
  u.searchParams.set('safesearch', 'true');
  u.searchParams.set('order', 'popular');
  u.searchParams.set('per_page', '40');
  u.searchParams.set('page', String(page));
  const r = await fetch(u);
  if (!r.ok) throw Object.assign(new Error('pixabay ' + r.status), { status: r.status });
  const d = await r.json();
  return (d.hits || []).map(x => ({
    id: 'px-' + x.id, w: x.imageWidth, h: x.imageHeight, color: '#2a2a33',
    alt: x.tags || '', thumb: x.webformatURL, url: x.largeImageURL || x.webformatURL,
    name: x.user, profile: `https://pixabay.com/users/${encodeURIComponent(x.user)}-${x.user_id}/`, page: x.pageURL,
    source: 'pixabay',
  }));
}
const MODEL = { man: 'male model', woman: 'female model', couple: 'couple photoshoot', friends: 'friends' };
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
    source: 'unsplash',
  };
}

export default async function handler(req, res) {
  const key = process.env.UNSPLASH_ACCESS_KEY;
  const q = clean(req.query.q);
  const who = WHO[req.query.who] ? req.query.who : '';
  const page = Math.min(Math.max(parseInt(req.query.page, 10) || 1, 1), 10);
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  const pxKey = process.env.PIXABAY_API_KEY;
  if (!key && !pxKey) { res.status(503).send(JSON.stringify({ error: 'not_configured' })); return; }
  if (!q) { res.status(400).send(JSON.stringify({ error: 'no_query' })); return; }

  // Ask for posed photos of the person at the place first ("taj mahal man portrait"), then the person
  // at the place, then the place alone. Results are then ranked by what the photo shows.
  const tries = [];
  const hasWho = who && WHO[who].some(w => q.split(' ').includes(w));
  if (who && !hasWho) tries.push([`${q} ${WHO[who][0]} portrait`, 'portrait'], [`${q} ${WHO[who][0]}`, 'portrait']);
  else tries.push([`${q} portrait`, 'portrait']);
  tries.push([q, 'portrait']);

  const seen = new Set();
  const out = [];
  let total = 0;
  const used = [];
  try {
    // Pixabay model photos (tag search), then Unsplash
    if (pxKey) {
      const pq = [`${q} ${MODEL[who] || 'model'}`, `${q} ${WHO[who] ? WHO[who][0] : ''}`.trim()];
      for (const query of pq) {
        let list = [];
        try { list = await pixabay(pxKey, query, page); } catch { list = []; }
        used.push('pixabay: ' + query);
        for (const ph of list) {
          if (seen.has(ph.id)) continue;
          seen.add(ph.id);
          ph.score = score(ph.alt, who) + (/\bmodel|fashion|style|pose|portrait|photoshoot\b/i.test(ph.alt) ? 2 : 0);
          out.push(ph);
        }
        if (list.length >= 20) { total = Math.max(total, 5); break; }
      }
    }
    for (const [query, orientation] of (key ? tries : [])) {
      const d = await search(key, query, page, orientation);
      used.push(query);
      total = Math.max(total, d.total_pages || 0);
      for (const p of d.results || []) {
        if (p.premium || p.plus || seen.has(p.id)) continue; // Unsplash+ photos can't be shown for free
        seen.add(p.id);
        const ph = shape(p);
        ph.score = score(ph.alt, who) + (tries.length - tries.findIndex(t => t[0] === query)) * 0.5;
        out.push(ph);
      }
      if (out.filter(x => x.score >= 4).length >= 30) break;
    }
  } catch (e) {
    res.setHeader('Cache-Control', 'no-store');
    res.status(e.status === 403 ? 429 : 502).send(JSON.stringify({ error: e.status === 403 ? 'rate_limited' : 'upstream', detail: e.message }));
    return;
  }
  // people first (the right people first of all), places without people after, at most a third of the list
  out.sort((a, b) => b.score - a.score);
  const people = out.filter(x => x.score >= 2), rest = out.filter(x => x.score >= 0 && x.score < 2);
  const photos = people.concat(rest.slice(0, Math.max(6, Math.ceil(people.length / 2)))).map(({ score: _s, ...x }) => x);
  res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=86400, stale-while-revalidate=86400'); // Pixabay asks for 24h caching
  res.status(200).send(JSON.stringify({ q, who, page, more: page < Math.min(total, 10), queries: used, photos }));
}
