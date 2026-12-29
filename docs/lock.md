# App lock

This is for phones that manage a network. Such a phone holds a controller key, and
whoever can use that key can manage the network. So Kiwi has a lock of its own. A
phone that only uses the network's services or its VPN has no such key and no lock.

## Choose what opens Kiwi

Open the menu with *More*, then *App lock and notifications*. One of two opens Kiwi:

| Choice | What it means |
|---|---|
| *Kiwi's password* | a password or PIN of Kiwi's own, with at least 6 characters or digits. It encrypts this phone's controller key. |
| *Android's protection* | the phone's screen lock: PIN, pattern, password, fingerprint or face. The phone needs one. |

You can change from one to the other at any time. Everything Kiwi keeps stays, and is
encrypted anew. With *Android's protection*, whoever can unlock the phone can open Kiwi.
If you remove the phone's screen lock, you have to join again.

Kiwi's password and the network password are two different ones. Kiwi's never
leaves the phone, so it opens Kiwi while the control node is down too.

### A fingerprint beside the password

*Fingerprint or face* is the quick way in when you use Kiwi's password. It is off until
you turn it on. Type your password or PIN once:

- after each restart of the phone;
- after a new fingerprint or face was added to the phone.

Then the fingerprint works again.

### Wrong tries

Five wrong passwords or PINs are free. Then you wait 30 seconds, and longer after
each further one, half an hour at most. Nothing is ever erased. Closing Kiwi,
restarting the phone or changing its clock does not make the wait shorter.
If the phone has no space left at all, Kiwi waits 30 seconds before it looks at a password.

This protects against somebody who holds your phone. Somebody who has full control of
its system (root) can get around the wait, and can try all PINs of six digits in a day
or two. Against that, use a real password.

## When Kiwi locks

*Auto-lock* says how long after you left Kiwi it locks: 1, 5, 15 minutes, an hour, a time
of your own, or *Never*. *At once* means when the phone's screen locks. It starts with
five minutes. Kiwi locks then, not only when you come back: the key does not wait in the
phone's memory. A download or a job you are starting is not cut off; Kiwi locks after it.

It also locks when you press *Lock now*, and when Android ended it in the background: its
key is never kept open, whatever *Auto-lock* says. A restart of the control node does not
lock Kiwi.

A password or a code you copied in Kiwi leaves the clipboard as Kiwi locks. Where Kiwi locked out of
sight, it can only do that when you open it the next time, because Android hides the clipboard from
apps that are not in front: until then the copy stays, and any app you open can paste it. From
Android 13 on, Android also clears the clipboard itself after a while. What you copied in
another app stays.

The VPN keeps running while Kiwi is locked. You can turn it on and off on the lock
screen. To replace it, take it off the phone or change *Auto-connect*, unlock Kiwi first.

## Block screenshots

*Block screenshots*, under *App lock and notifications*, keeps all of Kiwi out of screenshots and
screen recordings. It is off until you turn it on. The list of recent apps never shows a picture
of a Kiwi that has a lock. Screens that show a password, a code or a key are always kept out.

## If you cannot open it any more

Nobody can reset Kiwi's password. Your network loses nothing. Press *Join as controller again* on the lock
screen. This deletes the phone's controller key, and you need a new controller
invite: [Put a phone on the network](join.md#as-a-controller). Remove the old entry
under *Controllers* too.

## How the key is kept

The phone makes its controller key itself and never sends it anywhere. It is
stored encrypted, with a key in the Android Keystore, the part of Android that
guards keys, in the phone's own security chip where it has one. With *Kiwi's password*,
your password is needed as well. Android's backup
and its transfer to a new phone leave Kiwi out.

Some things have to work while Kiwi is locked, so its lock does not guard them. The
Android Keystore encrypts them, without your password: the VPN's config, a token that can only
ask whether something needs you, and the SSH key with which Kiwi looks for machines that wait
for unlock. The password of a disk is never among them.

Some networks use hybrid keys, which combine a classical and a post-quantum key.
Kiwi makes the kind its network uses. *Rekey to hybrid…* under *Controllers*
changes a network from classical to hybrid keys. Other controllers may have to join
again afterwards, and you get a new recovery key. Kiwi says both before it starts.
