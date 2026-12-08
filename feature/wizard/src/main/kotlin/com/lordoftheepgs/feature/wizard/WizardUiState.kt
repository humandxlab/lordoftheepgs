package com.lordoftheepgs.feature.wizard

import com.lordoftheepgs.core.ingest.ChangeReport
import com.lordoftheepgs.core.ingest.Decision
import com.lordoftheepgs.core.ingest.EvidenceKind
import com.lordoftheepgs.core.ingest.WizardSession
import com.lordoftheepgs.core.ingest.WizardStep

/** One proposed change as shown on screen. */
data class WizardRowUi(
    val id: String,
    val title: String,
    val detail: String,
    val evidenceLabel: String?,
    val evidenceText: String?,
    val suggested: Boolean,
    val decision: Decision,
    val actionable: Boolean,
)

sealed interface WizardUiState {
    data class Step(
        val number: Int,
        val total: Int,
        val title: String,
        val intro: String,
        val rows: List<WizardRowUi>,
        val pending: Int,
        val canGoBack: Boolean,
        val canUndo: Boolean,
    ) : WizardUiState {
        val progress: String get() = "Step $number of $total"
    }

    data class Summary(val report: ChangeReport, val accepted: Int, val canUndo: Boolean) : WizardUiState

    companion object {
        /** [report] is the change report for the accepted rules; it is only read once the session is finished. */
        fun from(session: WizardSession, report: ChangeReport?): WizardUiState {
            if (session.finished) {
                return Summary(report ?: ChangeReport(emptyMap()), session.acceptedProposals().size, session.canUndo)
            }
            val rows = session.proposalsFor(session.step).map { p ->
                WizardRowUi(
                    id = p.id,
                    title = p.title,
                    detail = p.detail,
                    evidenceLabel = p.evidence?.let(::evidenceLabel),
                    evidenceText = p.evidenceText,
                    suggested = p.evidence == EvidenceKind.Suggested,
                    decision = session.decisionOf(p),
                    actionable = p.actionable,
                )
            }
            return Step(
                number = session.stepIndex + 1,
                total = session.stepCount,
                title = stepTitle(session.step),
                intro = stepIntro(session.step),
                rows = rows,
                pending = session.pendingInStep(),
                canGoBack = session.canGoBack,
                canUndo = session.canUndo,
            )
        }

        fun evidenceLabel(k: EvidenceKind): String = when (k) {
            EvidenceKind.SharedId -> "Shared id"
            EvidenceKind.NormalisedName -> "Same name"
            EvidenceKind.SimilarName -> "Similar name"
            EvidenceKind.Suggested -> "Suggested"
        }

        fun stepTitle(s: WizardStep): String = when (s) {
            WizardStep.LINEUP -> "Your lineup"
            WizardStep.GROUPS -> "Groups"
            WizardStep.NAMES -> "Names and logos"
            WizardStep.MATCHING -> "Guide matching"
            WizardStep.GAPS -> "Guide gaps"
            WizardStep.CONTENT_FILTER -> "Content filter"
        }

        fun stepIntro(s: WizardStep): String = when (s) {
            WizardStep.LINEUP -> "Choose which regions to keep. Hidden channels stay in your provider lineup."
            WizardStep.GROUPS -> "Channels can appear in more than one group."
            WizardStep.NAMES -> "Tidy names and hide duplicates. Originals are kept."
            WizardStep.MATCHING -> "Pick the guide channel for each unmatched channel. Nothing is chosen for you."
            WizardStep.GAPS -> "Channels with missing or old listings. For information only."
            WizardStep.CONTENT_FILTER -> "Optional. Hide explicit channels."
        }
    }
}
