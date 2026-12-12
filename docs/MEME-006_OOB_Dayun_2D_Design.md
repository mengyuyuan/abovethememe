# MEME-006【OOB-大运】与全表面二维化系统完整技术与玩法方案

> 模组：`Above the Meme`（模因之上 · Forge 1.20.1）  
> 收容物编号：`MEME-006`（可与 `MEME-007 OOB-伪人` 按需互换编号）  
> 核心命题：**突发重卡身后创飞 → 躲过即变形汽车人追拍 → 永久二维纸片化 + 全方块表面物理 → 主世界「二维夹层」右键骑乘驯服收容**

---

## 1. 档案定位与全闭环流程

### 1.1 项目档案定位

| 维度 | 设定 |
| :--- | :--- |
| **项目编号 / 名称** | `MEME-006` / `OOB-大运`（英语名：`OOB-Truck-kun`） |
| **异常等级** | 突发规则级 / 物理降维模因 |
| **核心异常行为** | 无预兆刷新在玩家或玩家视野内生物**身后视线死角**，鸣笛开远光灯直线冲锋；**若目标成功躲过第一撞，重卡会强行急刹甩尾、变形为约 3.8 格高的「汽车人形态」追扑一记双手拍扁**，将命中目标**一撞永久降维为二维纸片态**，随后本体纵向拍平渗入主世界方块表面的**「二维夹层（二维里世界）」**潜伏游走 |
| **永久性与解除条件** | **一撞永久二维**（重进存档、死亡复活默认保持，可通过 `ServerConfig` 开关）。唯二复原途径：`MEME-002【刀】`（概念解构面板剥离或左键斩断降维法则）与 `MEME-005【OOB-作者之笔】`（终端/外置法典擦除二维状态行） |
| **收容方式与功能定位** | **主世界二维夹层右键骑乘驯服收容**：主世界三维态下的重卡与汽车人仅是**投射狩猎体**，`异常收容盒` 无法直接封存。唯有变成二维纸片态并观察方块表面后，才能在**「二维夹层」**看见黑色双排胎印与贴面逃窜的活体二维大运本体——**直接右键骑乘（0%→100% 甩尾骑牛驯服）**使其绿灯抛锚，再用 `异常收容盒` 右键揭下封存。放归仅恢复野外随机出没，**不提供玩家召唤撞怪技能** |

### 1.2 完整玩法闭环

```mermaid
flowchart TD
    A["盲区刷新: DayunManager 在目标身后 180deg 选点"] --> B["TELEGRAPH: 0.9-1.2s 气喇叭鸣笛 + 远光灯"]
    B --> C["TRUCK_CHARGE: 高速直线重卡冲锋"]
    C -->|"直接创中目标"| D["永久二维化 is2d=true + 2s 糊墙 WALL_SPLAT"]
    C -->|"目标侧跳/疾跑/瞬移躲过"| E["MECH_TRANSFORM: 0.7s 急刹甩尾站成 3.8 格汽车人"]
    E --> F["MECH_CHASE_SMASH: 汽车人冲刺 + 过顶拍扁"]
    F -->|"拍中目标"| D
    F -->|"超时 8s 或拉开 40 格以上 / 概念刀左键截断"| G["FOLD_INTO_2D: 纵拍折入主世界二维夹层"]
    D --> G
    G --> H["DayunFlatEntity 贴墙/地面/天花板游走并留下黑色胎印"]
    H -->|"仅二维玩家可见可交互: 贴面追近后不持收容盒右键骑乘"| I["甩尾驯服阶段 0% 到 100%: 震动甩尾/白烟火花/防甩落保底 70%"]
    I -->|"驯服满 100%"| J["isTamed=true: 绿灯短鸣停稳 / 可墙面兜风"]
    J -->|"手持异常收容盒右键"| K["SEALED_DAYUN 封存入盒: 停止野生出没"]
    K -->|"X 键概念刀剥离或作者之笔修改"| L["恢复饱满三维肉体 · 潜行右键盒可放归"]
```

---

## 2. 三维投射双形态：重卡突袭 → 躲过即变汽车人追拍（`DayunTruckEntity`）

### 2.1 服务端世界调度与单例约束（`DayunManager` + `DayunWorldData`）
- **世界持久化（`DayunWorldData extends SavedData`）**：
  - `boolean isContained`：是否已被某玩家用 `异常收容盒` 封存（`true` 时停止全服野生刷出，直到玩家潜行右键放归或管理员命令重置）。
  - `@Nullable UUID activeFlatUuid` / `@Nullable ResourceKey<Level> activeFlatDim` / `@Nullable BlockPos activeFlatPos`：当前在二维夹层游走的活跃本体句柄，全服同时至多允许 **1 台 `DayunTruckEntity` 或 1 台 `DayunFlatEntity`** 活跃，避免刷重影或无限增殖。
  - `long nextTriggerTick`：下次触发时间戳（由 `ServerConfig.dayunMinIntervalSeconds` ~ `dayunMaxIntervalSeconds` 随机生成）。
  - `int totalFlattenedCount`：累计被大运降维的实体数，供档案终端统计与实录日志播报。
