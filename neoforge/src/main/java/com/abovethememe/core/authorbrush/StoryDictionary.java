package com.abovethememe.core.authorbrush;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rich bilingual Chinese / English / registry-ID dictionary
 * (entities, items, blocks, enchantments, status effects, structures, mod namespaces, compound numbers)
 * with headless-safe alias ID resolution and runtime ForgeRegistry longest-substring discovery across all mods.
 */
public final class StoryDictionary {

    private static final Map<String, String> ENTITY_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> ITEM_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> BLOCK_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> MOD_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> ENCHANT_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> EFFECT_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> STRUCTURE_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> STRUCTURE_LABELS = new LinkedHashMap<>();

    static {
        // Passive & Farm Animals
        ENTITY_ALIASES.put("绵羊", "minecraft:sheep");
        ENTITY_ALIASES.put("羊", "minecraft:sheep");
        ENTITY_ALIASES.put("猪", "minecraft:pig");
        ENTITY_ALIASES.put("奶牛", "minecraft:cow");
        ENTITY_ALIASES.put("牛", "minecraft:cow");
        ENTITY_ALIASES.put("小鸡", "minecraft:chicken");
        ENTITY_ALIASES.put("鸡", "minecraft:chicken");
        ENTITY_ALIASES.put("兔子", "minecraft:rabbit");
        ENTITY_ALIASES.put("兔", "minecraft:rabbit");
        ENTITY_ALIASES.put("马", "minecraft:horse");
        ENTITY_ALIASES.put("驴", "minecraft:donkey");
        ENTITY_ALIASES.put("骡", "minecraft:mule");
        ENTITY_ALIASES.put("狼", "minecraft:wolf");
        ENTITY_ALIASES.put("狗", "minecraft:wolf");
        ENTITY_ALIASES.put("猫咪", "minecraft:cat");
        ENTITY_ALIASES.put("猫", "minecraft:cat");
        ENTITY_ALIASES.put("狐狸", "minecraft:fox");
        ENTITY_ALIASES.put("熊猫", "minecraft:panda");
        ENTITY_ALIASES.put("蜜蜂", "minecraft:bee");
        ENTITY_ALIASES.put("羊驼", "minecraft:llama");
        ENTITY_ALIASES.put("山羊", "minecraft:goat");
        ENTITY_ALIASES.put("青蛙", "minecraft:frog");
        ENTITY_ALIASES.put("海龟", "minecraft:turtle");
        ENTITY_ALIASES.put("美西螈", "minecraft:axolotl");
        ENTITY_ALIASES.put("悦灵", "minecraft:allay");
        ENTITY_ALIASES.put("鹦鹉", "minecraft:parrot");
        ENTITY_ALIASES.put("北极熊", "minecraft:polar_bear");
        ENTITY_ALIASES.put("蝙蝠", "minecraft:bat");
        ENTITY_ALIASES.put("鱿鱼", "minecraft:squid");
        ENTITY_ALIASES.put("发光鱿鱼", "minecraft:glow_squid");
        ENTITY_ALIASES.put("海豚", "minecraft:dolphin");
        ENTITY_ALIASES.put("蘑菇牛", "minecraft:mooshroom");
        ENTITY_ALIASES.put("哞菇", "minecraft:mooshroom");
        ENTITY_ALIASES.put("嗅探兽", "minecraft:sniffer");
        ENTITY_ALIASES.put("骆驼", "minecraft:camel");

        // Villagers & Golems
        ENTITY_ALIASES.put("村民", "minecraft:villager");
        ENTITY_ALIASES.put("流浪商人", "minecraft:wandering_trader");
        ENTITY_ALIASES.put("铁傀儡", "minecraft:iron_golem");
        ENTITY_ALIASES.put("雪傀儡", "minecraft:snow_golem");

        // Classic & Nether & End Hostiles + Bosses
        ENTITY_ALIASES.put("僵尸", "minecraft:zombie");
        ENTITY_ALIASES.put("骷髅", "minecraft:skeleton");
        ENTITY_ALIASES.put("小白", "minecraft:skeleton");
        ENTITY_ALIASES.put("苦力怕", "minecraft:creeper");
        ENTITY_ALIASES.put("爬行者", "minecraft:creeper");
        ENTITY_ALIASES.put("蜘蛛", "minecraft:spider");
        ENTITY_ALIASES.put("洞穴蜘蛛", "minecraft:cave_spider");
        ENTITY_ALIASES.put("末影人", "minecraft:enderman");
        ENTITY_ALIASES.put("小黑", "minecraft:enderman");
        ENTITY_ALIASES.put("女巫", "minecraft:witch");
        ENTITY_ALIASES.put("史莱姆", "minecraft:slime");
        ENTITY_ALIASES.put("岩浆怪", "minecraft:magma_cube");
        ENTITY_ALIASES.put("幻翼", "minecraft:phantom");
        ENTITY_ALIASES.put("溺尸", "minecraft:drowned");
        ENTITY_ALIASES.put("尸壳", "minecraft:husk");
        ENTITY_ALIASES.put("流浪者", "minecraft:stray");
        ENTITY_ALIASES.put("蠹虫", "minecraft:silverfish");
        ENTITY_ALIASES.put("末影螨", "minecraft:endermite");
        ENTITY_ALIASES.put("掠夺者", "minecraft:pillager");
        ENTITY_ALIASES.put("卫道士", "minecraft:vindicator");
        ENTITY_ALIASES.put("唤魔者", "minecraft:evoker");
        ENTITY_ALIASES.put("恼鬼", "minecraft:vex");
        ENTITY_ALIASES.put("劫掠兽", "minecraft:ravager");
        ENTITY_ALIASES.put("守卫者", "minecraft:guardian");
        ENTITY_ALIASES.put("远古守卫者", "minecraft:elder_guardian");
        ENTITY_ALIASES.put("潜影贝", "minecraft:shulker");
        ENTITY_ALIASES.put("烈焰人", "minecraft:blaze");
        ENTITY_ALIASES.put("恶魂", "minecraft:ghast");
        ENTITY_ALIASES.put("凋灵骷髅", "minecraft:wither_skeleton");
        ENTITY_ALIASES.put("猪灵", "minecraft:piglin");
        ENTITY_ALIASES.put("猪灵蛮兵", "minecraft:piglin_brute");
        ENTITY_ALIASES.put("僵尸猪灵", "minecraft:zombified_piglin");
        ENTITY_ALIASES.put("疣猪兽", "minecraft:hoglin");
        ENTITY_ALIASES.put("僵尸疣猪兽", "minecraft:zoglin");
        ENTITY_ALIASES.put("炽足兽", "minecraft:strider");
        ENTITY_ALIASES.put("监守者", "minecraft:warden");
        ENTITY_ALIASES.put("循声守卫", "minecraft:warden");
        ENTITY_ALIASES.put("凋灵", "minecraft:wither");
        ENTITY_ALIASES.put("末影龙", "minecraft:ender_dragon");

        // Common Modded Entities
        ENTITY_ALIASES.put("焰魔", "cataclysm:ignis");
        ENTITY_ALIASES.put("伊格尼斯", "cataclysm:ignis");
        ENTITY_ALIASES.put("下界合金巨兽", "cataclysm:netherite_monstrosity");
        ENTITY_ALIASES.put("幽匿螨", "sculkhorde:sculk_mite");
        ENTITY_ALIASES.put("火龙", "iceandfire:fire_dragon");
        ENTITY_ALIASES.put("冰龙", "iceandfire:ice_dragon");
        ENTITY_ALIASES.put("闪电龙", "iceandfire:lightning_dragon");
        ENTITY_ALIASES.put("闪电", "minecraft:lightning_bolt");

        // Items (80+)
        ITEM_ALIASES.put("钻石", "minecraft:diamond");
        ITEM_ALIASES.put("钻石剑", "minecraft:diamond_sword");
        ITEM_ALIASES.put("钻石镐", "minecraft:diamond_pickaxe");
        ITEM_ALIASES.put("钻石斧", "minecraft:diamond_axe");
        ITEM_ALIASES.put("钻石锹", "minecraft:diamond_shovel");
        ITEM_ALIASES.put("钻石锄", "minecraft:diamond_hoe");
        ITEM_ALIASES.put("钻石头盔", "minecraft:diamond_helmet");
        ITEM_ALIASES.put("钻石胸甲", "minecraft:diamond_chestplate");
        ITEM_ALIASES.put("钻石护腿", "minecraft:diamond_leggings");
        ITEM_ALIASES.put("钻石靴子", "minecraft:diamond_boots");
        ITEM_ALIASES.put("下界合金锭", "minecraft:netherite_ingot");
        ITEM_ALIASES.put("下界合金剑", "minecraft:netherite_sword");
        ITEM_ALIASES.put("下界合金镐", "minecraft:netherite_pickaxe");
        ITEM_ALIASES.put("下界合金斧", "minecraft:netherite_axe");
        ITEM_ALIASES.put("下界合金锹", "minecraft:netherite_shovel");
        ITEM_ALIASES.put("下界合金锄", "minecraft:netherite_hoe");
        ITEM_ALIASES.put("下界合金头盔", "minecraft:netherite_helmet");
        ITEM_ALIASES.put("下界合金胸甲", "minecraft:netherite_chestplate");
        ITEM_ALIASES.put("下界合金护腿", "minecraft:netherite_leggings");
        ITEM_ALIASES.put("下界合金靴子", "minecraft:netherite_boots");
        ITEM_ALIASES.put("金锭", "minecraft:gold_ingot");
        ITEM_ALIASES.put("铁锭", "minecraft:iron_ingot");
        ITEM_ALIASES.put("绿宝石", "minecraft:emerald");
        ITEM_ALIASES.put("青金石", "minecraft:lapis_lazuli");
        ITEM_ALIASES.put("红石", "minecraft:redstone");
        ITEM_ALIASES.put("煤炭", "minecraft:coal");
        ITEM_ALIASES.put("木棍", "minecraft:stick");
        ITEM_ALIASES.put("原石", "minecraft:cobblestone");
        ITEM_ALIASES.put("圆石", "minecraft:cobblestone");
        ITEM_ALIASES.put("石头", "minecraft:stone");
        ITEM_ALIASES.put("泥土", "minecraft:dirt");
        ITEM_ALIASES.put("黑曜石", "minecraft:obsidian");
        ITEM_ALIASES.put("木头", "minecraft:oak_log");
        ITEM_ALIASES.put("橡木原木", "minecraft:oak_log");
        ITEM_ALIASES.put("原木", "minecraft:oak_log");
        ITEM_ALIASES.put("苹果", "minecraft:apple");
        ITEM_ALIASES.put("金苹果", "minecraft:golden_apple");
        ITEM_ALIASES.put("附魔金苹果", "minecraft:enchanted_golden_apple");
        ITEM_ALIASES.put("面包", "minecraft:bread");
        ITEM_ALIASES.put("熟牛肉", "minecraft:cooked_beef");
        ITEM_ALIASES.put("牛排", "minecraft:cooked_beef");
        ITEM_ALIASES.put("腐肉", "minecraft:rotten_flesh");
        ITEM_ALIASES.put("骨头", "minecraft:bone");
        ITEM_ALIASES.put("线", "minecraft:string");
        ITEM_ALIASES.put("火药", "minecraft:gunpowder");
        ITEM_ALIASES.put("末影珍珠", "minecraft:ender_pearl");
        ITEM_ALIASES.put("末影之眼", "minecraft:ender_eye");
        ITEM_ALIASES.put("烈焰棒", "minecraft:blaze_rod");
        ITEM_ALIASES.put("下界之星", "minecraft:nether_star");
        ITEM_ALIASES.put("不死图腾", "minecraft:totem_of_undying");
        ITEM_ALIASES.put("鞘翅", "minecraft:elytra");
        ITEM_ALIASES.put("三叉戟", "minecraft:trident");
        ITEM_ALIASES.put("弩", "minecraft:crossbow");
        ITEM_ALIASES.put("烟花火箭", "minecraft:firework_rocket");
        ITEM_ALIASES.put("烟花", "minecraft:firework_rocket");
        ITEM_ALIASES.put("信标", "minecraft:beacon");
        ITEM_ALIASES.put("潜影盒", "minecraft:shulker_box");
        ITEM_ALIASES.put("末影箱", "minecraft:ender_chest");
        ITEM_ALIASES.put("工作台", "minecraft:crafting_table");
        ITEM_ALIASES.put("熔炉", "minecraft:furnace");
        ITEM_ALIASES.put("铁砧", "minecraft:anvil");
        ITEM_ALIASES.put("附魔台", "minecraft:enchanting_table");
        ITEM_ALIASES.put("命名牌", "minecraft:name_tag");
        ITEM_ALIASES.put("鞍", "minecraft:saddle");
        ITEM_ALIASES.put("拴绳", "minecraft:lead");
        ITEM_ALIASES.put("水桶", "minecraft:water_bucket");
        ITEM_ALIASES.put("岩浆桶", "minecraft:lava_bucket");
        ITEM_ALIASES.put("牛奶桶", "minecraft:milk_bucket");
        ITEM_ALIASES.put("龙蛋", "minecraft:dragon_egg");
        ITEM_ALIASES.put("潮涌核心", "minecraft:conduit");
        ITEM_ALIASES.put("铁剑", "minecraft:iron_sword");
        ITEM_ALIASES.put("木剑", "minecraft:wooden_sword");
        ITEM_ALIASES.put("弓", "minecraft:bow");
        ITEM_ALIASES.put("箭", "minecraft:arrow");
        ITEM_ALIASES.put("盾牌", "minecraft:shield");
        ITEM_ALIASES.put("书", "minecraft:book");
        ITEM_ALIASES.put("纸", "minecraft:paper");
        ITEM_ALIASES.put("羽毛", "minecraft:feather");
        ITEM_ALIASES.put("火把", "minecraft:torch");
        ITEM_ALIASES.put("经验瓶", "minecraft:experience_bottle");
        ITEM_ALIASES.put("紫水晶碎片", "minecraft:amethyst_shard");
        ITEM_ALIASES.put("回响碎片", "minecraft:echo_shard");
        ITEM_ALIASES.put("下界石英", "minecraft:quartz");
        ITEM_ALIASES.put("铜锭", "minecraft:copper_ingot");
        ITEM_ALIASES.put("火球", "minecraft:fire_charge");
        ITEM_ALIASES.put("TNT", "minecraft:tnt");
        ITEM_ALIASES.put("鸡蛋", "minecraft:egg");
        ITEM_ALIASES.put("雪球", "minecraft:snowball");
        ITEM_ALIASES.put("金粒", "minecraft:gold_nugget");
        ITEM_ALIASES.put("概念刀", "abovethememe:concept_knife");
        ITEM_ALIASES.put("作者之笔", "abovethememe:author_brush");
        ITEM_ALIASES.put("作者手稿页", "abovethememe:manuscript_page");

        // Blocks (45+)
        BLOCK_ALIASES.put("黑曜石", "minecraft:obsidian");
        BLOCK_ALIASES.put("哭泣的黑曜石", "minecraft:crying_obsidian");
        BLOCK_ALIASES.put("石砖", "minecraft:stone_bricks");
        BLOCK_ALIASES.put("石头", "minecraft:stone");
        BLOCK_ALIASES.put("钻石矿", "minecraft:diamond_ore");
        BLOCK_ALIASES.put("钻石矿石", "minecraft:diamond_ore");
        BLOCK_ALIASES.put("深层钻石矿石", "minecraft:deepslate_diamond_ore");
        BLOCK_ALIASES.put("圆石", "minecraft:cobblestone");
        BLOCK_ALIASES.put("原石", "minecraft:cobblestone");
        BLOCK_ALIASES.put("泥土", "minecraft:dirt");
        BLOCK_ALIASES.put("草方块", "minecraft:grass_block");
        BLOCK_ALIASES.put("沙子", "minecraft:sand");
        BLOCK_ALIASES.put("砂砾", "minecraft:gravel");
        BLOCK_ALIASES.put("玻璃", "minecraft:glass");
        BLOCK_ALIASES.put("黄金块", "minecraft:gold_block");
        BLOCK_ALIASES.put("金块", "minecraft:gold_block");
        BLOCK_ALIASES.put("钻石块", "minecraft:diamond_block");
        BLOCK_ALIASES.put("铁块", "minecraft:iron_block");
        BLOCK_ALIASES.put("绿宝石块", "minecraft:emerald_block");
        BLOCK_ALIASES.put("下界合金块", "minecraft:netherite_block");
        BLOCK_ALIASES.put("木板", "minecraft:oak_planks");
        BLOCK_ALIASES.put("橡木木板", "minecraft:oak_planks");
        BLOCK_ALIASES.put("木头", "minecraft:oak_log");
        BLOCK_ALIASES.put("橡木原木", "minecraft:oak_log");
        BLOCK_ALIASES.put("深板岩砖", "minecraft:deepslate_bricks");
        BLOCK_ALIASES.put("岩浆", "minecraft:lava");
        BLOCK_ALIASES.put("水", "minecraft:water");
        BLOCK_ALIASES.put("空气", "minecraft:air");
        BLOCK_ALIASES.put("虚无", "minecraft:air");
        BLOCK_ALIASES.put("冰", "minecraft:ice");
        BLOCK_ALIASES.put("蓝冰", "minecraft:blue_ice");
        BLOCK_ALIASES.put("荧石", "minecraft:glowstone");
        BLOCK_ALIASES.put("海晶灯", "minecraft:sea_lantern");
        BLOCK_ALIASES.put("铁栏杆", "minecraft:iron_bars");
        BLOCK_ALIASES.put("书架", "minecraft:bookshelf");
        BLOCK_ALIASES.put("羊毛", "minecraft:white_wool");
        BLOCK_ALIASES.put("红石块", "minecraft:redstone_block");
        BLOCK_ALIASES.put("青苔块", "minecraft:moss_block");
        BLOCK_ALIASES.put("紫水晶块", "minecraft:amethyst_block");
        BLOCK_ALIASES.put("地狱岩", "minecraft:netherrack");
        BLOCK_ALIASES.put("灵魂沙", "minecraft:soul_sand");
        BLOCK_ALIASES.put("玄武岩", "minecraft:basalt");
        BLOCK_ALIASES.put("砖块", "minecraft:bricks");
        BLOCK_ALIASES.put("石英块", "minecraft:quartz_block");
        BLOCK_ALIASES.put("粘液块", "minecraft:slime_block");
        BLOCK_ALIASES.put("蜂蜜块", "minecraft:honey_block");
        BLOCK_ALIASES.put("岩浆块", "minecraft:magma_block");
        BLOCK_ALIASES.put("基岩", "minecraft:bedrock");

        // Mod Namespaces
        MOD_ALIASES.put("真菌", "spore");
        MOD_ALIASES.put("孢子", "spore");
        MOD_ALIASES.put("spore", "spore");
        MOD_ALIASES.put("幽匿", "sculkhorde");
        MOD_ALIASES.put("幽匿部落", "sculkhorde");
        MOD_ALIASES.put("sculkhorde", "sculkhorde");
        MOD_ALIASES.put("凋零风暴", "witherstormmod");
        MOD_ALIASES.put("witherstormmod", "witherstormmod");
        MOD_ALIASES.put("寄生虫", "srpsystem");
        MOD_ALIASES.put("寄群", "srpsystem");
        MOD_ALIASES.put("srp", "srpsystem");
        MOD_ALIASES.put("mutationcraft", "mutationcraft");
        MOD_ALIASES.put("突变", "mutationcraft");
        MOD_ALIASES.put("phayriosis", "phayriosisreborn");
        MOD_ALIASES.put("灾变", "cataclysm");
        MOD_ALIASES.put("cataclysm", "cataclysm");
        MOD_ALIASES.put("冰火", "iceandfire");
        MOD_ALIASES.put("冰与火", "iceandfire");
        MOD_ALIASES.put("iceandfire", "iceandfire");
        MOD_ALIASES.put("所有敌怪", "all_hostile");
        MOD_ALIASES.put("一切敌怪", "all_hostile");

        // Enchantments
        ENCHANT_ALIASES.put("锋利", "minecraft:sharpness");
        ENCHANT_ALIASES.put("亡灵杀手", "minecraft:smite");
        ENCHANT_ALIASES.put("节肢杀手", "minecraft:bane_of_arthropods");
        ENCHANT_ALIASES.put("击退", "minecraft:knockback");
        ENCHANT_ALIASES.put("火焰附加", "minecraft:fire_aspect");
        ENCHANT_ALIASES.put("抢夺", "minecraft:looting");
        ENCHANT_ALIASES.put("横扫之刃", "minecraft:sweeping");
        ENCHANT_ALIASES.put("效率", "minecraft:efficiency");
        ENCHANT_ALIASES.put("精准采集", "minecraft:silk_touch");
        ENCHANT_ALIASES.put("耐久", "minecraft:unbreaking");
        ENCHANT_ALIASES.put("时运", "minecraft:fortune");
        ENCHANT_ALIASES.put("经验修补", "minecraft:mending");
        ENCHANT_ALIASES.put("保护", "minecraft:protection");
        ENCHANT_ALIASES.put("火焰保护", "minecraft:fire_protection");
        ENCHANT_ALIASES.put("摔落保护", "minecraft:feather_falling");
        ENCHANT_ALIASES.put("爆炸保护", "minecraft:blast_protection");
        ENCHANT_ALIASES.put("弹射物保护", "minecraft:projectile_protection");
        ENCHANT_ALIASES.put("荆棘", "minecraft:thorns");
        ENCHANT_ALIASES.put("水下呼吸", "minecraft:respiration");
        ENCHANT_ALIASES.put("深海探索者", "minecraft:depth_strider");
        ENCHANT_ALIASES.put("冰霜行者", "minecraft:frost_walker");
        ENCHANT_ALIASES.put("力量", "minecraft:power");
        ENCHANT_ALIASES.put("冲击", "minecraft:punch");
        ENCHANT_ALIASES.put("火矢", "minecraft:flame");
        ENCHANT_ALIASES.put("无限", "minecraft:infinity");
        ENCHANT_ALIASES.put("忠诚", "minecraft:loyalty");
        ENCHANT_ALIASES.put("引雷", "minecraft:channeling");
        ENCHANT_ALIASES.put("激流", "minecraft:riptide");
        ENCHANT_ALIASES.put("穿刺", "minecraft:impaling");
        ENCHANT_ALIASES.put("快速装填", "minecraft:quick_charge");
        ENCHANT_ALIASES.put("多重射击", "minecraft:multishot");
        ENCHANT_ALIASES.put("穿透", "minecraft:piercing");

        // Status Effects
        EFFECT_ALIASES.put("力量", "minecraft:strength");
        EFFECT_ALIASES.put("速度", "minecraft:speed");
        EFFECT_ALIASES.put("迅捷", "minecraft:speed");
        EFFECT_ALIASES.put("急迫", "minecraft:haste");
        EFFECT_ALIASES.put("挖掘加速", "minecraft:haste");
        EFFECT_ALIASES.put("抗性提升", "minecraft:resistance");
        EFFECT_ALIASES.put("抗性", "minecraft:resistance");
        EFFECT_ALIASES.put("生命恢复", "minecraft:regeneration");
        EFFECT_ALIASES.put("再生", "minecraft:regeneration");
        EFFECT_ALIASES.put("火焰保护", "minecraft:fire_resistance");
        EFFECT_ALIASES.put("防火", "minecraft:fire_resistance");
        EFFECT_ALIASES.put("抗火", "minecraft:fire_resistance");
        EFFECT_ALIASES.put("免疫火焰", "minecraft:fire_resistance");
        EFFECT_ALIASES.put("水下呼吸", "minecraft:water_breathing");
        EFFECT_ALIASES.put("隐身", "minecraft:invisibility");
        EFFECT_ALIASES.put("夜视", "minecraft:night_vision");
        EFFECT_ALIASES.put("生命提升", "minecraft:health_boost");
        EFFECT_ALIASES.put("伤害吸收", "minecraft:absorption");
        EFFECT_ALIASES.put("饱和", "minecraft:saturation");
        EFFECT_ALIASES.put("跳跃提升", "minecraft:jump_boost");
        EFFECT_ALIASES.put("高跳", "minecraft:jump_boost");
        EFFECT_ALIASES.put("缓降", "minecraft:slow_falling");
        EFFECT_ALIASES.put("潮涌能量", "minecraft:conduit_power");
        EFFECT_ALIASES.put("海豚的恩惠", "minecraft:dolphins_grace");
        EFFECT_ALIASES.put("村庄英雄", "minecraft:hero_of_the_village");
        EFFECT_ALIASES.put("发光", "minecraft:glowing");
        EFFECT_ALIASES.put("缓慢", "minecraft:slowness");
        EFFECT_ALIASES.put("虚弱", "minecraft:weakness");
        EFFECT_ALIASES.put("中毒", "minecraft:poison");
        EFFECT_ALIASES.put("凋零", "minecraft:wither");
        EFFECT_ALIASES.put("失明", "minecraft:blindness");
        EFFECT_ALIASES.put("漂浮", "minecraft:levitation");

        // Structures
        STRUCTURE_ALIASES.put("村庄", "village");
        STRUCTURE_ALIASES.put("末地要塞", "stronghold");
        STRUCTURE_ALIASES.put("要塞", "stronghold");
        STRUCTURE_ALIASES.put("远古城市", "ancient_city");
        STRUCTURE_ALIASES.put("古城", "ancient_city");
        STRUCTURE_ALIASES.put("海底神殿", "monument");
        STRUCTURE_ALIASES.put("海底神庙", "monument");
        STRUCTURE_ALIASES.put("林地府邸", "mansion");
        STRUCTURE_ALIASES.put("掠夺者前哨站", "pillager_outpost");
        STRUCTURE_ALIASES.put("前哨站", "pillager_outpost");
        STRUCTURE_ALIASES.put("沙漠神殿", "desert_pyramid");
        STRUCTURE_ALIASES.put("丛林神庙", "jungle_pyramid");
        STRUCTURE_ALIASES.put("女巫小屋", "swamp_hut");
        STRUCTURE_ALIASES.put("沉船", "shipwreck");
        STRUCTURE_ALIASES.put("废弃矿井", "mineshaft");
        STRUCTURE_ALIASES.put("下界要塞", "fortress");
        STRUCTURE_ALIASES.put("地狱堡垒", "fortress");
        STRUCTURE_ALIASES.put("猪灵堡垒", "bastion_remnant");
        STRUCTURE_ALIASES.put("堡垒遗迹", "bastion_remnant");
        STRUCTURE_ALIASES.put("末地城", "end_city");

        STRUCTURE_LABELS.put("village", "村庄");
        STRUCTURE_LABELS.put("stronghold", "要塞");
        STRUCTURE_LABELS.put("ancient_city", "远古城市");
        STRUCTURE_LABELS.put("monument", "海底神殿");
        STRUCTURE_LABELS.put("mansion", "林地府邸");
        STRUCTURE_LABELS.put("pillager_outpost", "掠夺者前哨站");
        STRUCTURE_LABELS.put("desert_pyramid", "沙漠神殿");
        STRUCTURE_LABELS.put("jungle_pyramid", "丛林神庙");
        STRUCTURE_LABELS.put("swamp_hut", "女巫小屋");
        STRUCTURE_LABELS.put("shipwreck", "沉船");
        STRUCTURE_LABELS.put("mineshaft", "废弃矿井");
        STRUCTURE_LABELS.put("fortress", "下界要塞");
        STRUCTURE_LABELS.put("bastion_remnant", "猪灵堡垒");
        STRUCTURE_LABELS.put("end_city", "末地城");
    }

