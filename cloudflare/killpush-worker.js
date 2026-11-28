/**
 * Family Remote Support — Phase 14: kill-push tier (Cloudflare Worker).
 *
 * ⛔ POSTURE CHANGE (2026-10-31, post-M10 Owner quota directive): DORMANT —
 * the every-minute Cron Trigger is REMOVED (wrangler.toml `crons = []`, kept
 * explicit so every deploy re-syncs to zero triggers). The Owner ordered:
 * Firestore read/write only when the user acts; requests only from the app;
 * zero requests from the sandbox. The auto-polling tiers (sandbox 5 s —
 * observed running as TWO instances ≈ 69k read attempts/day — this Worker's
 * 1,440 queries/day, GH Actions' 288/day) together far exceeded the
 * 50,000/day free read quota → the recurring evening RESOURCE_EXHAUSTED
 * errors. The Worker stays deployed, secrets intact, as an ON-DEMAND sweeper.
 * RE-ARM: set crons = ["* * * * *"] in wrangler.toml and push to main.
 *
 * It runs the SAME sweep as scripts/fcm-kill-push.mjs (the proven Node
 * implementation):
 *
 *   1. Firestore runQuery: supportSessions where status == "REQUESTED"
 *   2. keep only FRESH asks (respondDeadline still in the future, requested
 *      within the last 10 min, not already pushed)
 *   3. look up the recipient's registered tokens in fcmTokens
 *   4. send a high-priority FCM notification per token — the OS itself
 *      displays it while the app process is dead (no process code needed)
 *   5. mark killPushSentAt / killPushStatus (idempotent) and delete
 *      UNREGISTERED tokens (dead registry entries)
 *
 * Triggers:
 *   - POST /sweep with "Authorization: Bearer <KILL_TOKEN>" — ON-DEMAND
 *     manual/diagnostic sweep. (A helper-app call right after session
 *     creation remains a documented future option with its bearer-token-
 *     in-APK trade-off — see worklog §70 finding 2 / §75.)
 *   - GET /health — open liveness + last sweep summary (never any secret).
 *
 * v2 (Architecture Redefinition, Phase 2 — Owner-approved D1–D7, worklog
 * §117): the trust tier gains everything the security rules cannot express
 * (the "Worker Doctrine", ADR-02):
 *   - POST /claim        — B1: pairing redemption as a server-side, hashed,
 *     rate-limited transaction (per-invite durable claimAttempts ≤ 5 +
 *     per-uid best-effort ≤ 20/h). Errors: 404/400/401/409/410/429.
 *   - POST /purge        — B6: physically deletes ONLY retention-expired
 *     locationHistory (already invisible to every reader) — ≤ 200/pass.
 *   - POST /deleteAccount — B13: 24 h grace marker + resumable cascade
 *     (access kill → own-data delete → history pages → user doc LAST);
 *     the cascade is driven by the 15-min sweep.
 *   - POST /notify       — B3: push bookkeeping moved OFF the session doc
 *     into supportSessions/{id}/delivery/{event} (claim = doc create with
 *     an exists=false precondition; one push per event, no dupes).
 *   - /sweep             — B5: guest relationships past their window are
 *     flipped EXPIRED (≤ 20/pass); zombie sessions capped 10/pass.
 * Cron cadences (ADR-06, approved): sweep every 15 min (96/day) +
 * purge every 6 h (4/day) — bounded, indexed, single-pass work; a fraction
 * of the retired 1,440/day posture that exhausted quota.
 *
 * Auth posture (Owner decision, Phase 14): start with a simple shared token;
 * a stricter per-caller scheme can be added later without touching the sweep.
 *
 * Zero dependencies: SA JWT → OAuth access token via Web Crypto (RS256),
 * Firestore REST v1, FCM HTTP v1 — identical endpoints, message shape and
 * constants as the Node implementation, so the two tiers can never drift.
 *
 * Runtime Secrets (set once via the REST secrets API — they survive deploys):
 *   FIREBASE_SA_JSON  full Firebase service-account JSON (client_email,
 *                     private_key, project_id are used)
 *   KILL_TOKEN        shared bearer token for POST /sweep
 */

const CHANNEL_ID = "support_session_requests";
/** Only asks requested within this window are pushed (stale ones are noise). */
const FRESH_WINDOW_MILLIS = 10 * 60 * 1000;

// v0.21.0 (audit) — CROSS-TIER IDEMPOTENCY. Three sweep tiers (sandbox 5 s,
// this Worker 60 s, GitHub Actions 5 min) used to race check-then-send-then-
// mark: two tiers reading the same second BOTH sent → duplicate high-
// priority notifications. Each tier now CLAIMS the doc first with an
// optimistic-concurrency precondition (currentDocument.updateTime from the
// read): exactly one claim can win, and only the winner sends.
const CLAIM_TTL_MILLIS = 5 * 60 * 1000;
/** v0.21.0 (audit): free-plan subrequest ceiling is 50/invocation; a fresh
 * doc costs ≤9 (claim + token query + ≤3 sends + ≤3 deletes + mark), so a
 * hard cap of 4 docs/pass keeps the worst case at 37 + the initial query. */
const MAX_DOCS_PER_SWEEP = 4;
/** v0.21.0 (audit): stale REQUESTED docs (deadline long over) are lazily
 * EXPIRED by the sweep itself — they used to be re-fetched by all 1,440
 * daily sweeps forever (read cost + notification-bombing surface). */
const EXPIRE_GRACE_MILLIS = 60 * 1000;

// v2 (Phase 2) constants — the frozen transition-contract table (T1–T6,
// WORKFLOW_STATE_MACHINES.md §7).
/** T1: per-invite durable redemption attempts (claimAttempts counter on the
 * invitation doc — the hard brute-force fence; the 20-hex token is 80 bits). */
const CLAIM_MAX_ATTEMPTS_PER_INVITE = 5;
/** T1: per-uid best-effort hourly limiter (in-isolate map — Workers have no
 * KV binding in this deployment; durable state lives in the invitation doc). */
const CLAIM_MAX_PER_UID_PER_HOUR = 20;
/** T3: zombie ACTIVE flips per pass (lazy client expiry also covers these). */
const MAX_ZOMBIE_FLIPS_PER_SWEEP = 10;
/** T2: guest relationship EXPIRED label flips per pass. */
const MAX_GUEST_FLIPS_PER_SWEEP = 20;
/** T4: purge deletes ≤ 200 retention-expired history docs per pass, with a
 * 5-minute skew margin on the retention boundary. */
const MAX_PURGE_PER_PASS = 200;
const PURGE_SKEW_MILLIS = 5 * 60 * 1000;
/** T5: account deletion grace window (typed confirm client-side; the marker
 * is worker-writable only — rules' users hasOnly list excludes it). */
const DELETION_GRACE_MILLIS = 24 * 60 * 60 * 1000;
const DELETION_HIST_PAGE_SIZE = 30;
const DELETION_FLIPS_PER_PASS = 20;

// ---------------------------------------------------------------------------
// Per-isolate state (best effort — isolates may restart at any time)
// ---------------------------------------------------------------------------

let _sa = null; // parsed service account
let _cachedToken = null; // { value, expSec }
const last = { at: null, ok: null, summary: "not run yet" };
let inFlight = false;

// v2: a global subrequest meter — the free plan allows 50 fetch subrequests
// per invocation; every Firestore/FCM/OAuth call goes through f() so each pass
// can stop gracefully (bounded work) instead of blowing the platform limit.
let subrequests = 0;
async function f(url, opts) {
  if (subrequests >= 48) {
    const e = new Error("subrequest-budget-exhausted");
    e.budget = true;
    throw e;
  }
  subrequests += 1;
  return fetch(url, opts);
}
function isBudgetError(e) {
  return Boolean(e && e.budget);
}

// ---------------------------------------------------------------------------
// Tiny helpers (Web APIs only — no node:crypto in Workers)
// ---------------------------------------------------------------------------

function bytesToB64url(bytes) {
  let bin = "";
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  const chunk = 0x8000;
  for (let i = 0; i < arr.length; i += chunk) {
    bin += String.fromCharCode.apply(null, arr.subarray(i, i + chunk));
  }
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function strToBytes(s) {
  return new TextEncoder().encode(s);
}

/** PKCS8 PEM (Google SA "private_key") → ArrayBuffer for crypto.subtle. */
function pemPkcs8ToDer(pem) {
  const b64 = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const bin = atob(b64);
  const der = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) der[i] = bin.charCodeAt(i);
  return der.buffer;
}

