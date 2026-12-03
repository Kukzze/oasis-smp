# OasisCore

The core of the Gamer's Oasis SMP. It is built around this server's worlds (a lobby, survival, OneBlock,
Skyblock and a PvP arena), so it is the least reusable plugin in this repository.

- **Lobby hub** with a server navigator (`/menu`) and commands for every realm (`/hub`, `/survival`,
  `/oneblock`, `/skyblock`, `/pvp`).
- **Per-realm inventories.** Inventory, ender chest, XP and health are kept separately per group of worlds,
  so loot can't be carried between realms. Groups are set in `profiles` in `config.yml`. Saves are written
  atomically with a backup copy.
- **PvP arena** with kits. Kit items never leave the arena.
- **Economy rewards** (Vault): `/daily` with a streak, `/bounty`, money for monster and boss kills,
  playtime pay that ignores idle players.
- **Levels and titles**: `/level`, `/leveltop`, `/titles`.
- **Teams** (`/team`, `/tc`) with team homes and, with GriefPrevention, automatic build trust on the leader's
  claims.
- **Player warps**: `/warps`, `/setwarp`, `/delwarp`.

Soft dependencies: Vault, Essentials, LuckPerms, GriefPrevention.

## Permissions

| Permission | Default | Description |
| --- | --- | --- |
| `oasis.admin` | op | `/oasis` and managing any player warp. |
| `oasis.build` | op | Build in the lobby and the PvP arena. |
| `oasis.titles` | everyone | Use `/titles`. |
| `oasis.title.owner` | nobody | Unlocks the OWNER title. |
| `oasis.warps.vip` | nobody | Create up to 6 player warps instead of 3. |
| `oasis.troll` | op | The troll menu. |

## OasisVoid

`OasisVoid.jar` is built from the same sources. It is a separate plugin that only provides the `OasisVoid`
world generator, so empty worlds can be created before OasisCore loads.
