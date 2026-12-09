package com.lordoftheepgs.feature.vod

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.BaseColumns

/**
 * One row for Android TV global search. [intentData] is delivered as the data of an
 * ACTION_VIEW intent to the app's main activity when the viewer picks the row, for example
 * "lotg://channel/<id>" or "lotg://programme/<channelId>/<startMs>".
 */
data class SearchHit(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val imageUrl: String? = null,
    val intentData: String,
    val mimeType: String? = null,
)

/**
 * Serves the Android TV search suggestions URI. The app sets [source] once at startup (a function from the
 * query text to hits; it is called on a binder thread, so read from memory or a quick query, never the network).
 * Register it in the app manifest with authority
 * `<applicationId>.search`, exported, with `android:searchSuggestAuthority` in searchable.xml.
 */
class GlobalSearchProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val query = uri.lastPathSegment?.takeIf { it != SearchManager.SUGGEST_URI_PATH_QUERY }
            ?: selectionArgs?.firstOrNull().orEmpty()
        val cursor = MatrixCursor(COLUMNS)
        val hits = if (query.isBlank()) emptyList() else runCatching { source?.invoke(query) }.getOrNull().orEmpty()
        hits.take(MAX_HITS).forEach { h ->
            cursor.addRow(
                arrayOf<Any?>(
                    h.id,
                    h.title,
                    h.subtitle,
                    h.imageUrl,
                    h.mimeType,
                    Intent.ACTION_VIEW,
                    h.intentData,
                    h.id,
                ),
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String = SearchManager.SUGGEST_MIME_TYPE
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val MAX_HITS = 25

        /** Set by the app at startup. */
        @Volatile
        var source: ((String) -> List<SearchHit>)? = null

        private val COLUMNS = arrayOf(
            BaseColumns._ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_RESULT_CARD_IMAGE,
            SearchManager.SUGGEST_COLUMN_CONTENT_TYPE,
            SearchManager.SUGGEST_COLUMN_INTENT_ACTION,
            SearchManager.SUGGEST_COLUMN_INTENT_DATA,
            SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA,
        )
    }
}
