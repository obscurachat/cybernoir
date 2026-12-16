# Cyber Noir

A UI/UX-polished fork of SimpleX Chat (https://github.com/simplex-chat/simplex-chat) —
a private messenger with no user identifiers of any kind: no phone number, no
username, not even a random ID. Cyber Noir keeps SimpleX's protocol, crypto, and
relays unchanged and only restyles the interface and wording.

- Brand: Cyber Noir — "Anonymous Chat"
- Platform: Android (GrapheneOS / Pixel, arm64-v8a)
- Relays: SimpleX public relays (no self-hosted server — avoids a single metadata point)
- License: AGPLv3 (inherited from SimpleX; this fork stays public)
- Owner: github.com/obscurachat/cybernoir

## Design

- UI-only changes. The Haskell core, protocol, and security defaults stay stock.
- Default theme: Mono (greyscale, stealth). Options: Cyan, Amber, Violet.
- App icon: greyscale spy-shield mark.
- Settings reorganised into clean grouped lists; SimpleX's security tools surfaced
  in plain language: Lock and PIN, Decoy passcode, Self-destruct, Disappearing
  messages, Wipe all data, and so on.
- Adding contacts: "Share my link" is the primary action, sent via any app; QR is
  the in-person fallback. No usernames — they would require a central identity
  directory and break the no-identifier model.
- Safe defaults for recipients: app lock on, incognito on, lock-screen content
  hidden, link previews off.

## Why UI-only

A thin, cosmetic diff means SimpleX upstream security fixes rebase in cleanly and
cheaply. A messenger that lags upstream on security is worse than stock, so the
fork is deliberately kept shallow.

## Build and release

- CI workflow: .github/workflows/cybernoir-release.yml
- Trigger: push a tag cn-v* for example cn-v1.0.0
- Builds the SimpleX foss release APK (arm64-v8a), reusing SimpleX's own
  scripts/ci/android/build-core.sh and install-core.sh for the Haskell core,
  cached after the first run, then signs it with the project keystore and
  publishes a GitHub Release.
- Signing secrets (repo Actions secrets): CN_KEYSTORE_B64, CN_KEYSTORE_PASS,
  CN_KEY_PASS, CN_KEY_ALIAS. The keystore itself is never committed.

## Install and update on the phone

Sideloaded via Obtainium (https://github.com/ImranR98/Obtainium) pointed at this
repo's Releases page. No Google Play, no Google account. Every release is signed
with the same key, so updates apply in place.

## Staying current with SimpleX

- UPSTREAM_BASELINE records the SimpleX version this fork is built on.
- A weekly scheduled task checks SimpleX releases and notifies when a newer stable
  version is out.
- To update: fetch upstream, rebase the Cyber Noir changes onto the new release
  tag, bump UPSTREAM_BASELINE, push a new cn-v* tag to rebuild.

## Attribution

Built on SimpleX Chat, Copyright SimpleX Chat Ltd, AGPLv3. Cyber Noir is an
independent fork and is not affiliated with or endorsed by SimpleX Chat.
