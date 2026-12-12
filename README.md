<h1 align="center">LiquidTube</h1>

<p align="center">
  <a href="https://github.com/enes-github/LiquidTube/releases/latest"><img src="https://img.shields.io/github/v/release/enes-github/LiquidTube?label=download&color=fa2d48"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-34C759">
  <img src="https://img.shields.io/badge/license-GPL--3.0-0A84FF">
</p>

<p align="center">
  A native Android music player with an iOS&nbsp;26 "Liquid Glass" look, built on top of YouTube Music.<br>
  Kotlin · Jetpack Compose · Media3
</p>

<p align="center">
  <img src="docs/screenshots/home.jpg" width="200">
  <img src="docs/screenshots/podcasts.jpg" width="200">
  <img src="docs/screenshots/now-playing.jpg" width="200">
  <img src="docs/screenshots/lyrics.jpg" width="200">
</p>

> A personal project, not affiliated with Apple, Google or YouTube. You sign in with
> your own YouTube Music account; Premium features use your own Premium subscription.

---

## ✨ Features

### 🎧 Now Playing
Full-bleed artwork that melts into a progressive blur, an accent colour taken from the
cover, and a player that springs open from the mini-player.

- **Synced lyrics, word by word.** Tap a line to jump to it; hold it to share a lyric card.
- **Lyric translations.** A translation under every line, in the language you pick.
- **Queue.** Drag to reorder (it scrolls when you reach the edge), swipe to remove with
  **Undo**, and a **History** of what already played.
- **256 kbps Premium audio**, crossfade, equalizer, Sound Check, sleep timer and playback speed.
- **Smart shuffle.** Never the same artist twice in a row; leans toward what you love.

<p align="center">
  <img src="docs/screenshots/now-playing.jpg" width="220">
  <img src="docs/screenshots/lyrics.jpg" width="220">
  <img src="docs/screenshots/queue.jpg" width="220">
</p>

### 🎙️ Podcasts
- A **Podcasts** tab with shows picked from what you play, topic chips (News, True Crime, Science, Comedy… 23 in all),
  popular shows with their subscriber counts, and **Because you played…**.
- **Follow** shows. Every episode remembers where you stopped, on this phone and your other devices.
- **Back 15 s / forward 30 s** buttons, a notification for **new episodes**, and **sponsor reads skipped** when
  listeners have marked them (SponsorBlock).
- Search has **Podcasts** and **Episodes** filters, biggest shows first; a search like "true crime" leads with podcasts.

<p align="center">
  <img src="docs/screenshots/podcasts.jpg" width="220">
  <img src="docs/screenshots/podcast-show.jpg" width="220">
  <img src="docs/screenshots/search-podcasts.jpg" width="220">
</p>

### ▶️ Continue Listening, on every device
Music and podcasts each keep their own place, on this phone and your other devices. Slide through the cards
on Home; the newest comes first. Pick up on the **web player** at `yilansoft.com/liquidtube/webplayer`, control
your phone from it, or move the music across.

### 👥 Together
**Shared playlists** friends can add to, **friends** (they see nothing until you turn sharing on), **friend mixes**,
**party mode** and **Listen Along**. Play your own music files from **On This Phone**: nothing about them leaves the phone.

### 🌗 Make it yours
**System, Light or Dark**, an accent colour and a background for the app; they follow your YılanSoft account
to your other devices unless an app keeps its own style.

<p align="center">
  <img src="docs/screenshots/appearance.jpg" width="220">
  <img src="docs/screenshots/whats-new.jpg" width="220">
  <img src="docs/screenshots/library.jpg" width="220">
</p>

### 🔎 Browse & search
- Home, New and Radio from your YouTube Music account, with mood chips and pull to refresh.
- **New from Your Artists.** Releases from artists you follow, with a notification.
- Search with filters (songs, albums, artists, playlists) that forgives typos.
- **In Your Library.** Finds your own songs by name **or by a line from their lyrics**.
- Artist pages in the style of iOS 27, plus album and playlist pages.

<p align="center">
  <img src="docs/screenshots/search-lyrics.jpg" width="220">
  <img src="docs/screenshots/new-releases.jpg" width="220">
  <img src="docs/screenshots/album.jpg" width="220">
</p>

### 📚 Your library
- Favorites, Recently Played (**all your devices** or just this one), Downloaded and Offline Mix.
- **Smart playlists** that fill themselves: On Repeat, Most Played, Forgotten Favorites,
  Downloaded but Never Played, and a mix for the time of day (morning, afternoon,
  evening, late night).
