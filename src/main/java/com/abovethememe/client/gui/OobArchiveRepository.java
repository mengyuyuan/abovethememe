package com.abovethememe.client.gui;

import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAnomalyArchiveRecord;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Canonical OOB-CN Headquarters Archive Data Repository.
 */
public final class OobArchiveRepository {

    public enum TruthLayer {
        SURFACE("表象层"),
        COGNITION("认知层"),
        DECONSTRUCTION("解构层"),
        TRUTH("真相层");

        private final String label;

        TruthLayer(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum BlockKind {
        HEADING,
        PARAGRAPH,
        NOTE,
        BULLET,
        DIVIDER
    }

    public record ArchiveBlock(BlockKind kind, String text, boolean redacted) {
        public static ArchiveBlock heading(String text) {
            return new ArchiveBlock(BlockKind.HEADING, text, false);
        }

        public static ArchiveBlock para(String text) {
            return new ArchiveBlock(BlockKind.PARAGRAPH, text, false);
        }

        public static ArchiveBlock note(String text) {
            return new ArchiveBlock(BlockKind.NOTE, text, false);
        }

        public static ArchiveBlock bullet(String text) {
            return new ArchiveBlock(BlockKind.BULLET, text, false);
        }

        public static ArchiveBlock divider() {
            return new ArchiveBlock(BlockKind.DIVIDER, "", false);
        }

        public static ArchiveBlock secretNote(String text) {
            return new ArchiveBlock(BlockKind.NOTE, text, true);
        }

        public static ArchiveBlock secretPara(String text) {
            return new ArchiveBlock(BlockKind.PARAGRAPH, text, true);
        }
    }

    public record ArchiveEntry(
            String id,
            String code,
            String title,
            String tierLabel,
            int tierColorRgb,
            String infoDepth,
            String clearanceLabel,
            String judgeBasis,
            Map<TruthLayer, List<ArchiveBlock>> layers
    ) {
        public List<ArchiveBlock> getLayerBlocks(TruthLayer layer) {
            return layers.getOrDefault(layer, List.of());
        }
    }

    private static final List<ArchiveEntry> ENTRIES = buildEntries();
    private static volatile List<ArchiveEntry> DYNAMIC_ENTRIES = List.of();

    private OobArchiveRepository() {
    }

    public static void setDynamicCustomEntries(List<CustomAnomalyArchiveRecord> records) {
        if (records == null || records.isEmpty()) {
            DYNAMIC_ENTRIES = List.of();
            return;
        }
        List<ArchiveEntry> built = new ArrayList<>(records.size());
        for (CustomAnomalyArchiveRecord r : records) {
            Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
            map.put(TruthLayer.SURFACE, List.of(
                    ArchiveBlock.heading("表象观测记录 · " + r.code()),
                    ArchiveBlock.para(r.surfaceText()),
                    ArchiveBlock.bullet("载体物品：" + r.itemId()),
                    ArchiveBlock.bullet("设定权能：" + String.join(" / ", AuthorAnnotationManager.describeFlags(r.flags())))
            ));
            map.put(TruthLayer.COGNITION, List.of(
                    ArchiveBlock.heading("认知层 · 执笔人批注契约"),
                    ArchiveBlock.bullet(r.script().isBlank() ? "持有或使用该器物即可触发所书写的朱批规则。" : ("绑定触发剧本：「" + r.script() + "」"))
            ));
            map.put(TruthLayer.DECONSTRUCTION, List.of(
                    ArchiveBlock.heading("解构层 · 执笔造物印记"),
                    ArchiveBlock.note("由【MEME-005 作者之笔】在当前世界亲自编撰写入，支持通过跨存档手稿剪贴板搬运至其他宇宙。")
            ));
            map.put(TruthLayer.TRUTH, List.of(
                    ArchiveBlock.heading("真相层 · 新增在案异常"),
                    ArchiveBlock.secretPara(r.truthText())
            ));
            built.add(new ArchiveEntry(
                    "custom_" + r.code(),
                    r.code(),
                    r.title(),
                    r.tierLabel(),
                    r.tierColorRgb(),
                    "执笔自创",
                    "自创档案级",
                    r.surfaceText(),
                    map
            ));
        }
        DYNAMIC_ENTRIES = List.copyOf(built);
    }

    public static List<ArchiveEntry> getEntries() {
        List<ArchiveEntry> merged = new ArrayList<>(ENTRIES.size() + DYNAMIC_ENTRIES.size());
        for (ArchiveEntry entry : ENTRIES) {
            if ("madubiao".equals(entry.id())) {
                merged.add(buildMadubiaoEntry());
            } else {
                merged.add(entry);
            }
        }
        if (!DYNAMIC_ENTRIES.isEmpty()) {
            merged.addAll(DYNAMIC_ENTRIES);
        }
        return merged;
    }

    private static String formatTicksDurationZh(int ticks) {
        int safeTicks = Math.max(1, ticks);
        if (safeTicks % 1200 == 0) {
            return (safeTicks / 1200) + " 分钟";
        }
        double sec = safeTicks / 20.0;
        if (sec >= 60.0) {
            return String.format(java.util.Locale.ROOT, "%.1f 分钟", sec / 60.0);
        }
        if (safeTicks % 20 == 0) {
            return (safeTicks / 20) + " 秒";
        }
        return String.format(java.util.Locale.ROOT, "%.1f 秒", sec);
    }

    private static List<ArchiveEntry> buildEntries() {
        List<ArchiveEntry> list = new ArrayList<>();
        list.add(buildOverviewEntry());
        list.add(buildConceptKnifeEntry());
        list.add(buildKindnessSwordEntry());
        list.add(buildContainmentBoxEntry());
        list.add(buildMadubiaoEntry());
        list.add(buildBitterPotatoEntry());
        list.add(buildDayunEntry());
        list.add(buildImpostorEntry());
        list.add(buildAimuEntry());
        list.add(buildEggEntry());
        list.add(buildCameraEntry());
        list.add(buildFingerEntry());
        list.add(buildDragonSpineEntry());
        list.add(buildAuthorBrushEntry());
        list.add(buildConceptSampleEntry());
        list.add(buildConceptGraftProtocolEntry());
        list.add(buildEndstreamIndexEntry());
        return List.copyOf(list);
    }

    private static ArchiveEntry buildOverviewEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("OOB-CN 总部定位"),
                ArchiveBlock.para("OOB-CN 是直属国家安全委员会的总部（Headquarters），负责全球异常收容物的研究、编目、管控与模因风险隔离。"),
                ArchiveBlock.note("（档案系统 AI【小时】提示：所有前端读出仅代表当前观测员密级可见文本，严禁超越权限复制底层记录。）"),
                ArchiveBlock.heading("支柱一：五大存在等级体系"),
                ArchiveBlock.bullet("1 级 · 安稳级（STABLE / 安全）：规律已被完全掌握，可安全利用，无直接危险性，是已被驯化的工具。"),
                ArchiveBlock.bullet("2 级 · 凶险级（PERILOUS / 危险）：规律未完全掌握，存在明确而直接的物理危害，是失控的工具。"),
                ArchiveBlock.bullet("3 级 · 异能级（MYSTIC / 神话）：拥有意志、法则或法术般特殊能力，自身即现实规则的管理者。"),
                ArchiveBlock.bullet("4 级 · 定律级（LAW / 规则）：不以常规物理解释为前提，是驱使万物运作的强制底层命令。"),
                ArchiveBlock.bullet("5 级 · 元理级（META / 概念）：凌驾于一切之上，思想与定义本身，“规则”的编写器。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("支柱二：信息深度（1 — 10+ 级）"),
                ArchiveBlock.para("决定收容物在概念对抗中的绝对优先级：同等级收容物之间，信息深度较低者无法对抗信息深度较高者。"),
                ArchiveBlock.bullet("1 级 单一特性  |  2 级 复合特性  |  3 级 条件触发  |  4 级 传播感染"),
                ArchiveBlock.bullet("5 级 自成规则  |  6 级 闭环系统  |  7 级 完整世界  |  8 级 跨维度作用"),
                ArchiveBlock.bullet("9 级 底层定义（改写本宇宙概念）  |  10 级 元定义（修改“定义”本身）  |  10+ 无限信息（元理级专属）"),
                ArchiveBlock.divider(),
                ArchiveBlock.heading("支柱三与四：真实程度 & 档案密级"),
                ArchiveBlock.bullet("四层真实程度：表象层（外观与危害）→ 认知层（过滤后的利用法）→ 解构层（来源与假定理论）→ 真相层（为何存在）。"),
                ArchiveBlock.bullet("五级密级：公开级（PUBLIC）→ 内部级（INTERNAL）→ 行为记录级（BEHAVIORAL）→ 来源分析级（SOURCE）→ 本质研判级（ESSENCE）。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("元分类本质研判"),
                ArchiveBlock.para("在总部高阶研判视角中，“安全”与“危险”本质相同——都是可被穷举与观测的宇宙代码。"),
                ArchiveBlock.bullet("“神话 / 异能”是宇宙代码的管理者。"),
                ArchiveBlock.bullet("“规则 / 定律”是代码的运行机制本身。"),
                ArchiveBlock.secretNote("“概念 / 元理”则是代码的直接编写员。如果一个‘代码编写员’落入单一个体手中，而他开始把世界规则切成碎片……——【小时】")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.heading("关于【模因之上】观测域"),
                ArchiveBlock.secretPara("当某个方块沙盒世界与 OOB 总部数据库发生概念共鸣时，原属于不同维度（寄生虫、真菌、幽匿、巨龙、泰坦乃至窗外操作系统）的规则代码被允许在同一把名为「刀」的元理裁纸刀下解构重组。"),
                ArchiveBlock.secretNote("档案长批注：不要试图统计当前究竟切下了多少条法则。记住，观测行为本身也在切开被观测者的定义边界。")
        ));
        return new ArchiveEntry(
                "overview", "OOB-CN 总纲", "异常项目档案总则",
                "本质研判", 0xC9A853, "档案系统", "公开 — 本质研判",
                "OOB-CN 总部最高档案架构标准与四柱分级说明", map
        );
    }

