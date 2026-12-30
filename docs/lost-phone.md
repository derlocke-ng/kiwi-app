# A lost or new phone

## A phone was lost or stolen

Do this from another controller, or from a browser that can open the control page.

1. **Take it off the VPN.** Under *Devices*, the phone's ⋮, *Remove…*. Its
   connection stops working at once.
2. **If it was a controller, remove it there too.** Under *Controllers*, its ⋮,
   *Remove…*. It can no longer open the network's secrets.
3. **Rotate the keys it knew.** Open *Recovery plan*, then *Rotate keys*. Rotate the SSH
   keys, the service secrets and, where there are any, the Tang keys. Change the
   network password if it was stored on the phone.

*Lost or stolen…* in a controller's ⋮ opens *Rotate keys* too. It does not remove
the phone: that is step 2.

Removing stops the phone from getting anything new. Rotating makes what it had
already seen useless. [Kiwi's lock](lock.md) gives you time for this, because the
controller key on the phone stays encrypted until someone opens it.

The passwords that unlock the machines' disks are not rotated. They are of use only
to someone who has the disk or is in your home network. What else stays is in
kiwi-server's
[Recovery](https://kiwi-network.eu/docs/server/kiwi-server/recovery/#a-controller-was-lost-or-stolen).

If the phone only used the VPN, the first step is enough.

## You have a new phone

Kiwi does not move with Android's transfer, because its keys never leave a phone.
The new phone joins like any other. While you still have the old one:

1. Install Kiwi on the new phone.
2. On the old one: **+**, *Smartphone*. Give the new phone a
   name of its own and turn *Controller* on.
3. On the new one: *Join as controller*, and scan the QR code. If it already uses the
   network, it can also [join with your account](join.md#with-your-account).
4. Check on the new phone that *Overview* opens.
5. On the new phone, remove the old one under *Devices* and under *Controllers*.
6. Uninstall Kiwi on the old phone, or reset it.

A phone that only used the VPN or the services needs a new QR code from whoever
runs the network, or *Use a network* again.

## The lost phone was the only controller

The control page still opens with its password, in a browser on a device that is on
the VPN in a group that may open it. From there, add the new phone as a controller
and remove the old one.

If no such device is left, you need the recovery key that was shown when the
network was made, and the network password. kiwi-server's
[Recovery](https://kiwi-network.eu/docs/server/kiwi-server/recovery/#the-controller-or-control-node-with-the-network-data-is-lost)
says how to get the network back with them.
