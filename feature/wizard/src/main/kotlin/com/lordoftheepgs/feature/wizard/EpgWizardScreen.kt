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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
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
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
    Text(state.progress, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(state.title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text(state.intro, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.rows.isEmpty()) {
        Text("Nothing to change in this step.", fontSize = 20.sp)
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.rows, key = { it.id }) { row -> ProposalRow(row, onAnswer) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.canGoBack) Button(onClick = onBack) { Text("Back") }
        if (state.canUndo) Button(onClick = onUndo) { Text("Undo") }
        Button(onClick = onSkip) {
            Text(if (state.pending > 0) "Skip step (${state.pending} unanswered)" else "Next")
        }
    }
}

@Composable
private fun ProposalRow(row: WizardRowUi, onAnswer: (String, Boolean) -> Unit) {
    val colors = LocalGuideColors.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.cell, shape)
            .border(1.dp, colors.gapOutline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (row.suggested) Text("Suggested", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.catchUp)
            Text(row.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        if (row.detail.isNotBlank()) Text(row.detail, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (row.evidenceText != null) {
            Text("${row.evidenceLabel ?: "Evidence"}: ${row.evidenceText}", fontSize = 16.sp)
        }
        if (row.actionable) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onAnswer(row.id, true) }) { Text("Accept") }
                Button(onClick = { onAnswer(row.id, false) }) { Text("Reject") }
                when (row.decision) {
                    Decision.Accepted -> Text("Accepted", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Decision.Rejected -> Text("Rejected", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Decision.Pending -> Unit
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SummaryContent(state: WizardUiState.Summary, onBack: () -> Unit, onUndo: () -> Unit, onFinish: () -> Unit) {
    Text("Summary", fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text(
        "${state.accepted} change(s) accepted, ${state.report.total} channel change(s). Originals are kept and every change can be undone.",
        fontSize = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.report.byStep.entries.toList(), key = { it.key?.name ?: "other" }) { (step, changes) ->
            SummaryStep(step, changes)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onBack) { Text("Back") }
        if (state.canUndo) Button(onClick = onUndo) { Text("Undo") }
        Button(onClick = onFinish) { Text("Apply changes") }
    }
}

@Composable
private fun SummaryStep(step: WizardStep?, changes: StepChanges) {
    val colors = LocalGuideColors.current
    Column(Modifier.fillMaxWidth().background(colors.cell, RoundedCornerShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${step?.let(WizardUiState::stepTitle) ?: "Other rules"}: ${changes.count}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        changes.entries.take(5).forEach { Text(it.explanation, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (changes.count > 5) Text("and ${changes.count - 5} more", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
