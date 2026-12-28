"use strict";
/* Push notifications to phones (FCM) for task changes — the same messages the app's 📨 list shows.
   Trigger: any write to meta/task-<id>. Readers: every team member with a device registered in push/<token>,
   except the one who made the change and the office screen ("צופה").
   Deploy: see README → "התראות פוש". Needs the Blaze plan. */
const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { logger } = require("firebase-functions");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { newsFor, clean, isMine, openedBy } = require("./news");

// must be the Firestore database's location (Firebase console → Firestore → the location shown at the top / in settings)
const REGION = process.env.FUNCTIONS_REGION || "me-west1";
// the same database the app uses (firebase-config.js FIREBASE_DATABASE); "(default)" when that is null
const DATABASE = process.env.FIRESTORE_DATABASE || "(default)";

initializeApp();
const db = DATABASE === "(default)" ? getFirestore() : getFirestore(DATABASE);

// team list, names and departments change rarely — keep them for a few minutes between runs
let teamCache = null, teamAt = 0;
async function team() {
  if (teamCache && Date.now() - teamAt < 5 * 60e3) return teamCache;
  const [mem, lists] = await Promise.all([db.collection("members").get(), db.doc("meta/lists").get()]);
  let dept = {};
  try { dept = JSON.parse((lists.exists && lists.data().data) || "{}")._dept_ppl || {}; } catch (e) {}
  const members = new Map();
  mem.docs.forEach(d => members.set(d.id, { mail: d.id, name: d.data().name || "", role: d.data().role || "member" }));
  // a name picked by the member ("אני:" — meta/me-<mail>) when the manager did not set one
  const noName = [...members.values()].filter(m => !m.name);
  if (noName.length) {
    const snaps = await db.getAll(...noName.map(m => db.doc("meta/me-" + m.mail)));
    snaps.forEach((s, i) => { if (s.exists && s.data().name) noName[i].name = s.data().name; });
  }
  teamCache = { members, dept }; teamAt = Date.now();
  return teamCache;
}

const WEBPUSH = { headers: { Urgency: "high", TTL: String(24 * 3600) } };
// send, then note on each device how it went (the app shows it: "פוש אחרון נשלח…" / why it failed); forget removed devices
/* the Android app (APK) gets the phone's own notification, in one of its kinds ("channels": urgent / tasks / reminders /
   events / updates — each person can set each one's sound in the phone); a browser gets the data, and its service worker shows it */
function forDevice(s) {
  if (s.plat !== "android") return s.msg;
  const d = s.msg.data || {};
  return { token: s.msg.token, data: d, android: { priority: "high",
    notification: { title: String(d.title || ""), body: String(d.body || ""), channelId: s.ch || "tasks", tag: String(d.tag || "ogg") } } };
}
async function sendAll(sends) {
  if (!sends.length) return;
  const res = await getMessaging().sendEach(sends.map(forDevice));
  await Promise.all(res.responses.map((r, i) => {
    const code = r.error && r.error.code, ref = sends[i].ref;
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") return ref.delete().catch(() => {});
    if (r.error) logger.warn("push failed", code);
    const st = { lastAt: FieldValue.serverTimestamp(), lastOk: !r.error, lastErr: code || "" };
    return Promise.all([
      ref.set({ ...st, lastTitle: String(sends[i].msg.data.title || "").slice(0, 80) }, { merge: true }).catch(() => {}),
      // the team list shows it too (📱 next to the name): when the last push went to this person, and whether it got through
      // update() — never set(): writing would create a members document, i.e. give access to someone no longer in the team
      sends[i].mail ? db.doc("members/" + sends[i].mail).update({ pushAt: st.lastAt, pushOk: st.lastOk, pushErr: st.lastErr }).catch(() => {}) : null,
    ]);
  }));
}
// how many devices a member has push on — kept on members/<mail>.pushDevices for the team list
async function countDevices(mail) {
  if (!mail) return;
  const n = (await db.collection("push").where("mail", "==", mail).get()).size;
  await db.doc("members/" + mail).update({ pushDevices: n }).catch(() => {});   // only an existing member (see sendAll)
}

const AUTO_REOPEN = /^נפתחה מחדש — האירוע ביומן/;
async function staleReopen(before, after, writer) {
  if (!before) return false;
  const had = new Set((before.log || []).map(l => l && l.id)), fresh = (after.log || []).filter(l => l && !had.has(l.id));
  if (!fresh.length || !fresh.every(l => l.sys && AUTO_REOPEN.test(String(l.text || "")))) return false;
  const done = x => x.status === "הושלמה";
  if (!(done(before) && !done(after))) return true;                     // already open: only a repeated automatic line
  if (!after.eventId) return false;
  const ev = await db.doc("events/" + after.eventId).get().catch(() => null);
  if (!ev || !ev.exists) return false;
  const e = ev.data(), open = ((e.stat || [])[0] || "פתוח") !== "נסגר";
  return !open || String(e._by || "").toLowerCase() !== writer;
}

