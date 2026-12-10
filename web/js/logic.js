// Adaa logic - ports of the tested Java Grades.suggest, Recommender and Inspiration.

// ------------------------------------------------------------------ colour-grade suggestions

export const PACKS = ['Golden', 'Moody', 'Clean', 'Desi Rich', 'Vintage'];

export function suggestGrades(grades, s, placeHint, max) {
  const golden = s.warmth > 0.06 && s.meanL > 0.3 && s.meanL < 0.78;
  const low = s.meanL < 0.3, bright = s.meanL > 0.6, green = s.greenFrac > 0.2, blue = s.blueFrac > 0.2;
  const festive = s.redFrac + s.goldFrac > 0.08, people = s.skinFrac > 0.05, dull = s.meanSat < 0.18;
  const punchy = s.stdL > 0.27, cool = s.warmth < 0;
  const hint = (placeHint || '').toLowerCase();
  const is = (...any) => hint !== '' && any.includes(hint);
  const out = [];
  for (const g of grades) {
    let score = 0;
    const why = [];
    const add = (cond, pts, reason) => { if (!cond) return; score += pts; if (reason && pts > 0) why.push(reason); };
    switch (g.id) {
      case 'warm_film': add(golden, 3, 'golden light'); add(people, 1, 'keeps skin warm and natural'); add(blue, -1); add(is('beach', 'temple', 'trip'), 1.5, `made for ${hint} shots`); break;
      case 'honey': add(golden, 2.5, 'glowing warm light'); add(people, 1.5, 'flattering on skin'); add(low, -1); break;
      case 'sunset_glow': add(golden, 2, 'warm evening tones'); add(s.blueFrac > 0.12, 0.5, 'turns the sky pink-orange'); add(s.meanL < 0.5 && !low, 1, 'evening light'); add(is('beach', 'rooftop', 'mountain'), 1.5, 'sunset spot'); break;
      case 'teal_orange': add(blue, 2, 'sky and water turn teal'); add(people, 1.5, 'skin stays warm against it'); add(low, 1, 'city-night mood'); add(is('street', 'rooftop', 'beach'), 1.5, `cinematic ${hint} look`); break;
      case 'cinematic_fade': add(low, 2, 'moody low light'); add(punchy, 1, 'strong contrast to tame'); add(dull, 0.5, 'muted colours suit it'); add(is('street', 'rooftop', 'cafe'), 1, `film-still ${hint} vibe`); break;
      case 'monsoon_blue': add(blue, 1.5, 'lots of blue'); add(cool, 2, 'cool, overcast light'); add(golden, -2); add(people && !cool, -0.5); break;
      case 'bright_airy': add(bright, 2.5, 'already bright - keeps it airy'); add(s.meanL > 0.45 && s.meanL <= 0.6, 1, 'lifts the shadows'); add(low, -2); add(is('cafe', 'home', 'campus'), 1.5, `clean ${hint} aesthetic`); break;
      case 'soft_pastel': add(bright, 1.5, 'light scene'); add(dull, 1.5, 'soft colours already'); add(festive, -1); add(is('cafe', 'garden'), 1, `pastel ${hint} feed`); break;
      case 'crisp_natural': add(true, 1.5, 'safe all-rounder'); add(green, 1.2, 'keeps greens fresh'); add(is('mountain', 'garden', 'campus'), 1, `true-to-life ${hint}`); break;
      case 'wedding_gold': add(festive, 3, 'rich reds and gold'); add(s.goldFrac > 0.04, 1, 'makes gold glow'); add(people, 0.8, 'warm, glowing skin'); add(is('wedding', 'temple', 'festival'), 2, `made for ${hint} photos`); break;
      case 'festive_red': add(s.redFrac > 0.06, 3, 'deep reds to bring out'); add(festive, 1, 'festive colours'); add(is('festival', 'wedding'), 1.5, `${hint} energy`); break;
      case 'royal_jewel': add(festive, 1.5, 'jewel-tone colours'); add(low, 1, 'rich in low light'); add(punchy, 1, 'strong contrast'); add(is('monument', 'wedding'), 1.5, `regal ${hint} look`); break;
      case 'faded_90s': add(dull, 1.5, 'soft colours for a film look'); add(s.meanL > 0.35 && s.meanL < 0.7, 0.5, 'mid-tone scene'); add(is('street', 'cafe', 'monument'), 1.5, `retro ${hint} vibe`); break;
      case 'kodak_warm': add(green, 1, 'film greens'); add(golden, 1, 'warm light'); add(people, 1, 'classic film skin tones'); add(is('monument', 'mountain', 'trip'), 1.5, `timeless ${hint} shot`); break;
      case 'bw_classic': add(punchy, 2, 'strong contrast suits B&W'); add(low, 1, 'hides low-light noise'); add(dull, 1, 'colour adds little here'); add(people, 0.5, 'timeless portrait'); break;
    }
    if (g.trending) add(true, 0.3);
    let reason = g.about;
    if (why.length) { const r = why.length === 1 ? why[0] : `${why[0]}, ${why[1]}`; reason = r.charAt(0).toUpperCase() + r.slice(1) + '.'; }
    out.push({ grade: g, score, reason });
  }
  out.sort((a, b) => b.score - a.score); // stable, like Java's Collections.sort
  return out.slice(0, Math.min(Math.max(3, max), out.length));
}

