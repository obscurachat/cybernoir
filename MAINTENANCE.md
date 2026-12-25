# Cyber Noir — Maintenance & Update Playbook

How to pull a new SimpleX Chat upstream release into Cyber Noir. Keep this
file current whenever the customization surface changes.

---

## 1. How this fork is built (read first)

- **Branch:** `cybernoir` on `github.com/obscurachat/cybernoir`.
- **Upstream baseline:** commit tagged in the log as `track: SimpleX upstream
  baseline vX.Y.Z` (currently **v7.1.10**). All customization sits on top of it.
- **This fork changes the Kotlin/Compose UI only.** The messaging protocol,
  crypto, and native core are upstream's and are never modified.
- **Vendored core:** the Haskell core is committed in-tree as
  `apps/multiplatform/common/src/commonMain/cpp/android/libs/arm64-v8a/libsimplex.so`
  (~77 MB, arm64). Because it's vendored, **no Haskell/Nix build runs** — every
  build is pure Gradle (~10–15 min).
- **CI:** `.github/workflows/cybernoir-release.yml` triggers on a **tag push
  matching `cn-v*`**. It builds `:android:assembleFossRelease` (arm64), signs
  with your keystore (GitHub secrets `CN_KEYSTORE_B64`, `CN_KEYSTORE_PASS`,
  `CN_KEY_PASS`, `CN_KEY_ALIAS`), and publishes a GitHub Release whose asset
  Obtainium pulls to the phone. Pushing to the branch does **not** build;
  only a `cn-v*` tag does.

## 2. When to update

You do **not** need to track every upstream release. Update when:

- Upstream ships a **security fix** (do this promptly), or
- There's an upstream **feature or fix you want**.

Otherwise it's fine to stay on the current baseline — the app is complete and
secure as-is.

## 3. Update procedure

Estimated time: **~1–2 h for a normal release** (bugfixes + minor UI); up to
**half a day** if upstream heavily refactored one of the high-conflict files in
section 5.

### 3.1 Prep
```
cd /Users/macbook/cn
git fetch origin
git checkout cybernoir && git pull
git checkout -b update/vX.Y.Z          # new working branch, X.Y.Z = target upstream
```

### 3.2 Bring in the new upstream code
Add the upstream remote once, then merge the target tag:
```
git remote add upstream https://github.com/simplex-chat/simplex-chat.git 2>/dev/null || true
git fetch upstream --tags
git merge vX.Y.Z                       # the upstream release tag
```
Git auto-merges everything except files where upstream touched the **same lines**
you customized. Conflicts will be confined to the files in section 5 — resolve
them there, keeping BOTH your Cyber Noir changes and upstream's new logic.

### 3.3 Swap the vendored core
The vendored `libsimplex.so` must match the new upstream version. Pull it from
upstream's official arm64 APK (don't rebuild Haskell):
```
# 1. Download the official SimpleX arm64 APK for vX.Y.Z from
#    https://github.com/simplex-chat/simplex-chat/releases  (e.g. simplex-armv8a.apk)
# 2. Extract the arm64 core and drop it in:
unzip -o /path/to/simplex-armv8a.apk 'lib/arm64-v8a/libsimplex.so' -d /tmp/sx_core
cp /tmp/sx_core/lib/arm64-v8a/libsimplex.so \
   apps/multiplatform/common/src/commonMain/cpp/android/libs/arm64-v8a/libsimplex.so
# 3. Sanity-check it's an arm64 shared object:
file apps/multiplatform/common/src/commonMain/cpp/android/libs/arm64-v8a/libsimplex.so
```
Then update the baseline marker commit message/version note so this file and the
log stay honest about which upstream version is vendored.

