# Open your services

A service is something you open on your network: Nextcloud, a photo library,
documents, a password manager. Kiwi lists them, says whether they work, and opens
them.

![The list of services, each with its state](images/services.png)

## Find them

- After *Use a network*, the list is Kiwi's main screen. Pull it down to check
  again.
- On a controller's phone it is under *More*, *Service directory*. *Services* in
  the bottom bar shows the same services by machine, with more for admins.

The card at the top says whether all services work. The number beside a service is
how much of the time it was reachable.

## Open one

Tap a service. It opens inside Kiwi. If its own Android app is on the phone, the
app opens instead, and the entry says *Opens in its Android app*.

The services of your network have certificates from its own CA, which browsers do
not know. Inside Kiwi they are checked against that CA, so you do not need to
install a certificate on the phone. Other apps, such as Nextcloud's, do their own
checking and may need it.

A link that leads out of your network opens in your browser.

A passkey does not work on a page inside Kiwi. When a page asks for one, Kiwi says so and
offers *Open in the browser*. That needs the certificate of your network's CA there.

## Get an account

Many services ask for a login. *Sign up* opens the network's page where you ask
for an account. Whoever runs the network confirms it, or gives you an invite code
beforehand. The button is there only if the network has accounts.

Admins find the passwords that were made with a service on the machine's page,
under *Services*, *Logins*. Showing one is written to the audit log.

## Let someone use the network

On a controller's phone, *Service directory* ends with *Use this network*: a QR
code and a code of eight groups. The other person presses *Use a network* in Kiwi
and scans it, or compares the groups. It gives no access to the control page and
holds nothing secret. After the network's CA certificate was replaced, show the
new one.

## Game servers

Tap a game server to copy its address, and paste it into the game. *Idle: starts
when someone joins* means that the server sleeps and wakes up when you connect.

## Forget the network

*Forget network*, at the end of the list, deletes the network from the phone with
everything its pages kept there, logins included. It does not delete your account.

## Files from a page

When a page of the network offers a file, such as a file in Nextcloud or an export, Kiwi
saves it in the phone's *Downloads* folder. A line at the foot of the page shows how far
it is, then *Open*. Kiwi checks the file's address as it checks the page: only names of
the network, with a certificate from the network's CA.

A file that the page makes itself, such as an export it builds in the browser, is saved
up to 16 MB. A file from a place outside the network goes to your browser.

## Limits

For many files, or for files kept in step, the service's own app is the better way.