- **反常识盲区选点（`DayunManager`）**：
  1. **目标选取**：仅对存活、非旁观者玩家调度；优先抽选玩家本人，或有 configurable 概率（默认 `35%`）选中**玩家视野内 8–28 格且尚非二维的敌对生物/Boss**，制造“打着怪突然天降大运把怪压进二次元”的节目效果。
  2. **视线死角**：取目标水平视角向量反方向（`yaw + 180° ± 25°`），距离 `10–16` 格；若背后贴墙或处于洞穴走廊，顺延回缩至 `6–9` 格内可容身空位，并用足底射线贴合最近可站立地面（若无实心地面则在虚空黑烟雾中悬空出车，绝不卡死在墙体内部）。
  3. **跨维度与结构安全**：支持主世界、下界、末地及模组维度；默认不破坏任何实心建筑方块。

### 2.2 五阶段状态机（`DayunState` + `SynchedEntityData`）

实体 `DayunTruckEntity` 同步以下核心 `SynchedEntityData` 字段给客户端（供骨骼变形插值与音效/粒子驱动）：
- `DATA_STATE`（`int`）：`0=TELEGRAPH`, `1=TRUCK_CHARGE`, `2=MECH_TRANSFORM`, `3=MECH_CHASE_SMASH`, `4=FOLD_INTO_2D`
- `DATA_STATE_TICKS`（`int`）：当前阶段已运行 tick 数
- `DATA_TARGET_UUID`（`Optional<UUID>`）：当前锁定目标的 UUID
- `DATA_LOCKED_YAW`（`float`）：一阶段直线冲锋锁定的水平朝向角
- `DATA_MECH_PROGRESS`（`float`）：`0.0f`（纯重卡）→ `1.0f`（完全站立汽车人）
- `DATA_SMASH_WINDUP`（`float`）：汽车人拍扁动作前摇进度 `0.0f → 1.0f`

各阶段精确规则：

1. **`TELEGRAPH`（前摇预警 · `18–24 ticks / ~1.0s`）**
   - 黑雾与柏油焦烟粒子在盲区涌出；重卡朝向锁死目标当时位置（**不随玩家走位实时拐弯**），预留听声辩位躲避空间。
   - 客户端同步播放双音重卡气喇叭鸣笛与柴油发动机低吼，双远光灯亮起（向前投射白黄色高光粒子束 + 轻微相机抖动）。
2. **`TRUCK_CHARGE`（一阶段重卡冲锋 · 至多 `35 ticks`）**
   - 以锁定方向向量推进，速度固定在 `1.55 blocks/tick`（受 `ServerConfig` 倍率调节），碰撞箱宽 `2.6`、高 `2.9`。
   - **命中判定**：每 tick 检查前方膨胀 `0.55` 格的 `AABB`；对命中非无敌的 `LivingEntity`（排除同阵营投射体、旁观者、创造免疫或已无敌实体）立即执行**撞击结算 → 写入 `is2d = true` → 若前方 1.0 秒内撞墙则触发 `WALL_SPLAT`**。若主锁定目标被直接命中，重卡不再变汽车人，冲完剩余 8 tick 刹车后直接切入 `FOLD_INTO_2D`。
   - **躲避判定（触发汽车人二阶段的核心条件）**：当主锁定目标仍为三维（`!is2d` 且未在本次冲锋中被撞中）且出现以下任一情况时，立即触发急刹切入 **`MECH_TRANSFORM`**：
     - 车辆已越过目标当时位置 `>= 2.6` 格且与目标的纵向点积转负（目标靠侧跳/疾跑/瞬移躲开了车头）；
     - 或车头遇实心高墙堵死停滞 `>= 4 ticks`，而目标仍在 `24` 格内活着且尚未被二维化。
   - **路边生物顺带判定**：即使主目标躲开，冲锋路上顺手擦到的其他怪物也会被创进二次元。
3. **`MECH_TRANSFORM`（汽车人急刹变形 · `14 ticks / 0.7s`）**
   - 轮胎抱死拉出两道黑烟与刺耳橡胶尖啸，实体高度在 `14 ticks` 内从 `2.9f` 平滑插值抬升至 `3.8f`（并重新调用 `refreshDimensions()`）。
   - 广播机械关节咬合声与低沉电子战吼；若配置允许，对目标弹出红色 ActionBar 警告：`[MEME-006] 目标规避成功——投射态已切换至【汽车人追捕模式】！`。
4. **`MECH_CHASE_SMASH`（二阶段汽车人追击拍扁 · 至多 `160 ticks / 8s`）**
   - 开启高机动寻路与步高跨越（`maxUpStep = 2.2f`），遇到 `<= 3.0` 格台阶或低矮沟壑允许小幅助跑跳跃扑击，追击移速约为玩家疾跑速度的 `1.18×`（保证压迫感但不至于完全无解）。
   - **双手拍扁攻击（Windup + Slam）**：当距离目标 `<= 3.8` 格且视线无阻挡时，进入 `9 ticks` 举臂蓄力（`DATA_SMASH_WINDUP` 升至 `1.0f`，双瞳红光闪烁+头顶机械液压声），第 10 tick 猛然双手合掌下拍，对前方半径 `2.4` 格半球形范围内所有非无敌目标造成**拍扁冲击（强制写入 `is2d = true` + 压地/贴墙 2 秒 `WALL_SPLAT` + 清脆闷响与地面环形尘波）**。
   - **结束条件**：主目标成功被拍成二维后延后 `12 ticks` 退出；或目标利用末影珍珠/鞘翅/空间刀拉出 **`> 42` 格** 且持续失联 `30 ticks`；或 `160 ticks` 追击超时——统一进入 `FOLD_INTO_2D`。