exports.taskPush = onDocumentWritten({ document: "meta/{doc}", region: REGION, database: DATABASE }, async ev => {
  const before = ev.data.before.exists ? ev.data.before.data() : null;
  const after = ev.data.after.exists ? ev.data.after.data() : null;
  if (ev.params.doc.startsWith("me-")) return replyPush(ev.params.doc.slice(3), before, after);
  if (!ev.params.doc.startsWith("task-")) return;
  const writer = String((after && after._by) || (before && before._by) || "").toLowerCase();
  if (!writer) return;
  if (before && after && JSON.stringify(clean(before)) === JSON.stringify(clean(after)) && !!before._del === !!after._del) return;

  // a phone that reopened the task only because its own copy of the event looked open (an app older than 4.02, whose event arrived
  // before the task's update, or a copy left from before the task was completed): no message. The one who really reopened the
  // event is also the last one who wrote it; a second copy of the same automatic line is never news.
  if (after && !after._del && await staleReopen(before, after, writer)) return;

  const tokens = await db.collection("push").get();
  if (tokens.empty) return;
  const { members, dept } = await team();
  const whoOf = mail => { const m = members.get(mail); return (m && m.name) || mail.split("@")[0]; };
  const who = whoOf(writer), t = (after && !after._del ? after : before) || {};
  const tid = String(t.id || ev.params.doc.slice(5));

  // what each person turned off in settings → 🔔 התראות (meta/me-<mail>.notifOff)
  const off = await notifOffOf([...new Set(tokens.docs.map(d => String(d.data().mail || "").toLowerCase()).filter(Boolean))]);
  // one message per device (each device keeps its own "every task of the team" setting for managers)
  const sends = [];
  tokens.docs.forEach(d => {
    const p = d.data(), mail = String(p.mail || "").toLowerCase(), m = members.get(mail);
    if (!m || mail === writer || m.role === "viewer" || !p.token) return;
    const R = { mail, name: m.name, dept: (m.name && dept[m.name]) || "", admin: m.role === "admin", all: p.all !== false };
    const no = off.get(mail) || [], news = newsFor(before, after, who, R).filter(n => !no.includes(n.kind));
    if (!news.length) return;
    const body = news.slice(0, 4).map(n => (n.by && n.by !== who ? n.by + ": " : "") + n.text).join("\n") + (news.length > 4 ? "\n…" : "");
    const head = news.some(n => n.kind === "assign" && /הוקצתה/.test(n.text)) ? "הוקצתה לך משימה" : "משימה · " + who;
    // a tag of its own for each message: several changes to one task no longer replace each other on the phone
    const hot = t.prio === "דחופה" || /שבר/.test(String(t.type || "")), ch = hot ? "urgent" : news.some(n => n.kind === "assign") ? "tasks" : "updates";
    sends.push({ ref: d.ref, mail, plat: p.platform, ch, msg: { token: p.token, data: { title: head, body: (t.title || "") + "\n" + body, tag: "ogg-task-" + tid + "-" + Date.now().toString(36), tid }, webpush: WEBPUSH } });
  });
  await sendAll(sends);
});

/* a new event in the log (events/<id> created by someone): to everyone in the team except the one who wrote it, the office
   screen and whoever turned "אירוע חדש ביומן" off — also when the app is closed (before, only an open app noticed).
   An old record that arrives now (a backup loaded, an import) is not news: only events from the last 3 days. */
