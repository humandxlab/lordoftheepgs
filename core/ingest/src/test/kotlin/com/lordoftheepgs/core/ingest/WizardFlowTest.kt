package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WizardFlowTest {
    private fun p(id: String, step: WizardStep, key: String? = null, ov: String? = null) =
        Proposal(id, step, id, "", overrides = ov?.let { mapOf(ChannelId("s:1") to it) } ?: emptyMap(), exclusiveKey = key)

    private val session = WizardSession(listOf(
        p("a", WizardStep.LINEUP), p("b", WizardStep.LINEUP),
        p("m1", WizardStep.MATCHING, "k", "x"), p("m2", WizardStep.MATCHING, "k", "y"),
        Proposal("g", WizardStep.GAPS, "g", "", actionable = false),
    ))

    @Test fun answersAndSkipAdvance() {
        var s = session.answer("a", true)
        assertEquals(1, s.pendingInStep())
        s = s.skip()
        assertEquals(WizardStep.GROUPS, s.step)
        assertEquals(listOf("a"), s.acceptedProposals().map { it.id })
    }

    @Test fun answerOutsideCurrentStepIgnored() {
        assertEquals(session, session.answer("m1", true))
    }

    @Test fun exclusiveAlternatives() {
        var s = session
        repeat(3) { s = s.skip() }
        s = s.answer("m1", true).answer("m2", true)
        assertEquals(listOf("m2"), s.acceptedProposals().map { it.id })
        assertEquals(mapOf(ChannelId("s:1") to "y"), s.acceptedOverrides())
    }

    @Test fun undoRestoresAndBackNavigates() {
        var s = session.answer("a", true)
        s = s.undo()
        assertEquals(Decision.Pending, s.decisionOf(session.proposals[0]))
        assertFalse(s.canUndo)
        s = s.skip()
        assertTrue(s.canGoBack)
        assertEquals(WizardStep.LINEUP, s.back().step)
        assertEquals(WizardStep.LINEUP, s.undo().step)
    }

    @Test fun finishesAfterLastStepAndBackReopens() {
        var s = session
        repeat(6) { s = s.skip() }
        assertTrue(s.finished)
        assertFalse(s.back().finished)
        assertEquals(WizardStep.CONTENT_FILTER, s.back().step)
    }

    @Test fun skippedRowsNotApplied() {
        val s = session.skip()
        assertTrue(s.acceptedRules().isEmpty())
    }
}
