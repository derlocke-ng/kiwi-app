# Start a new network from the phone

You can set up a new Kiwi Network with a phone and without any other computer.
This page is the phone's part. What to buy, how to answer the questions and what
comes afterwards is in kiwi-server's guide
[Your first network](https://kiwi-network.eu/docs/server/kiwi-server/first-network/).

## What you need

- A computer that becomes the first machine, for example a mini PC. **Everything
  on its disk is erased.**
- A USB stick and an adapter that connects it to the phone.
- [EtchDroid](https://f-droid.org/packages/eu.depau.etchdroid/), an app that writes
  the stick.
- A screen lock on the phone. It guards the phone's key to the network.
- Paper, for the recovery key.

## Make the first machine

1. In Kiwi, press *Start a new network*.
2. Press *Download* to get the starter stick's file, and write it to the stick with
   EtchDroid.
3. Put the stick and a network cable into the machine and switch it on. It
   installs itself, which takes a while. Then its screen shows a QR code
   and a setup code.

## Answer its questions

1. Connect the phone to the same home network.
2. Press *Scan its QR code* and scan the code on the machine's screen. Or type the
   address shown there, then compare the certificate's first characters with the
   screen.
3. Type the *Setup code*. Five wrong tries lock it for ten minutes.
4. Answer the questions. If *Next* stays grey, the line under it says what is still
   missing.
5. Choose the network password, which opens the control page, and press *Make the network*.
6. **Put the recovery key on paper.** It is shown once, as a QR code and as letters.
   Write it down, or press *Print…*. Type its last 8 characters to go on. Whoever has
   the paper can open the network's secrets: it does not name the network, so write that
   on its line only if you keep it safe. Keep it away from the phone, use a printer
   you trust, and do not save it as a PDF.

Stay in Kiwi until the network is made. If Android closes Kiwi on the way, you
answer the questions again.

If Kiwi was closed while it showed the recovery key, *Overview* says *The recovery
key is not written down*. Press *New recovery key* and write that one down.

The phone is now the network's first controller.

## Restore a network

If a network's control node is lost, you can bring the network back on a new first
machine. You always need the network's recovery key, printed or written down, and its
network backup from one of three places:

| Where the backup is | What else you need |
|---|---|
| **Another machine** of the network that still runs | its address, and the network password as it was last (none if admins log in with accounts) |
| **Offsite storage** | its address, user name and password |
| **A file** on the phone or a USB stick (`fleet-….tar`) | nothing |

The first two need a starter stick with kiwi-server 2.449.0 or newer, a file needs
2.422.0 or newer. An older one restores on its own page only.

1. Do steps 1 to 3 of [Make the first machine](#make-the-first-machine).
2. In Kiwi, press *Restore a network*, then scan the QR code on the machine's screen.
3. Choose where the backup is.
4. Type the setup code from the new first machine's screen and what that place needs.
   Then *Scan* the recovery key's QR code, or *Type* the key. An older backup file
   (`.tar.enc`) opens with its backup passphrase instead.
5. For an offsite storage over SFTP, Kiwi shows the server's host key. Compare it with
   your provider's page. The storage's password is sent only after you press *Same*.
6. Name the phone and press *Restore network*. With a backup from another machine, the
   network password stays as it was. Otherwise you choose a new one here.

What goes into *Offsite URL* depends on the storage:

| Storage | Offsite URL |
|---|---|
| Hetzner Storage Box | `sftp://u12345.your-storagebox.de:23/kiwi` |
| Nextcloud | `https://HOST/remote.php/dav/files/USER/kiwi` |
| Another WebDAV server | `https://HOST/PATH` |
| Another SFTP server | `sftp://HOST:PORT/FOLDER` |

Fetching the backup takes a few minutes, over SFTP more than ten. Keep Kiwi open. If
the connection breaks meanwhile, the machine goes on: Kiwi asks it every few seconds
and logs in once the network is back.

A backup without a signature, from before kiwi-server signed them, is not opened from
another machine or an offsite storage. Save the file and restore from it. In an offsite
storage it is in the folder `network`.

The phone becomes a controller of the network. If the network has a controller with
the same name, for example this phone from before, choose another name.

A restored network changes no machine until you press *Publish network* on Overview.
The backup also brings back controllers that you removed after it was made, for example
a lost phone. Kiwi lists them before it publishes: untick those. 

If the network has accounts, somebody first has to say whose phone this is. Press *Open
control page*. The page opens inside Kiwi. Log in with the network password. Where admins
log in with accounts, use yours, or while the accounts app is not back yet: *Can't log
in?*, then *Recovery key*. Under *Controllers*, open this phone's menu and set its person.
The phone may still wait for the accounts app to say which role that account has: up to
ten minutes after that app is back.

## Finish on Overview

*Setup steps* on *Overview* lists what is left, one button each. Before the first
machine is set up, Overview also asks you to put the phone on the VPN. Do that first:
afterwards the control page opens on the VPN only.
