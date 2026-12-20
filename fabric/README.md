# 模因之上 · Fabric 预览版

用概念刀把斧头的去皮能力和锄头的耕地能力贴到同一颗苹果上。拿苹果点横放的原木，再点泥土。原木仍然横着，泥土变成耕地，斧头和锄头各自失去刚切走的能力。

## 安装

下表列出预览版对应的安装组合。已有 Fabric 实例时，从同一行选取模组与 Fabric API，放进该实例的 `mods` 文件夹。联机时服务器和所有玩家用同一行。更换加载器或游戏版本前另存一份世界和相册。已安装同版 Fabric API 的实例只需添加模组。

| Minecraft | Java | Fabric Loader | Fabric API | 模组文件 |
| --- | --- | --- | --- | --- |
| 1.20.1 | 17 | 0.18.6 | 0.92.6+1.20.1 | `abovethememe-MC1.20.1-Fabric-1.1.0-preview.7.jar` |
| 1.21.1 | 21 | 0.18.6 | 0.116.6+1.21.1 | `abovethememe-MC1.21.1-Fabric-1.1.0-preview.7.jar` |
| 26.3 | 25 | 0.20.1 | 0.170.0+26.3 | `abovethememe-MC26.3-Fabric-1.1.0-preview.10.jar` |

26.3 采用[独立的构建入口](26.3/README.md)，保留前两版的安装包和构建命令。新交互详见[概念刀的漂浮丝线](../docs/概念刀-漂浮丝线.md)。

- 同一实例只留一份模因之上，避免把 Forge、NeoForge 的 JAR 混进来。
- 客户端选项在 `config/abovethememe-client.json`，服务端规则在 `config/abovethememe-server.json`。单人世界的服务端配置也在该实例的 `config` 下。
- 相册在 `config/abovethememe/photos`。相机默认保留快门前后各 15 分钟，实际长度受已有历史和后续录制时长影响。服务端可改 `photo_camera` 开头的选项。

## 玉龙基地

纸、铜锭、红石粉各一份合成小时接入片。拿在手里对空右键，再按 **I** 展开 3614 号门。也可以在主世界找井盖。详见[玉龙基地与小时](../docs/玉龙基地与小时.md)。

## 上手试试

| 玩法 | 默认操作 |
| --- | --- |
| 龙脊 | 手持右键融入身体。R 打出真龙虚影，Y 开启或取消九龙拉棺，N 上棺或下棺。 |
| 驾棺 | W 加速，视角和 A、D 转向，S 刹车再倒退，空格越障。F5 切到斜前方能看到整队龙的先后动作。 |
| 概念刀 | 主手持刀，X 解构自己。副手拿物品时，Shift 加 X 解构副手物品。可以把踏雪从皮靴上单独切走，保暖留给皮靴。 |
| 留影相机 | 记录模式会继续跟随外面的被摄者，封印模式会收走目标。拿相片对空右键，向前走进入照片。 |
| 打不碎的鸡蛋 | 手持时用 U 预设单向观看。结契后可再用 U 切换，J 控制共感画面。手持概念刀按 J 会切断结契。 |

按键以游戏里的实际绑定为准。[龙脊完整玩法](../docs/龙脊-九龙拉棺玩法.md) 另有出拳、失智、肉搏和双人演示说明。

## 移植范围

各版从同一仓库各自对应的源代码构建，包含概念刀、作者之笔、留影相机、鸡蛋、伪人、大运、纹身贴、龙脊等现有内容。保留了原有 Forge 和 NeoForge 构建。Fabric 侧使用注册表、网络、实体跟踪、渲染和 Transfer API，并在游戏调用处衔接切割、嫁接、掉落、装备和持久化逻辑。

仅在 Forge 或 NeoForge 提供的能力、事件、饰品槽和私有渲染接口不会自动出现在 Fabric 上。可选 Trinkets 读取和外部能源接口仍需在相应整合包里逐项检验。不同加载器混连、直接转换整套旧存档、第三方光影及所有模组的私有行为均未覆盖。

## 从源码构建 1.20.1 和 1.21.1

在 `fabric` 目录运行。Gradle Wrapper 为 8.13，Loom 为 1.10.5。使用 JDK 21 启动 Gradle，双版本构建需要 Gradle 可找到 JDK 17 和 21。生成步骤只用 Python 3 标准库，可通过 `-Ppython=可执行文件路径` 指定解释器。

```powershell
.\gradlew.bat build
.\gradlew.bat "-Pmc=1.20.1" build
.\gradlew.bat "-Pmc=1.21.1" build
```

第一条同时构建两版。后两条用于只构建对应版本。成品在各自的 `build/libs` 下。Linux 和 macOS 可把脚本换成 `./gradlew`，并按需要指定 `-Ppython=python3`。

- `prepare.py` 按版本读取根项目与 `neoforge/shared-sources.txt`，生成源码、资源和监听器索引。更新玩法请编辑原始源码或 Fabric 适配文件，生成目录会自动刷新。
- `vanilla.py` 和 `injections.py` 负责替换加载器扩展和调整注入位置。共有的适配代码在 `shared/java`，网络协议、属性等有差异的部分在各版本的 `src/main`。
- 测试使用单独的 `build/qa`。测试参数会禁用发行 JAR 任务。生成可安装包请另行执行不带测试参数的 `build`。

## 验证 1.20.1 和 1.21.1

```powershell
.\gradlew.bat -PfeatureTests runServer --continue
```

两版各 68 项游戏测试，覆盖真实物品使用、重生、九龙、伪人、大运、鸡蛋、纹身贴、字诀与相机跨区块录制等。报告在 `<版本>/build/qa/server/reports/tests.xml`。快速检查可把 `-PfeatureTests` 换成 `-PgameTests`。

Windows 下可用仓库的独立桌面启动一次客户端自检。这个命令只在隔离桌面创建临时测试世界，结束后退出。

```powershell
python ..\tools\photo_desktop.py "-Pmc=1.21.1" -PclientTest runClient
```

将版本改成 `1.20.1` 可测另一版。最终安装包还在独立 Fabric Loader 环境下用两个客户端做了本机回环联机验证，覆盖驾驶、转向、旁观、巨化、解除以及 X 键打开和关闭解构窗口。
