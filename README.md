# kiwi-app

The Android app of the Kiwi Network: what the control page and the kiwi-server desktop app do,
from a phone. It is a front end for the network's control node.

It joins a fleet with an invite's QR code or link and logs in. Then, from the control node's
JSON API (kiwi-server 2.213.0 and newer for most of it):

- **Home**: how the network is, what needs a look, emergencies with "I have it"; it follows the
  control node's changes while it is on the screen.
- **A machine**: its state, problems, containers and Kiwi's units, services and logins; Apply,
  Preview, Check, Restart, Unlock it, Wake it, a container restarted, stopped, started or its
  log, its data saved now or brought back; its settings, saved and applied.
- **More**: settings for every machine, who may reach what, linked networks, module sources,
  accounts (Jabber's too), people's computers, devices on the VPN with their QR codes, an
  invite for another computer that manages, Activity, Update everything, the phone's VPN and
  its locks.

Every action runs as a job on the control node; its log is followed in the app.

It has a second part, for the people who use a network without running it: type a name of the
network, and the app shows its services, whether they work, its game servers and the way to an
account (kiwi-server 2.193.0 and newer). A service opens inside the app, which checks its
certificate against the network's CA, so the CA need not be installed on the phone.

It carries the phone's VPN itself: WireGuard, with every master of the network on one
interface. A phone that joined the fleet asks the control node for its place; any other scans
the device's QR code from the control page. No other VPN app is needed.

The phone's key rests wrapped by the Android Keystore. The owner chooses what opens it, under
More: a password, fingerprint or face alone, the phone's screen lock, or several of them. The
app locks again after five minutes out of sight.

> [!NOTE]
> Made with the help of AI (Anthropic's Claude, GitHub Copilot) and tested before every release.
> Mistakes can still happen: please [tell us](https://github.com/derlocke-ng/kiwi-app/issues).

## Install

With [Obtainium](https://github.com/ImranR98/Obtainium): add
`https://github.com/derlocke-ng/kiwi-app` as an app. It installs the newest release and keeps
it up to date.

By hand, the newest release, signed with the release key:
<https://github.com/derlocke-ng/kiwi-app/releases/latest/download/kiwi-app.apk>

## Build

    container/gradlew assembleDebug lint test

That is `./gradlew` in a podman container with JDK 21 and the Android SDK (platform 37); the
first run builds the image, which accepts the Android SDK licence. With both installed on the
host, `./gradlew` does the same. `:core` holds what needs no Android and is tested alone:

    KIWI_BUILD_TARGET=jdk container/gradlew :core:test

Pictures of the screens with a made-up fleet, without a phone, into `app/build/pictures`:

    container/gradlew :app:testDebugUnitTest -Ppictures

## Releases

Every push to main is a release (`.github/workflows/release.yml`): `v0.1.<build>`, where the
build is the number of commits. The app's `versionName` is the tag without the `v`, its
`versionCode` the build, so each release installs over the one before. The first two parts are
`kiwi.version` in `gradle.properties`.

`container/gradlew` hands the same build number in, so a build of your own has the version of
the commit it is made from.

The workflow needs the release key in the repository's secrets, once:

    keytool -genkeypair -keystore release.jks -alias kiwi -keyalg RSA -keysize 4096 -validity 20000
    base64 -w0 release.jks | gh secret set KIWI_KEYSTORE
    gh secret set KIWI_KEYSTORE_PASSWORD
    gh secret set KIWI_KEY_PASSWORD
    gh secret set KIWI_KEY_ALIAS --body kiwi

Keep `release.jks` and its passwords somewhere safe, never in the repository: Android takes an
update only when it is signed with the same key.

## Stores and privacy

How Kiwi gets into F-Droid, and what Google Play asks: [docs/stores.md](docs/stores.md). Kiwi collects nothing:
[PRIVACY.md](PRIVACY.md).

## License

GPL-3.0-or-later — see [LICENSE](LICENSE).
