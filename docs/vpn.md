# The phone's VPN

On the VPN, the phone reaches your network from anywhere. Kiwi has WireGuard
built in, so the phone needs no other VPN app. How the phone gets onto the VPN is
in [Put a phone on the network](join.md).

The VPN has its own screen: *VPN* on Kiwi's first screen and on its lock screen,
and in the menu that *More* opens. It works while Kiwi is locked.

![The VPN screen with the switch, Auto-connect and the two kinds of tunnel](images/vpn.png)

## Turn it on and off

Use the switch at the top of the VPN screen, or the tile *Kiwi VPN* in Android's
Quick Settings. Android does not add the tile by itself: edit the Quick Settings
and drag it in.

The VPN comes back by itself after the phone restarts and after an update of
Kiwi, if it was on before.

## Let Kiwi turn it on and off

With *Auto-connect*, the VPN is on with mobile data and on other people's Wi-Fi,
and off at a site of your network without a gateway node. A site is a place where machines of the
network stand, for example your home. There you are on the network already.

- Kiwi recognises a site by a machine that answers there with a certificate of
  your network. The name of the Wi-Fi does not matter.
- There is no switch at the top while *Auto-connect* is on: it turns the VPN on and
  off.
- Auto-connect needs a network that Kiwi knows. After *Join as controller* or *Use
  a network* it can be turned on.
- A notification stays visible, because Android lets an app watch the networks in
  the background only with one.
- Android may refuse to start Auto-connect while Kiwi is in the background. The
  VPN's screen then says so. Kiwi starts it again when you open Kiwi, or when you
  press *Try again*.
- The control page often opens on the VPN only, at home too. Then Kiwi keeps the
  VPN on while you use Kiwi and turns it off about two minutes after you leave it.

## At home, through your gateway node

A gateway node is a machine at your site that has the *Gateway* app. Where there is one,
the VPN stays on at home, also with *Auto-connect*. Your phone then talks to that node
over your Wi-Fi, not to a master over the Internet.

- Your phone keeps its address on the VPN, so open connections go on when you come home
  or leave.
- The VPN screen says *At home* with the name of the node.
- When the node goes silent, the masters take over again, after about 8 seconds.
- The node learns of a new phone within about a minute. Until then the masters carry it.
- It works while Kiwi is locked.

This needs kiwi-server 2.428.0 or newer, and a phone that logged in with Kiwi at least
once. A phone that only scanned a device's QR code uses the masters at home too.

Android itself closes connections that were opened on mobile data, about half a minute
after your phone changed to Wi-Fi. It does so with any VPN; apps open them again.

## When this phone was removed

If someone removes this phone under *Devices*, no master answers it any more, at home
neither. Where Kiwi still reaches the control node, on its Wi-Fi for example, the VPN
screen says *Removed from the VPN* within about a minute, and *Add it again* leads back.
Elsewhere it says *No master answers*, and after a while that a removal may be the reason.

## Choose what goes through it

| *VPN traffic* | What it means |
|---|---|
| *Split tunnel* | only your network goes through the VPN; the Internet goes as before |
| *Full tunnel* | everything goes through the VPN, and the Internet is reached from the network |

On a controller's phone, tap the one you want. On any other phone it is set by
whoever runs the network, under *Devices*; the phone then scans its new QR code.

With two masters (the machines that carry the VPN), the phone changes to the second
one by itself when the first stops answering, and goes back when it answers again.
While you use the phone this takes a few seconds; an idle phone notices after a few
minutes. A master that stops on purpose, for an update say, tells so half a minute before: a phone in use changes over before
it stops, without a gap. Open connections, such as a call or a download, start again. With a full tunnel your Internet traffic moves too. *Masters* shows
when each one last answered.

## Split tunnel, and what goes where

| With a split tunnel | The Internet | The network | Names |
|---|---|---|---|
| normally | directly from the phone | through the VPN | asked at the masters, of the Internet too |
| no master answers | works by address | not reachable | not found, and not asked anywhere else |
| the VPN is off | directly | not reachable | asked at the name server of the Wi-Fi |
| Android's *Block connections without VPN* is on | **blocked** | through the VPN | asked at the masters |

Android's block lets nothing out that is not in the VPN, and with a split tunnel the Internet is not in it. Use the
block with a full tunnel, and turn it off for a split tunnel.

## Keep the phone from sending anything without the VPN

Without this setting, traffic goes out beside the VPN while Kiwi does not run: an
update of Kiwi takes a few seconds. Sites then see the address of the network you
are on, and with a split tunnel its name server sees the names you look up. When the
phone changes to another master, only a few milliseconds are open.

Android can do this: *The phone's VPN settings* opens its page. *Always-on VPN*
starts the VPN with the phone, and *Block connections without VPN* keeps
everything off the network while the VPN is off. GrapheneOS has the second one on
by default.

While it blocks, the phone has no Internet without the VPN. So Kiwi asks before
it turns the VPN off, and Auto-connect leaves it on at home. With *Always-on VPN*
alone, Auto-connect leaves it on at home too.

Use it with *Full tunnel* only. With *Split tunnel* the Internet goes beside the
VPN, and Android blocks that too. Kiwi asks before you change to it.

## Take it off the phone

*Take the VPN off this phone* deletes its WireGuard key from the phone. Then
remove the phone under *Devices* as well, or ask whoever runs the network to do it.

## A master whose address changes

A master at home gets a new address from its Internet line now and then, so the
network gives it a name. While such a master does not answer, Kiwi asks its name
again, through your other master first, and goes to the new address by itself.
The VPN stays on, and with a second master nothing stops meanwhile.

A phone that starts before it has a network does the same: the VPN comes up with
the masters it can find, and takes the others as soon as their names answer.

## Limits

- Android runs one VPN at a time. Turning Kiwi's VPN on ends another app's.
- Networks that block WireGuard block Kiwi's VPN too.