/** Constant-time string compare (length leak only — acceptable here). */
function timingSafeEqualStr(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const len = Math.max(a.length, b.length);
  let diff = a.length === b.length ? 0 : 1;
  for (let i = 0; i < len; i++) {
    diff |= (a.charCodeAt(i) || 0) ^ (b.charCodeAt(i) || 0);
  }
  return diff === 0;
}

function fieldGet(fields, name) {
  const v = fields?.[name];
  if (!v) return undefined;
  if ("stringValue" in v) return v.stringValue;
  if ("timestampValue" in v) return new Date(v.timestampValue).getTime();
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("booleanValue" in v) return v.booleanValue;
  return undefined;
}

// ---------------------------------------------------------------------------
// Service account + OAuth (cached access token)
// ---------------------------------------------------------------------------

function loadSa(env) {
  if (_sa) return _sa;
  const raw = env && env.FIREBASE_SA_JSON;
  if (!raw || typeof raw !== "string") {
    throw new Error("secret FIREBASE_SA_JSON is not set");
  }
  const sa = JSON.parse(raw);
  if (!sa.client_email || !sa.private_key || !sa.project_id) {
    throw new Error("FIREBASE_SA_JSON is missing client_email/private_key/project_id");
  }
  _sa = sa;
  return sa;
}

async function getAccessToken(env) {
  const now = Math.floor(Date.now() / 1000);
  if (_cachedToken && _cachedToken.expSec - 120 > now) {
    return _cachedToken.value;
  }
  const sa = loadSa(env);
  const header = bytesToB64url(strToBytes(JSON.stringify({ alg: "RS256", typ: "JWT" })));
  const claims = {
    iss: sa.client_email,
    // FCM send + Firestore read/write in one assertion.
    scope:
      "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  };
  const payload = bytesToB64url(strToBytes(JSON.stringify(claims)));
  const unsigned = `${header}.${payload}`;
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemPkcs8ToDer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, strToBytes(unsigned));
  const assertion = `${unsigned}.${bytesToB64url(sig)}`;
  const res = await f("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }).toString(),
  });
  const j = await res.json();
  if (!res.ok || !j.access_token) {
    throw new Error(`OAuth token failed: ${res.status} ${JSON.stringify(j).slice(0, 300)}`);
  }
  _cachedToken = { value: j.access_token, expSec: now + Number(j.expires_in || 3600) };
  return j.access_token;
}

async function authHeaders(env, extra = {}) {
  const token = await getAccessToken(env);
  return { Authorization: `Bearer ${token}`, ...extra };
}

// ---------------------------------------------------------------------------
// Firestore REST (SA bypasses security rules — it is the admin path)
// ---------------------------------------------------------------------------

const fsBase = (sa) =>
  `https://firestore.googleapis.com/v1/projects/${sa.project_id}/databases/default/documents`;

/** v2: generic single-field query — EQUAL (legacy shape), a range op, an
 * optional limit and optional collection-group scope (allDescendants).
 * [value] must be a PRE-WRAPPED Firestore Value ({stringValue}|{timestampValue}).
 * Single-field automatic indexes serve every variant (including collection
 * groups — Firestore reuses automatic indexes for them). NDJSON-tolerant. */
async function queryDocs(env, collectionId, fieldPath, op, value, opts = {}) {
  const sa = loadSa(env);
  const q = {
    from: [{ collectionId, allDescendants: Boolean(opts.allDescendants) }],
    where: {
      fieldFilter: { field: { fieldPath }, op, value },
    },
  };
  if (opts.limit) q.limit = opts.limit;
  const res = await f(`${fsBase(sa)}:runQuery`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ structuredQuery: q }),
  });
  if (!res.ok) {
    throw new Error(`runQuery ${collectionId}: ${res.status} ${(await res.text()).slice(0, 300)}`);
  }
  const text = await res.text();
  let rows;
  try {
    rows = JSON.parse(text);
  } catch {
    // NDJSON fallback: parse line by line, skipping blank/keepalive lines.
    rows = [];
    for (const line of text.split("\n")) {
      const t = line.trim();
      if (!t) continue;
      try {
        rows.push(JSON.parse(t));
      } catch {
        /* skip malformed fragment */
      }
    }
  }
  return rows
    .filter((r) => r.document)
    .map((r) => ({
      id: r.document.name.split("/").pop(),
      name: r.document.name,
      updateTime: r.document.updateTime || null,
      fields: r.document.fields || {},
    }));
}

/** Legacy single-equality helper (identical semantics as before v2). */
async function queryWhere(env, collectionId, fieldPath, value) {
  return queryDocs(env, collectionId, fieldPath, "EQUAL", { stringValue: value });
}

async function patchDoc(env, docPath, fields, maskPaths) {
  const sa = loadSa(env);
  const mask = maskPaths.map((p) => `updateMask.fieldPaths=${encodeURIComponent(p)}`).join("&");
  const res = await f(`${fsBase(sa)}/${docPath}?${mask}`, {
    method: "PATCH",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ fields }),
  });
  if (!res.ok) {
    throw new Error(`patch ${docPath}: ${res.status} ${(await res.text()).slice(0, 300)}`);
  }
  return res.json();
}

async function deleteDoc(env, docPath) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}/${docPath}`, {
    method: "DELETE",
    headers: await authHeaders(env),
  });
  if (!res.ok && res.status !== 404) {
    throw new Error(`delete ${docPath}: ${res.status} ${(await res.text()).slice(0, 200)}`);
  }
}

/** v0.45.0 (audit P1) — GET one document (or null when missing). */
async function getDoc(env, docPath) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}/${docPath}`, {
    headers: await authHeaders(env),
  });
  if (res.status === 404) {
    try { await res.text(); } catch { /* ignore */ }
    return null;
  }
  if (!res.ok) {
    throw new Error(`get ${docPath}: ${res.status} ${(await res.text()).slice(0, 300)}`);
  }
  const doc = await res.json();
  return {
    id: doc.name ? doc.name.split("/").pop() : docPath.split("/").pop(),
    name: doc.name || docPath,
    updateTime: doc.updateTime || null,
    fields: doc.fields || {},
  };
}

// ---------------------------------------------------------------------------
// v2 (Phase 2) — trust-tier helpers: SHA-256, REST transactions, delivery
// bookkeeping (B3), collection listing, field delete.
// ---------------------------------------------------------------------------

const ts = (millis) => ({ timestampValue: new Date(millis ?? Date.now()).toISOString() });
const str = (s) => ({ stringValue: String(s) });

/** v2 (B1 fix): SHA-256 hex digest of a string (Web Crypto only). */
async function sha256Hex(s) {
  const buf = new Uint8Array(await crypto.subtle.digest("SHA-256", strToBytes(s)));
  let hex = "";
  for (const b of buf) hex += b.toString(16).padStart(2, "0");
  return hex;
}

async function beginTx(env) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}:beginTransaction`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ options: { readWrite: {} } }),
  });
  if (!res.ok) {
    throw new Error(`beginTransaction: ${res.status} ${(await res.text()).slice(0, 200)}`);
  }
  return (await res.json()).session;
}

async function getDocInTx(env, docPath, tx) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}/${docPath}?transaction=${encodeURIComponent(tx)}`, {
    headers: await authHeaders(env),
  });
  if (res.status === 404) {
    try { await res.text(); } catch { /* ignore */ }
    return null;
  }
  if (!res.ok) {
    throw new Error(`tx get ${docPath}: ${res.status}`);
  }
  const doc = await res.json();
  // A miss inside a transaction returns { missing: { ... } }; a hit returns
  // { found: { fields, createTime, updateTime } }.
  if (!doc.found) return null;
  return {
    id: doc.name ? doc.name.split("/").pop() : docPath.split("/").pop(),
    name: doc.name || `${fsBase(sa)}/${docPath}`,
    updateTime: doc.found.updateTime || null,
    fields: doc.found.fields || {},
  };
}

