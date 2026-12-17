package com.enes.liquidtube.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class LanguageOption(val code: String, val displayName: String, val nativeName: String)

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    private val _appLanguage = MutableStateFlow(prefs.safeGetString(KEY_APP_LANGUAGE, "") ?: "")
    /** Selected app language code ("" = System Default, "tr" = Turkish, "en" = English, etc.). */
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    init {
        applyLanguage(_appLanguage.value)
    }

    fun setAppLanguage(code: String) {
        _appLanguage.value = code
        prefs.edit().putString(KEY_APP_LANGUAGE, code).apply()
        applyLanguage(code)
    }

    /** Interface language (redraws every screen) and the language YouTube Music answers in. */
    private fun applyLanguage(code: String) {
        com.enes.liquidtube.ui.theme.AppLanguage.code = code
        val lang = com.enes.liquidtube.ui.theme.AppLanguage.effective
        // English and Turkish are built in; any other language loads its community file.
        com.enes.liquidtube.ui.theme.AppLanguage.translations = Translations.load(appContext, lang)
        com.enes.innertube.InnerTube.hl = lang
        com.enes.innertube.InnerTube.gl = if (lang == "tr") "TR" else java.util.Locale.getDefault().country.ifBlank { "US" }
    }

    /** System Default + English + Turkish, plus any community languages found in assets/i18n. */
    fun languageOptions(): List<LanguageOption> = buildList {
        addAll(SUPPORTED_LANGUAGES)
        Translations.available(appContext).forEach { code ->
            add(LanguageOption(code, Translations.englishName(code), Translations.nativeName(code)))
        }
    }

    private val _dataSaver = MutableStateFlow(prefs.safeGetBoolean(KEY_DATA_SAVER, false))
    /** Prefer the lowest-bitrate stream (saves mobile data). */
    val dataSaver: StateFlow<Boolean> = _dataSaver.asStateFlow()

    fun setDataSaver(enabled: Boolean) {
        _dataSaver.value = enabled
        prefs.edit().putBoolean(KEY_DATA_SAVER, enabled).apply()
    }

    private val _boxyNowPlaying = MutableStateFlow(prefs.safeGetBoolean(KEY_BOXY_NOW_PLAYING, false))
    /** Portrait Now Playing: a smaller square "boxy" cover over a blurred backdrop
     *  (the landscape look) instead of the full-bleed cropped artwork. */
    val boxyNowPlaying: StateFlow<Boolean> = _boxyNowPlaying.asStateFlow()

    fun setBoxyNowPlaying(enabled: Boolean) {
        _boxyNowPlaying.value = enabled
        prefs.edit().putBoolean(KEY_BOXY_NOW_PLAYING, enabled).apply()
    }

    private val _autoplay = MutableStateFlow(prefs.safeGetBoolean(KEY_AUTOPLAY, true))
    /** Keep the music going with similar songs when the queue runs out (the ∞ button). */
    val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()

    private val _countPlays = MutableStateFlow(prefs.safeGetBoolean("countPlays", true))
    /** While signed out, add played songs to the server's anonymous totals. */
    val countPlays: StateFlow<Boolean> = _countPlays.asStateFlow()

    fun setCountPlays(enabled: Boolean) {
        _countPlays.value = enabled
        prefs.edit().putBoolean("countPlays", enabled).apply()
    }

    fun setAutoplay(enabled: Boolean) {
        _autoplay.value = enabled
        prefs.edit().putBoolean(KEY_AUTOPLAY, enabled).apply()
    }

    private val _crossfade = MutableStateFlow(prefs.safeGetInt(KEY_CROSSFADE, 0))
    /** Seconds to fade out the ending song and fade in the next one; 0 = off (gapless). */
    val crossfadeSeconds: StateFlow<Int> = _crossfade.asStateFlow()

    fun setCrossfadeSeconds(seconds: Int) {
        _crossfade.value = seconds
        prefs.edit().putInt(KEY_CROSSFADE, seconds).apply()
    }

    private val _autoSkip = MutableStateFlow(prefs.safeGetBoolean(KEY_AUTO_SKIP, false))
    /** Skip long intros, instrumental breaks and silence without asking. */
    val autoSkip: StateFlow<Boolean> = _autoSkip.asStateFlow()

    fun setAutoSkip(enabled: Boolean) {
        _autoSkip.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_SKIP, enabled).apply()
    }

    private val _themeMode = MutableStateFlow(prefs.safeGetString("theme_mode", "system") ?: "system")
    /** "system", "light" or "dark". */
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    private val _skipSponsors = MutableStateFlow(prefs.safeGetBoolean("skip_sponsors", true))
    /** Jump over paid reads in podcasts (timings from SponsorBlock). */
    val skipSponsors: StateFlow<Boolean> = _skipSponsors.asStateFlow()

    fun setSkipSponsors(enabled: Boolean) {
        _skipSponsors.value = enabled
        prefs.edit().putBoolean("skip_sponsors", enabled).apply()
    }

    private val _noSkip = MutableStateFlow(prefs.safeGetStringSet(KEY_NO_SKIP, emptySet()).orEmpty().toSet())
    /** Songs where nothing is skipped or offered for skipping. */
    val noSkipSongs: StateFlow<Set<String>> = _noSkip.asStateFlow()

    fun toggleNoSkip(id: String) {
        val next = if (id in _noSkip.value) _noSkip.value - id else _noSkip.value + id
        _noSkip.value = next
        prefs.edit().putStringSet(KEY_NO_SKIP, next).apply()
    }

    private val _accent = MutableStateFlow(prefs.safeGetInt(KEY_ACCENT, 0))
    /** Index into the accent palette (0 = Apple red). */
    val accent: StateFlow<Int> = _accent.asStateFlow()

    fun setAccent(index: Int) {
        _accent.value = index
        prefs.edit().putInt(KEY_ACCENT, index).apply()
    }

    private val _background = MutableStateFlow(prefs.safeGetString(KEY_BACKGROUND, "none") ?: "none")
    /** The account's background wash: "none" or a name from [com.enes.liquidtube.ui.theme.Washes]. */
    val background: StateFlow<String> = _background.asStateFlow()

    fun setBackground(name: String) {
        _background.value = name
        prefs.edit().putString(KEY_BACKGROUND, name).apply()
    }

    private val _glassRefraction = MutableStateFlow(prefs.safeGetBoolean(KEY_GLASS, true))
    /** Liquid Glass lens refraction; off = plain frosted glass (lighter on the GPU). */
    val glassRefraction: StateFlow<Boolean> = _glassRefraction.asStateFlow()

    fun setGlassRefraction(enabled: Boolean) {
        _glassRefraction.value = enabled
        prefs.edit().putBoolean(KEY_GLASS, enabled).apply()
    }

    private val _smart = MutableStateFlow(prefs.safeGetBoolean(KEY_SMART, true))
    /** Automatically keep a smart Offline Mix of your music downloaded. */
    val smartDownloads: StateFlow<Boolean> = _smart.asStateFlow()

    fun setSmartDownloads(enabled: Boolean) {
        _smart.value = enabled
        prefs.edit().putBoolean(KEY_SMART, enabled).apply()
    }

    private val _smartSize = MutableStateFlow(prefs.safeGetInt(KEY_SMART_SIZE, 50))
    /** How many songs the Offline Mix keeps. */
    val smartSize: StateFlow<Int> = _smartSize.asStateFlow()

    fun setSmartSize(size: Int) {
        _smartSize.value = size
        prefs.edit().putInt(KEY_SMART_SIZE, size).apply()
    }

    private val _smartCellular = MutableStateFlow(prefs.safeGetBoolean(KEY_SMART_CELL, false))
    /** Allow Offline Mix downloads on mobile data (default: Wi-Fi only). */
    val smartOnCellular: StateFlow<Boolean> = _smartCellular.asStateFlow()

    fun setSmartOnCellular(enabled: Boolean) {
        _smartCellular.value = enabled
        prefs.edit().putBoolean(KEY_SMART_CELL, enabled).apply()
    }

    private val _cacheSize = MutableStateFlow(prefs.safeGetInt(KEY_CACHE_MB, 2048))
    /** Listening cache limit in MB (songs you play are kept here for offline). */
    val cacheSizeMb: StateFlow<Int> = _cacheSize.asStateFlow()

    fun setCacheSizeMb(mb: Int) {
        _cacheSize.value = mb
        prefs.edit().putInt(KEY_CACHE_MB, mb).apply()
    }

    private val _premium = MutableStateFlow(prefs.safeGetBoolean(KEY_PREMIUM, true))
    /** Try YouTube Music Premium's 256kbps streams (signed-in Premium accounts). */
    val premiumAudio: StateFlow<Boolean> = _premium.asStateFlow()

    fun setPremiumAudio(enabled: Boolean) {
        _premium.value = enabled
        prefs.edit().putBoolean(KEY_PREMIUM, enabled).apply()
    }

    private val _eq = MutableStateFlow(prefs.safeGetString(KEY_EQ, "off") ?: "off")
    /** Equalizer preset id (see AudioFx.PRESETS). */
    val eqPreset: StateFlow<String> = _eq.asStateFlow()

    fun setEqPreset(id: String) {
        _eq.value = id
        prefs.edit().putString(KEY_EQ, id).apply()
    }

    private val _soundCheck = MutableStateFlow(prefs.safeGetBoolean(KEY_SOUNDCHECK, false))
    /** Even out volume between songs (YouTube loudness data). */
    val soundCheck: StateFlow<Boolean> = _soundCheck.asStateFlow()

    fun setSoundCheck(enabled: Boolean) {
        _soundCheck.value = enabled
        prefs.edit().putBoolean(KEY_SOUNDCHECK, enabled).apply()
    }

    private val _translate = MutableStateFlow(prefs.safeGetBoolean(KEY_TRANSLATE, false))
    /** Show a translation under each lyric line. */
    val translateLyrics: StateFlow<Boolean> = _translate.asStateFlow()

    fun setTranslateLyrics(enabled: Boolean) {
        _translate.value = enabled
        prefs.edit().putBoolean(KEY_TRANSLATE, enabled).apply()
    }

    private val _translateTo = MutableStateFlow(prefs.safeGetString(KEY_TRANSLATE_TO, "") ?: "")
    /** Language code to translate lyrics into ("" = the phone's language). */
    val translateTo: StateFlow<String> = _translateTo.asStateFlow()

    fun setTranslateTo(code: String) {
        _translateTo.value = code
        prefs.edit().putString(KEY_TRANSLATE_TO, code).apply()
    }

    private val _lockLyrics = MutableStateFlow(prefs.safeGetBoolean(KEY_LOCK_LYRICS, true))
    /** Show the line being sung in the media notification / lock screen. */
    val lockScreenLyrics: StateFlow<Boolean> = _lockLyrics.asStateFlow()

    fun setLockScreenLyrics(enabled: Boolean) {
        _lockLyrics.value = enabled
        prefs.edit().putBoolean(KEY_LOCK_LYRICS, enabled).apply()
    }

    private val _autoResume = MutableStateFlow(prefs.safeGetBoolean(KEY_AUTO_RESUME, true))
    /** Pick up where you left off when headphones or a car connect. */
    val autoResume: StateFlow<Boolean> = _autoResume.asStateFlow()

    fun setAutoResume(enabled: Boolean) {
        _autoResume.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_RESUME, enabled).apply()
    }

    private val _releaseAlerts = MutableStateFlow(prefs.safeGetBoolean(KEY_RELEASES, true))
    /** Notify about new releases from artists you follow. */
    val releaseAlerts: StateFlow<Boolean> = _releaseAlerts.asStateFlow()

    fun setReleaseAlerts(enabled: Boolean) {
        _releaseAlerts.value = enabled
        prefs.edit().putBoolean(KEY_RELEASES, enabled).apply()
    }

    private val _socialAlerts = MutableStateFlow(prefs.safeGetBoolean(KEY_SOCIAL, true))
    /** Notify about friend requests and changes to playlists shared with friends. */
    val socialAlerts: StateFlow<Boolean> = _socialAlerts.asStateFlow()

    fun setSocialAlerts(enabled: Boolean) {
        _socialAlerts.value = enabled
        prefs.edit().putBoolean(KEY_SOCIAL, enabled).apply()
    }

    private val _autoUpdate = MutableStateFlow(prefs.safeGetBoolean(AppUpdater.KEY_AUTO_CHECK, true))
    /** Check GitHub for a newer LiquidTube and offer to install it. */
    val autoUpdateCheck: StateFlow<Boolean> = _autoUpdate.asStateFlow()

    fun setAutoUpdateCheck(enabled: Boolean) {
        _autoUpdate.value = enabled
        prefs.edit().putBoolean(AppUpdater.KEY_AUTO_CHECK, enabled).apply()
    }

    private val _station = MutableStateFlow(prefs.safeGetString(KEY_STATION, "balanced") ?: "balanced")
    /** Station style: "familiar", "balanced" or "discovery". */
    val stationStyle: StateFlow<String> = _station.asStateFlow()

    fun setStationStyle(style: String) {
        _station.value = style
        prefs.edit().putString(KEY_STATION, style).apply()
    }

    private val _songOrders = MutableStateFlow(SORT_SCREENS.associateWith { prefs.safeGetString("sort_$it", SongOrder.Added.key) ?: SongOrder.Added.key })
    /** The sort pill's choice per screen ("library", "local", "add"), remembered. */
    val songOrders: StateFlow<Map<String, String>> = _songOrders.asStateFlow()

    fun songOrder(screen: String): SongOrder = SongOrder.of(_songOrders.value[screen])

    fun setSongOrder(screen: String, order: SongOrder) {
        _songOrders.value = _songOrders.value + (screen to order.key)
        prefs.edit().putString("sort_$screen", order.key).apply()
    }

    private val _onboardingSeen = MutableStateFlow(prefs.safeGetBoolean(KEY_ONBOARDING, false))
    /** Whether the first-launch walkthrough has been shown (once per install). */
    val onboardingSeen: StateFlow<Boolean> = _onboardingSeen.asStateFlow()

    fun setOnboardingSeen() {
        _onboardingSeen.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING, true).apply()
    }

    /** Help → Welcome Tour. */
    fun replayOnboarding() {
        _onboardingSeen.value = false
        prefs.edit().putBoolean(KEY_ONBOARDING, false).apply()
    }

    companion object {
        private const val KEY_ONBOARDING = "onboarding_seen"
        /** Screens with a sort pill. */
        val SORT_SCREENS = listOf("library", "local", "add")
        /** Languages the interface is translated into ("" = follow the phone). */
        val SUPPORTED_LANGUAGES = listOf(
            LanguageOption("", "System Default", "Sistem Varsayılanı"),
            LanguageOption("en", "English", "English"),
            LanguageOption("tr", "Turkish", "Türkçe"),
        )

        private const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_AUTO_RESUME = "auto_resume"
        const val KEY_TRANSLATE = "translate_lyrics"
        const val KEY_TRANSLATE_TO = "translate_to"
        const val KEY_LOCK_LYRICS = "lock_lyrics"
        const val KEY_RELEASES = "release_alerts"
        const val KEY_SOCIAL = "social_alerts"
        const val KEY_EQ = "eq_preset"
        const val KEY_SOUNDCHECK = "sound_check"
        const val KEY_STATION = "station_style"
        const val KEY_PREMIUM = "premium_audio"
        const val KEY_CACHE_MB = "cache_mb"
        const val KEY_SMART = "smart_downloads"
        const val KEY_SMART_SIZE = "smart_size"
        const val KEY_SMART_CELL = "smart_cellular"
        const val KEY_DATA_SAVER = "data_saver"
        const val KEY_BOXY_NOW_PLAYING = "boxy_now_playing"
        const val KEY_AUTOPLAY = "autoplay"
        const val KEY_CROSSFADE = "crossfade_s"
        const val KEY_ACCENT = "accent"
        const val KEY_BACKGROUND = "background"
        const val KEY_NO_SKIP = "no_skip_songs"
        const val KEY_AUTO_SKIP = "auto_skip"
        const val KEY_GLASS = "glass_refraction"
    }
}
