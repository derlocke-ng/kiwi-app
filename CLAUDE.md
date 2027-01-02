# kiwi-app

The Android app of the Kiwi Network: everything the control page and the kiwi-server desktop app
do, from a phone. It is a front end for the network's control node, not a second kiwi-server.

## Read first

- [kiwi-server](https://github.com/derlocke-ng/kiwi-server): `README.md`, `docs/using.md`,
  `docs/control.md` (the control page, feature by feature), `docs/design/controllers.md`
  (how a controller joins and syncs).
- The control page is the spec: `lib/kiwiserver/web.py`. The desktop app: `gui/kiwi-server-gui`.
- What each of the three offers: `notes/REVIEW-page-parity.md` in kiwi-server. The Android app
  joins that table; a gap is written there, not left silent.

## How it works

- **A phone's one QR code** (kiwi-server's pull request 563, `docs/design/phone-vpn.md`):
  `#join=CODE&as=NAME&group=GROUP&vpn=CONFIG`. The app starts its VPN with the one-time
  config (`NAME-join`), joins through it, makes its own VPN peer (`POST /api/devices` with its
  public key, full tunnel), switches to it and takes `NAME-join` off. The answer says which masters loaded its key (`masters`, kiwi-server 543):
  the master it leaves through not ready, it stays on `NAME-join` ten seconds first (`Devices.waitsFor`). Without
  `vpn` (no master) it joins on the home Wi-Fi as before.
- **The phone is a controller**, like a second computer. It joins ("Join as controller") with
  the controller invite, link or QR code, from "Add controller" (`POST /api/join`) and keeps its
  own controller key (an age identity), wrapped by Android Keystore keys: of the secret store's
  kind (`pq` in `GET /api/ca`), classic X25519 or hybrid (ML-KEM-768 with X25519, age 1.3;
  kage has it). A secret store rekeyed to hybrid keys forgets every controller but the one that
  rekeyed it: the phone joins again. More shows the keys' kind and deletes the secret store from
  before the rekey (`/api/store`). The phone rekeys too (`/api/store/move`, which 2.338 serves too, `Rekey` in `core`,
  as the desktop app): it makes its new hybrid key and the new recovery key, shows that once
  (its last 8 characters typed back), sends only the public halves, the copy key and the control
  page password, keeps both of its keys until the control node says how it ended, and asks by the
  rekey's id when the answer got lost. The new key goes under every lock that is set (Kiwi's own
  password asked for where Kiwi was opened another way), and no lock changes while a rekey waits.
  A join waits for a yes from a device that is in (kiwi-server 953, `docs/design/controllers.md`: `waits` in
  `/api/join`, hello's 403 `waits` asked every 3 seconds, also when Kiwi was closed meanwhile (`joinHeldBefore`), `Fingerprint` in core): the phone shows its key's fingerprint,
  the device that is in Allow or Refuse, its answer with the fingerprint it showed (`Joins`, `JoinAskDialog`, a line at the top, `joining` in `/api/watch`).
  Kiwi's lock is one choice (the owner, 28 and 29 Dec 2026; Molly was the model): a password or PIN of its own, or the phone's screen
  lock; a fingerprint beside the password until the phone starts again (`Phone.finger`, bound to `BOOT_COUNT`: Android has no such key). Wrong
  tries are written down before they are looked at (`LockTries`), and nothing is ever erased. Every wrapped key has a Keystore key of its own,
  named in it; the old one goes only once the file is on the disk (`Vault.clean`). While locked the VPN goes on and off, no more. To log in, it opens the challenge from `POST /api/controller/hello` and gets a
  token back.
- **Joining is logging in** (kiwi-server after 2.450.0, its `docs/design/controllers.md`; `LoginJoin` in core, `LoginJoinScreens`): a phone that knows the
  network (left it: `known`; only uses it: `control` in the registry, "Manage this network") asks without a code (`POST /api/join` with `login`), its
  person logs in on the network's own page in Kiwi's web view (`/join/ID`), and it is in, or waits for a yes. Asked with hello and the request's ID every
  3 seconds. A name that is taken gives the next one, and the person's older phone goes only by their word (`OldPhoneDialog`). A cancel is looked after
  (`cancel` says whether it was let in all the same), a request left by a Kiwi that ended is given up before the next (`login-asked`), and a login page
  that lost its thread after a wrong password is begun anew (`lostThread`). An older control node: the invite, as before.
- **A closed secret store opens with one tap** (`StoreTap`, the same kiwi-server) where the network's admins have accounts and no network password: the control
  node's opening key comes encrypted to this phone's key; its purpose, the store and the number are checked, and only that key goes back, after a person's
  tap. `can: ["store-open"]` in hello says that this Kiwi can. A phone that made or restored its network keeps no id of the store: it asks at the tap.
- **Words of an exception are never a sentence for a person**: `KiwiException.words` is the control node's own, `detail` is for Details.
- **It reaches the control node over the network's VPN** (WireGuard) and checks the certificate
  against the network's CA (`GET /api/ca`). Joining, that CA is taken only if the invite's code
  names it by at least 32 hex digits of its SHA-256 (128 bits); the 8 of an older kiwi-server
  could be forged on the Wi-Fi where one joins, so such an invite is refused: make a new one.
  When kiwi-server rotates the CA (pull request 591) `/api/ca` shows a bundle (new, then old) and
  the machines' chains carry a cross certificate from the old CA: `CaBundle` in `core` takes the
  bundle, over a connection checked against the CA it trusts, only where it keeps a certificate
  trusted already (overlap, Finish, Undo) and a new CA in it has a cross certificate the trusted
  CA signed; after each login, every half hour and when the registry names another CA, for the
  session, the people's part and Auto-connect. The cross certificate is checked by `CrossPath` (Android's own check refuses the
  domain as kiwi-server writes it, with a dot). A chain still ending in the cross certificate after
  Finish counts up to the new CA. The background look (`Watcher`, every 15 minutes, no token) takes the
  bundle too: only a phone switched off through the whole overlap joins again.