5. **`FOLD_INTO_2D`（折叠渗入二维夹层 · `12 ticks`）**
   - 实体自上而下极速被“无形压路机”压扁成厚度 `0.025` 格的贴纸，伴随着纸张对折声与漫画黑白网点裂隙粒子沉入脚下最近实心方块表面；
   - 服务端在同一位置表面生成世界唯一的 **`DayunFlatEntity`**（并将位置注册进 `DayunWorldData`），然后销毁 `DayunTruckEntity` 三维投射体。

### 2.3 碰撞伤害、专属死因与渲染安全
- **伤害平衡**：重卡撞击 / 汽车人拍扁造成 `目标最大生命 * 0.25f`（受配置钳制在 `6.0f ~ 28.0f` 区间，避免直接一脚秒掉高血量玩家或 Boss，确保让位于“变二维体验”）；若目标残血直接致死，走 `ModDamageTypes` 注册的专属伤害类型 `abovethememe:dayun_crash`：
  - 重卡死亡播报：`%1$s 被 OOB-大运 创进了二次元`
  - 汽车人死亡播报：`%1$s 被 OOB-大运（汽车人形态）一巴掌拍进了二次元`
- **九部件程序化变形骨架（`DayunTruckRenderer`）**：
  - 无需外部 Bedrock JSON 依赖（或可纯代码立方体组渲染，保证 100% 不受第三方渲染库版本影响）：将模型拆为 `cabChassis`（车头驾驶室 → 胸甲格栅）、`cargoBay`（货箱 → 背部展开翼/双肩甲）、`leftArm` / `rightArm`（车侧厢板折叠而出）、`leftLeg` / `rightLeg`（后桥与双轮胎变形）、`head`（车顶警示灯翻起露红眼）、`frontWheels` / `rearWheels`（行驶时自转，变形后收进小腿与前臂）。
  - 通过 `Mth.lerp(DATA_MECH_PROGRESS)` 对所有部件位置与欧拉角进行无缝插值；远处远光灯/红眼使用 `RenderType.eyes` 或发光半透层。
  - **Pass 7 渲染崩溃加固规范**：`render(...)` 中所有 `PoseStack.pushPose()` 及任何自定义 `BufferBuilder` 必须严格包裹在 `try { ... } finally { if (bb.building()) bb.discard(); poseStack.popPose(); }` 中。

---

## 3. 主世界「二维夹层（方向 B）」与骑乘驯服收容（`DayunFlatEntity`）

> 为什么采用方向 B？无需玩家额外切维度或造传送门——直接利用大运把你撞成的「二维纸片能力」，让你在自己熟悉的建筑墙壁、地板、天花板上追截变成平面贴纸的大运本体，玩法空间利用率最高、也最丝滑！

### 3.1 「二维夹层」视觉隔离机制
1. **三维玩家的盲区**：对于 `is2d == false` 的常规三维玩家，客户端在 `DayunFlatRenderer` 入口与 `DayunTireTrackRenderer` 入口直接跳过绘制；服务端在 `DayunFlatEntity` 的常规交互事件中也拒绝三维玩家直接骑乘或装盒（给出轻量模因认知遮蔽反馈：`“视线只在三维平面滑过，你什么也没摸到……”`）。
2. **二维玩家的夹层视界**：当 `Minecraft.getInstance().player` 的 `IFlat2dCapability.is2d() == true` 时：
   - 立即渲染主世界所有方块表面活跃的 **`DayunFlatEntity`**（厚度 `0.025f`、紧密贴合当前 `attachedFace` 并叠加 `0.008f` 防 Z-fighting 偏移）；
   - 同时渲染 **`DayunTireTrackRenderer`**：客户端环形队列缓存至多 **96 段**二维黑色双排胎印贴花（按表面法线平铺在地面/墙面/天花板上，持续 `320 ticks / 16 秒` 后渐隐消散），帮玩家顺藤摸瓜追踪大运逃到哪面墙或哪层屋顶上了；
   - 当二维玩家按下 `Shift` 贴面或距离 `DayunFlatEntity <= 16` 格时，屏幕边缘叠加极轻微的**漫画网点/黑白高反差氛围边框**，并周期性听到来自墙壁/地底内部的闷响气喇叭回声（定向声源，可听声辩位）。

### 3.2 `DayunFlatEntity` 的全表面游走与逃逸 AI
- **本体唯一性与跨区块防丢**：若玩家远距离离开使 `DayunFlatEntity` 卸载，位置与驯服状态保存在 `DayunWorldData`；玩家重新进入二维态并靠近，或区块再次加载时，`DayunManager` 会在玩家当前维度 `24–40` 格的可附着表面重新实例化这台唯一 `DayunFlatEntity`。
- **表面游走与拐角切换**：复用第 5 节同一套切面正交基与凹凸角转面数学，沿主世界实心方块表面自由滑行（`地面 ↔ 竖直墙面 ↔ 屋顶/天花板`），遇门缝/栏杆缝可直接切过。
- **材质互动（天然诱导收容策略）**：
  - 它本身也完整受第 5 节二维方块材质影响——平时逃逸速度略快于普通步行（约 `0.26 blocks/tick`），一旦玩家走近 `10` 格内会发出慌乱短鸣、沿墙面攀爬或冲过冰面高速甩尾逃窜；
  - 若它驶入玩家事先铺好或地形自带的**蜂蜜块区域**，移速骤降 `75%` 成为绝佳上车抓手；若经过**水/细雪**则按对应材质滑行或软化。