    private StoryDictionary() {
    }

    @Nullable
    public static String resolveEntityId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String t = raw.trim();
        if (t.contains(":")) {
            ResourceLocation direct = ResourceLocation.tryParse(t);
            if (direct != null) {
                try {
                    if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE == null || net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet().isEmpty()
                            || net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(direct)) {
                        return direct.toString();
                    }
                } catch (Throwable ignored) {
                    return direct.toString();
                }
            }
        }
        String alias = ENTITY_ALIASES.get(t);
        if (alias != null) {
            return alias;
        }
        String bestKey = null;
        for (String k : ENTITY_ALIASES.keySet()) {
            if (t.contains(k) && (bestKey == null || k.length() > bestKey.length())) {
                bestKey = k;
            }
        }
        if (bestKey != null) {
            return ENTITY_ALIASES.get(bestKey);
        }
        try {
            if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE != null) {
                String low = t.toLowerCase(Locale.ROOT);
                EntityType<?> bestDescMatch = null;
                int bestLen = 0;
                for (EntityType<?> et : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream().toList()) {
                    ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(et);
                    if (id != null && (id.getPath().equalsIgnoreCase(low) || ("minecraft:" + low).equals(id.toString()))) {
                        return id.toString();
                    }
                    String desc = et.getDescription().getString();
                    if (desc.length() >= 2 && (desc.equalsIgnoreCase(t) || t.contains(desc)) && desc.length() > bestLen) {
                        bestLen = desc.length();
                        bestDescMatch = et;
                    }
                }
                if (bestDescMatch != null) {
                    ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(bestDescMatch);
                    return key != null ? key.toString() : null;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    public static EntityType<?> resolveEntityType(String raw) {
        String id = resolveEntityId(raw);
        if (id == null) return null;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    public static String resolveItemId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String t = raw.trim();
        if (t.contains(":")) {
            ResourceLocation direct = ResourceLocation.tryParse(t);
            if (direct != null) {
                try {
                    if (net.minecraft.core.registries.BuiltInRegistries.ITEM == null || net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet().isEmpty()
                            || net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(direct)) {
                        return direct.toString();
                    }
                } catch (Throwable ignored) {
                    return direct.toString();
                }
            }
        }
        String alias = ITEM_ALIASES.get(t);
        if (alias != null) {
            return alias;
        }
        String bestKey = null;
        for (String k : ITEM_ALIASES.keySet()) {
            if (t.contains(k) && (bestKey == null || k.length() > bestKey.length())) {
                bestKey = k;
            }
        }
        if (bestKey != null) {
            return ITEM_ALIASES.get(bestKey);
        }
        try {
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM != null) {
                String low = t.toLowerCase(Locale.ROOT);
                Item bestNameMatch = null;
                int bestLen = 0;
                for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().toList()) {
                    ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
                    if (id != null && id.getPath().equalsIgnoreCase(low)) {
                        return id.toString();
                    }
                    String name = item.getDescription().getString();
                    if (name.length() >= 2 && (name.equalsIgnoreCase(t) || t.contains(name)) && name.length() > bestLen) {
                        bestLen = name.length();
                        bestNameMatch = item;
                    }
                }
                if (bestNameMatch != null) {
                    ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(bestNameMatch);
                    return key != null ? key.toString() : null;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    public static Item resolveItem(String raw) {
        String id = resolveItemId(raw);
        if (id == null) return null;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ITEM != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl)) {
                return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    public static String resolveBlockId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String t = raw.trim();
        if (t.contains(":")) {
            ResourceLocation direct = ResourceLocation.tryParse(t);
            if (direct != null) {
                try {
                    if (net.minecraft.core.registries.BuiltInRegistries.BLOCK == null || net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet().isEmpty()
                            || net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(direct)) {
                        return direct.toString();
                    }
                } catch (Throwable ignored) {
                    return direct.toString();
                }
            }
        }
        String alias = BLOCK_ALIASES.get(t);
        if (alias != null) {
            return alias;
        }
        String bestKey = null;
        for (String k : BLOCK_ALIASES.keySet()) {
            if (t.contains(k) && (bestKey == null || k.length() > bestKey.length())) {
                bestKey = k;
            }
        }
        if (bestKey != null) {
            return BLOCK_ALIASES.get(bestKey);
        }
        try {
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK != null) {
                String low = t.toLowerCase(Locale.ROOT);
                Block bestMatch = null;
                int bestLen = 0;
                for (Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK.stream().toList()) {
                    ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b);
                    if (id != null && id.getPath().equalsIgnoreCase(low)) {
                        return id.toString();
                    }
                    String name = b.getName().getString();
                    if (name.length() >= 2 && (name.equalsIgnoreCase(t) || t.contains(name)) && name.length() > bestLen) {
                        bestLen = name.length();
                        bestMatch = b;
                    }
                }
                if (bestMatch != null) {
                    ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(bestMatch);
                    return key != null ? key.toString() : null;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Nullable
    public static Block resolveBlock(String raw) {
        String id = resolveBlockId(raw);
        if (id == null) return null;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK != null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(rl)) {
                return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl).orElse(null);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static Map<String, Integer> extractEnchantmentsWithLevels(String clause) {
        Map<String, Integer> found = new LinkedHashMap<>();
        if (clause == null || clause.isBlank()) {
            return found;
        }
        // Scan keys longest-first via occupied character mask so "火焰保护" doesn't collide
        List<String> keys = new ArrayList<>(ENCHANT_ALIASES.keySet());
        keys.sort((a, b) -> Integer.compare(b.length(), a.length()));
        boolean[] used = new boolean[clause.length()];
        for (String k : keys) {
            int idx = clause.indexOf(k);
            while (idx >= 0) {
                boolean overlap = false;
                for (int j = idx; j < idx + k.length(); j++) {
                    if (used[j]) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) {
                    for (int j = idx; j < idx + k.length(); j++) used[j] = true;
                    String tail = clause.substring(idx + k.length());
                    int lvl = extractImmediateLevel(tail, 1, 255);
                    found.put(ENCHANT_ALIASES.get(k), lvl);
                    break;
                }
                idx = clause.indexOf(k, idx + 1);
            }
        }
        return found;
    }

    public static Map<String, Integer> extractEffectsWithLevels(String clause) {
        Map<String, Integer> found = new LinkedHashMap<>();
        if (clause == null || clause.isBlank()) {
            return found;
        }
        List<String> keys = new ArrayList<>(EFFECT_ALIASES.keySet());
        keys.sort((a, b) -> Integer.compare(b.length(), a.length()));
        boolean[] used = new boolean[clause.length()];
        for (String k : keys) {
            int idx = clause.indexOf(k);
            while (idx >= 0) {
                boolean overlap = false;
                for (int j = idx; j < idx + k.length(); j++) {
                    if (used[j]) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) {
                    for (int j = idx; j < idx + k.length(); j++) used[j] = true;
                    String tail = clause.substring(idx + k.length());
                    int lvl = extractImmediateLevel(tail, 1, 20);
                    found.put(EFFECT_ALIASES.get(k), lvl);
                    break;
                }
                idx = clause.indexOf(k, idx + 1);
            }
        }
        return found;
    }

    private static int extractImmediateLevel(String tail, int fallback, int max) {
        if (tail == null || tail.isEmpty()) return fallback;
        String t = tail.replaceFirst("^[级阶层\\s:：]+", "");
        Matcher m = Pattern.compile("^(\\d+)").matcher(t);
        if (m.find()) {
            try {
                return Math.max(1, Math.min(max, Integer.parseInt(m.group(1))));
            } catch (NumberFormatException ignored) {
            }
        }
        if (t.startsWith("十")) return Math.min(max, parseCompoundChineseNumber(t.substring(0, Math.min(3, t.length()))));
        if (t.startsWith("九")) return Math.min(max, 9);
        if (t.startsWith("八")) return Math.min(max, 8);
        if (t.startsWith("七")) return Math.min(max, 7);
        if (t.startsWith("六")) return Math.min(max, 6);
        if (t.startsWith("五") || t.startsWith("V")) return Math.min(max, 5);
        if (t.startsWith("四") || t.startsWith("IV")) return Math.min(max, 4);
        if (t.startsWith("三") || t.startsWith("III")) return Math.min(max, 3);
        if (t.startsWith("两") || t.startsWith("二") || t.startsWith("II")) return Math.min(max, 2);
        return fallback;
    }

    @Nullable
    public static String resolveStructureKey(String clause) {
        if (clause == null || clause.isBlank()) return null;
        String bestKey = null;
        for (String k : STRUCTURE_ALIASES.keySet()) {
            if (clause.contains(k) && (bestKey == null || k.length() > bestKey.length())) {
                bestKey = k;
            }
        }
        return bestKey != null ? STRUCTURE_ALIASES.get(bestKey) : null;
    }

    public static String structureLabel(String key) {
        return STRUCTURE_LABELS.getOrDefault(key, key);
    }

    public static List<String> resolveModNamespacesInText(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        String low = text.toLowerCase(Locale.ROOT);
        for (var e : MOD_ALIASES.entrySet()) {
            if (low.contains(e.getKey()) && !out.contains(e.getValue())) {
                out.add(e.getValue());
            }
        }
        return out;
    }

    public static int parseChineseNumber(String s, int fallback) {
        if (s == null || s.isEmpty()) {
            return fallback;
        }
        if (s.contains("半组")) {
            return 32;
        }
        Matcher stackNum = Pattern.compile("(\\d+)\\s*组").matcher(s);
        if (stackNum.find()) {
            try {
                return Math.max(1, Math.min(1024, Integer.parseInt(stackNum.group(1)) * 64));
            } catch (NumberFormatException ignored) {
            }
        }
        if (s.contains("一组")) return 64;
        if (s.contains("两组") || s.contains("二组")) return 128;
        if (s.contains("三组")) return 192;
        if (s.contains("四组")) return 256;
        if (s.contains("五组")) return 320;

        Matcher dm = Pattern.compile("(\\d+)").matcher(s);
        if (dm.find()) {
            try {
                return Integer.parseInt(dm.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        int cn = parseCompoundChineseNumber(s);
        return cn > 0 ? cn : fallback;
    }

    private static int parseCompoundChineseNumber(String s) {
        Matcher m = Pattern.compile("([一二两三四五六七八九十百千]+)").matcher(s);
        if (!m.find()) {
            if (s.contains("双")) return 2;
            if (s.contains("单")) return 1;
            return -1;
        }
        String tok = m.group(1);
        int total = 0;
        int cur = 0;
        for (int i = 0; i < tok.length(); i++) {
            char c = tok.charAt(i);
            int digit = switch (c) {
                case '一' -> 1;
                case '二', '两' -> 2;
                case '三' -> 3;
                case '四' -> 4;
                case '五' -> 5;
                case '六' -> 6;
                case '七' -> 7;
                case '八' -> 8;
                case '九' -> 9;
                default -> -1;
            };
            if (digit >= 0) {
                cur = digit;
            } else if (c == '十') {
                total += (cur == 0 ? 1 : cur) * 10;
                cur = 0;
            } else if (c == '百') {
                total += (cur == 0 ? 1 : cur) * 100;
                cur = 0;
            } else if (c == '千') {
                total += (cur == 0 ? 1 : cur) * 1000;
                cur = 0;
            }
        }
        return total + cur;
    }

    /** Explicit edits use exact aliases only. In prose, "石头" can occur inside a sentence. */
    static String exactId(String kind,String name) {
        Map<String,String> aliases=switch(kind) {
            case "物品" -> ITEM_ALIASES;
            case "方块" -> BLOCK_ALIASES;
            case "效果" -> EFFECT_ALIASES;
            case "附魔" -> ENCHANT_ALIASES;
            default -> ENTITY_ALIASES;
        };
        String key=name.strip();
        if (aliases.containsKey(key)) return aliases.get(key);
        if ("生灵".equals(kind)) return switch(key) {
            case "鸡蛋","蛋" -> "minecraft:egg"; case "雪球" -> "minecraft:snowball";
            case "末影珍珠" -> "minecraft:ender_pearl"; case "光灵箭" -> "minecraft:spectral_arrow";
            case "箭","箭矢" -> "minecraft:arrow"; case "火球" -> "minecraft:fireball";
            case "小火球" -> "minecraft:small_fireball";case "三叉戟" -> "minecraft:trident";
            case "闪电" -> "minecraft:lightning_bolt";case "凋灵之首" -> "minecraft:wither_skull";
            case "绵羊" -> "minecraft:sheep";
            default -> key.toLowerCase(java.util.Locale.ROOT);
        };
        if ("物品".equals(kind) && BLOCK_ALIASES.containsKey(key)) return BLOCK_ALIASES.get(key);
        if ("方块".equals(kind) && ITEM_ALIASES.containsKey(key)) return ITEM_ALIASES.get(key);
        return switch (key) {
            case "红石灯" -> "minecraft:redstone_lamp";
            case "橡木门" -> "minecraft:oak_door";
            case "拉杆" -> "minecraft:lever";
            case "小麦" -> "minecraft:wheat";
            case "羊","绵羊" -> "minecraft:sheep";
            case "发光" -> "minecraft:glowing";
            case "隐身" -> "minecraft:invisibility";
            case "夜视" -> "minecraft:night_vision";
            case "速度","迅捷" -> "minecraft:speed";
            case "缓降" -> "minecraft:slow_falling";
            case "生命恢复" -> "minecraft:regeneration";
            case "中毒" -> "minecraft:poison";
            default -> key.toLowerCase(java.util.Locale.ROOT);
        };
    }
}
