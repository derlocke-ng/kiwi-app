# Development

Kiwi is written in Kotlin with Jetpack Compose and Material 3. This page is for
people who change it: how it is built, tested and released.

## Layout

| Folder | What is in it |
|---|---|
| `core/` | everything that needs no Android: the control node's API, joining, keys, WireGuard configs; tested alone |
| `app/` | the Android app: screens, the VPN, Kiwi's lock |
| `container/` | the build container and `gradlew`, which runs Gradle in it |
| `fastlane/` | the texts and pictures for app stores |
| `docs/` | these pages; they are shown on kiwi-network.eu |

Kiwi is a front end for the control node of
[kiwi-server](https://github.com/derlocke-ng/kiwi-server). The work is done there,
and Kiwi shows it and asks for it. Something new that the control page can do, and
Kiwi should do too, first gets a JSON endpoint in kiwi-server. How the parts work
together is written down in
[CLAUDE.md](https://github.com/derlocke-ng/kiwi-app/blob/main/CLAUDE.md).

## Build

```bash
container/gradlew assembleDebug lint test
```

This runs `./gradlew` in a podman container with JDK 21 and the Android SDK
(platform 37). The first run builds the container image, which accepts the Android
SDK licence. With both installed on your computer, `./gradlew` does the same.

`:core` can be tested without the Android SDK, in a smaller image:

```bash
KIWI_BUILD_TARGET=jdk container/gradlew :core:test
```

## Pictures

A pull request with the label `pictures` gets them drawn on GitHub, in dark mode (`-Pdark`), with a debug app beside them.

The screens can be drawn with a made-up network and without a phone, into
`app/build/pictures`:

```bash
container/gradlew :app:testDebugUnitTest -Ppictures
```

Look at them after you change a screen, and add one for a new screen
(`PicturesTest`). The documentation's pictures in `docs/images` are five of them,
made smaller with ImageMagick:

```bash
for p in start:start store-1-home:home store-5-services:services store-6-vpn:vpn away:unlock; do
  magick app/build/pictures/${p%%:*}.png -resize 360x -strip -colors 128 docs/images/${p##*:}.png
done
```

## Texts

- Kiwi uses the control page's words; kiwi-server's
  [words.md](https://github.com/derlocke-ng/kiwi-server/blob/main/docs/words.md)
  lists them.
- A button, tab, menu entry or field label has at most 30 characters, and every
  other text at most 80. `ShortTextsTest` fails on longer ones.
- These pages follow the guide in `.claude/skills/kiwi-docs`. Check them with:

```bash
python3 .claude/skills/kiwi-docs/scripts/check-docs.py .
```

## Continuous integration

Every pull request runs `./gradlew assembleDebug lint test`
(`.github/workflows/build.yml`). Nothing is pushed to main directly.

## Releases

Every push to main is a release (`.github/workflows/release.yml`):
`v0.1.<build>`, where the build is the number of commits. The app's `versionName`
is the tag without the `v`, and its `versionCode` is the build, so each release
installs over the one before. The first two parts of the version are
`kiwi.version` in `gradle.properties`.

Git gives the build number to every build, so a build of your own has the version
of the commit it is made from.

## Moving the repository

Kiwi's own links take the owner from `kiwi.org` in `gradle.properties`. The documentation names it in the text:
`tools/move-org.sh NEW` changes both, and shows what it changed.

What an installed Kiwi needs to go on being updated:

| | Why |
|---|---|
| The package name `io.github.derlocke_ng.kiwi` stays | Another name is another app: the phone's key, its VPN and its settings stay in the old one. The control page's link for Android names it too. |
| The same release key | Android installs an update only with the signature it knows. Copy the four secrets below to the new repository before its first release. |
| A higher build number | It is the number of commits. A repository with a new history starts at 1, and phones refuse that: set `kiwi.build.base` to the last build released before. |
| A place that is looked at | Kiwi does not look for updates itself. Obtainium looks at the repository's address. A moved (transferred) repository redirects; a new one does not. |

With a new repository, the old one stays, and gets one last release whose text names the new address. People with
Obtainium add that address once; Kiwi itself is not installed again. F-Droid's recipe needs the new address in
`SourceCode`, `Repo` and `Binaries`.

## The release key

The release workflow needs the release key in the repository's secrets, once:

```bash
keytool -genkeypair -keystore release.jks -alias kiwi -keyalg RSA -keysize 4096 -validity 20000
base64 -w0 release.jks | gh secret set KIWI_KEYSTORE
gh secret set KIWI_KEYSTORE_PASSWORD
gh secret set KIWI_KEY_PASSWORD
gh secret set KIWI_KEY_ALIAS --body kiwi
```

Keep `release.jks` and its passwords somewhere safe, and never in the repository.
Android takes an update only if it is signed with the same key.

How Kiwi gets into app stores is in [App stores](stores.md).