// ------------------------------------------------------------------ Shot Card ranking

export function lightNow(hour) {
  if ((hour >= 6 && hour <= 8) || (hour >= 16 && hour <= 18)) return 'golden';
  if (hour >= 19 || hour <= 5) return 'night';
  return 'day';
}

export function searchText(s) {
  return `${s.title} ${s.subject} ${s.places.join(' ')} ${s.occasions.join(' ')} ${s.outfits.join(' ')} ${s.light} ${s.angle} ${s.outfitTip}`.toLowerCase();
}

export function rank(shots, q) {
  const nowLight = lightNow(q.hour ?? 12);
  const words = q.search ? q.search.toLowerCase().trim().split(/\s+/) : [];
  const saved = q.saved || new Set();
  const out = [];
  for (const s of shots) {
    if (q.subject && q.subject !== s.subject) continue;
    if (q.trendingOnly && !s.trending) continue;
    let score = 0;
    const why = [];
    if (words.length && words[0] !== '') {
      const text = searchText(s);
      const hits = words.filter(w => text.includes(w)).length;
      if (hits === 0) continue;
      score += 3 * hits / words.length;
      why.push('matches your search');
    }
    if (q.place) { if (s.places.includes(q.place)) { score += 3; why.push(`great at a ${q.place}`); } else score -= 1; }
    if (q.occasion) { if (s.occasions.includes(q.occasion)) { score += 2; why.push(`fits ${q.occasion}`); } else score -= 0.5; }
    if (q.outfit && s.outfits.includes(q.outfit)) { score += 1.5; why.push(`works with ${q.outfit}`); }
    if (s.light === nowLight) {
      score += 1;
      why.push(nowLight === 'golden' ? 'golden hour now' : nowLight === 'night' ? 'made for night' : 'good for daylight');
    } else if (s.light === 'golden' && nowLight === 'night') score -= 0.5;
    else if (s.light === 'indoor' || s.light === 'any') score += 0.3;
    if (s.trending) { score += 1; why.push('trending'); }
    if (saved.has(s.id)) score += 0.5;
    out.push({ shot: s, score, reasons: why });
  }
  out.sort((a, b) => b.score - a.score);
  return out;
}

export function subjectLabel(s) {
  return { men: 'Men', women: 'Women', couple: 'Couple', friends: '2 friends' }[s] || 'Group';
}

// ------------------------------------------------------------------ Find inspiration

export const PLACE_TYPES = ['beach', 'cafe', 'mountain', 'monument', 'jungle', 'temple', 'street', 'rooftop', 'lake', 'waterfall', 'desert', 'garden', 'palace', 'hill station'];
export const WHO = ['solo girl', 'solo boy', 'couple', 'friends', 'group', 'family'];
export const STYLES = ['aesthetic', 'candid', 'cinematic', 'traditional', 'golden hour', 'night'];