### 3.3 右键骑乘驯服（0% → 100%）与装盒全流程
1. **上车判定（`DayunFlatEntity.mobInteract`）**：
   - 仅当 `player` 已处于 `is2d == true` 且 `!player.isShiftKeyDown()`（按住 `Shift` 留给玩家自己贴面/放归区分）且主手/交互手**不是**直接拿着 `异常收容盒` 时（或拿着空手/其他工具右键），直接让玩家作为乘客骑乘到 `DayunFlatEntity` 上（玩家渲染切换为趴/蹲坐在二维卡车贴纸车顶的二维小人姿态）。
   - 若直接手持 `异常收容盒` 右键**未驯服**的 `DayunFlatEntity`：提示 `“【MEME-006】二维本体仍在狂躁逃窜！请不持收容盒（或空手）先右键骑乘驯服至 100%！”`
2. **甩尾驯服核心手感（Rodeo Mechanics）**：
   - 上车初始 `tameProgress = 0`（随累计骑乘递增，`0 → 100` 约需持续骑乘 `6–8 秒`，可由 `ServerConfig.dayunFlatTameSeconds` 调节）。
   - **狂飙甩尾（每 `30–45 ticks` 一次预警）**：车尾先冒出 `10 ticks` 橙红预警火花与轮胎尖啸，随后执行一次 **180° 甩尾震动**；若玩家此时完全没按任何反向稳定/跳跃调整且车在高速直墙面上，有可控概率被甩飞跌回附近表面（**保留 `70%` 已积累驯服度，绝不归零挫败玩家**）；若玩家在预警期间按一下 **`W`/`A`/`D` 或轻点空格稳定车身**（服务端依据 `Flat2dInputPacket` 检测微操），**免疫甩飞并额外奖励 `+15%` 驯服度**！
   - 驯服过程中，客户端在准星上方显示 OOB 琥珀/紫晶风格进度条：`「MEME-006 二维本体驯服中：64% · 注意车尾火星甩尾！」`。
3. **驯服完成（`isTamed = true`）**：
   - `tameProgress >= 100` 时立即停稳抛锚，远光灯转为**柔和绿色双闪**，发出一声乖巧短鸣 `“嘀嘀！”`，不再主动逃跑或甩尾。
   - **驯服后兜风开关（默认开启，可配 `ServerConfig`）**：未装入收容盒前，玩家如果还骑在车上，可以用 `WASD` 驾驶这台二维大运沿着主世界**地板、竖墙与天花板**免费兜风滑行（同样会吃冰面漂移和蜂蜜减速，但**不会把任何人撞成二维，纯跑图代步彩蛋**）。
4. **收容装盒**：
   - 玩家下车，手持 **`异常收容盒`** 右键 `isTamed == true` 的 `DayunFlatEntity`（`6.0` 格内），将其从方块表面整张揭起封入盒子（`ContainmentBoxItem.SEALED_DAYUN`），写入 `DayunWorldData.setContained(true)`，播放金属落锁 + 纸张收折粒子，完成收容！

---

## 4. 二维化数据模型、网络协议与联机防踢

### 4.1 Capability 契约：`IFlat2dCapability`（`com.abovethememe.capability.flat2d`）
附加到所有 `LivingEntity`（玩家克隆事件 `PlayerEvent.Clone` 根据 `ServerConfig.dayunKeep2dAcrossDeath` 决定死亡后是否保留 `is2d`，跨维度无条件保留）：

| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `is2d` | `boolean` | 是否处于二维纸片形态（仅概念刀/作者之笔可还原为 `false`） |
| `surfaceMode` | `Enum` | `STANDING_PAPER`（站立纸片）、`SURFACE_CLING`（全表面贴附滑行）、`WALL_SPLAT`（被撞糊墙演出） |
| `attachedFace` | `Direction` | 当前贴附方块指向实体的面法线（支持 `UP`, `DOWN`, `NORTH`, `SOUTH`, `WEST`, `EAST`） |
| `attachedBlockPos` | `BlockPos` | 当前贴附的目标实心支撑方块坐标（供服务端校验与支撑破坏/坍塌回退） |
| `wetTicks` | `int` | 浸水软化剩余湿润刻数（`> 0` 时移速降为 `45%`、竖墙每秒微下滑；近火/离水干燥递减） |
| `splatTicks` | `int` | 被大运撞到墙面/地板后糊住倒计时（默认 `40 ticks / 2s`，前 `24t` 僵直，后 `16t` 下滑） |
| `charTicks` | `int` | 火焰/岩浆碳化警示短计时（`2.0×` 灼烧与焦边粒子） |
| `facingPlaneYaw` | `float` | 纸片朝向平面角（驱动平滑翻面动画与侧身过窄缝） |

