# Put a phone on the network

Were you given a QR code? Press *Scan a QR code* when Kiwi starts for the first
time. Kiwi knows what the code is for: joining as a controller, using a network, its
VPN, or a first machine.

Without a code, the ways in stand under it:

![Kiwi's first screen: Start a new network, Join as controller, Use a network, VPN](images/start.png)

| You want to | Choose |
|---|---|
| manage the network from this phone | *Join as controller* |
| be on the network's VPN, with a QR code you were given | *VPN* |
| use the network's services | *Use a network* |
| make a new network | *Start a new network*, see [Start a new network](start-a-network.md) |

## As a controller

A controller is a phone or computer that may manage the network. A phone becomes
one with a controller invite, or, if it already knows the network, with
[your account](#with-your-account).

Another controller makes the invite:

1. On the control page or in Kiwi on another phone: **+**, *Smartphone*.
2. Give the phone a name, say [whose it is](machines.md#say-whose-it-is), and choose a
   *Group* that opens the control page. Turn *Controller* on, then press *Add* (*Make QR
   code* on the control page).
3. A QR code appears. It is shown once and works once, for 15 minutes.

On the new phone:

1. Press *Scan a QR code*. With a link instead: *Join as controller*, and paste it into
   *Controller invite*.
2. Check *Name of this phone*.
3. Choose what opens Kiwi: a password or PIN of its own, or the phone's screen lock. You
   can change this later: [Kiwi's lock](lock.md).
4. Press *Join as controller*.

### A device that is in says yes

Once kiwi-server asks for it, the new phone reads nothing until a device that is
in allows it. The new phone shows *This phone's key*, four groups of four letters.
The device that showed the QR code, and Kiwi on every other controller, asks
*NAME asks to join* with the same key.

- The same key on both screens: press *Allow*. The new phone goes on by itself.
- Another key, or a phone you do not know: press *Refuse*.
- *Its code was tried a second time*: somebody else has the code too. Refuse both,
  and make a new code.

Nobody answers within 15 minutes: the request runs out. With Kiwi closed, a
notification asks, but Android may bring it late: open Kiwi on a phone that is
in, and the request is there. You may close Kiwi on the new phone while it waits; it
goes on waiting when you open it again.

The QR code brings a one-time VPN along, so this works from anywhere. Kiwi then
puts the phone on the VPN with a key of its own. It switches to that key once the
master it uses has loaded it. Until then the one-time VPN carries the phone, so
the connection does not drop in between.

If the control page is open in the phone's own browser, *Open in Kiwi app* there
does the scanning for you.

An invite made with *Add controller* has no VPN in it. The phone must reach the
control node for it, over the VPN or at home. Afterwards, put the phone on the
VPN yourself: open the menu with *More*, then *VPN*, *Add this phone*.

Whoever has an unused invite can manage the network. If one got into the wrong
hands, revoke it under *Controllers*.

### With your account

This needs no invite and no QR code. It works if the phone already knows the network.
The network needs kiwi-server 2.451.0 or newer. With an older one there is no *Manage
this network*, and *Join as controller again* asks for an invite.

1. Where you begin depends on the phone:
   - It uses the network's services: press *Manage this network*, at the end of the
     list of services.
   - It was a controller before: press *Join as controller again* on the lock screen.
2. Check *Name of this phone*, and choose what opens Kiwi.
3. Press *Log in with account*. The network's own login page opens inside Kiwi. Log in
   there, then press *Add*. Where the network has no accounts, that page asks for the
   network password instead, and nothing more is needed.

With a second factor on your account, the phone is in at once. With a password alone,
somebody has to say yes: you on another of your devices, or another admin. Kiwi shows
who, and a key of four groups. Compare it with the one on the other device before you
press *Allow* there. If you have no such device, *Use the recovery key*.

A passkey does not work on the login page inside Kiwi. Press *Log in on another
device* then, and follow the three steps on the screen.

If you had a phone of the same name, the new one gets a number after its name, and
Kiwi asks *Remove the old NAME?* Press *Remove* if you do not have that phone any more.
Nothing is removed unless you say so. If the old phone's key is still in a machine that
is off, Kiwi says which. The control node takes it out when that machine is back.

An account needs a role on the control page for this. Without one, Kiwi says *Your
account does not manage this network*, and an admin can give it a role.

## On the VPN only

For a phone that uses the network but does not manage it. Whoever runs the
network adds the phone in the same way, with *Controller* off, and shows you the
QR code.

1. In Kiwi, press *VPN*, then *Scan a device's QR code*.
2. Android asks whether Kiwi may set up a VPN. Allow it.

The VPN is on now. A WireGuard config that someone sent you as a file works too:
share the file with Kiwi.

Use each QR code on one phone only. Two phones with the same config push each
other off the VPN.

## To use the services

1. Connect the phone to the network's Wi-Fi, or turn its VPN on.
2. Press *Use a network*.
3. Press *Scan its QR code* and scan the code that whoever runs the network shows
   you. You are done.

Without a QR code:

1. Press *Scan this Wi-Fi* and choose your network. Or type the name of one of
   its machines, or of its status page, and press *Find*. A Wi-Fi with IPv6
   addresses only, or one bigger than 1024 addresses, cannot be scanned: type a name.
2. Kiwi shows a code and asks *Is it this network?* Ask whoever runs the network
   for theirs. Press *Same* only if every group is the same.

Kiwi then shows the network's services: [Open your services](services.md). No
password is asked for here. A service may ask for its own login.

**Note.** The code stands for the network's CA certificate, the certificate all its
other certificates are checked against. On a Wi-Fi you do not know, someone else
could answer in the network's place; their code would be another one.