### 3.4 Build, verify, release
```
git commit -am "Update to SimpleX upstream vX.Y.Z"
git checkout cybernoir && git merge --no-ff update/vX.Y.Z
git push origin cybernoir
git tag cn-vA.B.C && git push origin cn-vA.B.C      # A.B.C = next Cyber Noir version
```
CI builds + signs + publishes the release (~10–15 min). Then verify the asset:
```
# APK must be installable (NOT testOnly) and signed with your key:
unzip -p <apk> AndroidManifest.xml | strings | grep -i testonly   # expect: no output
unzip -l <apk> | grep -iE 'META-INF/CYBERNOI\.(SF|RSA)'            # expect: both present
```
Install over the previous build via Obtainium / sideload and smoke-test
(section 6). Only advance the "known-good" build once it installs and runs.

### 3.5 If it fails
A red build never replaces your installed good build. Read the Actions log for
the Kotlin compile error, fix it in the conflicted file, bump to `cn-vA.B.C+1`,
and re-push the tag.

## 4. Rollback

Every release is an immutable tag + GitHub Release. To roll back, just install
the previous release's APK from GitHub Releases / Obtainium. Nothing on-device
migrates irreversibly on a UI-only update.

## 5. Customized-file manifest (where conflicts will land)

Diff of record: `git diff f18d1c5..HEAD` (baseline → current). When merging,
these are the only files that can conflict. Grouped by reconciliation effort.

### High-conflict Kotlin (review every one of these on a merge)
| File | What Cyber Noir changed |
| --- | --- |
| `common/.../App.kt` | **Heaviest.** Bottom-tab shell (`CyberNoirTabShell`, `CyberNoirBottomBar`, tabs Messages/Contacts/Calls/Settings), forced PIN+panic lock overlay, privacy-max defaults, and the panic-code decoy (mock contacts/conversations). |
| `common/.../views/localauth/LocalAuthView.kt` | Panic/self-destruct path: after wiping real data, seeds + activates the decoy and forces the lock. |
| `common/.../ui/theme/Theme.kt` | Command-center BLACK + light palettes; `LocalInTabShell` composition local. |
| `common/.../ui/theme/Color.kt` | Palette color values. |
| `common/.../views/chatlist/ChatListView.kt` | Tab-aware one-hand gating, "CYBER NOIR" wordmark, security strip, disabled upstream "Support SimpleX" pitch. |
| `common/.../views/usersettings/SettingsView.kt` | SECURITY section (TOR toggle, SCREEN GUARD/FLAG_SECURE toggle), APPEARANCE (dark/light), `cyberNoirToggleTor`. |
| `common/.../CyberNoirSetup.kt`, `CyberNoirAvatars.kt` | Our setup: Welcome, Name, PIN + panic PIN, Picture + conditions. Replaces upstream onboarding on Android (hooked in `App.kt`). |
| `common/.../CyberNoirAccounts.kt` | "Switch account" pop-up and the empty Contacts page with three ways to add someone. |
| `common/.../CyberNoirQuickSettings.kt` | Our groups on the Settings page (profile card, security, privacy). |
| `common/.../views/onboarding/ChooseServerOperators.kt` | `acceptConditionsAndFinish` for the last setup step. |
| `common/.../model/SimpleXAPI.kt` | Cyber Noir prefs: `cyberNoirDefaultsApplied`, `cyberNoirLockForced`, `cyberNoirDecoyActive`, `cyberNoirDecoySeed`. |
| `common/.../views/chat/ChatView.kt` | `topPaddingToContent` fix (search bar clipping under the tab header). |
| `common/.../views/chat/item/ChatItemView.kt` | Sharp message bubbles (`msgRectMaxRadius`). |
| `common/.../views/chatlist/ChatPreviewView.kt` | Mono timestamps. |
| `common/.../views/helpers/Section.kt` | Uppercase, tracked, mono settings section headers. |
| `common/.../views/onboarding/WhatsNewView.kt` | Upstream "what's new" changes neutralized. |
| `android/.../MainActivity.kt` | Live FLAG_SECURE observer driving the SCREEN GUARD toggle. |

