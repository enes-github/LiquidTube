package com.enes.liquidtube

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.navigation.AppScaffold
import com.enes.liquidtube.ui.theme.LiquidTubeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerConnection: PlayerConnection

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** A notification (new release) asked to open an album or single. */
    private fun handleIntent(intent: android.content.Intent?) {
        if (intent?.action == android.content.Intent.ACTION_VIEW) {
            // yilansoft.com/liquidtube/webplayer/party/<code>, /share/<id> or /together/<id>
            val path = intent.data?.pathSegments.orEmpty()
            if (path.size == 4 && (path[2] == "party" || path[2] == "share" || path[2] == "together")) {
                // A link whose id isn't a plain id (it could steer the calls made with your sign-in) opens nothing.
                com.enes.liquidtube.data.PlayLink.session(path)?.let { com.enes.liquidtube.ui.navigation.PendingNav.link.value = it }
                com.enes.liquidtube.data.Usage.feature("link_open")
                intent.data = null
                return
            }
            // yilansoft.com/liquidtube/webplayer/play/<kind>/<id>: "Play in LiquidTube" from LiquidSurf.
            if (path.size >= 3 && path[2] == "play") {
                val encoded = intent.data?.encodedPath
                com.enes.liquidtube.data.PlayLink.parse(encoded)?.let {
                    com.enes.liquidtube.ui.navigation.PendingNav.play.value = it
                    com.enes.liquidtube.data.Usage.feature("link_open")
                }
                // A kind this version doesn't know (newer ones may come) or a broken link: the app's Home.
                if (com.enes.liquidtube.data.PlayLink.opensHome(encoded)) com.enes.liquidtube.ui.navigation.PendingNav.openHome.value = true
                intent.data = null
                return
            }
        }
        if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val query = intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty().trim()
            // An empty query ("play some music") resumes what you were listening to.
            if (query.isEmpty()) playerConnection.togglePlayPause().also { intent.action = null; return }
            playerConnection.playFromQuery(query)
            intent.action = null
            return
        }
        intent?.getStringExtra(com.enes.liquidtube.data.Shortcuts.EXTRA_ACTION)?.let { action ->
            when (action) {
                com.enes.liquidtube.data.Shortcuts.SEARCH ->
                    com.enes.liquidtube.ui.navigation.PendingNav.openSearch.value = true
                com.enes.liquidtube.data.Shortcuts.SHUFFLE_FAVORITES -> playerConnection.shuffleFavorites()
                com.enes.liquidtube.data.Shortcuts.OFFLINE_MIX -> playerConnection.playOfflineMix()
            }
            intent.removeExtra(com.enes.liquidtube.data.Shortcuts.EXTRA_ACTION)
        }
        intent?.getStringExtra(EXTRA_OPEN_COLLECTION)?.let {
            com.enes.liquidtube.ui.navigation.PendingNav.collection.value = it
            intent.removeExtra(EXTRA_OPEN_COLLECTION)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_PARTY, false) == true) {
            // Opened from "wants to join your party": the host's screen, where the answer is.
            com.enes.liquidtube.ui.navigation.PendingNav.partySong.value = null
            com.enes.liquidtube.ui.navigation.PendingNav.link.value = "partyhost" to ""
            intent.removeExtra(EXTRA_OPEN_PARTY)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_FRIENDS, false) == true) {
            // Opened from a friend notification.
            com.enes.liquidtube.ui.navigation.PendingNav.link.value = "friends" to ""
            intent.removeExtra(EXTRA_OPEN_FRIENDS)
        }
        if (intent?.getBooleanExtra(EXTRA_SHOW_UPDATE, false) == true) {
            // Opened from the "Update available" notification: let the sheet show again.
            com.enes.liquidtube.data.AppUpdater.requestPrompt()
            intent.removeExtra(EXTRA_SHOW_UPDATE)
        }
    }

    companion object {
        const val EXTRA_OPEN_COLLECTION = "open_collection"
        const val EXTRA_SHOW_UPDATE = "show_update"
        const val EXTRA_OPEN_FRIENDS = "open_friends"
        const val EXTRA_OPEN_PARTY = "open_party"
    }

    override fun onStart() {
        super.onStart()
        playerConnection.onAppForeground()
    }

    override fun onResume() {
        super.onResume()
        // "Remove animations" may have changed while away: the motion tokens follow it.
        com.enes.liquidtube.ui.theme.Motion.read(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        playerConnection.initialize()
        handleIntent(intent)
        // Keep the system splash (icon on black) up until the in-app launch screen has drawn,
        // so there's no empty black frame between the two.
        if (savedInstanceState == null) {
            val content = findViewById<android.view.View>(android.R.id.content)
            content.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!com.enes.liquidtube.ui.launch.Startup.overlayDrawn) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            })
        }

        setContent {
            androidx.compose.runtime.LaunchedEffect(Unit) { com.enes.liquidtube.ui.theme.Backgrounds.load(this@MainActivity) }
            val accentIndex by playerConnection.settings.accent.collectAsStateWithLifecycle()
            val refraction by playerConnection.settings.glassRefraction.collectAsStateWithLifecycle()
            val wash by playerConnection.settings.background.collectAsStateWithLifecycle()
            val themeMode by playerConnection.settings.themeMode.collectAsStateWithLifecycle()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = when (themeMode) { "light" -> false; "dark" -> true; else -> systemDark }
            // The status and navigation icons, and the window behind the pages, follow the app's choice.
            androidx.compose.runtime.SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE))
            }
            val fromArtwork = accentIndex == com.enes.liquidtube.ui.theme.ACCENT_ARTWORK
            val playing by playerConnection.current.collectAsStateWithLifecycle()
            val artAccent = com.enes.liquidtube.ui.theme.rememberArtworkAccent(if (fromArtwork) playing?.thumbnailUrl else null)
            LiquidTubeTheme(
                darkTheme = dark,
                accent = if (fromArtwork) artAccent
                    else com.enes.liquidtube.ui.theme.AccentPalette.getOrNull(accentIndex)?.second
                        ?: com.enes.liquidtube.ui.theme.AppleRed,
                glassRefraction = refraction,
                wash = wash,
            ) {
                // Ask for notification permission (Android 13+) so the media
                // notification can show.
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { /* ignore result */ }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                // Look for a newer LiquidTube on each launch; the update sheet appears if there is one.
                LaunchedEffect(Unit) {
                    com.enes.liquidtube.data.AppUpdater.check(this@MainActivity, notify = false)
                }
                // What happened between friends while the app was closed shows up as notifications now, not an hour from now.
                LaunchedEffect(Unit) {
                    runCatching { com.enes.liquidtube.sync.SocialAlerts.check(applicationContext) }
                }

                // The launch screen covers the app until it has connected and loaded Home.
                var launching by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }
                androidx.compose.foundation.layout.Box {
                    AppScaffold(connection = playerConnection)
                    com.enes.liquidtube.sync.LinkSheet(playerConnection)
                    if (launching) com.enes.liquidtube.ui.launch.LaunchOverlay(onFinished = { launching = false })
                }
            }
        }
    }
}
