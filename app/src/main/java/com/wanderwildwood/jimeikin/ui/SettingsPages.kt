package com.wanderwildwood.jimeikin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wanderwildwood.jimeikin.R

/**
 * The pages behind Settings' first page. Sound and Music server are screens of their own and
 * are not listed. [ONLINE] is the full edition's; the store edition never opens it.
 */
enum class SettingsPage { FOLDERS, DOWNLOADS, PLAYBACK, ONLINE, BACKUP }

/**
 * What the top bar has to know about the page Settings is showing, and the page another screen
 * wants it opened at. The page itself is the settings screen's saved state.
 */
object SettingsBar {
    /** The page showing, or null on the first page and away from Settings. */
    var page by mutableStateOf<SettingsPage?>(null)
        private set

    /** Goes back to the first page; null when there is nowhere to go back to within Settings. */
    var back: (() -> Unit)? = null
        private set

    /** A page asked for from outside; Settings takes it and clears it. */
    var requested by mutableStateOf<SettingsPage?>(null)

    fun show(shown: SettingsPage, goBack: () -> Unit) {
        page = shown
        back = goBack
    }

    fun clear() {
        page = null
        back = null
    }
}

/** Tells the top bar which page is up, for as long as it is. */
@Composable
internal fun ShowInSettingsBar(page: SettingsPage?, onBack: () -> Unit) {
    DisposableEffect(page) {
        if (page != null) SettingsBar.show(page, onBack)
        onDispose { SettingsBar.clear() }
    }
}

/** The top bar's title while Settings is showing. */
@Composable
internal fun settingsBarTitle(): String = when (SettingsBar.page) {
    null -> stringResource(R.string.main_title_settings)
    SettingsPage.FOLDERS -> stringResource(R.string.settings_page_folders)
    SettingsPage.DOWNLOADS -> stringResource(R.string.settings_downloads)
    SettingsPage.PLAYBACK -> stringResource(R.string.settings_page_playback_title)
    SettingsPage.ONLINE -> onlineSettingsTitle() ?: stringResource(R.string.main_title_settings)
    SettingsPage.BACKUP -> stringResource(R.string.settings_page_backup)
}

/** A plain row that opens a page: its name, the value under it where there is one, a chevron. */
internal fun LazyListScope.settingsDoor(title: @Composable () -> String, onClick: () -> Unit, value: String? = null) {
    item {
        Box(Modifier.padding(horizontal = 16.dp)) {
            // A little closer than on the Radio tab, so the whole first page shows without a scrollbar.
            DoorRow(title = title(), onClick = onClick, note = value, pad = 8.dp)
        }
    }
}
