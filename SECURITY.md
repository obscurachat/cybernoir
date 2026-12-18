# Cyber Noir — Verifying your build

Every Cyber Noir release is signed with a single private key that only the
project owner holds. Because the app is distributed outside any app store
(GitHub Releases / Obtainium), you should confirm a downloaded APK is signed
with that exact key before trusting it — a genuine Cyber Noir build will always
match the fingerprint below.

## Signing certificate fingerprint

```
SHA-256: 5B:F9:79:8E:E5:20:4D:5A:31:24:07:C4:5D:E4:9E:04:34:5B:49:4D:5A:73:AC:A8:92:77:E6:6B:73:E4:C4:99
```

Key alias: `CYBERNOI`.

## How to verify a downloaded APK

Using Android's `apksigner` (from the Android SDK build-tools):

```
apksigner verify --print-certs cybernoir-cn-vX.Y.Z-arm64-v8a.apk
```

Look for the line `Signer #1 certificate SHA-256 digest:` and confirm it equals
the fingerprint above (lower-case, no colons — compare the hex). If it does not
match, do not install the APK.

Or with `keytool`:

```
keytool -printcert -jarfile cybernoir-cn-vX.Y.Z-arm64-v8a.apk
```

Obtainium pins the signer automatically after the first install, so once you've
installed a verified build, Obtainium will reject any future update that isn't
signed with the same key.

## Reporting

This is a UI/UX fork of SimpleX Chat (see `NOTICE.md`); the messaging protocol
and cryptography are upstream SimpleX's. Report issues with the fork's own code
via the repository. Protocol/crypto concerns belong upstream with SimpleX Chat.