### 4.2 网络协议（注册于 `ModNetwork`）
延续 `ModNetwork` 的 `nextId()` 自增注册与 `PacketWireUtil` 边界清洗规范：
1. **`SyncFlat2dPacket`（S2C）**：
   - 携带 `entityId`、`is2d`、`surfaceMode`（ordinal 钳制）、`attachedFace`（3D 方向索引钳制）、`attachedBlockPos`、`wetTicks`、`splatTicks`、`charTicks`、`facingPlaneYaw`（`Float.isFinite`）。
   - 在登录、换维、复活、`StartTracking` 及状态变更时精确下发。
2. **`Flat2dInputPacket`（C2S）**：
   - 携带行为枚举（`TOGGLE_CLING`, `DETACH_JUMP`, `RODEO_STEADY_PULSE`, `SURFACE_MOVE`）、客户端表面法线 `Direction`、目标支撑 `BlockPos`、投影前进/右向单位向量（均经 `Float.isFinite` 检验与长度限幅）。
   - **服务端防作弊与防穿墙校验**：
     - 必须验证玩家 `is2d == true` 且非 `WALL_SPLAT`；
     - 验证 `attachedBlockPos` 在玩家距离 `<= 2.5` 格内且确实加载；
     - 验证目标方块非空气（若在贴面过程中方块被他人挖掉，立即自动脱离回 `STANDING_PAPER`）；
     - 将移动步长上限严格钳制在服务器配置允许的最大切面速度内，杜绝伪造坐标穿墙/飞天数据包。
3. **`SyncDayunTrailPacket`（S2C）**：
   - 将服务端活跃 `DayunFlatEntity` 新压出的胎印锚点（坐标、贴附面法线、行进偏航角，单包限长）增量同步至同一维度内半径 `64` 格且 `is2d == true` 的玩家（**三维玩家不发包，兼顾零带宽浪费与彻底隐藏**）。

### 4.3 联机防误踢与防卡死保障
- **反作弊飞行豁免（`ServerGamePacketListenerImplMixin`）**：
  - 在已有的 `aboveGroundTickCount` / `clientIsFloating` 重置逻辑中，加入条件：`IFlat2dCapability` 处于 `SURFACE_CLING` 或 `WALL_SPLAT`，或玩家当前 `getVehicle() instanceof DayunFlatEntity`。保证多人服务器下玩家长期倒吊天花板或骑车爬墙**绝对不会被原版服务端当作飞行踢出**。
- **实体销毁与区块安全**：
  - `DayunTruckEntity` 与 `DayunFlatEntity` 离开世界或卸载时通过事件同步更新 `DayunWorldData` 的活跃句柄；若服务器关闭或异常重启，下一次开服会自动清理残留无效投影并按 cooldown 重新调度。

---

## 5. 二维玩家全表面操作、壁画相机与 13 类材质表现矩阵

### 5.1 主动贴面与全表面连通滑行（地面 ↔ 墙面 ↔ 天花板）
按照已确认的手感方案：**靠近方块表面按 `Shift` 主动吸附**，进入全表面连续爬行状态：

1. **吸附条件（客户端发起 + 服务端校验）**：
   - 玩家已处于 `is2d == true` 且非 `WALL_SPLAT` 状态。
   - 按下潜行键 `Shift`（或按键设置中绑定的专用贴面键）时，射线/邻域检测玩家身体 `0.75` 格范围内面向或贴近的可附着方块表面（排除空气、不可阻挡植物及火焰核心面）。
   - 一旦吸附，在 `LivingEntity.travel` 钩子内精确接管运动阻尼（不污染原版 `setNoGravity(true)`，以免变回三维后意外浮空），并将玩家碰撞中心对齐到距离方块表面外侧半个体厚（`~0.08` 格）的位置。
2. **局部坐标系移动与全表面拐角切换（核心数学）**：
   - 给定贴附表面外法线 $\vec{n}$（如北墙外侧 $\vec{n} = (0, 0, -1)$，地面 $\vec{n} = (0, 1, 0)$，天花板 $\vec{n} = (0, -1, 0)$），根据相机朝向向表面切平面正交投影构造当前切面正交基：
     - 切面“前”向量：$\vec{f} = \text{normalize}(\vec{look} - (\vec{look} \cdot \vec{n})\vec{n})$（若视线与 $\vec{n}$ 几乎平行，沿用上一帧连续前向量 $\vec{f}_{prev}$ 防万向锁突变）；
     - 切面“右”向量：$\vec{r} = \text{normalize}(\vec{f} \times \vec{n})$。
   - `WASD` 输入合成切面位移向量 $\vec{v}_{surf}$，无视重力沿**地面 → 墙面 → 天花板**无缝滑行。
   - **内拐角（凹角）判定**：沿 $\vec{v}_{surf}$ 前方探针遇到相邻实心方块侧面时，平滑将 $\vec{n}$ 切换到新阻挡面的反法线，转向竖墙或天花板。
   - **外拐角（凸角）判定**：脚底/背面支撑方块变为空且垂直折角相邻格存在该方块延伸侧面时，沿凸棱自动包绕转向新面；若完全悬空（如冲出平台悬崖），立即脱离切面转为站立纸片缓降态。
3. **弹离操作**：
   - 任意时刻按下 **`Space`（跳跃键）**，立即脱离 `SURFACE_CLING`，并获得沿表面外法线 $\vec{n}$ 与微弱向上叠加的弹性初速度（$\vec{v} = 0.42\vec{n} + 0.25\hat{y}$）。