async function commitTx(env, tx, writes) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}:commit`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ transaction: tx, writes }),
  });
  if (!res.ok) {
    const body = await res.text();
    const e = new Error(`commit: ${res.status} ${body.slice(0, 200)}`);
    e.conflict = res.status === 409 || /ALREADY_EXISTS|CONFLICT/i.test(body);
    throw e;
  }
  return res.json();
}

/** documents:commit WITHOUT a transaction (plain writes). */
async function commitWrites(env, writes) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}:commit`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ writes }),
  });
  if (!res.ok) {
    throw new Error(`commit: ${res.status} ${(await res.text()).slice(0, 200)}`);
  }
  return res.json();
}

/** v2: delete named fields off a document (write.update + updateMask). */
async function deleteFields(env, docPath, fieldNames) {
  const sa = loadSa(env);
  await commitWrites(env, [
    {
      update: { name: `${fsBase(sa)}/${docPath}`, fields: {} },
      updateMask: { fieldPaths: fieldNames },
    },
  ]);
}

/** v2: create a document at an explicit path (documents:create). */
async function createDoc(env, docPath, fields) {
  const sa = loadSa(env);
  const res = await f(`${fsBase(sa)}/${docPath}`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ fields }),
  });
  if (!res.ok) {
    throw new Error(`create ${docPath}: ${res.status} ${(await res.text()).slice(0, 200)}`);
  }
  return res.json();
}

/** v2: list one page of a (sub)collection. Returns { docs, nextPageToken }. */
async function listCollection(env, collectionPath, pageToken, pageSize) {
  const sa = loadSa(env);
  let url = `${fsBase(sa)}/${collectionPath}?pageSize=${pageSize || 100}`;
  if (pageToken) url += `&pageToken=${encodeURIComponent(pageToken)}`;
  const res = await f(url, { headers: await authHeaders(env) });
  if (!res.ok) {
    throw new Error(`list ${collectionPath}: ${res.status} ${(await res.text()).slice(0, 200)}`);
  }
  const page = await res.json();
  const docs = (page.documents || []).map((d) => ({
    id: d.name.split("/").pop(),
    relPath: d.name.split("/documents/")[1],
    name: d.name,
    fields: d.fields || {},
  }));
  return { docs, nextPageToken: page.nextPageToken || null };
}

// ---------------------------------------------------------------------------
// v2 (Phase 2, B3) — delivery bookkeeping (supportSessions/{id}/delivery).
// The CLAIM is the doc-create itself: documents.create with the
// currentDocument.exists=false precondition can land exactly once; the
// winner PATCHes status to sent:N/total (or deletes the doc on total
// send-failure so a later retry can re-claim — same recovery the old
// claim-TTL model offered). Legacy killPushSentAt fields on pre-v2 docs
// are still honored (compat: those asks never re-push).
// ---------------------------------------------------------------------------

async function deliveryExists(env, sessionId, eventId) {
  const doc = await getDoc(env, `supportSessions/${sessionId}/delivery/${eventId}`);
  return doc !== null;
}

async function claimDelivery(env, sessionId, eventId, kind) {
  const sa = loadSa(env);
  const res = await f(
    `${fsBase(sa)}/supportSessions/${sessionId}/delivery/${eventId}?currentDocument.exists=false`,
    {
      method: "POST",
      headers: await authHeaders(env, { "Content-Type": "application/json" }),
      body: JSON.stringify({
        fields: {
          event: str(eventId),
          kind: str(kind || "sweep"),
          status: str("claimed"),
          claimedAt: ts(),
        },
      }),
    }
  );
  if (res.ok) return true;
  if (res.status === 409 || res.status === 400) {
    // 409: already exists (another tier claimed it). 400: Firestore rejects
    // preconditions on some doc shapes — either way this tier does not own it.
    try { await res.text(); } catch { /* ignore */ }
    return false;
  }
  throw new Error(`delivery claim: ${res.status}`);
}

async function markDelivery(env, sessionId, eventId, statusText) {
  try {
    await patchDoc(
      env,
      `supportSessions/${sessionId}/delivery/${eventId}`,
      { status: str(statusText), sentAt: ts() },
      ["status", "sentAt"]
    );
  } catch { /* delivery happened; the claim itself prevents duplicates */ }
}

// ---------------------------------------------------------------------------
// v2 (Phase 2, T5) — account-deletion cascade (resumable, subrequest-bounded).
// Stage order is the privacy boundary (MIGRATION_AND_COMPATIBILITY_PLAN §6):
//   A. kill access: own-side relationships → REVOKED (honest terminal the
//      counterpart sees), open sessions → ENDED(endedBy=uid);
//   B. delete own data: presence, fcmTokens, liveLocations, placeAlerts;
//   C. page through users/{uid}/locationHistory (30/pass, cursor persisted
//      on the user doc — the marker doc outlives the cascade by design);
//   D. delete the user doc LAST (the queue query then stops matching).
// Every step is idempotent; a pass that dies mid-way resumes on the next
// 15-minute sweep. Sessions/relationships are SHARED docs — they are ended
// and revoked, never deleted (the counterpart keeps their honest history).
// ---------------------------------------------------------------------------

async function deleteWhere(env, collectionId, fieldPath, uid, kind) {
  const docs = await queryWhere(env, collectionId, fieldPath, uid);
  let n = 0;
  for (const d of docs.slice(0, 30)) {
    try {
      await deleteDoc(env, d.relPath || d.name.split("/documents/")[1] || `${collectionId}/${d.id}`);
      n += 1;
    } catch { /* best effort, re-run next pass */ }
  }
  return { kind, found: docs.length, deleted: n };
}

async function processDeleteQueue(env, summary, log = () => {}) {
  const now = Date.now();
  const users = await queryDocs(
    env, "users", "deletionRequestedAt", "GREATER_OR_EQUAL",
    { timestampValue: new Date(0).toISOString() }, { limit: 5 }
  );
  const due = users.filter((d) => {
    const at = fieldGet(d.fields, "deletionRequestedAt") ?? 0;
    return at > 0 && now - at >= DELETION_GRACE_MILLIS;
  });
  if (due.length === 0) return;

  const u = due[0];
  const uid = u.id;
  const stage = fieldGet(u.fields, "deletionStage") || "requested";
  summary.deletion = { uid, stage };

  // ---- Stage A: kill access (idempotent — re-checked from live state) ----
  const asHelper = await queryWhere(env, "trustedDeviceRelationships", "helperUid", uid);
  const asRecipient = await queryWhere(env, "trustedDeviceRelationships", "recipientUid", uid);
  const seen = new Set();
  const rels = [...asHelper, ...asRecipient].filter((r) => {
    if (seen.has(r.id)) return false;
    seen.add(r.id);
    return true;
  });
  let activeLeft = 0;
  let flipped = 0;
  for (const r of rels) {
    if (fieldGet(r.fields, "status") !== "ACTIVE") continue;
    activeLeft += 1;
    if (flipped >= DELETION_FLIPS_PER_PASS) continue; // next 15-min pass continues
    try {
      await patchDoc(
        env, `trustedDeviceRelationships/${r.id}`,
        { status: str("REVOKED"), revokedAt: ts(), updatedAt: ts() },
        ["status", "revokedAt", "updatedAt"]
      );
      flipped += 1;
      activeLeft -= 1;
    } catch { /* best effort */ }
  }
  if (activeLeft > 0) {
    summary.deletion = { uid, stage: "revoking", activeLeft };
    return; // resumable — remaining flips on the next sweep
  }

  const sess1 = await queryWhere(env, "supportSessions", "helperUid", uid);
  const sess2 = await queryWhere(env, "supportSessions", "recipientUid", uid);
  const seenS = new Set();
  let ended = 0;
  for (const s of [...sess1, ...sess2]) {
    if (seenS.has(s.id)) continue;
    seenS.add(s.id);
    const status = fieldGet(s.fields, "status") || "";
    if (status !== "REQUESTED" && status !== "ACTIVE") continue;
    try {
      await patchDoc(
        env, `supportSessions/${s.id}`,
        { status: str("ENDED"), endedBy: str(uid), endedAt: ts(), updatedAt: ts() },
        ["status", "endedBy", "endedAt", "updatedAt"]
      );
      ended += 1;
    } catch { /* best effort */ }
  }

  if (stage !== "purging") {
    await patchDoc(env, `users/${uid}`, { deletionStage: str("purging") }, ["deletionStage"]);
  }
  summary.deletion = { uid, stage: "purging", relsRevoked: flipped, sessionsEnded: ended };

  // ---- Stage B: delete own data (idempotent; ≤30 per collection/pass) ----
  const manifest = [
    await deleteWhere(env, "devicePresence", "uid", uid, "presence"),
    await deleteWhere(env, "fcmTokens", "uid", uid, "fcmTokens"),
    await deleteWhere(env, "liveLocations", "uid", uid, "liveLocations"),
    await deleteWhere(env, "placeAlerts", "uid", uid, "placeAlerts"),
  ];

  // ---- Stage C: history pages (cursor persisted; 30/pass) ----
  const pageToken = fieldGet(u.fields, "deletionHistPageToken") || null;
  const page = await listCollection(env, `users/${uid}/locationHistory`, pageToken, DELETION_HIST_PAGE_SIZE);
  let histDeleted = 0;
  for (const d of page.docs) {
    try {
      await deleteDoc(env, d.relPath);
      histDeleted += 1;
    } catch { /* best effort */ }
  }
  if (page.nextPageToken) {
    await patchDoc(
      env, `users/${uid}`,
      { deletionHistPageToken: str(page.nextPageToken) },
      ["deletionHistPageToken"]
    );
    summary.deletion = { uid, stage: "purging-history", histDeleted, remaining: true };
    log(`deleteAccount ${uid}: history page purged (${histDeleted}) — more pages remain`);
    return; // next pass continues from the cursor
  }

  // ---- Stage D: the user doc LAST (queue query stops matching) ----
  await deleteDoc(env, `users/${uid}`);
  summary.deletion = {
    uid,
    stage: "deleted",
    relsRevoked: flipped,
    sessionsEnded: ended,
    histDeleted,
    manifest: manifest.map((m) => `${m.kind}:${m.deleted}/${m.found}`).join(","),
  };
  log(`deleteAccount ${uid}: cascade complete — ${JSON.stringify(summary.deletion)}`);
}

