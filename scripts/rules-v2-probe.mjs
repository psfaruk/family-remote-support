/**
 * v2 Phase 2 — RUNTIME probe of the NEW trust-tier rule deltas (live rules).
 *
 * Companion to rules-pairing-probe.mjs / rules-negative-probe.mjs (same
 * harness: SA access token + minted custom tokens + real REST calls that the
 * deployed rules evaluate). Proves the Phase 2 deltas — and NOTHING else:
 *
 *   P1  participant READS a delivery bookkeeping doc         → 200 (B3)
 *   N1  participant CREATES a delivery doc                   → 403
 *   N2  participant DELETES a delivery doc                   → 403
 *   N3  stranger READS a delivery doc                         → 403
 *   P2  aud-owner DELETES their own signal doc               → 200 (B7)
 *   N4  the OTHER participant deletes a doc addressed to the
 *       counterpart (the old in-session DoS surface)        → 403
 *   N5  client UPDATE of users/{uid} adding
 *       deletionRequestedAt (Worker-only marker)             → 403 (T5)
 *
 * Setup docs are written by the SA (admin bypass, like the Worker writes
 * them); expectations are the RULES' verdicts on real user calls. Cleanup
 * is admin-path: nothing real is touched.
 *
 * Run AFTER the Phase 2 rules deploy (console) — this script is the
 * byte-level verification companion to scripts/verify-released-rules.mjs.
 * Exit 0 = all expectations met; 1 = any deviation (contract drift).
 */
import { readFileSync, existsSync } from "node:fs";
import crypto from "node:crypto";

const SA_CANDIDATES = [
  process.env.FIREBASE_SA_JSON,
  "/home/z/.secrets/firebase-sa.json",
  "/home/z/my-project/.secrets/firebase-sa.json",
].filter(Boolean);
const SA_RESOLVED = SA_CANDIDATES.find((p) => {
  try { readFileSync(p); return true; } catch { return false; }
});
if (!SA_RESOLVED) {
  console.error("✘ no service-account key found (tried:", SA_CANDIDATES.join(", "), ")");
  process.exit(1);
}
const sa = JSON.parse(readFileSync(SA_RESOLVED, "utf8"));
const PROJECT = sa.project_id;

const gs = JSON.parse(
  readFileSync("/home/z/my-project/family-remote-support/app/google-services.json", "utf8")
);
const API_KEY = gs.client?.[0]?.api_key?.[0]?.current_key;
if (!API_KEY) {
  console.error("✘ no api_key found in google-services.json");
  process.exit(1);
}

function b64u(buf) {
  return Buffer.from(buf).toString("base64url");
}

