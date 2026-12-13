# 模因之上 · Minecraft 1.21.1

**0.8.4.1-beta.1** 基于 Forge 1.20.1 的 0.8.4。独立的 NeoForge 构建位于本目录，根目录的 Forge 工程、运行目录和发布包保持原样。

## 安装与存档

1. 建立单独的 Minecraft 1.21.1 实例，使用 Java 21 和 NeoForge 21.1.244。客户端和服务器使用同一版模组。
2. 将 `abovethememe-MC1.21.1-NeoForge-0.8.4.1-beta.1.jar` 放进这个实例的 `mods`。不要同时放入 1.20.1 Forge 包。
3. 先在新世界试用。联机前请确认双方都装了对应版本的依赖。

**保留原版实例和完整存档备份。** 跨版本验证只使用完整副本。加载缺少的注册项时游戏可能直接替换方块或移除物品、附魔及维度数据。遇到缺失提示，退出并补齐模组，重新从未转换的备份制作测试副本。请勿把新版保存过的世界放回旧版。

本模组导入旧实体的六类能力记录和 `ForgeData` 中以 `abovethememe:` 开头的持久字段。已存在的 NeoForge 数据优先。第三方模组的私有数据、脚本和注册项须由对应模组迁移。旧整合包中的 Spore、Phayriosis、Avaritia 等内容仍需逐项验证。

## 可以试的玩法

- 用概念刀切下剑的锋利，贴到苹果上。收起刀、把刀移出背包，检查旁观者能看到的物品提示。重新读档后再切回。
- 把火焰附加给船，乘船攻击再下船对比。将力量和火矢交给脚下的平台，比较站在平台内外放出的箭。
- 切走工作台界面或已装料的熔炉。把它装到方块上，用漏斗测试输入输出，让另一位玩家打开界面后再试拆除。
- 试试关系切割、特性二次拆分、化身电流、食用死亡、二维贴壁和大运伏击。使用作者之笔时可检查异化改写与回滚。

## 开发和复测

在仓库的 `neoforge` 目录用 JDK 21 执行以下命令。首次构建需要下载依赖。

```powershell
.\gradlew.bat clean build
.\gradlew.bat runClient
.\gradlew.bat runServer
.\gradlew.bat -Pcompat runGameTestServer
```

成品位于 `build/libs`。客户端、独立服务端、GameTest 分别使用 `run/client`、`run/server`、`run/gametest`。独立服务端首次运行时请阅读其 EULA。打包任务排除测试类和测试场地。

额外的跨模组用例需要自行准备 Mutant Monsters 21.1.1 和 Puzzles Lib 21.1.66 的 1.21.1 NeoForge 版本，放在 `run/gametest/mods` 下，再执行以下命令。

```powershell
.\gradlew.bat -Pcompat -Pmutantmonsters runGameTestServer
```

| 已执行的检查 | 结果 |
| --- | --- |
| 纯净 NeoForge GameTest | 276 项通过 |
| 加载 Mutant Monsters 与 Puzzles Lib | 277 项通过，包含上面 276 项 |
| Forge 1.20.1 单元测试 | 136 项通过 |
| 本地 1.21.1 客户端 | 已进入旧世界副本并重新读档，检查概念刀、作者之笔、中文界面和二维化状态 |

跨模组用例从真实的 `mutantmonsters:hulk_hammer` 读取攻击加成，切下并将纸张序列化后交给苹果，检查原锤失去加成、无法重复切取、重载苹果后加成相同。该测试仅覆盖这一属性。原 Forge 整合包专属的测试保留在旧工程中。尚未完成整包迁移、全部特效逐帧对照或多台真实客户端的长时间联机验证。

## 两个版本如何维护

- 共享贴图、模型、语言文件和声音取自根工程的 `src/main/resources/assets`。NeoForge 的元数据、数据包、网络、附件、物品组件和版本相关的 Mixin 独立维护。
- `shared-sources.txt` 列出直接从根工程编译的 161 个 Java 文件。构建时由 `syncSharedSources` 同步至生成目录。修改这些文件后需验证两个版本。
- 同一文件若要分开维护，先从清单移除，再把新版实现放到本目录下相同的源码路径。新增版本专属文件只会在对应工程编译。
