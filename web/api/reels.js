// Trending short videos (YouTube Shorts) for a place, monument, event or style.
// GET /api/reels?q=taj mahal&who=man
// Finds relevant Shorts from the last 12 months in India, then sorts them by views.
// The key lives only in the Vercel environment variable YOUTUBE_API_KEY. Cached for a day on the CDN.

const WHO = { man: 'boys', woman: 'girls', couple: 'couple', friends: 'friends', group: 'group' };

function clean(s, max = 60) {
  return String(s || '').toLowerCase().replace(/[^\p{L}\p{N}\s'&-]/gu, ' ').replace(/\s+/g, ' ').trim().slice(0, max);
}

// How well a video title fits the search: about the place/event, about posing or shooting, for the right people.
const POSE = /\b(pose|poses|posing|photo|photos|photoshoot|photography|pic|pics|click|clicks|reel|reels|shoot|outfit|look|style|ideas?)\b/i;
const OFF = /news|\b(chatgpt|gemini|prompt|ai photo|song|songs|music|diy|craft|cardboard|editing|edit codes?|bangles|school|bag|recipe|vlog|news|prank|cosplay|iphone|samsung|tutorial app)\b/i;
const BOYS = /\b(boy|boys|men|man|mens|men's|guy|guys|groom|dulha|male|sherwani)\b/i;
const GIRLS = /\b(girl|girls|women|woman|ladies|kurti|lehenga|saree|bride|dulhan|female)\b/i;
// a place is also its scenery: Goa reels say "beach", Manali reels say "snow" or "mountains"
const ALSO = {
  goa: ['beach', 'sea'], gokarna: ['beach'], pondicherry: ['beach'], kerala: ['beach', 'backwater', 'houseboat'],
  manali: ['snow', 'mountain', 'mountains', 'himachal', 'hills'], shimla: ['snow', 'mountain', 'hills'], ladakh: ['mountain', 'mountains', 'bike', 'leh'],
  rishikesh: ['ganga', 'river', 'mountain'], darjeeling: ['tea', 'mountain', 'hills'], udaipur: ['palace', 'lake'], jaipur: ['fort', 'palace', 'pink city'],
  varanasi: ['ghat', 'ganga', 'banaras'], mumbai: ['marine drive', 'gateway', 'sea'], delhi: ['india gate', 'qutub'], hampi: ['temple', 'ruins'],
  cafe: ['coffee', 'restaurant'], wedding: ['shaadi', 'groom', 'dulha', 'sherwani', 'baraat'], birthday: ['cake'], gym: ['workout', 'fitness'],
};
function fit(title, q, who) {
  const t = title.toLowerCase();
  const base = q.split(' ').filter(w => w.length > 2 && !['photo', 'poses', 'pose', 'for', 'the', 'and', 'portrait', 'street', 'style'].includes(w));
  const words = base.concat(...base.map(w => ALSO[w] || []));
  let s = 0;
  const hits = words.filter(w => t.includes(w)).length;
  if (words.length) s += hits ? 3 + hits : 0; else s += 3;
  if (POSE.test(t)) s += 2;
  if (OFF.test(t)) s -= 4;
  if (who === 'man') { if (BOYS.test(t)) s += 2; if (GIRLS.test(t) && !BOYS.test(t)) s -= 4; }
  if (who === 'woman') { if (GIRLS.test(t)) s += 2; if (BOYS.test(t) && !GIRLS.test(t)) s -= 4; }
  if (who === 'couple' && /\b(couple|pre ?wedding)\b/i.test(t)) s += 2;
  return s;
}

function seconds(iso) {
  const m = /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(iso || '');
  return m ? (+m[1] || 0) * 3600 + (+m[2] || 0) * 60 + (+m[3] || 0) : 0;
}

function decode(s) {
  return String(s || '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>');
}

async function yt(path, params, key) {
  const u = new URL('https://www.googleapis.com/youtube/v3/' + path);
  for (const [k, v] of Object.entries(params)) u.searchParams.set(k, v);
  u.searchParams.set('key', key);
  const r = await fetch(u);
  if (!r.ok) throw Object.assign(new Error('youtube ' + r.status), { status: r.status });
  return r.json();
}

export default async function handler(req, res) {
  const key = process.env.YOUTUBE_API_KEY;
  const q = clean(req.query.q);
  const who = WHO[req.query.who] || '';
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  if (!key) { res.status(503).send(JSON.stringify({ error: 'not_configured' })); return; }
  if (!q) { res.status(400).send(JSON.stringify({ error: 'no_query' })); return; }

  const query = `${q} ${/pose|photo|reel/.test(q) ? '' : 'photo poses'} ${who && !q.includes(who) ? 'for ' + who : ''} #shorts`.replace(/\s+/g, ' ').trim();
  const since = new Date(Date.now() - 365 * 864e5).toISOString().replace(/\.\d+Z$/, 'Z');
  try {
    const s = await yt('search', {
      part: 'id', q: query, type: 'video', videoDuration: 'short', videoEmbeddable: 'true',
      maxResults: '50', order: 'relevance', publishedAfter: since, regionCode: 'IN', safeSearch: 'strict',
    }, key);
    const ids = (s.items || []).map(i => i.id && i.id.videoId).filter(Boolean);
    let reels = [];
    if (ids.length) {
      const v = await yt('videos', { part: 'snippet,statistics,contentDetails', id: ids.join(',') }, key);
      reels = (v.items || [])
        .map(i => ({
          id: i.id,
          title: decode(i.snippet.title),
          channel: decode(i.snippet.channelTitle),
          published: i.snippet.publishedAt,
          views: +(i.statistics && i.statistics.viewCount) || 0,
          secs: seconds(i.contentDetails && i.contentDetails.duration),
          thumb: `https://i.ytimg.com/vi/${i.id}/hqdefault.jpg`,
        }))
        .filter(r => r.secs > 0 && r.secs <= 180)
        .map(r => ({ ...r, fit: fit(r.title, q, req.query.who) }))
        .filter((r, _i, all) => r.fit >= 3 || (all.filter(x => x.fit >= 3).length < 6 && r.fit >= 2 && POSE.test(r.title)))
        // most relevant first, and within the same relevance the most viewed first
        .sort((a, b) => Math.min(b.fit, 7) - Math.min(a.fit, 7) || b.views - a.views)
        .slice(0, 20)
        .map(({ fit: _f, ...r }) => r);
    }
    res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=86400, stale-while-revalidate=43200');
    res.status(200).send(JSON.stringify({ q, query, reels }));
  } catch (e) {
    res.setHeader('Cache-Control', 'no-store');
    res.status(e.status === 403 ? 429 : 502).send(JSON.stringify({ error: e.status === 403 ? 'quota' : 'upstream', detail: e.message }));
  }
}
