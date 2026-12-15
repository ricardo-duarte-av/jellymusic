# Onda

Onda (Portuguese for "wave") is a music-only Android client for [Jellyfin](https://jellyfin.org) and
[Subsonic / OpenSubsonic](https://opensubsonic.netlify.app) servers ([Navidrome](https://www.navidrome.org),
[Gonic](https://github.com/sentriz/gonic) and others), built with Material 3 Expressive.
Browse your library, stream or download for offline, and play on your phone, tablet, or in the car —
with a now-playing screen that recolors itself to the album art.

<p>
  <img src="screenshots/albumlist.jpg" width="220" alt="Albums grid" />
  <img src="screenshots/albumview.jpg" width="220" alt="Album detail" />
  <img src="screenshots/nowplaying.jpg" width="220" alt="Now playing" />
  <img src="screenshots/search_screen.jpg" width="220" alt="Search" />
  <img src="screenshots/widget.jpg" width="220" alt="Home-screen widget" />
</p>

## Features

**Connect**
- Jellyfin or Subsonic: the connect screen detects which kind of server it is
- Jellyfin: LAN server discovery, username/password and Quick Connect; re-authenticates automatically when a token is rejected
- Sign out from Settings → Account to switch servers

**Browse**
- Albums (paged, sortable), artists and playlists; pick a single library or "All music"
- Search across songs, albums, artists and playlists, with per-type filter chips
- Album view with collapsing cover art, per-disc grouping, and play / shuffle
- Artist pages with biography, similar artists and an artist mix
- Long-press a song, album or artist to jump to its album or artist, or add it to a playlist
- Favourites; whatever is playing is marked with a badge wherever it's listed

**Subsonic extras**
- Folders tab to browse the library by its folders on disk
- 1–5 star ratings for songs and albums
- Create, rename and delete playlists, make them public or private; cover mosaics for playlists without artwork
- Queue sync: your queue is saved on the server, and the app offers to continue one left on another device

<p>
  <img src="screenshots/subsonic_folders.jpg" width="220" alt="Folders tab (Subsonic)" />
  <img src="screenshots/subsonic_artist.jpg" width="220" alt="Artist page with biography (Subsonic)" />
  <img src="screenshots/subsonic_albumview.jpg" width="220" alt="Album with star rating (Subsonic)" />
  <img src="screenshots/subsonic_playlists.jpg" width="220" alt="Playlists with cover mosaics (Subsonic)" />
</p>

**Playback**
- Background playback with lock-screen / notification controls and **Android Auto** (browse and search)
- Shuffle, repeat, and an "Up Next" queue you can reorder into and remove from
- The queue survives the app being killed, and resumes from a Bluetooth / media-button press
- Loudness normalization (ReplayGain / Jellyfin LUFS): Off, Track, Album or Auto
- Lyrics, following along with the song when they are synced
- Reports plays, resume points and "now playing" back to the server; optional **ListenBrainz** scrobbling, queued while offline
- Battery-conscious: songs are fetched whole ahead of time instead of trickling in, and playback is handed to the phone's low-power audio hardware where possible
- A home-screen widget with album art, transport controls and an album-coloured icon

**Now playing**
- Per-album dynamic color theme derived from the cover art (toggle in Settings)
- Shows the file quality (codec / rate / depth / bitrate), the loudness levelling applied, and whether it's streaming, transcoded or playing from a download
- A wavy seek bar that also shows how much of a streaming song has downloaded

**Streaming & transcoding**
- Direct play, or server-side transcode with a max-bitrate cap — set separately for Wi-Fi and mobile data
- Switches the playing song up to Wi-Fi quality when you get back on Wi-Fi
- A streaming cache (10 GB by default, up to 50 GB) so replays use no data

**Offline**
- Download individual tracks or whole albums (original or transcoded), with progress bars
- Downloads run in the background and survive the app being killed (WorkManager)
- Album art and album gain are kept, so covers and levelling work offline
- Browse and play your downloads, artists, playlists and albums with no connection
- A Downloads manager with storage usage and per-item removal

## Built with

- **Kotlin**, **Jetpack Compose**, **Material 3 Expressive** (light/dark + dynamic color)
- **Media3** (ExoPlayer + `MediaLibraryService`) for playback and Android Auto
- **jellyfin-sdk-kotlin** for the Jellyfin API; a small hand-written `HttpURLConnection` + kotlinx.serialization client for the Subsonic API
- **Hilt** (DI), **Room** (browse cache + downloads), **DataStore** (settings + queue), **WorkManager** (downloads)
- **Paging 3**, **Navigation Compose**, Coroutines / Flow
- **Coil** for artwork; **MaterialKolor** + **Palette** for per-album color extraction
- **detekt** for static analysis; JUnit / MockK / Turbine for unit tests
- Targets Android 17 (compile/target SDK 37), minSdk 29

## Building

Standard Gradle Android project — `./gradlew assembleDebug`. Static analysis: `bash scripts/detekt.sh`.
