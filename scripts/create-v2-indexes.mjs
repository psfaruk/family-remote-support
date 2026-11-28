/**
 * v2 Phase 1 — create (or verify) the Architecture-v2 composite indexes.
 *
 * From IMPLEMENTATION_ROADMAP.md Phase 1 / NEW_DATABASE_SCHEMA.md §4:
 *   1. supportSessions        (status ASC, requestedAt DESC) — ordered feed
 *   2. supportSessions        (relId ASC, status ASC)        — one-open-session check
 *   3. trustedDeviceRelationships (helperUid ASC, status ASC)    — helper role query
 *   4. trustedDeviceRelationships (recipientUid ASC, status ASC)  — recipient role query
 *
 * Honest note (NEW_DATABASE_SCHEMA.md §4): the CURRENT query shapes are
 * single-field equality filters already served by Firestore's automatic
 * single-field indexes; these composites future-proof the ordered/status-
 * filtered variants and make the contract explicit. The script is therefore
 * verification-first: it lists, reports, and only attempts a create when a
 * wanted index is missing.
 *
 * Same IAM reality as create-location-index.mjs: the coordinator SA holds
 * datastore.indexes.list but (verified live, worklog §80/§81) NOT
 * datastore.indexes.create — so: list first (idempotent), attempt create,
 * and on 403 print the exact console steps + exit 3 (never a silent skip).
 *
 * Run: node scripts/create-v2-indexes.mjs
 * Env: FIREBASE_SA_JSON (blob) or /home/z/.secrets/firebase-sa.json etc.
 */
import { readFileSync, existsSync } from "node:fs";
import crypto from "node:crypto";

const envSa = process.env.FIREBASE_SA_JSON;
const envSaIsBlob = Boolean(envSa && envSa.trim().startsWith("{"));
const SA_CANDIDATES = [
  envSaIsBlob ? null : envSa,
  "/home/z/.secrets/firebase-sa.json",
  "/home/z/my-project/.secrets/firebase-sa.json",
].filter(Boolean);
const SA_PATH = SA_CANDIDATES.find((p) => existsSync(p));
if (!envSaIsBlob && !SA_PATH) {
  console.error("✘ no service-account key found (tried:", SA_CANDIDATES.join(", "), ")");
  process.exit(1);
}
const sa = JSON.parse(envSaIsBlob ? envSa : readFileSync(SA_PATH, "utf8"));
const PROJECT = sa.project_id;
// This project's Firestore database id is "default" (NOT "(default)") —
// proven by live probes (worklog Phase 6 / §80).
const DB = "default";

async function getAccessToken() {
  const now = Math.floor(Date.now() / 1000);
  const header = Buffer.from(JSON.stringify({ alg: "RS256", typ: "JWT" })).toString("base64url");
  const claims = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  };
  const payload = Buffer.from(JSON.stringify(claims)).toString("base64url");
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
  if (!res.ok) throw new Error(`token failed: ${res.status} ${JSON.stringify(j)}`);
  return j.access_token;
}

const token = await getAccessToken();
const H = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };

/** @type {Array<{collection:string, fields:Array<{fieldPath:string, order:string}>}>} */
const WANTED = [
  {
    collection: "supportSessions",
    fields: [
      { fieldPath: "status", order: "ASCENDING" },
      { fieldPath: "requestedAt", order: "DESCENDING" },
    ],
  },
  {
    collection: "supportSessions",
    fields: [
      { fieldPath: "relId", order: "ASCENDING" },
      { fieldPath: "status", order: "ASCENDING" },
    ],
  },
  {
    collection: "trustedDeviceRelationships",
    fields: [
      { fieldPath: "helperUid", order: "ASCENDING" },
      { fieldPath: "status", order: "ASCENDING" },
    ],
  },
  {
    collection: "trustedDeviceRelationships",
    fields: [
      { fieldPath: "recipientUid", order: "ASCENDING" },
      { fieldPath: "status", order: "ASCENDING" },
    ],
  },
];

const matches = (idx, want) => {
  const fs = idx.fields || [];
  return (
    fs.length === want.fields.length &&
    want.fields.every((w, k) => fs[k].fieldPath === w.fieldPath && fs[k].order === w.order)
  );
};

let anyMissing = false;
let anyCreating = false;

for (const want of WANTED) {
  const LIST_URL = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/${DB}/collectionGroups/${want.collection}/indexes`;
  const listRes = await fetch(LIST_URL, { headers: H });
  if (!listRes.ok) {
    console.error(`✘ index list failed for ${want.collection}:`, listRes.status, await listRes.text());
    process.exit(1);
  }
  const list = await listRes.json();
  const existing = (list.indexes || []).find((i) => matches(i, want) && i.queryScope === "COLLECTION");
  const spec = want.fields.map((f) => `${f.fieldPath} ${f.order}`).join(", ");
  if (existing) {
    console.log(`✔ ${want.collection} [${spec}] present — state: ${existing.state}`);
    continue;
  }
  anyMissing = true;
  // Attempt the create (lights up the moment the SA is granted
  // roles/datastore.indexAdmin; until then the 403 is reported honestly).
  const createRes = await fetch(LIST_URL, {
    method: "POST",
    headers: H,
    body: JSON.stringify({ fields: want.fields, queryScope: "COLLECTION" }),
  });
  if (createRes.status === 403 || createRes.status === 409) {
    console.error(`✘ create denied for ${want.collection} [${spec}] (${createRes.status}).`);
    console.error(`
The coordinator SA (${sa.client_email}) lacks datastore.indexes.create
(IAM roles/datastore.indexAdmin missing — verified via testIamPermissions).
Owner options, either one works:
  A) Firebase console → Firestore Database → Indexes → Add index:
     Collection ID: ${want.collection}
     Fields: ${want.fields.map((f) => `${f.fieldPath} ${f.order}`).join(", ")}
     Query scope: Collection
  B) Google Cloud console → IAM → grant the SA "Datastore Index Admin",
     then re-run this script (it creates + verifies the index itself).
`);
    process.exit(3);
  }
  if (!createRes.ok) {
    console.error(`✘ create failed for ${want.collection}:`, createRes.status, await createRes.text());
    process.exit(1);
  }
  const created = await createRes.json();
  console.log(`✔ create accepted for ${want.collection} [${spec}] — state: ${created.state}`);
  anyCreating = true;
}

// Poll missing ones to READY (bounded — BUILDING typically takes seconds–minutes)
for (let i = 0; i < 30 && anyCreating; i++) {
  let stillBuilding = false;
  for (const want of WANTED) {
    const LIST_URL = `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/${DB}/collectionGroups/${want.collection}/indexes`;
    const reList = await fetch(LIST_URL, { headers: H });
    const idx = (await reList.json()).indexes?.find((x) => matches(x, want) && x.queryScope === "COLLECTION");
    if (idx && idx.state !== "READY") stillBuilding = true;
  }
  if (!stillBuilding) break;
  console.log("… index(es) BUILDING — waiting 10 s");
  await new Promise((r) => setTimeout(r, 10_000));
}

console.log(anyMissing ? "✔ VERIFY pass complete (see states above)." : "✔ all v2 indexes already present.");
process.exit(0);
