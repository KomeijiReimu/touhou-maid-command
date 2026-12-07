# 车万女仆：指哪打哪（TLM: Maid Command）

[English](README.en.md)

[车万女仆（Touhou Little Maid）](https://modrinth.com/mod/touhou-little-maid)的 NeoForge 附属模组。瞄准目标按两下 **G**，就能让身边工作中的战斗女仆一起集火，沿用她们原本的武器、走位和招式。

## 安装

需要 **Minecraft 1.21.1**、**NeoForge 21.1.228+（21.1.x）**、**Java 21** 与 **[车万女仆 1.5.4+](https://modrinth.com/mod/touhou-little-maid/version/OWz8ZVwo)**。

1. 从 [v0.0.2 Release](https://github.com/KomeijiReimu/touhou-maid-command/releases/tag/v0.0.2) 下载 `touhou-maid-command-0.0.2.jar`。
2. 将本模组与车万女仆一起放进 `mods/`。多人联机时，服务端和所有客户端都要安装。

## 使用方法

给女仆配好武器、切到战斗模式，在她的工作时段下令即可。默认按键为 **G** 和 **H**，可在 **选项 → 控制 → 按键绑定 → Maid Command** 中修改。

### 1. 选中目标

瞄准视线内没有遮挡的目标按 **G**，目标周围会出现暖黄色虚线角框。

![选中目标](docs/images/select.png)

### 2. 确认集火

**5 秒内**再按 **G**，有女仆接令，黄框就会变成珊瑚色实线。第二下可以移开准星，目标仍要在选择距离内，也不能隔着墙确认。锁定之后，就算它躲到墙后，你也能看见标记。其他玩家看不见。

![一名女仆集火，画面下方提示目标已死亡](docs/images/attack.png)

*截图中把取消键改绑成了鼠标按键 5。*

### 3. 切换或取消

- **切换目标**：瞄准新目标按两次 **G**。切换成功前，原来的锁定还在。
- **取消指令**：有待确认目标时，按 **H** 只撤销这次选择，保留当前锁定；否则直接解除锁定，女仆恢复自主作战。

![取消集火指令](docs/images/cancel.png)

女仆传送回你身边，目标还锁着。看到「等待女仆接令」时，可以带她靠近些；原先接令的女仆能打到目标后会继续。你自己离目标超过 **96 格**，持续 **5 秒**，才会因为走得太远解除锁定。

像图里的猪、村里的村民，也可以选。女仆不能作为目标，默认战斗任务仍会保护有主的狼和猫。

## 模组兼容与 PvP

- **自带战斗任务**：近战、弓、弩、三叉戟和弹幕直接适用，攻击动作和伤害结算仍由原任务与武器处理。
- **枪械与载具**：支持 **TaCZ** 与 **Superb Warfare**。持枪女仆步行、坐坐垫或骑扫帚都可以接令；使用载具自带武器时，女仆需要坐在对应的武器位上，且载具会读取她的攻击目标。
- **拔刀剑**：持 [SlashBlade: Resharped](https://modrinth.com/mod/slashblade-resharped) 的女仆可直接走近战任务；搭配 [TLM: True POWER](https://modrinth.com/mod/true-power-of-maid) 时，独立的拔刀剑模式沿用它自己的装备与范围判定。拔刀剑的实体黑名单默认包含村民，受其限制的招式不会命中村民。
- **玩家目标**：默认关闭。需要同时开启服务器 PvP 与 `allowPlayerTargets`；选中同队玩家还需开启队伍友伤，武器和任务自带的队友保护仍然生效。用拔刀剑集火玩家时，还需在 `slashblade-common.toml` 中启用 `pvp_enable`。

自定义战斗任务的适配说明见 [战斗任务接入](docs/combat-adapters.md)。

## 服务端配置

进入世界后输入 `/maidcommand settings`，或打开 **模组列表 → Maid Command → 配置**。单机和局域网由房主修改，独立服务器需要 **4 级 OP**。保存后立即生效。

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `allowPlayerTargets` | `false` | 允许选中玩家（受服务器 PvP 和队伍规则限制）。 |
| `selectionRange` | `24` | 选中和确认目标的最远距离，从玩家眼睛起算，范围 **3–64 格**。 |

也可以直接编辑 `config/maid_command-server.toml`；在存档的 `serverconfig/` 下放置同名文件可覆盖单个存档的设置。

## 从源码构建

需要 **JDK 21**：

```bash
git clone https://github.com/KomeijiReimu/touhou-maid-command.git
cd touhou-maid-command
./gradlew build
```

Windows 使用 `gradlew.bat build`。构建产物位于 `build/libs/`。

## 许可证

[GPL-3.0-only](LICENSE)
