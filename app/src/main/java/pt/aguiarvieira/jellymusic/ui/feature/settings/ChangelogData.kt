package pt.aguiarvieira.jellymusic.ui.feature.settings

/**
 * One version's user-facing changes. Hand-written — NOT generated from commits.
 *
 * A [version] of `null` is the "Unreleased" bucket: changes committed to `main` but not yet cut into
 * a tagged release. When a release is tagged, its unreleased entries move under a new heading stamped
 * with the [version] and [date]. See CLAUDE.md — the changelog must be updated before every commit.
 */
data class ChangelogVersion(
    val version: String?,
    val date: String?, // dd/MM/yyyy
    val changes: List<String>,
)

/** Newest first. Unreleased (version = null) always on top. */
val CHANGELOG: List<ChangelogVersion> = listOf(
    ChangelogVersion(
        version = "0.1.120",
        date = "02/01/2027",
        changes = listOf(
            "Downloaded music now shows its album cover in the player, notification and widget " +
                "without a network connection.",
            "Lyrics are saved with downloads, so they show offline too. Existing downloads get " +
                "theirs the next time the app is online.",
            "Downloads now fix themselves when online: missing covers are fetched again, and tracks " +
                "whose file has gone missing are downloaded again.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.119",
        date = "29/12/2026",
        changes = listOf(
            "Album colours now fade in once a page has finished opening, instead of switching " +
                "mid-animation with a stutter. Changing tracks in the player fades its colours too.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.118",
        date = "29/12/2026",
        changes = listOf(
            "Album and playlist cards now grow into their page, and the page shrinks back into the " +
                "card when you go back, following the back gesture as you swipe. The mini player " +
                "does the same with the full player. The library stays still underneath instead of " +
                "fading, and the corners morph from the card's to the screen's.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.117",
        date = "22/12/2026",
        changes = listOf(
            "Track, album and playlist info: long-press a song, album or playlist, or tap the info " +
                "button on its page, to see its format, size, file location, genres, play count, dates " +
                "and more. In the player, tap the quality line.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.116",
        date = "21/12/2026",
        changes = listOf(
            "Smoother cover art while scrolling the library: covers just off screen load ahead of " +
                "time, more of them stay ready in memory, and a pulsing placeholder fades into the " +
                "cover instead of it popping in.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.115",
        date = "20/12/2026",
        changes = listOf(
            "Opening an artist or a playlist from the library now animates its picture from the " +
                "grid into the page, like albums already did. Artist pages now show the artist's " +
                "picture at the top.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.114",
        date = "20/12/2026",
        changes = listOf(
            "Autoplay: when any queue is about to end (album, playlist, radio), similar songs are " +
                "added so the music keeps going. Works with shuffle; not with repeat on. Can be turned " +
                "off in Settings → Autoplay.",
            "Android Auto: playlists without an image of their own (e.g. on Gonic) now show their " +
                "first album's cover instead of just a name. In the app, such playlists on Jellyfin " +
                "now get the album-cover mosaic too.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.113",
        date = "20/12/2026",
        changes = listOf(
            "Tapping a song in search now starts a song radio: the song plays straight away and " +
                "similar songs are queued after it, instead of the song playing alone (or repeating " +
                "forever with repeat on).",
            "Android Auto: Playlists is now one of the main tabs, no longer hidden in the ⋮ menu.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.112",
        date = "18/12/2026",
        changes = listOf(
            "Search on Subsonic servers now puts the best matches first: exact titles, then titles " +
                "starting with what you typed. Before, an exact match could be missing on servers " +
                "like Gonic that return matches unsorted.",
            "APK downloads on GitHub Releases are now named onda-….",
        ),
    ),
    ChangelogVersion(
        version = "0.1.111",
        date = "15/12/2026",
        changes = listOf(
            "Another new app icon: four notes riding an orange wave. It also looks right with themed " +
                "icons, and the status-bar and widget icons match it.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.110",
        date = "15/12/2026",
        changes = listOf(
            "JellyMusic is now called Onda (Portuguese for \"wave\"), since it plays from Subsonic " +
                "servers as well as Jellyfin. Your settings, downloads and sign-in are kept.",
            "New app icon: a wave flowing into a music note under a record-sun, matching the Play " +
                "Store icon. The playing notification's status-bar icon and the widget's badge match it.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.109",
        date = "15/12/2026",
        changes = listOf(
            "Fixed album covers sometimes showing only their top part (on the now-playing screen, the " +
                "widget and elsewhere) and staying that way: cut-off downloads are now detected and " +
                "fetched again, covers already broken in the cache are refreshed, and saved covers of " +
                "downloaded music are repaired",
        ),
    ),
    ChangelogVersion(
        version = "0.1.108",
        date = "15/12/2026",
        changes = listOf(
            "Make playlists public or private (Subsonic servers): a Public switch when creating one, " +
                "and in each playlist's menu on the manage screen; public playlists show a globe",
            "Other users' public playlists show who made them and can no longer be edited by mistake: " +
                "they're left out of Add to playlist, and Rename, Delete and Remove are hidden for them",
            "Playlists without a cover from the server (Gonic) now show a mosaic of their first four " +
                "different albums, on cards, in search, on the manage screen and on the playlist's page",
        ),
    ),
    ChangelogVersion(
        version = "0.1.107",
        date = "15/12/2026",
        changes = listOf(
            "Playlist management (Subsonic servers): the new edit button on the Playlists tab lets you " +
                "create, rename and delete playlists",
            "Long-press any song, album or artist and choose Add to playlist to add it to an existing " +
                "playlist or a new one; songs already in the playlist are skipped",
            "Long-press a song on a playlist's page to remove it from the playlist",
        ),
    ),
    ChangelogVersion(
        version = "0.1.106",
        date = "14/12/2026",
        changes = listOf(
            "ReplayGain Auto now always levels artist mixes per track, instead of sometimes switching " +
                "to album gain when two songs from the same album land next to each other",
        ),
    ),
    ChangelogVersion(
        version = "0.1.105",
        date = "14/12/2026",
        changes = listOf(
            "Tap the artist name on an album page to open the artist; compilations now show the album " +
                "artist there instead of the first track's artist",
            "Tap the artist under an album in the album grid or search results (or long-press it) to " +
                "open that artist",
            "Long-press a song in playlists, search results and folders to jump to its album or artist " +
                "(and to the artist on album pages)",
        ),
    ),
    ChangelogVersion(
        version = "0.1.103",
        date = "12/12/2026",
        changes = listOf(
            "See what's playing at a glance: the album, playlist, artist or folder you started playback " +
                "from shows a playing badge in the lists, and the playing song shows animated bars " +
                "wherever it's listed.",
            "On the album, playlist or folder that's playing, the Play button becomes Pause / Resume " +
                "instead of starting over (the artist mix button too).",
            "The full player shows where playback started (\"Playing from album …\"); tap it to go there.",
            "ReplayGain Auto now uses album levelling for a shuffled album too.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.102",
        date = "09/12/2026",
        changes = listOf(
            "Moving from mobile data to Wi-Fi mid-song now upgrades the playing song to your Wi-Fi " +
                "streaming quality, switching over with a brief fade (skipped near the end of a song). " +
                "Upcoming songs already fetched at the lower mobile quality are fetched again.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.101",
        date = "08/12/2026",
        changes = listOf(
            "Subsonic support: connect to Navidrome, Gonic and other (Open)Subsonic servers. The connect " +
                "screen detects the server type. Browsing, search, favourites, lyrics, ReplayGain, " +
                "transcoding, downloads and Android Auto all work on Subsonic too.",
            "Rate songs and albums with 1–5 stars on Subsonic servers (star button in the player and on " +
                "album pages).",
            "Artist pages show the artist's biography and similar artists, and an Artist mix button that " +
                "plays a mix based on the artist.",
            "Queue sync on Subsonic servers: your queue and position are saved on the server, and the app " +
                "offers to continue a queue you left on another device or app.",
            "New Folders tab on Subsonic servers: browse your library by its folders on disk.",
            "Added an Account entry in Settings with Sign out, so you can switch servers. Signing in " +
                "to a different server clears the previous server's downloads and caches.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.100",
        date = "03/12/2026",
        changes = listOf(
            "Added ListenBrainz scrobbling (Settings → Scrobbling). Listens made offline are kept and " +
                "sent once you're back online.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.99",
        date = "19/11/2026",
        changes = listOf(
            "Transcoded AAC streams can now play through the phone's low-power audio processor, " +
                "using much less battery with the screen off.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.98",
        date = "19/11/2026",
        changes = listOf(
            "More detailed diagnostics on why low-power audio playback is or isn't used",
        ),
    ),
    ChangelogVersion(
        version = "0.1.97",
        date = "19/11/2026",
        changes = listOf(
            "After you pause, playback now leaves the foreground after 2 minutes instead of 10, so " +
                "an idle player uses less battery in the background.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.96",
        date = "17/11/2026",
        changes = listOf(
            "Uses noticeably less battery while playing: Wi-Fi is no longer kept at full power for the " +
                "whole time music plays.",
            "With ReplayGain off, playback is handed to the phone's low-power audio hardware where " +
                "supported, so long screen-off listening uses much less battery.",
            "The home-screen widget refreshes only when what it shows actually changes.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.95",
        date = "04/11/2026",
        changes = listOf(
            "The now-playing seek bar is now a wave while music plays, matching the notification " +
                "controls. It flattens when paused or while you drag it.",
            "Transcoded streams start playing about two seconds sooner.",
            "Fixed downloaded songs streaming instead of playing from the device when resuming after the " +
                "app had been in the background for a while.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.94",
        date = "06/10/2026",
        changes = listOf(
            "Playlists now highlight the song that's playing, like albums do.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.93",
        date = "02/10/2026",
        changes = listOf(
            "Fixed the now-playing screen and mini-player showing no title or artwork, music stopping " +
                "when the app went to the background, and the media controls missing from the " +
                "notification shade (all broken since 0.1.91).",
        ),
    ),
    ChangelogVersion(
        version = "0.1.92",
        date = "02/10/2026",
        changes = listOf(
            "The seek bar (and the mini-player's bar) shows how much of a streaming song has " +
                "downloaded, as a darker band ahead of the playback position.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.91",
        date = "02/10/2026",
        changes = listOf(
            "Songs that aren't cached yet start playing almost right away again, instead of only " +
                "once the whole file has downloaded \u2014 most noticeable with FLAC on a slow connection.",
            "Transcoded songs that aren't cached start within a few seconds even on a slow connection, " +
                "and can still be seeked: a seek made while the song is still downloading lands as " +
                "soon as it finishes.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.90",
        date = "02/10/2026",
        changes = listOf(
            "Much lighter on battery when streaming, especially on mobile data: songs are now " +
                "downloaded whole, together with the next few, instead of trickling in while they play.",
            "Streamed songs are kept in a streaming cache (10 GB by default, up to 50 GB in Settings), " +
                "so playing them again uses no data. A higher-quality copy is never replaced by a " +
                "lower-quality one.",
            "Separate streaming quality for Wi-Fi and mobile data in Settings.",
            "On mobile data, play reports to the server are sent in batches instead of every 30 seconds.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.89",
        date = "22/09/2026",
        changes = listOf(
            "The now-playing screen shows which loudness levelling is applied to the current song " +
                "\u2014 track or album gain and its value, or that it's off.",
            "Album levelling now works offline for downloaded songs: the album's gain is saved " +
                "when you download it.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.88",
        date = "22/09/2026",
        changes = listOf(
            "ReplayGain now kicks in from the very first second of a song, instead of the start " +
                "sometimes playing at the previous song's volume.",
            "Loudness normalization now has four modes in Settings: Off, Track (every song equally " +
                "loud), Album (each album levelled as a whole, keeping its quiet and loud songs as " +
                "mixed) and Auto (album levelling while you play an album in order, track levelling " +
                "for shuffle and mixed playlists).",
        ),
    ),
    ChangelogVersion(
        version = "0.1.87",
        date = "21/09/2026",
        changes = listOf(
            "Connecting a car or Bluetooth headset no longer turns repeat or shuffle off",
        ),
    ),
    ChangelogVersion(
        version = "0.1.86",
        date = "21/09/2026",
        changes = listOf(
            "Android Auto: search now works, with results grouped into artists, albums, songs " +
                "and playlists.",
            "Android Auto: the A\u2013Z button no longer shows an empty list.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.85",
        date = "14/09/2026",
        changes = listOf(
            "Android Auto: Favourites now comes before Recently Added in the browse menu.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.84",
        date = "07/09/2026",
        changes = listOf(
            "Shuffle and repeat are now yours alone: pressing Play on an album or playlist no " +
                "longer switches shuffle off, and nothing but the shuffle/repeat buttons changes " +
                "them \u2014 not switching album, playlist, library or queue, and not restarting the app.",
            "Repeat all is now the default instead of repeat off.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.83",
        date = "28/08/2026",
        changes = listOf(
            "The mini player now floats over the album/artist/playlist grid instead of sitting " +
                "on a blank strip of background, so the list keeps running underneath it.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.82",
        date = "19/08/2026",
        changes = listOf(
            "In a playlist, each track card is now coloured from that track's own cover art " +
                "instead of the playlist's, so a mixed playlist reads as a run of different " +
                "albums. Needs \"Colour from album art\" on; otherwise the cards stay on the " +
                "device theme.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.81",
        date = "18/08/2026",
        changes = listOf(
            "The previous/next buttons on the full player now briefly light up in the accent " +
                "colour when tapped, then fade back, so a skip gives visible feedback. The old " +
                "ripple circle on those two buttons is gone — it fought with the new highlight.",
            "Track lists (playlists and the like) now colour their Play and Shuffle buttons from " +
                "the cover art when \"Colour from album art\" is on, matching the album viewer.",
            "Each track in those lists is now a raised card holding its whole content — cover, " +
                "title, artist, codec/quality line, ReplayGain and length.",
            "Track cards in the album viewer now sit slightly raised off the background.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.80",
        date = "11/08/2026",
        changes = listOf(
            "The mini player at the bottom now floats just above the navigation/gesture bar with " +
                "rounded corners, so the album cover is no longer cut off by the screen's rounded " +
                "corner and the play/pause button isn't right up against the screen edge.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.79",
        date = "08/08/2026",
        changes = listOf(
            "Playback can now be resumed after Android has closed the app in the background: the " +
                "play button on a Bluetooth headset, a car, or the media player in the notification " +
                "shade starts JellyMusic back up and picks up where you left off.",
            "Android Auto now shows a \"Continue listening\" entry at the top of the browse list, " +
                "and can offer to resume as soon as the car connects — no need to pick up the phone.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.78",
        date = "05/08/2026",
        changes = listOf(
            "Fixed the song title, album and artist sitting slightly off to the left under the " +
                "cover in the now-playing screen when lyrics are off or unavailable.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.77",
        date = "01/08/2026",
        changes = listOf(
            "Downloads no longer follow the streaming transcode setting. Settings → Offline has a " +
                "new \"Transcode downloads\" switch with its own codec and bitrate, so you can keep " +
                "originals (or high-bitrate copies) on the device while still streaming small.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.76",
        date = "01/08/2026",
        changes = listOf(
            "Lyrics! Songs whose lyrics are on the server can now show them in the now-playing " +
                "screen, between the song details and the progress bar. Switch it on in " +
                "Settings → Lyrics; it starts off.",
            "With lyrics switched off the album cover is drawn a little larger, using the space the " +
                "lyrics box would have taken.",
            "Timed lyrics follow along with the music: the line being sung is highlighted in the " +
                "album's own colour and keeps itself in the middle of the box, including after you " +
                "drag the progress bar. The opening and closing lines rest near the top and bottom " +
                "instead of dragging empty space into view.",
            "Tap the lyrics to read them full-screen — the cover shrinks into the corner with the " +
                "song details beside it. Tap again, or swipe back, to return; the swipe rewinds " +
                "the animation under your finger, so letting go halfway leaves it open.",
            "Removed the three-colour strip above the album cover in the now-playing screen, and " +
                "tightened the gap between the cover and the song title.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.75",
        date = "01/08/2026",
        changes = listOf(
            "The previous button now restarts the current song if it's more than 5 seconds in, and " +
                "only jumps to the previous song before that — in the widget, the player screen, the " +
                "notification and Android Auto.",
            "The track playing right now is highlighted on the album screen, tinted with the album's " +
                "own accent colour.",
            "The play/pause button now shows an animated spinner while a song is buffering, in both " +
                "the now-playing screen and the mini player.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.74",
        date = "29/07/2026",
        changes = listOf(
            "Album colours now match everywhere: the now-playing screen, the widget, the notification " +
                "in the notification shade and the Android Auto player all pick the same colour from " +
                "the cover, instead of each choosing its own.",
            "The widget is now tinted with the album's colours throughout — the background, song " +
                "title, artist and controls — instead of white text on a plain black wash.",
            "Shuffle and repeat in the widget are now clearly visible when switched on; they could " +
                "previously turn almost invisible against some album covers.",
            "Fixed the album name showing in black, and so being hard to read in dark mode, on the " +
                "album screen.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.73",
        date = "29/07/2026",
        changes = listOf(
            "Music picked in Android Auto now sticks: disconnecting from the car and opening the app " +
                "keeps the album or playlist you chose while driving, instead of jumping back to " +
                "whatever was playing before.",
            "The resume position is now saved when playback stops, so picking up where you left off " +
                "is more accurate.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.72",
        date = "26/07/2026",
        changes = listOf(
            "Restoring the app from a phone backup no longer leaves it unable to open — it now asks " +
                "you to sign in again instead.",
            "Downloads no longer slow the rest of the app down while they run.",
            "Removing a downloaded album or playlist is now much faster, and no longer leaves " +
                "partially downloaded files behind.",
            "A download that can't be saved properly is now reported as failed instead of showing as " +
                "complete and silently streaming.",
            "A downloaded album whose cover failed to save now re-downloads it, instead of showing a " +
                "placeholder for good.",
            "Starting a long playlist is now quicker.",
            "The app no longer closes if playback can't be started.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.71",
        date = "24/07/2026",
        changes = listOf(
            "The home-screen widget's blurred background is now a smooth frosted wash instead of a " +
                "blocky one.",
            "The widget's shuffle and repeat buttons now light up in the album's accent colour when " +
                "on, instead of showing a circle behind them.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.70",
        date = "23/07/2026",
        changes = listOf(
            "Pull to refresh now re-downloads an album, artist or playlist's artwork, fixing covers " +
                "stuck on a placeholder from a bad cached image.",
            "Added a \"Clear image cache\" button in Settings to force all artwork to re-download.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.69",
        date = "22/07/2026",
        changes = listOf(
            "The album loading placeholder now shows a header outline where the title, artist and " +
                "buttons will appear, so the track rows no longer sit directly under the cover.",
            "Opening an artist now shows a grid of album placeholders while loading, instead of a " +
                "spinner.",
            "Opening a playlist now shows cover, title and track-row placeholders while loading, " +
                "instead of a spinner.",
            "Search now shows result-row placeholders while loading, instead of a spinner.",
            "You can now pull to refresh an artist's albums from the server.",
            "You can now pull to refresh a playlist's tracks from the server.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.68",
        date = "22/07/2026",
        changes = listOf(
            "The now-playing screen now shows the album name between the track title and the artist.",
            "Tap the track title or album name on the now-playing screen to open its album, or the " +
                "artist name to open the artist.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.67",
        date = "22/07/2026",
        changes = listOf(
            "The album screen's top bar now clears with the rest of the screen when back-swiping " +
                "out, instead of lingering and shrinking on its own.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.66",
        date = "22/07/2026",
        changes = listOf(
            "Fixed the leftover background frame that lingered and shrank when back-swiping out of " +
                "an album, so the browse grid shows through cleanly as the cover returns to its card.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.65",
        date = "22/07/2026",
        changes = listOf(
            "Back-swipe out of an album now clears the screen background as soon as the gesture " +
                "starts, so the browse grid shows through while the cover settles into its card.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.64",
        date = "22/07/2026",
        changes = listOf(
            "Back-swipe out of an album now clears the screen background early instead of it " +
                "lingering and getting cut off after the cover has already settled into the card.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.63",
        date = "22/07/2026",
        changes = listOf(
            "Back-swipe out of an album now collapses the screen background into the card together " +
                "with the rest of the content, instead of it lingering behind on its own.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.62",
        date = "22/07/2026",
        changes = listOf(
            "Back-swipe out of an album now dissolves the screen background along with the rest of " +
                "the animation, instead of it staying solid and popping away at the end.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.61",
        date = "22/07/2026",
        changes = listOf(
            "Swiping back out of an album now fades the whole screen into the card as one, instead " +
                "of the background lingering and popping away at the end of the animation.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.60",
        date = "20/07/2026",
        changes = listOf(
            "Opening the full player now expands it out of the mini player bar — cover and all — " +
                "instead of sliding the screen up.",
            "Albums, artists, playlists and the album track list now show pulsing placeholders " +
                "while they load, so the layout no longer jumps when content arrives.",
            "Swipe left or right across the browse area to move between the Albums, Artists and " +
                "Playlists tabs; tapping a tab still crossfades.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.59",
        date = "20/07/2026",
        changes = listOf(
            "Tapping an album now smoothly expands the card into the album screen, and collapses " +
                "back on the way out.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.58",
        date = "20/07/2026",
        changes = listOf(
            "Larger audio buffer to smooth out occasional playback stutter with the screen off, " +
                "especially on busy or congested Wi-Fi.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.57",
        date = "20/07/2026",
        changes = listOf(
            "Added temporary diagnostics to help track down occasional playback stutter with the " +
                "screen off. No change to how the app works.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.56",
        date = "20/07/2026",
        changes = listOf(
            "Fixed occasional audio stutter during playback with the screen off.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.55",
        date = "20/07/2026",
        changes = listOf(
            "Fixed volume normalization (ReplayGain) not being applied to FLAC tracks when streaming " +
                "without transcoding.",
            "With volume normalization turned off, hi-res FLAC now plays at full float precision " +
                "instead of being downscaled to 16-bit.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.54",
        date = "19/07/2026",
        changes = listOf(
            "Cover art updated on the server (e.g. re-tagged in Picard) now shows in the app instead " +
                "of the old cached image — everywhere covers appear.",
            "Pull down on an album to refresh it and pick up a cover change straight away.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.53",
        date = "19/07/2026",
        changes = listOf(
            "New setting: Download favourites to device. Keep your hearted tracks, albums and " +
                "playlists downloaded for offline listening — they sync automatically (on app start, " +
                "when you switch library, when you toggle a favourite, or when you open the " +
                "favourites filter) and only download on Wi-Fi, with an optional 'Allow on mobile " +
                "data' override.",
            "A favourited album or playlist now shows the downloaded badge on its artwork once its " +
                "tracks are on the device.",
            "The favourite heart shown over album/artwork now uses your theme colour instead of " +
                "plain white.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.52",
        date = "19/07/2026",
        changes = listOf(
            "Fixed Android Auto: tapping a track now actually plays it (it was previously a no-op).",
            "Android Auto: albums and playlists can now be played directly (tap play to queue the " +
                "whole thing), while tapping the row still opens the track list.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.51",
        date = "18/07/2026",
        changes = listOf(
            "Fixed Android Auto browsing coming up empty when the car connected before the app had " +
                "been opened — the session is now restored by the player service itself.",
            "Android Auto's Recently Played and Most Played now work from your listening history " +
                "(previously always empty).",
            "Android Auto now always uses the library you've selected in the app; the in-car library " +
                "menu has been removed. Switch library on your phone and the tabs re-scope to it " +
                "automatically.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.50",
        date = "18/07/2026",
        changes = listOf(
            "Android Auto now opens with quick-start rows — Recently Played, Most Played, Recently " +
                "Added and Favourites — so you can start music from the car without reaching for " +
                "your phone.",
            "Android Auto: you can now switch music library from the car via the new Libraries menu.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.49",
        date = "17/07/2026",
        changes = listOf(
            "Shuffling an album (or playlist) now turns on real shuffle mode instead of building a " +
                "one-off scrambled queue — toggling shuffle off in the player restores the original " +
                "order.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.48",
        date = "17/07/2026",
        changes = listOf(
            "Larger home-screen widgets (4x2) now show a frosted, blurred cover as the background, " +
                "with the sharp album art as a bold square thumbnail in the top-right corner. " +
                "Smaller widgets keep the darkened full-cover look.",
            "The widget's cover art now crossfades smoothly when the track changes instead of " +
                "snapping to the new image.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.47",
        date = "17/07/2026",
        changes = listOf(
            "Search results: long-press a song or album to download it for offline playback (or " +
                "remove the local copy), just like on the browse and detail screens.",
            "Download a whole playlist at once: long-press a playlist (on the Playlists tab or in " +
                "search) to queue all its tracks for offline playback. Playlists show a download " +
                "badge and progress like albums, appear as their own group in Downloads, and can be " +
                "removed in one tap.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.46",
        date = "17/07/2026",
        changes = listOf(
            "Tidied the browse header: the Favourites filter is now a compact heart button, and the " +
                "search and settings buttons line up with the library and sort controls.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.45",
        date = "17/07/2026",
        changes = listOf(
            "Favourites: albums, artists, playlists and tracks you've favourited on Jellyfin now " +
                "show a heart, and you can favourite items from the album, artist, playlist and " +
                "now-playing screens.",
            "New \"Favourites\" filter on the Albums, Artists and Playlists tabs to show only your " +
                "favourites.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.44",
        date = "17/07/2026",
        changes = listOf(
            "Pull down on the Artists or Playlists list to refresh it from the server.",
            "Artists and other items without cover art now show a placeholder icon instead of an " +
                "empty grey square.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.43",
        date = "16/07/2026",
        changes = listOf(
            "Swipe the now-playing bar left or right to stop playback and clear the queue.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.42",
        date = "16/07/2026",
        changes = listOf(
            "The now-playing bar and album-header shades now take on the album's colour instead " +
                "of a flat grey.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.41",
        date = "16/07/2026",
        changes = listOf(
            "The now-playing bar now has a soft top shade so it stands out from the list behind it.",
            "The album screen's pinned header now has a bottom shade marking where the track list starts.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.40",
        date = "16/07/2026",
        changes = listOf(
            "Search results are now ordered Playlists, Artists, Albums, Songs, with filter " +
                "buttons above the results to show only the kinds you tap.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.39",
        date = "16/07/2026",
        changes = listOf(
            "Widget app icon now shows a music note on an album-coloured disc, using colours that " +
                "match the cover.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.38",
        date = "15/07/2026",
        changes = listOf(
            "Album-art colours now match the cover more closely (primary, a muted variant, " +
                "and a complementary accent) instead of being shifted to unrelated hues.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.37",
        date = "15/07/2026",
        changes = listOf(
            "Now-playing screen shows a banner of the colours extracted from the album art.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.36",
        date = "15/07/2026",
        changes = listOf(
            "Added a Changelog screen and an About screen to Settings.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.35",
        date = "15/07/2026",
        changes = listOf(
            "Track cards now show full audio detail: codec, sample rate, bit depth, bitrate and ReplayGain.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.34",
        date = "15/07/2026",
        changes = listOf(
            "Show codec and ReplayGain info on track cards.",
            "Show the current track's ReplayGain value on the now-playing screen.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.33",
        date = "15/07/2026",
        changes = listOf(
            "ReplayGain / loudness normalization: even out volume between tracks using the server's LUFS scan.",
            "Added a Playback setting to toggle normalization and a pre-amp slider.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.32",
        date = "14/07/2026",
        changes = listOf("Reduced battery drain during playback."),
    ),
    ChangelogVersion(
        version = "0.1.31",
        date = "14/07/2026",
        changes = listOf("Fixed the home-screen widget buttons and playback-state mirroring."),
    ),
    ChangelogVersion(
        version = "0.1.24",
        date = "14/07/2026",
        changes = listOf(
            "Added the now-playing home-screen widget, with compact sizes.",
            "New app icon.",
        ),
    ),
    ChangelogVersion(
        version = "0.1.0",
        date = "10/07/2026",
        changes = listOf(
            "Initial releases: browse albums/artists/playlists, playback, search, offline downloads and Android Auto.",
        ),
    ),
)