// ---------------------------------------------------------------------------
// v2 (Phase 2, T1) — POST /claim: the pairing redemption trust endpoint.
// Mirrors PairingRepo.redeemCode's transaction EXACTLY (same fields, same
// resume path, same guest window, same kind-conflict fences) — but the token
// verification, rate limits and the transition itself live server-side:
// rules can read a doc, but cannot hash, count attempts, or transact.
// Body: { invitationId, token, email? }  Auth: Bearer <Firebase ID token>.
// Error contract (NEW_BACKEND_ARCHITECTURE.md §5/§6):
//   404 not-found · 400 own-code · 401 wrong-token · 409 already-used /
//   kind-conflict · 410 expired · 429 rate-limited (per-invite / per-uid).
// ---------------------------------------------------------------------------

const uidRate = new Map(); // uid -> [ms,...] — best-effort, per-isolate (T1)

function uidRateAllow(uid) {
  const now = Date.now();
  const arr = (uidRate.get(uid) || []).filter((t) => now - t < 3_600_000);
  if (arr.length >= CLAIM_MAX_PER_UID_PER_HOUR) {
    uidRate.set(uid, arr);
    return false;
  }
  arr.push(now);
  uidRate.set(uid, arr);
  return true;
}

async function handleClaim(env, request) {
  subrequests = 0; // v2: per-invocation budget reset
  if (request.method !== "POST") {
    return json({ ok: false, error: "POST required" }, 405);
  }
  const header = request.headers.get("Authorization") || "";
  if (!header.startsWith("Bearer ")) {
    return json({ ok: false, error: "unauthorized" }, 401);
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, error: "bad-json" }, 400);
  }
  const invitationId = String(body.invitationId || "");
  const token = String(body.token || "");
  const claimerEmail = String(body.email || "").slice(0, 320);
  // 12-char current ids (31-glyph alphabet) + 6-char legacy ids.
  if (!/^[a-z0-9]{4,32}$/.test(invitationId) || !/^[0-9a-f]{20}$/.test(token)) {
    return json({ ok: false, error: "bad-request" }, 400);
  }

  let auth;
  try {
    auth = await verifyIdToken(env, header.slice("Bearer ".length).trim());
  } catch (e) {
    return json({ ok: false, error: `auth: ${String(e && e.message ? e.message : e).slice(0, 120)}` }, 401);
  }
  const uid = auth.uid;
  if (!uidRateAllow(uid)) {
    return json({ ok: false, error: "rate-limited-uid" }, 429);
  }

  const inv = await getDoc(env, `pairingInvitations/${invitationId}`);
  if (!inv) return json({ ok: false, error: "not-found" }, 404);
  const inviterUid = fieldGet(inv.fields, "inviterUid") || "";
  if (inviterUid === uid) return json({ ok: false, error: "own-code" }, 400);

  const attempts = fieldGet(inv.fields, "claimAttempts") ?? 0;
  if (attempts >= CLAIM_MAX_ATTEMPTS_PER_INVITE) {
    return json({ ok: false, error: "rate-limited-invite" }, 429);
  }

  const status = fieldGet(inv.fields, "status") || "";
  const alreadyMine = status === "PAIRED" && fieldGet(inv.fields, "claimedBy") === uid;
  if (!alreadyMine && status !== "PENDING") {
    return json({ ok: false, error: status === "CANCELLED" ? "cancelled" : "already-used" }, 409);
  }

  const expiresAt = fieldGet(inv.fields, "expiresAt") ?? 0;
  if (!alreadyMine && expiresAt && expiresAt <= Date.now()) {
    return json({ ok: false, error: "expired" }, 410);
  }

  // Token proof: hash match (v2 shape) OR legacy raw-token equality
  // (pre-v0.21 docs) — exactly the two doc generations in the wild.
  const tokenHash = fieldGet(inv.fields, "tokenHash") || "";
  const rawToken = fieldGet(inv.fields, "token") || "";
  const digest = await sha256Hex(token);
  const tokenOk = (tokenHash && tokenHash === digest) || (rawToken && rawToken === token);
  if (!alreadyMine && !tokenOk) {
    // Durable per-invite counter — the brute-force fence (T1).
    try {
      await patchDoc(
        env, `pairingInvitations/${invitationId}`,
        { claimAttempts: { integerValue: String(attempts + 1) } },
        ["claimAttempts"]
      );
    } catch { /* best effort — the tx below still gates the transition */ }
    return json({ ok: false, error: "wrong-token" }, 401);
  }

  const inviteKind = fieldGet(inv.fields, "kind") || "family";
  const inviterEmail = fieldGet(inv.fields, "inviterEmail") || "";
  const recipientDeviceId = fieldGet(inv.fields, "recipientDeviceId") || "";
  const recipientDeviceModel = fieldGet(inv.fields, "recipientDeviceModel") || "";
  const relId = `${uid}_${inviterUid}`;

  // The atomic transition: begin → re-read BOTH docs in-tx → validate → commit.
  // A concurrent change (client-tx claim racing the Worker claim, a cancel,
  // a re-claim) fails the commit with 409 — exactly the getAfter semantics
  // the rules give the client path.
  const tx = await beginTx(env);
  const invTx = await getDocInTx(env, `pairingInvitations/${invitationId}`, tx);
  const relTx = await getDocInTx(env, `trustedDeviceRelationships/${relId}`, tx);
  if (!invTx) return json({ ok: false, error: "not-found" }, 404);

  const txStatus = fieldGet(invTx.fields, "status") || "";
  const txMine = txStatus === "PAIRED" && fieldGet(invTx.fields, "claimedBy") === uid;
  const txInviterUid = fieldGet(invTx.fields, "inviterUid") || "";
  const txExpires = fieldGet(invTx.fields, "expiresAt") ?? 0;
  const txTokenHash = fieldGet(invTx.fields, "tokenHash") || "";
  const txRawToken = fieldGet(invTx.fields, "token") || "";
  const txKind = fieldGet(invTx.fields, "kind") || "family";
  const txEmail = fieldGet(invTx.fields, "inviterEmail") || "";
  const txDeviceId = fieldGet(invTx.fields, "recipientDeviceId") || "";
  const txDeviceModel = fieldGet(invTx.fields, "recipientDeviceModel") || "";

  if (txInviterUid === uid) return json({ ok: false, error: "own-code" }, 400);
  if (!txMine) {
    if (txStatus !== "PENDING") {
      return json({ ok: false, error: "not-pending" }, 409);
    }
    if (txExpires && txExpires <= Date.now()) {
      return json({ ok: false, error: "expired" }, 410);
    }
    const txOk = (txTokenHash && txTokenHash === digest) || (txRawToken && txRawToken === token);
    if (!txOk) return json({ ok: false, error: "wrong-token" }, 401);
  }

  const existingKind = relTx ? fieldGet(relTx.fields, "kind") || "family" : null;
  // Guest != family — same fence the client and rules enforce (Phase 10).
  if (relTx && txKind === "guest" && existingKind !== "guest") {
    return json({ ok: false, error: "family-exists" }, 409);
  }
  if (relTx && txKind !== "guest" && existingKind === "guest") {
    return json({ ok: false, error: "guest-exists" }, 409);
  }

  const now = Date.now();
  // Client semantics: 2-hour guest window from claim time (rules ceiling 3 h).
  const guestEnds = txKind === "guest" ? now + 2 * 60 * 60 * 1000 : null;

  const writes = [];
  if (!txMine) {
    writes.push({
      update: {
        name: `${fsBase(loadSa(env))}/pairingInvitations/${invitationId}`,
        fields: {
          status: str("PAIRED"),
          claimedBy: str(uid),
          claimedEmail: str(claimerEmail),
          claimedAt: ts(now),
          updatedAt: ts(now),
          // W1 doc-shape parity with the client-tx claim (observable only).
          claimToken: str(token),
        },
      },
      updateMask: {
        fieldPaths: ["status", "claimedBy", "claimedEmail", "claimedAt", "updatedAt", "claimToken"],
      },
      updateTransforms: [{ fieldPath: "claimAttempts", increment: { integerValue: "1" } }],
    });
  }

  if (relTx) {
    const relFields = { status: str("ACTIVE"), updatedAt: ts(now) };
    const relMask = ["status", "updatedAt"];
    if (guestEnds) {
      relFields.guestExpiresAt = ts(guestEnds);
      relMask.push("guestExpiresAt");
    }
    writes.push({
      update: { name: `${fsBase(loadSa(env))}/trustedDeviceRelationships/${relId}`, fields: relFields },
      updateMask: { fieldPaths: relMask },
    });
  } else {
    const relDoc = {
      helperUid: str(uid),
      helperEmail: str(claimerEmail),
      recipientUid: str(txInviterUid),
      recipientEmail: str(txEmail),
      recipientDeviceId: str(txDeviceId),
      recipientDeviceModel: str(txDeviceModel),
      pairKey: str(relId),
      status: str("ACTIVE"),
      kind: str(txKind),
      createdByInvitation: str(invitationId),
      createdAt: ts(now),
      updatedAt: ts(now),
    };
    if (guestEnds) relDoc.guestExpiresAt = ts(guestEnds);
    writes.push({
      update: { name: `${fsBase(loadSa(env))}/trustedDeviceRelationships/${relId}`, fields: relDoc },
    });
  }

  try {
    await commitTx(env, tx, writes);
  } catch (e) {
    if (e.conflict) {
      return json({ ok: false, error: "conflict-retry" }, 409);
    }
    throw e;
  }

  return json({
    ok: true,
    // v2 Phase 7: the full relationship view the client builds its
    // RelationshipView from (no second read of the now-claimed invitation).
    relationship: {
      id: relId,
      status: "ACTIVE",
      kind: txKind,
      helperUid: uid,
      helperEmail: claimerEmail,
      recipientUid: txInviterUid,
      recipientEmail: txEmail,
      recipientDeviceId: txDeviceId,
      recipientDeviceModel: txDeviceModel,
      pairKey: relId,
      guestExpiresAt: guestEnds ? new Date(guestEnds).toISOString() : null,
    },
  });
}

