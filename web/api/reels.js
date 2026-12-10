// Trending short videos (YouTube Shorts) for a place, monument, event or style.
// GET /api/reels?q=taj mahal&who=man
// Finds relevant Shorts from the last 12 months in India, then sorts them by views.
// The key lives only in the Vercel environment variable YOUTUBE_API_KEY. Cached for a day on the CDN.

const WHO = { man: 'boys', woman: 'girls', couple: 'couple', friends: 'friends', group: 'group' };

function clean(s, max = 60) {
  return String(s || '').toLowerCase().replace(/[^\p{L}\p{N}\s'&-]/gu, ' ').replace(/\s+/g, ' ').trim().slice(0, max);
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
      maxResults: '30', order: 'relevance', publishedAfter: since, regionCode: 'IN', safeSearch: 'strict',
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
        .sort((a, b) => b.views - a.views)
        .slice(0, 20);
    }
    res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=86400, stale-while-revalidate=43200');
    res.status(200).send(JSON.stringify({ q, query, reels }));
  } catch (e) {
    res.setHeader('Cache-Control', 'no-store');
    res.status(e.status === 403 ? 429 : 502).send(JSON.stringify({ error: e.status === 403 ? 'quota' : 'upstream', detail: e.message }));
  }
}
