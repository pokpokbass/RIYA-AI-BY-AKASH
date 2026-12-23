# RIYA (native)

Voice assistant for Android, powered by SHERY X. Talks live with Gemini (natural voice, many
voices to choose from) and can open apps, call, WhatsApp, set alarms/timers, torch, volume.

## Build
- GitHub: push this folder, run the **Build RIYA APK** workflow, download the `leo-apk` artifact.
- Android Studio: open this folder, Build > Build APK(s). (Studio creates the Gradle wrapper itself.)

## Use
1. Open RIYA, tap the gear, paste your Gemini API key, pick a voice, Save.
2. Tap the mic. Allow the permissions. Talk.
3. Tap the orb to interrupt RIYA while she talks.

## Stable updates
Add the two GitHub secrets `SIGMA_KEYSTORE_BASE64` and `SIGMA_KEYSTORE_PASSWORD`
(see your signing secrets note) so every build is signed with the same key.

## Version 2 (background)
- **Background:** the conversation now runs in a foreground service (notification "RIYA"), so it keeps
  going with the screen off. Tap the notification button to stop.
- **Setup screen** on first launch: permissions, "display over other apps" (needed to open apps from
  the background), battery exemption, accessibility (for "play X on YouTube").
- **Backup:** Settings > passphrase > "Backup banayein". Keys are locked with the passphrase.

## Version 3 (modes, chat, creative tools)
- **Home / Chat / History / Settings** with a mic button in the middle.
- **Chat** (typed): Groq (several keys take turns when one is rate-limited), falls back to Gemini.
  It can use the phone tools too ("YouTube kholo", "Papa ko call karo").
- **Personality modes:** Normal, Friendly, Professional, Funny, Nautanki, Companion, Romantic, Teacher,
  Developer. **Reply style:** Short / Balanced / Detailed. Applies to voice and chat.
- **Voice settings:** assistant name, voice (30), speed (0.8-2.0x), volume, listen when the app opens.
- **Write:** notes, emails, code, stories, posts, replies.
- **Website:** describe a site, preview it in the app, save the HTML.
- **Image:** sketch, realistic, anime, 3D, watercolor, logo (uses your Gemini key).

## Version 4 (professional design, app selection, screen control)
- **New design:** one calm palette (deep navy, blue accent), consistent buttons, icons instead of emoji,
  full-screen Settings with clear sections.
- **First-run setup:** 1) API keys, 2) permissions, 3) choose which installed apps RIYA may open
  (with icons, search, select all). Chosen apps open instantly, even without internet.
- **Voice gender:** with a female voice she speaks as a woman, with a male voice as a man (Hindi/Urdu grammar).
  After finishing a task she confirms in one sentence and stops (no "I can't do that").
- **Screen control (Accessibility):** read what is on the screen, tap a button by its text, type,
  scroll, Back/Home/Recents/lock. Works from voice and from typed chat.
- **Offline commands (typed):** open app, read screen, back, home, scroll, torch, lock, time.

## Version 5 (themes, globes, edge light, modes, two editions)
- **21 themes** (7 calm ones also in the Play Store edition), each with its own listening / thinking / speaking colour.
  Bold themes (Dark Red, Hacker Green, Matrix, Cyber Neon...) have animated backgrounds. Settings > Look.
- **8 globes:** Classic, Earth (tilted axis + orbiting moon), Galaxy, Neural Mesh, Plasma, Ringed Planet, Atom, Voice Rings.
  Green = listening, amber = thinking, blue = speaking (per theme).
- **Glowing screen edge** in the app and over other apps while RIYA runs in the background
  (needs "Display over other apps"). Settings > Look.
- **20 personality modes** including Girlfriend, Best Friend, Motivator, Shayar, Storyteller, Fitness Coach,
  Study Coach, English Tutor, Business Advisor, Comedian, Calm Guide.
- **Two editions from one code base:** `full` (website/APK: everything) and `lite` (Play Store style: no
  calm themes only). The workflow builds both; Lite installs next to Full (`.lite`).

## Version 6 (secretary: WhatsApp and calls) - full edition only
- **WhatsApp auto-reply:** reads WhatsApp message notifications and answers through the notification's own
  Reply button. Only for the contacts you tick; group chats are never answered; one reply per person per
  cooldown (5-120 min). She always says she is your assistant. "AI reply" writes an answer to the message in the
  same language; "Fixed message" always sends the same short note. Needs *Notification access*.