### Resources (rarely conflict; re-apply if upstream renames keys)
| File | What changed |
| --- | --- |
| `common/.../moko-resources/base/strings.xml` | "SimpleX Lock" → "App Lock", install/share rebrand. **Kept** network/server/attribution "SimpleX" strings on purpose (accuracy + AGPL). |
| `android/.../res/values/icon_background.xml` | Adaptive icon background `#1A1D21`. |
| `android/.../res/mipmap-*/icon*.png` | Launcher icon (shield) — legacy + adaptive foreground, all densities. |
| `android/.../res/drawable-*/ntf_icon.png`, `ntf_service_icon.png` | Notification status-bar icon (shield silhouette). |
| Brand images: `android/.../drawable/logo*.png`, `common/.../moko-resources/images/{logo*,vertical_logo*,ic_simplex_*,icon_foreground_common*}`, `android/.../icon-playstore.png` | Cyber Noir branding. |

### Build / CI (only revisit if upstream changes the Gradle/version scheme)
| File | What changed |
| --- | --- |
| `android/build.gradle.kts` | App name placeholder + signing wiring. |
| `.github/workflows/cybernoir-release.yml` | The whole release pipeline (vendored-core check, assemble, sign, publish). Cyber Noir-specific — keep as-is through merges. |

## 6. Smoke test after every update

- First-run: PIN + panic code setup appears and is mandatory.
- Entering the **panic code** destroys real data and shows the mock decoy.
- Four tabs render; Messages isn't clipped at the top.
- Settings: TOR toggle, SCREEN GUARD toggle (screenshots blocked, hidden in
  recents), dark/light toggle all work.
- Launcher + notification icons are the shield; app name is "Cyber Noir".
- Send/receive a message to confirm the swapped core works.

## Privacy settings on the VPS (2026-12-18)
- nginx: `access_log off` for `/obscura` and `/obscura/` in `/etc/nginx/snippets/obscura.conf` (backup `/root/obscura.conf.bak-nolog`). Covers the access log and visitors.log. Cloudflare and GitHub still see visitor IPs on their side. Older lines rotate out after 14 days.
- Ember (CyberNoir Support): every contact has disappearing messages = 1 hour (`/set disappear @name yes 1h`). The bot sets it automatically on `contactConnected` (backup `bot_ember.py.bak-1h`). Bot log no longer records message or reply text, only metadata.
- Not covered: old journald lines from before the change, rotated until normal journald retention.

## Camouflage and Veil hooks (v1.31.0 / v1.32.0)
- Prefs: cyberNoirDisguise, cyberNoirInactivityDays (14), cyberNoirLastActiveMs, cyberNoirFailCount, cyberNoirLockoutUntilMs. Files: CyberNoirInactivity.kt, ClockDisguise.kt, LocalAuthView.kt, InactivityWorker.kt, manifest alias MainActivity_clock.
- Upstream merges: re-check LocalAuthView.kt and AppLock.kt (we changed the unlock flow) and SimplexApp.kt (platform overrides).
- Veil handoff: SimplexApp.androidStartVeil launches `chat.cybernoir.veil/org.torproject.android.ui.RemoteControlActivity`. Veil pins THIS app's signing cert SHA-256 (5bf9798e...c499). If the Cyber Noir signing key ever changes, update CYBER_NOIR_CERT_SHA256 in the Veil repo too.

## Update log 2026-12-20/21 (cn-v1.33.1 to cn-v1.36.4, Veil v0.4.4 to v0.5.2)