- **Your own playlists.** They live on your YılanSoft account, so they work without a
  YouTube Music sign-in and are on every device and in the web player. Search to add
  songs, edit, rename, change the cover, and get suggestions that follow what you add.
  A YouTube Music playlist can be moved into LiquidTube's own.
- **Collaborate.** Invite friends with a link or straight from your friend list; each
  song shows who added it, and you can make a playlist private or public any time.
- **Friends.** The button beside your account in Library: add friends, answer requests,
  see what they play, and make a friend mix. Turn off *Show friends what I play* any time.
- Plays sync to your YouTube Music history, so other devices see them too.

<p align="center">
  <img src="docs/screenshots/library.jpg" width="220">
  <img src="docs/screenshots/playlist.jpg" width="220">
  <img src="docs/screenshots/playlist-edit.jpg" width="220">
</p>
<p align="center">
  <img src="docs/screenshots/playlist-invite.jpg" width="220">
  <img src="docs/screenshots/friends.jpg" width="220">
  <img src="docs/screenshots/playlist-suggestions.jpg" width="220">
</p>

### 📴 Offline that just works
- Downloads, plus a **smart Offline Mix** that keeps your favourite and most-played
  songs downloaded on Wi-Fi.
- A **listening cache**: everything you play is saved as it streams.
- The app **notices when the connection drops**: the song keeps playing and the queue
  switches to music you have offline. When you're back online, your original queue returns.
- Lyrics are saved too, so they show offline.

### 📊 Replay
Your month in minutes, top songs and top artists, played as an **Instagram-style story**
and shareable as an image.

<p align="center">
  <img src="docs/screenshots/replay-story.jpg" width="220">
  <img src="docs/screenshots/replay-artists.jpg" width="220">
</p>

### 📱 Beyond the app
- **Home screen widgets.** Now Playing, and **live lyrics** that slide line by line.
- **Lyrics on the lock screen** and in the notification.
- **Screen saver while charging.** The cover and the lyrics, with a clock.
- **Android Auto** and "Play … on LiquidTube" from Google Assistant.
- **Resume automatically** when headphones, a speaker or the car connects.

<p align="center">
  <img src="docs/screenshots/lyrics-widget.jpg" width="220">
  <img src="docs/screenshots/screensaver.jpg" width="220">
</p>

### 🖥️ Landscape
A side tab rail, and a two-column player: the cover on one side, the controls on the
other. Lyrics and the queue take over the left side.

<p align="center">
  <img src="docs/screenshots/landscape-player.jpg" width="440">
  <img src="docs/screenshots/landscape-lyrics.jpg" width="440">
</p>
<p align="center">
  <img src="docs/screenshots/landscape-home.jpg" width="440">
  <img src="docs/screenshots/landscape-album.jpg" width="440">
</p>

### 💾 Backup
Daily backup to Google Drive, or a one-off file. A restore brings back your favorites,
stats and settings, and **re-downloads your downloads and Offline Mix**.

---

## 📥 Install

Download the latest APK from [**Releases**](https://github.com/enes-github/LiquidTube/releases/latest)
and open it on your phone (allow installing from your browser or file manager when asked).
Android 12 or newer.

## 🛠️ Build

- Android Studio (Ladybug or newer), JDK 17
- minSdk 31 (Android 12; needed for the RenderEffect glass blur)
- Build the **release** variant for smooth performance:

```sh
./gradlew :app:assembleRelease
```

## 🗂️ Project layout

| Path | What's inside |
| --- | --- |
| `innertube/` | YouTube Music (InnerTube) API client |
| `app/.../ui/` | Compose screens and the Liquid Glass components |
| `app/.../playback/` | Media3 service, queue logic, lock-screen lyrics, Android Auto |
| `app/.../premium/` | 256 kbps Premium stream support |
| `app/.../download/` | Downloads, Offline Mix, listening cache |
| `app/.../data/` | Settings, library, lyrics, translations, backup, network monitor |
| `app/.../widget/`, `dream/` | Home screen widgets and the screen saver |

## 📄 License

LiquidTube is free software under the [GNU General Public License v3.0](LICENSE).
You can use, change and share it; versions you share must stay open source under the same license.

## Screenshots

The pictures above show the app as it looks now. Changing how something looks means refreshing them too: see [docs/SCREENSHOTS.md](docs/SCREENSHOTS.md).
