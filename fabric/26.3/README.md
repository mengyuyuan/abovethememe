# 模因之上 · Fabric 26.3

在 Minecraft 26.3 的 Fabric 实例中体验[概念刀的漂浮丝线](../../docs/概念刀-漂浮丝线.md)。本次预览沿用原有的玩法代码，包括概念刀、作者之笔、留影相机、打不碎的鸡蛋、伪人、大运、纹身贴、龙脊和玉龙基地。旧版的安装与构建说明见[上级目录](../README.md)。

## 安装

| 组件 | 本次验证使用的版本 |
| --- | --- |
| Minecraft | 26.3 |
| Java | 25 |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.170.0+26.3 |
| 模因之上 | `abovethememe-MC26.3-Fabric-1.1.0-preview.11.jar` |

将该模组和对应的 Fabric API 放进这个实例的 `mods` 目录。多人游戏在服务端与客户端都安装同一版本。已有其他版本世界时，建议另建实例，先备份存档和相册。不同加载器之间的整档迁移、混连、第三方光影和其他模组的私有行为仍需在实际整合包里验证。

## 构建与验证

在本目录使用 JDK 25 和 Python 3.10 或更高版本。生成步骤只用 Python 标准库。通过 `-Ppython=可执行文件路径` 指定非默认解释器。本项目使用独立的 Gradle 9.6.0 Wrapper 和 Fabric Loom 1.17.21。

```powershell
.\gradlew.bat build
```

输出位于 `build/libs`。Linux 或 macOS 将命令中的 `.\gradlew.bat` 换成 `./gradlew`。运行以下单独的测试任务时，构建会停用安装包任务，测试入口与测试场景单独生成。

```powershell
.\gradlew.bat -PfeatureTests runServer
python ..\..\tools\photo_desktop.py -PclientTest runClient
```

第一条运行服务端 GameTest，报告位于 `build/qa/server/reports/tests.xml`。第二条仅用于 Windows，在隔离桌面运行客户端流程，检查角色、龙脊和概念刀等实际交互。背包流程会打开剑的丝线，再在创造物品栏拿起食物特性纸，右键一叠钻石，核对纸的位置及服务端和客户端各自的产物数量。概念刀流程会右键生物取走叫声，再按 X 解构自己，检查穿戴装备、切下脚步与收到特性纸。随后把刀移入普通背包格，主手持纸给掉落的钻石附加食性，再解构背包中的钻石剑。测试目录为 `build/qa/client`。客户端和服务端测试请分开执行。

## 维护

- `port.py` 从既有 Fabric 1.21.1 的游戏逻辑和公共代码生成本地中间文件。中间文件位于本目录的 `build/shared` 和 `build/generated`，无需改写旧项目的构建产物。
- `relocations.json` 及同级脚本适配类型和方法。数据、物品、着色器分别由 `resources26.py` 和 `shaders.py` 处理。原生客户端渲染、存档桥接和注入等代码在 `src/main`，同路径的原生类优先。
- 对通用替换无法表达的差异，`amend.py` 按源文件相对路径应用 `patches` 中的补丁。上下文缺失或不唯一会让生成失败。共享逻辑有变化时，请核对报错的源文件和补丁，修改对应脚本或补丁后重新构建。直接改 `build/generated` 会在下一次生成时被覆盖。
- 客户端或服务端测试完成后，重新运行不带测试参数的 `build` 生成玩家安装包。
