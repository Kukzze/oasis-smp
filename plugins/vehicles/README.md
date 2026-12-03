# Vehicles

Over 100 drivable vehicles for Paper 26.3: cars, bikes, trucks, tanks, boats, planes, helicopters and flyers.
No client mod is needed. Models come from the resource pack, crafting recipes from the datapack.

## Features

- Vehicles turn smoothly towards where the driver looks and never spin the camera.
- Passenger seats; the driver can hand over the wheel with `/vehicles drive`.
- Tanks fire shells, the fighter jets and the attack helicopter fire missiles (left-click while driving).
  Explosions hurt players, mobs and vehicles but never break blocks, start fires or destroy item frames,
  paintings, armor stands or dropped items. The firing vehicle's riders are never hurt.
- Weapons respect the `pvp` game rule and a per-world blacklist.
- Placing respects claim plugins (a vehicle can only be placed where the player could place a block).
- Owners can lock their vehicles. Vehicles survive restarts and chunk unloads, and flying vehicles are set
  down safely when the server stops.
- Per-player and server-wide limits.

## Commands

| Command | Description |
| --- | --- |
| `/vehicles list` | Your placed vehicles and how far away they are. |
| `/vehicles enter` | Get into the nearest vehicle you can see. |
| `/vehicles drive` | Move from a passenger seat to the empty driver seat. |
| `/vehicles pickup` | Pick up your nearest vehicle as an item. Sneak-clicking it does the same. |
| `/vehicles lock` / `unlock` | Stop other players from getting in. |
| `/vehicles give <player> <type>` | Give a vehicle item (admin). |
| `/vehicles types` | List every vehicle type (admin). |
| `/vehicles purge <player>` | Remove all vehicles of a player (admin). |
| `/vehicles reload` | Reload the config and vehicle types (admin). |

Aliases: `/veh`, `/vehicle`.

## Permissions

| Permission | Default | Description |
| --- | --- | --- |
| `vehicles.use` | everyone | Place, enter and drive vehicles. |
| `vehicles.weapons` | everyone | Fire vehicle weapons. |
| `vehicles.bypass.limit` | op | Ignore the vehicle limits. |
| `vehicles.admin` | op | Manage every vehicle, give items and reload. Includes the three above. |

## Setup

1. Put `Vehicles.jar` in `plugins/`.
2. Copy `datapacks/voidsmp_arsenal` into `world/datapacks/` for the crafting recipes.
3. Serve the resource pack from this repository to your players.

Every option in `config.yml` is commented. Vehicle stats live in `types.json` inside the jar.