### 5.2 自动壁画视角（Camera 钩子）
- 进入 `SURFACE_CLING` 时（`ViewportEvent.ComputeCameraAngles` / 客户端视角钩子），平滑切换至**壁画第三人称微拉远视角**：
  - 相机沿贴面外法线 $\vec{n}$ 与微倾角度后退 `2.6~3.4` 格，带世界视线射线裁剪防穿墙黑屏；
  - 弹离恢复 `STANDING_PAPER` 后视角在 `0.25s` 内平滑插值归位。

### 5.3 站立纸片态（`STANDING_PAPER`）基础物理与模型渲染
- **窄碰撞箱与钻缝**：通过 `EntityEvent.Size` / `EntityMixin` 动态将纸片态碰撞箱缩窄为**扁平盒体**（窄轴宽度 `0.18` 格），能够**侧身钻过铁栏杆缝、玻璃板缝、栅栏缝，或蹲伏滑过门底/半砖底缝**。
- **高空缓降与纸片击退**：下落最大垂直末速限制为常规的 `~25%`，水平附带轻微落叶式正弦飘晃、摔落伤害大幅减免；受击/爆炸 `knockback` 放大 `2.4×~3.2×`。
- **2D 视觉渲染（`LivingEntityRendererMixin` / `PlayerAndLivingScaleHooks` / `EntityRenderDispatcherMixin`）**：
  - 渲染矩阵沿局部 Z 轴（贴面时沿表面法线轴）将缩放压扁至 `0.025f`；`WALL_SPLAT` 时随 `splatTicks` 呈现 `24t` 僵直糊墙 + `16t` 滑落，圆盘阴影压扁成一条细线；
  - 第一人称彩蛋：二维玩家视角下第一人称手臂也同步轻微扁平并下沉。

### 5.4 二维全表面完整材质表现矩阵

| 方块类别 | 示例方块 | 物理 / 状态表现 | 视觉 / 音效 / 玩法联动 |
| :--- | :--- | :--- | :--- |
| **常规实心方块** | 石头、木板、砖块、泥土、混凝土 | 标准阻尼贴面滑行，自由沿地面→墙面→天花板绕角 | 细微“纸张擦过粗墙”沙沙声，标准壁画贴附 |
| **冰面系** | 冰、浮冰、蓝冰 | 摩擦力降至极低（阻尼系数 `0.975~0.988`），惯性极大，如**甩出的扑克牌高速贴面漂移**（二维大运同样在此打滑失控） | 冰面反光与白色滑痕粒子，松开按键仍会滑出很远 |
| **透明玻璃系** | 玻璃、染色玻璃、遮光玻璃 | 近似光滑橱窗，贴面滑速 `+35%`；**双面可视**：玻璃对面可见扁平纸片背面剪影 | 类似压在展柜/橱窗上的贴画，透过玻璃追大运超清晰 |
| **蜂蜜块** | `honey_block` | **强力贴纸胶水**：绝不受重力或水分滑落（支持倒吊天花板），移动速度降至 `25%`（**天然减缓逃窜二维大运的抓捕神器**） | 拉丝粘连音效，挣脱需显式按 `Space` 弹离 |
| **黏液块** | `slime_block` | **纸片弹簧**：一旦以任意面贴附或接触黏液块，立即沿表面法线将纸片人高速弹飞（`1.4×` 反弹冲量） | 清脆弹性音效 + 绿色液滴粒子 |
| **画与书架** | 书架、雕纹书架、实体画作(`Painting`)、告示牌 | **“融进二次元画里”**：贴附在书架或周围 `1.5` 格存在画作实体时高度隐匿，周围非 Boss 怪物丢失仇恨停止追击 | 贴合度拉满，仅极端贴脸会被重新察觉 |
| **缝隙框架系** | 铁栏杆、玻璃板、栅栏、门、活板门、半砖 | 依赖 `0.18` 格极薄碰撞箱，可侧身从栏杆柱缝/门缝或半砖下 `0.5` 格空隙穿行（方便抄近路堵截二维大运） | 无需拆方块即可密室穿梭 |
| **水与雨水** | 水源、流动水、雨水直淋的露天方块面 | **纸张浸湿软化（`wetTicks`）**：无法稳固倒贴天花板；贴竖墙每秒被动下滑；移速降至 `45%` | 滴水粒子 + 纸张发皱暗沉；离水或靠光源 3–4 秒“烘干” |
| **炽热表面** | 岩浆块、营火、火焰、熔岩邻面 | **焦黑碳化**：纸张易燃——受 **2.0× 燃烧伤害**，接触瞬间沿法线抽搐弹离并附带 `charTicks` 焦边 | 爆燃噼啪声 + 黑烟火星 |
| **尖刺与切割面** | 仙人掌、甜浆果丛、尖刺滴水石锥、切石机 | **裁纸危险物**：擦过时播放**尖锐撕纸音效**，造成额外撕裂伤害并打破隐匿 | 飞散大量纸屑碎片粒子（切石机尤甚） |
| **细雪** | `powder_snow` | 压强极小：**无需皮革靴完全不下陷**，可平躺细雪表面像雪橇纸片般高速滑过 | 强化“纸片轻且面积大”的直觉反馈 |
| **吸音与软质表面** | 各色羊毛、地毯、干草块 | 贴面滑行与落地**完全静音**，并通过 `VibrationSystemListenerMixin` 阻断产生雕塑感测（Sculk）振动 | 深暗之域潜行神器 |
| **静电导体表面** | 红石块、充能红石矿/块、避雷针 | **强静电吸附**：顶着微弱水流也不易滑落，贴面移速 `+15%` | 纸片边缘闪烁细小蓝白电火花粒子 |
| **重力散沙系** | 沙子、红沙、砂砾 | 支撑方块悬空坍塌成 `FallingBlockEntity` 时，随方块表面一同被带落触底分离 | 物理联动细节 |