exports.eventPush = onDocumentWritten({ document: "events/{id}", region: REGION, database: DATABASE }, async ev => {
  const before = ev.data.before.exists ? ev.data.before.data() : null;
  const after = ev.data.after.exists ? ev.data.after.data() : null;
  if (!after || after._del || before) return;
  const when = Date.parse(String(after.when || "")); if (when && Date.now() - when > 3 * 864e5) return;
  const writer = String(after._by || "").toLowerCase();
  const tokens = await db.collection("push").get(); if (tokens.empty) return;
  const { members } = await team();
  const who = ((members.get(writer) || {}).name) || writer.split("@")[0];
  const off = await notifOffOf([...new Set(tokens.docs.map(d => String(d.data().mail || "").toLowerCase()).filter(Boolean))]);
  const what = [(after.type || [])[0], (after.loc || [])[0]].filter(Boolean).join(" · ");
  const body = [what, String(after.title || after.desc || "").slice(0, 90), "נרשם ע\"י " + who].filter(Boolean).join("\n");
  const sends = [];
  tokens.docs.forEach(d => { const p = d.data(), mail = String(p.mail || "").toLowerCase(), m = members.get(mail);
    if (!m || mail === writer || m.role === "viewer" || !p.token || (off.get(mail) || []).includes("ev")) return;
    sends.push({ ref: d.ref, mail, plat: p.platform, ch: (after.type || []).some(x => /תקלה/.test(String(x))) ? "urgent" : "events",
      msg: { token: p.token, data: { title: "אירוע חדש ביומן", body, tag: "ogg-new-" + ev.params.id, open: "ogglog://open?event=" + ev.params.id }, webpush: WEBPUSH } }); });
  await sendAll(sends);
});
/* the morning reminder, from the server (07:00): each person gets the open tasks due today that are theirs (assigned to them or
   their department, or opened by them) — whatever version of the app they have. Not for a task they already have a 🔔
   reminder on (that one comes by itself), nor one whose bell they turned off for that date, nor if "תזכורות" is off.
   A manager (with "every task of the team" on that device) gets all of the team's tasks due today. */
exports.dueMorning = onSchedule({ schedule: "0 7 * * *", region: REGION, timeZone: "Asia/Jerusalem" }, async () => {
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Jerusalem" }).format(new Date());
  const due = (await db.collection("meta").where("due", "==", today).get()).docs
    .filter(d => d.id.startsWith("task-") && !d.data()._del && d.data().status !== "הושלמה" && !d.data().priv).map(d => d.data());
  if (!due.length) return;
  const tokens = await db.collection("push").get(); if (tokens.empty) return;
  const { members, dept } = await team();
  const mails = [...new Set(tokens.docs.map(d => String(d.data().mail || "").toLowerCase()).filter(Boolean))];
  const [meSnaps, prSnaps] = await Promise.all([db.getAll(...mails.map(x => db.doc("meta/me-" + x))), db.getAll(...mails.map(x => db.doc("private/" + x)))]);
  const per = new Map();
  mails.forEach((mail, i) => { const m = members.get(mail); if (!m || m.role === "viewer") return;
    const me = meSnaps[i].exists ? meSnaps[i].data() : {}; if (Array.isArray(me.notifOff) && me.notifOff.includes("rem")) return;
    const has = new Set((Array.isArray(me.reminders) ? me.reminders : []).map(r => r && r.tid));
    let skip = {}; try { const sp = JSON.parse((prSnaps[i].exists && prSnaps[i].data().syncPrefs) || "{}"); skip = JSON.parse((sp["ogg-rem-skip"] || {}).v || "{}") || {}; } catch (e) {}
    const R = { mail, name: m.name, dept: (m.name && dept[m.name]) || "" };
    const ok = t => !has.has(t.id) && skip[t.id] !== t.due;
    const mine = due.filter(t => (isMine(t, R) || openedBy(t, R)) && ok(t)), team_ = m.role === "admin" ? due.filter(ok) : mine;
    if (team_.length) per.set(mail, { mine, all: team_ }); });
  const sends = [];
  tokens.docs.forEach(d => { const p = d.data(), mail = String(p.mail || "").toLowerCase(), P = per.get(mail); if (!P || !p.token) return;
    const mine = p.all !== false ? P.all : P.mine; if (!mine.length) return;                // the manager's device setting decides: all, or only theirs
    const body = mine.slice(0, 5).map(t => "• " + (t.no ? "#" + t.no + " " : "") + (t.title || "משימה")).join("\n") + (mine.length > 5 ? "\n…ועוד " + (mine.length - 5) : "");
    sends.push({ ref: d.ref, mail, plat: p.platform, ch: "reminders", msg: { token: p.token, data: { title: "🔔 להיום: " + (mine.length === 1 ? "משימה אחת" : mine.length + " משימות"), body,
      tag: "ogg-task-today-" + today, tid: mine.length === 1 ? String(mine[0].id) : "" }, webpush: WEBPUSH } }); });
  await sendAll(sends);
});
// settings → 🔔 התראות: the kinds each person turned off (assign / update / status / edit / off / fb / rem / ev)
async function notifOffOf(mails) {
  const m = new Map(); if (!mails.length) return m;
  const snaps = await db.getAll(...mails.map(x => db.doc("meta/me-" + x)));
  snaps.forEach((s, i) => { const a = s.exists && s.data().notifOff; if (Array.isArray(a)) m.set(mails[i], a); });
  return m;
}

