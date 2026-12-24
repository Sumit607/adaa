/**
 * Galla mail check, version 1.
 * Runs inside the shop's own Google account. Every minute in shop hours it asks Gmail for new
 * "Transaction with Bank of Maharashtra" emails and passes each credit, locked, to Galla.
 *
 * It can only READ mail. It cannot send, delete or change anything.
 * It never asks Gmail for any other email. It passes on one sentence, and refuses it if it holds an OTP or password.
 * It passes on an email only when Google itself has verified that the bank sent it.
 *
 * Run  start  once.   test = check that it works.   stop = switch it off and forget the code.
 */
function start() {
  var p = PropertiesService.getScriptProperties(), code = p.getProperty('code');
  if (!code) {
    code = newCode_();
    p.setProperties({ code: code, since: String(Date.now()), done: '{}' });
  }
  dropTriggers_();
  ScriptApp.newTrigger('check').timeBased().everyMinutes(1).create();
  hello_(code);
  console.log('Working. Type this code in Galla > Settings > Shop Gmail:\n\n' + code.replace(/(.{4})(?=.)/g, '$1 ') + '\n\nKeep it private. Anyone with it could send fake payments to Galla.');
  test();
}

function stop() {
  dropTriggers_();
  PropertiesService.getScriptProperties().deleteAllProperties();
  console.log('Switched off. In Galla, tap Disconnect too.');
}

/** Shows whether the bank's emails are found and verified. Shows no email text. */
function test() {
  var ids = find_(Date.now() - 7 * 864e5), good = 0, bad = {};
  ids.slice(0, 20).forEach(function (id) {
    var m = open_(id);
    if (genuine_(m.headers)) good++; else bad[domain_(m.headers) || 'unknown sender'] = 1;
  });
  console.log(ids.length ? 'Bank emails checked: ' + Math.min(ids.length, 20) + '. Verified as really from the bank: ' + good + '.' : 'No bank transaction emails in the last 7 days.');
  if (Object.keys(bad).length) console.log('NOT verified, so ignored. Sender: ' + Object.keys(bad).join(', ') + '. If this is the bank, send this line to Claude.');
}

/** Google runs this every minute. */
function check() {
  var now = Date.now(), hour = Number(Utilities.formatDate(new Date(now), 'Asia/Kolkata', 'H'));
  if (hour < OPEN || hour >= CLOSE) return;
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(0)) return;
  try {
    var p = PropertiesService.getScriptProperties(), code = p.getProperty('code');
    if (!code) return dropTriggers_();
    var done = JSON.parse(p.getProperty('done') || '{}');
    var from = Math.max(Number(p.getProperty('since')), now - 10 * 36e5);
    find_(from).reverse().forEach(function (id) {          // oldest first
      if (done[id]) return;
      var m = open_(id), text = credit_(m);
      if (text && m.time >= from && genuine_(m.headers) && !send_(code, { i: id, t: m.time, s: text })) return;   // no luck: try again next minute
      done[id] = Math.round(now / 1000);
      p.setProperty('done', JSON.stringify(trim_(done)));
    });
    if (now - Number(p.getProperty('hello') || 0) > 30 * 6e4) hello_(code);
  } finally { lock.releaseLock(); }
}

// ---------------------------------------------------------------- settings
var OPEN = 6, CLOSE = 23;                                   // hours, India time
var SUBJECT = 'Transaction with Bank of Maharashtra';
var BANK = ['mahabank.co.in', 'mahabank.bank.in', 'bankofmaharashtra.bank.in', 'mahaconnect.bank.in', 'bankofmaharashtra.in'];

