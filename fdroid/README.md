# Obscura — self-hosted app repository

**Obscura** is a private F-Droid-format repository that serves signed release
builds of **Cyber Noir** (and any future apps). It exists so people can install
and auto-update without any app store — and so the distribution channel need not
be tied to your identity.

An F-Droid repo is just **static files** (`repo/index-v2.json` + the APKs). You
generate them here, then copy the `repo/` folder to whatever host you choose.

## Build the repo

```
export FDROID_KEYSTORE=/path/to/cybernoir.jks
export FDROID_KEY_ALIAS=CYBERNOI
export FDROID_KEYSTORE_PASS=********
export FDROID_KEY_PASS=********
./make-repo.sh ~/Downloads/cybernoir-cn-v1.26.0-arm64-v8a.apk
```

Reusing your existing Cyber Noir keystore as the index key keeps it to one key.
Add more APKs to the same command (or re-run it per release) to publish updates.

## Host it — without linking it to you

Pick one. The repo files are identical either way; only *where you host and how
you pay* decides how anonymous it is.

- **Tor onion service (most anonymous).** Serve `repo/` from a hidden service.
  No domain, no WHOIS, server IP stays hidden. Users add
  `http://<onion>.onion/fdroid/repo`. Needs Tor; slower. Best fit for a
  privacy-app audience.
- **Privacy domain + anonymous VPS.** Register the domain through a service that
  holds it on your behalf (e.g. Njalla) and host on a VPS paid with Monero at a
  privacy-friendly provider. Keep it on **separate infrastructure from
  solgroup.uk and the trading VPS**.

### The one rule: no reuse

The channel links to you only through reuse. Use a **fresh email**, **anonymous
payment**, access it **over Tor/VPN**, and **never co-host** it with anything of
yours. The signing cert is already identity-neutral (`O=obscura` / `obscurachat`,
no name/email; only a country hint). The GitHub source can stay under a
pseudonymous account, as AGPL only requires the source to be available.

## Add the repo on a phone

- **Obtainium:** add an "F-Droid repo" source with `<host>/fdroid/repo`, pick
  Cyber Noir, and it auto-updates on each new signed release.
- **F-Droid:** Settings → Repositories → add `<host>/fdroid/repo`.

## Files here

- `config.yml` — repo metadata (name **Obscura**) and env-based signing config.
- `metadata/chat.cybernoir.app.yml` — the Cyber Noir app listing.
- `make-repo.sh` — one command to stage APKs and generate the signed index.
- `obscura-repo-icon.png` — repo icon.
- `repo/` — generated output (git-ignored; this is what you deploy).
