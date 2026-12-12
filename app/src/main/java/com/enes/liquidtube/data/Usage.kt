package com.enes.liquidtube.data

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Anonymous usage totals (the server's docs/TELEMETRY.md): counted on the phone and sent now
 * and then. Nothing says who or which phone this is, and no addresses or search words go.
 */
object Usage {
    private const val URL_ = "https://yilansoft.com/yilansoft/api/v1/telemetry"
    private lateinit var app: Application
    private val store by lazy { app.getSharedPreferences("usage", Context.MODE_PRIVATE) }
    private var enabled: () -> Boolean = { true }
    private var signedIn: () -> Boolean = { false }
    private var leaving: () -> Unit = {}
    private var screens = 0
    private var since = 0L
    @Volatile private var sending = false
    private var sentAt = SystemClock.elapsedRealtime()

    private val on get() = ::app.isInitialized && enabled()

    fun init(application: Application, isEnabled: () -> Boolean, isSignedIn: () -> Boolean, onLeaving: () -> Unit = {}) {
        app = application
        enabled = isEnabled
        signedIn = isSignedIn
        leaving = onLeaving
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // Written at once: the process is about to end.
            runCatching { if (on) store.edit().putLong("m:crash", store.getLong("m:crash", 0) + 1).commit() }
            previous?.uncaughtException(t, e)
        }
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (screens++ == 0) {
                    since = SystemClock.elapsedRealtime()
                    daily()
                }
            }
            override fun onActivityStopped(activity: Activity) {
                if (--screens <= 0) {
                    screens = 0
                    if (!activity.isChangingConfigurations) left()
                }
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, out: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    @Synchronized
    fun add(metric: String, n: Long = 1) {
        if (!on || n <= 0) return
        store.edit().putLong("m:$metric", store.getLong("m:$metric", 0) + n).apply()
    }

    fun feature(name: String) = add("f.$name")

    /** Seconds, also filed under this phone's hour and weekday. */
    private fun spent(total: String, hour: String, weekday: String, seconds: Long) {
        val now = Calendar.getInstance()
        add(total, seconds)
        add("$hour.%02d".format(Locale.ROOT, now.get(Calendar.HOUR_OF_DAY)), seconds)
        add("$weekday.${now.get(Calendar.DAY_OF_WEEK) - 1}", seconds)
    }

    private var heard = 0L
    fun listened(ms: Long) {
        heard += ms
        if (heard < 15_000) return
        spent("listen", "lh", "ld", heard / 1000)
        heard %= 1000
        // Music can play for hours with the app out of sight.
        if (SystemClock.elapsedRealtime() - sentAt > 15 * 60_000) send()
    }

    private var song = ""
    private var songAt = 0L
    fun songStarted(id: String) {
        if (id == song) return
        val now = SystemClock.elapsedRealtime()
        if (song.isNotEmpty() && now - songAt < 30_000) add("skips")
        song = id
        songAt = now
        add("plays")
    }

    private fun daily() {
        if (!on) return
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        val today = format.format(Date())
        if (store.getString("day", null) == today) return
        val first = store.getString("first", null) ?: today.also { store.edit().putString("first", it).apply(); add("new") }
        store.edit().putString("day", today).apply()
        val age = runCatching { (format.parse(today)!!.time - format.parse(first)!!.time) / 86_400_000 }.getOrDefault(0L)
        add("active")
        add("age." + when { age < 1 -> "new"; age < 7 -> "week"; age < 30 -> "month"; else -> "older" })
        add("lang." + Locale.getDefault().language.take(2))
        add("os." + Build.VERSION.RELEASE.substringBefore('.'))
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()?.let { add("v.${it.substringBefore('-')}") }
        val night = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        add(if (night) "theme.dark" else "theme.light")
        add(if (signedIn()) "signed_in" else "guest")
    }

    private fun left() {
        val seconds = (SystemClock.elapsedRealtime() - since) / 1000
        if (seconds >= 3) {
            spent("seconds", "h", "d", seconds)
            add("sessions")
            add("len." + when { seconds < 60 -> "1"; seconds < 300 -> "5"; seconds < 900 -> "15"; seconds < 3600 -> "60"; else -> "more" })
            leaving()
        }
        send()
    }

    private fun send() {
        if (!on || sending) return
        val batch = store.all.filterKeys { it.startsWith("m:") }.mapValues { it.value as Long }
        if (batch.isEmpty()) return
        sending = true
        sentAt = SystemClock.elapsedRealtime()
        thread {
            val counts = batch.entries.joinToString(",") { "\"${it.key.removePrefix("m:")}\":${it.value}" }
            val body = """{"app":"liquidtube","platform":"android","counts":{$counts}}"""
            val ok = runCatching {
                val c = URL(URL_).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("X-YilanSoft", "1")
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
                (c.responseCode in 200..299).also { c.disconnect() }
            }.getOrDefault(false)
            if (ok) synchronized(this) {
                val edit = store.edit()
                for ((key, sent) in batch) {
                    val rest = store.getLong(key, 0) - sent
                    if (rest > 0) edit.putLong(key, rest) else edit.remove(key)
                }
                edit.apply()
            }
            sending = false
        }
    }
}