// a manager answered a feedback (meta/me-<mail>.fbReplies grew): tell that person's devices
async function replyPush(mail, before, after) {
  const was = new Set(((before && before.fbReplies) || []).map(r => r && r.id));
  const fresh = ((after && after.fbReplies) || []).filter(r => r && !was.has(r.id));
  if (!fresh.length) return;
  if (Array.isArray(after.notifOff) && after.notifOff.includes("fb")) return;
  const tokens = await db.collection("push").where("mail", "==", mail).get();
  const r = fresh[fresh.length - 1];
  await sendAll(tokens.docs.filter(d => d.data().token).map(d => ({ ref: d.ref, mail, plat: d.data().platform, ch: "updates", msg: { token: d.data().token,
    data: { title: "תשובה למשוב שלך" + (r.by ? " · " + r.by : ""), body: String(r.text || ""), tag: "ogg-fbr" }, webpush: WEBPUSH } })));
}

// "שלח לי פוש לבדיקה" in the app: the device writes push/<token>.test — send it a test message
exports.pushTest = onDocumentWritten({ document: "push/{tok}", region: REGION, database: DATABASE }, async ev => {
  const before = ev.data.before.exists ? ev.data.before.data() : null;
  const after = ev.data.after.exists ? ev.data.after.data() : null;
  // a device was added or removed: recount that person's devices
  // (also when the app re-registers on opening: _upd changes — the server's own notes don't touch _upd)
  const stamp = x => x && x._upd && x._upd.toMillis ? x._upd.toMillis() : 0;
  if (!before || !after || before.mail !== after.mail || stamp(before) !== stamp(after)) {
    await countDevices(String((after && after.mail) || (before && before.mail) || "").toLowerCase());
    if (before && after && before.mail) await countDevices(String(before.mail).toLowerCase());
  }
  if (!after || !after.test || !after.token || (before && before.test === after.test)) return;
  await sendAll([{ ref: ev.data.after.ref, mail: String(after.mail || "").toLowerCase(), plat: after.platform, ch: "tasks", msg: { token: after.token,
    data: { title: "בדיקה", body: "התראות פוש עובדות במכשיר הזה ✅", tag: "ogg-test", test: "1" }, webpush: WEBPUSH } }]);
});

/* "🚀 פרסם לכולם" (in the beta, managers): a manager writes board/_release {state:"requested"} — the site branch gets one new
   commit whose root files are the beta's (same file contents, so nothing is re-uploaded). GitHub Pages then publishes it.
   GH_TOKEN: a GitHub fine-grained token for this repository only, "Contents: read and write", kept as a Firebase secret. */
