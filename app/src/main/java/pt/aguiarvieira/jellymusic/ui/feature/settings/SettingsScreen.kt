package pt.aguiarvieira.jellymusic.ui.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import pt.aguiarvieira.jellymusic.data.listenbrainz.ListenBrainzConnection
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pt.aguiarvieira.jellymusic.domain.model.AudioCodec
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainMode
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainSettings
import pt.aguiarvieira.jellymusic.domain.model.STREAM_BITRATE_OPTIONS
import pt.aguiarvieira.jellymusic.domain.model.STREAM_CACHE_SIZE_OPTIONS_GB
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import pt.aguiarvieira.jellymusic.domain.model.UserSession

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenAbout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.streamSettings.collectAsStateWithLifecycle()
    val dynamicTheme by viewModel.dynamicAlbumTheme.collectAsStateWithLifecycle()
    val lyricsEnabled by viewModel.lyricsEnabled.collectAsStateWithLifecycle()
    val autoplay by viewModel.autoplay.collectAsStateWithLifecycle()
    val mobileSettings by viewModel.mobileStreamSettings.collectAsStateWithLifecycle()
    val streamCacheGb by viewModel.streamCacheGb.collectAsStateWithLifecycle()
    val streamCacheUsed by viewModel.streamCacheUsedBytes.collectAsStateWithLifecycle()
    val downloadSettings by viewModel.downloadSettings.collectAsStateWithLifecycle()
    val replayGain by viewModel.replayGainSettings.collectAsStateWithLifecycle()
    val downloadFavorites by viewModel.downloadFavorites.collectAsStateWithLifecycle()
    val downloadFavoritesOnMetered by viewModel.downloadFavoritesOnMetered.collectAsStateWithLifecycle()
    val listenBrainzConnection by viewModel.listenBrainzConnection.collectAsStateWithLifecycle()
    val listenBrainzStatus by viewModel.listenBrainzStatus.collectAsStateWithLifecycle()
    val pendingListens by viewModel.pendingListens.collectAsStateWithLifecycle()
    val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
    val account by viewModel.session.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Color from album art", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Tint the album and player screens using the cover.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = dynamicTheme, onCheckedChange = viewModel::setDynamicAlbumTheme)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lyrics", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Show lyrics on the now-playing screen for songs that have them. " +
                            "Off leaves the cover its full size.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = lyricsEnabled, onCheckedChange = viewModel::setLyricsEnabled)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Autoplay", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "When the queue ends, keep playing similar songs. Not with repeat on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoplay, onCheckedChange = viewModel::setAutoplay)
            }

            // Recovery for a corrupt cached cover: wipes Coil's image cache so artwork re-fetches.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear image cache", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Fixes covers stuck on a placeholder. Artwork re-downloads as needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        viewModel.clearImageCache {
                            Toast.makeText(context, "Image cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Text("Clear", modifier = Modifier.padding(start = 8.dp))
                }
            }

            HorizontalDivider()

            Text(
                text = "Playback",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("Loudness normalization", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Even out volume using the server's ReplayGain scan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReplayGainMode.entries.forEach { mode ->
                    FilterChip(
                        selected = replayGain.mode == mode,
                        onClick = { viewModel.setReplayGainMode(mode) },
                        label = { Text(mode.label) },
                    )
                }
            }
            Text(
                text = replayGain.mode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (replayGain.enabled) {
                // Local draft for smooth dragging; persisted only when the gesture finishes.
                var preampDraft by remember { mutableFloatStateOf(replayGain.preampDb) }
                LaunchedEffect(replayGain.preampDb) { preampDraft = replayGain.preampDb }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pre-amp", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text(
                        text = "%+.1f dB".format(preampDraft),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = preampDraft,
                    onValueChange = { preampDraft = it },
                    onValueChangeFinished = { viewModel.setReplayGainPreampDb(preampDraft) },
                    valueRange = ReplayGainSettings.PREAMP_MIN_DB..ReplayGainSettings.PREAMP_MAX_DB,
                )
                Text(
                    text = "Applies on top of each track's gain. Changes take effect immediately, " +
                        "including on the current track.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider()

            Text(
                text = "Streaming",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            QualityControls(
                codecs = capabilities.transcodeCodecs,
                title = "Transcode on Wi-Fi",
                settings = settings,
                onDescription = "Server transcodes to a smaller stream.",
                offDescription = "Play the original file (direct play).",
                onTranscode = viewModel::setTranscode,
                onCodec = viewModel::setCodec,
                onBitrate = viewModel::setBitrate,
            )

            QualityControls(
                codecs = capabilities.transcodeCodecs,
                title = "Transcode on mobile data",
                settings = mobileSettings,
                onDescription = "Server transcodes to a smaller stream on mobile data.",
                offDescription = "Play the original file on mobile data too.",
                onTranscode = viewModel::setMobileTranscode,
                onCodec = viewModel::setMobileCodec,
                onBitrate = viewModel::setMobileBitrate,
            )

            Text(
                text = "Changes apply to the next track — the currently playing track keeps its quality. " +
                    "A better copy already in the cache is always played instead, without using data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Streaming cache", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Songs are downloaded whole, together with the next few, and kept on the device " +
                    "so replays use no data. The oldest are removed when the cache is full." +
                    (streamCacheUsed?.let { "\nUsing ${formatBytes(it)} of $streamCacheGb GB." } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                STREAM_CACHE_SIZE_OPTIONS_GB.forEach { gb ->
                    FilterChip(
                        selected = streamCacheGb == gb,
                        onClick = { viewModel.setStreamCacheGb(gb) },
                        label = { Text("$gb GB") },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Clear streaming cache",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        viewModel.clearStreamCache {
                            Toast.makeText(context, "Streaming cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Text("Clear", modifier = Modifier.padding(start = 8.dp))
                }
            }

            HorizontalDivider()

            Text(
                text = "Offline",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            QualityControls(
                codecs = capabilities.transcodeCodecs,
                title = "Transcode downloads",
                settings = downloadSettings,
                onDescription = "Downloads are converted to save space on the device.",
                offDescription = "Download the original files. Set separately from streaming, so you can " +
                    "keep good quality offline while streaming smaller.",
                onTranscode = viewModel::setDownloadTranscode,
                onCodec = viewModel::setDownloadCodec,
                onBitrate = viewModel::setDownloadBitrate,
            )

            Text(
                text = "Applies to new downloads — files already on the device keep the format they " +
                    "were downloaded in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Download favourites to device", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Keep your hearted tracks, albums and playlists available offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = downloadFavorites, onCheckedChange = viewModel::setDownloadFavorites)
            }

            if (downloadFavorites) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow on mobile data", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "By default, favourites only download on Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = downloadFavoritesOnMetered,
                        onCheckedChange = viewModel::setDownloadFavoritesOnMetered,
                    )
                }
            }

            // Entry point to the offline downloads manager.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDownloads)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                    Text("Downloads", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Manage offline albums and tracks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }

            HorizontalDivider()

            ListenBrainzSection(
                connection = listenBrainzConnection,
                status = listenBrainzStatus,
                pendingListens = pendingListens,
                onConnect = viewModel::connectListenBrainz,
                onDisconnect = viewModel::disconnectListenBrainz,
            )

            HorizontalDivider()

            account?.let { session ->
                AccountSection(session = session, onSignOut = viewModel::signOut)
                HorizontalDivider()
            }

            // Changelog and About are always the last two entries (changelog first). See CLAUDE.md.
            SettingsNavRow(
                icon = Icons.Filled.History,
                title = "Changelog",
                subtitle = "What's new in each version",
                onClick = onOpenChangelog,
            )
            SettingsNavRow(
                icon = Icons.Filled.Info,
                title = "About",
                subtitle = "Version and source code",
                onClick = onOpenAbout,
            )
        }
    }
}

