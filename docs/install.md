# Install and update Kiwi

Kiwi is installed from its releases on GitHub. It is not in an app store yet.

## What you need

- A phone with Android 8 or later. Kiwi is tested on Android 16 and Android 17. Its
  VPN has also been tried on emulators with every Android from 8 to 15. An early version
  of Android 14 forgets Kiwi's VPN permission at every restart, and Kiwi says so:
  [Troubleshooting](troubleshooting.md).
- A Kiwi Network with a control node, or a machine to
  [start one](start-a-network.md). Kiwi alone does nothing: it has no service of
  its own on the Internet.

The network's control node should be up to date. Where it is too old for
something, Kiwi says so and leaves that part out.

## Install with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) is an app that installs other
apps from their release pages and keeps them up to date.

1. In Obtainium, add `https://github.com/derlocke-ng/kiwi-app` as an app.
2. Install it. Android asks once whether Obtainium may install apps.

Obtainium tells you about each new release.

## Install by hand

1. Open
   [kiwi-app.apk](https://github.com/derlocke-ng/kiwi-app/releases/latest/download/kiwi-app.apk)
   on the phone. This link always leads to the newest release.
2. Open the downloaded file. Android asks once whether your browser may install
   apps.

To update, do the same again. The new release installs over the old one, and your
network, the VPN and Kiwi's lock stay as they are.

## What Kiwi asks for

Kiwi asks for each of these only when it needs it:

| Android asks | Why |
|---|---|
| Camera | to scan a QR code; you can paste a link instead |
| A VPN connection | Kiwi carries the phone's VPN itself |
| Nearby devices (Android 17 and later) | to reach your network on the same Wi-Fi |
| Notifications | while Auto-connect is on, it shows a notification; also when a machine waits for unlock, or the VPN needs your permission again |

What Kiwi connects to and what stays on the phone is in the
[privacy policy](https://github.com/derlocke-ng/kiwi-app/blob/main/PRIVACY.md).

## Remove Kiwi

Uninstalling Kiwi deletes its keys and the VPN from the phone. The network still
lists the phone until someone removes it there:
[A lost or new phone](lost-phone.md) says how.

## Next

[Put the phone on the network](join.md).
