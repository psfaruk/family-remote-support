package com.family.remote.support

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v0.59 (usability phase 1) — pins [classifyEndedBy], the pure mapper the
 * session-detail screen uses to label "Ended by". The OLD code rendered a
 * raw uid whenever endedBy missed both party uids; these tests keep that
 * internal identifier from ever leaking back through the label path.
 *
 * Pure JVM: SessionModel.kt carries no Firebase/Android types (the whole
 * reason the classifier lives there, same as isStaleOpen before it).
 */
class EndedByClassifyTest {

    private val helper = "uid-helper-1"
    private val recipient = "uid-recipient-1"
    private val me = "uid-me-1"

    @Test fun `null and blank are NONE`() {
        assertEquals(EndedByWho.NONE, classifyEndedBy(null, helper, recipient, me))
        assertEquals(EndedByWho.NONE, classifyEndedBy("", helper, recipient, me))
    }

    @Test fun `timeout token stays TIMEOUT`() {
        assertEquals(EndedByWho.TIMEOUT, classifyEndedBy("timeout", helper, recipient, me))
    }

    @Test fun `party uids win over this device`() {
        // I am the helper: my uid must read HELPER, not THIS_DEVICE.
        assertEquals(EndedByWho.HELPER, classifyEndedBy(me, me, recipient, me))
        // I am the recipient: my uid must read RECIPIENT.
        assertEquals(EndedByWho.RECIPIENT, classifyEndedBy(me, helper, me, me))
        assertEquals(EndedByWho.HELPER, classifyEndedBy(helper, helper, recipient, me))
        assertEquals(EndedByWho.RECIPIENT, classifyEndedBy(recipient, helper, recipient, me))
    }

    @Test fun `own uid when not a party reads THIS_DEVICE`() {
        // Engine-era docs where helperUid/recipientUid were not populated:
        // endedBy == my uid still says "this device", never the raw uid.
        assertEquals(
            EndedByWho.THIS_DEVICE,
            classifyEndedBy(me, "uid-other-a", "uid-other-b", me)
        )
    }

    @Test fun `foreign uid is OTHER - never rendered raw`() {
        assertEquals(
            EndedByWho.OTHER,
            classifyEndedBy("uid-stranger-9", helper, recipient, me)
        )
    }

    @Test fun `null viewer uid still classifies`() {
        // Spectator reads (no signed-in viewer context): party labels still
        // resolve; a foreign uid stays OTHER.
        assertEquals(EndedByWho.HELPER, classifyEndedBy(helper, helper, recipient, null))
        assertEquals(EndedByWho.RECIPIENT, classifyEndedBy(recipient, helper, recipient, null))
        assertEquals(EndedByWho.OTHER, classifyEndedBy("uid-x", helper, recipient, null))
    }
}