// ---------------------------------------------------------------------------
// v2 (Phase 2, T4) — POST /purge: physically delete ONLY retention-expired
// locationHistory (already invisible to every reader — the rules' retention
// gate denies reads 5 minutes before this boundary). KILL_TOKEN bearer, like
// /sweep. Collection-group query on the single-field automatic index.
// ---------------------------------------------------------------------------

async function runPurge(env) {
  subrequests = 0; // v2: per-invocation budget reset
  const now = Date.now();
  const summary = { scanned: 0, deleted: 0, errors: [] };
  await getAccessToken(env); // broken config fails loudly, like the sweep
  const docs = await queryDocs(
    env, "locationHistory", "retentionExpiresAt", "LESS_THAN",
    { timestampValue: new Date(now - PURGE_SKEW_MILLIS).toISOString() },
    { allDescendants: true, limit: MAX_PURGE_PER_PASS }
  );
  summary.scanned = docs.length;
  for (const d of docs) {
    try {
      await deleteDoc(env, d.relPath || d.name.split("/documents/")[1]);
      summary.deleted += 1;
    } catch (e) {
      if (isBudgetError(e)) break;
      summary.errors.push(`${d.id}: ${String(e && e.message ? e.message : e).slice(0, 120)}`);
    }
  }
  return summary;
}

// ---------------------------------------------------------------------------
// v2 (Phase 2, T5) — POST /deleteAccount: grace marker management (the
// cascade itself is sweep-driven — see processDeleteQueue).
// Body: { action: "request"|"cancel", confirm? }  Auth: Bearer <ID token>.
// "request" requires confirm === "DELETE" (typed confirmation is the client
// UI's job; the Worker re-checks the literal). 24 h grace follows; cancel is
// allowed only while the stage is still "requested" (pre-cascade).
// ---------------------------------------------------------------------------

async function handleDeleteAccount(env, request) {
  subrequests = 0; // v2: per-invocation budget reset
  if (request.method !== "POST") {
    return json({ ok: false, error: "POST required" }, 405);
  }
  const header = request.headers.get("Authorization") || "";
  if (!header.startsWith("Bearer ")) {
    return json({ ok: false, error: "unauthorized" }, 401);
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, error: "bad-json" }, 400);
  }
  const action = String(body.action || "");
  if (action !== "request" && action !== "cancel") {
    return json({ ok: false, error: "bad-action" }, 400);
  }

  let auth;
  try {
    auth = await verifyIdToken(env, header.slice("Bearer ".length).trim());
  } catch (e) {
    return json({ ok: false, error: `auth: ${String(e && e.message ? e.message : e).slice(0, 120)}` }, 401);
  }
  const uid = auth.uid;

  const user = await getDoc(env, `users/${uid}`);
  const stage = user ? fieldGet(user.fields, "deletionStage") || "" : "";
  const requestedAt = user ? fieldGet(user.fields, "deletionRequestedAt") ?? 0 : 0;

  if (action === "request") {
    if (String(body.confirm || "") !== "DELETE") {
      return json({ ok: false, error: "confirmation-required" }, 400);
    }
    if (requestedAt > 0) {
      return json({
        ok: false,
        error: "already-requested",
        graceUntil: new Date(requestedAt + DELETION_GRACE_MILLIS).toISOString(),
      }, 409);
    }
    const fields = { deletionRequestedAt: ts(), deletionStage: str("requested") };
    if (user) {
      await patchDoc(env, `users/${uid}`, fields, ["deletionRequestedAt", "deletionStage"]);
    } else {
      // The profile doc normally exists (created at sign-in); create it if
      // the user never opened the app once after signing up.
      await createDoc(env, `users/${uid}`, fields);
    }
    const graceUntil = new Date(Date.now() + DELETION_GRACE_MILLIS).toISOString();
    return json({ ok: true, graceUntil, graceHours: 24 });
  }

  // cancel — only before the cascade has begun
  if (!requestedAt) return json({ ok: true, cancelled: true }); // idempotent
  if (stage !== "requested") {
    return json({ ok: false, error: "too-late" }, 409);
  }
  await deleteFields(env, `users/${uid}`, ["deletionRequestedAt", "deletionStage", "deletionHistPageToken"]);
  return json({ ok: true, cancelled: true });
}

// ---------------------------------------------------------------------------
// v0.45.0 (audit P1) — Firebase ID-token verification for POST /notify.
//
// The app attaches the CALLER's short-lived Firebase ID token (per-user,
// ~1 h lifetime — NOT a permanent shared secret baked into the APK, which
// was the M7 rejection). Google's tokeninfo endpoint validates the
// signature/expiry server-side; we re-check aud == our project and the
// Firebase issuer locally. Family-scale volumes sit far below its limits.
// ---------------------------------------------------------------------------

