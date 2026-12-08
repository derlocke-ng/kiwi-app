# kiwi-app

The Android app of the Kiwi Network: everything the control page and the kiwi-server desktop app
do, from a phone. It is a front end for the network's control node, not a second kiwi-server.

## Read first

- [kiwi-server](https://github.com/derlocke-ng/kiwi-server): `README.md`, `docs/using.md`,
  `docs/control.md` (the control page, feature by feature), `docs/design/controllers.md`
  (how a computer joins and syncs).
- The control page is the spec: `lib/kiwiserver/web.py`. The desktop app: `gui/kiwi-server-gui`.
- What each of the three offers: `notes/REVIEW-page-parity.md` in kiwi-server. The Android app
  joins that table; a gap is written there, not left silent.

## How it works

- **A phone's one QR code** (kiwi-server's pull request 563, `docs/design/phone-vpn.md`):
  `#join=CODE&as=NAME&group=GROUP&vpn=CONFIG`. The app starts its VPN with the one-time
  config (`NAME-join`), joins through it, makes its own place (`POST /api/devices` with its
  public key, everything through the VPN), switches to it and takes `NAME-join` off. Without
  `vpn` (no master) it joins on the home Wi-Fi as before.
- **The phone is a controller**, like a second computer. It joins with the link or QR code from
  "Add a computer" (`POST /api/join`) and keeps its own age identity, wrapped by Android
  Keystore keys: of the store's kind (`pq` in `GET /api/ca`), classic X25519 or combined
  (ML-KEM-768 with X25519, age 1.3; kage has it). A store moved to combined keys forgets every
  computer but the one that moved it: the phone joins again. More shows the keys' kind and
  deletes the store from before the move (`/api/store`). The owner chooses what unlocks it: a password, fingerprint or face alone, the
  screen lock. To log in, it opens the challenge from `POST /api/controller/hello` and gets a
  token back.
- **It reaches the control node over the network's VPN** (WireGuard) and checks the certificate
  against the fleet's CA (`GET /api/ca`).
