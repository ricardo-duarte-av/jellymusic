package pt.aguiarvieira.jellymusic.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import pt.aguiarvieira.jellymusic.ui.components.ContainerOrigin
import pt.aguiarvieira.jellymusic.ui.components.LocalNavAnimatedVisibilityScope
import pt.aguiarvieira.jellymusic.ui.components.LocalNowPlaying
import pt.aguiarvieira.jellymusic.ui.components.LocalPlaylistCollages
import pt.aguiarvieira.jellymusic.ui.components.PlaylistCollageViewModel
import pt.aguiarvieira.jellymusic.ui.components.NowPlaying
import pt.aguiarvieira.jellymusic.ui.components.LocalSharedTransitionScope
import pt.aguiarvieira.jellymusic.ui.feature.browse.BrowseShell
import pt.aguiarvieira.jellymusic.ui.feature.detail.AlbumDetailScreen
import pt.aguiarvieira.jellymusic.ui.feature.detail.ArtistDetailScreen
import pt.aguiarvieira.jellymusic.ui.feature.detail.PlaylistDetailScreen
import pt.aguiarvieira.jellymusic.ui.feature.folders.FolderScreen
import pt.aguiarvieira.jellymusic.ui.feature.downloads.DownloadsScreen
import pt.aguiarvieira.jellymusic.ui.feature.onboarding.ConnectServerScreen
import pt.aguiarvieira.jellymusic.ui.feature.onboarding.LoginScreen
import pt.aguiarvieira.jellymusic.ui.feature.player.FullPlayerScreen
import pt.aguiarvieira.jellymusic.ui.feature.player.PlaybackViewModel
import pt.aguiarvieira.jellymusic.ui.feature.info.ItemInfoHost
import pt.aguiarvieira.jellymusic.ui.feature.playlists.AddToPlaylistHost
import pt.aguiarvieira.jellymusic.ui.feature.playlists.ManagePlaylistsScreen
import pt.aguiarvieira.jellymusic.ui.feature.search.SearchScreen
import pt.aguiarvieira.jellymusic.ui.feature.settings.AboutScreen
import pt.aguiarvieira.jellymusic.ui.feature.settings.ChangelogScreen
import pt.aguiarvieira.jellymusic.ui.feature.settings.SettingsScreen

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost(
    startAtHome: Boolean,
    navController: NavHostController = rememberNavController(),
    playbackViewModel: PlaybackViewModel = hiltViewModel(),
    collageViewModel: PlaylistCollageViewModel = hiltViewModel(),
) {
    // What's playing and where it came from, for every card/row that marks itself as now playing.
    // Narrowed to those three fields so position ticks and metadata churn don't touch the readers.
    val nowPlaying by remember(playbackViewModel) {
        playbackViewModel.state
            .map { NowPlaying(it.source, it.trackId, it.isPlaying) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = NowPlaying())

    // Back stack entries that grew out of a tapped surface (album/playlist card, mini player): they
    // open and close as a container transform, with the screens held still. Anything else — the same
    // album opened from a search row, the player opened from the notification — crossfades.
    val containerEntries = remember { HashSet<String>() }
    fun NavBackStackEntry.isContainer() = id in containerEntries

    // Every navigation goes through here: single-top, so a rapid double-tap (or re-entering a
    // destination that's already on top) collapses onto the existing entry instead of stacking a
    // duplicate — the source of the "back lands on the same album several times" behaviour.
    val navigateTo: (Any) -> Unit = { route ->
        val fromContainer = ContainerOrigin.consume()
        navController.navigate(route) { launchSingleTop = true }
        if (fromContainer) navController.currentBackStackEntry?.id?.let(containerEntries::add)
    }

    // One SharedTransitionLayout around the whole graph; each destination provides its own
    // AnimatedContentScope below, letting the album cover morph between grid and viewer.
    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalNowPlaying provides nowPlaying,
            LocalPlaylistCollages provides collageViewModel.loader,
        ) {
    // Long-press "Add to playlist" from anywhere opens one sheet, hosted here above every screen.
    AddToPlaylistHost {
    // Likewise the track/album/playlist info sheet.
    ItemInfoHost {
    NavHost(
        navController = navController,
        startDestination = if (startAtHome) Routes.Home else Routes.ConnectServer,
        // Material's container transform: going into (and back out of) a screen that grew out of a
        // card, the screens themselves stay still and the old one stays until the container has
        // settled, so the growing/shrinking container is the only thing that moves. The back
        // gesture seeks the same transition, so the screen shrinks into its card under the finger.
        // Everywhere else, a plain crossfade, so shared covers are the only thing that moves.
        enterTransition = { if (targetState.isContainer()) EnterTransition.None else fadeIn() },
        exitTransition = {
            if (targetState.isContainer()) ExitTransition.KeepUntilTransitionsFinished else fadeOut()
        },
        popEnterTransition = { if (initialState.isContainer()) EnterTransition.None else fadeIn() },
        popExitTransition = {
            if (initialState.isContainer()) ExitTransition.KeepUntilTransitionsFinished else fadeOut()
        },
        predictivePopEnterTransition = { if (initialState.isContainer()) EnterTransition.None else fadeIn() },
        predictivePopExitTransition = {
            if (initialState.isContainer()) ExitTransition.KeepUntilTransitionsFinished else fadeOut()
        },
    ) {
        composable<Routes.ConnectServer> {
            ConnectServerScreen(
                onConnected = { server ->
                    navController.navigate(
                        Routes.Login(
                            serverId = server.id,
                            serverName = server.name,
                            serverAddress = server.address,
                            serverType = server.type.name,
                            serverFlavor = server.flavor,
                        ),
                    )
                },
            )
        }

        composable<Routes.Login> {
            LoginScreen(
                onAuthenticated = {
                    // Straight to browse; default to All music. Library is switchable via the
                    // dropdown in the top bar.
                    navController.navigate(Routes.Home) {
                        popUpTo(Routes.ConnectServer) { inclusive = true }
                    }
                },
            )
        }

        composable<Routes.Home> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                BrowseShell(
                    onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onArtistClick = { id, name, art -> navigateTo(Routes.ArtistDetail(id, name, art)) },
                    onPlaylistClick = { id, name, art -> navigateTo(Routes.PlaylistDetail(id, name, art)) },
                    onFolderClick = { id, name -> navigateTo(Routes.FolderDetail(id, name)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                    onOpenSettings = { navigateTo(Routes.Settings) },
                    onOpenSearch = { navigateTo(Routes.Search) },
                    onManagePlaylists = { navigateTo(Routes.ManagePlaylists) },
                )
            }
        }

        composable<Routes.Search> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                    onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onArtistClick = { id, name -> navigateTo(Routes.ArtistDetail(id, name)) },
                    onPlaylistClick = { id, name -> navigateTo(Routes.PlaylistDetail(id, name)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                )
            }
        }

        composable<Routes.AlbumDetail> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                AlbumDetailScreen(
                    onBack = { navController.popBackStack() },
                    onArtistClick = { id, name -> navigateTo(Routes.ArtistDetail(id, name)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                    onOpenSettings = { navigateTo(Routes.Settings) },
                )
            }
        }

        composable<Routes.ArtistDetail> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                ArtistDetailScreen(
                    onBack = { navController.popBackStack() },
                    onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onArtistClick = { id, name, art -> navController.navigate(Routes.ArtistDetail(id, name, art)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                    onOpenSettings = { navigateTo(Routes.Settings) },
                )
            }
        }

        composable<Routes.PlaylistDetail> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                PlaylistDetailScreen(
                    onBack = { navController.popBackStack() },
                    onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onArtistClick = { id, name -> navigateTo(Routes.ArtistDetail(id, name)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                    onOpenSettings = { navigateTo(Routes.Settings) },
                )
            }
        }

        composable<Routes.FolderDetail> {
            FolderScreen(
                onBack = { navController.popBackStack() },
                onOpenFolder = { id, name -> navController.navigate(Routes.FolderDetail(id, name)) },
                onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                onArtistClick = { id, name -> navigateTo(Routes.ArtistDetail(id, name)) },
                onExpandPlayer = { navigateTo(Routes.Player) },
            )
        }

        composable<Routes.Player> {
            // The now-playing cover expands out of the mini player bar (shared element) while the rest
            // of the sheet crossfades in — replacing the old rise-up slide.
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                FullPlayerScreen(
                    onCollapse = { navController.popBackStack() },
                    onOpenSettings = { navigateTo(Routes.Settings) },
                    onNavigateToAlbum = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onNavigateToArtist = { id, name -> navigateTo(Routes.ArtistDetail(id, name)) },
                    onNavigateToSource = { source -> source.route()?.let { navigateTo(it) } },
                )
            }
        }

        composable<Routes.Settings> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenDownloads = { navigateTo(Routes.Downloads) },
                onOpenChangelog = { navigateTo(Routes.Changelog) },
                onOpenAbout = { navigateTo(Routes.About) },
            )
        }

        composable<Routes.Downloads> {
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                DownloadsScreen(
                    onBack = { navController.popBackStack() },
                    onAlbumClick = { id, name, art -> navigateTo(Routes.AlbumDetail(id, name, art)) },
                    onPlaylistClick = { id, name -> navigateTo(Routes.PlaylistDetail(id, name)) },
                    onExpandPlayer = { navigateTo(Routes.Player) },
                )
            }
        }

        composable<Routes.Changelog> {
            ChangelogScreen(onBack = { navController.popBackStack() })
        }

        composable<Routes.About> {
            AboutScreen(onBack = { navController.popBackStack() })
        }

        composable<Routes.ManagePlaylists> {
            ManagePlaylistsScreen(
                onBack = { navController.popBackStack() },
                onPlaylistClick = { id, name -> navigateTo(Routes.PlaylistDetail(id, name)) },
            )
        }
    }
    }
    }
        }
    }
}

/** The detail screen of the item a queue was started from; null when it has none (a song radio). */
private fun QueueSource.route(): Any? = when (type) {
    QueueSourceType.ALBUM -> Routes.AlbumDetail(id, name)
    QueueSourceType.PLAYLIST -> Routes.PlaylistDetail(id, name)
    QueueSourceType.ARTIST -> Routes.ArtistDetail(id, name)
    QueueSourceType.FOLDER -> Routes.FolderDetail(id, name)
    QueueSourceType.RADIO -> null
}