async function verifyIdToken(env, idToken) {
  if (!idToken || idToken.length < 50 || idToken.length > 4096 ||
      (idToken.match(/\./g) || []).length !== 2) {
    throw new Error("missing/malformed bearer id-token");
  }
  const res = await f(`https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(idToken)}`);
  if (!res.ok) {
    throw new Error(`id-token rejected: ${res.status}`);
  }
  const info = await res.json();
  const sa = loadSa(env);
  if (info.aud !== sa.project_id) {
    throw new Error("id-token aud mismatch");
  }
  const iss = String(info.iss || "");
  if (!iss.startsWith("https://securetoken.google.com/") && iss !== "accounts.google.com") {
    throw new Error("id-token issuer mismatch");
  }
  if (!info.sub || Number(info.exp || 0) * 1000 <= Date.now()) {
    throw new Error("id-token expired");
  }
  return { uid: String(info.sub) };
}

// ---------------------------------------------------------------------------
// FCM HTTP v1
// ---------------------------------------------------------------------------

const FCM_ERROR_KIND = (httpStatus, body) => {
  const status = body?.error?.status || "";
  const msg = body?.error?.message || "";
  if (status === "UNREGISTERED" || httpStatus === 404) return "UNREGISTERED";
  if (status === "INVALID_ARGUMENT" && /token/i.test(msg)) return "BAD_TOKEN";
  return `OTHER:${status || httpStatus}`;
};

async function sendFcm(env, message) {
  const sa = loadSa(env);
  const res = await f(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: "POST",
    headers: await authHeaders(env, { "Content-Type": "application/json" }),
    body: JSON.stringify({ message }),
  });
  if (res.ok) {
    const j = await res.json().catch(() => ({}));
    return { ok: true, messageId: j.name || j.message_id || "?" };
  }
  let body = null;
  try {
    body = await res.json();
  } catch {
    /* ignore */
  }
  return {
    ok: false,
    httpStatus: res.status,
    kind: FCM_ERROR_KIND(res.status, body),
    detail: body?.error?.message || "",
  };
}

// ---------------------------------------------------------------------------
// The sweep — one idempotent pass over fresh REQUESTED sessions.
// Identical gates, constants and message shape to scripts/fcm-kill-push.mjs.
// Never throws for per-session problems (they are reported in the summary);
// throws only for config/auth errors.
// ---------------------------------------------------------------------------

async function sweepOnce(env, log = () => {}) {
  const now = Date.now();
  const summary = {
    requestedDocs: 0,
    fresh: 0,
    pushed: 0,
    noTokens: 0,
    tokenErrors: 0,
    deadTokensDeleted: 0,
    alreadyPushed: 0,
    claimLost: 0,
    expiredStale: 0,
    activeDocs: 0,
    activeExpired: 0,
    errors: [],
  };

  // SA must load before anything else — a broken config should fail loudly.
  await getAccessToken(env);

  const docs = await queryWhere(env, "supportSessions", "status", "REQUESTED");
  summary.requestedDocs = docs.length;

  // v0.21.0 (audit): doc-id order from Firestore is arbitrary — process the
  // most urgent (soonest deadline) first under the subrequest cap.
  const byDeadline = (a, b) =>
    (fieldGet(a.fields, "respondDeadline") ?? 0) - (fieldGet(b.fields, "respondDeadline") ?? 0);
  docs.sort(byDeadline);

  let processed = 0;
  for (const doc of docs) {
    // v2: stop gracefully when the subrequest budget is nearly spent — the
    // next 15-minute sweep takes the remainder.
    if (subrequests > 40) {
      summary.errors.push("subrequest budget: deferred remaining docs to next sweep");
      break;
    }
    // v0.21.0 (audit): one broken doc must never abort the remaining sweep
    // (the old code let a single send/delete rejection escape the loop).
    try {
      const f = doc.fields;
      const requestedAt = fieldGet(f, "requestedAt") ?? fieldGet(f, "createdAt") ?? 0;
      const deadline = fieldGet(f, "respondDeadline") ?? 0;
      const pushedAt = fieldGet(f, "killPushSentAt");
      const claimedAt = fieldGet(f, "killPushClaimAt");

      if (pushedAt) {
        summary.alreadyPushed += 1;
        continue;
      }
      // A live claim from another tier (or our own crashed attempt) owns
      // this doc until CLAIM_TTL passes.
      if (claimedAt && now - claimedAt < CLAIM_TTL_MILLIS) {
        continue;
      }
      if (!deadline || deadline <= now) {
        // v0.21.0 (audit): stale REQUESTED docs are expired here (admin path,
        // same transition the lazy client cleanup performs) — they used to
        // be re-fetched by every one of the 1,440 daily sweeps forever.
        if (deadline && now - deadline > EXPIRE_GRACE_MILLIS) {
          try {
            await patchDoc(
              env,
              `supportSessions/${doc.id}`,
              { status: { stringValue: "EXPIRED" }, updatedAt: { timestampValue: new Date().toISOString() } },
              ["status", "updatedAt"]
            );
            summary.expiredStale += 1;
          } catch {
            /* best effort — the client lazy cleanup also covers this */
          }
        }
        continue; // window already over — a push now would be confusing
      }
      if (!requestedAt || now - requestedAt > FRESH_WINDOW_MILLIS) {
        continue; // stale REQUESTED doc nobody ever answered
      }
      if (processed >= MAX_DOCS_PER_SWEEP) {
        continue; // subrequest budget — the next 60 s sweep takes the rest
      }
      processed += 1;
      summary.fresh += 1;

      const recipientUid = fieldGet(f, "recipientUid") || "";
      const helperEmail = fieldGet(f, "helperEmail") || "A family member";
      const sessionId = doc.id;
      if (!recipientUid) {
        summary.errors.push(`${sessionId}: missing recipientUid`);
        continue;
      }

      // v0.21.0 (audit): CLAIM-BEFORE-SEND — exactly one of the sweep
      // tiers can win the claim; the losers skip the doc, so duplicate
      // high-priority pushes are gone.
      // v2 (B3): the claim is now the delivery doc-create itself
      // (supportSessions/{id}/delivery/asked) — bookkeeping leaves the
      // session doc entirely. Legacy killPushSentAt/killPushClaimAt fields
      // on pre-v2 docs are still honored so those asks never re-push.
      if (await deliveryExists(env, sessionId, "asked")) {
        summary.alreadyPushed += 1;
        continue;
      }
      const claimed = await claimDelivery(env, sessionId, "asked", "sweep");
      if (!claimed) {
        summary.claimLost += 1;
        continue;
      }

      // Recipient's registered tokens.
      let tokens;
      try {
        const tokenDocs = await queryWhere(env, "fcmTokens", "uid", recipientUid);
        tokens = tokenDocs
          .map((t) => ({ docId: t.id, token: fieldGet(t.fields, "token") }))
          .filter((t) => typeof t.token === "string" && t.token.length >= 32);
      } catch (e) {
        summary.errors.push(`${sessionId}: token lookup failed — ${e.message}`);
        continue;
      }
      if (tokens.length === 0) {
        summary.noTokens += 1;
        log(`kill-push: ${sessionId} → recipient has no FCM tokens (app never registered / new install)`);
        // Deliberately NOT marked: if the recipient opens the app inside the
        // window, registration appears and the next sweep can still push.
        continue;
      }

      const message = {
        token: tokens[0].token, // one device = typically one token; extras are fallback below
        notification: {
          title: "Help requested",
          body: `${helperEmail} wants to help with this phone — open to allow or deny. (সাহায্যের অনুরোধ — অনুমতি দিতে অ্যাপটি খুলুন)`,
        },
        data: {
          type: "session_request",
          sessionId,
          helperEmail,
        },
        android: {
          priority: "HIGH",
          notification: { channel_id: CHANNEL_ID },
        },
      };

      let sent = 0;
      let lastKind = "";
      for (const t of tokens.slice(0, 3)) {
        message.token = t.token;
        let r;
        try {
          r = await sendFcm(env, message);
        } catch (e) {
          // v0.21.0 (audit): a transient network rejection on ONE token
          // must not kill the doc (it used to escape and abort the sweep).
          lastKind = `network:${String(e && e.message ? e.message : e).slice(0, 120)}`;
          continue;
        }
        if (r.ok) {
          sent += 1;
          log(`kill-push: ${sessionId} → token ${t.docId.slice(0, 8)}… OK (${r.messageId})`);
        } else if (r.kind === "UNREGISTERED" || r.kind === "BAD_TOKEN") {
          summary.deadTokensDeleted += 1;
          try {
            await deleteDoc(env, `fcmTokens/${t.docId}`);
            log(`kill-push: token ${t.docId.slice(0, 8)}… UNREGISTERED → registry entry deleted`);
          } catch (e) {
            summary.errors.push(`token ${t.docId} delete failed — ${e.message}`);
          }
        } else {
          lastKind = `${r.kind}${r.detail ? ` (${r.detail.slice(0, 120)})` : ""}`;
        }
      }

      if (sent > 0) {
        summary.pushed += 1;
        await markDelivery(env, sessionId, "asked", `sent:${sent}/${Math.min(tokens.length, 3)}`);
      } else {
        summary.tokenErrors += 1;
        if (lastKind) summary.errors.push(`${sessionId}: all sends failed — ${lastKind}`);
        // Total send failure: release the claim so a later sweep can re-claim
        // (the old claim-TTL recovery, made explicit).
        try { await deleteDoc(env, `supportSessions/${sessionId}/delivery/asked`); } catch { /* best effort */ }
      }
    } catch (e) {
      summary.errors.push(
        `${doc.id}: sweep error — ${String(e && e.message ? e.message : e).slice(0, 160)}`
      );
    }
  }

  // -----------------------------------------------------------------------
  // v0.22.0 (Phase 18.1): zombie ACTIVE sessions — a phone rebooted (or both
  // apps killed) mid-session leaves the doc ACTIVE past its sessionEndsAt;
  // only a client's lazy expiry used to clear it, and if NO client ever
  // reopened on that pair, the doc stayed ACTIVE forever (it also kept
  // filling the apps' capped open-session watch windows — the Owner's
  // "reboot → family can't reconnect" server-side half). Admin-path
  // ENDED("timeout") — the identical transition the security rules allow
  // either participant; oldest zombie first, hard-capped per sweep.
  // -----------------------------------------------------------------------
  try {
    const actives = await queryWhere(env, "supportSessions", "status", "ACTIVE");
    summary.activeDocs = actives.length;
    const staleActives = actives
      .map((doc) => ({ doc, endsAt: fieldGet(doc.fields, "sessionEndsAt") ?? 0 }))
      .filter((x) => x.endsAt > 0 && now - x.endsAt > EXPIRE_GRACE_MILLIS)
      .sort((a, b) => a.endsAt - b.endsAt); // oldest zombie first
    for (const { doc } of staleActives.slice(0, MAX_ZOMBIE_FLIPS_PER_SWEEP)) {
      try {
        await patchDoc(
          env,
          `supportSessions/${doc.id}`,
          {
            status: { stringValue: "ENDED" },
            endedBy: { stringValue: "timeout" },
            endedAt: { timestampValue: new Date().toISOString() },
            updatedAt: { timestampValue: new Date().toISOString() },
          },
          ["status", "endedBy", "endedAt", "updatedAt"]
        );
        summary.activeExpired += 1;
      } catch {
        /* best effort — the client sweeps also perform this transition */
      }
    }
  } catch (e) {
    summary.errors.push(
      `active-sweep failed — ${String(e && e.message ? e.message : e).slice(0, 120)}`
    );
  }

  // -----------------------------------------------------------------------
  // v2 (Phase 2, T2 — B5): guest relationships past their window — flip
  // EXPIRED (label honesty; ACCESS already died at every read gate, which
  // re-checks guestExpiresAt). Bounded: ≤ 20 flips/pass.
  // -----------------------------------------------------------------------
  try {
    const rels = await queryWhere(env, "trustedDeviceRelationships", "status", "ACTIVE");
    summary.relActive = rels.length;
    const expiredGuests = rels.filter((d) => {
      const kind = fieldGet(d.fields, "kind");
      const ends = fieldGet(d.fields, "guestExpiresAt") ?? 0;
      return kind === "guest" && ends > 0 && now - ends > EXPIRE_GRACE_MILLIS;
    });
    summary.guestsExpired = expiredGuests.length;
    for (const d of expiredGuests.slice(0, MAX_GUEST_FLIPS_PER_SWEEP)) {
      if (subrequests > 44) {
        summary.errors.push("subrequest budget: deferred remaining guest flips");
        break;
      }
      try {
        await patchDoc(
          env,
          `trustedDeviceRelationships/${d.id}`,
          { status: str("EXPIRED"), updatedAt: ts() },
          ["status", "updatedAt"]
        );
        summary.guestFlipped += 1;
      } catch { /* best effort — the read gates deny on time anyway */ }
    }
  } catch (e) {
    summary.errors.push(
      `rel-sweep failed — ${String(e && e.message ? e.message : e).slice(0, 120)}`
    );
  }

  // -----------------------------------------------------------------------
  // v2 (Phase 2, T5 — B13): drive the account-deletion cascade (ONE user per
  // pass — subrequest budget; resumable by design).
  // -----------------------------------------------------------------------
  try {
    await processDeleteQueue(env, summary, log);
  } catch (e) {
    if (!isBudgetError(e)) {
      summary.errors.push(
        `deletion-cascade failed — ${String(e && e.message ? e.message : e).slice(0, 120)}`
      );
    }
  }

  return summary;
}

