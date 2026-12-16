# Kiwi in the stores

The texts and pictures both stores show are in `fastlane/metadata/android/en-US`. The pictures are drawn by
`PicturesTest` from a made-up network; after a screen changed much, draw and copy them again:

    container/gradlew :app:testDebugUnitTest -Ppictures
    for f in app/build/pictures/store-[1-6]-*.png; do b=${f##*/}; cp "$f" fastlane/metadata/android/en-US/images/phoneScreenshots/"${b#store-}"; done

The pictures in the documentation are drawn the same way: [Development](development.md#pictures).

## F-Droid

F-Droid builds each release from its tag and compares it with the APK of the GitHub release. They match, so it
ships **our** APK, signed with the release key: an install from GitHub and one from F-Droid update each other.

- The recipe is [fdroid.yml](https://github.com/derlocke-ng/kiwi-app/blob/main/docs/fdroid.yml). It goes to F-Droid's repository
  [fdroiddata](https://gitlab.com/fdroid/fdroiddata) as `metadata/io.github.derlocke_ng.kiwi.yml`, by a merge
  request from the owner's GitLab account, with the newest release's version, build number and commit filled in
  where it has zeros. After that F-Droid takes new tags by itself.
- What keeps a build the same everywhere: no keys or dates in the APK, the version from the number of commits
  (git counts them where `KIWI_BUILD` is not given), fixed versions of every library, no dependency block for
  Google. Before changing the build, compare: two builds from two places, every file of the APK.
- The APK has `libwg-go.so` from Maven Central, as WireGuard publishes it. F-Droid's policy takes free binaries
  from there.

## Google Play

Nothing is set up. What Google asks of an app like Kiwi (read on 16 December 2026):

- **An organisation's account**, as Kiwi uses `VpnService`
  ([account types](https://support.google.com/googleplay/android-developer/answer/13634885)): a personal one is not
  enough. It needs a D-U-N-S number, which is free.
- **A VPN declaration** with a video of at most 90 seconds, the VPN named in the store's text, and the app's own
  words on what the VPN is for before it starts
  ([VpnService](https://support.google.com/googleplay/android-developer/answer/12564964)).
- **A declaration with a video** for Auto-connect's foreground service (`specialUse`).
- **A network the reviewers can log in to**: without one Kiwi shows three buttons.
- **The privacy policy**: [PRIVACY.md](https://github.com/derlocke-ng/kiwi-app/blob/main/PRIVACY.md), linked in the app under About Kiwi.
- **The same signing key**: give Play the release key when the app is made there, or its APKs and ours do not
  update each other.

## Android's developer verification

From 2027 on, certified Android phones worldwide want every app registered by a verified developer, apps from GitHub
and F-Droid too ([Google's page](https://developer.android.com/developer-verification)). Without it, installing
Kiwi goes the longer "advanced" way. Registering needs the owner's identity, and the package name with the release
key.
