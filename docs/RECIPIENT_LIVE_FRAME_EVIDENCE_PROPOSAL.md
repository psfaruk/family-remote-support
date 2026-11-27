# RECIPIENT-LIVE FRAME-EVIDENCE PROPOSAL

**Status: PROPOSAL ONLY — no engine change in the usability-completion wave (v0.59–0.66).**
**Owner decision required before any implementation wave.**
**Author context:** usability audit §5 / §10 (`docs/USABILITY_COMPLETION_AUDIT.md`), master-prompt §7 (Remote Support honesty rule).

---

## 1. Problem

The recipient's (sharer's) **LIVE** badge is derived from the WebRTC
`PeerConnectionState.CONNECTED` event
(`ScreenShareEngine.kt`, `onConnectionChange` → `else /* recipient */ →
_state.value = ShareState.LIVE`, ~:1187–1195). A CONNECTED ICE transport
does **not** prove that a video frame has been *decoded and displayed* on
the helper's screen — the exact failure mode the helper side already
guards against.

The helper side is frame-gated (the honest path): the engine counts
decoded frames (`framesSeen`) and its watchdog ticker flips
`CONNECTING/WAITING_PEER → LIVE` only when `seen > 0`
(`ScreenShareEngine.kt:527–535`, "v0.9.9 watchdog"). The recipient side has
no equivalent: the person being helped can read "LIVE" while the helper
sees a frozen or black surface — precisely the trust question a
60-year-old cannot answer ("আমার স্ক্রিন কি সত্যিই দেখা যাচ্ছে?").

## 2. Proposed change (future wave)

Mirror the helper-side watchdog on the recipient side:

1. Add a recipient-side decoded-frame counter (increment in the same
   video-sink path that already feeds the renderer the recipient previews;
   if the recipient has no local preview sink, count in
   `onTrackReceived`/first `onFrame` of the inbound track — see call-site
   list below).
2. Keep the recipient's `CONNECTED → LIVE` transition ONLY as an internal
   precondition; expose `LIVE` to `_state` **only after the first decoded
   frame** (or after an evidence timeout with an honest degraded label).
3. The UI changes required: none — `ShareState` is already consumed
   honestly by `SessionViewer`/`HomeTab` (LIVE badge is state-driven).

## 3. Affected engine call sites (inventory for the implementer)

| Site | Today | In the fix |
|---|---|---|
| `onConnectionChange` CONNECTED, recipient branch (~:1187) | sets `LIVE` unconditionally | sets a "transport-ready" precondition; waits for frame evidence |
| video-sink / renderer attach path (recipient preview + `addFrameCounterIfMissing(track)` ~:1175) | counter exists for the HELPER track only | add the recipient-inbound counter |
| watchdog ticker (`run()`, ~:526) | helper-only (`!isHelper` exits) | extend with a recipient branch: transport-ready + no frame after N s → honest info line (e.g. "connected, waiting for the first picture"), never fake LIVE |
| DISCONNECTED branch (~:1200) | keeps `LIVE` + interrupted info | **unchanged** — reconnect interplay preserved (see §4) |

## 4. Reconnect interplay (why DISCONNECTED must keep LIVE)

During ICE reconnection the UI intentionally shows LIVE + an
"interrupted/reconnecting" info line so the user does not think the
session died mid-retry (engine auto-retry ×3). The frame-evidence gate
applies to the **initial** LIVE claim only; a re-CONNECTED after frames
were already seen is evidence enough (counter > 0). This mirrors the
helper-side rule exactly.

## 5. Required test & QA battery (must ship WITH the fix)

- JVM: a pure `RecipientLiveGate` state-machine test (transport-event +
  frame-event sequences → expected state), same pattern as
  `SessionStaleTest`.
- Rules probes: **none needed** — signaling payload shapes unchanged;
  existing `rules-*-probe.mjs` battery re-run as regression evidence only.
- Manual two-device matrix: recipient LIVE must appear no earlier than
  the helper confirming picture; kill the helper mid-call (reconnect path)
  and verify LIVE + interrupted info; airplane-mode the helper and verify
  the honest degraded label.
- CI: existing suite green (SessionStaleTest, DeepLinkMatrixTest,
  NotifCenterTest literal guards).

## 6. Known adjacent limitation (recorded, not fixed here)

The remote-touch overlay has no semantic role (TalkBack cannot operate
remote taps); it now carries a content description
(`cd_remote_surface`, v0.59 phase 4) and Stop/End remain fully labeled
text actions. A future accessibility wave may consider an
"accessibility-mirrored tap" mode — out of scope here.

## 7. Decision requested

Approve a dedicated engine wave implementing §2 with §5's battery, as a
standalone PR (not bundled into any UI commit — master-prompt security
discipline). Until then, the recipient badge stays as-is and this
document is the honest record.
