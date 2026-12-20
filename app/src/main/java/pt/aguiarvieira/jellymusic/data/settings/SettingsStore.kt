package pt.aguiarvieira.jellymusic.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import pt.aguiarvieira.jellymusic.domain.model.AlbumSort
import pt.aguiarvieira.jellymusic.domain.model.AudioCodec
import pt.aguiarvieira.jellymusic.domain.model.DEFAULT_STREAM_CACHE_GB
import pt.aguiarvieira.jellymusic.domain.model.MusicLibrary
import pt.aguiarvieira.jellymusic.domain.model.PlaybackModes
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainMode
import pt.aguiarvieira.jellymusic.domain.model.ReplayGainSettings
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "jellymusic_settings")

/**
 * Non-secret user settings: the selected music library and audio-quality preferences. Backed by
 * DataStore (the access token lives in [pt.aguiarvieira.jellymusic.data.auth.CredentialStore] instead).
 */
@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val selectedLibrary: Flow<MusicLibrary?> = context.dataStore.data.map { prefs ->
        val id = prefs[KEY_LIBRARY_ID] ?: return@map null
        MusicLibrary(id = id, name = prefs[KEY_LIBRARY_NAME] ?: "")
    }

    val streamSettings: Flow<StreamSettings> = context.dataStore.data.map { prefs ->
        StreamSettings(
            transcode = prefs[KEY_STREAM_TRANSCODE] ?: false,
            codec = prefs[KEY_STREAM_CODEC]?.let { runCatching { AudioCodec.valueOf(it) }.getOrNull() }
                ?: AudioCodec.OPUS,
            maxBitrateKbps = prefs[KEY_STREAM_BITRATE] ?: 320,
        )
    }

    /**
     * Streaming preferences on a **metered** network (mobile data); [streamSettings] applies on
     * Wi-Fi. Until the user sets them, they mirror the Wi-Fi settings, so nothing changes for anyone
     * who never opens them.
     */
    val mobileStreamSettings: Flow<StreamSettings> = context.dataStore.data.map { prefs ->
        StreamSettings(
            transcode = prefs[KEY_MOBILE_TRANSCODE] ?: prefs[KEY_STREAM_TRANSCODE] ?: false,
            codec = (prefs[KEY_MOBILE_CODEC] ?: prefs[KEY_STREAM_CODEC])
                ?.let { runCatching { AudioCodec.valueOf(it) }.getOrNull() }
                ?: AudioCodec.OPUS,
            maxBitrateKbps = prefs[KEY_MOBILE_BITRATE] ?: prefs[KEY_STREAM_BITRATE] ?: 320,
        )
    }

    /** Size limit of the streaming cache, in GB. */
    val streamCacheGb: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_STREAM_CACHE_GB] ?: DEFAULT_STREAM_CACHE_GB
    }

    /**
     * Transcode preferences for **downloads**, independent of [streamSettings]. Downloads normally
     * run on Wi-Fi and are kept, so the trade-off is storage rather than bandwidth: a user may well
     * want original (or high-bitrate) files on device while still streaming a small transcode.
     * Defaults to off (original files).
     */
    val downloadSettings: Flow<StreamSettings> = context.dataStore.data.map { prefs ->
        StreamSettings(
            transcode = prefs[KEY_DOWNLOAD_TRANSCODE] ?: false,
            codec = prefs[KEY_DOWNLOAD_CODEC]?.let { runCatching { AudioCodec.valueOf(it) }.getOrNull() }
                ?: AudioCodec.OPUS,
            maxBitrateKbps = prefs[KEY_DOWNLOAD_BITRATE] ?: 320,
        )
    }

    /**
     * ReplayGain (loudness-normalization) playback preferences. Defaults to track gain, 0 dB preamp.
     * Installs from before the mode setting only have the old on/off switch, which meant track gain.
     */
    val replayGainSettings: Flow<ReplayGainSettings> = context.dataStore.data.map { prefs ->
        ReplayGainSettings(
            mode = prefs[KEY_REPLAYGAIN_MODE]?.let { runCatching { ReplayGainMode.valueOf(it) }.getOrNull() }
                ?: if (prefs[KEY_REPLAYGAIN_ENABLED] == false) ReplayGainMode.OFF else ReplayGainMode.TRACK,
            preampDb = prefs[KEY_REPLAYGAIN_PREAMP_DB] ?: 0f,
        )
    }

    /** Whether the album/player surfaces retint to the album art. Defaults on. */
    val dynamicAlbumTheme: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DYNAMIC_ALBUM_THEME] ?: true
    }

    /**
     * Whether the now-playing screen fetches and shows lyrics. Defaults off: most libraries carry
     * lyrics for few tracks, and the box costs the cover some height wherever they do exist.
     */
    val lyricsEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_LYRICS_ENABLED] ?: false
    }

    /**
     * Whether a queue that is about to run out (repeat off) is extended with songs similar to its
     * last one, so playback doesn't just stop. Defaults on.
     */
    val autoplay: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTOPLAY] ?: true
    }

    /** Whether the user's favourites are auto-downloaded for offline listening. Defaults off. */
    val downloadFavorites: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DOWNLOAD_FAVORITES] ?: false
    }

    /** Whether favourite auto-downloads may run on a metered connection. Defaults off (Wi-Fi only). */
    val downloadFavoritesOnMetered: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DOWNLOAD_FAVORITES_METERED] ?: false
    }

    val albumSort: Flow<AlbumSort> = context.dataStore.data.map { prefs ->
        prefs[KEY_ALBUM_SORT]?.let { runCatching { AlbumSort.valueOf(it) }.getOrNull() }
            ?: AlbumSort.DEFAULT
    }

    val albumSortDescending: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_ALBUM_SORT_DESC] ?: false
    }

    /** Persisted shuffle/repeat, restored by the playback service so they survive restarts. */
    val playbackModes: Flow<PlaybackModes> = context.dataStore.data.map { prefs ->
        PlaybackModes(
            shuffle = prefs[KEY_PLAYBACK_SHUFFLE] ?: false,
            repeatMode = prefs[KEY_PLAYBACK_REPEAT] ?: PlaybackModes.DEFAULT_REPEAT_MODE,
        )
    }

    /** [pt.aguiarvieira.jellymusic.domain.model.UserSession.identityKey] of the last signed-in account. */
    suspend fun lastServerKey(): String? = context.dataStore.data.first()[KEY_LAST_SERVER]

    suspend fun setLastServerKey(key: String) {
        context.dataStore.edit { it[KEY_LAST_SERVER] = key }
    }

    /** Back to "All music" — library ids are per server. */
    suspend fun clearSelectedLibrary() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_LIBRARY_ID)
            prefs.remove(KEY_LIBRARY_NAME)
        }
    }

    suspend fun setSelectedLibrary(library: MusicLibrary) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LIBRARY_ID] = library.id
            prefs[KEY_LIBRARY_NAME] = library.name
        }
    }

    suspend fun setStreamTranscode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_STREAM_TRANSCODE] = enabled }
    }

    suspend fun setStreamCodec(codec: AudioCodec) {
        context.dataStore.edit { it[KEY_STREAM_CODEC] = codec.name }
    }

    suspend fun setStreamBitrate(kbps: Int) {
        context.dataStore.edit { it[KEY_STREAM_BITRATE] = kbps }
    }

    /** Writes all three mobile values at once, so they stop mirroring the Wi-Fi ones as a set. */
    suspend fun setMobileStreamSettings(settings: StreamSettings) {
        context.dataStore.edit {
            it[KEY_MOBILE_TRANSCODE] = settings.transcode
            it[KEY_MOBILE_CODEC] = settings.codec.name
            it[KEY_MOBILE_BITRATE] = settings.maxBitrateKbps
        }
    }

    suspend fun setStreamCacheGb(gb: Int) {
        context.dataStore.edit { it[KEY_STREAM_CACHE_GB] = gb }
    }

    suspend fun setDownloadTranscode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DOWNLOAD_TRANSCODE] = enabled }
    }

    suspend fun setDownloadCodec(codec: AudioCodec) {
        context.dataStore.edit { it[KEY_DOWNLOAD_CODEC] = codec.name }
    }

    suspend fun setDownloadBitrate(kbps: Int) {
        context.dataStore.edit { it[KEY_DOWNLOAD_BITRATE] = kbps }
    }

    suspend fun setReplayGainMode(mode: ReplayGainMode) {
        context.dataStore.edit { it[KEY_REPLAYGAIN_MODE] = mode.name }
    }

    suspend fun setReplayGainPreampDb(db: Float) {
        context.dataStore.edit { it[KEY_REPLAYGAIN_PREAMP_DB] = db }
    }

    suspend fun setDynamicAlbumTheme(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DYNAMIC_ALBUM_THEME] = enabled }
    }

    suspend fun setAutoplay(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTOPLAY] = enabled }
    }

    suspend fun setLyricsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_LYRICS_ENABLED] = enabled }
    }

    suspend fun setDownloadFavorites(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DOWNLOAD_FAVORITES] = enabled }
    }

    suspend fun setDownloadFavoritesOnMetered(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DOWNLOAD_FAVORITES_METERED] = enabled }
    }

    suspend fun setAlbumSort(sort: AlbumSort) {
        context.dataStore.edit { it[KEY_ALBUM_SORT] = sort.name }
    }

    suspend fun setAlbumSortDescending(descending: Boolean) {
        context.dataStore.edit { it[KEY_ALBUM_SORT_DESC] = descending }
    }

    suspend fun setPlaybackModes(shuffle: Boolean, repeatMode: Int) {
        context.dataStore.edit {
            it[KEY_PLAYBACK_SHUFFLE] = shuffle
            it[KEY_PLAYBACK_REPEAT] = repeatMode
        }
    }

    /**
     * One-time move to "repeat all" as the default. Older builds wrote repeat-off into this store on
     * every playback-mode change, so an install that upgrades carries a stored 0 that no user ever
     * chose and that the new default would never be seen through. Runs once per install; after it,
     * the stored value is whatever the user last picked.
     */
    suspend fun applyRepeatDefaultOnce() {
        context.dataStore.edit {
            if (it[KEY_REPEAT_DEFAULT_APPLIED] == true) return@edit
            it[KEY_REPEAT_DEFAULT_APPLIED] = true
            it[KEY_PLAYBACK_REPEAT] = PlaybackModes.DEFAULT_REPEAT_MODE
        }
    }

    private companion object {
        val KEY_LAST_SERVER = stringPreferencesKey("last_server_key")
        val KEY_LIBRARY_ID = stringPreferencesKey("selected_library_id")
        val KEY_LIBRARY_NAME = stringPreferencesKey("selected_library_name")
        val KEY_STREAM_TRANSCODE = booleanPreferencesKey("stream_transcode")
        val KEY_STREAM_CODEC = stringPreferencesKey("stream_codec")
        val KEY_STREAM_BITRATE = intPreferencesKey("stream_bitrate_kbps")
        val KEY_MOBILE_TRANSCODE = booleanPreferencesKey("mobile_stream_transcode")
        val KEY_MOBILE_CODEC = stringPreferencesKey("mobile_stream_codec")
        val KEY_MOBILE_BITRATE = intPreferencesKey("mobile_stream_bitrate_kbps")
        val KEY_STREAM_CACHE_GB = intPreferencesKey("stream_cache_gb")
        val KEY_DOWNLOAD_TRANSCODE = booleanPreferencesKey("download_transcode")
        val KEY_DOWNLOAD_CODEC = stringPreferencesKey("download_codec")
        val KEY_DOWNLOAD_BITRATE = intPreferencesKey("download_bitrate_kbps")
        // Legacy on/off switch, read only to seed [KEY_REPLAYGAIN_MODE] for existing installs.
        val KEY_REPLAYGAIN_ENABLED = booleanPreferencesKey("replaygain_enabled")
        val KEY_REPLAYGAIN_MODE = stringPreferencesKey("replaygain_mode")
        val KEY_REPLAYGAIN_PREAMP_DB = floatPreferencesKey("replaygain_preamp_db")
        val KEY_DYNAMIC_ALBUM_THEME = booleanPreferencesKey("dynamic_album_theme")
        val KEY_LYRICS_ENABLED = booleanPreferencesKey("lyrics_enabled")
        val KEY_AUTOPLAY = booleanPreferencesKey("autoplay")
        val KEY_DOWNLOAD_FAVORITES = booleanPreferencesKey("download_favorites")
        val KEY_DOWNLOAD_FAVORITES_METERED = booleanPreferencesKey("download_favorites_metered")
        val KEY_ALBUM_SORT = stringPreferencesKey("album_sort")
        val KEY_ALBUM_SORT_DESC = booleanPreferencesKey("album_sort_descending")
        val KEY_PLAYBACK_SHUFFLE = booleanPreferencesKey("playback_shuffle")
        val KEY_PLAYBACK_REPEAT = intPreferencesKey("playback_repeat_mode")
        val KEY_REPEAT_DEFAULT_APPLIED = booleanPreferencesKey("playback_repeat_default_applied")
    }
}
