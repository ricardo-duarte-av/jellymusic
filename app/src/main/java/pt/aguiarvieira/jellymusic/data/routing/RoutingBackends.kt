package pt.aguiarvieira.jellymusic.data.routing

import pt.aguiarvieira.jellymusic.data.jellyfin.JellyfinPlayReportSink
import pt.aguiarvieira.jellymusic.data.jellyfin.StreamUrlBuilder
import pt.aguiarvieira.jellymusic.data.repository.JellyfinLibraryRepository
import pt.aguiarvieira.jellymusic.data.session.SessionManager
import pt.aguiarvieira.jellymusic.data.subsonic.SubsonicLibraryRepository
import pt.aguiarvieira.jellymusic.data.subsonic.SubsonicPlayReportSink
import pt.aguiarvieira.jellymusic.data.subsonic.SubsonicUrlBuilder
import pt.aguiarvieira.jellymusic.domain.model.MusicLibrary
import pt.aguiarvieira.jellymusic.domain.model.PlayMethod
import pt.aguiarvieira.jellymusic.domain.model.ServerType
import pt.aguiarvieira.jellymusic.domain.model.StreamSettings
import pt.aguiarvieira.jellymusic.domain.repository.LibraryRepository
import pt.aguiarvieira.jellymusic.domain.repository.MediaUrlProvider
import pt.aguiarvieira.jellymusic.domain.repository.PlayReportSink
import javax.inject.Inject
import javax.inject.Singleton

// Each of these forwards to the implementation for the signed-in server's type. Jellyfin is the
// fallback while signed out, matching how the app behaved before Subsonic support.

@Singleton
class RoutingLibraryRepository @Inject constructor(
    private val sessionManager: SessionManager,
    private val jellyfin: JellyfinLibraryRepository,
    private val subsonic: SubsonicLibraryRepository,
) : LibraryRepository {
    private val current: LibraryRepository
        get() = if (sessionManager.type == ServerType.SUBSONIC) subsonic else jellyfin

    override suspend fun getMusicLibraries(): Result<List<MusicLibrary>> = current.getMusicLibraries()
}

@Singleton
class RoutingMediaUrlProvider @Inject constructor(
    private val sessionManager: SessionManager,
    private val jellyfin: StreamUrlBuilder,
    private val subsonic: SubsonicUrlBuilder,
) : MediaUrlProvider {
    private val current: MediaUrlProvider
        get() = if (sessionManager.type == ServerType.SUBSONIC) subsonic else jellyfin

    override fun streamUrl(trackId: String, settings: StreamSettings): String? = current.streamUrl(trackId, settings)

    override fun downloadUrl(trackId: String, settings: StreamSettings): String? =
        current.downloadUrl(trackId, settings)
}

@Singleton
class RoutingPlayReportSink @Inject constructor(
    private val sessionManager: SessionManager,
    private val jellyfin: JellyfinPlayReportSink,
    private val subsonic: SubsonicPlayReportSink,
) : PlayReportSink {
    private val current: PlayReportSink
        get() = if (sessionManager.type == ServerType.SUBSONIC) subsonic else jellyfin

    override val isActive: Boolean get() = current.isActive

    override suspend fun start(trackId: String, positionMs: Long, playMethod: PlayMethod) =
        current.start(trackId, positionMs, playMethod)

    override suspend fun progress(trackId: String, positionMs: Long, isPaused: Boolean, playMethod: PlayMethod) =
        current.progress(trackId, positionMs, isPaused, playMethod)

    override suspend fun stop(trackId: String, positionMs: Long) = current.stop(trackId, positionMs)

    override suspend fun listened(trackId: String, startedAtMs: Long) = current.listened(trackId, startedAtMs)
}
