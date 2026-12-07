# TLM: Maid Command

[简体中文](README.md)

A [Touhou Little Maid](https://modrinth.com/mod/touhou-little-maid) addon for NeoForge. Aim at a target and press **G** twice to send your working combat maids after it together — each maid keeps her own weapon, movement, and combat task.

## Install

Requires **Minecraft 1.21.1**, **NeoForge 21.1.228+ (21.1.x)**, **Java 21**, and **[Touhou Little Maid 1.5.4+](https://modrinth.com/mod/touhou-little-maid/version/OWz8ZVwo)**.

1. Download `touhou-maid-command-0.0.2.jar` from the [v0.0.2 release](https://github.com/KomeijiReimu/touhou-maid-command/releases/tag/v0.0.2).
2. Drop both JARs into `mods/`. In multiplayer, install both on the server and every client.

## Usage

Equip your maids, assign their combat tasks, and issue orders during their work hours. Default keys are **G** and **H**, both rebindable under **Options → Controls → Key Binds → Maid Command**.

### 1. Select a Target

Aim at a target in clear view and press **G**. Dashed amber brackets mark the pending pick.

![Selecting a target](docs/images/select.png)

### 2. Confirm the Lock

Press **G** again within **5 seconds**. When a maid takes the order, the amber brackets turn solid coral. You can move your crosshair away before confirming; the target just needs to stay in range and in clear view. Once locked, the marker is yours alone to see, even through walls.

![One maid on the order, with the target’s death notice below the crosshair](docs/images/attack.png)

*Cancel is bound to Mouse Button 5 in this screenshot.*

### 3. Switch or Cancel

- **Switch targets:** Aim at a new target and press **G** twice. You keep your original lock until the switch succeeds.
- **Cancel:** Press **H** to drop a pending pick while keeping your active lock, or press **H** with nothing pending to release the lock and let your maids fight on their own.

![Canceling a focus order](docs/images/cancel.png)

If a maid teleports back to you, you keep the lock. When the HUD says **Waiting for maids**, try moving closer. The maids who took the order can pick up the fight again. Stay more than **96 blocks** from the target for **5 seconds** and the lock clears.

You can also select mobs your maids would normally leave alone, like the pig in the screenshots or a villager. You can't select another maid. The default combat tasks still protect pets such as tamed wolves and cats.

## Mod Compatibility & PvP

- **Built-in tasks:** Melee, bows, crossbows, tridents, and danmaku keep their normal attacks and damage handling.
- **Guns & vehicles:** Supports **TaCZ** and **Superb Warfare**. Maids holding guns take orders on foot, on cushions, or on brooms. For vehicle weapons, the maid needs a gunner seat whose vehicle reads her attack target.
- **SlashBlade:** [SlashBlade: Resharped](https://modrinth.com/mod/slashblade-resharped) blades work through the melee task, and [TLM: True POWER](https://modrinth.com/mod/true-power-of-maid)'s dedicated SlashBlade mode keeps its own gear and range checks. SlashBlade's entity blacklist excludes villagers by default, so techniques filtered by it won't hit villagers.
- **Player targets:** Off by default. Requires both server PvP and `allowPlayerTargets`; teammates also need team friendly fire enabled, and weapon or task team protection still applies. Using SlashBlade against players also requires `pvp_enable` in `slashblade-common.toml`.

For addon authors integrating custom tasks, see [Combat task integration (Chinese)](docs/combat-adapters.md).

## Server Settings

In a world, run `/maidcommand settings` or open **Mods → Maid Command → Config**. In singleplayer or LAN games, the world owner can change these settings. On a dedicated server you need **OP level 4**. Changes take effect when you save.

| Setting | Default | Description |
| --- | --- | --- |
| `allowPlayerTargets` | `false` | Allow targeting players when server PvP and team rules permit. |
| `selectionRange` | `24` | Max distance (from your eyes) for selecting or confirming a target (**3–64 blocks**). |

You can also edit `config/maid_command-server.toml` directly, or drop a copy in a world's `serverconfig/` directory to override settings for that save.

## Build from Source

Requires **JDK 21**:

```bash
git clone https://github.com/KomeijiReimu/touhou-maid-command.git
cd touhou-maid-command
./gradlew build
```

On Windows, run `gradlew.bat build`. The compiled JAR is written to `build/libs/`.

## License

[GPL-3.0-only](LICENSE)
