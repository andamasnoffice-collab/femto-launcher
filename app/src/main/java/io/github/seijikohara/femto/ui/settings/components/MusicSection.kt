package io.github.seijikohara.femto.ui.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.seijikohara.femto.R
import io.github.seijikohara.femto.ui.settings.SettingsAction
import io.github.seijikohara.femto.ui.settings.SettingsUiState

/** Music-card preferences are separate from the dashboard panel list. */
@Composable
internal fun MusicSection(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) = Column {
    SwitchRow(
        title = stringResource(R.string.settings_group_panel_music),
        checked = uiState.showMusic,
        onCheckedChange = { onAction(SettingsAction.SetShowMusic(it)) },
    )
    AnimatedVisibility(visible = uiState.showMusic) {
        Column {
            SwitchRow(
                title = stringResource(R.string.settings_group_panel_music_spectrum),
                checked = uiState.musicSpectrum,
                onCheckedChange = { onAction(SettingsAction.SetMusicSpectrum(it)) },
                summary = stringResource(R.string.settings_panel_music_spectrum_desc),
            )
            SwitchRow(
                title = stringResource(R.string.settings_group_panel_music_album),
                checked = uiState.musicShowAlbum,
                onCheckedChange = { onAction(SettingsAction.SetMusicShowAlbum(it)) },
                summary = stringResource(R.string.settings_panel_music_album_desc),
            )
            SwitchRow(
                title = stringResource(R.string.settings_group_panel_music_art),
                checked = uiState.musicShowArt,
                onCheckedChange = { onAction(SettingsAction.SetMusicShowArt(it)) },
                summary = stringResource(R.string.settings_panel_music_art_desc),
            )
        }
    }
    Text(
        text = "Lyrics overlay settings will be configured here.",
        style = MaterialTheme.typography.bodyMedium,
    )
}
