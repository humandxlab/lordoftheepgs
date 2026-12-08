package com.lordoftheepgs.core.ingest

import com.lordoftheepgs.core.model.ChannelId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WizardSaveTest {
    @Test fun codecRoundTrips() {
        val s = WizardSaved(listOf(3, 4), listOf(SavedOverride("a:1", "x", null), SavedOverride("a:2", "y", "old")))
        assertEquals(s, WizardSaveCodec.decode(WizardSaveCodec.encode(s)))
    }

    @Test fun badTextDecodesToNull() {
        assertNull(WizardSaveCodec.decode(null))
        assertNull(WizardSaveCodec.decode(""))
        assertNull(WizardSaveCodec.decode("[1,"))
        assertTrue(WizardSaveCodec.decode("{}")!!.isEmpty)
    }

    @Test fun newRulesSkipsStoredAndRepeats() {
        val hide = Rule.Hide(Selector.Id(ChannelId("a:1")), "r")
        val clean = Rule.CleanNames()
        val out = WizardDiff.newRules(listOf(hide, clean, clean), listOf(RuleCodec.encode(hide)))
        assertEquals(listOf(RuleCodec.encode(clean)), out)
    }

    @Test fun overrideChangesKeepPrevious() {
        val ch = WizardDiff.overrideChanges(
            mapOf(ChannelId("a:1") to "x", ChannelId("a:2") to "y", ChannelId("a:3") to "z"),
            mapOf("a:1" to "x", "a:2" to "old"),
        )
        assertEquals(listOf(SavedOverride("a:2", "y", "old"), SavedOverride("a:3", "z", null)), ch)
    }

    @Test fun undoRestoresDeletesAndRespectsLaterEdits() {
        val saved = listOf(SavedOverride("a:2", "y", "old"), SavedOverride("a:3", "z", null), SavedOverride("a:4", "w", null))
        val undo = WizardDiff.undoOverrides(saved, mapOf("a:2" to "y", "a:3" to "z", "a:4" to "changed"))
        assertEquals(mapOf("a:2" to "old"), undo.restore)
        assertEquals(listOf("a:3"), undo.delete)
    }
}
