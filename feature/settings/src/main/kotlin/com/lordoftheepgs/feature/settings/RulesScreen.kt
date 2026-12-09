@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lordoftheepgs.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotShape
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType

/** Saved rules in the order they apply, each with a plain-language summary. Hosted inside the app shell (safe area applied there). */
@Composable
fun RulesScreen(
    rules: List<String>,
    onDelete: (index: Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenWizard: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        Text("Rules", style = LotType.Title, color = LotSurface.TextPrimary)
        Text("Rules apply from top to bottom.", style = LotType.Body, color = LotSurface.TextSecondary)
        if (rules.isEmpty()) {
            com.lordoftheepgs.core.designsystem.EmptyState(
                title = "No rules yet",
                body = "The EPG Wizard saves your answers as rules, like hiding a group or fixing a channel's guide.",
                modifier = Modifier.weight(1f),
                actionLabel = if (onOpenWizard != null) "Open EPG Wizard" else null,
                onAction = onOpenWizard,
            )
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(LotSpace.s),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = LotSpace.s),
            ) {
                itemsIndexed(rules, key = { i, s -> "$i:$s" }) { index, summary ->
                    Row(
                        Modifier.fillMaxWidth().height(64.dp)
                            .background(LotSurface.Ink.copy(alpha = 0.06f), LotShape.Card)
                            .padding(horizontal = LotSpace.xl),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LotSpace.l),
                    ) {
                        Text("${index + 1}", style = LotType.Headline, color = LotSurface.TextSecondary)
                        Text(summary, Modifier.weight(1f), style = LotType.BodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (index > 0) LotButton("Move up", { onMove(index, index - 1) })
                        if (index < rules.lastIndex) LotButton("Move down", { onMove(index, index + 1) })
                        LotButton("Delete", { onDelete(index) })
                    }
                }
            }
        }
    }
}
