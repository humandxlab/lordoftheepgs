@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.wizard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LocalGuideColors
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import com.lordoftheepgs.core.ingest.Decision
import com.lordoftheepgs.core.ingest.StepChanges
import com.lordoftheepgs.core.ingest.WizardStep

/**
 * The EPG Wizard, one step at a time. [onAnswer] gets a row id and whether it was accepted.
 * [onSkip] leaves the remaining rows of the step unchanged and moves on.
 */
@Composable
fun EpgWizardScreen(
    state: WizardUiState,
    onAnswer: (rowId: String, accepted: Boolean) -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The app shell already applies the TV safe area around this screen.
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.l)) {
        when (state) {
            is WizardUiState.Step -> StepContent(state, onAnswer, onSkip, onBack, onUndo)
            is WizardUiState.Summary -> SummaryContent(state, onBack, onUndo, onFinish)
        }
    }
}

@Composable
private fun ColumnScope.StepContent(
    state: WizardUiState.Step,
    onAnswer: (String, Boolean) -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onUndo: () -> Unit,
) {
    val first = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
        Text(state.progress, style = LotType.Label, color = LotSurface.TextSecondary)
        Text(state.title, style = LotType.Title, color = LotSurface.TextPrimary)
        Text(state.intro, style = LotType.Body, color = LotSurface.TextSecondary, maxLines = 2)
    }
    if (state.rows.isEmpty()) {
        Text("Nothing to change in this step.", style = LotType.Headline, color = LotSurface.TextPrimary)
    }
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(LotSpace.m),
        contentPadding = PaddingValues(vertical = LotSpace.xs),
    ) {
        items(state.rows, key = { it.id }) { row ->
            ProposalRow(row, onAnswer, if (row.id == state.rows.firstOrNull { it.actionable }?.id) first else null)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        LotButton(
            if (state.pending > 0) "Skip step (${state.pending} unanswered)" else "Next",
            onSkip,
            primary = state.pending == 0,
            modifier = if (state.rows.none { it.actionable }) Modifier.focusRequester(first) else Modifier,
        )
        if (state.canGoBack) LotButton("Back", onBack)
        if (state.canUndo) LotButton("Undo", onUndo)
    }
    LaunchedEffect(state.number) { runCatching { first.requestFocus() } }
}

@Composable
private fun ProposalRow(row: WizardRowUi, onAnswer: (String, Boolean) -> Unit, focus: FocusRequester?) {
    val colors = LocalGuideColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(LotSurface.Surface, LotShape.Card)
            .padding(horizontal = LotSpace.xl, vertical = LotSpace.l),
        verticalArrangement = Arrangement.spacedBy(LotSpace.s),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m), verticalAlignment = Alignment.CenterVertically) {
            if (row.suggested) {
                Text(
                    "Suggested",
                    Modifier.background(colors.catchUp.copy(alpha = 0.18f), LotShape.Pill).padding(horizontal = LotSpace.m, vertical = 2.dp),
                    style = LotType.Caption,
                    color = colors.catchUp,
                )
            }
            Text(row.title, style = LotType.Headline, color = LotSurface.TextPrimary, modifier = Modifier.weight(1f))
            when (row.decision) {
                Decision.Accepted -> Text("Accepted", style = LotType.Label, color = LotSurface.TextPrimary)
                Decision.Rejected -> Text("Rejected", style = LotType.Label, color = LotSurface.TextSecondary)
                Decision.Pending -> Unit
            }
        }
        if (row.detail.isNotBlank()) Text(row.detail, style = LotType.Body, color = LotSurface.TextSecondary)
        if (row.evidenceText != null) {
            Text("${row.evidenceLabel ?: "Evidence"}: ${row.evidenceText}", style = LotType.Body, color = LotSurface.TextSecondary)
        }
        if (row.actionable) {
            Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
                LotButton(
                    "Accept",
                    { onAnswer(row.id, true) },
                    primary = row.decision == Decision.Pending,
                    modifier = if (focus != null) Modifier.focusRequester(focus) else Modifier,
                )
                LotButton("Reject", { onAnswer(row.id, false) })
            }
        }
    }
}

@Composable
private fun ColumnScope.SummaryContent(state: WizardUiState.Summary, onBack: () -> Unit, onUndo: () -> Unit, onFinish: () -> Unit) {
    val apply = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(LotSpace.xs)) {
        Text("Summary", style = LotType.Title, color = LotSurface.TextPrimary)
        Text(
            "${state.accepted} change(s) accepted, ${state.report.total} channel change(s). Originals are kept and every change can be undone.",
            style = LotType.Body,
            color = LotSurface.TextSecondary,
        )
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LotSpace.m), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)) {
        items(state.report.byStep.entries.toList(), key = { it.key?.name ?: "other" }) { (step, changes) ->
            SummaryStep(step, changes)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        LotButton("Apply changes", onFinish, primary = true, modifier = Modifier.focusRequester(apply))
        LotButton("Back", onBack)
        if (state.canUndo) LotButton("Undo", onUndo)
    }
    LaunchedEffect(Unit) { runCatching { apply.requestFocus() } }
}

@Composable
private fun SummaryStep(step: WizardStep?, changes: StepChanges) {
    Column(
        Modifier.fillMaxWidth().background(LotSurface.Surface, LotShape.Card).padding(horizontal = LotSpace.xl, vertical = LotSpace.l),
        verticalArrangement = Arrangement.spacedBy(LotSpace.xs),
    ) {
        Text("${step?.let(WizardUiState::stepTitle) ?: "Other rules"}: ${changes.count}", style = LotType.Headline, color = LotSurface.TextPrimary)
        changes.entries.take(5).forEach { Text(it.explanation, style = LotType.Body, color = LotSurface.TextSecondary) }
        if (changes.count > 5) Text("and ${changes.count - 5} more", style = LotType.Body, color = LotSurface.TextSecondary)
    }
}
