// AI reference photos: a model-style shot of the kind of person you picked, at the place or event.
// GET /api/ai?t=taj-mahal&who=man&v=0   (v = pose 0-3)
// Only topics in the list below can be generated, so nobody can run up costs with random prompts.
// Each image is made once and then cached on Vercel's CDN for a year.
// Uses Vercel AI Gateway with the deployment's own OIDC token (no key stored anywhere).

const PEOPLE = {
  man: 'a stylish, good-looking 25-year-old Indian man with a well-groomed beard',
  woman: 'a stylish, beautiful 24-year-old Indian woman',
  couple: 'a stylish Indian couple in their mid-twenties',
  friends: 'three stylish Indian friends in their mid-twenties',
};

// place / event -> scene and outfit (men's outfit first, women's second)
const TOPICS = {
  'taj-mahal': ['at the Taj Mahal in Agra, the white marble mausoleum and long reflecting pool behind, symmetric composition', 'cream linen shirt, beige trousers, white sneakers', 'flowy pastel anarkali kurta'],
  goa: ['on a Goa beach at sunset with palm trees and soft waves', 'open short-sleeve printed resort shirt over a white tee, light shorts, sunglasses', 'breezy white co-ord set'],
  manali: ['in snowy Manali with pine trees and snow-capped Himalayan peaks behind', 'puffer jacket, beanie, cargo pants, boots', 'long wool coat, scarf and boots'],
  jaipur: ["in front of Jaipur's pink Hawa Mahal and old city arches", 'white kurta with a Nehru jacket and loafers', 'block-print cotton kurta set with jhumkas'],
  udaipur: ['on a lakeside ghat in Udaipur with the City Palace and Lake Pichola behind', 'pastel linen shirt and chinos', 'pastel lehenga-style skirt and top'],
  ladakh: ['on a Ladakh mountain road with barren brown mountains and a blue sky, a motorbike parked nearby', 'riding jacket, sunglasses, boots', 'denim jacket, scarf, boots'],
  varanasi: ['on the Varanasi ghats by the Ganga at golden hour with boats behind', 'ivory kurta pyjama with a shawl', 'cotton saree'],
  rishikesh: ['on the Laxman Jhula bridge in Rishikesh with the green Ganga river and hills behind', 'linen shirt, rolled sleeves, shorts', 'boho kurti and palazzo'],
  mumbai: ['on Marine Drive in Mumbai at dusk with the curved sea promenade and city lights behind', 'black tee, open overshirt, jeans', 'satin slip dress and denim jacket'],
  kerala: ['on a Kerala backwater houseboat deck with coconut palms behind', 'white mundu-style linen shirt and trousers', 'kasavu saree'],
  hampi: ['among the ancient stone temples and boulders of Hampi at sunrise', 'earth-toned linen shirt and trousers', 'mustard cotton dress'],
  'india-gate': ['in front of India Gate in New Delhi with the lawns and sky behind', 'tailored blazer over a tee, trousers', 'chic trench coat'],
  wedding: ['at an evening Indian wedding with warm fairy lights, marigold flowers and blurred guests', 'ivory embroidered bandhgala sherwani with a pastel stole', 'embellished lehenga'],
  haldi: ['at a haldi ceremony with yellow marigold decor and sunlight', 'yellow kurta with white pyjama', 'yellow lehenga with floral jewellery'],
  birthday: ['at a stylish rooftop birthday party with balloons and string lights', 'black shirt and tailored trousers', 'party dress'],
  diwali: ['on Diwali night with diyas, rangoli and fairy lights', 'silk kurta in deep maroon with a Nehru jacket', 'silk saree'],
  holi: ['at a Holi celebration with clouds of coloured powder', 'white kurta splashed with pink and green colour', 'white kurta splashed with colour'],
  graduation: ['at a college campus graduation with gown and cap', 'graduation gown over a shirt and tie', 'graduation gown over a dress'],
  'new-year-party': ['at a New Year party with gold confetti and city fireworks behind', 'black suit with an open collar', 'sequin dress'],
  gym: ['in a modern dark gym with moody lighting', 'fitted athletic tee and joggers', 'athletic co-ord set'],
  office: ['in a modern glass office with city view', 'well-fitted navy suit, no tie', 'pantsuit'],
  rain: ['on a rainy city street at night with neon reflections and an umbrella', 'dark trench coat, umbrella', 'trench coat, umbrella'],
  cafe: ['in an aesthetic cafe with warm lamps, plants and a coffee cup on the table', 'knit polo and trousers', 'linen dress'],
  'old-money': ['on a sunlit European-style terrace with stone balustrade', 'cream cable-knit sweater over a collared shirt, pleated trousers, loafers', 'tennis-white dress and cardigan'],
  'winter-fits': ['on a city street in winter with soft daylight', 'long camel overcoat, turtleneck, trousers', 'long coat and turtleneck'],
  'night-street': ['on a neon-lit city street at night with colourful bokeh', 'black leather jacket, white tee, black jeans', 'black leather jacket and skirt'],
  'mirror-fit-check': ['taking a mirror selfie in a minimal bedroom with a full-length mirror', 'oversized shirt, wide-leg trousers, sneakers', 'co-ord set'],
  'bike-car': ['next to a classic Royal Enfield motorcycle on an open highway', 'leather jacket, aviators, boots', 'denim jacket and boots'],
  christmas: ['in a cosy room with a Christmas tree and warm lights', 'red knit sweater and trousers', 'red knit dress'],
};