- **Calls:** "Reject + SMS" declines the call and sends an SMS. "Answer" (experimental) picks up, turns on the
  speaker and says the message aloud, then hangs up; Android does not let apps speak into a call, so the caller
  hears it through the phone's mic. It works only while a RIYA call is running; otherwise she declines and sends the SMS.
- **Secretary log** shows every message and call she handled, and a notification tells you about each one.
- Lives in `src/full` (listener, receiver, engine, manifest); the Lite edition does not contain any of it.

## Version 7 (security)
- **App lock:** RIYA covers itself until you unlock it with the phone's fingerprint, face or PIN, or with RIYA's own
  face check. No special permission and no accessibility. Works offline. Optional "hide in recent apps / block screenshots".
- **Locked data:** API keys, chats, the secretary log, your face data and intruder pictures are encrypted with a key held
  in the phone's secure hardware.
- **Your face:** eight quick pictures with different poses, kept on the phone as numbers only. Basic check, not as strong
  as the phone's own biometrics (a photo can fool it).
- **Guard mode:** sleeps until the phone is picked up or the screen turns on, then looks through the front camera. If the
  face is not yours it says (offline voice): "You are not <your name>. Please hand the phone to <your name>, otherwise I will
  take your picture and call or message <your name>." After a few seconds it takes a picture, sends an SMS to your other number
  (and can call it) and can tell your own bot through a webhook (POST JSON with an X-Sigma-Secret header).
- **Intruder log** with the pictures (locked) and what was done.
- Built in `src/main`; the Lite edition will be trimmed at the end.

## Version 7.1 (call mode)
- **Call with RIYA:** tap the mic on Home. The call runs in a foreground service ("Call with RIYA", button **Hang up**),
  so it keeps going with the screen off or the app closed. It holds a CPU wake lock and a Wi-Fi lock while the call runs.
- **Auto-reconnect:** if the connection drops, RIYA rejoins the same session by itself (up to 6 tries) using session resumption.
- **Hang up after silence:** Settings > Call mode (Never / 5 / 15 / 30 min; only when neither side has spoken).
- **Save data:** your voice is sent only while you speak (Settings > Call mode).
- **Headset:** with wired, Bluetooth or USB headphones you can interrupt her while she talks.
- **Shortcuts:** long-press the launcher icon for "Start call". Settings > "Start a call when the app opens".
- The old always-listening trigger phrase is gone (it made the app too big).

## Version 7.2
- **Call button with the globe:** during a call the middle button in the bottom bar shows your chosen globe (small, animated) with a red hang-up badge. Tap it to hang up; tap the call icon to start again. The globe style is chosen in Settings > Look.
- **Settings in pages:** Look, Voice, API keys, Assistant, App language, Call mode, Phone control, Secretary, Security, Advanced, Backup. Pages with typed fields have their own Save button; the others save at once.
- **Check keys:** Settings > API keys > "Check keys" tests each key, a chat model, and the live voice connection (Gemini), and says "connected successfully".
- **App language:** Settings > App language. 30 languages; a new language is translated once with your own Groq or Gemini key and kept on the phone. Urdu, Arabic, Persian and Pashto switch the screen to right-to-left. If you add or change screen texts, run `python3 tools/gen_ui_strings.py`.
- **Models:** chat goes to Groq first (default `openai/gpt-oss-120b`) and falls back to Gemini when Groq does not answer. If a model is retired or has no quota, RIYA asks the provider which models the key can use and switches by itself. Pictures still use Gemini (Groq has no image model).
- All screen texts and messages are now English (they were partly Roman Urdu).

