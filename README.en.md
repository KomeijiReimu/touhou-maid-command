# TLM: Maid Command

**[简体中文](README.md)**

Pick a target and press **G** twice to have your combat maids attack it together. TLM: Maid Command is a Touhou Little Maid add-on for NeoForge. Each maid keeps using her current weapon and combat task.

## Install

Use **Minecraft 1.21.1**, **Java 21**, and **NeoForge 21.1.228 or later in the 21.1.x series**.

1. Download `touhou-maid-command-0.0.2.jar` from the [v0.0.2 release](https://github.com/KomeijiReimu/touhou-maid-command/releases/tag/v0.0.2).
2. Get **Touhou Little Maid 1.5.4 or later** for Minecraft 1.21.1 and NeoForge. [Download 1.5.4 on Modrinth](https://modrinth.com/mod/touhou-little-maid/version/OWz8ZVwo).
3. Put both JARs in `mods/`. For multiplayer, install both mods on the server and every client.

## Give a focus order

Equip your maids and select their combat tasks. Give the order during their scheduled work hours.

**Select.** Aim at a target in clear view and press **G**. Dashed amber corners mark a pending selection. You can select neutral mobs, but not maids.

![Amber corners around a pig and a HUD prompt to press G to confirm](docs/images/select.png)

**Confirm.** Press **G** again within **5 seconds**. You can move the crosshair away. The amber marker stays visible through walls, but you need a clear line of sight to confirm. The target must still be in your dimension and within selection range. At least one maid must be able to take the order before the target locks and the corners turn solid coral.

![The moment the pig dies: the focus HUD lists one maid, and the message below reports the target’s death](docs/images/attack.png)

**Switch or cancel.** Aim at a new target and press **G** once to select, then again to confirm. The original lock stays in place until the switch succeeds. **H** discards a pending selection or, if nothing is pending, releases the current lock. Your maids can still fight on their own.

![A separate order canceled by the player: the focus marker is gone and a cancellation notice appears](docs/images/cancel.png)

Rebind either key under **Options → Controls → Key Binds → Maid Command**. The combat screenshot shows a custom cancel binding, **Mouse Button 5**; the default is **H**.

### Who joins, and how long the lock lasts

The roster is set when you confirm the order. A maid can join if she belongs to you, is loaded in your dimension, and is working on a combat task. She needs the right equipment, and the target must be within her task's range. A maid is skipped if you have ordered her to sit in place, if she is sleeping, or if she is leashed.

Only you see the marker and focus HUD for your order. If a locked target moves behind a wall, you keep the lock and can still see its marker. If it moves off-screen or your client stops tracking it, only the marker disappears. The lock ends if the target becomes invisible to you or the server unloads it.

You can lock onto mobs marked as friendly in Touhou Little Maid’s attack list. For example, maids don’t attack villagers on sight by default, but a melee maid with a regular sword can attack a villager you select and confirm. The default combat tasks still protect pets that have an owner, such as tamed wolves and cats.

A maid who teleports back to her owner pauses her attack and can resume when she can engage the target again. If everyone on the roster is temporarily unable to attack, the HUD shows **Waiting for maids**. No new maids join an existing order. The lock ends if everyone on the roster leaves permanently.

Selection range applies only when picking or confirming a target. Distance breaks an existing lock only if you stay more than **96 blocks** from the target for **5 consecutive seconds**.

## Weapons and player targets

- **Combat tasks:** The order supplies the target. Melee, bows, crossbows, tridents, and danmaku use their usual attacks and deal damage as they normally would.
- **Guns and vehicles:** A maid can take the same focus order with a handheld TaCZ or Superb Warfare gun on foot, seated on a cushion, or riding a broom; her gun task handles movement and firing. To use a vehicle's own weapon, she needs the appropriate gunner seat, and the vehicle must be able to read her attack target.
- **SlashBlade:** Maids can wield [SlashBlade:Resharped](https://modrinth.com/mod/slashblade-resharped) blades through the melee task. The dedicated SlashBlade task in [TLM: True POWER](https://modrinth.com/mod/true-power-of-maid) uses its own equipment and range checks. SlashBlade's target blacklist includes villagers by default, so moves that use it won't hit a villager even when locked on.
- **Player targets:** Selecting and locking onto a player requires server PvP and `allowPlayerTargets`. For a teammate, your team must also have friendly fire enabled. Weapons and combat tasks that prevent damage to teammates still do so after you lock on. To use SlashBlade against players, also enable `pvp_enable` in `slashblade-common.toml`; it defaults to `false`.

For add-on authors: [Combat task integration (Chinese)](docs/combat-adapters.md).

## Server settings

Enter a world and run `/maidcommand settings`, or open **Mods → Maid Command → Config**. Use the command if Configured replaces the menu entry. In singleplayer and LAN worlds, only the world owner can change settings, regardless of whether cheats are enabled. On a dedicated server, you need operator permission level 4. Click **Save** to write your changes to the server config and apply them immediately.

| Setting | Default | Effect |
| --- | --- | --- |
| `allowPlayerTargets` | `false` | Lets owners select players as targets when server PvP and team rules allow it. |
| `selectionRange` | `24` | Maximum distance for selecting or confirming a target, measured from your eyes. Accepts **3–64 blocks**. |

To configure the server by file, edit `config/maid_command-server.toml`. To override it for one world, place a file of the same name in that world's `serverconfig/` directory.

## Build from source

Use **JDK 21**. Download and extract the source from the [master branch](https://github.com/KomeijiReimu/touhou-maid-command/tree/master) (**Code → Download ZIP**). From the project root, run:

- Linux or macOS: `./gradlew build`
- Windows Command Prompt: `gradlew.bat build`

The mod JAR is written to `build/libs/`.

## License

[GPL-3.0-only](LICENSE)
