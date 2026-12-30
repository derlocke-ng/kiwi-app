# When something does not work

Kiwi says what went wrong in one line. This page says what to do about the lines
you are most likely to see.

## Joining

| Kiwi says | What to do |
|---|---|
| *The controller invite is used, or older than fifteen minutes. Make a new one.* | an invite works once; make a new one and scan it at once |
| *Three requests from here wait already.* | joining with an account was begun three times from this connection and not finished: wait 15 minutes, then try again |
| *Not me was pressed for this account.* | somebody reported a login of this account as not theirs. Change the account's password, or ask an admin, then join again |
| *That is not a controller invite.* | the QR code may be a VPN config: scan it under *VPN*, *Scan a device's QR code* |
| *An older Kiwi Server made this invite. Update it, then make a new one.* | update kiwi-server, then make a new invite |
| *A device by that name exists. Choose another name, or remove it.* | the old entry of this phone is often the reason: remove it under *Devices* |

## Reaching the network

| Kiwi says | What to do |
|---|---|
| *The control node does not answer. The VPN is on.* | the control node may be restarting or off; a machine that waits for its password: [unlock it](unlock.md) |
| *The control node does not answer. Is the VPN on?* | turn the VPN on; if it is on, the control node may be restarting or off |
| *The phone finds no address for the control node. Is the VPN on?* | turn the VPN on, or connect to the Wi-Fi at home |
| *The control page's address is not known any more.* | the page got another name, which Kiwi did not find by itself: press *Type the new address…*; another admin sees it in the browser when the control page is open. If that does not help, ask for a controller invite and press *Join as controller again* |
| *The control page opens on the VPN only, for groups with admin services.* | turn the VPN on; if it is on, the phone is in a group that may not open the control page |
| *Allow “Nearby devices” for Kiwi in the phone's settings, then try again.* | from Android 17 on, an app reaches the home network only with this |
| *The control node's certificate does not fit the network's CA or name.* | check the phone's date and time first; if they are right, do not go on until you know why |
| *The control node does not know this phone. Join as controller again.* | the phone was removed, or the network got new keys: ask for a new invite |
| *The control node is older than Kiwi on this phone. Bring it up to date.* | press *Update network*, or update it from a computer |

If the phone's clock is wrong, certificates and the VPN fail. Kiwi says so and
offers *Date and time*.

## The VPN

**It is on, but nothing opens.** Look at *Masters* on the VPN screen.

- *No master answers*: the phone does not reach the network. Try mobile data instead
  of Wi-Fi, as some Wi-Fis block VPNs. If it fails everywhere, the phone may have
  been removed, or its config replaced: ask for a new QR code.
- *Connected*: the VPN works, and the service or its machine does
  not.

**The phone has no Internet at all while the VPN is off.** Android's *Block
connections without VPN* is on. *The phone's VPN settings* on the VPN screen leads
to it.

**There is no switch.** *Auto-connect* turns the VPN on and off. Turn it off, and the
switch is back.

**A notification says "The VPN is off".** Android no longer lets Kiwi be the phone's
VPN, and only you can allow it again: tap the notification and turn the VPN on. It
happens when another VPN app took over, and with an early version of Android 14
(September 2023) at every restart of the phone.

## Kiwi stopped

After a crash, Kiwi shows the error at its next start, with *Copy*. It sends it
nowhere. Please
[report it](https://github.com/derlocke-ng/kiwi-app/issues) with that text and the
version from *About Kiwi*. Look through the text first and remove names and
addresses of your network: the page is public.