async function saAccessToken() {
  const now = Math.floor(Date.now() / 1000);
  const header = b64u(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/cloud-platform",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  };
  const payload = b64u(JSON.stringify(claims));
  const unsigned = `${header}.${payload}`;
  const signature = crypto
    .createSign("RSA-SHA256")
    .update(unsigned)
    .sign(sa.private_key)
    .toString("base64url");
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${signature}`,
    }),
  });
  const j = await res.json();
  if (!res.ok) throw new Error(`SA token failed: ${res.status} ${JSON.stringify(j)}`);
  return j.access_token;
}

function mintCustomToken(uid) {
  const now = Math.floor(Date.now() / 1000);
  const header = b64u(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = {
    iss: sa.client_email,
    sub: sa.client_email,
    aud: "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit",
    iat: now,
    exp: now + 3600,
    uid,
  };
  const payload = b64u(JSON.stringify(claims));
  const unsigned = `${header}.${payload}`;
  const signature = crypto
    .createSign("RSA-SHA256")
    .update(unsigned)
    .sign(sa.private_key)
    .toString("base64url");
  return `${unsigned}.${signature}`;
}

async function idTokenFor(customToken) {
  const res = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=${API_KEY}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token: customToken, returnSecureToken: true }),
    }
  );
  const j = await res.json();
  if (!res.ok) throw new Error(`custom-token sign-in failed: ${res.status} ${JSON.stringify(j)}`);
  return j.idToken;
}

const BASE = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/default/documents`;
const F = (s) => ({ stringValue: s });
const TS = (ms) => ({ timestampValue: new Date(ms).toISOString() });
const NOW = () => ({ timestampValue: new Date().toISOString() });

const results = [];
function record(name, expected, got, pass) {
  results.push({ name, expected, got, pass });
  console.log(`${pass ? "✔" : "✘"} ${name} — expected ${expected}, got ${got}`);
}

async function main() {
  const saTok = await saAccessToken();
  const saH = { Authorization: `Bearer ${saTok}`, "Content-Type": "application/json" };

  const suffix = crypto.randomBytes(4).toString("hex");
  const helperUid = `prb-h-${suffix}`;
  const recipUid = `prb-r-${suffix}`;
  const strangerUid = `prb-s-${suffix}`;
  const helperTok = await idTokenFor(mintCustomToken(helperUid));
  const recipTok = await idTokenFor(mintCustomToken(recipUid));
  const strangerTok = await idTokenFor(mintCustomToken(strangerUid));
  const H = (t) => ({ Authorization: `Bearer ${t}`, "Content-Type": "application/json" });

  const sessionId = `prbsess${suffix}`;
  const sessionPath = `supportSessions/${sessionId}`;
  const now = Date.now();

  // ---- SA setup: one ACTIVE session (as the app would have created it) ----
  const sessionDoc = {
    fields: {
      relId: F(`${helperUid}_${recipUid}`),
      helperUid: F(helperUid),
      helperEmail: F("probe-helper@example.com"),
      recipientUid: F(recipUid),
      recipientEmail: F("probe-recipient@example.com"),
      recipientDeviceModel: F("rules-v2-probe"),
      status: F("ACTIVE"),
      kind: F("family"),
      requestedAt: NOW(),
      respondDeadline: TS(now + 60_000),
      sessionEndsAt: TS(now + 5 * 60_000),
      createdAt: NOW(),
      updatedAt: NOW(),
    },
  };
  await fetch(`${BASE}/${sessionPath}`, { method: "POST", headers: saH, body: JSON.stringify({ fields: sessionDoc.fields, documentId: sessionId }) })
    .then((r) => { if (!r.ok) throw new Error("session setup failed: " + r.status); });

  // ---- P1/N3: delivery subcollection (B3) ----
  // Worker writes bookkeeping here (admin); participants may READ, never write.
  await fetch(`${BASE}/${sessionPath}/delivery?documentId=asked`, {
    method: "POST", headers: saH,
    body: JSON.stringify({ fields: { event: F("asked"), status: F("sent:1/1"), sentAt: NOW() } }),
  }).then((r) => { if (!r.ok) throw new Error("delivery setup failed: " + r.status); });

  let r = await fetch(`${BASE}/${sessionPath}/delivery/asked`, { headers: H(helperTok) });
  record("P1 participant reads delivery doc", 200, r.status, r.status === 200);

  r = await fetch(`${BASE}/${sessionPath}/delivery/asked`, { headers: H(strangerTok) });
  record("N3 stranger reads delivery doc", 403, r.status, r.status === 403);

  r = await fetch(`${BASE}/${sessionPath}/delivery?documentId=evil`, {
    method: "POST", headers: H(helperTok),
    body: JSON.stringify({ fields: { event: F("evil"), status: F("forged") } }),
  });
  record("N1 participant CREATES delivery doc", 403, r.status, r.status === 403);

  r = await fetch(`${BASE}/${sessionPath}/delivery/asked`, { method: "DELETE", headers: H(helperTok) });
  record("N2 participant DELETES delivery doc", 403, r.status, r.status === 403);

  // ---- P2/N4: signal delete is aud-scoped (B7) ----
  const sigToHelper = `sigh${suffix}`;
  await fetch(`${BASE}/${sessionPath}/signal?documentId=${sigToHelper}`, {
    method: "POST", headers: saH,
    body: JSON.stringify({
      fields: { aud: F(helperUid), from: F(recipUid), type: F("bye"), payload: F("done"), ep: F("e1"), createdAt: NOW() },
    }),
  }).then((x) => { if (!x.ok) throw new Error("signal setup failed: " + x.status); });
  const sigToRecip = `sigr${suffix}`;
  await fetch(`${BASE}/${sessionPath}/signal?documentId=${sigToRecip}`, {
    method: "POST", headers: saH,
    body: JSON.stringify({
      fields: { aud: F(recipUid), from: F(helperUid), type: F("bye"), payload: F("done"), ep: F("e1"), createdAt: NOW() },
    }),
  }).then((x) => { if (!x.ok) throw new Error("signal setup failed: " + x.status); });

  r = await fetch(`${BASE}/${sessionPath}/signal/${sigToHelper}`, { method: "DELETE", headers: H(helperTok) });
  record("P2 aud-owner deletes own signal doc", 200, r.status, r.status === 200);

  r = await fetch(`${BASE}/${sessionPath}/signal/${sigToRecip}`, { method: "DELETE", headers: H(helperTok) });
  record("N4 helper deletes RECIPIENT-addressed signal (old DoS surface)", 403, r.status, r.status === 403);

  // ---- N5: users marker is Worker-only (T5) ----
  const userPath = `users/${helperUid}`;
  await fetch(`${BASE}/users?documentId=${helperUid}`, {
    method: "POST", headers: saH,
    body: JSON.stringify({ fields: { displayName: F("Probe Helper"), email: F("probe@example.com") } }),
  }).then((x) => { if (!x.ok) throw new Error("user setup failed: " + x.status); });

  r = await fetch(`${BASE}/${userPath}?updateMask.fieldPaths=deletionRequestedAt`, {
    method: "PATCH", headers: H(helperTok),
    body: JSON.stringify({ fields: { deletionRequestedAt: NOW() } }),
  });
  record("N5 client writes deletionRequestedAt marker", 403, r.status, r.status === 403);

  // ---- cleanup (admin path — nothing real touched) ----
  await fetch(`${BASE}/${sessionPath}`, { method: "DELETE", headers: saH }).catch(() => {});
  await fetch(`${BASE}/${userPath}`, { method: "DELETE", headers: saH }).catch(() => {});
  for (const d of ["asked", "evil", sigToHelper, sigToRecip]) {
    await fetch(`${BASE}/${sessionPath}/delivery/${d}`, { method: "DELETE", headers: saH }).catch(() => {});
    await fetch(`${BASE}/${sessionPath}/signal/${d}`, { method: "DELETE", headers: saH }).catch(() => {});
  }

  const failed = results.filter((x) => !x.pass);
  console.log(`\n${results.length - failed.length}/${results.length} expectations met`);
  process.exit(failed.length ? 1 : 0);
}

main().catch((e) => {
  console.error("✘ probe crashed:", e);
  process.exit(1);
});
