package com.kaoyan.bell.core.audio

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns

/**
 * Helpers for the two ringtone entry points:
 *  - system ringtone picker (returns a content:// media URI, no storage permission),
 *  - SAF file picker for custom audio (persistable URI permission, no storage permission).
 */
object RingtonePicker {

    fun systemPickerIntent(): Intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择铃声")
    }

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /**
     * Best-effort display name for [uri]. Never throws and never returns blank.
     *
     * Every lookup below can fail for reasons outside our control: a provider that exposes
     * no title, a MediaStore URI we hold no read grant for, an OEM picker handing back an
     * opaque URI. Returning blank for all of those would be wrong — callers need to tell
     * "no custom ringtone" apart from "custom ringtone whose name we could not resolve",
     * so the last resort is [FALLBACK_NAME] rather than an empty string.
     */
    fun resolveName(context: Context, uri: Uri): String {
        // Ringtone.getTitle() is a platform type: it can hand back null even though its
        // signature says otherwise. Keep the result explicitly nullable so the compiler
        // makes us check it instead of silently propagating the null out of this function.
        val fromRingtone: String? = runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }.getOrNull()
        if (!fromRingtone.isNullOrBlank()) return fromRingtone

        val fromProvider: String? = runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        if (!fromProvider.isNullOrBlank()) return fromProvider

        return uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: FALLBACK_NAME
    }

    /** Shown when a custom ringtone is set but its real name cannot be resolved. */
    const val FALLBACK_NAME = "自定义铃声"
}