// ---------------------------------------------------------------------------
// Entry points
// ---------------------------------------------------------------------------

async function runSweep(env) {
  if (inFlight) return { skipped: true, reason: "sweep-already-running" };
  inFlight = true;
  subrequests = 0; // v2: per-invocation budget reset
  const at = new Date().toISOString();
  try {
    const s = await sweepOnce(env);
    last.at = at;
    last.ok = true;
    // v0.21.0 (audit): /health used to expose the FULL summary (doc ids,
    // token-id prefixes, Google error text) to the public internet — keep
    // only counts + a coarse error tally here; the full detail lives in the
    // Worker observability logs (dashboard-only).
    const { errors, ...counts } = s;
    last.summary = JSON.stringify({ ...counts, errors: Array.isArray(errors) ? errors.length : 0 });
    return s;
  } catch (e) {
    last.at = at;
    last.ok = false;
    // Truncated — /health is public; the full error lives in observability logs.
    last.summary = ("error: " + String(e && e.message ? e.message : e)).slice(0, 80);
    throw e;
  } finally {
    inFlight = false;
  }
}

// ---------------------------------------------------------------------------
// v0.45.0 (audit P1) — POST /notify: the event-driven push tier.
//
// The app calls this the moment it WRITES a session change:
//   • { sessionId, event: "asked" }    — helper, right after requestSession
//   • { sessionId, event: "answered" } — either side, after grant/deny/cancel
// Authorization: "Bearer <Firebase ID token>" (verified, see above).
//
// The Worker re-reads the session doc server-side and only pushes when the
// caller is really the party that wrote it and the state still matches —
// the app's claim is never trusted blind. Sends a DATA-ONLY high-priority
// FCM message (the app's onMessageReceived builds the localized,
// Allow/Deny-action notification) to the counterpart's registered tokens,
// reusing the sweep's claim-before-send idempotency so /sweep, /notify and
// the alive-app listener can never double-ring.
// Quota: ~2–3 Firestore reads + ≤3 FCM sends per ask — vs ~69k reads/day
// for the retired polling tiers.
// ---------------------------------------------------------------------------

