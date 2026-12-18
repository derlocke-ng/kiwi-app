# kiwi-app

Kiwi is the Android app of a Kiwi Network, the private network of servers and
devices that [kiwi-server](https://github.com/derlocke-ng/kiwi-server) builds. It
puts the phone on the network's VPN, opens the services that run there, and lets
the people who run the network look after its machines from anywhere.

- **The VPN.** WireGuard is built in, so the phone needs no other VPN app. Kiwi can
  turn it on and off by itself when you leave home and come back.
- **Your services.** Kiwi lists the network's services, says whether they work, and
  opens them. It checks their certificates against the network's own CA, so you do
  not have to install that on the phone.
- **The machines**, for whoever manages the network: their state, problems,
  settings, updates, backups and logins. Kiwi shows the same places as the control
  page, the web page of the network's control node. Every action runs there.

Facts:

- Latest release: [GitHub](https://github.com/derlocke-ng/kiwi-app/releases/latest)
- Needs Android 8 or later, and a Kiwi Network with a control node
- Tested on Android 16 and Android 17
- License: GPL-3.0-or-later
- Kiwi collects nothing: [privacy policy](PRIVACY.md)

> [!NOTE]
> Made with the help of AI (Anthropic's Claude, GitHub Copilot) and tested before every release.
> Mistakes can still happen: please [tell us](https://github.com/derlocke-ng/kiwi-app/issues).

## Install

With [Obtainium](https://github.com/ImranR98/Obtainium): add
`https://github.com/derlocke-ng/kiwi-app` as an app. Obtainium installs the newest
release and tells you about new ones.

Or download the newest release yourself:
[kiwi-app.apk](https://github.com/derlocke-ng/kiwi-app/releases/latest/download/kiwi-app.apk).
Kiwi is not in an app store yet.

## Quick start

1. On the control page: **+**, *Smartphone or PC*, *Smartphone*. Give the phone a
   name and choose its group. Turn *Controller* on if it may manage the network.
2. With *Controller* on: in Kiwi, *Join as controller*, and scan the QR code.
   With it off: in Kiwi, *VPN*, *Scan a device's QR code*.
3. To open the network's services on a phone that does not manage it: *Use a
   network*, then *Scan this Wi-Fi*.

## Documentation

| Page | What it covers |
|---|---|
| [Install and update](docs/install.md) | what Kiwi needs, installing, updating, removing |
| [Put a phone on the network](docs/join.md) | with a QR code, a link or the network's name |
| [The phone's VPN](docs/vpn.md) | on and off, Auto-connect, what goes through it |
| [Open your services](docs/services.md) | the service directory, signing up, game servers |
| [When something does not work](docs/troubleshooting.md) | what Kiwi says, and what to do about it |
| [Start a network](docs/start-a-network.md) | the first machine, set up from the phone |
| [Look after the machines](docs/machines.md) | states, applying changes, updates, backups |
| [Unlock a machine from the phone](docs/unlock.md) | a disk that waits while the control node is down |
| [Kiwi's lock](docs/lock.md) | what opens Kiwi, and how the phone's key is kept |
| [A lost or new phone](docs/lost-phone.md) | taking a phone off, moving to another one |
| [Development](docs/development.md) | building, testing, releases |
| [App stores](docs/stores.md) | F-Droid, Google Play |

The documentation of all Kiwi tools is on
[kiwi-network.eu](https://kiwi-network.eu/docs/).

## License

GPL-3.0-or-later; see [LICENSE](LICENSE).
