# Privacy

Kiwi collects nothing. Its makers run no server that the app talks to, and get no data from it: no
statistics, no crash reports, no advertising, no account.

## What Kiwi connects to

- **Your own network**: its control node, its machines and its services, over TLS checked against the
  network's own certificate authority.
- **Its VPN**: Kiwi uses Android's VpnService to connect the phone to the masters of your network by
  WireGuard. What goes through it is encrypted from the phone to your own server. With a split tunnel
  that is the network's traffic only, with a full tunnel the Internet's too. Kiwi looks at none of it,
  changes none of it and keeps none of it.
- **Names**: where the phone does not find a name of the network, Kiwi asks the DNS servers of the
  phone's own networks for it.
- **Scan this Wi-Fi**, only when you start it: Kiwi asks the addresses of the Wi-Fi whether a Kiwi
  network is there.
- **Auto-connect**, only when you turn it on: Kiwi looks which network the phone is on, to turn the VPN
  on away from home and off at home. That stays on the phone.

A link that leads elsewhere opens in your browser.

## What stays on the phone

The phone's key for the network, its VPN config, and what you set. The keys are sealed by the Android
Keystore. The phone's key leaves it in one case, and only when you press the button: the network password and the
recovery key are both lost, and the control node needs the key to open its closed secret store. It goes to your
control node only, which does not keep it. If Kiwi crashes, the error's text is kept to show you at the next start; it is sent nowhere.
Android's backup copies none of this. Removing the app removes it.

Whoever runs the network sees the phone there as they see every device: its name, its VPN address, when
it last connected, and, if it is a controller, what it did. Ask them what they keep.

## What Kiwi may ask for

- **Camera**: to scan a code. The picture is not kept.
- **Nearby devices** (Android 17 and newer): to reach your network on the same Wi-Fi.
- **Notifications**: while the VPN or Auto-connect runs, and when a machine waits for unlock.
- **VPN**: to connect to your network.

## Questions

<https://github.com/derlocke-ng/kiwi-app/issues>
