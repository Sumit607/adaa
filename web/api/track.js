// Tells Unsplash a photo was used (required by the Unsplash API guidelines).
// GET /api/track?u=<download_location from /api/photos>
export default async function handler(req, res) {
  const key = process.env.UNSPLASH_ACCESS_KEY;
  const u = String(req.query.u || '');
  res.setHeader('Cache-Control', 'no-store');
  if (!key || !/^https:\/\/api\.unsplash\.com\/photos\/[\w-]+\/download(\?[\w=&%.-]*)?$/.test(u)) { res.status(204).end(); return; }
  try { await fetch(u, { headers: { Authorization: 'Client-ID ' + key } }); } catch { /* best effort */ }
  res.status(204).end();
}
