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
   installs itself, which takes about 15 minutes. Then its screen shows a QR code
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
6. **Write the recovery key down.** It is shown once. Type its last 8 characters to
   go on. Keep it away from the phone.

Stay in Kiwi until the network is made. If Android closes Kiwi on the way, you
answer the questions again.

If Kiwi was closed while it showed the recovery key, *Overview* says *The recovery
key is not written down*. Press *New recovery key* and write that one down.

The phone is now the network's first controller.

## Restore a network

If a network's control node is lost, you can bring the network back on a first
machine. You need its network backup (a file named `fleet-….tar`) on the phone, and
its recovery key. The starter stick must carry kiwi-server 2.422.0 or newer;
an older one restores on its own page only.

1. Do steps 1 to 3 of [Make the first machine](#make-the-first-machine).
2. In Kiwi, press *Restore a network*, then scan the QR code on the machine's screen.
3. Type the setup code, choose the network backup, and type the recovery key. An older
   backup (`.tar.enc`) opens with its backup passphrase instead.
4. Choose a new network password and press *Restore network*.

The phone becomes a controller of the network. If the network has a controller with
the same name, for example this phone from before, choose another name.

A restored network changes no machine until you press *Publish network* on Overview.
The backup also brings back controllers that you removed after it was made, for example
a lost phone. Kiwi lists them before it publishes: untick those. If the network has accounts, Kiwi first asks you to say on the control
page whose phone this is; the network password opens that page.

## Finish on Overview

*Setup steps* on *Overview* lists what is left, one button each. Before the first
machine is set up, Overview also asks you to put the phone on the VPN. Do that first:
afterwards the control page opens on the VPN only.
