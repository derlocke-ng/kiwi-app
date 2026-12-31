# Look after the machines

On a controller's phone, Kiwi shows the same places as the control page, with the
same words. The work runs on the control node: you can close Kiwi while something
runs, and look at how it ended later.

![Overview with the state of the machines and the problems](images/home.png)

## Find your way

- *Overview*, *Machines* and *Services* are in the bottom bar.
- *More*, or the kiwi at the top left, opens the menu with everything else. What
  belongs to the phone itself is at its end, under *This phone*.
- The magnifying glass finds machines, apps and services. **+** adds something.

What each place is for is described with
[the control page](https://kiwi-network.eu/docs/server/kiwi-server/control/).

## See what needs attention

*Overview* lists services that are down and *Problems*, each with a hint and often the
button that fixes it. A machine has one of these states:

| State | Meaning |
|---|---|
| *OK* | nothing to do |
| *Warning* | it works, but something needs a look |
| *Critical* | something on it does not work |
| *Unreachable* | it does not answer |
| *Waiting for unlock* | its encrypted disk waits for its password after a restart |
| *Pending* | it has not been checked yet |

Machines that wait for unlock stand first, under *Waiting for unlock*. Each has
*Unlock disk*. *Unlock all* unlocks every one of them, in the order in which they
need each other.

The *Network* card at the end shows the domain, the VPN subnet, the master and how
many tunnels are connected. A line with an arrow leads to where it is set.

*Check now* asks the machines again.

An *Incident* is a failure of something the whole network needs, such as its DNS
server. *Acknowledge* says that you are taking care of it, and stops the repeated
notifications. These come from the control node, by mail, ntfy or webhook.

## What Kiwi notifies you of

Only what needs you, also while Kiwi is closed. It looks every 15 minutes.

| Kiwi says | When |
|---|---|
| *NAME waits for unlock* | a machine needs its password, see [Unlock](unlock.md) |
| *Incident* | a machine or a service your network depends on is gone; *Acknowledge* on Overview ends it |
| *Something odd* | a new controller joined, the network password was changed or typed wrong too often, a machine restarted though nobody asked for it |

Nothing that was planned is in it. *More notifications*, under *App lock and notifications*, adds
when a restart you waited for is done. Incidents and what is odd need kiwi-server
2.412.0 or newer. Each kind can be turned off in Android's settings for Kiwi.

## Add an app

1. On *Overview*, press **+**, then *App*. With several machines, choose the one it runs on.
2. Press *Add* beside each app you want. *Find an app* searches them by name and purpose.
3. Press *Add 2 apps* at the bottom. Kiwi saves it, and the machine installs them.

An app that needs something from you first says what. *Settings* leads there.

## Change a setting

1. Open the machine, then *Settings*. What all machines share is in the menu under
   *Network settings*.
2. The settings are in sections, as on the control page. Open a section, or type
   in *Find a setting*.
3. Change it. *Save* keeps the change for later. *Save and apply* brings it to the
   machine.

Until it is applied, a change shows on *Overview* with *Apply*. *Preview* on the
machine's page shows what an apply would change, and changes nothing.

### Give the network a name

In *Network settings*, *Network name* takes up to 40 characters. Kiwi then shows the
name as the title of *Overview* and at the top of the menu, with the control node's
name under it. It is not shown while Kiwi is locked, and no machine needs an apply
for it. This needs kiwi-server 2.454.0 or newer.

### Documents for audits

*Network settings* has a section *Documents for audits*. It writes drafts of what
an audit asks for, from what the network knows, such as the technical and
organisational measures and the record of processing activities. Choose *Deutsch* or
*English*, then *Download…*, and choose where the zip file goes. The drafts hold no
password, key or address. Your data protection officer checks them before anyone
signs them.

## Follow a job

Every action runs as a job on the control node, and Kiwi shows how far it is. If
one stops with an error, it says why and offers *Retry*. *Stop* ends a running job
and leaves what it has not reached as it was. Earlier jobs are in the *Activity*.

While a job runs, a bar under the header shows what runs and how far it has come,
on every screen. *Show* opens the job. If the job fails, the bar turns red and
stays until you open that job. A job that ends well leaves one line at the foot of
the screen.

## Update

*Update network*, on *Machines* and on *Overview*, brings every machine to the newest
versions, one after the other. This takes a while, and some services restart.

## Unlock, restart, switch off

- A machine that waits for unlock has *Unlock disk* on its page. If the control
  node itself waits, see [Unlock a machine from the phone](unlock.md).
- *Reboot…*, *Power off…* and other rare actions are in the machine's ⋮ menu. Kiwi
  asks before each, and says when the machine is one the others depend on.

## Back up and restore

Apps are backed up every night. Under *Backups*:

- *Back up now* makes a backup of a machine at once.
- A machine's ⋮, *Restore…* lists its backups. A restore replaces what the app
  has now. *Restore all…* at the end takes the newest backup of every app; it
  shows them with their dates first.
- *Back up…* at *Backup to file* saves the network backup where you choose. Kiwi
  says *Saved.* after it has read the file again. Only the recovery key opens it.

More about backups:
[Backups](https://kiwi-network.eu/docs/server/kiwi-server/backups/).

## Sign-up requests

People who ask for an account on the network's sign-up page wait under *Accounts*,
in *Waiting for you*. *Review* opens a request: the name, what the person wrote,
when they asked and what the account gets. *Accept* and *Deny* are only there, so
nobody is accepted by a slip. Kiwi asks before *Deny*.

## Somebody leaves

Under *Accounts*, *Offboard…* in a person's menu ends their access to everything at once:
their account, their controllers and VPN devices, and their sessions and keys in the apps.
This needs kiwi-server 2.452.0 or newer.

Kiwi first shows what ends. Under *Who takes over?* you choose for each app who gets
their files, repositories or documents. With *Nobody* they stay with the disabled account.
Under *Rotate* you choose which of the network's keys are made anew. *By hand* lists what
only you can change. After *Offboard NAME* the same page shows how far each step is.

An app that did not answer has *Retry* and *Skip*.

## Add something

**+** adds a smartphone or PC, a machine, an app, an account, a linked network or
another controller. A QR code that comes with it is shown once, and Android keeps
it out of screenshots. Whoever may only look, a Viewer for example, has no **+**.

### Say whose it is

*Person* says whose a new phone, PC or controller is. If this person leaves the
network later, *Offboard…* removes the device with them. This needs kiwi-server
2.453.0 or newer. In a network with accounts you choose from them, in one without
you type a name.

For somebody who has no account yet, choose *New account…* as the person and enter
an *Account name*. For a controller, choose the *Role* too: what this person may do
on the control page. This needs kiwi-server 2.454.0 or newer, and takes the control
node up to half a minute.

The new account's reset link then stands under the QR code. It sets the password or
a passkey. Press *Copy link* and send it to the person: like the QR code, it is shown
only once. If it is lost, *Accounts* gives a new one.

For a machine that is installed from a USB stick, Kiwi downloads its install media
to the phone and checks the file. Write it with
[EtchDroid](https://f-droid.org/packages/eu.depau.etchdroid/).
