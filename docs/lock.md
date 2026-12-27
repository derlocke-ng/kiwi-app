# App lock

This is for phones that manage a network. Such a phone holds a controller key, and
whoever can use that key can manage the network. So Kiwi has a lock of its own. A
phone that only uses the network's services or its VPN has no such key and no lock.

## Choose what opens Kiwi

Open the menu with *More*, then *App lock and notifications*. You can turn on one way or several;
any one of them then opens Kiwi. One has to stay on.

| Way | What it means |
|---|---|
| *Password* | a password of Kiwi's own, with at least 8 characters; the phone's PIN does not open it |
| *Fingerprint or face* | only these, not the phone's PIN; needs Android 11 or later |
| *Screen lock* | whatever unlocks the phone: PIN, pattern, password, fingerprint or face |

Kiwi's password and the network password are two different ones. Kiwi's never
leaves the phone, so it opens Kiwi while the control node is down too.

Kiwi also opens without asking when you unlocked the phone in one of these ways less
than 15 seconds before.

With *Screen lock*, anyone who knows the phone's PIN can open Kiwi. Choose one of
the others if you share the PIN.

When a new fingerprint or face is added to the phone, Android deletes the key
behind *Fingerprint or face*, and that way stops working. *Screen lock* stops
working when the phone's screen lock is removed. Set a password as a second way, or
you may have to join again.

## When Kiwi locks

- When it was out of sight for five minutes. It locks then, not only when you come
  back: the key does not wait in the phone's memory. A download or a job you are
  starting is not cut off; Kiwi locks after it. On a phone in deep sleep it can take
  a few minutes longer.
- When you press *Lock now*.
- When Android ended Kiwi in the background: its key is never kept open.

The lock screen says which of them it was. A restart of the control node does not
lock Kiwi.

The VPN keeps running while Kiwi is locked, and its screen can be opened from the
lock screen.

## Block screenshots

*Block screenshots*, under *App lock and notifications*, keeps all of Kiwi out of screenshots and
screen recordings, and hides it in the list of recent apps. It is off until you
turn it on. Screens that show a password, a code or a key are always kept out.

## If you cannot open it any more

Nobody can reset Kiwi's password. Press *Join as controller again* on the lock
screen. This deletes the phone's controller key, and you need a new controller
invite: [Put a phone on the network](join.md#as-a-controller). Remove the old entry
under *Controllers* too.

## How the key is kept

The phone makes its controller key itself and never sends it anywhere. It is
stored encrypted, with a key in the Android Keystore, the part of Android that
guards keys. For the way *Password*, your password is needed as well. Android's backup
and its transfer to a new phone leave Kiwi out.

Some networks use hybrid keys, which combine a classical and a post-quantum key.
Kiwi makes the kind its network uses. *Rekey to hybrid…* under *Controllers*
changes a network from classical to hybrid keys. Other controllers may have to join
again afterwards, and you get a new recovery key. Kiwi says both before it starts.
