# Disguise feature plan (Cyber Noir)

Goal: the app can look like an ordinary utility (icon, name, and the lock screen).
Entering the secret code in the disguise screen opens the real app. A wrong code just behaves like the utility.

## What the code already gives us (checked 2026-12-18)
- `MainActivity` plus `activity-alias` entries (`MainActivity_default`, `MainActivity_dark_blue`) already exist in `android/src/main/AndroidManifest.xml`. Icon switching by alias is already the pattern; we add more aliases.
- App Lock lives in `common/.../views/localauth/` (`LocalAuthView.kt`, `PasscodeView.kt`, `SetAppPasscodeView.kt`). `LocalAuthView` compares the typed string with `authRequest.password`, and a self-destruct code path already exists (`ksSelfDestructPassword`). The disguise screen can reuse the same `submit` flow, so no new crypto is needed.
- `LAMode` is `SYSTEM` (device biometrics) or `PASSCODE`. Disguise requires `PASSCODE` (biometric prompt would give the app away).
- Screen Guard (FLAG_SECURE) already blanks the recent-apps thumbnail.

## Design
1. `DisguiseScreen` interface: takes `onSubmit(code: String)` and draws a lookalike UI. Adding a new disguise = one new composable plus one alias and icon.
2. Presets v1: Calculator (digits then `=`), Timer/Clock (digits on the keypad then Start), Notes (code as the last word of a note then a Done action).
3. Passcode while a disguise is on must be digits only (calculator constraint). Validate in `SetAppPasscodeView`.
4. Decoy code: second code opens the decoy profile (reuses self-destruct/decoy plumbing, no wipe unless the user chose it).
5. Brute-force guard: growing delay after repeated wrong submits.
6. Custom disguise: user uploads an image and types a name; create a pinned shortcut (ShortcutManager.requestPinShortcut) with that icon/label and disable the real launcher alias. Needs a neutral cover screen for that case (default: calculator).
7. Notifications: generic title, no message text, while a disguise is active.

## Known limits (tell users honestly)
- Settings > Apps and the app switcher label can still show the real name.
- Hides from a casual look, not from forensic inspection.

## Files to touch
- `android/src/main/AndroidManifest.xml` (aliases), `res/mipmap-*` (icons per preset)
- `common/.../views/localauth/` (new `DisguiseScreens.kt`, hook in `LocalAuthView`)
- `common/.../views/usersettings/PrivacySettings.kt` (new Disguise section next to App Lock / Screen Guard)
- Android-only code for alias switching and pinned shortcut (`android/src/main/java/...`)

## Timer disguise details (from Benjamin, 2026-12-18)
- Mimic the system Clock app: tab row (Alarm, Clock, Timer, Stopwatch), Timer tab with number keypad (digits fill HH:MM:SS from the right) and a Start button.
- Secret code = the digits typed, unlock on Start. Real clock apps accept max 6 digits, so Timer-disguise codes are 6 digits max (calculator allows longer).
- Wrong code starts a real countdown, as the clock would. Clock and Stopwatch tabs really work so nothing looks dead.

## Inactivity self-destruct (decided 2026-12-18)
- ON by default, 14 days. User-adjustable in Settings next to App Lock (7 / 14 / 30 days / Off).
- "Inactive" = no successful unlock or app open for N days (store lastUnlockMs on every successful unlock/open).
- Checked on app start AND by a periodic background worker (extend MessagesFetcherWorker or add a WorkManager job), so a phone left sitting still wipes.
- Wipe = the same routine the panic code already uses (real data destroyed), then app starts clean.
- No warning notification (decided: none needed, silent wipe).
- Clock/disguise unlock counts as an unlock. Wrong codes do not reset the clock.
- Known limit: a phone that is switched off cannot wipe; it wipes at next start. Clock source = wall clock, so check for backwards clock changes.
- Onboarding must state the 14-day default clearly (the only notice the user gets).

## Status (cn-v1.31.0, implemented)
- Clock disguise: working Clock UI replaces the passcode screen at the unlock gate; the app code is typed on the Timer tab and Start unlocks. Wrong codes just start a normal countdown (no error). Launcher alias `MainActivity_clock` (label "Clock", own-drawn icon) switches with the toggle in Settings > App Lock.
- Inactivity self-destruct: ON by default, 14 days (7/14/30/Off), silent wipe of chat database, passcodes and prefs; checked on app open and by a 6-hourly background worker (`InactivityWorker`).
- Wrong-code lockout: after 5 wrong codes, delays of 30 s doubling up to 15 min; the panic code is never delayed; silent in disguise mode.
- Panic code stays one-shot (not re-armed after use).

## cn-v1.32.0
- Settings > Network & servers: "Start Tor (Cyber Noir Veil)". Starts Veil via its `RemoteControlActivity` (startActivityForResult; Veil checks our package name and pinned signing certificate), then offers the SOCKS proxy toggle (127.0.0.1:9050).