// ---------------------------------------------------------------- reading
function find_(from) {
  var r = Gmail.Users.Messages.list('me', { q: 'subject:"' + SUBJECT + '" after:' + Math.floor(from / 1000), maxResults: 50 });
  return (r.messages || []).map(function (m) { return m.id; });
}
/** Asks only for the sender, subject, Google's verdict and the first line. Never the whole email or its files. */
function open_(id) {
  var m = Gmail.Users.Messages.get('me', id, { format: 'metadata', metadataHeaders: ['From', 'Subject', 'Authentication-Results'] });
  return { time: Number(m.internalDate), headers: (m.payload && m.payload.headers) || [], text: plain_(m.snippet || '') };
}
function plain_(s) {
  return s.replace(/&#(\d+);/g, function (_, n) { return String.fromCharCode(n); }).replace(/&nbsp;/g, ' ').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ').trim();
}
function all_(headers, name) { return headers.filter(function (h) { return h.name.toLowerCase() === name; }).map(function (h) { return h.value; }); }

/** The line to pass on, or '' when this is not a plain "money came in" email. */
function credit_(m) {
  var subject = all_(m.headers, 'subject')[0] || '', s = m.text;
  if (subject.trim() !== SUBJECT) return '';
  var a = /\bcredited\b.{0,40}?(?:\binr|\brs\.?|₹)\s*[\d,]+(?:\.\d{1,2})?/i.exec(s);
  if (!a) return '';
  var end = a.index + a[0].length, stop = s.slice(end).search(/[.!](?:\s|$)/);        // only this sentence, not the footer
  s = s.slice(0, stop < 0 ? end + 100 : end + Math.min(stop, 100));
  if (/\bdebited\b|\botp\b|one.?time|pass.?(word|code)|verification|\bpin\b|\bcvv\b/i.test(s)) return '';
  return s.replace(/\b[x*]+\s*\d{2,6}\b/gi, 'xx').slice(0, 200);          // the account digits stay here
}

// ---------------------------------------------------------------- is it really the bank?
function ours_(d) { d = (d || '').toLowerCase(); return BANK.some(function (b) { return d === b || d.slice(-b.length - 1) === '.' + b; }); }
function domain_(headers) {
  var f = all_(headers, 'from');
  if (f.length !== 1) return '';                              // two senders on one email is a trick
  var m = /(?:^|<)[^<>@\s"]+@([a-z0-9.-]+)>?\s*$/i.exec(f[0]);
  return m ? m[1].toLowerCase() : '';
}
/** Anyone can write a bank's name on an email. Only the bank can pass Google's signature check. */
function genuine_(headers) {
  var d = domain_(headers);
  if (!ours_(d)) return false;
  var a = all_(headers, 'authentication-results')[0] || '';     // Gmail puts its own verdict on top
  if (!/^\s*mx\.google\.com\s*;/i.test(a)) return false;
  if (/["\\]/.test(a)) return false;                             // a cheat can hide a false verdict inside quotes
  for (var b = ''; b !== a;) { b = a; a = a.replace(/\([^()]*\)/g, ''); }     // drop remarks
  if (/[()]/.test(a) || (a.match(/\bdmarc=/gi) || []).length > 1) return false;
  return a.split(';').some(function (part) {
    part = part.trim();
    var m = /^dmarc=pass\b.*\bheader\.from=([a-z0-9.-]+)\s*$/i.exec(part);
    if (m) return ours_(m[1]) && same_(m[1], d);
    m = /^dkim=pass\b.*?\bheader\.[id]=@?([a-z0-9.-]+)(?:\s|$)/i.exec(part);
    return !!m && ours_(m[1]) && same_(m[1], d);
  });
}
function same_(a, b) { a = a.toLowerCase(); return a === b || a.slice(-b.length - 1) === '.' + b || b.slice(-a.length - 1) === '.' + a; }

// ---------------------------------------------------------------- locking and sending
function hash_(s) { return Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, s, Utilities.Charset.UTF_8); }
function newCode_() {
  var abc = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567', u = '';
  for (var i = 0; i < 8; i++) u += Utilities.getUuid();
  return hash_(u).slice(0, 26).map(function (b) { return abc.charAt(b & 31); }).join('');
}
function lock_(code, text) {
  var enc = hash_('mail-enc:' + code), mac = hash_('mail-mac:' + code), iv = hash_(Utilities.getUuid() + Utilities.getUuid()).slice(0, 16);
  var plain = Utilities.newBlob(text).getBytes(), out = iv.slice();
  for (var n = 0; n * 32 < plain.length; n++) {
    var pad = Utilities.computeHmacSha256Signature(iv.concat([0, 0, 0, n]), enc);
    for (var i = 0; i < 32 && n * 32 + i < plain.length; i++) { var x = (plain[n * 32 + i] ^ pad[i]) & 255; out.push(x > 127 ? x - 256 : x); }
  }
  return Utilities.base64Encode(out.concat(Utilities.computeHmacSha256Signature(out, mac)));
}
function send_(code, o) {
  var topic = 'gallamail' + hash_('mail-topic:' + code).slice(0, 16).map(function (b) { return ('0' + (b & 255).toString(16)).slice(-2); }).join('');
  try {
    var r = UrlFetchApp.fetch('https://ntfy.sh/' + topic, { method: 'post', contentType: 'text/plain', payload: lock_(code, JSON.stringify(o)), headers: { 'X-Firebase': 'no' }, muteHttpExceptions: true, followRedirects: false });
    if (r.getResponseCode() === 200) return true;
    console.log('Relay busy (' + r.getResponseCode() + '). Trying again in a minute.');
  } catch (e) { console.log('Relay not reached. Trying again in a minute.'); }
  return false;
}
function hello_(code) { if (send_(code, { h: 1, t: Date.now() })) PropertiesService.getScriptProperties().setProperty('hello', String(Date.now())); }
function trim_(done) {
  var k = Object.keys(done).sort(function (a, b) { return done[a] - done[b]; });
  while (k.length > 250) delete done[k.shift()];
  return done;
}
function dropTriggers_() { ScriptApp.getProjectTriggers().forEach(function (t) { ScriptApp.deleteTrigger(t); }); }