## Version 8 (Vision)
- **Vision screen:** Home > Vision. A globe of 1400 dots that follows your hand: open hand = the globe breaks apart, fist = the dots pull back together, pinch = zoom, moving the hand tilts it. Close with the X.
- **Hand tracking is a download, not part of the APK:** the first time you open Vision it offers "Install hand tracking" (about 8 MB, from Google's MediaPipe model storage). Settings > Vision shows Installed / Not installed, with Install and Remove.
- **Control other apps with my hand** (off by default): Settings > Vision. A camera service (notification "Vision control is on", with a Turn off button) turns an up or down swipe of your hand into a scroll in the app you are using. It needs RIYA's Accessibility service, only scrolls and never taps. The camera light shows, it uses battery, and it needs light.
- Full edition only; Lite has stubs and no Vision.

## Version 8.1
- **Floating call button:** during a call, when you leave RIYA, a small turning globe (tinted by what RIYA is doing, with a red hang-up badge) stays over other apps. Drag it, tap it to hang up; after hang-up it stays 20 seconds as a call button. Settings > Call mode > "Floating call button" (needs "Display over other apps"). It is a simple dot globe, not the chosen globe style.
- **Opening apps:** the installed-apps list is read again when a name is not found (8.1.1); names are matched more loosely (spaces, typos, package names). RIYA now starts apps through the Accessibility service when it is on (Android often ignores a plain start from the background) and only says "opened" when an app really came to the front; otherwise it tells you what to allow.
- **Research:** the tool `research` searches the web first (Groq "compound" models, or Gemini with Google Search) and answers with sources. RIYA uses it by herself for serious, technical, critical questions and recent facts.
- **Background jobs:** the tool `run_in_background` (or Settings > Background tasks) runs a job in a foreground service with the screen off; a notification reports the result. Results are kept locked in the app.

## Version 8.2
- **Build without Vision (smaller APK):** hand tracking adds about 16 MB. `gradle assembleFullRelease -Pvision=false` builds the full edition without it (no Vision card, no hand scrolling). The default build includes Vision. The Lite edition never includes it.
- **Lock other apps:** Settings > Security > Lock other apps. Choose any installed apps; when one comes to the front, RIYA's lock (fingerprint, face or PIN, same as locking RIYA) is shown on top of it. It uses the Accessibility service, saves nothing about which apps you use, locks again after the screen goes off, and never locks an app when there is no way to unlock it. A stranger who fails four times is warned out loud and you are alerted (picture, SMS, call, bot) with your Guard settings. Lock the Settings app too, so nobody can switch Accessibility off. Anyone who force-stops RIYA or turns Accessibility off can still get in: it is not as strong as the phone's own app lock.
- **Files on WhatsApp:** tools `find_files`, `share_file` and `confirm_send`. With "All files access" (Settings > Phone control > Files and WhatsApp) RIYA finds a file by name or type, opens WhatsApp's share screen with it, and selects the contact by reading and tapping the screen (Accessibility). By default she asks for your clear yes before pressing Send. WhatsApp updates can change the screen and break this.

## Version 8.2.1 (Vision fixes)
- Hand tracking now says why it fails: the Vision screen shows the reason in red and a status line ("Camera on - 120 pictures - hand seen"); Settings > Vision has **Check hand tracking**, which loads the model and runs one test picture.
- Failures that used to be silent are caught (including a missing native library, which is an Error, not an Exception).
- Stronger R8 keep rules for MediaPipe and protobuf: in release builds, minification could remove classes hand tracking needs.

## Version 8.2.2
- The GitHub workflow now builds three APKs: `RIYA-full-with-vision.apk`, `RIYA-full-no-vision.apk` (about 16 MB smaller: no hand tracking library) and `RIYA-lite.apk`. Their sizes are listed in the run summary. Locally: `gradle assembleFullRelease -Pvision=false`.

## Version 8.2.3
- Removed the check added in 8.2.1 that wrongly called the downloaded model "damaged" (the file is fine). Whether the model works is shown by Settings > Vision > Check hand tracking.

## Version 9 (power features)
- **Activity log** (Home > Activity): live log of transcripts, tool calls and results, connection events, errors, secretary and Guard events. Newest 500 lines, kept in memory only. Filter chips, Clear, Export (system file picker). Keys, typed text and screen text are never put in it.
- **Dashboard** (Home > Dashboard): clock with seconds, date, month calendar with today marked, battery, network and call state.
- **Memory** (Home > Memory): SQLite table `memory(id, time, kind, text)` with the text locked by SecureStore. Say "remember that..." (`remember_fact`), ask (`recall`), or "forget..." (`forget`). A short summary is written after each call and when you start a new chat. The prompt carries the 20 most relevant facts and the recent summaries, so "what did we do last week" is answered from them. Passwords, PINs, codes and card numbers are refused. Memory screen: list, search, add, delete, export.
- **Usage** (Settings > Usage): per day call minutes, chat requests (Groq / Gemini) and pictures, last 7 days, and daily budgets you choose; a warning at 80% and when used up. No provider limits are built in.
- **Groq voice engine** (Settings > Voice > Voice engine: Auto / Gemini Live / Groq): voice detector cuts your sentences, Groq Whisper (`whisper-large-v3-turbo`) writes them down, the chat engine answers with the phone tools, and the answer is spoken with a Gemini speech model if there is a Gemini key, else with the phone's own voice. Auto switches to it when there is no Gemini key or Live failed 3 times in a row. It runs inside the same call service (wake lock, Hang up, silence hang-up).
- **Stop everything** (Settings > Advanced, and a button in the call notification): ends the call, stops Guard, hand control and background jobs, and pauses the secretary for 1 hour (with a Resume button).
- **Quick Settings tile** "Call RIYA": starts a call, or hangs up.
- **Unit tests** (`gradle testFullDebugUnitTest`, also in the GitHub workflow): offline commands, backup encrypt/decrypt, settings JSON, contact matching, the voice gate and the Live setup message. Backup now uses java.util.Base64 and `LiveSetup` was split out, so they run on a normal JVM.

## Version 9.1 (anime character and wallpapers)
- **Character during calls:** your "Eyes" video loops on the Home screen in place of the globe while a call runs, and in a small draggable window over other apps (needs "Display over other apps"; size Small/Medium/Large). Built-in: Eyes and Neon girl. Settings > Character.
- **Add your own:** a video (loops, muted, up to 80 MB) or a picture. Choose, remove, or make a still character with AI (6 girl and 6 boy styles, or your own description).
- **Welcome video:** plays once a day when the app opens (Skip button; can be switched off).
- **Wallpapers:** Settings > Wallpaper. 13 drawn wallpapers (5 animated: Sakura night, Aurora, Starfield, Retro grid, Midnight rain), your own pictures, or AI wallpapers (girls and boys styles), with a darkening setting for readable text.
- The two videos and their thumbnails were re-encoded smaller (about 1.2 MB in total) and live in `res/raw` and `res/drawable-nodpi`. Replace `char_eyes.mp4` / `char_welcome.mp4` to change the built-in characters.
- Characters and AI pictures are made by your Gemini key; nothing is bundled beyond your two videos. A loop shows a tiny pause when the video restarts.

## Version 9.2 (privacy, About, release docs)
- **Settings > Privacy and data:** what RIYA keeps on the phone (with amounts and a Delete button for each part, tap twice), where information can go (Gemini, Groq, model download, your own webhook, the people you set up) with a live "In use / Off" for each, what is never collected, and every permission with its reason and whether it is on now. "Delete everything" also clears all settings and keys and starts RIYA as new.
- **First-run privacy notice** (once, after setup, before the welcome video) with a "Read the details" button.
- **Settings > About:** version, edition, whether hand tracking is included, the developer name, a "Watch the setup video" button, a privacy policy link, and "Copy this information" for testers (build, Android version, phone model; nothing personal).
- Set the developer name, setup video link and privacy policy link in one place: `AppInfo.kt` (`DEVELOPER_NAME`, `SETUP_VIDEO_URL`, `PRIVACY_POLICY_URL`). Empty links hide their buttons.
- `docs/PRIVACY_POLICY.md`, `docs/PLAY_STORE_DATA_SAFETY.md` and `docs/RELEASE_CHECKLIST.md` (A/B testing and going public).

## Version 9.3 (undo and maps)
- **Undo:** tool `undo` takes back the last thing RIYA did, or the one that matches some words (`what=list` lists them): an alarm (cancelled), a timer, the volume (back to what it was), the torch, a fact she saved, an opened map. The last 20 are kept. A call, a sent message or a sent file cannot be taken back, and she says so.
- **Cancel an alarm or timer:** `cancel_alarm` (by time or label), `cancel_timer`, `open_alarms`. Android only lets her *ask* the Clock app (DISMISS/DELETE alarm), so on some Clock apps it may not remove the alarm. Then she opens the alarm list and removes it on the screen (Accessibility).
- **Google Maps:** `maps_navigate` starts turn-by-turn directions from where you are (driving, walking, bicycling, or transit), and `maps_search` shows a place on the map. RIYA does not read your location: Maps does that itself.
- **Smarter:** a short guide in her prompt: undo and cancel when asked, say what cannot be taken back, and when an action fails try another way (through the screen) before giving up.

## Version 9.4 (RIYA AI BY AKASH: new look)
- **New name:** RIYA AI BY AKASH (developer SHERY, owner SHERY). Every visible word, and the class and file names in the code, now say RIYA. Only stored names stay (settings file, database, key alias, notification channel ids, the `X-Sigma-Secret` webhook header, the GitHub secret names) so nothing already saved or set up breaks; old backup files still open.
- **New Home screen** in the style of a modern assistant app: a picture across the top that fades into the background, the title with "BY SHERY", a menu button (contact support) and a settings button, a big call ring ("Tap to Talk"; during a call the animated globe shows inside it), a dotted sound line, an ask box, and feature cards you slide sideways (Chat, Create Image, Write, Website, Vision, Dashboard, Activity, Memory).
- **Your picture:** Settings > Character. Two pictures are built in (Neon girl, Profile girl), you can add your own picture or video, or make one with AI. The Home picture can be switched off (the globe returns). The small window over other apps during a call is separate. The two animated girl videos and the welcome video were removed.
- **5 new professional themes** in front of the list: Violet Pro (new default for new installs), Ocean Pro, Emerald Pro, Rose Pro and Pearl Pro (light). The existing themes are unchanged.
- **Contact support** (menu button on Home, and Settings > About): WhatsApp Channel, WhatsApp chat, Email and Instagram, with drawn brand icons. Set the numbers and links in `AppInfo.kt`.

## Version 9.5 (new logo, new package, more themes)
- **New package / app id: `com.shery.leo`** (Lite: `com.shery.leo.lite`). The code folders and every reference were renamed too. Because the id changed, Android treats this as a **new app**: it installs next to the old one and does not have its data. To bring your settings and keys over, make a Backup in the old app (Settings > Backup) and restore it in this one; old backup files still open. Uninstall the old app afterwards if you like.
- **New logo:** the neon-jacket girl with "RIYA" written over her in a glitch, hacker style (terminal font, cyan and magenta split, scan lines, corner brackets). Adaptive icon (works with round and square launchers; the text stays inside the safe area), a themed single-colour version ("RIYA" and brackets) for Android 13+, and the same logo in Settings > About and Contact support. To change it, replace the files `ic_launcher_background.png`, `ic_launcher_foreground.png`, `ic_launcher_monochrome.png` and `logo_leo.png` in `res/drawable-nodpi` and the `ic_launcher*.png` files in the `res/mipmap-*` folders.
- **10 more professional themes** (15 in all): Midnight Gold, Royal Indigo, Carbon Red, Cyber Mint, Sunset Coral, Aurora Glass, Graphite Pro, Ice Pro (light), Sand Pro (light), Mint Pro (light), after Violet Pro, Ocean Pro, Emerald Pro, Rose Pro and Pearl Pro. The 21 older themes are unchanged and sit under "More themes".
- **New theme picker** (Settings > Look): every theme is a small picture of the app (background, text, button, and the colours of listening, thinking and speaking), two to a row, with a tick on the chosen one.

## Version 9.5.2 (RIYA everywhere)
- Every place that still said SIGMA now says RIYA: the default assistant name (Leo), the file names offered when you save (`leo-backup.json`, `leo-memory.txt`, `leo-activity-log.txt`, `leo-image.png`, `leo-website.html`), the "not a RIYA backup file" message, the spoken filler words, the GitHub artifact name (`leo-apk`), and the class and file names in the code (`LeoService`, `LeoRuntime`, `LeoTheme`, ...). Backups made by the old app still open.
- Names that are only stored (the settings file, the database, the key alias, notification channel ids, the `X-Sigma-Secret` header of the Guard webhook, the GitHub secret names) were left as they were so nothing already saved, set up or signed breaks. Tell me if you want those renamed too (it only matters for a fresh install).
- If you changed the app language before, open Settings > App language and translate again: the saved translations still contain the old name.
