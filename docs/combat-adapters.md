# 战斗任务接入

实现 `IAttackTask` 并读取女仆 `ATTACK_TARGET` 的战斗任务可接收集火目标。走位、瞄准和攻击仍由原任务执行，武器沿用自己的伤害结算逻辑。车载武器也可以读取乘员女仆的目标；席位的武器控制由载具提供。

**主人的锁定与女仆的攻击目标：** 锁定记录主人已确认的目标；`ATTACK_TARGET` 是单个女仆当前的攻击目标。暂时没有女仆参与这次集火时，主人仍保留锁定。选中新目标后，只有确认并成功切换才会替换原锁定。

需要维护独立目标状态的任务可实现 [`CommandCombatAdapter`](../src/main/java/dev/komeiji/maidcommand/combat/CommandCombatAdapter.java)，在模组初始化时按任务 ID 调用 [`CombatSupport.registerAdapter(taskId, adapter)`](../src/main/java/dev/komeiji/maidcommand/combat/CombatSupport.java) 注册。

| 方法 | 职责 |
| --- | --- |
| `canParticipate` | 检查任务所需的装备、战斗范围和就绪状态，不修改女仆状态。 |
| `allowsPlayerTargets(EntityMaid)` | 默认返回 `true`。任务本身不接受玩家目标时，可返回 `false` 拒绝接令。 |
| `onAssigned` | `ATTACK_TARGET` 指向集火目标后，同步任务自己的目标状态。 |
| `onReleased` | 女仆退出集火时，只清理这条指令为该女仆和目标建立的任务状态。 |

这些方法在服务端线程调用。女仆不能作为集火目标。