- **At home the control node answers at its LAN address** (the LAN's DNS gives it). From
  Android 17 on an app is kept off the local network until the owner allows it
  (`ACCESS_LOCAL_NETWORK`, shown as "Nearby devices"): the app asks before it joins or logs in.
- **The app finds the control node's name itself where the phone does not**: on some phones
  the resolver answers apps with a blank address for a name of the network while a browser
  finds it. `Lookup` in `core` then asks the DNS servers of the phone's networks directly. The
  connection is checked against the fleet's CA and the name whatever the address.
- **The control node does the work.** The app shows and asks: applies, updates, backups and logs
  run there as jobs.
- **The JSON API today:**
  - `GET`: `/api/status`, `/api/fleet`, `/api/fleet/revision`, `/api/activity`,
    `/api/hosts/{name}/logins`, `/api/jobs/{id}/log`;
  - `PUT`: `/api/fleet`;
  - `POST`: `/api/invite`, `/api/join`, `/api/join-me`.

  The app reads, with the controller's token: `GET /api/machines` (the fleet as
  `list --porcelain` gives it) and `GET /api/status` for Home, Machines and Services, and
  `GET /api/activity` for Activity (kiwi-server 2.190.0 and newer). A machine's page asks
  `GET /api/hosts/{name}/logins` for its logins and passwords (2.194.0 and newer; an older
  control node answers that only to the page's login, and the app says it is older than it).

  Actions run as jobs on the control node (`POST /api/jobs`, `GET /api/jobs/{id}` and its
  `/log`, `Jobs` in `core`): Apply, Preview, Check and Restart on a machine's page, Update
  everything under More; the job's screen follows its log, from Activity too.

  Settings (`/api/settings`): a machine's, from its page, and every machine's, from More; the
  form as the control page lays it out (the everyday groups open, the others folded to their
  title, "More settings" per group, a part's group only while the part is on, "Only what X
  sets itself", a search where there is much), Save or Save and apply (the job then followed). The control
  node checks every value; the app sends only what was changed.

  Who may reach what (`/api/access`): the VPN's groups, the linked networks and the home
  network's groups, each with what it may reach, changed and saved as the page does.

  Module sources (`/api/modules`): each at its version, a look for newer ones, update, add,
  remove.

  While the app is on the screen it listens to `/api/v1/events` and reads Home again when the
  control node says something changed. An emergency (`emergencies` in `/api/status`) is shown on
  Home with "I have it" (`POST /api/v1/ack`).

  Linked networks (`/api/federation`): who of each may come and the ways to the Internet;
  what is shared with each is under who may reach what. Linking a new one stays the page's.

  People's computers (`/api/clients`, orders `update` and `profile` by `/api/orders`, a join
  code by `/api/client/invite`) and an invite for another computer that manages the network
  (`POST /api/invite`, its link with a QR code, shown once).

  The Machines tab shows the control page's own table (`GET /api/machine-table?q=`, kiwi-server's
  pull request 554): grouped, sorted and filtered there, the masters first, each site with its
  machines (moved ones marked) and the desktops that report from it; the filter text is the
  page's (`state:` `site:` `part:` `role:`, a part of a name). An older control node: the app
  groups the machines itself, masters first, then by written site.

  A machine's page offers the firmware updates fwupd has for it (`GET /api/hosts/{name}/firmware`,
  kiwi-server's pull request 558), asked in the page's own words; the job installs exactly the
  updates shown (`at`). More has Controllers (`/api/controllers`): the computers that manage the
  network, Remove for any but this phone, and the page's steps for one lost or stolen (the
  `rotate`, `rotate-seed` and `rotate-ring` jobs, with how far each has come and "Leave X out").
  A machine's page also has Switch off, and Measure the MTU on a node.
  Moving its parts (`/api/hosts/{name}/move`, `/keep-ready`, kiwi-server's pull request 560): a
  part kept ready elsewhere with Switch, and Move a part… with the plan shown before Move it
  or Keep it ready instead. A problem shows the page's hint and the buttons the app has.

  More has Devices (`/api/devices`: list, add with its QR code, change, remove) and Accounts
  (`/api/accounts`: who waits, the people, invite codes, a new account). A code or a link
  the control node shows once is shown once, kept out of screenshots, and not kept.

  The phone's VPN asks `/api/devices` (2.213.0 and newer; a device by its name, with `GET` and
  `PUT`, from kiwi-server's pull request 506 on).

  kiwi-server has JSON endpoints for much more by now (settings, jobs, accounts, who may reach
  what, modules): read `web.py` before building a screen. Whatever the page still does only
  by form posts needs a JSON endpoint in kiwi-server first. Build it there, sharing one function with the page; never
  rebuild the logic in the app.

## Look: like F-Droid 2.0

- Kotlin, Jetpack Compose, Material 3, edge to edge, dynamic color with the kiwi green as the
  fallback, dark mode.
- A bottom bar with few destinations: **Home** (how the network is, what needs a look),
  **Services**, **Machines**, **More** (devices, accounts, who may reach what, backups,
  activity, settings).
- Without a network the app starts with three ways in: **Start a network** (the starter stick
  on a mini PC, its questions on its page, then this phone as controller; kiwi-server's
  `docs/design/starter.md`), **Join as controller** and **Use a network**, and the VPN.
  A `kiwi://` link (the control page's "Open in Kiwi app") goes straight into Join as controller.
- Home in the manner of F-Droid's Discover: horizontal rows of cards, a search field at the top.
  Detail pages have a big header and the main actions right under it.
- Short texts. The owner finds long ones tiring.
- Keep the project's words: master, node, control node, machine, fleet, apply, module,
  module source. Never use friendlier synonyms.

## The part for the people who use the network

The app has two parts. The admin's is a controller. The other is for the people who use the
network: a user is no controller, has no key and never asks the control node's API.

- **It reads the network's registry**: `GET https://status.<control node>/api/registry`, which
  asks for no login (kiwi-server 2.193.0 and newer; the fields are in its `docs/control.md`
  under "More computers"): the services with what they are for and whether they work, the
  game servers, the sign-up page, the game page, the status page.
- **A name is enough to find it**: a machine's name or its address on the LAN answers
  `/.well-known/kiwi` with a redirect to the registry. Only that lead is taken from it. The
  CA is taken from the status name on first use (`/api/ca`); everything after is checked
  against it.
- **Pages open inside the app** (`Web` in `ui`, a web view), the admin's services too: the
  phone does not know the fleet's CA, so the app checks a page's certificate against it and
  the name itself, and only for names of the network. Any other page goes to the browser.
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
- **Look on this Wi-Fi**: every address of the Wi-Fi's range (a /22 or smaller) that takes a
  connection on 443 is asked where `/.well-known/kiwi` leads; the networks found are offered.
  Only the lead is taken from a machine found this way.
- **Not there yet**: registration other than the network's sign-up page, files a page offers
  to keep.
- **On the admin's phone** the same view is under More, "For the people": the registry read
  from the status name beside the control page's, with the fleet's CA and without the token.

## The phone's VPN

The app carries the phone's VPN itself (kiwi-server, `docs/design/phone-vpn.md` and
`docs/design/two-masters.md`): no WG Tunnel, no WireGuard app. A phone has one VPN at a time.

- **One interface for all of it**: WireGuard (wireguard-go, the WireGuard app's own library)
  with an address in every master's mesh range and every master as a peer, as the one config
  says that `enroll` makes. `Wire` in `core` reads it; a line that would run a command is not
  read at all.
- **The control node makes the config; the app does not change it.** What goes through the
  VPN (the network only, or everything) is the device's setting there: the app asks for the
  change (`PUT /api/devices/{name}`) and takes the new config. `GET /api/devices/{name}` gives
  the config with a sum; a look after logging in tells whether it changed.
- **A controller puts its own phone on the VPN** (`POST /api/devices`), or takes over the
  place of a device that is there already. The phone makes its own WireGuard key (`WireKey`)
  and sends only the public half (`public_key`); the control node's config then has an empty
  `PrivateKey`, which the phone fills from what it keeps, for every config it takes later. Anyone else scans the device's QR code from the
  control page: the same config.
- **The one thing the app decides**: with everything through the VPN and the master it leaves
  through gone while another answers, "everything" moves to that one, and back when the
  config's own master answers again (`Wire.exitFor`, `KiwiVpn.watch`).
- **Kept apart from both parts**: `vpn/` in `app` and `Wire.kt` in `core` know nothing of a
  controller. It works with the app locked, and is reached from the start, the lock screen,
  the people's part and More. The config (it holds the phone's WireGuard key) rests sealed by
  an Android Keystore key that no lock of the owner's guards: the VPN is what leads to the
  control node, and comes up by itself.
- **On by itself**, where the owner sets it: on on mobile data and on any Wi-Fi that is not
  one of the network's sites, off at a site (`ByItself` in `core`). A site is where a machine
  of the fleet answers at an address inside that Wi-Fi with a certificate of the fleet's CA
  for the control page's name or any name of the network's domain (`Site`: a site without
  the control node has its own machines, its name server often one): what the Wi-Fi's name servers say for the name, those
  servers and the router are asked, over the Wi-Fi itself. A name server can be made to say
  anything, a certificate of the fleet's CA cannot be made: no Wi-Fi can talk the VPN off.
  `AutoService` watches the phone's networks, as a foreground service with its own note,
  because at home nothing else of the app is alive to notice the phone leaving.
- **A phone that blocks everything without a VPN** ("Block connections without VPN", on by
  default on GrapheneOS; no app can set or clear it): the running tunnel asks
  (`isLockdownEnabled`), the VPN's screen says what it means with the way to the phone's
  settings, turning it off asks first, and On by itself keeps it on at a site.
- **Not there yet**: AmneziaWG.

## Build

- Gradle with the Kotlin DSL and a version catalog.
- Free software dependencies only, no Google Play services: it should build for F-Droid,
  reproducibly. Choose an age implementation only after checking its licence and upkeep.
- No phone is at hand where the app is built. `container/gradlew :app:testDebugUnitTest -Ppictures`
  draws the screens with a made-up fleet into `app/build/pictures` (`PicturesTest`): look at
  them after changing a screen, and add a picture for a new one.
- The development PC is Fedora Atomic: build in a container with podman, not with SDKs
  installed on the host. `container/gradlew` is `./gradlew` in that container. GitHub Actions
  runs `./gradlew assembleDebug lint test` on every pull request. Every push to main
  is a release `v0.1.<number of commits>` with the signed APK (`release.yml`).

## Order

1. A skeleton that builds in CI: theme, the bottom bar, empty screens.
2. Join with an invite link, then log in.
3. Home, Machines and Services read-only, from `/api/status` and `/api/fleet`.
4. Actions, each with its JSON endpoint added to kiwi-server first.

## Rules

- No secrets in the repository: no fleet file, keys, invite links, passwords or addresses of
  real machines. The repository is public.
- No model names in repository files.
- Never push to main. Open a pull request and merge only when CI is green.
- Test against the test network's control node, never against the live network.