---

## 6. 被撞扁的二维怪物与 Boss 表现

为了兼容原版与全套兼容模组（`Cataclysm`、`Spore`、`Ice and Fire`、`Wither Storm` 等）：
1. **糊墙滑落演出（`WALL_SPLAT` · `40 ticks / 2s`）**：前 `24 ticks` 僵直死死拍在墙上/地板上，后 `16 ticks` 顺着墙面滑落回地面转为 `STANDING_PAPER`。
2. **完整材质规则与原生技能零破坏**：压扁后的怪物/Boss 同样受冰面甩飞、火双倍烧伤、水浸减速、受击高击退、高处缓降影响，但**完全保留其原生 AI、血条、原版或 Mod 专属技能**（甚至变成活纸片照样对你吐龙息或抡大锤）。
3. **安全有界的二维怪物贴墙追击**：普通中小型近战怪（碰撞箱宽 `<= 3.5`）在目标站高处时，每 `120–180 ticks` 触发一次限时 `<= 80 ticks` 的贴墙滑行追击；超大体型 Boss（宽 `> 3.5`）不做爬墙防穿模卡死。

---

## 7. 跨收容物联动、档案与配置项

### 7.1 物品与收容物联动
1. **`ContainmentBoxItem`（`SEALED_DAYUN = "dayun_truck"`）**：
   - 点主世界三维 `DayunTruckEntity`（重卡或汽车人）：拒收，提示需前往二维夹层驯服本体；
   - 点未驯服 `DayunFlatEntity`：提示请先不持收容盒直接右键骑乘驯服至 100%；
   - 点 `isTamed == true` `DayunFlatEntity`：封入收容盒并置 `DayunWorldData.setContained(true)`；工具栏悬停展示 `已收容 MEME-006【OOB-大运】`（[OobTooltipRenderer.java](file:///D:/abovethememe/src/main/java/com/abovethememe/client/gui/OobTooltipRenderer.java) 与 [ContainmentBoxItem.java](file:///D:/abovethememe/src/main/java/com/abovethememe/item/ContainmentBoxItem.java)）；潜行右键盒子放归野外。
2. **`MEME-002` 概念刀（`ConceptKnifeDispatcher` / `ModMechanicInspector`）**：
   - **左键斩断三维冲锋**：用概念刀左键劈砍正在冲锋的 `DayunTruckEntity`（一阶段或二阶段汽车人），可直接斩断动量（弹反火花并提前强迫其折叠渗入 `FOLD_INTO_2D`）；
   - **解构恢复三维**：右键二维生物或按 `X` 打开自身解构面板，列出条目 `[物理降维·MEME-006] 二维纸片化 (OOB-大运)`，点击 `[切下]` 产出特性样本纸并立即将目标恢复饱满三维肉体（可贴给其他生物使其变二维！）。
3. **`MEME-005` 作者之笔（`RealityLogLedger` / `RealityLogRewriter`）**：
   - 实时实录写入 `[DAYUN_AMBUSH]`、`[DAYUN_MECH]`、`[DAYUN_2D_FLATTEN]`、`[DAYUN_CONTAINED]`；在终端篡改实体的二维标记行即可在三维与二维之间自由改写。
4. **`OobArchiveRepository`（OOB-CN 档案终端）**：
   - 新增 `MEME-006【OOB-大运】` 完整四层档案（表象层/认知层/解构层/真相层），详述躲过一撞触发汽车人变形规程、二维夹层骑乘驯服规范与 13 类表面测试结果。

### 7.2 `ServerConfig` 完整可调项（默认值与范围）

| 配置键 | 默认值 | 范围 | 用途 |
| :--- | :--- | :--- | :--- |
| `enableDayunAnomaly` | `true` | `boolean` | 是否允许未收容状态下野外随机出没 OOB-大运 |
| `dayunMinIntervalSeconds` | `180` | `20..7200` | 两次突发刷新之间的最小间隔（秒） |
| `dayunMaxIntervalSeconds` | `480` | `30..14400` | 两次突发刷新之间的最大间隔（秒） |
| `dayunCrashDamageRatio` | `0.25` | `0.0..1.0` | 撞击/拍扁按最大生命扣除的比例（钳制在 `6..28`） |
| `dayunMechChaseTicks` | `160` | `40..600` | 躲过一撞后汽车人形态追击超时长度（ticks） |
| `dayunFlatTameSeconds` | `7` | `2..30` | 二维夹层中骑乘驯服二维大运的基准时长（秒） |
| `dayunKeep2dAcrossDeath` | `true` | `boolean` | 二维纸片化状态是否在死亡重生后继续保留 |
| `dayunBreakSoftPlants` | `false` | `boolean` | 冲锋时是否顺带碾碎花草雪层（实体方块永不破坏） |
| `enableMonsterWallClimb` | `true` | `boolean` | 被压扁的小型近战怪物是否启用限时贴墙追击 |
| `dayunAllowTamedJoyride` | `true` | `boolean` | 二维大运驯服满 100% 且未入盒时是否可贴墙骑行兜风 |

---

## 8. 精确代码落点清单与 4 阶段实施/测试验收方案

### 8.1 代码落点文件清单

| 类型 | 文件路径（均在 `com.abovethememe` / `resources` 下） | 职责摘要 |
| :--- | :--- | :--- |
| **新增** | `capability/flat2d/IFlat2dCapability.java`, `Flat2dCapabilityImpl.java`, `Flat2dCapabilityProvider.java`, `Flat2dCapabilityEvents.java` | 所有 `LivingEntity` 的 `is2d` / 贴面 / 湿润 / 糊墙数据契约与同步 |
| **新增** | `world/DayunWorldData.java`, `core/dayun/DayunManager.java` | 世界单例封存状态、胎印轨迹协调与盲区刷新调度 |
| **新增** | `entity/DayunTruckEntity.java`, `entity/DayunFlatEntity.java` | 三维双态投射（重卡→汽车人）与二维夹层逃窜/骑乘驯服本体 |
| **新增** | `client/render/DayunTruckRenderer.java`, `client/render/DayunFlatRenderer.java`, `client/render/DayunTireTrackRenderer.java` | 九部件变形骨架渲染（含 `try/finally`）、二维贴纸渲染与胎印环形缓冲 |
| **新增** | `core/dayun/Flat2dPhysicsHandler.java`, `core/dayun/Flat2dSurfaceMatrix.java`, `client/dayun/Flat2dCameraHandler.java` | 切面正交基运动、凹凸角转面、13 类材质效果及壁画相机 |
| **新增** | `network/SyncFlat2dPacket.java`, `network/Flat2dInputPacket.java`, `network/SyncDayunTrailPacket.java` | 三包同步协议，所有浮点与字符串走有限值与边界清洗 |
| **修改** | `registry/ModEntities.java`, `registry/ModDamageTypes.java`, `network/ModNetwork.java`, `config/ServerConfig.java` | 注册 `DAYUN_TRUCK`/`DAYUN_FLAT`、专属伤害类型、网络包与配置 |
| **修改** | `item/ContainmentBoxItem.java`, `client/gui/OobTooltipRenderer.java`, `client/gui/OobArchiveRepository.java` | `SEALED_DAYUN` 封存/放归与档案终端页面 |
| **修改** | `core/conceptknife/ModMechanicInspector.java`, `ConceptKnifeDispatcher.java`, `core/authorbrush/RealityLogLedger.java` | 概念刀左键切停大运 & 剥离二维还原三维、作者之笔实录联动 |
| **修改** | `mixin/EntityMixin.java`, `LivingEntityMixin.java`, `ServerGamePacketListenerImplMixin.java`, `VibrationSystemListenerMixin.java` | 窄碰撞箱、二维物理 `travel`、联机爬墙防飞行踢出、羊毛贴面静音 |
| **修改** | `mixin/client/LivingEntityRendererMixin.java`, `EntityRenderDispatcherMixin.java`, `client/render/PlayerAndLivingScaleHooks.java`, `zh_cn.json` | 通用 2D 压扁矩阵/细线阴影渲染与中文词条 |

### 8.2 分阶段实施与验证门禁

1. **Phase 1（能力与网络骨架）**：完成 `IFlat2dCapability` + `ModNetwork` 三包 + `DayunWorldData`；编写纯 ASCII JUnit 单元测试覆盖序列化、跨维度保留与 `Flat2dInputPacket` `NaN`/`Infinity`/越界清洗。
2. **Phase 2（双态投射 + 二维夹层骑乘驯服收容）**：完成 `DayunTruckEntity`（5 状态机）、`DayunFlatEntity`（隐身过滤、胎印、甩尾驯服）、`DayunManager`、`ContainmentBoxItem` 封存/放归与服务端联机防踢 Mixin。
3. **Phase 3（全表面二维物理 + 壁画相机 + 13 类材质）**：完成 `Flat2dPhysicsHandler`、`Flat2dSurfaceMatrix`、`Flat2dCameraHandler`、窄缝 `EntityMixin` 与 `VibrationSystemListenerMixin`。
4. **Phase 4（全生物 2D 渲染 + 跨收容物联动 + 全量压测验收）**：完成 `DayunTruckRenderer`/`DayunFlatRenderer`/`DayunTireTrackRenderer`、`LivingEntityRendererMixin` 压扁与 2 秒糊墙、概念刀/作者之笔复原、档案集成；通过：
   - `.\gradlew.bat --no-daemon build --offline`（全部 JUnit 纯 ASCII 测试 100% 通过）
   - `.\gradlew.bat --no-daemon -PcompatExtremeTest runGameTestServer --offline`（含 18 真实模组 + 大运双态与多人二维驯服收容端到端实机 GameTest 全部通过）
   - `abovethememe.refmap.json`（含 `data.searge` 映射 `empty=0`）。