    private static ArchiveEntry buildConceptKnifeEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("1. 基础信息"),
                ArchiveBlock.bullet("编号：OOB-概念刀 ——【定义切割者】"),
                ArchiveBlock.note("（注：该编号由收容物自行定义。任何试图为其分配数字编号的行为均告失败——数字会在记录介质上自行分解为无法辨认的笔划。）"),
                ArchiveBlock.bullet("等级：元理级 / 概念（Conceptual）   |   信息深度：10+ 级（无限信息）"),
                ArchiveBlock.para("判定依据：该物体的切割对象并非物质或能量，而是“定义”本身。它通过修改目标物概念边界内的“连续性”语义来实现切割。其效果覆盖物理实体、时空结构、次元壁垒、现实与虚构的界限，乃至“可切割”这一概念本身。"),
                ArchiveBlock.heading("2. 描述（表象层）"),
                ArchiveBlock.para("OOB-概念刀的外观不具备恒定形态。根据 47 名观察者独立提交的素描报告，其最常呈现的形象是一把刃长 15 厘米左右的单刃刀，但无人能就刀柄材质（骨骼、黑木或不存在）、刃身颜色（哑光黑、水银色或自身后方的背景色）达成一致。"),
                ArchiveBlock.para("唯一稳定的视觉特征是一道沿刀刃中轴线流动的、比绝对黑色更暗的线状结构——研究员██称之为“没有厚度的裂隙”。握持者均报告称它不具备重量，但每次挥动时，手腕会感受到“一个完整的句子从中间被撕开时产生的反作用力”。"),
                ArchiveBlock.note("OOB-概念刀不能被“放在”桌面上。它只能被“握持”或“不存在于当前坐标系”。（档案管理员注：此条描述已录入 7 次，每次录入后自动浮现，来源不明。）")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.note("将概念刀放在背包里，就能辨认自己和眼前生物、方块的嫁接痕迹。把刀收进箱子，痕迹便从视野里消失，规则仍在生效。"),
                ArchiveBlock.note("蒸汽井实验　将水的流动性接给自己，站在岩浆块上等一秒。朝高处的出口移动，潜行落地。若雾一直贴地，可检查身上是否还带着铁砧重力。"),
                ArchiveBlock.note("截住这一刻　副手留空，持刀潜行右键正在下落的生物。它将在触地前停住。用纸右键放行。也能切走正在酿造的一批进度，潜行贴给已开酿同一配方的另一台。补纸或取回用 X。"),
                ArchiveBlock.note("只动一条关系　让追你的怪改追盔甲架，或持刀按 X 把自己的座位转去另一辆车。切农民的岗位要找空堆肥桶。切村庄英雄折扣后，用纸右键队友。持刀按 X 可切回，纸对空使用可放回。"),
                ArchiveBlock.note("观察技能　先用原件，再用刀查看触发、耐久、冷却和背包减少。未知不代表免费。同次出现的实体不一定属于这招。"),
                ArchiveBlock.note("分开龙息　冰火传说龙息可拆声画和实效。朝向方块只在红石上升沿放一波声画。食物不能猜测攻击目标。来源未加载时保留纸张。新拆的两半有相同配对号，冷却结束后双手各持一张，潜行对空右键合并。"),
                ArchiveBlock.note("化身电流　空手右键红石粉入线。中继器逐个等待，比较器按侧面输入判断。减到零或锁定就不能通过。闭环一圈后松开方向键再按。"),
                ArchiveBlock.note("找回刀锋　原刀按 X 可查看部件去向。雨停时不在线或背包已满，重进后召回切割，再把纸贴回原刀。召回会使旧纸和原载体的同一份能力失效。"),
                ArchiveBlock.note("最后一息　先封存生物的死亡，等它受到致命伤，再在它身边 12 格内把纸贴给放下的蛋糕。只有第一口致死。还可贴给单份食物或饲料。蛋糕被拆，贴纸者持刀按 X 领回。"),
                ArchiveBlock.note("拆分等待　用刀切下漏斗的等待，副手拿纸再切。前段贴回原漏斗，后段贴给酿造台，每批酿好后停四刻。用刀取回两段，左右手各持一张，潜行对空右键拼合。纸丢了可回原漏斗召回。"),
                ArchiveBlock.note("随身界面　将箱子或工作台的界面嫁接给物品。拿着它对空右键就能打开。箱子特性共用个人箱，界面核心随物品单独存放。"),
                ArchiveBlock.note("门身实验　持刀右键下界传送门、末地传送门或末地折跃门的门面，切下门身。纸对空右键变成门，右键同伴能让他变成门。拆掉旧框不会复原。下界出口随门身坐标换算，末地门可往返，折跃门沿用原落点。持刀按 X 可切回。门与液体默认保留原材质，可在客户端设置开启皮肤兼容。"),
                ArchiveBlock.heading("特性一：“物之切离”（认知层 | 信息深度 3 级）"),
                ArchiveBlock.para("触发条件：握持者主观认定某实体或非实体属于一个“概念上的完整单元”，并以刃部划过其占据的空间。目标物的“连续性”定义在切割轨迹上被撤销，分离后的两部分成为彼此毫无关联的独立存在。"),
                ArchiveBlock.bullet("实验记录 E-01：切割一只活体小鼠，分离后的头与躯干各自存活 2 小时 17 分钟，表现为完全独立的代谢与神经反射，互不感知。"),
                ArchiveBlock.bullet("实验记录（语义切离）：切割研究员 K███ 的“愧疚感”。切割后他能完整叙述肇事逃逸的全部经过，却再不认为“愧疚”与自己有任何关联；面部肌肉仍会不自主做出悲伤表情，本人将其解释为“某种面部痉挛”。"),
                ArchiveBlock.divider(),
                ArchiveBlock.heading("特性二：“时之切离”（认知层 | 信息深度 8 级）"),
                ArchiveBlock.para("触发条件：将刃部对准一段连续的时间进程纵向劈砍，目标时间段从因果链中切离。世界线自动弥合切口，被切下的一段坍缩为可触碰的“时间切片”。"),
                ArchiveBlock.bullet("实验 T-03：切除 2023 年 11 月 7 日 14 时 03 分 12 秒至 17 秒的 5 秒区间。全基地原子钟群同步跳过 5 秒；一名初级研究员自此每天清晨醒来都发现牙刷是湿的。"),
                ArchiveBlock.divider(),
                ArchiveBlock.heading("实战捕获 · 留住对方刚才那一招"),
                ArchiveBlock.bullet("先让生物实际施展招式，再持刀右键解构。搜索「实战」可查看捕获的同刻弹幕、模组伤害与命中状态。未见过的招式可能需要再观察一次。"),
                ArchiveBlock.bullet("切下后将特性纸贴给自己或合适的目标。默认按 [V] 选择招式，按 [G] 施展。弹幕保留射速和散射方向，伤害法则沿用来源模组的类型。"),
                ArchiveBlock.heading("沙盒实战交互：如何触发各项切离"),
                ArchiveBlock.bullet("万物借形与附着：在工作台与任意物品合成、背包右键点物或铁砧改名含“刀”，可附着概念；单独放入合成格无损拆回。"),
                ArchiveBlock.bullet("左键腰斩 / 右键解构 / [X] 自剖 / 长按破壁：左键腰斩最大生命并落血条；短按右键对准生物/方块/物品/自身打开解构台；按 [X] 对自身进行概念剖解（含安全切离自身异常状态）；Shift + 空副手 + 长按右键 1.5 秒切开 Windows 桌面裂缝（真之切离）。"),
                ArchiveBlock.bullet("快捷键体系：[X] 自身 / [Shift+X] 副手  |  [Z] 时停 / [Shift+Z] 倒流 2 秒  |  [C] 瞬移 / [Shift+C] 护盾(看天撕裂)  |  [B] 覆写 / [Shift+B] 净化  |  [G/V] 绝技。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("特性三：“真之切离”（解构层 | 信息深度 9 级）"),
                ArchiveBlock.para("将刃部刺入任一叙事媒介并横向切割，可切开“虚构世界”与“现实”之间的边界。被切离的虚构元素将在现实获得实体，原始叙事文本平滑改写自身以掩盖空缺。"),
                ArchiveBlock.bullet("实验 N-01：切割初版《爱丽丝梦游仙境》中的柴郡猫后，一只能够渐隐渐现的猫科实体出现在实验室；所有存世副本关于柴郡猫的段落同步变成“一只始终在场的、不笑的猫”。"),
                ArchiveBlock.secretNote("实验 N-01 监控补充：那只猫在深夜会对空无一人的墙角咧开嘴，唇语分析结果为：“请你把我放回去。”"),
                ArchiveBlock.divider(),
                ArchiveBlock.heading("特性四：“自我定义” & 不可逆代价"),
                ArchiveBlock.para("反复使用 OOB-概念刀会不可逆地消耗握持者的“定义感”："),
                ArchiveBlock.bullet("使用 1 次后：接下来 24 小时难以分辨镜中的自己与镜像。"),
                ArchiveBlock.secretPara("使用 7 次后：██████████（数据被概念污染）。后续访谈中，该研究员坚称“昨天”与“明天”是同一天，“自己”与“早餐吃的煎蛋”是同一个体。"),
                ArchiveBlock.secretPara("使用超过 12 次：彻底丧失对一切边界的判断，失去移动能力（因无法区分移动与静止）。在最终平静之前，所有对象脸上无一例外会出现一个与实验 N-01 柴郡猫吻合度 100% 的微笑。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.heading("信息深度挖掘（密级：本质研判级 ESSENCE）"),
                ArchiveBlock.secretPara("来源：2034 年 3 月，发现于古印度那烂陀寺遗址，埋葬在一尊被齐腰“切断”的文殊菩萨石像内部。考古学家耗时 11 个月确认：没有任何同时期文献或壁画显示这尊石像曾有过腰部以下的部分——是那把刀切掉了雕塑的下半部分，连同它曾经存在过的事实。"),
                ArchiveBlock.heading("隐藏规则与未解之谜"),
                ArchiveBlock.bullet("隐藏规则 1：“切割”的定义权完全属于 OOB-概念刀。使用者不能定义什么是切割，只能决定切割什么。"),
                ArchiveBlock.bullet("隐藏规则 2：被切割的两部分总保留着形而上的对称性——完全的分离或许从未真正实现。"),
                ArchiveBlock.secretNote("未解之谜：为什么一个“切割一切”的概念会凝固成“刀”的形态？它是否在更早的时候，切掉了自己“从刀变成不是刀”的可能性？既然万物皆可一分为二，它是否就是“一”的第一次分裂？")
        ));
        return new ArchiveEntry(
                "concept_knife", "OOB-概念刀", "定义切割者",
                "元理/概念", 0x9B8ABF, AnomalyDepth.CONCEPT_KNIFE.label() + " 级（无限）", "本质研判级",
                "切割对象为“定义”与“连续性”本身，跨越物理、时空与叙事次元", map
        );
    }