- **At home the control node answers at its LAN address** (the LAN's DNS gives it). From
  Android 17 on an app is kept off the local network until the owner allows it
  (`ACCESS_LOCAL_NETWORK`, shown as "Nearby devices"): the app asks before it joins or logs in.
- **Where the VPN's path fails at home** (kiwi-server 711): after each login Kiwi asks
  `GET /api/control/where` for the control node's static LAN addresses and keeps them; `Lookup` gives
  them after the name's own addresses (alone where the name gives none), a connection to one is bound
  to the Wi-Fi (`LanSockets`), and TLS still checks the control node's name and the network's CA. From
  the LAN the control node takes a controller's token only. Where such an address is kept, the name is waited for 2 seconds
  only (`Lookup`, `NAME_WAIT_MS`): every master silent and Kiwi just started, the VPN's name server is silent too, and Kiwi
  stood at home and said that the control node does not answer (27 Dec 2026).
- **The app finds the control node's name itself where the phone does not**: on some phones
  the resolver answers apps with a blank address for a name of the network while a browser
  finds it. `Lookup` in `core` then asks the DNS servers of the phone's networks directly. The
  connection is checked against the network's CA and the name whatever the address.
- **When the control node itself waits at boot** (kiwi-server's `docs/design/unlock-kit.md`): after each
  login Kiwi gives the control node its own Ed25519 SSH key once (`POST /api/unlock/key`, sealed by a
  Keystore key, `KitStore`) and keeps the unlock kit (`GET /api/unlock/kit` when `kit.sum` in
  `GET /api/unlock` changes) as the age file it came as. Kiwi's lock opens without the control node:
  then `Session.Away` lists the kit's machines, looks whether each one's boot system waits (its host key
  on record) and sends Unlock disk itself (`DiskUnlock` in `core`, JSch): over the Wi-Fi, at literal
  addresses inside its ranges, the key exchange post-quantum and classic at once (ML-KEM-768 or sntrup761
  with X25519; no other), the password on standard input without a line end. Another key: nothing sent.
  Not on its LAN, or silent there: through each master over the VPN (kiwi-server's backlog 209, `tunnels` in the
  kit, `waysTo`), the same SSH session with the same host key, from the phone's address in that master's range.
- **A machine waiting for unlock is told by a notification** (the owner, 18 Dec 2026; kiwi-server 2.393.0):
  a login gets a watch token (`POST /api/watch`, `Watch` in core) that reads only `GET /api/watch`; `Watcher` asks
  every 15 minutes with Kiwi locked, one note per machine per wait, its tap opens the machine.
- **A PC or laptop that waits** (kiwi-server's 461, `waiting_pcs` in `/api/watch` and the stream; `Wait.pc`, `Wait.away`): told by a
  note and the line on top as a machine is, "Away from home" where it is; its tap opens `/desktops/NAME`. The control node alone opens
  it, so nothing is offered while that is silent. Away from home and Publicly available are the page's places.
- **A machine that waits at a new address** (kiwi-server 2.432, `docs/design/unlock-kit.md` "Allow once"; `AllowOnce` in core): while
  the control node is silent, the master the VPN goes through is asked over SSH (`allow` in the unlock kit, the phone's key for the
  boot systems, one command for each connection) who dials from an address no master knows, every 20 seconds; the master judges, Kiwi
  shows its words and asks before Allow once. Before a LUKS password goes through a master, `tunnel NAME` has to say safe
  (`Unlocked.NotSafe`). `Watcher` asks too (`lookAtDials`): one note per address. No `allow` in the kit: nothing of this.
- **The control page's address may change** (kiwi-server 2.433; `PageAddress` in core): `page` in hello's answer is followed once
  `/api/charge` answers there as `acting` with the network's CA, kept as `Membership.next` until then, and tried where the address
  before is silent. A phone that logged in nowhere between the change and the end of the former name heard none of it (the owner's own stood
  outside for good, 30 Dec 2026): so `Watcher` asks `/api/charge` for its `url` too (`heard`, no login), and where the name kept is gone the names
  the page may have by now are tried (`find`: `control.` and `control-spare.` under each domain above), each checked as the page itself, at the
  LAN address as well. Not found: `Problem.AddressGone`, never "does not answer". What is kept by the address goes along (`PageMoved`): put a new
  such thing there. The trial's part `renamed` renames the control page for real.
- **A slot of a place is Kiwi's to draw** (`PlaceSlots`, `placeSlot` in `KiwiApp`): one it does not know is a row
  that opens the page itself (left out until 30 Dec 2026, so that Logins… did nothing). Each is in one of `PlaceSlots`' lists; the trial (`net.py ways`) fails on a new one.
- **What goes on right now is one line under the header bar** (`NowBar`; the owner, 19 Dec 2026): a planned restart
  (`down` in `/api/status`, `/api/watch` and the stream's event `down`, sent before the control node itself goes),
  neutral and never a notification; a machine that waits (the stream's `waiting`) and a control node silent though
  nobody planned it, in the colour that asks for a look; a job started here and still running. While the control node
  is silent (`silent` in the view model) it is asked every few seconds, no other screen says so, and the line itself has
  Unlock disk as soon as a boot system of the kit waits: no screen is left for it (the owner, 20 Dec 2026). Another
  machine is unlocked there too, by the control node's job. The unlock list (`Session.Away`) is for Kiwi opened while the
  control node is away; it looks and logs in by itself.
  With Kiwi closed `Watcher` asks the boot systems itself then (`BootLook`, `BootPlaces`: no password in it).
  The control node's own restart is remembered over Kiwi's lock (`goingDown`), known at once where Kiwi asked for it,
  and the screen stays on while one waits (`KeepAwake`, ten minutes at most; the owner, 20 Dec 2026).
- **An unlock from the phone is written down** (`UnlockLog`; the owner, 20 Dec 2026): the control node is away while it
  happens, so Kiwi keeps machine, time, way and how it ended, and hands it over after the next login
  (`POST /api/unlock/done`, kiwi-server 2.4xx; kept until it is taken).
- **A closed Kiwi is told emergencies and what is odd** (kiwi-server 2.412: `emergencies` and `odd` in
  `GET /api/watch`; `Alert`, `AlertNews` in core): the control node's own short sentences, one note per key, two channels.
  A reset link somebody else made for this phone's person (key `reset-link:`, 2.460) is called Reset link, and its tap leads to Overview.
- **Notifications only where a person is needed** (the owner, 20 Dec 2026: "I don't want to be bombarded if something
  happens that should happen"). With Kiwi on the screen the end of what was waited for is a line and one vibration
  (`Notice.What.Back`); closed, a notification only with "More notifications" (More), a channel of its own. A new kind
  of notification that needs nobody goes there too.
- **What rests sealed is never replaced because it could not be read** (a review, 18 Dec 2026): `Sealer` opens the
  VPN, the phone's SSH key for the boot systems and the watch token. `SealBroken`: never again, so a new one may take
  its place; anything else (`Problem.KeptUnread`): not now, left as it is and asked again. Opening makes no Keystore
  key, unlocking makes no SSH key (`KitStore.kept`), and a join undoes only what it wrote (`KiwiVpn.restore`).
- **A token that ends** (ten minutes, a restart of the control node) is renewed with the key in memory
  (`ControlApi.renew`); Kiwi locks only where the control node refuses that. No answer, or a gateway's 502 while it
  starts, is `Problem.NoAnswer`: never an ended login, never an unknown phone. A 503 with `busy` (a job is running, kiwi-server
  1276) is asked again after its Retry-After, 30 seconds at most (`ControlApi.busy`). The stream's `gone` is only its own token run out:
  opened again it gets a new one (until 23 Dec 2026 Kiwi locked itself there after ten minutes on the screen). Unlocking, 3 seconds of silence show
  the unlock kit's machines while the login goes on (`awayMeanwhile`). The lock screen says why it asks (`Session.Why`).
- **A recovery key nobody wrote down** (`recoveryOpen`): Kiwi ended while it showed a new network's; it is kept nowhere, so Home
  leads to a new one. Where one is shown it has its QR code and Print… (`RecoveryPaper`, the key itself and nothing beside it), where one is
  asked for it is scanned or typed (`RecoveryKeyField`; its own checksum says when a character is wrong).
- **An emergency login belongs to a person** (kiwi-server 2.450, `emergencylogin.py`): where the network password is for emergencies only, opening the
  store with it, or a new password by the recovery key, answers `emergency`; without a name in it (a phone that belongs to nobody) Kiwi asks
  "Who are you?" (`nobodysLogin`, `nameEmergency` in core). Later is allowed: Overview keeps it, as the page.
- **What comes from outside is bounded** (a scan, 20 Dec 2026): `Tunnel` takes so many clients at once, each with
  seconds to say where it wants to go (any app on the phone can knock there); a shared file is read by `SharedRead`,
  one at a time, given up after ten seconds; a linked network's CA counts for no domain of the Internet
  (`PublicDomains`, the whole list; `home.arpa` stays private). The page's link for Android is an `intent:` that names
  Kiwi's package, with the invite in `?f=` (`Invite`): another app cannot take it, as it can a plain `kiwi://` link.
- **What the owner did has an end they see** (the owner, 19 Dec 2026): `Notice`, one line at the foot: Saved, Done, or
  a job started here and how it ended, its screen left or not.
- **What a form did is the control node's one sentence** (kiwi-server 1067): the redirect's address carries `answer=TOKEN`,
  the first read of it has `said`. `Places.send` takes it along at once (`Sent.Place.said`), the notice shows it, and no
  address Kiwi keeps has the token. An older control node: Saved or Done.
- **A question's switch is the page's** (`AskSwitch` in core; Restart now at Reinstall, Unlock it too at Reboot and Power on from kiwi-server 2.462): name, label and
  how it stands come with the button or its act; one that is `off` stands on and is sent once it is turned off.
  For several ticked machines its `when` names the field of a row it is for.
- **Files and Retry are the control node's word** (kiwi-server 2.411): a button's `type: download` (`Act.Download`; the
  network backup by its path from an older one) is saved where the owner says, fetched whole, looked at and read again
  before "Saved" (`saveFile`); a job's `retry` says what Retry and Skip run on and what is asked first, and
  `POST /api/jobs/ID/again` runs the same job. Without the field `Jobs.unfinished` decides. The page's Restore… leads to
  Kiwi's own screen (`/backups/NAME` is HTML only).
- **A role's refusal is no ended login** (kiwi-server's roles): 403 `{"error": "role", "needs"}` is told apart once, in
  `ControlApi.pastTheDoor`, for every question (`Problem.AdminOnly`, `OperatorOnly`); any other 401 or 403 locks Kiwi.
  `Me` reads `/api/me`: a phone whose person no admin has set yet waits and asks again.
  Updated to roles with its store closed, a control node knows nobody's role (kiwi-server 2.420): no role and `locked` in
  `/healthz` show Open secret store, and where `/api/store/open` is refused for the role the password goes to `/login`.
- **The spare control node** (kiwi-server's `docs/design/control-twice.md`): the network has two names for it,
  `control.DOMAIN` and `control-spare.DOMAIN`. A replaced one refuses with 409 `not-in-charge`; `ControlApi.whereItIs`
  sends the request to the other name once, only ever to that one (`Spare.sentTo`), and all that follows goes there. The
  control node silent for 20 seconds, `Spare.look` asks the other name: it took over, or it can ("Use NAME…", with the
  network password, `TakeOverDialog`). Only a person starts it.
- **The network password and the recovery key both lost** (kiwi-server 2.452, `CredentialReset` in core, `BothLostScreen`; the owner saw it on
  30 Dec 2026): an admin's phone asks, a day passes or another admin device confirms, then that phone sets both. With the store closed the
  control node says `closed`, and only then the phone's own controller key goes along, the one case in which it leaves the phone: `single` in
  `ControlApi.call`, once for one tap, nothing repeats it, only to a control node its CA proves. A lost answer is asked after, never sent again.
- **Somebody leaves** (kiwi-server 2.452, backlog 742): Offboard and Enable single sign-on are the page's places; `-` is Nobody, an empty value
  Not theirs, a switch that is off is not sent, and one that goes `with` another stays on while that one is (`SheetState.turn`).
- **A page that is no place is Kiwi's own screen** (23 Dec 2026): the control page leads to folds and to pages of HTML only, which Kiwi
  got as nothing at all or as "older than Kiwi". `openPlace` takes them: `/hosts/NAME#rebuild`, `#remove`, `#move` and `/hosts/NAME/move`
  (`machineOwn`), `/recover` (a forgotten network password, `Recovery` in core), `/controllers/recovery`, `/controllers/move`,
  `/machines/add`, and the form `/accounts/erase/list`. A new page in `web.py` drawn without `shared_place` needs its line there. `net.py ways` (the emulator's
  trial) follows every button and fails on one to nowhere. `X-Kiwi-Own` tells the control node what only a newer Kiwi can show.
- **A word after every action** (kiwi-server's backlog 233): one short sentence goes by at the foot (`Notice`, the page's own
  too, `Sent.Said.passing`); what went wrong stays on the page and is brought into sight.
- **What is sent goes over a connection of its own** (`ControlApi.sender`, 22 Dec 2026): a kept one may be closed in that
  moment, or lead over a network the phone left, and nothing is sent twice. An exception's words stand behind Details
  (`Detail` in `JoinScreens`), the control node's own do not.
- **No walls of text, no raw links** (the owner, 22 Dec 2026: "nobody will read that properly"; the bar is the best user
  experience of any such tool). Look at a screen with real data on an emulator before it goes out.
- **What a locked Kiwi leaves behind** (29 Dec 2026): no picture in the list of recent apps while it has a lock
  (`Screenshots.behindLock`), and only its own secret leaves the clipboard (`forgetCopied`: a mark in the clip's description, never
  its contents). A new secret is copied with `copy`, never by hand.
- **Screenshots**: `KeepOutOfScreenshots` where a secret is shown, and the owner's own switch for all of Kiwi (More).
  Never set or clear the window's flag elsewhere: one secret closing would open the window for another.
- **The control node does the work.** The app shows and asks: applies, updates, backups and logs
  run there as jobs.
- **The JSON API today:**
  - `GET`: `/api/status`, `/api/fleet/revision`, `/api/activity`,
    `/api/hosts/{name}/logins`, `/api/jobs/{id}/log`;
  - `POST`: `/api/invite`, `/api/join`, `/api/join-me`.

  The app reads, with the controller's token: `GET /api/machines` (the network as
  `list --porcelain` gives it) and `GET /api/status` for Home, Machines and Services, and
  `GET /api/activity` for the audit log (kiwi-server 2.190.0 and newer). From kiwi-server 585 the
  Audit log is the page's, by day with its filters (`GET /api/timeline`), and a machine's page
  opens its own (`GET /api/machines/{name}/history`, with what the machine remembers itself). A machine's page asks
  `GET /api/hosts/{name}/logins` for its logins and passwords (2.194.0 and newer; an older
  control node answers that only to the page's login, and the app says it is older than it).

  Every job has its words (`actionLabel`, `JobWordsTest` holds kiwi-server's list; 36 showed a raw name as their title until 1 Jan 2027).
  Actions run as jobs on the control node (`POST /api/jobs`, `GET /api/jobs/{id}` and its
  `/log`, `Jobs` in `core`; kiwi-server 648: each machine's part (`summary`), why it stopped with Retry and
  Skip (`POST /run`), Stop while it runs (`POST /api/jobs/{id}/stop`, kiwi-server 676), the log only as chosen: errors, changes or all; a count while the control node restarts): Apply, Preview, Check now and Reboot on a machine's page, Update
  network under More; the job's screen follows its log, from the audit log too.

  Settings (`/api/settings`): a machine's, from its page, and every machine's, from More; the
  form as the control page lays it out; every machine's is named Network settings, the fleet file's `defaults:` (the everyday groups open, the others folded to their
  title, "Advanced" per group, an app's group only while the app is on, "Only what X
  sets itself", a search where there is much), Save or Save and apply (the job then followed). The control
  node checks every value; the app sends only what was changed. A nested block (`object`: Tagged VLANs, a module's sites) is shown
  and sent as the page's own YAML (`text`, `inherited_text`; kiwi-server after 2.447); an older control node gives none: seen only.

  Access rules (`/api/access`): the groups, the linked networks and the LAN groups, each with what it may reach, changed and saved as the page does.

  Module sources (`/api/modules`): each at its version, Check for updates, update, add,
  remove.

  While the app is on the screen it listens to `/api/v1/events` and reads Home again when the
  control node says something changed. An incident (`emergencies` in `/api/status`) is shown on
  Home with "Acknowledge" (`POST /api/v1/ack`). A network restored from a network backup waits
  (`restored` in `/api/machines`, kiwi-server 603): Home says so first, in the page's words, with
  Publish the restored network, asked first (`POST /api/restored/publish`).
  A closed secret store (after a reboot or an update; `locked` in `GET /healthz`) is said on Home,
  Machines and Services, with Open secret store: the network password asked in Kiwi
  (`POST /api/store/open`, kiwi-server 626; older: the page's login inside Kiwi). Opening it with the
  phone's own key, nothing typed, waits for kiwi-server's design.

  Linked networks (`/api/federation`): the allowed IPs of each and the exits;
  what is shared with each is under access rules. Linking a new one is + → Linked network.

  A master that was not told of a new device (`said` in `POST /api/devices`, `/api/add` and a setup or adopt job,
  kiwi-server 2.444) is the control node's sentence: a warning on Add's result and the job, a line at the foot.

  Desktops (`/api/clients`, orders `update` and `profile` by `/api/orders`, an enrolment
  code by `/api/client/invite`) and Add controller, a controller invite
  (`POST /api/invite`, its link with a QR code, shown once).

  The Machines tab shows the control page's own table (`GET /api/machine-table?q=`, kiwi-server's
  pull request 554): grouped, sorted and filtered there, the masters first, each site with its
  machines (moved ones marked) and the desktops that report from it; the filter text is the
  page's (`state:` `site:` `part:` `role:`, a part of a name). An older control node: the app
  groups the machines itself, masters first, then by written site.

  A machine's page offers the firmware updates fwupd has for it (`GET /api/hosts/{name}/firmware`,
  kiwi-server's pull request 558), asked in the page's own words; the job installs exactly the
  updates shown (`at`). More has Controllers (`/api/controllers`): the phones and computers that
  manage the network, each but this phone with Lost or stolen… and Remove… in its ⋮; Lost or stolen…
  opens Rotate keys, a screen of its own as the page's `/controllers/lost` (the `rotate`, `rotate-seed`
  and `rotate-ring` jobs: SSH keys, service secrets, Tang keys, with how far each has come and "Skip
  X", then the network password, `/api/control/password`), then the CA certificate (Rotate…,
  another kind in its ⋮, Finish now… or what it waits for, Undo…) and the masters' WireGuard keys
  (Announce, Switch now… or Cancel…, Finish now… or Back…, the devices to update): the `rotate-ca`
  and `rotate-wireguard` jobs, kiwi-server 591. Controllers shows "Rotate keys · Under way" only
  while a rotation waits or the CA or a master's key is under way; no group for a lost controller. And the SSH CA
  (`/api/sshca`: every network makes its own; sign a key for some days, the certificate shown to copy, not kept);
  the Audit log has Close the secret store now (`/api/store/close`), kiwi-server 585.
  A machine's page also has Power off, and Measure the MTU on a node, and in its ⋮ Reinstall over the
  network… (`/api/machines/{name}/netboot`, kiwi-server 594): asked in the page's words with "Restart
  it now", greyed with the control node's reason where it cannot be; while it waits, its line on the
  Overview with Cancel.
  Moving its apps (`/api/hosts/{name}/move`, `/keep-ready`, kiwi-server's pull request 560): an
  app on warm standby elsewhere with Switch over, and Move an app… with the preview shown before
  Move it or Warm standby instead. A problem shows the page's hint and the buttons the app has.

  One Add (`/api/add`, kiwi-server 563): the + on Home opens one menu of what can be added;
  Smartphone or PC asks what it is first, then its name, its Group (with what it may reach) and
  Controller; what comes back is shown once. Controllers lists the invites out (`/api/invites`)
  with Withdraw. Without a master (no VPN, `groups` empty) no group is asked, a phone is a controller or nothing, and a desktop is
  sent with `vpn: false` (until 31 Dec 2026 nothing at all could be added there). Person may end with *New account…* (kiwi-server
  2.454, given only to who says `X-Kiwi-Can: new-account`, as Kiwi does with everything): its fields by their `when` (a controller's role right under the switch), sent instead of a
  person; the reset link comes this once, also with an error where the account was made and the device was not (`AccountMade`). A machine's rarer actions (Apply again, Reboot, Power off, the MTU) are in its ⋮.

  Provisioning (kiwi-server 577): + → Machine runs the control page's Add a machine form as
  kiwi-server gives it (`/api/machines/add`: kinds, ways, fields), sends each way where the page
  does (take-in, adopt, routers, add; a password only in that body), signs in at netcup and
  lists its servers (`/api/hosters`). A machine's page has its install media: made, dropped, and
  downloaded into the phone's Downloads (resumed where it stopped, its SHA-256 checked before it
  shows) for EtchDroid to write. A board's Image ready (kiwi-server 1255), on its page and on its setup step, is fetched the same way. Its Write card… (kiwi-server 2.444) is the page's place `/hosts/NAME/card`: a card in a reader of a machine of the network, written there by the job `card`. No VMs yet (kiwi-server has none).
  A running Debian machine or board taken over with its password (`adopt`): the job ends with `host-key-new` where nobody compared its SSH host key yet, nothing
  sent to it so far; Kiwi asks (`AdoptKey`, `AdoptKeyDialog`) and sends the form again with the fingerprint looked at. Another key: asked anew, never by itself.
  The form with its password waits in memory only, and goes with the answer, the screen and the lock.
  A desktop's page (from its row) has its install media the same way and how it is installed
  (`/api/desktops/{name}/install`; a password only typed anew, never shown). + → App picks the
  machine, then its settings. Kiwi joins with `client: kiwi-app`, so Controllers says what it is.
  + → Linked network: this network's link file shared by the phone's share sheet, another's
  taken from a file or pasted (`/api/federation/invite`, `/accept`, kiwi-server 583); a desktop's
  ⋮ has Remove… (`DELETE /api/desktops/{name}`).

  More has Devices (`/api/devices`: list, add with its QR code, change, remove) and Accounts
  (`/api/accounts`: sign-up requests, the people, invite codes, New account). A code or a link
  the control node shows once is shown once, kept out of screenshots, and not kept.

  The phone's VPN asks `/api/devices` (2.213.0 and newer; a device by its name, with `GET` and
  `PUT`, from kiwi-server's pull request 506 on).

  kiwi-server has JSON endpoints for much more by now (settings, jobs, accounts, access
  rules, modules): read `web.py` before building a screen. Whatever the page still does only
  by form posts needs a JSON endpoint in kiwi-server first. Build it there, sharing one function with the page; never
  rebuild the logic in the app.

## Look: like F-Droid 2.0

- Kotlin, Jetpack Compose, Material 3, edge to edge, dynamic color with the kiwi green as the
  fallback, dark mode.
- **Where things are is kiwi-server's `lib/kiwiserver/areas.py`**, which the control page and
  Kiwi Server read too: the bar is its first three, **Overview** (Home until kiwi-server 2.416; the code
  still says home), **Machines**, **Services**, then **More** with Activity, then the rest under their groups and words
  (Network: Devices, Accounts, Access rules, Linked networks; Recovery: Backups, Recovery plan, Disk unlock;
  Administration: Controllers, Network settings, Module sources, Compliance, Help), each with its line drawing (`AreaIcons`, made from its `ICONS`), and
  this phone's own after (its VPN, the service directory, Kiwi's lock). The + menu is its
  `ADD`, a machine's ⋮ its `MACHINE_MENU`. Every area is a place (below); of a control
  node from before places Recovery opens as the page itself, in Kiwi. Who knows the page or Kiwi Server finds it here.
- Actions look like buttons (filled, tonal or outlined), never like plain text; a row that
  leads on has its chevron, one that opens outside its arrow out; a fold has its chevron.
  A row with a switch turns by a tap anywhere on it (`Modifier.turns`, `SwitchRow.kt`), as in the phone's settings.
- Without a network Kiwi starts with **Scan a QR code**, one camera for every code of a Kiwi network (`Scanned` in core,
  `ScanAny`): whoever was handed one need not know which way it belongs to. Under it the ways without a code: **Start a network** (the starter stick
  on a mini PC, its questions on its page, then this phone as controller; kiwi-server's
  `docs/design/starter.md`), **Join as controller** and **Use a network**, and the VPN.
  A `kiwi://` link (the control page's "Open in Kiwi app") goes straight into Join as controller.
- **A lost network comes back from the phone** (`RestoreNetwork`, `FirstRun.restore`; `POST /api/setup/restore`, after kiwi-server
  2.421.0): on a first machine, from its network backup and recovery key. What is refused is known by `reason` (`RestoreRefused`); the
  phone's key is made anew where the network's keys are of the other kind. No role after it: the network password says whose phone it is.
  Or the first machine fetches the backup itself (kiwi-server 2.449, `RestoreFetched`, `FirstRun.restoreFrom`): from another machine of
  the network (`/api/setup/fetch`, its password stays) or the offsite storage (`/api/setup/offsite`, a new password). An SFTP server's host
  key is compared by a person before anything secret is sent. Both kinds of the phone's key go along (`PhoneKeys`), so it is fetched once.
  It takes minutes: a connection that breaks is no failure, Kiwi asks how it ended (`cameBack`). A backup without a signature opens from a file only.
- **Every area is the control page's place** (kiwi-server 632): a place path asked with
  `Accept: application/json` answers ui.py's place ({key, title, sub, back, hero, tabs, menu, parts}) with
  `acts` (what each `do` and `go` is on the page: {href}, {post, fields, confirm}, {copy}, {get}, or null:
  left out). `Places` in `core`, `PlaceView`/`PlaceScreen` draw it in libadwaita's look as the page does
  (groups with boxed lists, rows, tiles, tables, forms, sheets, a machine's hero and tabs); a button
  posts the page's own form with the controller's token (`POST /api/act` for a `do` not in `acts`), a
  redirect to `/jobs/ID` is followed as the job. The page on the screen follows every change (`followPlace`, at most every four
  seconds), but not under what a person typed or switched in a form (`PlaceHands.typing`) or was just asked. Kiwi's own stay: adding (its pages with steps),
  Settings (until `pages` is drawn), the VPN, the lock, the service directory, Kiwi's cards above Home.
  A control node from before: Kiwi's screens below. A tab always opens at its start; every screen
  opened from a tab has a back bar. One menu, the page's More: opened by More in the bottom bar and
  by the kiwi at the top left, over the screen (every area from `/api/areas` under its group, then this
  phone's own); a place's tabs and filters switch in place; a wheel only after a pull. One header bar
  (`TopBar`): the kiwi (the menu) or back, the shown screen's title and line and its buttons (`ScreenBar`; a screen of
  Kiwi's own says its title with `Title`, which stands large on the page only where there is no bar):
  search, +, ⋮ with Check now; no bar of a place's own under it.
- **A backup opened** (kiwi-server 2.457, backlog 604; `OpenBackup` in core, `BackupScreen`): Backups → Open backup → an app's files, folder by folder, also with the
  machine gone; ticked ones come into Downloads, one as it is, more as one ZIP. Offered only to who says `files` in `X-Kiwi-Can`. Its folders' names stay in memory (`BackupLook`:
  the route says none, the lock forgets them), a file is written where the person wants it and nowhere else, and one that broke off is deleted. Never through `saveFile`, which uses the cache.
- **Long lists are kiwi-server's to cut** (its `ui.long_lists`, backlog 396): every place is read with `lists=1`: a search from nine rows on, 50 rows, Show 50 more,
  what needs somebody on top; the map has a box for each site. How a list is looked at (`Places.looks`: `q-LIST`, `n-LIST`, `q`) is the screen's own and goes with
  every read of it. In a form the rows not shown come as hidden fields, and what was changed before a search is sent in their place (`SheetState.aside`): never drop either, or a
  Save takes access away that nobody touched.
- **A changed form's Save stays at the foot of the screen** (`LocalFoot`, as the page's `.adw-dirty`), over the list and above the keyboard. An answer that comes
  after its screen was left leads nobody away (`here` in `PlaceScreen`): a refusal is said at the foot of whatever is looked at then (`PlaceWays.late`).
- **The network's name** (kiwi-server 2.454, `network` and `node` in `GET /api/control/where`, `Controller.where`): Overview's title and the menu's
  heading, the control node's name under it; no name, as before. Only while logged in, never on the lock screen, kept nowhere.
- **Home, Machines and Services are the control page's on a phone** (the owner, 12 Dec 2026: "can
  you just copy the webui?"), from kiwi-server 612: `GET /api/home` (its first sentence, the tiles,
  Services down, Problems with the page's buttons, the network map, the Network card, Shortcuts),
  `GET /api/services` (tiles, each machine's services with Up, Down or Pending, Tor, uptime, ⋮) and
  the Machines table's rows (`tags`, `backup`). The page's header bar: Check now (`POST /api/check`,
  kiwi-server 2.341.0; older: read again), the title and "checked …", then search and the +. Kiwi draws what comes (`Pages` in `core`, `PageScreens`);
  a page path leads to Kiwi's screen for it (`kiwiRoute`), else the page inside Kiwi; a button
  Kiwi has no way for is left out; Mute is `POST /api/hosts/{name}/quiet` (kiwi-server 614). Kiwi's own stay above: the restored
  banner, incidents, changes not applied, setup steps. An older control node: Kiwi's own Home
  (F-Droid's Discover rows) and Services. Search is its own screen: results while typing, recent
  searches. A machine's page shows Apply as its main button only when the control node lists it
  as `changed`.
- A network can be made from the phone: the first machine (the starter stick) asks its questions
  through `/api/setup` (kiwi-server 564), pinned to the certificate its screen's QR code names
  (`#fp=`); a screen lock is asked for first (the phone's key rests behind it), the setup code before the
  other questions where the machine can check it alone (`POST /api/setup/code`; an older one checks it
  as the network is made, and Kiwi has it typed again there); the phone is its first controller, at the
  first machine's address until the page moves onto the VPN. Before that machine is set up, Home has this
  phone put on the VPN (`phoneVpnBefore`). This phone goes into a group that opens the
  control page (`AddChoices.ownGroup`), not the network's usual one (`family`: the apps only); Set it up asks
  first while the phone is not on the VPN (kiwi-server 2.366 says so itself, `reach`). A machine just installed
  knows no time zone, keyboard or language: the phone's stand as the defaults (`FromPhone`).
  Which apps a machine runs is one picker (`AppPicker`, `AppCatalogue`), as Kiwi Server's: a preset says
  where the ticks start, then any app by category; for the first machine (`GET /api/setup?apps=1`,
  `this_apps`) and for Add machine. Only the owner's own ticks are sent. Then Home shows the control page's setup steps (`/api/steps`, kiwi-server
  567: its words and buttons as given); when the first machine's page moves (`moves_to`), the
  phone logs in there with its key and keeps that address.
  Detail pages have a big header and the main actions right under it. A machine's page has
  Kiwi Server's tabs: Overview, Services (open one, its logins, its containers), Settings,
  Backups (with its apps kept ready or moved), Audit log; Settings and the Audit log are pages
  of their own.
- Short texts. The owner finds long ones tiring. kiwi-server's `docs/design/look.md` ("Words") sets the
  limits: a button, tab, menu entry or field label at most 30 characters, everything else of Kiwi's own at
  most 80 (`ShortTextsTest` fails on more). What does not fit goes into the docs.
- Keep the project's words: master, node, control node, machine, network, apply, module,
  module source, app. Never use friendlier synonyms. One name per thing, the same as the control
  page's; the state words are OK, Warning, Critical, Unreachable, Pending. What runs on a
  machine (Nextcloud, Pi-hole…) is an app; our own three are always named: Kiwi (this one),
  Kiwi Server, Kiwi Agent. Traffic through the VPN: Full tunnel or Split tunnel.

## The part for the people who use the network

The app has two parts. The admin's is a controller. The other is for the people who use the
network: a user is no controller, has no key and never asks the control node's API.

- **It reads the network's registry**: `GET https://status.<control node>/api/registry`, which
  asks for no login (kiwi-server 2.193.0 and newer; the fields are in its `docs/control.md`
  under "More computers"): the services with what they are for and whether they work, the
  game servers, the sign-up page, the game page, the status page.
- **A name is enough to find it**: a machine's name or its address on the LAN answers
  `/.well-known/kiwi` with a redirect to the registry. Only that lead is taken from it. The
  CA is taken from the status name (`/api/ca`) only where it fits the mark in the network's QR code
  (`https://status.HOST/#use=MARK`, `UseCode`), or once a person compared the mark (`Visitor.ask`, then `use`; the
  owner, 20 Dec 2026): nothing is kept before. Everything after is checked against it.
- **Pages open inside the app** (`Web` in `ui`, a web view), the admin's services too: the
  phone does not know the network's CA, so the app checks a page's certificate against it and
  the name itself, and only for names of the network. Any other page goes to the browser. A first machine's page has no name yet:
  it opens in Kiwi too, at its address, by the certificate the phone compared (`pinnedAt`, `isPinned`; 31 Dec 2026).
  Android's web view has no passkeys for a private domain: Kiwi hears that a page asked for one (`WebPasskey`) and says so.
  The web view finds addresses with the phone's resolver, which has the same trouble as the
  app had: so the network's names go through `Tunnel` in `core`, a `CONNECT` proxy on the
  phone itself that finds them with `Lookup` and passes the secured bytes along untouched.
  For pages every DNS server of the phone's networks and its resolver are asked, and an
  address inside a network is tried first: a name outside the private domain has one there
  (from the network's own DNS and the VPN's) and one on the Internet (from every other). The keyboard does
  not squeeze a page: it keeps its height and is lifted to the field being typed in.
- **Kept apart**: `Registry.kt` in `core` and `ui/people` in `app` know nothing of
  `Controller`, `Phone` or `ControlApi`'s token. Keep it so.
- **A service's own app** opens instead of its page where it is on the phone: the registry
  names it per service (`android`, kiwi-server 2.196.0). A registry that names another CA
  (`ca_mark`) than the one the phone took is not trusted.
- **Scan this Wi-Fi**: every address of the Wi-Fi's range (a /22 or smaller) that takes a
  connection on 443 is asked where `/.well-known/kiwi` leads; the networks found are offered.
  Only the lead is taken from a machine found this way.
- **A file a page offers to keep** (`PageFile` in core, `WebKeep`): Kiwi fetches it itself, with the page's cookies,
  checked as the page was (the network's CA, the name, names of the network only, a redirect too), into Downloads; a file
  the page made (`data:`, `blob:`) up to 16 MB. One line at the page's foot says how far, and Open. Another place's: the browser.
- **A page's Copy** (`WebCopy`): Android's web view refuses a page the clipboard, and most say "Copied" all the same. Kiwi copies
  for it: a page of the network, just touched; never reading.
- **Not there yet**: registration other than the network's sign-up page.
- **On the admin's phone** the same view is under More, "Service directory": the registry read
  from the status name beside the control page's, with the network's CA and without the token.

## The phone's VPN

The app carries the phone's VPN itself (kiwi-server, `docs/design/phone-vpn.md` and
`docs/design/two-masters.md`): no WG Tunnel, no WireGuard app. A phone has one VPN at a time.

- **One interface for all of it**: WireGuard (wireguard-go, the WireGuard app's own library)
  with an address in every master's mesh range and every master as a peer, as the one config
  says that `enroll` makes. `Wire` in `core` reads it; a line that would run a command is not
  read at all.
- **One address with every master** (kiwi-server 1066, `vpn_subnet` and `masters` in `GET /api/devices/{name}`; `OneAddress`
  in core, kept beside the config): the master in use carries the whole subnet, each its own address (`/32`), by which it is
  asked; names are asked there too, so a name has one address whichever master answers, and a connection outlives the move.
  `vpn_dns` (asked of kiwi-server, 22 Dec 2026) is one address where every master answers names: then nothing Android sees
  changes with the master, and `Engine.again` puts the new tunnel behind the interface that is there. Android ends every
  connection of an interface it replaces, the same address or not. Without `vpn_dns` the name servers change: as before.
  Tried on an emulator (22 Dec 2026): a master killed under a connection, 3.5 s until it goes on, nothing lost; the way
  back under a download, 0.4 s. A keepalive set makes wireguard-go shake hands before its socket is let past the VPN, and
  that is lost for 5 s: so `again` sets none and Kiwi asks the masters itself.
  The config's second range is for the plain WireGuard app. Where it does not fit the config: as below, by the ranges.
  In the unlock kit `boot` (one address through every master) takes the place of `tunnels`; both are read.
- **The control node makes the config; the app does not change it.** What goes through the
  VPN (split tunnel or full tunnel) is the device's setting there: the app asks for the
  change (`PUT /api/devices/{name}`) and takes the new config. `GET /api/devices/{name}` gives
  the config with a sum; a look after logging in tells whether it changed.
- **At home the site's gateway node carries the phone** (kiwi-server's `docs/design/pc-at-home.md`;
  `AtHome`, `Homing`, `NearAsk` in core): the VPN stays on, only its other end changes, so connections live on. Every ten
  minutes, away too, Kiwi asks `GET /api/device/near`, proven by a pre-shared key of its config and answered signed (it works
  with Kiwi locked): the gateway nodes with their LAN addresses, and a ticket for each master. In the LAN of one the node is tried at its own address
  while the masters still carry all, each master gets its ticket (TCP 51826, the one in use last), then the node is the only peer. It
  is left for the masters where the phone leaves the LAN or the node is silent for 5 seconds and answers neither of two pings (`HomeSilence`). Android is told
  nothing of it: `Wire.outer`, one name server (`vpn_dns`). Only with `vpn_subnet` and `vpn_dns`, known from a login.
  Auto-connect leaves the VPN on in such a LAN.
  Tried on an emulator against the test network (24 Dec 2026): home under 0.6 s, away 0.6 s, a silent node 8 s, no ping with
  the screen off. A socket opened on mobile data is Android's to close 30 s after Wi-Fi took over (netd marks it with that network).
- **Older Androids** are tried in the phone lab, not on GitHub: `tests/emulator` runs on 8 to 15 (27 Dec 2026). On 9 its tool reads no
  screen while a cursor blinks, so nothing can be typed there: the VPN's config is shared into Kiwi instead.
- **Android no longer allows Kiwi's VPN** (another VPN app took over; the first Android 14 forgets the yes at every start, for every
  app): told once by a note, until the VPN is up again (`VpnNote`). `PageNames` in core says which names a page may lead to, the
  tunnel's rule and the first page's alike: a rule of its own refused every linked network's service (until 27 Dec 2026).
- **Install at …** erases a server: its question's mark (`confirmed`, the step's own job) goes back with the answer, and the control
  node refuses an old one (400): the steps are read again, and only the owner's own press asks anew. An open question never changes
  under the finger (`SetupSteps`, `held`).
- **A key's switch that would cut devices off** (kiwi-server's 400 with the reason `switch-waits`): `SwitchWaits` in core, from
  `/api/jobs` and from the page's form alike; Kiwi names who has not fetched the new config and sends `switch-anyway` on a yes.
- **A master by a DNS name is followed** (kiwi-server's `docs/design/master-at-home.md`, backlog 476; `Follow` in core): while it
  is silent (the exit by `Answers`, another by its handshake) its name is asked every 10 s, through a master that answers, else at
  the DNS servers of the phone's own networks; another address goes behind the same interface (`Engine.moved`). An answer that holds
  the address in use changes nothing; a minute between moves. As kiwi-server's machine agent (`follow`). A name not found
  when the tunnel starts (a phone just started) leaves that master without an address, not the VPN off: it is asked at once.
- **The VPN back by itself** (after a start of the phone, an update of Kiwi): an older Android refuses to start a service out of sight,
  so Kiwi binds to it until the tunnel is up (`ServiceStart`; Android 8.0, 27 Dec 2026). The masters' names are looked for 10 seconds,
  by the clock and all at once (`Engine.found`): by tries it was 72 s without a VPN where one name was not found.
- **Removed on the control node** (`VpnSeen.removed`): every master silent (`quiet`), Kiwi asks for its own device once a
  minute, which gets through on the control node's Wi-Fi; its 404 is said on the VPN's page, with Add it again. `quiet` stays
  until a master answers, over a tunnel started anew too, and no way home is tried meanwhile.
- **A controller puts its own phone on the VPN** (`POST /api/devices`), or takes over the
  VPN peer of a device that is there already. The phone makes its own WireGuard key (`WireKey`)
  and sends only the public half (`public_key`); the control node's config then has an empty
  `PrivateKey`, which the phone fills from what it keeps, for every config it takes later. Anyone else scans the device's QR code from the
  control page: the same config.
- **The one thing the app decides**: with a full tunnel and the master it leaves through
  gone while another answers, the full tunnel moves to that one, and back when the
  config's own master answers again (`Wire.exitFor`, `KiwiVpn.watch`); the address in the new exit's range then leaves first, as kiwi-server's `exit_first`.
  Sent and nothing back (`Answers`: the tunnel's counters, every second while the screen is on, else 5) has every
  master asked at its name server, twice a second; 2 seconds of silence while another answers, and that one takes
  over: about 4 seconds in use, else the handshake's 3 minutes. What each is asked leaves from the phone's address in
  its range (`Wire.askable`): Android sends from the first address, and a master drops another range's.
  Nobody answers for 2 seconds while the phone is in use: the master may have started anew and lost the phone's session, which
  WireGuard alone notices after 15. wireguard-go cannot be asked for a handshake, so the same tunnel is started once more behind the
  interface that is there (`Engine.anew`; once each time the phone is taken up, else once a minute, never out of sight). The screen
  coming on sends the master one ping (`KiwiVpn.used`). Measured (the trial's part `idle`, 1 Jan 2027): 5 to 20 s before, 2 to 5 s after.
  A master that stops on purpose is left before it does (`Leaving`; kiwi-stack 0.9.85): with the screen on it is pinged
  every ten seconds, and only where no ping comes back is its name server asked `_kiwi-leaving.DOMAIN` (Pi-hole keeps
  each question for 91 days). The domain comes with a login and rests beside the config.
  `Engine` (Kiwi's own in place of the library's `GoBackend`, whose native functions it calls) starts the new tunnel
  before the old one goes: Android leaves a few milliseconds open, where it was 0.2 s. An update of Kiwi ends the
  tunnel: traffic goes past the VPN meanwhile unless Android blocks it, which the VPN's screen says.
  Names are asked of that master only until the exit goes back;
  with a split tunnel the same.
- **A master's key rotated** (kiwi-server 591): `GET /api/devices/{name}` says `vpn_next`
  (its address, old and new key) from Announce on; the app keeps both, asked at login and every
  half hour while it is open. A master so named without a handshake for 3 minutes awake and online
  (`Silence`: uptime, a validated network) takes its other key, as the agents do; a key that does not
  answer either waits twice as long, at most 15 minutes. The key followed is kept beside the config,
  never in it, and goes when the rotation does. The watch's look (`GET /api/watch?device=NAME`,
  kiwi-server 910) learns them with Kiwi closed too; it only adds (`Wire.learnt`), as no config comes with it: a login
  clears them. Only a phone that asked neither way between Announce and Switch needs a new config (the page lists it).
- **Kept apart from both parts**: `vpn/` in `app` and `Wire.kt` in `core` know nothing of a
  controller. It works with the app locked, and is reached from the start, the lock screen,
  the people's part and More. The config (it holds the phone's WireGuard key) rests sealed by
  an Android Keystore key that no lock of the owner's guards: the VPN is what leads to the
  control node, and comes up by itself.
- **The Quick Settings tile** ("Kiwi VPN", `VpnTile`) turns it on and off; where it cannot
  by itself (no config yet, Auto-connect, Android's consent, a phone that blocks everything
  without it) it opens the VPN's screen.
- **Shared into Kiwi** (the share sheet): a WireGuard config goes to the VPN's screen, a
  controller invite to Join as controller, another network's link file to + → Linked network.
- **Auto-connect**, where the owner sets it: on on mobile data and on any Wi-Fi that is not
  one of the network's sites, off at a site (`ByItself` in `core`). A site is where a machine
  of the network answers at an address inside that Wi-Fi with a certificate of the network's CA
  for the control page's name or any name of the network's domain (`Site`: a site without
  the control node has its own machines, its name server often one): what the Wi-Fi's name servers say for the name, those
  servers and the router are asked, over the Wi-Fi itself. A name server can be made to say
  anything, a certificate of the network's CA cannot be made. It can be relayed, though: a
  router that passes 443 on to a machine of the network it can reach (over a linked network, a
  public name) talks the VPN off. kiwi-server's `docs/design/phone-vpn.md` says the limit.
  Where the control page opens on the VPN only (kiwi-server's default: nginx answers 403 at home,
  `Problem.VpnOnly`, which is no removed controller and no ended login), Kiwi holds the VPN on at the site
  while it is open and lets go two minutes after it left the screen (`KiwiVpn.hold`, `release`).
  `AutoService` watches the phone's networks, as a foreground service with its own note,
  because at home nothing else of the app is alive to notice the phone leaving.
- **A phone that blocks everything without a VPN** ("Block connections without VPN", on by
  default on GrapheneOS; no app can set or clear it): the running tunnel asks
  (`isLockdownEnabled`), the VPN's screen says what it means with the way to the phone's
  settings, turning it off asks first, and Auto-connect keeps it on at a site. A split tunnel has no Internet
  then: Kiwi asks before changing to it (the owner, 18 Dec 2026).
- **Split tunnel, tried on an emulator** (22 Dec 2026, the owner asked): the Internet goes directly, the network and every
  name through the VPN; both masters gone, names fail and none is asked beside it; with Android's block no Internet at all.
  Six restarts let out 22 of 2300 packets for the network and 2 of 1000 DNS questions, in the 8 to 30 ms (once 0.2 s, on a
  busy PC) in which Android swaps the interfaces. Turning
  Always-on off in Android's settings ends the tunnel: `KiwiVpn.backFromAlwaysOn` brings it back.
- **Not there yet**: AmneziaWG.

## Build

- Gradle with the Kotlin DSL and a version catalog.
- Free software dependencies only, no Google Play services: it should build for F-Droid,
  reproducibly. Choose an age implementation only after checking its licence and upkeep.
- No phone is at hand where the app is built. `container/gradlew :app:testDebugUnitTest -Ppictures`
  draws the screens with a made-up network into `app/build/pictures` (`PicturesTest`): look at
  them after changing a screen, and add a picture for a new one.
- The made-up control node and lock of `core`'s tests are its test fixtures (`core/src/testFixtures`): the app's tests use them too
  (`SessionViewModelTest`: a session as the screens use it). What the control node never says there hides a fault: keep it honest.
- The development PC is Fedora Atomic: build in a container with podman, not with SDKs
  installed on the host. `container/gradlew` is `./gradlew` in that container. GitHub Actions
  runs `./gradlew assembleDebug lint test` on every pull request. Every push to main
  is a release `v0.1.<number of commits>` with the signed APK (`release.yml`).
- **Kiwi on an emulator** (`tests/emulator`, `emulator.yml`): a pull request labelled `emulator` is tried on a GitHub runner against
  a released kiwi-server: joined, the control node updated, one address while a master dies, split tunnel, the spare's takeover;
  beside it a lost network restored from the phone and its store opened by one tap once its admins have accounts (`trial.sh APK restore`), from its offsite storage (`restore-offsite`, `restore-webdav`) and from another machine (`restore-machine`), wrong passwords first and the connection cut;
  a master started anew while the phone lay idle (`idle`); every area in `areas.txt` and as a picture; every screen while the control node is silent, slow, busy, refuses the phone or
  shows another CA (`faults1`, `faults2`); what a locked Kiwi leaves behind (`behind`); the CA rotated while Kiwi is closed (`rotate`), a
  master's WireGuard key while it is out of sight (`rekey`), a node added with and without Use empty disk (`new-machine`), somebody offboarded whose app does not answer (`offboard`), Unlock it too at Reboot (`unlock-too`), a network backup
  with a warning and one that did not reach a machine (`network-backup`), reset links and who hears of them (`reset-link`), a running
  machine taken over, its SSH host key changed while Kiwi asks (`adopt-key`), or away from home with Kiwi ended (`rekey-missed`), a phone and a controller added in Kiwi and a new phone in by its one QR code, away from home (`add`: the one part whose master the control node logs in to). Red (`run.sh`): its summary says first whose it is, WRONG is Kiwi's, HARNESS
  the trial's own. Its network lives for one run: nothing of it is in the repository. Never on the
  development PC (its memory ran out on 19 and 23 Dec 2026).

## Order

1. A skeleton that builds in CI: theme, the bottom bar, empty screens.
2. Join as controller with a controller invite, then log in.
3. Home, Machines and Services read-only, from `/api/status` and `/api/machines`.
4. Actions, each with its JSON endpoint added to kiwi-server first.

## Rules

- No secrets in the repository: no fleet file, keys, invite links, passwords or addresses of
  real machines. The repository is public.
- No model names in repository files.
- Never push to main. Open a pull request and merge only when CI is green.
- Test against the test network's control node, never against the live network.
