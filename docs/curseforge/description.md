# CurseForge project page — LifeSync-Games Mod

Copy these fields into the CurseForge author console (Hytale → Mods).

- **Name:** LifeSync-Games Mod
- **Summary:** Redeem in-game rewards with the points you earn from healthy real-life habits on LifeSync-Games.
- **Class:** Mods (upload the `.jar` from `build/libs/`)
- **Main category / extra categories:** pick the closest available (e.g. Gameplay, Items, Equipment).
- **License:** MIT
- **Logo:** `docs/curseforge/logo-400.png` (400x400 PNG)
- **Changelog for the file:** copy the matching section of `CHANGELOG.md`.

---

## Description (paste below, in English)

**LifeSync-Games Mod** connects Hytale with **LifeSync-Games**, a research platform from the
Interaction Lab (Universidad de Santiago de Chile) that rewards real-life activities such as exercise,
study and social time with points. With this mod you spend those points on items inside Hytale.

### What it adds

- **LifeSync Statue** — a decorative block crafted at the Workbench (Tinkering, 5 Rubble Stone).
  Place it and interact with it (F) to open the LifeSync-Games panel.
- **Reward panel** — browse the catalog, filter by dimension, see your point balance per dimension and your
  redemption history.
- **8 rewards**, each paid only with points from its own dimension:
  - Super Regeneration Potions: Health (Affective), Mana (Mental), Stamina (Physical)
  - Blessed Blueberries: temporary jump and speed boost (Physical)
  - Oathsworn Armor (helmet, chestplate, gauntlets, greaves — one per dimension), with a full-set bonus and a light aura
- **LSG Client overlay support** — rewards redeemed from the LSG Client desktop app (F3 panel) are delivered
  in-game automatically.
- **Commands:** `/lsg gui`, `/lsg login`, `/lsg logout`, `/lsg status`.

### Requirements

- A **LifeSync-Games account**.
- Optional: the **LSG Client** desktop app, to sign in without typing your password in-game and to redeem from
  its overlay.

### Network and privacy notice

This mod connects to external services:

- `https://core.lifesyncgames.info` (official LifeSync-Games servers) to sign in, read your point balances and
  register redemptions. Your username and password are sent only to this service and are never stored
  by the mod; the session lives in memory until you log out or the server stops.
- `http://localhost:3333` (the LSG Client app on your own computer), only if you choose "Connect with LSG Client".
- It opens a local port **7878** bound to loopback (127.0.0.1 / ::1) so LSG Client can deliver rewards
  redeemed from its overlay. It is not reachable from other machines and can be disabled with
  `EnableRewardAdapter: false` in the mod config.

The mod stores a small local profile (portrait choice and redemption history) in the server's mod data folder.

### Configuration

`lsg_config.json` in the mod data folder:

| Key | Default | Purpose |
|---|---|---|
| `AuthUrl` | `https://core.lifesyncgames.info/lsg-auth` | Authentication service |
| `CoreApiUrl` | `https://core.lifesyncgames.info/lsg-core-api` | Points and rewards API |
| `AppApiUrl` | `http://localhost:3333` | LSG Client local API |
| `AppVideogameName` | `Hytale` | Game name registered in LifeSync-Games |
| `EnableRewardAdapter` | `true` | Receive redemptions from the LSG Client overlay |
| `AutoLinkLsgClient` | `true` | Automatically link the player to the session open in LSG Client (on join and when using the Statue). Disable on multiplayer servers |
| `EnableWelcomeMessage` | `true` | Welcome message on join |

The in-game texts are currently in Spanish.

---

Source code: https://github.com/DanteStormblessed/HytaleLSGmod — Interaction Lab: https://interaction-lab.cl/