    private static ArchiveEntry buildKindnessSwordEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("1. 基础信息与表象描述"),
                ArchiveBlock.bullet("编号：OOB-善良之剑   |   等级：定律级 / 凶险级   |   信息深度：6 级"),
                ArchiveBlock.para("外观看似一柄极度锋锐、通体散发圣金微光的礼仪长剑，常规测力计甚至会读出 +99999 的虚幻破坏力阈值；但在实际物理碰撞中，它对一切活体生物造成的直接伤害恒定为 0.0。"),
                ArchiveBlock.note("（档案系统 AI【小时】提示：任何对它‘仁慈’的错觉，本身就是第一阶段认知感染。）")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("2. 模因特性与感化机制"),
                ArchiveBlock.bullet("致命吸引与绑定：此剑极度锋利却不伤人，它会自主搜寻周围“最恶（罪恶值最高）”的个体产生致命吸引力，使其不顾一切想要握持这把剑，甚至无法丢弃。"),
                ArchiveBlock.bullet("模因传染与极端奉献：被剑刃触碰或砍中的生物不会受伤，反而会即时回复生命，并被强制感染【善良模因】——拥有超出常人的自愈能力、停止一切敌意，并按三阶段向外界不断掉落自身携带的珍贵资源与战利品，直到榨干自我。"),
                ArchiveBlock.bullet("插地自主镇守：在沙盒环境中右键地面可将剑插入大地静候；若附近出现极恶目标，它会自行拔地升空追击感化。"),
                ArchiveBlock.heading("3. 收容与剥离方法"),
                ArchiveBlock.bullet("二阶起，宿主会替附近同伴分担伤害，还会把自己的口粮和备用镐送给急需的人。若收到带金字的礼物，请原样保留。"),
                ArchiveBlock.bullet("玩家满值后默认先有约 12 秒安宁，再进入 10 秒飞升倒数。看到倒数时，原受赠人手持没用过的原物右键宿主，可让感化回落到 75%。空收容盒和概念刀也能在倒数中抢救。"),
                ArchiveBlock.bullet("完全异化前可剥离感染，也能单独切下受赠者、奉献内容、意愿、善恶标准、代受痛苦和最后的奉献。试试把受赠者接给一只单箱，再把最后的奉献交给一朵虞美人。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("模因文本污染记录"),
                ArchiveBlock.para("在长期持有 OOB-善良之剑的实验人员提交的报告末尾，常出现笔迹完全一致、语气温柔却不合逻辑的附加批注："),
                ArchiveBlock.secretNote("“奇怪……明明拿着武器，却突然觉得眼前这只苦力怕眼神好孤独。它看起来好痛，把我的背包也全部分给它一点吧……”"),
                ArchiveBlock.secretPara("已确认：感染进入 Stage 3 且奉献耗尽后，宿主会在毫无痛苦的幸福感中将生命全部奉献给世界（判定为过度善良死）。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.heading("真相层推演"),
                ArchiveBlock.secretPara("OOB-善良之剑并非武器，而是一个强行把“绝对利他”写成强制物理定律的伦理过滤器。在它看来，阻止痛苦最彻底的方式，是剥夺一切生物伤害他者的可能，直到所有个体互相奉献至彻底静止。")
        ));
        return new ArchiveEntry(
                "kindness_sword", "OOB-善良之剑", "绝对奉献律",
                "定律/凶险", 0xC06056, AnomalyDepth.KINDNESS.label() + " 级（闭环）", "行为记录级",
                "对最恶者产生强制绑定并传播不可违逆的零伤害善意传染闭环", map
        );
    }

    private static ArchiveEntry buildContainmentBoxEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("标准模因隔离收容箱"),
                ArchiveBlock.bullet("编号：OOB-异常收容盒   |   等级：安稳级（STABLE）   |   信息深度：3 级"),
                ArchiveBlock.para("双层铅玻璃内侧压着一张薄纸。盒中的东西没有出来，纸上却一直留着脚印。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("现场收容规程"),
                ArchiveBlock.bullet("空盒可封存善良之剑、马騳骉徽章、苦闷马铃薯、已驯服的二维大运、深渊之土和爱慕纹身贴。副手带上空盒，直接采收苦闷根床也能完成封存。"),
                ArchiveBlock.bullet("剥离自身绑定：当玩家自身已被迫绑定成为宿主且剑在背包内时，直接右键空置收容盒即可安全剥离并封存。"),
                ArchiveBlock.bullet("持封存盒潜行右键方块，可探查对应异常、回放伪人指认记录，或用大运切换二维。对空使用会开盒，马、薯和伪人可潜行对空放归。"),
                ArchiveBlock.note("交叉实验　把两份借印贴给同一个载体。把两个原盒挂入相距八格以内的展示框，背包带刀，潜行用铜锭先后右键两框。再点一次关闭实验，潜行空手点框只召回这一份。"),
                ArchiveBlock.bullet("择恶和拟态　丢出物品，看它借队友的外形追踪真正的有罪者。迁徙和夹层　给生物借两印，让附近的下一位宿主进入二维，留意地面蹄痕。"),
                ArchiveBlock.bullet("根系重生和积拍　站上被嫁接苦闷的地面，挨打后再离开，比较器可读出最多三次心跳。借来的积拍没有贴纸和台词。"),
                ArchiveBlock.bullet("把封存盒放进展示框，在支撑方块背面接比较器。静默信号为 1，目标越近越强，最高为 8。"),
                ArchiveBlock.bullet("副手放一个封存盒，主手拿概念刀按 [Shift + X]，切下「封存」一栏的能力。副手换成单件普通物品，主手持纸潜行对空右键。"),
                ArchiveBlock.bullet("借出期间原盒保持锁定。可把纸贴回原盒，也可持原盒潜行右键直接召回。松开潜行后再操作。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("【小时】维护备注：箱体内部的纸片层其实涂抹了微量的定义阻隔墨水。注意——严禁尝试将【OOB-概念刀】塞进普通收容盒，它根本不承认‘盒子内部’和‘盒子外部’的拓扑隔离。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("标准收容盒本身并不是什么神迹，它只是总部数十年间在数百起失败收容后，用最低廉的材料凑出的刚好能堵住认知漏洞的补丁。")
        ));
        return new ArchiveEntry(
                "containment_box", "OOB-异常收容盒", "制式模因阻断箱",
                "安稳级", 0x7DAB7A, "3 级（条件）", "内部级",
                "规律已被总部完全掌握，可安全用于收容与转移特定绑定型收容物", map
        );
    }

    private static ArchiveEntry buildMadubiaoEntry() {
        boolean loaded = com.abovethememe.config.ServerConfig.SPEC.isLoaded();
        int playerTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_PLAYER_TRANSFORM_TICKS.get() : 24000;
        int mobTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_MOB_TRANSFORM_TICKS.get() : 3600;
        int extractClicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_EXTRACT_CLICKS.get() : 7;
        int embedTicks = loaded ? com.abovethememe.config.ServerConfig.MADUBIAO_BARE_HAND_EMBED_TICKS.get() : 120;
        String playerDur = formatTicksDurationZh(playerTicks);
        String mobDur = formatTicksDurationZh(mobTicks);
        String embedDur = formatTicksDurationZh(embedTicks);

        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("OOB-马騳骉（皮肉马化徽章）"),
                ArchiveBlock.bullet("编号：MEME-003   |   等级：异能级 / 自发迁徙模因   |   信息深度：5 级"),
                ArchiveBlock.para("一枚暗铜铸就、边缘渗出暗红丝缕的马形徽章。未处于收容状态时会自动附着在生态中任意非马生物皮肉上并持续推进「马 → 騳 → 骉」异化。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("阶段症状与拔出收容规程"),
                ArchiveBlock.bullet("认知盲区：一阶与二阶期间，宿主本人既看不见胸前嵌入的徽章，也听不见自己喉间漏出的双音诡异马鸣；仅有旁观者能够清楚看见逐渐长出的抽搐马耳、黑蹄、马尾与面庞马影。"),
                ArchiveBlock.bullet("玩家约需 " + playerDur + " 彻底化马，普通生物约需 " + mobDur + "。留心静水里的长耳和停步后多出来的三步蹄印。化马后仍可能记得爬墙、飞行或上班的路。"),
                ArchiveBlock.bullet("完全化马后铜章停留四秒。骑乘、手持拴绳、近身接触依次优先。听见第二声金属响后，下马或断开联系可打断这次迁徙。"),
                ArchiveBlock.bullet("前两阶段让旁人空手快速右键 " + extractClicks + " 次拔章，或用概念刀剥离。手持约 " + embedDur + " 会自行嵌入，放进背包也仅延长到三倍时间。完全化马后取章不能还原。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("现场回收日志 M-03：目击证人称那头本来能顶着满甲屠杀三名调查员的异化巨怪，耳朵突然诡异地往左弹了一下，发出两声重叠的低沉马嘶。等我们反应过来时，一只棕色骏马正安静地在战场上啃草，而那枚铜章已经悄悄贴到旁边的村民胸口上了。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("它并不需要吞噬宿主的灵魂，只需要说服世界和宿主周围的眼睛：‘看，它不过是一匹温顺的马罢了。’当整个群落都被说服后，原本那名‘骑士’就会空出手去寻找下一位愿意长出耳朵的人。")
        ));
        return new ArchiveEntry(
                "madubiao", "MEME-003 马騳骉", "跃迁马化徽章",
                "异能级", 0xB87A3D, AnomalyDepth.MADUBIAO.label() + " 级（自成规则）", "行为记录级",
                "融入皮肉的认知盲区马形徽章，化马完成后自动迁徙至下一宿主", map
        );
    }

    private static ArchiveEntry buildBitterPotatoEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("OOB-苦闷马铃薯（苦痛根系再生体）"),
                ArchiveBlock.bullet("编号：MEME-004   |   等级：凶险级（PERILOUS / D 级）   |   信息深度：4 级（传播）"),
                ArchiveBlock.para("一颗比普通土豆略大的灰褐色畸形块茎，表皮自然长着一对低垂眉毛与向下瘪起的嘴角，呈极度忧伤欲哭的面容。表面极端干燥且彻底疏水——即便在水中浸泡一整天，捞出时表皮仍滴水不沾。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("异常特性与收容规程"),
                ArchiveBlock.bullet("被毁、吃掉或放归后，它会在原维度附近重新寻根。找不到作物时会继续等待。误挖干地邻株可能惊走它，先灌溉再找那一格怎么也浇不湿的土。"),
                ArchiveBlock.bullet("误食者白天也能听见地下的哭声，越靠近越密。健康的同伴能看见浅色根须和皱脸。独自调查时可以靠灌溉辨认干斑。"),
                ArchiveBlock.bullet("玩家从零到满的基础时间约一小时，误食已有初始进度。满值后默认仍可用作者之笔改回。满值前可用概念刀「移走苦闷」，转交给普通马铃薯、箱桶、火、村钟、影子或主世界晴空。"),
                ArchiveBlock.bullet("副手拿空盒采收目标植株，或用空盒对准落地的块茎右键。携盒接近其他受侵蚀者时，盒里的心跳会加快。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("现场回收日志 M-04（城东农贸市场 · 报案人：王秀英）：土豆堆最底翻出的那颗东西‘不吃水’，夜里会在摊位后头呜呜叹气。外勤员戴着银灰网格手套把它装进银海绵凹槽收容箱的瞬间还是眼眶发红——返程车上隔着金属壁，手心能摸到一阵极其微弱的震动。不是震动，是心跳。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("它既不渴望报复谁，也没有任何捕食机制。它只是把某种找不到出口、干枯又沉重的悲伤凝结成了块茎的形状——所以水渗不进去，火烧不绝根，谁吃掉它，谁就得替它把那份苦哭完。")
        ));
        return new ArchiveEntry(
                "bitter_potato", "MEME-004 苦闷马铃薯", "苦痛根系块茎",
                "凶险级", 0x7A6F5D, AnomalyDepth.BITTER_POTATO.label() + " 级（根系再生）", "行为记录级",
                "不吃水、烧不死、食之令人极度忧郁直至抑郁而终的奇异块茎", map
        );
    }

    private static ArchiveEntry buildConceptSampleEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("概念切割产生物：血条与特性切片"),
                ArchiveBlock.para("经由 OOB-概念刀从生物、方块、流体与器物上强行剥离的“概念部件”会坍缩为实体的【被切下的半截血条】与【特性样本纸】。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("样本利用与跨载体嫁接规程"),
                ArchiveBlock.bullet("血条切片：右键吸收等额临时最大生命上限（60s）；潜行右键其他生物可强行贴合加血。"),
                ArchiveBlock.bullet("特性样本纸（生物/Mod 机制/主动技/方块）：右键生物强制移植；潜行右键对自身永久贴附生效（按 [X] 可随时无损切回成纸）。"),
                ArchiveBlock.bullet("任意物品嫁接：在工作台、2×2 合成格、背包内直接持纸右键点击目标物品，或通过铁砧合并，可将任意特性永久赋予到木棍、武器或防具上！")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("观测记录 S-09：当我们把从虚空基岩切下来的‘绝对不可破坏’贴在一根普通木棍上，并用它切出某种寄群感染体的原生孢子囊后，研究组一致决定不再追问‘这东西到底还算不算木棍’。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("万物都是属性、规则与表象的临时拼接体——既然它们能被定义拼在一起，自然就能被拆成一条条纸片贴在任何地方。")
        ));
        return new ArchiveEntry(
                "concept_samples", "OOB-样本切片库", "血条 / 特性纸 / 嫁接",
                "异能级", 0xB8923C, "5 级（自成规则）", "内部级",
                "由定义切割衍生的概念载体，支持跨物种与跨物品永久重装", map
        );
    }

    private static ArchiveEntry buildConceptGraftProtocolEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("概念重组：实体方块化与方块功能跨物嫁接"),
                ArchiveBlock.para("本规程记录【OOB-概念刀】扩展应用后观测到的三大核心重组现象：万物实体方块化挖掘、万能方块 UI/HUD 跨体嫁接，以及真实生物/器物机制的物理还原。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("一、实体方块化与 3D 模型方块"),
                ArchiveBlock.bullet("把从方块切下的【方块硬度概念】贴给自己或生物后，该生命体将进入‘可挖掘态’——工具与空手均可长按左键对其打出真实裂纹（潜行低头长按左键可自挖），挖满后掉落带有原外观、护甲与完整实体 NBT 的 3D 实体方块。"),
                ArchiveBlock.bullet("摆下的实体方块会继承所贴材质方块的真实硬度、音效、光照与红石输出；直接右键雕像可打开外观设置面板（自由缩放 0.25x–4.00x、隐藏/全局隐藏底座、调整朝向），潜行右键可直接将其放归为活体生物。持【OOB-概念刀】右键切掉「方块化特性」亦可回收材质硬度纸并使其重回活体，活着带方块特性的生物也能被直接剥离成纸。"),
                ArchiveBlock.heading("二、万能方块 UI / 物理法则嫁接"),
                ArchiveBlock.bullet("从工作台、熔炉、箱子或任意 Mod 机器切出【方块 UI 核心】：直接右键将随身便携 UI 贴附到自身，潜行右键空气可在‘独立虚拟本体模式’与‘远程链接原址模式’间切换，潜行右键方块即可将其贴到普通泥土/石头上生效。"),
                ArchiveBlock.bullet("被嫁接的方块将显示 OOB 全息边框与顶部实时 HUD（含储物、燃烧、FE 能量与流体状态），且破坏/爆炸时会自动掉出内部物品并防止活塞推动造成幽灵异常。"),
                ArchiveBlock.heading("三、真实机制还原与界面检索"),
                ArchiveBlock.bullet("无鞘翅真滑翔：剥离鞘翅权能后空中按空格即可直接张翼滑翔并支持烟花加速；可食用化：将食物机制贴给木棍或武器后支持长按咀嚼动画与碎屑粒子；作物催化纸贴给方块可催熟周边农作物并周期掉落果实。"),
                ArchiveBlock.bullet("解构面板支持顶部【全部 / 属性 / 技能·生态 / 方块·UI / 模组】标签筛选与关键词搜索；拥有多个 [G] 主动技时可用 [V] 或 [Shift+G] 快速循环切换。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("【小时】实验记录：我们曾把一只村民（已贴满红石与黑曜石硬度）挖成方块当成城堡大门红石开关，直到他在夜里被不知情的守卫潜行右键放了出来。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("当‘界面’、‘碰撞体’、‘可消化性’与‘生物自身’都能被写成一张可撕贴的索引表时，方块与生命体之间早已没有本体论上的边界。")
        ));
        return new ArchiveEntry(
                "concept_graft_protocol", "OOB-重组协议", "实体方块 / UI嫁接 / 真实机制",
                "定律级", 0x55B8D9, "7 级（世界底层重写）", "绝密级",
                "针对实体物质态转化与方块功能跨宿主迁移的实操准则", map
        );
    }

    private static ArchiveEntry buildAuthorBrushEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("表象观测记录 · MEME-005"),
                ArchiveBlock.para("一支长约 22 厘米的古朴紫竹狼毫毛笔，青玉笔斗有极细的暗纹微裂，笔尖始终悬着一滴既不坠落也不干涸的浓黑墨汁，微光下隐约映出一线朱砂红。"),
                ArchiveBlock.bullet("异常附带现象：无论将其置于桌面、箱中或随身携带，周围纸张与终端运行日志文件末尾都会自发渗出一行精确描述现场的实时记录。"),
                ArchiveBlock.bullet("标准操作：左键轻挥可将准星生物/Boss/物体强制「收录入志」并浓墨涂销空中弹幕；持笔按 [G] 或潜行右键展开【OOB-现实稿纸终端】。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("摹本 · 借一招，改一条规则"),
                ArchiveBlock.bullet("主手执笔，左键收录非玩家生物。副手放普通白纸，右键复写最近一次成功的摹本。取下白纸就能恢复原来的书道术式。"),
                ArchiveBlock.bullet("招式优先复现，只有状态时会把增益给自己、减益给准星目标。也可在「言出法随」写下「复写招式」「给我复写增益」或「给周围敌人复写减益」。"),
                ArchiveBlock.bullet("在法典查看收录的状态 ID。例如写「给我施加状态 minecraft:speed 2级 30秒」，再写「清除我的状态 minecraft:speed」即可撤去。替换为已加载模组的状态 ID 同样有效。"),
                ArchiveBlock.heading("认知层 · 世界为稿"),
                ArchiveBlock.bullet("拿笔瞄准人、掉落物、方块或空中的一句话，按 X。点选散出的词，改完按 Enter。Tab 可转向自己、另一只手或天地，Ctrl+F 寻词。"),
                ArchiveBlock.bullet("对羊写「羊毛=粉，名字=一朵云」。对地面写「填充=玻璃，范围=3，轮廓=圆环」。对伤痕写「转给=攻击者」。"),
                ArchiveBlock.bullet("连续挖走或摆下同一种方块会留下一句实录。写「复原」就能还原原处，写「方块=冰」就让冰出现在同一排位置。"),
                ArchiveBlock.bullet("【改过去（日志篡改）】：记录环境、实体、生成、伤害、死亡、仇恨、物品、爆炸、地形与异常感染，并在服务端硬盘维护无锁文件 logs/oob_reality.log，可用系统记事本随时 Ctrl+S 热同步改写现实。"),
                ArchiveBlock.bullet("【写未来（中文故事分幕）】：支持包含先后时序与代词指代（“它/随后/三秒后”）的连贯中文剧本，自动分幕演化天象、生物变形与忠诚召唤、时空冻结、地形筑墙与局部现实法则区；亦可潜行右键对任意普通道具写下朱批注脚赋予真实战斗权能。"),
                ArchiveBlock.bullet("在「写未来」中写下「马騳骉只迁往伤过马的生物」「苦闷马铃薯只能在无人注视的农田里重生」或「善良之剑的最后一次奉献由世界承担」。"),
                ArchiveBlock.bullet("世界法则持续保存。分别写「撤销马騳骉迁徙律」「撤销苦闷寻根律」「撤销善良代偿律」可恢复常规。"),
                ArchiveBlock.bullet("【重写世界法（全 Mod 规则总账）】：自动扫描原版与所有已加载模组注册的全部 GameRules，并可直接覆写刷怪权限、地形侵蚀、感染扩散、演化阶段、昼夜天象、全局重力/伤害与全界混战，并在日志实时吐出 [LAW_OVERRIDE] 冲突驳回实录。"),
                ArchiveBlock.bullet("【六大元理神权拓展】：① 现实底稿局部 Ctrl+Z 撤回（复原炸坑/建筑与阵亡生物 + 章节书签） ② 因果重写引擎（全服 IF->THEN 因果律） ③ 人物草稿页收纳与人设/弹幕/掉落改写 + 无限箱/不可破坏/剧本触发方块批注 ④ 实时动态合成表/全局掉落/村民交易改写 ⑤ 聊天栏点击涂黑死亡/爆炸直接回溯 + 跨存档手稿剪贴板 ⑥ 手搓新在案收容物与全模组生物 NBT/阶段后台编辑。"),
                ArchiveBlock.note("拒封性确认：任何普通【异常收容盒】对其均告失效——“盒子本身只是我写下的两个字，如何装得住执笔人？”")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("解构层 · 叙事张力与改写边界"),
                ArchiveBlock.bullet("叙事张力（0–100）：每次增删现实日志或撰写真实故事都会推高张力；张力达 75 时视野边缘泛起墨痕噪点，满 100 时触发 15 秒笔锋枯竭与逻辑自洽修正。"),
                ArchiveBlock.bullet("作者之笔能改写善良、化马、苦闷和伪人同化。即使进度达到 100%，默认仍能将对应记录涂销或改回早期阶段。若世界配置关闭终局改写，该记录会显示 [LOCKED]。"),
                ArchiveBlock.secretNote("【小时】交叉观测：当它与 MEME-002【OOB-概念刀】正面相向时，两大 10+ 元理体互不承认对方的底层修改权，概念刀至多切下作者之笔外层裹着的【宣纸朱批框】。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.heading("真相层 · 观测日志即宇宙本身"),
                ArchiveBlock.secretPara("不要再争论它是‘修改了物理定律’，还是‘修改了记录物理定律的文件’。当一个沙盒宇宙只能通过日志证明某件事确实发生过、只能通过法则列表决定下一步被允许什么时，实录日志本身就是现实的第一性原理。"),
                ArchiveBlock.secretNote("获取线索：以原版【书与笔】写下“修改现实”或“重写日志”并署名成书，翻阅瞬间墨水将会溢出。")
        ));
        return new ArchiveEntry(
                "author_brush", "MEME-005", "OOB-作者之笔",
                "元理级（META）", 0xC83E37, AnomalyDepth.AUTHOR_BRUSH.label() + " 级（无限信息）", "绝密级（执笔人档案）",
                "直接篡改世界运行日志、续写分幕故事并总管全模组法则的最高叙事编写器", map
        );
    }

    private static ArchiveEntry buildAimuEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("MEME-008　爱慕纹身贴"),
                ArchiveBlock.para("艾姆留下的心形转印贴。背纸上有四句不同的笔迹，每一句都是同一个人写的。"),
                ArchiveBlock.bullet("将纸、红色染料、蜜脾和紫水晶碎片各一份合成。对空右键贴上自己的额头，也能贴给生物或同伴。"),
                ArchiveBlock.note("佩戴者依然会受伤。请看真实血量。")));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("观察记录"),
                ArchiveBlock.para("当事人说每次受伤时，视野边缘都有一点暖光。到第三次他已经跑在所有人前面。"),
                ArchiveBlock.bullet("每次有效受击最多积一拍，最多三拍。每拍提高移动速度，疾跑起跳消耗一拍向前跃出。约四秒消退一拍。"),
                ArchiveBlock.bullet("佩戴者在同伴附近站定时会开口求打。它会让人回头、招手、拍胸口或摊开手跺脚。潜行、离开或受击能让动作停下。")));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("分离试验"),
                ArchiveBlock.para("我们用概念刀取走了「痛觉反转」。贴纸只剩一圈灰线。送进来的第二位研究员踩上那块地板时，说他也听见了心跳。"),
                ArchiveBlock.bullet("可从额头或副手中的原贴取出，转接给生物、玩家、手持物品或脚下方块。只有完整的额贴会让人开口。"),
                ArchiveBlock.bullet("拿空盒潜行对空右键收回自己的贴纸。也可以浸过头顶潜行两秒。折好的原贴可用收容盒封存。")));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretNote("当班记录　03:17"),
                ArchiveBlock.secretPara("有人问艾姆，为什么要把它画成心形。"),
                ArchiveBlock.secretPara("他说，疼的时候总会有人过来。我想把他们多留一会儿。")));
        return new ArchiveEntry("aimu_tattoo","MEME-008","OOB-爱慕纹身贴",
                "凶险级",0xB44954,AnomalyDepth.ADMIRATION.label() + " 级","来源分析级","将痛觉转成兴奋的心形额贴，原作者艾姆",map);
    }

    private static ArchiveEntry buildEggEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("MEME-009　打不碎的鸡蛋"),
                ArchiveBlock.para("两枚普通大小的鸡蛋。壳上没留下过一道划痕。把其中一枚贴在耳边，听见的只有自己的脉搏。"),
                ArchiveBlock.bullet("主手拿至少两枚普通鸡蛋，副手拿回响碎片，对空右键。每个世界仅一对。"),
                ArchiveBlock.bullet("双蛋缠在一起时，对空右键含下一枚。手中只剩单蛋，再直接右键同伴或生物结契。")));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("共感试验"),
                ArchiveBlock.para("我正看着那头牛。右上角却有个人朝我走来。我后退了两步，那个人也后退了两步。"),
                ArchiveBlock.bullet("结契后会看见另一端的世界。自己的视野和行动保留。轻叩键传递敲击，潜行按轻叩键可向另一位玩家默念。"),
                ArchiveBlock.bullet("双方都按共感键开启界面共享后，能看见彼此的快捷栏、背包、容器和物品提示。重新联机后单独开启。聊天、菜单和桌面行走时只保留世界视野。"),
                ArchiveBlock.bullet("长按轻叩键一秒半，将自己的一口气或最多两颗心渡给另一端。优先渡气，自己至少留两颗心。每次成功后等十秒。"),
                ArchiveBlock.bullet("另一端是生物时，轻叩可以听它回应。潜行轻叩能辨别它的位置。它记得伤过它的手，也记得谁出手救了它。"),
                ArchiveBlock.note("含蛋时不能吃喝。结契后不能吐出。死亡、退出世界、跨维度都不会解开共感。")));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("收容记录"),
                ArchiveBlock.bullet("生物死亡后，轻叩能找到它最后停留的地方。本次共感还会留下几秒余响。若在死亡记录有效期内以作者之笔写「生」重建它，原来的共感将随它回来。"),
                ArchiveBlock.bullet("主手持概念刀按共感键，或持刀解构任一端，切下「鸡蛋 · 共感结契」。两枚蛋会一起退回，另一端离线或沉寂也能切开。"),
                ArchiveBlock.bullet("也可用信标收容。两端相距不超过六格。其中一位站在发光的信标顶面，主手持空收容盒，连续潜行八秒。受伤或离开信标要重新计时。"),
                ArchiveBlock.bullet("另一端失联或相距太远时，副手持概念刀可以跨越距离。若另一端的生物已经死亡，独自收容即可。"),
                ArchiveBlock.bullet("两枚蛋会一起落进盒子。松开潜行对空右键打开，方可重新分配。")));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretNote("观察员夜班记录"),
                ArchiveBlock.secretPara("三天前，另一端的羊死了。他仍然每晚把手放到嘴边，轻轻敲两下。"),
                ArchiveBlock.secretPara("我问他还听得见什么。他说，没什么。只是怕它万一醒了，以为这头没人。")));
        return new ArchiveEntry("quantum_egg","MEME-009","OOB-打不碎的鸡蛋",
                "待定",0xC5AB7E,"待测","共感记录","一对跨越维度传递视野和心声的鸡蛋",map);
    }

    private static ArchiveEntry buildCameraEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("留影馆 · 未领的合影"),
                ArchiveBlock.para("进门时，红帘之间的相框里只有一层雾。取出柜台木桶里的相机，再看一眼墙上。"),
                ArchiveBlock.note("要是相片里有人靠近下沿，先给他腾个落脚的地方。")));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("快门留下了谁"),
                ArchiveBlock.bullet("手持相机按 H 打开机背，选模式和快门前后的分钟数。按住右键取景，松开拍照。"),
                ArchiveBlock.bullet("选「记录」，入镜者留在外面活动。选「封印」，入镜者会被收进相片。第一次观察动物，建议先选记录。"),
                ArchiveBlock.bullet("主手拿相片，按住 Alt 举起。滚轮拨时，K 播放或暂停，H 走进相片。回到拍摄地，再举起来比对旧景。"),
                ArchiveBlock.bullet("对空右键细看。右键敲画面，拖动晃动相纸，副手持作者之笔时拖动能落墨。F 翻转，G 对折。留意里面的朋友。"),
                ArchiveBlock.bullet("片内按 H 调出时间轴，点「初见」追到拍摄对象最早留下的身影。按 G 结束跟随。")));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("回到快门"),
                ArchiveBlock.bullet("片中有人走进灰景找不到回路时，把同一张照片拨回「快门」。片内外都可以操作。"),
                ArchiveBlock.bullet("按 H 点「离片」离开。要放出被封印的人和生物，对地面使用相片。"),
                ArchiveBlock.note("快门前只保留实际录到的经历。场景可能比羊更早出现，刚生成的羊没有更早的足迹。")));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretNote("洗印员的便笺"),
                ArchiveBlock.secretPara("客人说合影少洗了一张。我指给他看，一张在柜台，一张在墙上。他摇头说，第二张里的人刚刚跟着第一张走了。")));
        return new ArchiveEntry("memory_camera","OOB-留影相机","留影相机",
                "待定",0x79B9C4,AnomalyDepth.MEMORY_CAMERA.label()+" 级","留影记录","可以走进的相片",map);
    }

    private static ArchiveEntry buildDragonSpineEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("仓库清点单 · 八副轭，九份口粮"),
                ArchiveBlock.para("八条龙拖着一口青铜棺。锁链伸进棺缝，一根也没有钉死。每到饭点，守仓人总得多盛一碗。")));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("试举"),
                ArchiveBlock.bullet("对空右键让龙脊从腰间长到后颈。也能对另一名玩家右键，长在他身上。入体的人按 R，真龙就会从肩后窜出去。"),
                ArchiveBlock.bullet("按 Y 坐上青铜棺。每次药名浮现，看看自己的肩、胸和手臂。数到第九个，看看谁在拉谁。按键可在控制设置里改。")));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("受力记录"),
                ArchiveBlock.bullet("锁链会把生物、掉落物和下落中的方块拉向前方十二格。落棺后半分钟内再放真龙，或从四格高处跳下去。"),
                ArchiveBlock.bullet("用概念刀解构自己或另一名宿主，切下「龙脊」。在背包里拿起原件，右键空收容盒装入。")));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretNote("第九份口粮"),
                ArchiveBlock.secretPara("我敲了敲棺盖，问里头那位还有多远。它说，还差三组。")));
        return new ArchiveEntry("dragon_spine","OOB-CN-209","龙脊",
                "神话级",0xE3AE5B,"5 级","训练记录","八龙拖棺，一龙划船",map);
    }

    private static ArchiveEntry buildFingerEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("失效收容台 · 唯一静默点"),
                ArchiveBlock.para("铁栏后的村民站得一动不动。打开木桶以前，先听听他有没有出声。取走枯指，再听一次。")));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("接指与触碰"),
                ArchiveBlock.bullet("拿枯指对空右键接指。主手空出后，对准目标按住右键约半秒。短按仍能交易。"),
                ArchiveBlock.bullet("双手空着，对空长按右键触碰自己。副手放相机或活动相片时，触碰的是副手物品。")));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("静默期"),
                ArchiveBlock.bullet("马化或苦闷尚未完成时，触碰可暂时压制症状。效果结束后进度会继续，完全异化的部分无法靠接指逆转。"),
                ArchiveBlock.bullet("可用空收容盒收回手指，也可用概念刀切下接合关系。")));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretNote("值班记录"),
                ArchiveBlock.secretPara("他又能和我做生意了。我刚在表上填完「痊愈」，就听见柜台对面传来了一声马喘。")));
        return new ArchiveEntry("nietzsche_finger","OOB-尼采的手指","尼采的手指",
                "待定",0xB99C79,AnomalyDepth.NIETZSCHE_FINGER.label()+" 级","静默记录","暂时压制尚未完成的异化",map);
    }

    private static ArchiveEntry buildEndstreamIndexEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("OOB-CN 终流待归档异常项目总录"),
                ArchiveBlock.para("本目录收录总部档案库《终流》批次中已完成初筛登记的全部在案异常项目简报。"),
                ArchiveBlock.bullet("OOB-玉净瓶：琉璃瓶内盛日光（磨骨肉）、月光（蚀魂魄）、星光（解真灵）三种神水，三水合一可转死为生。"),
                ArchiveBlock.bullet("OOB-尼采的手指可暂时压制未完成的异化。详见独立档案「尼采的手指」。"),
                ArchiveBlock.bullet("OOB-共享单车：黄色单车，车身叠加无数不可触碰的闪烁蓝色人影；【已被证实可用 OOB-概念刀从人影中切出完整的人】。"),
                ArchiveBlock.bullet("OOB-酆都印：九条烛龙盘踞的黑玉四方印，自动择善主，掌生死轮回、册封鬼仙与调动阴兵。"),
                ArchiveBlock.bullet("OOB-作者之笔：古朴毛笔，可直接修改当前所处现实。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("日常系与精神系在案异常"),
                ArchiveBlock.bullet("OOB-打不碎的鸡蛋（一对，见 MEME-009）：绝对不可破坏与留痕，各自含入口中可跨越一切维度与距离进行量子通讯。"),
                ArchiveBlock.bullet("OOB-马騳骉：融入皮肉且佩戴者无法察觉（他人可见）的马形徽章，意志薄弱者三日彻底化马。"),
                ArchiveBlock.bullet("OOB-苦闷马铃薯：带忧伤人脸、毁坏/食用后必在附近马铃薯根系再生，食用者会陷入极度苦闷直到抑郁而终。"),
                ArchiveBlock.bullet("OOB-鲁迅的八字胡：黏于人中使佩戴者文思泉涌并精准批判万事万物缺陷；停止抽烟则自动脱落。"),
                ArchiveBlock.bullet("OOB-睡梦枕 / 迷惑菇 / 奇异脖事：深度满额八小时强体质眠枕 / 让人归大自然的粉紫鲜菇 / 会传染的摇头 RNA 逆转录病毒。"),
                ArchiveBlock.bullet("OOB-爱慕纹身贴（艾姆原作，见 MEME-008） / 荣格的痛苦 / 灭火器 / 未来之眼 / 愚者。记录中还提到集体无意识阴影审讯光球与命运嘲弄器。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.heading("交叉实验：OOB-共享单车 × OOB-概念刀"),
                ArchiveBlock.secretPara("据目前唯一从蓝影中成功剥离出的幸存者口述：他当时只是骑上了一辆没锁的黄色单车，随后意识瞬间被压进车身光影中。多亏研判员使用 OOB-概念刀沿光影重叠面将其边界切离，才重新拼出一个完整的‘人’。"),
                ArchiveBlock.secretNote("【小时】批注：如果那辆单车被切开了，切下来的究竟是‘一个人’，还是‘他曾骑过单车的这件事’？")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.heading("待扩充接入沙盒名单"),
                ArchiveBlock.secretPara("OOB-玉净瓶（三水转生）与 OOB-共享单车（概念刀联动救援事件）已被列入总部下一批沙盒具象化候选名单。")
        ));
        return new ArchiveEntry(
                "endstream_index", "OOB-终流索引", "在案收容物名录",
                "待复核", 0x8A8478, "1 — 10 级混编", "来源分析级",
                "来自 OOB-CN 总部《终流》登记名录的已观测异常汇编", map
        );
    }

    private static ArchiveEntry buildDayunEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("表象观测记录 · MEME-006"),
                ArchiveBlock.para("野生大运会在无人看守的背后车道埋伏。听见机械声时先找尾烟。开箱、进食或低头潜行都可能让它提前起步。"),
                ArchiveBlock.bullet("让一人始终盯住车头，另一人离开车道。持续盯到埋伏结束，它就会重新折回二维。冲刺落空后仍可能展开机甲追击。"),
                ArchiveBlock.bullet("无人追踪、未骑乘且没有驯服进度的野生二维本体，之后还有机会再次投出卡车。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("全方表面二维生态 & 二维夹层收容协议"),
                ArchiveBlock.bullet("成为纸片后：靠近任何完整方块平面按 [Shift] 即可贴壁爬行并顺滑跨过墙面/天花板拐角，按 [Space] 脱离墙面。羊毛可隔绝幽匿震动，蜂蜜降速，冰面滑行，火焰造成 2 倍灼烧。"),
                ArchiveBlock.bullet("真·「入画」玩法：贴壁至【画】上静立 1 秒即可彻底融入画布隐身（移动即现形）；对画作右键可瞬间穿梭至 64 格内另一幅画作（优先同画种）；左键敲下附有二维非玩家/非 Boss 生物的画框可将其收作【画中之物】，右键方块即可放出。"),
                ArchiveBlock.bullet("折景桥 · 主手望远镜，副手普通纸。举镜时左键标出两个同高的桥头，相距 2 到 24 格。退到桥头外侧，照准两端并保持 8 刻。接下来的 30 秒内，二维玩家从一端贴地朝另一端走过边缘即可通行。"),
                ArchiveBlock.bullet("二维入水自动折成纸船，方向键操舟，离开水面后长按空格可滑翔。创造模式也会被撞飞、压扁和追拍。"),
                ArchiveBlock.bullet("裁边缝路 · 持概念刀右键对准完整方块表面的一条边，切下「裁边」，再拿纸对准 32 格内另一条边右键。贴面跨出缝线可换到另一面，二维大运也能通过。再切一次可以拆线。"),
                ArchiveBlock.bullet("借影 · 贴地时主手拿普通墨囊，右键三格内队友。影子相接时右键另一人转借。按跳跃脱离。如果队友停下了，鞋印还在往前走，记得立刻抬头看他。"),
                ArchiveBlock.bullet("寻找二维本体：3D 视角下二维本体完全不可见且无法收容！仅 2D 纸片态可在地上与墙面看见黑色轮胎墨迹，追踪并右键骑乘二维大运稳坐 3 秒即可自动驯服 100%（闪橙预警按 [Space] 可+25%提速），驯满后不用下车直接持空【OOB-异常收容盒】右键即可一键封存。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("【小时】解剖笔记：用 OOB-概念刀可对【物理降维·MEME-006】进行剥离令实体复原三维肉体，或贴给其他人令其一起跌进二次元墙面。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("真正把人撞进二次元的从来不是卡车吨位，而是“被大运送走”这个模因自带的维度迁跃判决。")
        ));
        return new ArchiveEntry(
                "dayun_truck", "MEME-006", "OOB-大运",
                "凶险 / 异能", 0xC83E37, AnomalyDepth.DAYUN.label() + " 级（维度夹层）", "本质研判级",
                "双阶段汽车人追击降维重卡，必须以二维纸片身份在墙面夹层驯服收容", map
        );
    }

    private static ArchiveEntry buildImpostorEntry() {
        Map<TruthLayer, List<ArchiveBlock>> map = new EnumMap<>(TruthLayer.class);
        map.put(TruthLayer.SURFACE, List.of(
                ArchiveBlock.heading("表象观测记录 · MEME-007"),
                ArchiveBlock.para("独行时留心村民和畜群。联机分开 32 格后，队友再出现时，看看他是否还穿着上次见面时的旧衣服。有人回来，它会试图沿路离开。把出口看住。"),
                ArchiveBlock.bullet("联机调查：留意一个只认旧路的同伴。看到旧习惯或遇见两个同名者时，对准可疑者，在聊天里说出名字和怀疑。两位目击者也可以先后点名同一个目标。单说「伪人」只会让它警觉。钟、灵魂火、命名牌与收容工具仍有效。"),
                ArchiveBlock.bullet("伪装成玩家的个体若亲眼见过喷壶，会躲避瞄准，甚至反过来模仿检查。假动作不能融化伪人。"),
                ArchiveBlock.bullet("指认成功后空手潜行右键它，能看到最后一段路的缩影。持伪人封存盒潜行右键方块可重看封存时留下的记录。"),
                ArchiveBlock.bullet("五大因果器官异变：背身时家畜偷偷直立 / 村民拆手（回头瞬收）；持续直视触发长颈多眼反盯；黑暗矿洞 9-26 格外体表睁开微光针孔复眼眨眼（靠近或照亮即合眼）；村民伪人首次右键可打开「诡异假交易界面」（交易尾项触发裂颌异变）；连续挑衅/劈砍会触发撕裂异变，但普通攻击杀不死它。")
        ));
        map.put(TruthLayer.COGNITION, List.of(
                ArchiveBlock.heading("除伪喷壶融化与「深渊之土」收容 / 播撒机制"),
                ArchiveBlock.bullet("概念刀（10+ 级）普通左键即可斩灭伪人本体（5 级），无需先证伪或潜行。首次命中未证伪的空壳只会揭穿伪装。刀斩不累计喷壶的融化次数。"),
                ArchiveBlock.bullet("极简主收容（除伪喷壶 → 深渊之土）：合成【OOB-除伪喷壶】（铁锭+水桶+玻璃瓶）向周围喷水排查。对真生物完全无害；喷中伪人本体或空壳体后目标会在 1 秒内塌缩融化成黑泥（空壳体则剥离黑泥、安全救回原生物），累计融化 5 个即可凝结出【深渊之土】。"),
                ArchiveBlock.bullet("深渊之土四大用法：① 放在任意玩家背包内即可自动压制世界伪人自然刷新；② 对任意生物（含其他 Mod 生物与玩家）右键可免费种植伪人模因；③ 潜行+右键彻底撒出深渊之土爆开大片模因与伪人集群；④ 放到地上或直接持空【OOB-异常收容盒】右键装盒封存，即刻完成 MEME-007 永久收容。"),
                ArchiveBlock.bullet("备选侦察/规则路径：仍保留【灵魂火把/灯笼】、【命名牌】、【敲钟】与潜行放盒【三不守则】锚点；未满 100% 认知同化可用概念刀或作者之笔剥离，达到 100% 后默认仍可用作者之笔改回。")
        ));
        map.put(TruthLayer.DECONSTRUCTION, List.of(
                ArchiveBlock.secretNote("【第四面墙与窃听日志】单人下绝不冒充任何人说话，只会在隔墙播放原版挖矿声或在睡前微调提示字句；联机分离后它会静默窃听并原样复读队友曾说过的话，或报出真实诱饵坐标诱你前去撞见面壁拧颈真身——封入收容盒瞬间即刻静默。")
        ));
        map.put(TruthLayer.TRUTH, List.of(
                ArchiveBlock.secretPara("它不需要靠杀死你来获胜。只要你忍不住回头多看一眼、怀疑身边谁是假的，它的脸就已经长在你身上了。")
        ));
        return new ArchiveEntry(
                "impostor", "MEME-007", "OOB-伪人",
                "认知渗透级", 0x9A84C8, AnomalyDepth.IMPOSTOR.label() + " 级（集群替代）", "绝密级",
                "因果触发器官异变与集群拟态异常，使用除伪喷壶融化 5 具凝聚深渊之土即可收容", map
        );
    }
}