- **Version numbers:** since cn-v1.35.0 the CI sets `versionName` from the tag (cn-v1.35.1 -> 1.35.1) and `versionCode` = 500000 + major*10000 + minor*100 + patch. Reason: Obtainium compared the tag with upstream's 7.1.9 and always showed "update". In Obtainium set "Version string extraction RegEx" to `\d+\.\d+\.\d+`.
- **Clock disguise:** icon is white background, black clock (res/drawable/ic_clock_disguise_*.xml). Alerts are suppressed while the disguise is locked (AlertManager.showAlert guard).
- **Tor / Veil handoff:** `CyberNoirInactivity.kt` has `CyberNoirVeilAutoStart()` (polls every 4 s; proxy string is ":9050" by default, see `isLocalTorProxy`) and `cyberNoirVeilKickAndReport()` (called from the Tor switch in SettingsView.kt). It shows a pop-up with the result code if Veil does not start Tor. Codes: 0 ok, 1 too old, 2 refused, 3 blocked, -1 no answer.
- **Why Veil 0.5.2:** on Android 14+ OrbotService cannot be started in the background without VPN/exact-alarm permission (`canStartForegroundServices()`), so the remote start silently did nothing (code 0, port 9050 closed). Veil's RemoteControlActivity now opens OrbotActivity with extra `veil_auto_connect`, ConnectFragment flips the Connect switch and calls `moveTaskToBack` once connected.
- **Download hosting:** page and APKs at solgroup.uk/obscura and the onion mirror (nginx server on 127.0.0.1:8088, Tor hidden service `/var/lib/tor/hidden_obscura`, access_log off). Terms at /obscura/terms.html. Plan: switch clearnet to a pointer page (onion-only) at the end; config in /etc/nginx/snippets/obscura.conf (backup /root/obscura.conf.bak-*).
- **Known limits:** GitHub Releases stay public (GitHub sees downloaders); Cloudflare fronts solgroup.uk (not the onion).

## Ember chat purge (2026-12-21)
- `ember_chat.db` (VPS /root/ember-bot) stored support chats in plain text and the 1 h disappearing timer only covered newer messages. All old items were deleted and `/root/ember-bot/purge_old.sh` now runs every 10 min (`/etc/cron.d/ember-purge`): removes chat_items, chat_item_messages/versions, messages and msg_deliveries older than 60 min (secure_delete on).
- The database file itself is still unencrypted; chats exist for up to ~70 min. Ember should never be sent secrets.

## Update log 2026-12-21: upstream v7.1.10
- Upstream 7.1.9 -> 7.1.10 changed only the Haskell core (message batching, group delivery) plus version numbers; no Kotlin UI files, so no merge conflicts.
- CI now downloads the official `simplex-aarch64.apk` for the version in `UPSTREAM_BASELINE` and extracts `libsimplex.so` before building (the vendored file is overwritten). To update SimpleX: edit `UPSTREAM_BASELINE`, check `git diff vOLD vNEW -- apps/multiplatform` for Kotlin changes, tag a new cn-v release.
- Shipped as cn-v1.39.0 (first build on the official core download; 1.38.4 is the last known-good build on the vendored 7.1.9 core).

## Update log 2026-12-21 (evening): Ember over Tor
- The Ember support bot (`ember-simplex` on the VPS) now starts its SimpleX client with `-x` (SOCKS5 via the VPS Tor on 127.0.0.1:9050; `/root/ember-bot/bot_ember.py`, backup `bot_ember.py.bak-pretor`). Relays see a Tor exit, not the VPS IP. Verified: simplex-chat has only a local websocket and connections to 127.0.0.1:9050.
- Note: the bot sends support message text to the Groq API from the VPS (third party). Users should not send secrets to support.

## 1.40.2 (25 December 2026; 1.40.1 was not published in Obscura)
- **No more automatic jump to Veil.** Until 1.40.0, `CyberNoirVeilAutoStart()` opened Veil every 30 seconds while Tor was on and port 9050 was closed. On a phone where Veil was not set up yet this went on forever. Now `cyberNoirAskTor()` asks once per app launch (Open Veil / Turn Tor off / Later) and Veil only opens after a tap. Messages still wait while Tor is on but not connected; nothing silently falls back to a direct connection. This replaces the "Tor / Veil handoff" text above.
- The label at the bottom says TOR NOT CONNECTED instead of TOR STARTING.
- **Delete an account:** bin icon in the Switch account pop-up (`cyberNoirDeleteAccount` in UserProfilesView.kt): PIN, one question, then SimpleX's own delete including the queues on the servers.
- **Dark/light switch works at once:** card and background colours are read through `themeNow()` (Theme.kt), which makes Compose draw them again when the theme changes.
