# Kiwi beside the control page

Read only, 26 Dec 2026: kiwi-server main (74bae5ea) on its made-up network, every place of the menu and every ⋮ and +
entry, against Kiwi v0.1.586. Kiwi draws a place from its JSON (`Places`), so "same" means the place's own parts and acts.

## The menu

| Place | Kiwi | How |
|---|---|---|
| Overview, Machines, Services | same | places; Kiwi's own cards above Overview (store closed, restored, changes not applied, setup steps) |
| Activity, Devices, Accounts, Access rules, Linked networks | same | places |
| Backups, Recovery plan, Disk unlock | same | places |
| Controllers, Rotate keys, Module sources, Compliance, Help | same | places |
| Network settings, a machine's Settings | differs: Kiwi's own screen | draws the place's `pages` part (sections, groups, Documents for audits); saves by `/api/settings` |
| Find | same results | Kiwi's Search screen asks `/find` |
| (This phone: VPN, Service directory, App lock, About) | Kiwi only | the phone's own |

## ⋮ and +

| Entry | Kiwi | How |
|---|---|---|
| + (ten kinds, areas.py `ADD`) | differs: Kiwi's own steps | `/add`, `/machines/add` lead to Kiwi's add screens |
| A machine's ⋮ (`MACHINE_MENU`, Install media, Inspect) | same | acts: jobs, forms, places `/install-media`, `/inspect`, `/luks-new`, `/remove` |
| Rebuild…, Remove…, Move an app… | differs: Kiwi's own | `#rebuild`, `#remove`, `/hosts/NAME/move` are no place |
| Restore… (`/backups/NAME`) | differs: Kiwi's own | HTML only on the page |
| A desktop's ⋮ | same | acts |
| Accounts' ⋮ (Sign-up page, Import CSV, SCIM token, Erase deleted user) | same | places; the sign-up page in the browser |
| Forgot the password, Recovery key New…, Move the store | differs: Kiwi's own | `/recover`, `/controllers/recovery`, `/controllers/move` |

## Gaps

| Where | What Kiwi does | Whose |
|---|---|---|
| Compliance's Documents for audits (`/settings#documents`) | opens Network settings at its list, not the section | Kiwi |
| A desktop's Install settings (`?tab=settings#install`) | opens the tab at its top | Kiwi |
| Devices' CA certificate (`/api/client/ca?download=1`, `type: page`) | nothing comes: Kiwi asks it as something shown once | kiwi-server: `type: download` |
| A machine's Settings: Disks (`/hosts/NAME/disks`) | the page inside Kiwi | kiwi-server: HTML only |
| Network settings' status page (`/status`) | the page inside Kiwi | by design: a page for everyone |
| Machines' Build all, Render all | left out (`acts` null) | kiwi-server, backlog 527 |
| Open the secret store with the controller key | the network password is typed | kiwi-server's design |
| On a computer (delete network, set up a control node, synced folder) | not there | waits for the owner (PR 200) |
| Image ready (#1255), Power on (#1260), #1258 | not there | waits for main |
| VMs, AmneziaWG | not there | kiwi-server has no VMs; AmneziaWG not built |
