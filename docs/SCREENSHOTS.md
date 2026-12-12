# Screenshots

Pictures show the app as it looks now. Whenever a change alters how something looks, update them in the same piece of work.

- **README**: `docs/screenshots/*.jpg`, linked from `README.md`. Replace the file when a screen changes; add one for a new screen.
- **Website** (kept in the web repo, `LiquidTubeWeb`): `landing/assets/app-*.jpg` and `web-*.jpg`, plus the gallery page (`landing/assets/gallery.js`, shown at `yilansoft.com/liquidtube/gallery`, headers in four languages). Deploy after changing them.
- **What's New** (`ui/help/WhatsNew.kt`) uses pictures in `res/drawable-nodpi`; refresh those too when the screen they show changes.

How to take them: use the test emulator (never the owner's phone), signed in to a throwaway account on a local server, 1080×2400, saved as JPEG about 540 px wide (quality ~84). Only replace pictures of parts that already existed.