export const tag = s => (s || '').toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
const join = (...parts) => parts.filter(p => p && p.trim()).map(p => p.trim()).join(' ');
// same as Java's URLEncoder: spaces become +, and ! ' ( ) ~ are encoded too
const enc = q => encodeURIComponent(q).replace(/%20/g, '+').replace(/[!'()~]/g, c => '%' + c.charCodeAt(0).toString(16).toUpperCase());

export const instagramTag = t => `https://www.instagram.com/explore/tags/${t}/`;
export const instagramSearch = q => `https://www.instagram.com/explore/search/keyword/?q=${enc(q)}`;
export const youtube = q => `https://www.youtube.com/results?search_query=${enc(q)}`;
export const pinterest = q => `https://www.pinterest.com/search/pins/?q=${enc(q)}`;

export function inspiration(where, placeType, who, style) {
  const w = (where || '').trim().replace(/\s+/g, ' ');
  let type = placeType || '';
  const st = style || 'aesthetic';
  const person = who || '';
  if (!w && !type) type = 'travel';
  const subject = !w ? type : (!type || w.toLowerCase().includes(type) ? w : `${w} ${type}`);
  const reelQ = join(subject, st, 'reels');
  const shortsQ = join(subject, person, st, 'photoshoot shorts');
  const posesQ = join(subject, person, 'photo poses ideas');
  const vlogQ = join(subject, 'cinematic reel transitions');
  const pinQ = join(subject, st, 'photography poses', person);
  const photoQ = join(subject, st, 'photoshoot', person);
  const searches = [{ app: 'Instagram', label: 'Reels & posts on Instagram', query: reelQ, url: instagramSearch(reelQ) }];
  const mainTag = tag(w || subject);
  if (mainTag) searches.push({ app: 'Instagram', label: `#${mainTag} on Instagram`, query: `#${mainTag}`, url: instagramTag(mainTag) });
  searches.push(
    { app: 'YouTube', label: 'Photoshoot Shorts on YouTube', query: shortsQ, url: youtube(shortsQ) },
    { app: 'YouTube', label: 'Pose ideas on YouTube', query: posesQ, url: youtube(posesQ) },
    { app: 'YouTube', label: 'Reel transitions on YouTube', query: vlogQ, url: youtube(vlogQ) },
    { app: 'Pinterest', label: 'Photo ideas on Pinterest', query: pinQ, url: pinterest(pinQ) },
    { app: 'Instagram', label: 'Photoshoots on Instagram', query: photoQ, url: instagramSearch(photoQ) },
  );
  return { title: subject.charAt(0).toUpperCase() + subject.slice(1), searches, hashtags: hashtags(w, type, person, st), adaaPlace: adaaPlace(type, w) };
}

export function hashtags(where, type, who, style) {
  const t = new Set();
  const base = tag(where);
  if (base) { t.add(base); for (const suf of ['diaries', 'clicks', 'vibes', 'photography', 'trip', 'gram']) t.add(base + suf); }
  const ty = tag(type);
  if (ty && ty !== 'travel') { t.add(ty + 'vibes'); t.add(ty + 'photography'); t.add(ty + 'aesthetic'); }
  ({ couple: ['couplegoals', 'couplephotography'], friends: ['friendsforever', 'squadgoals'], group: ['squad', 'groupphoto'],
    family: ['familytime'], 'solo girl': ['girlsthattravel'], 'solo boy': ['menstyle'] }[who] || []).forEach(x => t.add(x));
  const s = tag(style);
  if (s) t.add(s === 'goldenhour' ? 'goldenhour' : s + 'photography');
  ['instagood', 'reelsinstagram', 'incredibleindia'].forEach(x => t.add(x));
  return [...t].slice(0, 15).map(x => '#' + x);
}

export function adaaPlace(type, where) {
  const w = (where || '').toLowerCase();
  switch (type) {
    case 'beach': case 'lake': return 'beach';
    case 'cafe': return 'cafe';
    case 'mountain': case 'hill station': case 'waterfall': case 'jungle': return 'mountain';
    case 'monument': case 'palace': case 'desert': return 'monument';
    case 'temple': return 'temple';
    case 'street': return 'street';
    case 'rooftop': return 'rooftop';
    case 'garden': return 'garden';
    default:
      if (w.includes('beach') || w.includes('goa')) return 'beach';
      if (w.includes('cafe') || w.includes('coffee')) return 'cafe';
      if (w.includes('fort') || w.includes('mahal') || w.includes('palace')) return 'monument';
      if (w.includes('temple') || w.includes('mandir')) return 'temple';
      return null;
  }
}
