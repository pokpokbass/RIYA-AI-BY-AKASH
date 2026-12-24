# From testing to a public release

## 1. Before testers

- [ ] Fill `AppInfo.kt`: developer name, `SETUP_VIDEO_URL`, `PRIVACY_POLICY_URL`.
- [ ] Fill the date and contact in `docs/PRIVACY_POLICY.md`, then host it on a web page.
- [ ] Build from GitHub (the workflow runs the unit tests and makes three APKs) and install on at least two different phones.
- [ ] Go through every screen once: Home, Chat, Settings (all pages), a call, a hang-up, the tile, the floating button.
- [ ] Check Settings > Privacy and data: every number and every "In use" is right for your setup.

## 2. A/B testing

RIYA collects no analytics, so the comparison is done with people, not with tracking code. Settings > About > "Copy this information" gives a tester a short text (build, Android version, phone model) to send with feedback.

Suggested A/B tests (give each group a different APK):

| Test | A | B | Compare |
|---|---|---|---|
| Size | `RIYA-full-with-vision.apk` (about 40 MB) | `RIYA-full-no-vision.apk` (smaller) | Do testers use Vision? Is the size a reason not to install? |
| Voice | Voice engine: Gemini Live | Voice engine: Groq | Reply speed, quality, how often it fails |
| Look | Anime character on | Globe only | Which one testers prefer |

How: 5 to 10 people per group, one week. Ask the same questions of each group: Did it install? Did it crash? Battery? What did you use? What annoyed you? Use a simple form (Google Forms) and ask them to paste the "Copy this information" text.

Decide with numbers you collect by hand (crashes per person, scores out of 5), then keep the winner as the default.

## 3. Going public

1. Fix every problem the testers found; build again; test again.
2. **Website / GitHub release (Full edition):** upload the APK and write what it needs (Accessibility, notification access) in plain words. Keep the privacy policy next to it.
3. **Google Play (Lite edition, after Version 11):** use Internal testing, then Closed testing with 12 or more testers (check Google's current requirement for new developer accounts), then Production with a staged rollout (for example 10%, then 50%, then 100%). Fill the Data safety form using `docs/PLAY_STORE_DATA_SAFETY.md`.
4. Watch the first days: read reviews, answer them, fix quickly.

## 4. Keep in mind

- Never put API keys in the app or in the repository.
- Keep the keystore file and its passwords safe; without them you cannot update the app on Play.
- Every release: raise `versionCode`.
