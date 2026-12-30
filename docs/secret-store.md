# The secret store and its password

## Open the secret store

The secret store holds the network's keys and passwords, encrypted. After the
control node restarts it can be closed, and Kiwi then says *The secret store is
closed*. Press *Open secret store* and type the network password.

Where the network's admins have accounts and there is no network password, an admin's
phone opens the store with its own key: one press on *Open secret store*, and nothing is
typed. The key stays on the phone. On any other phone, Kiwi says that an admin's phone or
computer opens it.

## The network password is lost

If nobody knows the network password any more, press *Forgot the password?* where Kiwi asks
for it to open the store. Kiwi then asks for the recovery key, which was shown when the network was made, and sets a new
network password.

## The recovery key is lost

Under *Controllers*, *New…* at the recovery key makes a new one: for one that is lost,
or that somebody saw. Kiwi shows it once and asks for its last 8 characters. The old
key then opens only the network backups made before.

## Both are lost

An admin's phone that is still in the network can set both anew. The network needs
kiwi-server 2.452.0 or newer. A network whose admins log in with accounts has no
network password, so there is nothing to set.

1. Under *More*, *Controllers*, press *Ask…* at *Credential reset*, then *Ask for new
   ones…*. Everybody who manages the network is told, and can stop it.
2. Wait 24 hours. The control node counts them only while it runs. It is ready at once
   if another admin device confirms it on its *Overview*. That device must have been
   an admin's in the network for at least 7 days, and it may be your own second one.
3. On the phone that asked, press *Show the new recovery key* and write it down. Type its
   last 8 characters and a new network password, then press *Set both*.

The old password and the old recovery key count no more. The old key still opens the
network backups made before.

If the secret store is closed meanwhile, nobody has a password to open it. The phone then
sends its own controller key to the control node, which opens the store with it and does
not keep it. Kiwi says so beside the button. This is the only case in which that key
leaves the phone.

If the connection breaks at the last step, Kiwi asks for half a minute how it ended. If it
cannot tell, it says so: keep the new key and the new password, and look again later.

If somebody else asked and you do not know why, press *Stop*, then remove that controller.
