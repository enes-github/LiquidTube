package com.enes.liquidtube.sync

import android.Manifest
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.enes.liquidtube.data.AppUpdater
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/** Helpers for looking at the notifications on a phone: sign in, look at the server, ask for the update one. */
@RunWith(AndroidJUnit4::class)
class AlertsShots {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val args get() = InstrumentationRegistry.getArguments()

    @Test fun signInAndStartFromNow() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val sync = EntryPointAccessors.fromApplication(context.applicationContext, SocialEntryPoint::class.java).serverSync()
        runBlocking {
            sync.signIn(args.getString("user")!!, args.getString("pass")!!)
            kotlinx.coroutines.delay(2500)   // the saved sign-in is written in the background
        }
    }

    @Test fun lookAtTheServer() {
        runBlocking { SocialAlerts.check(context) }
    }

    @Test fun askForTheUpdateNotification() {
        context.getSharedPreferences("app_update", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { AppUpdater.check(context, notify = true) }
    }

    /** The same path the song menu takes: a guest in a party sends a song to its queue. */
    @Test fun addToThePartyFromAMenu() {
        val sync = EntryPointAccessors.fromApplication(context.applicationContext, SocialEntryPoint::class.java).serverSync()
        sync.joinedParty(args.getString("code")!!, "Road trip")
        PartyState.addAsync(com.enes.innertube.models.SongItem(id = "dQw4w9WgXcQ", title = "Test song", artists = "Someone"))
        Thread.sleep(5000)
    }
}