/** The signed-in account and server, with sign-out (the way to switch to another server). */
@Composable
private fun AccountSection(session: UserSession, onSignOut: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.AccountCircle, contentDescription = null)
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(session.userName.ifBlank { "Account" }, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${session.serverName.ifBlank { session.serverUrl }} · ${session.type.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { confirming = true }) { Text("Sign out") }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Sign out?") },
            text = {
                Text(
                    "Playback stops. Downloads and caches are kept if you sign back in to this server, " +
                        "and cleared if you sign in to a different one.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onSignOut()
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

/**
 * A "transcode" switch with its codec and bitrate pickers, shown while it's on. Used for Wi-Fi
 * streaming, mobile-data streaming and downloads.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityControls(
    title: String,
    settings: StreamSettings,
    onDescription: String,
    offDescription: String,
    onTranscode: (Boolean) -> Unit,
    onCodec: (AudioCodec) -> Unit,
    onBitrate: (Int) -> Unit,
    codecs: List<AudioCodec> = AudioCodec.entries,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (settings.transcode) onDescription else offDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = settings.transcode, onCheckedChange = onTranscode)
        }

        if (settings.transcode) {
            Text("Codec", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                codecs.forEach { codec ->
                    FilterChip(
                        selected = settings.codec == codec,
                        onClick = { onCodec(codec) },
                        label = { Text(codec.label) },
                    )
                }
            }

            Text("Max bitrate", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                STREAM_BITRATE_OPTIONS.forEach { kbps ->
                    FilterChip(
                        selected = settings.maxBitrateKbps == kbps,
                        onClick = { onBitrate(kbps) },
                        label = { Text("$kbps kbps") },
                    )
                }
            }
        }
    }
}

/**
 * Connects a ListenBrainz account with the user's token, or shows the connected account. The token
 * field stays available when the server has started rejecting the stored token, to replace it.
 */
@Composable
private fun ListenBrainzSection(
    connection: ListenBrainzConnection?,
    status: ListenBrainzStatus,
    pendingListens: Int,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var token by rememberSaveable { mutableStateOf("") }
    val connecting = status is ListenBrainzStatus.Connecting
    // Once a token is accepted, don't keep it around in the (hidden) field.
    LaunchedEffect(connection) { if (connection != null && !connection.tokenRejected) token = "" }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Scrobbling",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (connection != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ListenBrainz", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Connected as ${connection.userName}" +
                            if (pendingListens > 0) {
                                "\n$pendingListens ${if (pendingListens == 1) "listen" else "listens"} waiting to be sent"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDisconnect) { Text("Disconnect") }
            }
            if (connection.tokenRejected) {
                Text(
                    text = "ListenBrainz no longer accepts this token, so listens are kept on the device. " +
                        "Paste a new token to resume.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            Column {
                Text("ListenBrainz", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "Record what you listen to on your ListenBrainz profile. Listens made offline " +
                        "are sent once you're back online.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (connection == null || connection.tokenRejected) {
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("User token") },
                singleLine = true,
                enabled = !connecting,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConnect(token) }),
                isError = status is ListenBrainzStatus.Error,
                supportingText = {
                    Text((status as? ListenBrainzStatus.Error)?.message ?: "Find it on your ListenBrainz settings page.")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = { uriHandler.openUri(LISTENBRAINZ_SETTINGS_URL) }) { Text("Get token") }
                Button(onClick = { onConnect(token) }, enabled = !connecting && token.isNotBlank()) {
                    Text(if (connecting) "Connecting…" else "Connect")
                }
            }
        }
    }
}

private const val LISTENBRAINZ_SETTINGS_URL = "https://listenbrainz.org/settings/"

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%.0f KB".format(bytes / 1024.0)
}

/** A tappable settings entry that navigates to a sub-screen (icon · title/subtitle · chevron). */
@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null)
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

private val ReplayGainMode.label: String
    get() = when (this) {
        ReplayGainMode.OFF -> "Off"
        ReplayGainMode.TRACK -> "Track"
        ReplayGainMode.ALBUM -> "Album"
        ReplayGainMode.AUTO -> "Auto"
    }

private val ReplayGainMode.description: String
    get() = when (this) {
        ReplayGainMode.OFF -> "Tracks play at their original level."
        ReplayGainMode.TRACK -> "Every track is levelled on its own, so everything plays equally loud."
        ReplayGainMode.ALBUM -> "Each album is levelled as a whole, keeping its quiet and loud tracks " +
            "as mixed. Tracks without an album gain fall back to their own."
        ReplayGainMode.AUTO -> "Album levelling while you play an album (in order or shuffled); " +
            "track levelling for shuffled mixes and mixed playlists."
    }
