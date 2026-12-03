# Oasis SMP

Plugins, datapacks and the resource pack that run the Gamer's Oasis SMP, a Paper 26.3 survival server.
Everything here is written for this server, but each plugin works on its own and can be dropped into any
Paper 26.3 server.

## Plugins

| Plugin | What it does | Needs |
| --- | --- | --- |
| [Vehicles](plugins/vehicles) | 100+ drivable cars, bikes, tanks, boats, planes, helicopters and flyers. Tanks fire shells, jets and the attack helicopter fire missiles. | resource pack, datapack |
| [ArsenalShop](plugins/arsenalshop) | Buy-only shop and recipe browser for the custom items and vehicles (`/arsenal`, `/garage`, `/recipes`). | Vault |
| [OasisCore](plugins/oasiscore) | Lobby hub, separate inventories per realm, PvP arena kits, daily rewards, bounties, levels, titles, teams and player warps. | Vault, GriefPrevention (optional) |
| [OasisJobs](plugins/jobs) | Jobs that pay and level up for mining, woodcutting, digging, farming, hunting, fishing, enchanting and smelting. | Vault |
| [InfiniteParkour](plugins/parkour) | Endless generated parkour in a private lane of its own void world, with rewards and a leaderboard. | |
| [Backpack](plugins/backpack) | A personal 54-slot backpack for every player (`/bp`). | |
| [BlastGuard](plugins/blastguard) | Explosions and withers can't break blocks in the worlds you pick. Entity damage still applies. | |
| [PlayerFinder](plugins/playerfinder) | Dimension and ping in the tab list (coordinates optional) and `/where` for operators. | |
| [ServerPacks](plugins/serverpacks) | Sends any number of required resource packs on join. | |
| [OasisWeb](plugins/webbridge) | Publishes online players, levels and the public chat feed to a website through the status ping. | |

OasisVoid (built with OasisCore) is a tiny companion plugin that only provides an empty void world generator.

## Content

- `datapacks/voidsmp_arsenal`: custom weapons, armour, tools, vehicle items and their recipes.
- `datapacks/voidsmp_enchantments`: extra enchantments.
- `resourcepack`: models and textures for the custom items and vehicles, new monster looks, villager skins and
  mob voices. A zipped copy is attached to every release.
- `tools`: the Node.js scripts that generate the content above, and a small map renderer. They are written
  against the layout of the server folder, so read them before running them.
- `legacy`: older plugins that are no longer used. Kept for reference only, not built.

## Building

You need JDK 25.

```
./gradlew release
```

The jars end up in `build/release`. `./gradlew build` also runs the parkour course check, which walks a
million generated jumps and fails if any of them is impossible.

## Installing

1. Put the jars you want in `plugins/`. Install Vault (or VaultUnlocked) and an economy plugin for the plugins
   that need one.
2. For vehicles and custom items, copy both folders from `datapacks/` into `world/datapacks/` and serve the
   resource pack to players, for example with ServerPacks.
3. Start the server once, then edit the generated configs. Most plugins reload with their own `reload`
   subcommand.

## License

The code is released under the MIT license, see [LICENSE](LICENSE). Textures and sounds in `resourcepack`
that are based on Minecraft assets remain the property of Mojang and are shared under the
[Minecraft usage guidelines](https://www.minecraft.net/usage-guidelines).
