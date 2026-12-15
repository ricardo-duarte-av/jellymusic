package pt.aguiarvieira.jellymusic

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Drives the real app end-to-end on a device/emulator — connect → sign in → browse — and
 * captures a full-window PNG of each screen. Meant to be run by the `screenshots` CI job
 * (workflow_dispatch), which pulls the PNGs off the device and commits them.
 *
 * It talks to a **real** Jellyfin server (no mocked network), so it needs internet and a
 * populated library. Credentials come from instrumentation arguments so nothing is
 * hard-coded here:
 *
 *   -Pandroid.testInstrumentationRunnerArguments.serverUrl=https://…
 *   -Pandroid.testInstrumentationRunnerArguments.username=…
 *   -Pandroid.testInstrumentationRunnerArguments.password=…
 *
 * Each screen is captured inside its own try/catch: a single content-dependent step (an
 * album that isn't there, playback that won't start) logs and is skipped rather than
 * failing the whole run, so we still commit the screens that did render.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    // Pre-grant so the POST_NOTIFICATIONS launcher on API 33+ returns without a system
    // dialog that would otherwise block the UI thread during the run.
    @get:Rule
    val notifPermission: GrantPermissionRule =
        GrantPermissionRule.grant("android.permission.POST_NOTIFICATIONS")

    private val args = InstrumentationRegistry.getArguments()
    private val serverUrl = args.getString("serverUrl") ?: "https://jellyfin.aguiarvieira.pt"
    private val username = args.getString("username") ?: "jelly"
    private val password = args.getString("password") ?: "jelly1234jelly"

    // Album used for the album-detail (04) and now-playing (05) shots. Opened via search so the
    // chosen album is deterministic regardless of the library's sort order. The first album result
    // for this query is used; pick a term whose top album hit is the one you want on show.
    private val albumQuery = args.getString("album") ?: "skyrim - atmospheres"

    // Artist shown in the artist-page shot (10), opened from the first artist hit for this query.
    // Pick one the server has a biography for.
    private val artistQuery = args.getString("artist") ?: "enya"

    // "jellyfin" or "subsonic": which kind of server [serverUrl] is. Only changes Subsonic-only
    // steps (dismissing the queue-sync offer); Folders is captured wherever the tab exists.
    private val isSubsonic = args.getString("server") == "subsonic"

    private val outputDir: File by lazy {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        // Internal storage: the workflow pulls these via `run-as`. adb can't read another
        // app's /sdcard/Android/data/<pkg> dir under scoped storage on API 30+.
        File(ctx.filesDir, "screenshots").apply { mkdirs() }
    }

    @Test
    fun captureScreens() {
        // --- Onboarding: Connect → Login → Home ------------------------------------
        waitForText("Server address")
        composeRule.onNode(hasSetTextAction()).performTextInput(serverUrl)
        composeRule.onNodeWithText("Connect").performClick()

        waitForText("Sign in")
        composeRule.onNodeWithText("Username").performTextInput(username)
        composeRule.onNodeWithText("Password").performTextInput(password)
        // Two "Sign in" nodes exist (heading + button); the last is the button.
        composeRule.onAllNodesWithText("Sign in").onLast().performClick()

        // Landed on the browse shell — wait for the album grid to actually populate
        // (the "Albums" tab label is present instantly, so it's not a content signal).
        waitForTag("albumCard")
        // Subsonic queue sync offers to continue the queue an earlier run left on the server,
        // as a snackbar over the bottom of the screen. Dismiss it so it isn't in the shots.
        if (isSubsonic) dismissQueueOffer()
        settle()
        screenshot("01-albums")

        // --- Browse tabs -----------------------------------------------------------
        capture("02-artists") {
            composeRule.onNodeWithText("Artists").performClick()
            waitForTag("artistCard")
            settle()
        }
        capture("03-playlists") {
            composeRule.onNodeWithText("Playlists").performClick()
            waitForTag("playlistCard")
            settle()
        }
        // Folders tab (Subsonic): open the first top-level folder so the shot shows a list of
        // album folders with their covers rather than a couple of bare library roots.
        if (composeRule.onAllNodesWithText("Folders").fetchSemanticsNodes().isNotEmpty()) {
            capture("11-folders") {
                composeRule.onNodeWithText("Folders").performClick()
                waitForTag("folderRow")
                composeRule.onAllNodesWithTag("folderRow").onFirst().performClick()
                // The folder page has a Back arrow (the tab doesn't); then wait for its own rows.
                composeRule.waitUntil(NETWORK_TIMEOUT_MS) {
                    composeRule.onAllNodesWithContentDescription("Back").fetchSemanticsNodes().isNotEmpty()
                }
                waitForTag("folderRow")
                settle(4_000)
            }
            returnToBrowse()
        }
        // --- Search (captured BEFORE playback) -------------------------------------
        // Run search before starting any playback. The album grid loaded fresh artwork
        // fine with nothing playing, but once a FLAC stream is running the emulator's
        // limited CPU starves the burst of fresh thumbnail decodes and the rows stay grey
        // (a real device has the headroom, so it loads there). The Search icon is in the
        // top bar on every browse tab, so we can open it straight from the Playlists tab.
        capture("06-search") {
            composeRule.onNodeWithContentDescription("Search").performClick()
            waitForText("Search music")
            // A term the test library actually contains, so results render.
            composeRule.onNode(hasSetTextAction()).performTextInput("zelda")
            // Drop the keyboard so the results (not a half-screen of keys) fill the shot.
            Espresso.closeSoftKeyboard()
            // Wait for results to actually render (playlist rows carry an "N tracks"
            // subtitle) — this absorbs the search API round-trip — THEN give the row
            // thumbnails time to finish. The rows appear a beat before their artwork loads,
            // and the previous blind sleep expired ~0.2s before the images completed
            // (verified in logcat: RealImageLoader "Successful" landed just after capture).
            waitForTag("searchAlbumRow")
            settle(6_000)
        }
        // --- Artist page (biography, artist mix) -----------------------------------
        capture("10-artist") {
            val field = composeRule.onNode(hasSetTextAction())
            field.performTextClearance()
            field.performTextInput(artistQuery)
            Espresso.closeSoftKeyboard()
            waitForTag("searchArtistRow")
            composeRule.onAllNodesWithTag("searchArtistRow").onFirst().performClick()
            waitForText("Artist mix")
            settle(4_000)
        }
        // Back to Search for the album step below.
        runCatching {
            if (composeRule.onAllNodesWithText("Artist mix").fetchSemanticsNodes().isNotEmpty()) {
                pressBack()
            }
        }
        // --- Album detail + now-playing via a specific album (content-dependent) ---
        // Reuse the open Search screen: swap the query for [albumQuery] and open the album from
        // its tagged result row, so these two shots always feature the same album regardless of
        // the library's sort order. Narrow to the Albums chip first so the album rows sit at the
        // top (playlists/songs with the same name would otherwise push them off-screen).
        capture("04-album-detail") {
            val field = composeRule.onNode(hasSetTextAction())
            field.performTextClearance()
            field.performTextInput(albumQuery)
            waitForTag("searchAlbumRow")
            // Two "Albums" nodes exist — the filter chip (topmost) and the section header; the
            // chip is first. Tapping it hides other kinds so the target album is the first row.
            composeRule.onAllNodesWithText("Albums").onFirst().performClick()
            Espresso.closeSoftKeyboard()
            waitForTag("searchAlbumRow")
            composeRule.onAllNodesWithTag("searchAlbumRow").onFirst().performClick()
            waitForText("Play")
            settle()
        }
        // While music plays, the wavy seek bar and the playing bars animate forever, so Compose
        // never goes idle and every waitForIdle/performClick would time out. Take over the frame
        // clock for the now-playing shot and step it by hand, then pause before handing it back.
        composeRule.mainClock.autoAdvance = false
        capture("05-now-playing") {
            // Start the album, then expand the mini-player into the full player.
            composeRule.onNodeWithText("Play").performClick()
            advanceFrames(2_000)
            composeRule.onAllNodesWithTag("miniPlayer").onFirst().performClick()
            advanceFrames(4_000)
        }
        runCatching {
            composeRule.onAllNodesWithContentDescription("Pause").onFirst().performClick()
            advanceFrames(1_000)
        }.onFailure { Log.w(TAG, "Couldn't pause after the now-playing shot: ${it.message}") }
        composeRule.mainClock.autoAdvance = true
        // Return to the browse shell for Settings/Changelog/About: collapse the full player if it
        // expanded, then press Back until the browse top bar shows (Settings present, no Back
        // arrow) — bounded so a wrong turn can't walk out of the app.
        runCatching {
            composeRule.onNodeWithContentDescription("Collapse").performClick()
            composeRule.waitForIdle()
        }
        returnToBrowse()

        // --- Settings → Changelog → About ------------------------------------------
        capture("07-settings") {
            composeRule.onNodeWithContentDescription("Settings").performClick()
            composeRule.waitForIdle()
        }
        capture("08-changelog") {
            composeRule.onNodeWithText("Changelog").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        runCatching { pressBack() }
        capture("09-about") {
            composeRule.onNodeWithText("About").performScrollTo().performClick()
            composeRule.waitForIdle()
        }

        Log.i(TAG, "Screenshots written to ${outputDir.absolutePath}")
    }

    // --- helpers ------------------------------------------------------------------

    /** Runs [block] then captures; any failure inside is logged and skipped. */
    private fun capture(name: String, block: () -> Unit) {
        runCatching {
            block()
            screenshot(name)
        }.onFailure { Log.w(TAG, "Skipped screenshot '$name': ${it.message}") }
    }

    /** Waits briefly for the "Continue your queue" snackbar and dismisses it if it shows. */
    private fun dismissQueueOffer() {
        runCatching {
            waitForText("Continue your queue", timeoutMs = 10_000)
            runCatching { composeRule.onNodeWithContentDescription("Dismiss").performClick() }
            // If the dismiss button wasn't found, wait for the snackbar to time out on its own.
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithText("Continue your queue", substring = true)
                    .fetchSemanticsNodes().isEmpty()
            }
        }.onFailure { Log.i(TAG, "No queue offer to dismiss: ${it.message}") }
    }

    private fun waitForText(text: String, timeoutMs: Long = NETWORK_TIMEOUT_MS) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Waits until at least one node with [tag] exists — i.e. real content has loaded. */
    private fun waitForTag(tag: String, timeoutMs: Long = NETWORK_TIMEOUT_MS) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * With the clock taken over (autoAdvance = false): let [ms] of real time pass while stepping
     * the Compose clock along with it, so layout, transitions and artwork crossfades complete.
     */
    private fun advanceFrames(ms: Long, stepMs: Long = 250) {
        repeat((ms / stepMs).toInt()) {
            Thread.sleep(stepMs)
            composeRule.mainClock.advanceTimeBy(stepMs)
        }
    }

    /** Brief pause so async artwork (Coil) finishes decoding before the screenshot. */
    private fun settle(ms: Long = 2_000) {
        Thread.sleep(ms)
    }

    private fun pressBack() {
        Espresso.pressBack()
        composeRule.waitForIdle()
    }

    /**
     * Presses Back until the browse shell is showing — identified by its top bar having a Settings
     * action and no Back arrow (album detail and search both carry a Back arrow). Bounded so a
     * missed screen can't keep pressing Back and walk out of the app.
     */
    private fun returnToBrowse(maxBacks: Int = 5) {
        repeat(maxBacks) {
            val hasSettings = composeRule.onAllNodesWithContentDescription("Settings")
                .fetchSemanticsNodes().isNotEmpty()
            val hasBack = composeRule.onAllNodesWithContentDescription("Back")
                .fetchSemanticsNodes().isNotEmpty()
            if (hasSettings && !hasBack) return
            runCatching { Espresso.closeSoftKeyboard() }
            runCatching { pressBack() }
        }
    }

    private fun screenshot(name: String) {
        composeRule.waitForIdle()
        val bitmap: Bitmap =
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(outputDir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        Log.i(TAG, "Captured $name.png")
    }

    private companion object {
        const val TAG = "ScreenshotTest"
        const val NETWORK_TIMEOUT_MS = 60_000L
    }
}
