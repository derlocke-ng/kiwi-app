# Unlock a machine from the phone

A machine whose disk is encrypted may wait for its password after a restart. While
the control node runs, *Unlock disk* on *Overview* or on the machine's page is
enough. Most of this page is about the other case: the control node itself waits,
or is down. Then Kiwi sends the password to the machine itself.

## Choose how each machine unlocks

*Disk unlock*, in the menu under *Recovery*, shows every machine with an encrypted
disk and how it unlocks after a restart. It is the control page's own place, with
the same words. Open a machine there to change its way:

| Setting | What it does |
|---|---|
| *At boot* | *Automatic* unlocks after every restart, *Planned restarts* only after one that Kiwi made, *On demand* never without *Unlock disk* |
| *Tang* | the Tang servers that unlock its disk without a person. A Tang server is a small service on another of your machines: the disk opens by itself only while it reaches enough of them. |
| *Boot SSH* | lets *Unlock disk* send the disk's password to the machine while it starts |
| *LUKS password* | *Show…* shows the disk's password, for its own screen |

*Pause automatic unlock* makes every *Automatic* machine wait like *Planned
restarts*, for example while you are away. It changes no machine's setting. Under
*Tang servers*, each one can be turned off: the machines it unlocks then wait for
*Unlock disk*. Kiwi asks before it turns off Tang, Boot SSH or a Tang server.

## Kiwi tells you

When a machine waits, Kiwi shows a notification: *quince waits for unlock*. Tap it,
unlock Kiwi, and press *Unlock disk* on the machine's page. Kiwi looks every 15
minutes, also while it is locked or closed.

- It needs kiwi-server 2.393.0 or newer, and one login to Kiwi after that.
- Allow Kiwi's notifications when Android asks.
- When the control node itself waits, Kiwi notices that it does not answer and asks
  the waiting machine itself, at home or through a master. It sends no password. The
  notification may come a few minutes later than from another machine.
- A planned restart is no notification. With Kiwi open, a line at the top says
  *quince is restarting*, and who started it.
- When it is back, Kiwi says *quince is running again.* and vibrates once if it is
  open. If it is closed, a notification comes only with *More notifications* on,
  under *App lock and notifications*.
- While you wait for the control node with Kiwi open, the phone's screen stays on,
  for ten minutes at most.

While Kiwi is locked it asks with a token that reads only which machines wait.
Removing the phone under *Controllers* withdraws it.

![The control node does not answer, with a machine that waits for unlock](images/unlock.png)

## What it needs

- The phone is a controller and has been logged in since the machine was set up.
  Kiwi fetched what it needs then.
- *Boot SSH* is on for the machine. It is on for every encrypted machine unless
  someone turned it off under *Disk unlock*. After you turn it on again and apply
  it, the machine has to restart once before it works. Without it, a machine takes
  its password only at its own screen.
- The phone is on the Wi-Fi of the place where the machine stands, or its VPN is
  on: see *From anywhere else*.

Try it once before you need it.

## Unlock it

1. Connect the phone to the Wi-Fi at home, or turn the VPN on.
2. Open Kiwi and unlock it. After a few seconds without an answer from the control
   node, Kiwi lists the machines under *Unlock from this phone*. If Kiwi is open
   already, you stay where you are: a line at the top has *Unlock disk*.
3. Press *Unlock disk* at the machine that says *Waits for unlock*.
4. Kiwi says *Opened. It boots on.* Give it a few minutes: Kiwi goes on by itself
   when the control node answers again.

## From anywhere else

A waiting machine also opens a way to itself through your masters (the machines that
carry the VPN). Kiwi uses it when the machine is not on the phone's own Wi-Fi.

- It needs a kiwi-server that has this, every master and the machine applied since
  its update, and one login to Kiwi after that.
- The phone's group has to reach the admin pages.
- The machine has to stand where it always stands. The masters refuse one that
  starts anywhere else, so a stolen machine is not offered to you. If only its
  address on the Internet changed: see *At a new address*.
- A master that waits itself is reached through your other master, if you have one.

The master only passes the connection on: it never sees the password.

## At a new address

After a power cut your home may get another address on the Internet. The masters do
not know it, so they do not let the waiting machine in. If the control node waits as
well, you can allow the new address from the phone:

1. Open Kiwi with the VPN on. It lists the machine under *Waits at a new address*. If
   Kiwi is open already, a line at the top says it, with *Look*.
2. Compare the address with your home's, and read what the master says about it, for
   example *Same range as before*. If you do not expect the machine there, do not
   allow it: somebody may have taken it.
3. Press *Allow once*. It counts for 30 minutes and for this machine's unlock only.
4. The machine asks again within 20 seconds. Then *Unlock disk* works as above.

- It needs kiwi-server 2.432.0 or newer, and a phone whose person is an admin.
- With Kiwi closed, a notification tells you: *quince waits at a new address*.
- While the control node answers, it is the one that allows an address.

Before Kiwi sends a password through a master, it asks that master whether the
machine's connection comes from an allowed address. If not, Kiwi sends nothing and
says why.

## What else it may say

| Kiwi says | What it means |
|---|---|
| *Does not wait here: up, off, or on another LAN.* | nothing at that machine's address is waiting |
| *Waits for unlock. This phone's key may not be there yet.* | the machine was not applied since this phone joined; try it, it may refuse |
| *Its boot system does not take this phone's key yet.* | unlock it at its screen this time, then apply it from its page |
| *Only from its own LAN: connect to its Wi-Fi.* | the phone is at another place, and the machine has no way through a master |
| *Turn the VPN on, or connect to its Wi-Fi.* | the way through a master needs the phone's VPN |
| *Not seen waiting: up, off, or not at its own place.* | no master has a connection from that machine's boot system |
| *The password was not sent.* | the master did not confirm that the machine's connection comes from an allowed address; its reason stands below |
| *The master shows another SSH key than on record. Nothing was sent.* | a master was installed again; open Kiwi once while the control node runs |
| *Shows another key. The password was not sent.* | this is not the machine Kiwi knows, or it was installed again |
| *Kiwi could not read what it keeps on this phone. Try again.* | the phone did not open Kiwi's own key for a moment; nothing was sent and nothing is lost |
| *No post-quantum key exchange. The password was not sent.* | the machine's system is too old for a connection that Kiwi trusts |

After *Shows another key*, find out why before you go on: somebody may be
pretending to be your machine. At its own screen you can always type the password.

## How it is kept safe

The disks' passwords stay on the phone as an encrypted file that only the phone's
controller key opens, and that key is behind [Kiwi's lock](lock.md). Kiwi sends a
password only after the machine has proved that it is the right one.
