package com.lordoftheepgs.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.lordoftheepgs.core.designsystem.LotButton
import com.lordoftheepgs.core.designsystem.LotSpace
import com.lordoftheepgs.core.designsystem.LotSurface
import com.lordoftheepgs.core.designsystem.LotType
import java.io.File

/** One row in the browser. */
private sealed interface Entry {
    val label: String
    data object Up : Entry { override val label = ".. (up)" }
    data class Dir(val file: File) : Entry { override val label get() = file.name.ifEmpty { file.path } + "/" }
    data class Item(val file: File) : Entry { override val label get() = file.name }
}

private fun rootLabel(f: File): String = when {
    f.path.startsWith("/storage/") || f.path.startsWith("/mnt/media_rw/") -> "Drive: ${f.name}"
    f.path.contains("/Android/data/") -> "This app's folder (${f.parentFile?.parentFile?.parentFile?.name ?: f.name})"
    else -> f.path
}

/**
 * Browses folders with the D-pad and picks one file whose extension is in [extensions] (lower case, no dot).
 * [roots] are the starting points (see [StorageRoots.list]). A folder that can't be read shows a message
 * instead of failing, since newer Android versions limit access to shared storage.
 */
@Composable
fun FileBrowser(
    roots: List<File>,
    extensions: Set<String>,
    onPick: (File) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dir by remember { mutableStateOf<File?>(null) }
    val exts = remember(extensions) { extensions.map { it.lowercase().removePrefix(".") }.toSet() }

    // Null from listFiles means the folder can't be read: no permission, or the drive was removed.
    val listing = remember(dir, roots) {
        val d = dir
        if (d == null) {
            Triple(roots.map { Entry.Dir(it) as Entry }, true, false)
        } else {
            val children = d.listFiles()
            if (children == null) {
                Triple(listOf<Entry>(Entry.Up), false, true)
            } else {
                val folders = children.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
                val files = children.filter { it.isFile && it.extension.lowercase() in exts }.sortedBy { it.name.lowercase() }
                Triple(listOf<Entry>(Entry.Up) + folders.map { Entry.Dir(it) } + files.map { Entry.Item(it) }, false, false)
            }
        }
    }
    val entries = listing.first
    val atRoots = listing.second
    val unreadable = listing.third
    val first = remember { FocusRequester() }
    LaunchedEffect(dir) { runCatching { first.requestFocus() } }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(LotSpace.m)) {
        Text("Choose a playlist file", style = LotType.Title, color = LotSurface.TextPrimary)
        Text(
            dir?.path ?: "Pick a place to look",
            style = LotType.Body,
            color = LotSurface.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when {
            unreadable -> Text(
                "This folder can't be opened. The TV may not allow access to it, or the drive was removed. Try the drive or app folders instead.",
                style = LotType.Body,
                color = androidx.tv.material3.MaterialTheme.colorScheme.error,
            )
            atRoots && roots.isEmpty() -> Text(
                "No readable storage found. Plug in a USB drive, or copy the file into this app's folder and try again.",
                style = LotType.Body,
                color = androidx.tv.material3.MaterialTheme.colorScheme.error,
            )
            !atRoots && entries.size == 1 -> Text(
                "No folders or ${exts.joinToString(", ") { ".$it" }} files here.",
                style = LotType.Body,
                color = LotSurface.TextSecondary,
            )
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LotSpace.s), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = LotSpace.s)) {
            itemsIndexed(entries, key = { i, e -> "$i:${e.label}" }) { i, e ->
                BrowserRow(
                    label = if (atRoots && e is Entry.Dir) rootLabel(e.file) else e.label,
                    trailing = if (e is Entry.Dir) "›" else null,
                    emphasised = e is Entry.Item,
                    onClick = {
                        when (e) {
                            Entry.Up -> dir = dir?.parentFile?.takeIf { p -> roots.any { r -> p.path.startsWith(r.path) } }
                            is Entry.Dir -> dir = e.file
                            is Entry.Item -> onPick(e.file)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().let { if (i == 0) it.focusRequester(first) else it },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LotButton("Cancel", onCancel, Modifier.width(160.dp))
        }
    }
}
