/*
 * Copyright (c) 2026 NobiFile contributors
 *
 * Sidebar entries that open a companion app's storage inside NobiFile
 * instead of launching the app: Nobi Code's workspace folder and Nobi
 * Terminal's home directory, each exposed through the app's own
 * DocumentsProvider. Both need a one-time Storage Access Framework
 * grant; until Sam grants it, tapping the entry opens the system folder
 * picker prefilled at the target folder. Nothing here assumes the grant
 * exists. (Device evidence, 2026-11-01 grant log: Nobi Code's provider
 * is com.nobicode.editor.documents, not the external-storage provider.)
 */

package me.zhanghai.android.files.navigation

import android.net.Uri
import android.provider.DocumentsContract
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.nobifile.manager.R
import me.zhanghai.android.files.app.contentResolver
import me.zhanghai.android.files.file.DocumentTreeUri
import me.zhanghai.android.files.file.asDocumentTreeUriOrNull
import me.zhanghai.android.files.settings.SettingLiveData
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

enum class NobiTreeTarget(
    @DrawableRes val iconRes: Int,
    @StringRes val titleRes: Int,
    val authority: String,
    val documentId: String
) {
    NOBI_CODE(
        R.drawable.nobi_nav_nobicode, R.string.navigation_nobi_code,
        "com.nobicode.editor.documents",
        "/data/user/0/com.nobicode.editor/files/public/NobiCode"
    ),
    NOBI_TERMINAL(
        R.drawable.nobi_nav_nobiterminal, R.string.navigation_nobi_terminal,
        "com.nobiterminal.documents", "/data/data/com.nobiterminal/files/home"
    );

    val treeUri: Uri
        get() = DocumentsContract.buildTreeDocumentUri(authority, documentId)

    val initialDocumentUri: Uri
        get() = DocumentsContract.buildDocumentUri(authority, documentId)

    fun findCoveringGrant(): Uri? {
        val targetTreeUriString = treeUri.toString()
        val wantedId = documentId.trimEnd('/')
        for (permission in contentResolver.persistedUriPermissions) {
            if (!permission.isReadPermission) {
                continue
            }
            val grantedTreeUri = permission.uri.asDocumentTreeUriOrNull() ?: continue
            if (grantedTreeUri.value.authority != authority) {
                continue
            }
            val grantedDocumentId = try {
                DocumentsContract.getTreeDocumentId(grantedTreeUri.value)
            } catch (e: IllegalArgumentException) {
                null
            } ?: continue
            val grantedId = grantedDocumentId.trimEnd('/')
            val grantedTreeUriString = grantedTreeUri.value.toString()
            if (grantedId == wantedId ||
                wantedId.startsWith("$grantedId/") ||
                targetTreeUriString.startsWith(grantedTreeUriString) ||
                grantedTreeUriString.startsWith(targetTreeUriString)
            ) {
                return grantedTreeUri.value
            }
        }
        return null
    }
}

/**
 * Per-shortcut saved folder, exactly like the External Storage shortcut:
 * the tree URI the system picker returned is saved with its persistable
 * grant, so every later tap opens that same folder directly instead of
 * re-asking. Nobi Code and Nobi Terminal each keep their own.
 */
val NobiTreeTarget.savedUriSetting: SettingLiveData<String>
    get() = when (this) {
        NobiTreeTarget.NOBI_CODE -> Settings.NOBI_CODE_SHORTCUT_URI
        NobiTreeTarget.NOBI_TERMINAL -> Settings.NOBI_TERMINAL_SHORTCUT_URI
    }

val NobiTreeTarget.savedNameSetting: SettingLiveData<String>
    get() = when (this) {
        NobiTreeTarget.NOBI_CODE -> Settings.NOBI_CODE_SHORTCUT_NAME
        NobiTreeTarget.NOBI_TERMINAL -> Settings.NOBI_TERMINAL_SHORTCUT_NAME
    }

fun NobiTreeTarget.savedTreeUri(): DocumentTreeUri? =
    savedUriSetting.valueCompat.takeIf { it.isNotEmpty() }
        ?.let { Uri.parse(it).asDocumentTreeUriOrNull() }

fun NobiTreeTarget.hasSavedGrant(treeUri: DocumentTreeUri): Boolean =
    contentResolver.persistedUriPermissions.any {
        it.isReadPermission && it.uri == treeUri.value
    }