// catalogue-style poses that look natural on Instagram
const POSES = [
  'walking slowly towards the camera, one hand in pocket, looking slightly away, candid',
  'standing three-quarter turn, adjusting his cuff, eyes down, soft smile',
  'looking back over the shoulder towards the camera, relaxed confident expression',
  'leaning casually with weight on one leg, arms folded loosely, looking past the camera',
];

function prompt(t, who, v) {
  const [scene, menFit, womenFit] = TOPICS[t];
  const person = PEOPLE[who] || PEOPLE.man;
  const outfit = who === 'woman' ? womenFit : who === 'man' ? menFit : `${menFit} and ${womenFit}`;
  const pose = POSES[v % POSES.length].replace(/\bhis\b/g, who === 'man' ? 'his' : 'their');
  return `Realistic Instagram photo shot on a phone, ${person} posing like a fashion influencer ${scene}. ` +
    `Outfit: ${outfit}. Pose: ${pose}. Flattering camera angle from waist height, shallow depth of field, ` +
    `4:5 vertical framing, natural skin tones, aesthetic film colour grade, high detail. No text, no watermark, no logos.`;
}


// Free image makers, tried in order:
//  1. Cloudflare Workers AI (FLUX) - free daily allowance, no card; needs CLOUDFLARE_ACCOUNT_ID + CLOUDFLARE_AI_TOKEN
//  2. Vercel AI Gateway (gpt-image) - only works once a card is on the Vercel account
//  3. Pollinations (FLUX) - free, no key, slower
async function cloudflare(text, seed) {
  const acc = process.env.CLOUDFLARE_ACCOUNT_ID, tok = process.env.CLOUDFLARE_AI_TOKEN;
  if (!acc || !tok) return null;
  const r = await fetch(`https://api.cloudflare.com/client/v4/accounts/${acc}/ai/run/@cf/black-forest-labs/flux-1-schnell`, {
    method: 'POST', headers: { Authorization: 'Bearer ' + tok, 'Content-Type': 'application/json' },
    body: JSON.stringify({ prompt: text, steps: 8, seed }),
  });
  if (!r.ok) throw new Error('cloudflare ' + r.status + ' ' + (await r.text()).slice(0, 200));
  const d = await r.json();
  const b64 = d.result && d.result.image;
  return b64 ? Buffer.from(b64, 'base64') : null;
}
async function gateway(text, req) {
  const token = req.headers['x-vercel-oidc-token'] || process.env.VERCEL_OIDC_TOKEN || process.env.AI_GATEWAY_API_KEY;
  if (!token) return null;
  const r = await fetch('https://ai-gateway.vercel.sh/v1/images/generations', {
    method: 'POST', headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
    body: JSON.stringify({ model: 'openai/gpt-image-2', prompt: text, n: 1, size: '1024x1536', quality: 'medium', output_format: 'jpeg' }),
  });
  if (!r.ok) throw new Error('gateway ' + r.status);
  const d = await r.json();
  const b64 = d.data && d.data[0] && d.data[0].b64_json;
  return b64 ? Buffer.from(b64, 'base64') : null;
}
async function pollinations(text, seed) {
  const u = `https://image.pollinations.ai/prompt/${encodeURIComponent(text)}?width=832&height=1216&model=flux&nologo=true&seed=${seed}`;
  const r = await fetch(u, { headers: { 'User-Agent': 'Adaa/3 (+https://adaa-flax.vercel.app)' } });
  if (!r.ok || !(r.headers.get('content-type') || '').startsWith('image/')) throw new Error('pollinations ' + r.status);
  return Buffer.from(await r.arrayBuffer());
}

export default async function handler(req, res) {
  const t = String(req.query.t || '');
  const who = PEOPLE[req.query.who] ? req.query.who : 'man';
  const v = Math.min(Math.max(parseInt(req.query.v, 10) || 0, 0), POSES.length - 1);
  if (!TOPICS[t]) { res.status(404).json({ error: 'unknown_topic' }); return; }
  const text = prompt(t, who, v);
  const seed = [...(t + who + v)].reduce((a, c) => (a * 31 + c.charCodeAt(0)) >>> 0, 7) % 100000;
  const errors = [];
  for (const [name, make] of [['cloudflare', () => cloudflare(text, seed)], ['gateway', () => gateway(text, req)], ['pollinations', () => pollinations(text, seed)]]) {
    try {
      const img = await make();
      if (!img) continue;
      res.setHeader('Content-Type', img[0] === 0x89 ? 'image/png' : 'image/jpeg');
      res.setHeader('X-Adaa-Maker', name);
      res.setHeader('Cache-Control', 'public, max-age=31536000, s-maxage=31536000, immutable');
      res.status(200).send(img);
      return;
    } catch (e) { errors.push(String(e.message || e)); }
  }
  res.setHeader('Cache-Control', 'no-store');
  res.status(502).json({ error: 'failed', detail: errors });
}