const GH_TOKEN = defineSecret("GH_TOKEN");
const REPO = "ohadavraham85/ogg-event-log", SITE_BRANCH = "claude/magical-bell-qcwse4";
exports.release = onDocumentWritten({ document: "board/_release", region: REGION, database: DATABASE, secrets: [GH_TOKEN] }, async ev => {
  const after = ev.data.after.exists ? ev.data.after.data() : null;
  if (!after || after.state !== "requested") return;
  const ref = ev.data.after.ref, by = String(after._by || "").toLowerCase();
  const done = (state, msg, extra) => ref.set({ state, msg: String(msg || "").slice(0, 300), at: FieldValue.serverTimestamp(), ...(extra || {}) }, { merge: true });
  const m = await db.doc("members/" + by).get();
  if (!m.exists || m.data().role !== "admin") return done("error", "רק מנהל יכול לפרסם");
  try {
    const gh = async (method, path, body) => {
      const r = await fetch("https://api.github.com/repos/" + REPO + path, { method, body: body ? JSON.stringify(body) : undefined,
        headers: { Authorization: "Bearer " + GH_TOKEN.value(), Accept: "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "ogg-release" } });
      const j = await r.json().catch(() => ({}));
      if (!r.ok) throw new Error("GitHub " + r.status + ": " + (j.message || path));
      return j;
    };
    const head = await gh("GET", "/git/ref/heads/" + SITE_BRANCH);
    const commit = await gh("GET", "/git/commits/" + head.object.sha);
    const tree = await gh("GET", "/git/trees/" + commit.tree.sha + "?recursive=1");
    if (tree.truncated) throw new Error("the file list is too long");
    const beta = tree.tree.filter(e => e.type === "blob" && e.path.startsWith("beta/"));
    const vEntry = beta.find(e => e.path === "beta/version.txt");
    if (!vEntry) throw new Error("no beta to publish");
    const ver = Buffer.from((await gh("GET", "/git/blobs/" + vEntry.sha)).content, "base64").toString().trim();
    const nt = await gh("POST", "/git/trees", { base_tree: commit.tree.sha,
      tree: beta.map(e => ({ path: e.path.slice(5), mode: e.mode, type: "blob", sha: e.sha })) });
    if (nt.sha === commit.tree.sha) return done("done", "כבר אצל כולם", { ver });
    const nc = await gh("POST", "/git/commits", { message: "release " + ver + " (from beta, by " + by + ")", tree: nt.sha, parents: [head.object.sha] });
    await gh("PATCH", "/git/refs/heads/" + SITE_BRANCH, { sha: nc.sha });
    logger.info("released", ver, "by", by);
    await done("done", "", { ver });
  } catch (e) { logger.error("release failed", e.message); await done("error", e.message); }
});

/* 🔔 reminders: every 5 minutes, the people whose earliest reminder (meta/me-<mail>.remNext) is due get a push; sent ones are removed,
   a repeating one (rep: d / w / m) moves on to its next time — the same hour in Israel (summer / winter time included) */
const ilOff = ms => { const s = new Date(ms).toLocaleString("en-US", { timeZone: "Asia/Jerusalem", hourCycle: "h23" });
  return Date.parse(s + " UTC") - Math.floor(ms / 1000) * 1000; };
function nextAt(at, rep, now) {
  const d = new Date(at + ilOff(at)); let n = 0;                       // Israel wall-clock time, kept as UTC fields
  while (d.getTime() - ilOff(at) <= now && n++ < 2000) {
    if (rep === "d") d.setUTCDate(d.getUTCDate() + 1); else if (rep === "w") d.setUTCDate(d.getUTCDate() + 7);
    else if (rep === "m") d.setUTCMonth(d.getUTCMonth() + 1); else return 0;
  }
  const guess = d.getTime() - ilOff(at); return d.getTime() - ilOff(guess);
}
exports.remindTick = onSchedule({ schedule: "every 5 minutes", region: REGION, timeZone: "Asia/Jerusalem" }, async () => {
  const now = Date.now();
  const q = await db.collection("meta").where("remNext", "<=", now).get();
  for (const d of q.docs) {
    if (!d.id.startsWith("me-")) continue;
    const mail = d.id.slice(3);
    let R = (Array.isArray(d.data().reminders) ? d.data().reminders : []).filter(r => r && r.at);
    // a reminder on a task that was completed or deleted since is dropped — not sent, and a repeating one stops
    // (a personal task, "p:…", lives only on the phone: it is kept)
    const tids = [...new Set(R.filter(r => r.at <= now && r.tid && !String(r.tid).startsWith("p:")).map(r => String(r.tid)))];
    if (tids.length) {
      const docs = await db.getAll(...tids.map(t => db.doc("meta/task-" + t))).catch(() => []);
      const closed = new Set(docs.filter(x => x.exists && (x.data()._del || x.data().status === "הושלמה")).map(x => String(x.id).slice(5)));
      if (closed.size) R = R.filter(r => !closed.has(String(r.tid)));
    }
    const due = R.filter(r => r.at <= now), rest = R.filter(r => r.at > now)
      .concat(due.filter(r => r.rep).map(r => ({ ...r, at: nextAt(r.at, r.rep, now) })).filter(r => r.at > now));
    const no = d.data().notifOff;
    if (due.length && !(Array.isArray(no) && no.includes("rem"))) {
      const tokens = await db.collection("push").where("mail", "==", mail).get(), sends = [];
      // up to three ring one by one; more (the daily 07:00 bells) come as one notification that lists them
      const msgs = due.length <= 3
        ? due.map(r => ({ title: "🔔 תזכורת", body: String(r.title || "משימה"), tag: "ogg-task-" + r.tid, tid: String(r.tid || "") }))
        : [{ title: "🔔 " + due.length + " משימות פתוחות", body: due.slice(0, 8).map(r => String(r.title || "משימה")).join("\n") + (due.length > 8 ? "\nועוד " + (due.length - 8) : ""),
             tag: "ogg-task-day", open: "ogglog://open?view=Tasks&mine=1" }];
      tokens.docs.forEach(t => { if (!t.data().token) return;
        msgs.forEach(data => sends.push({ ref: t.ref, mail, plat: t.data().platform, ch: "reminders", msg: { token: t.data().token, data, webpush: WEBPUSH } })); });
      await sendAll(sends);
    }
    await d.ref.update({ reminders: rest, remNext: rest.length ? Math.min(...rest.map(r => r.at)) : null }).catch(() => {});
  }
});