async function handleNotify(env, request) {
  subrequests = 0; // v2: per-invocation budget reset
  if (request.method !== "POST") {
    return json({ ok: false, error: "POST required" }, 405);
  }
  const header = request.headers.get("Authorization") || "";
  if (!header.startsWith("Bearer ")) {
    return json({ ok: false, error: "unauthorized" }, 401);
  }
  const idToken = header.slice("Bearer ".length).trim();
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, error: "bad-json" }, 400);
  }
  const sessionId = String(body.sessionId || "");
  const event = String(body.event || "");
  if (!/^[A-Za-z0-9_-]{10,64}$/.test(sessionId) || !"asked|answered".includes(event)) {
    return json({ ok: false, error: "bad-request" }, 400);
  }

  let auth;
  try {
    auth = await verifyIdToken(env, idToken);
  } catch (e) {
    return json({ ok: false, error: `auth: ${String(e && e.message ? e.message : e).slice(0, 120)}` }, 401);
  }

  const now = Date.now();
  const doc = await getDoc(env, `supportSessions/${sessionId}`);
  if (!doc) return json({ ok: false, error: "session-not-found" }, 404);
  const f = doc.fields;
  const status = fieldGet(f, "status") || "";
  const helperUid = fieldGet(f, "helperUid") || "";
  const recipientUid = fieldGet(f, "recipientUid") || "";
  const relId = fieldGet(f, "relId") || "";
  const helperEmail = fieldGet(f, "helperEmail") || "A family member";
  const recipientEmail = fieldGet(f, "recipientEmail") || "";
  const deadline = fieldGet(f, "respondDeadline") || 0;

  let targetUid;
  let data;
  if (event === "asked") {
    if (helperUid !== auth.uid) return json({ ok: false, error: "not-helper" }, 403);
    if (status !== "REQUESTED") return json({ ok: true, skipped: "not-requested" });
    if (!deadline || deadline <= now) return json({ ok: true, skipped: "window-over" });
    targetUid = recipientUid;
    data = {
      type: "session_request",
      sessionId,
      relId,
      helperEmail,
      deadlineMillis: String(deadline),
      sentAtMillis: String(now),
    };
  } else {
    // answered: caller is the recipient (grant/deny) or the helper (cancel)
    const byRecipient = recipientUid === auth.uid && (status === "ACTIVE" || status === "DENIED");
    const byHelperCancel = helperUid === auth.uid && status === "CANCELLED";
    if (!byRecipient && !byHelperCancel) {
      return json({ ok: false, error: "not-allowed-for-answer" }, 403);
    }
    targetUid = byRecipient ? helperUid : recipientUid;
    data = {
      type: "session_answered",
      sessionId,
      relId,
      answer: status,
      counterpartEmail: byRecipient ? recipientEmail : helperEmail,
      sentAtMillis: String(now),
    };
  }
  if (!targetUid) return json({ ok: false, error: "missing-counterpart" }, 400);

  // v2 (B3): delivery-based claim — ONE push per event ("asked" /
  // "answered-<status>"). Legacy killPushSentAt on pre-v2 session docs still
  // suppresses a re-push of an "asked" (compat) but no longer suppresses
  // "answered" events — the old shared-field model silently dropped the
  // answer push whenever the ask push had already been sent by the sweep.
  const eventId = event === "asked" ? "asked" : `answered-${status}`;
  const pushedAt = fieldGet(f, "killPushSentAt");
  if (pushedAt && event === "asked") {
    return json({ ok: true, skipped: "already-pushed-legacy" });
  }
  if (await deliveryExists(env, sessionId, eventId)) {
    return json({ ok: true, skipped: "already-pushed" });
  }
  const claimed = await claimDelivery(env, sessionId, eventId, `notify-${event}`);
  if (!claimed) return json({ ok: true, skipped: "claim-lost" });

  const tokenDocs = await queryWhere(env, "fcmTokens", "uid", targetUid);
  const tokens = tokenDocs
    .map((t) => ({ docId: t.id, token: fieldGet(t.fields, "token") }))
    .filter((t) => typeof t.token === "string" && t.token.length >= 32);
  if (tokens.length === 0) {
    return json({ ok: true, skipped: "no-tokens" });
  }

  let sent = 0;
  for (const t of tokens.slice(0, 3)) {
    const message = {
      token: t.token,
      data,
      android: { priority: "HIGH" },
    };
    try {
      const r = await sendFcm(env, message);
      if (r.ok) {
        sent += 1;
      } else if (r.kind === "UNREGISTERED" || r.kind === "BAD_TOKEN") {
        try {
          await deleteDoc(env, `fcmTokens/${t.docId}`);
        } catch { /* best effort */ }
      }
    } catch { /* one token's network blip must not kill the rest */ }
  }

  if (sent > 0) {
    await markDelivery(env, sessionId, eventId, `notify:${event}:${sent}/${Math.min(tokens.length, 3)}`);
  } else {
    // Total send failure: release the claim so the client's WorkManager
    // retry (or the next sweep) can re-claim — the old claim-TTL recovery,
    // made explicit.
    try {
      await deleteDoc(env, `supportSessions/${sessionId}/delivery/${eventId}`);
    } catch { /* best effort */ }
  }
  return json({ ok: true, sent, event });
}

const json = (obj, status = 200) =>
  // v0.21.0 (audit): CORS headers REMOVED — this Worker serves cron + a
  // bearer-token POST endpoint only; "*" origins with Authorization allowed
  // served no purpose and widened the blast radius if KILL_TOKEN ever leaks.
  new Response(JSON.stringify(obj), {
    status,
    headers: { "Content-Type": "application/json" },
  });

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    if (url.pathname === "/health") {
      return json({
        ok: true,
        service: "frs-killpush",
        phase: "v2 trust tier — notify/claim/sweep/purge/deleteAccount",
        crons: ["*/15 * * * * (sweep)", "0 */6 * * * (purge)"],
        endpoints: {
          notify: "POST — Firebase ID token",
          claim: "POST — Firebase ID token",
          sweep: "POST — KILL_TOKEN bearer",
          purge: "POST — KILL_TOKEN bearer",
          deleteAccount: "POST — Firebase ID token",
        },
        secretsPresent: {
          FIREBASE_SA_JSON: Boolean(env && env.FIREBASE_SA_JSON),
          KILL_TOKEN: Boolean(env && env.KILL_TOKEN),
        },
        last,
      });
    }

    if (url.pathname === "/notify") {
      try {
        return await handleNotify(env, request);
      } catch (e) {
        return json({ ok: false, error: String(e && e.message ? e.message : e).slice(0, 200) }, 500);
      }
    }

    if (url.pathname === "/claim") {
      try {
        return await handleClaim(env, request);
      } catch (e) {
        return json({ ok: false, error: String(e && e.message ? e.message : e).slice(0, 200) }, 500);
      }
    }

    if (url.pathname === "/deleteAccount") {
      try {
        return await handleDeleteAccount(env, request);
      } catch (e) {
        return json({ ok: false, error: String(e && e.message ? e.message : e).slice(0, 200) }, 500);
      }
    }

    if (url.pathname === "/sweep") {
      if (request.method !== "POST") {
        return json({ ok: false, error: "POST required" }, 405);
      }
      const got = request.headers.get("Authorization") || "";
      const want = `Bearer ${env && env.KILL_TOKEN ? env.KILL_TOKEN : ""}`;
      if (!env || !env.KILL_TOKEN || !timingSafeEqualStr(got, want)) {
        return json({ ok: false, error: "unauthorized" }, 401);
      }
      try {
        const s = await runSweep(env);
        return json({ ok: true, summary: s });
      } catch (e) {
        return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
      }
    }

    if (url.pathname === "/purge") {
      if (request.method !== "POST") {
        return json({ ok: false, error: "POST required" }, 405);
      }
      const got = request.headers.get("Authorization") || "";
      const want = `Bearer ${env && env.KILL_TOKEN ? env.KILL_TOKEN : ""}`;
      if (!env || !env.KILL_TOKEN || !timingSafeEqualStr(got, want)) {
        return json({ ok: false, error: "unauthorized" }, 401);
      }
      try {
        const s = await runPurge(env);
        return json({ ok: true, summary: s });
      } catch (e) {
        return json({ ok: false, error: String(e && e.message ? e.message : e) }, 500);
      }
    }

    return json({ ok: false, error: "not-found" }, 404);
  },

  async scheduled(controller, env, ctx) {
    // v2 (ADR-06): sweep every 15 minutes; purge every 6 hours — both
    // bounded single passes (the 2026-10-31 posture retired a 1,440/day
    // every-minute sweep; this is 100/day of bounded, indexed work).
    const which = controller && controller.cron ? controller.cron : "*/15 * * * *";
    const job =
      which === "0 */6 * * *"
        ? runPurge(env)
        : runSweep(env);
    ctx.waitUntil(
      job.catch(() => {
        /* last summary already records the error */
      })
    );
  },
};
