package com.abovethememe.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class ServerConfig {
    public static final ForgeConfigSpec.BooleanValue PHOTO_SELECT;
    public static final ForgeConfigSpec.IntValue PHOTO_BEFORE, PHOTO_AFTER, PHOTO_MAX_BEFORE, PHOTO_MAX_AFTER, PHOTO_RADIUS;

    public static final ForgeConfigSpec SPEC;

    // MEME-001: Sword of Kindness
    public static final ForgeConfigSpec.BooleanValue UNIQUE_WORLD_SWORD;
    public static final ForgeConfigSpec.DoubleValue MANIFEST_SIN_THRESHOLD;
    public static final ForgeConfigSpec.DoubleValue TRANSFER_SIN_GAP;
    public static final ForgeConfigSpec.DoubleValue ATTRACTION_RADIUS;
    public static final ForgeConfigSpec.BooleanValue ALLOW_BOSS_PEACEFUL_FAREWELL;
    public static final ForgeConfigSpec.DoubleValue EVANGELIZE_MAX_RANGE;
    public static final ForgeConfigSpec.IntValue MAX_ACTIVE_EVANGELISTS_PER_AREA;
    public static final ForgeConfigSpec.IntValue NORMAL_MOB_MAX_DROPS;
    public static final ForgeConfigSpec.IntValue BOSS_MAX_DROPS;
    public static final ForgeConfigSpec.DoubleValue PLAYER_MIN_HEALTH_FLOOR;
    public static final ForgeConfigSpec.BooleanValue EXEMPT_FAKE_PLAYERS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_PLAYER_OVER_KINDNESS_ASCENSION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MOB_AUTONOMOUS_ASCENSION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_CHAT_MEME_POLLUTION;
    public static final ForgeConfigSpec.DoubleValue PLAYER_INFECTION_SIN_THRESHOLD;

    // MEME-002: Concept Knife
    public static final ForgeConfigSpec.IntValue ACQUIRE_RESONANCE_THRESHOLD;
    public static final ForgeConfigSpec.IntValue ENTITY_BORROWED_JSON_DURATION_SEC;
    public static final ForgeConfigSpec.IntValue TIME_FREEZE_DURATION_SEC;
    public static final ForgeConfigSpec.IntValue TIME_REWIND_COOLDOWN_SEC;
    public static final ForgeConfigSpec.IntValue SEVER_DEATH_COOLDOWN_SEC;
    public static final ForgeConfigSpec.IntValue SLICE_NORMAL_MAX_BLOCKS;
    public static final ForgeConfigSpec.IntValue SLICE_CHARGED_MAX_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue SLICE_ALLOW_BEDROCK_AND_UNBREAKABLE;
    public static final ForgeConfigSpec.BooleanValue SLICE_KEEP_SCULPTURE_HALF_BLOCKS;
    public static final ForgeConfigSpec.IntValue ENTITY_MAX_SPLIT_DEPTH;
    public static final ForgeConfigSpec.IntValue DESKTOP_WALK_MAX_SEC;
    public static final ForgeConfigSpec.BooleanValue ENABLE_STEAM;
    public static final ForgeConfigSpec.BooleanValue RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS;

    // MEME-003: OOB-Madubiao Horse Badge
    public static final ForgeConfigSpec.BooleanValue MADUBIAO_ENABLED;
    public static final ForgeConfigSpec.IntValue MADUBIAO_PLAYER_TRANSFORM_TICKS;
    public static final ForgeConfigSpec.IntValue MADUBIAO_MOB_TRANSFORM_TICKS;
    public static final ForgeConfigSpec.IntValue MADUBIAO_SPROUT_INTERVAL_TICKS;
    public static final ForgeConfigSpec.DoubleValue MADUBIAO_MIGRATION_RADIUS;
    public static final ForgeConfigSpec.IntValue MADUBIAO_EXTRACT_CLICKS;
    public static final ForgeConfigSpec.IntValue MADUBIAO_BARE_HAND_EMBED_TICKS;

    // MEME-004: OOB-Bitter Potato
    public static final ForgeConfigSpec.BooleanValue BITTER_POTATO_ENABLED;
    public static final ForgeConfigSpec.IntValue BITTER_POTATO_PLAYER_TRANSFORM_TICKS;
    public static final ForgeConfigSpec.IntValue BITTER_POTATO_MOB_TRANSFORM_TICKS;
    public static final ForgeConfigSpec.IntValue BITTER_POTATO_ROOT_SEARCH_RADIUS;

    // MEME-005: OOB-Author's Brush
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_ENABLED;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_DESKTOP_CODEX_MIRROR;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_ENABLE_NARRATIVE_TENSION;
    public static final ForgeConfigSpec.BooleanValue AUTHOR_BRUSH_CAN_REWRITE_FINALIZED;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_DEATH_REWRITE_COOLDOWN_SEC;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_HISTORY_DAYS;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_HISTORY_IMPORTANT_DAYS;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_HISTORY_MIB;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT;
    public static final ForgeConfigSpec.IntValue AUTHOR_BRUSH_MAX_ZONES_PER_DIM;

    // MEME-006: OOB-Dayun & Full-Surface 2D System
    public static final ForgeConfigSpec.BooleanValue ENABLE_DAYUN_ANOMALY;
    public static final ForgeConfigSpec.IntValue DAYUN_MIN_INTERVAL_SECONDS;
    public static final ForgeConfigSpec.IntValue DAYUN_MAX_INTERVAL_SECONDS;
    public static final ForgeConfigSpec.DoubleValue DAYUN_CRASH_DAMAGE_RATIO;
    public static final ForgeConfigSpec.IntValue DAYUN_MECH_CHASE_TICKS;
    public static final ForgeConfigSpec.IntValue DAYUN_FLAT_TAME_SECONDS;
    public static final ForgeConfigSpec.BooleanValue DAYUN_KEEP_2D_ACROSS_DEATH;
    public static final ForgeConfigSpec.BooleanValue DAYUN_BREAK_SOFT_PLANTS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MONSTER_WALL_CLIMB;
    public static final ForgeConfigSpec.BooleanValue DAYUN_ALLOW_TAMED_JOYRIDE;

    // MEME-007: OOB-Impostor
    public static final ForgeConfigSpec.BooleanValue ENABLE_IMPOSTOR_ANOMALY;
    public static final ForgeConfigSpec.IntValue IMPOSTOR_MIN_INTERVAL_SECONDS;
    public static final ForgeConfigSpec.IntValue IMPOSTOR_MAX_INTERVAL_SECONDS;
    public static final ForgeConfigSpec.IntValue IMPOSTOR_MAX_ACTIVE_PER_WORLD;
    public static final ForgeConfigSpec.IntValue IMPOSTOR_MAX_SHELL_PER_VILLAGE;
    public static final ForgeConfigSpec.BooleanValue IMPOSTOR_IMMERSIVE;
    public static final ForgeConfigSpec.BooleanValue IMPOSTOR_ENABLE_FAKE_UI;
    public static final ForgeConfigSpec.IntValue IMPOSTOR_SILENT_CONTAIN_SECONDS;
    public static final ForgeConfigSpec.ConfigValue<String> IMPOSTOR_FAKE_CHAT_SCOPE;
    public static final ForgeConfigSpec.BooleanValue IMPOSTOR_CHAT_ECHO_HISTORY_ENABLED;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("meme001_kindness_sword");
        UNIQUE_WORLD_SWORD = builder
                .comment("Whether only a single living Sword of Kindness exists per world by default.")
                .define("uniqueWorldSword", true);
        MANIFEST_SIN_THRESHOLD = builder
                .comment("Minimum SinScore required in loaded chunks for autonomous manifestation.")
                .defineInRange("manifestSinThreshold", 120.0, 10.0, 100000.0);
        TRANSFER_SIN_GAP = builder
                .comment("SinScore difference required for the sword to abandon current host for a more sinful entity.")
                .defineInRange("transferSinGap", 50.0, 1.0, 10000.0);
        ATTRACTION_RADIUS = builder
                .comment("Radius in blocks within which the landed sword compels the most sinful entity.")
                .defineInRange("attractionRadius", 32.0, 8.0, 128.0);
        ALLOW_BOSS_PEACEFUL_FAREWELL = builder
                .comment("Allow sneaking + right-clicking a Stage 3 Boss whose drops are exhausted for peaceful departure.")
                .define("allowBossPeacefulFarewell", true);
        EVANGELIZE_MAX_RANGE = builder
                .comment("Search radius for infected entities to seek and evangelize hostile targets.")
                .defineInRange("evangelizeMaxRange", 24.0, 4.0, 64.0);
        MAX_ACTIVE_EVANGELISTS_PER_AREA = builder
                .comment("Soft cap on simultaneously charging evangelists in an area.")
                .defineInRange("maxActiveEvangelistsPerArea", 32, 4, 256);
        NORMAL_MOB_MAX_DROPS = builder
                .comment("Max loot tosses per normal infected mob (0 = unlimited).")
                .defineInRange("normalMobMaxDrops", 3, 0, 100);
        BOSS_MAX_DROPS = builder
                .comment("Max loot tosses per infected boss (0 = unlimited).")
                .defineInRange("bossMaxDrops", 6, 0, 100);
        PLAYER_MIN_HEALTH_FLOOR = builder
                .comment("Minimum health preserved when a bound Stage 2+ player shares health.")
                .defineInRange("playerMinHealthFloor", 4.0, 1.0, 20.0);
        EXEMPT_FAKE_PLAYERS = builder
                .comment("Exempt FakePlayers (automated machines/mob farms) from SinScore accumulation.")
                .define("exemptFakePlayers", true);
        ENABLE_PLAYER_OVER_KINDNESS_ASCENSION = builder
                .comment("Allow Stage 3 bound players at 100% progress to enter the 10-second interruptible Over-Kindness ascension countdown.")
                .define("enablePlayerOverKindnessAscension", true);
        ENABLE_MOB_AUTONOMOUS_ASCENSION = builder
                .comment("Allow Stage 3 infected mobs with exhausted devotion drops to autonomously ascend into Over-Kindness Death.")
                .define("enableMobAutonomousAscension", true);
        ENABLE_CHAT_MEME_POLLUTION = builder
                .comment("Allow Stage 2-3 infected players' chat messages to occasionally receive gentle meme postscripts.")
                .define("enableChatMemePollution", true);
        PLAYER_INFECTION_SIN_THRESHOLD = builder
                .comment("Minimum Sin/Malice score required before a Player can be infected, attracted, evangelized, or forcibly bound by the Sword of Kindness.")
                .defineInRange("playerInfectionSinThreshold", 100.0, 10.0, 100000.0);
        builder.pop();

        builder.push("meme002_concept_knife");
        ACQUIRE_RESONANCE_THRESHOLD = builder
                .comment("Hits against unbreakable blocks or damage-capped entities required to resonate and spawn Concept Knife.")
                .defineInRange("acquireResonanceThreshold", 12, 3, 100);
        ENTITY_BORROWED_JSON_DURATION_SEC = builder
                .comment("Seconds a player can borrow a severed JSON trait paper on themselves.")
                .defineInRange("borrowedJsonDurationSec", 30, 5, 600);
        TIME_FREEZE_DURATION_SEC = builder
                .comment("Seconds an entity's tick() is frozen by Concept Knife time slice.")
                .defineInRange("timeFreezeDurationSec", 6, 1, 60);
        TIME_REWIND_COOLDOWN_SEC = builder
                .comment("Cooldown in seconds for severing the past 2 seconds of injury.")
                .defineInRange("timeRewindCooldownSec", 15, 1, 300);
        SEVER_DEATH_COOLDOWN_SEC = builder
                .comment("Cooldown in seconds for slashing the DeathScreen 'You Died!' text.")
                .defineInRange("severDeathCooldownSec", 120, 5, 3600);
        SLICE_NORMAL_MAX_BLOCKS = builder
                .comment("Max blocks physically sliced per normal Concept Knife swing.")
                .defineInRange("sliceNormalMaxBlocks", 32, 1, 256);
        SLICE_CHARGED_MAX_BLOCKS = builder
                .comment("Max blocks physically sliced per charged Concept Knife slash.")
                .defineInRange("sliceChargedMaxBlocks", 128, 1, 512);
        SLICE_ALLOW_BEDROCK_AND_UNBREAKABLE = builder
                .comment("Allow Concept Knife to slice bedrock and unbreakable blocks.")
                .define("allowBedrockAndUnbreakable", true);
        SLICE_KEEP_SCULPTURE_HALF_BLOCKS = builder
                .comment("Keep sliced blocks as angled sculpture halves by default instead of shattering into drops.")
                .define("keepSculptureHalfBlocks", false);
        ENTITY_MAX_SPLIT_DEPTH = builder
                .comment("Maximum recursive split depth for living entity physical halving (1 = max 2 halves).")
                .defineInRange("entityMaxSplitDepth", 1, 0, 2);
        DESKTOP_WALK_MAX_SEC = builder
                .comment("Max seconds a player can remain outside the game window in Desktop Walk state (0 = unlimited stay until player returns).")
                .defineInRange("desktopWalkMaxSec", 0, 0, 600);
        ENABLE_STEAM = builder.comment("Allow water bodies to evaporate over sustained strong heat.")
                .define("enableSteam", true);
        RESPECT_VANILLA_PVP_FOR_CONCEPT_EFFECTS = builder
                .comment("When true, Concept Knife and OOB anomaly effects against other players respect vanilla server PvP and scoreboard team friendlyFire rules. Default false so OOB traits/anomalies work on other non-Spectator players regardless of PvP settings.")
                .define("respectVanillaPvpForConceptEffects", false);
        builder.pop();

        builder.push("meme003_madubiao");
        MADUBIAO_ENABLED = builder
                .comment("Enable OOB-Madubiao autonomous world sprouting and host migration when uncontained.")
                .define("madubiaoEnabled", true);
        MADUBIAO_PLAYER_TRANSFORM_TICKS = builder
                .comment("Ticks required for a badged player to fully transform into a horse (default 24000 = 1 MC day / 20 minutes).")
                .defineInRange("madubiaoPlayerTransformTicks", 24000, 40, 72000);
        MADUBIAO_MOB_TRANSFORM_TICKS = builder
                .comment("Ticks required for a badged non-player entity to fully transform into a horse (default 3600 = 3 minutes).")
                .defineInRange("madubiaoMobTransformTicks", 3600, 40, 72000);
        MADUBIAO_SPROUT_INTERVAL_TICKS = builder
                .comment("Cooldown ticks between wandering autonomous sprouting checks when no active host holds the badge (default 600 = 30 seconds).")
                .defineInRange("madubiaoSproutIntervalTicks", 600, 20, 3600);
        MADUBIAO_MIGRATION_RADIUS = builder
                .comment("Search radius in blocks for the badge to randomly migrate onto a new untransformed creature after finishing a host.")
                .defineInRange("madubiaoMigrationRadius", 40.0, 8.0, 96.0);
        MADUBIAO_EXTRACT_CLICKS = builder
                .comment("Rapid bare-handed right-clicks required by another player to yank OOB-Madubiao out of a host's flesh.")
                .defineInRange("madubiaoExtractClicks", 7, 3, 20);
        MADUBIAO_BARE_HAND_EMBED_TICKS = builder
                .comment("Ticks before an unsealed Madubiao Badge held in hand embeds itself into the holder's flesh (default 120 = 6 seconds).")
                .defineInRange("madubiaoBareHandEmbedTicks", 120, 10, 1200);
        builder.pop();

        builder.push("meme004_bitter_potato");
        BITTER_POTATO_ENABLED = builder
                .comment("Enable OOB-Bitter Potato root regrowth and melancholy affliction when uncontained.")
                .define("bitterPotatoEnabled", true);
        BITTER_POTATO_PLAYER_TRANSFORM_TICKS = builder
                .comment("Ticks for a player who ate OOB-Bitter Potato to reach 100% irreversible fatal melancholy (default 72000 = 3 MC days).")
                .defineInRange("bitterPotatoPlayerTransformTicks", 72000, 200, 720000);
        BITTER_POTATO_MOB_TRANSFORM_TICKS = builder
                .comment("Ticks for an afflicted non-player entity to reach 100% irreversible fatal melancholy (default 2400 = 2 minutes).")
                .defineInRange("bitterPotatoMobTransformTicks", 2400, 100, 72000);
        BITTER_POTATO_ROOT_SEARCH_RADIUS = builder
                .comment("Horizontal radius in blocks to search for nearby potato crop roots when Bitter Potato is burned, destroyed, or eaten.")
                .defineInRange("bitterPotatoRootSearchRadius", 24, 8, 64);
        builder.pop();

        builder.push("meme005_author_brush");
        AUTHOR_BRUSH_ENABLED = builder
                .comment("Enable OOB-Author's Brush (MEME-005) reality log rewriting, story compilation, and world law overrides.")
                .define("authorBrushEnabled", true);
        AUTHOR_BRUSH_ENABLE_EXTERNAL_LOG_SYNC = builder
                .comment("Maintain unlocked logs/oob_reality.log and allow external text editor hot-sync in singleplayer/LAN host.")
                .define("enableExternalLogSync", true);
        AUTHOR_BRUSH_DESKTOP_CODEX_MIRROR = builder
                .comment("Also mirror OOB_宇宙法典.txt onto your local Desktop in singleplayer for direct Notepad/VSCode editing.")
                .define("enableDesktopCodexMirror", true);
        AUTHOR_BRUSH_ALLOW_DEDICATED_FILE_WATCH = builder
                .comment("Allow polling external edits to logs/oob_reality.log on dedicated servers (disabled by default for security).")
                .define("allowDedicatedFileWatch", false);
        AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER = builder
                .comment("Require OP (permission level >= 2) to rewrite world laws or reality logs on dedicated multiplayer servers.")
                .define("requireOpInMultiplayer", true);
        AUTHOR_BRUSH_ENABLE_NARRATIVE_TENSION = builder
                .comment("Accumulate Narrative Tension (0-100) and apply brief exhaustion/backlash at 100.")
                .define("enableNarrativeTension", true);
        AUTHOR_BRUSH_CAN_REWRITE_FINALIZED = builder
                .comment("Allow the Author's Brush to revise 100% alienation (default true). Set false to lock completed transformations.")
                .define("canRewriteFinalized", true);
        AUTHOR_BRUSH_HISTORY_DAYS = builder
                .comment("Ordinary ink history in active days of 24,000 ticks. Changing the time of day does not age it.")
                .defineInRange("inkHistoryDays", 7, 1, 36500);
        AUTHOR_BRUSH_HISTORY_IMPORTANT_DAYS = builder
                .comment("Retain deaths, construction, trades, explosions and anomaly history for this many active days.")
                .defineInRange("inkImportantDays", 30, 1, 36500);
        AUTHOR_BRUSH_HISTORY_MIB = builder
                .comment("Ballpark uncompressed ink history budget in MiB per save. Explicitly kept pages are separate.")
                .defineInRange("inkHistoryMiB", 64, 1, 4096);
        AUTHOR_BRUSH_DEATH_REWRITE_COOLDOWN_SEC = builder
                .comment("Cooldown in seconds between rewriting your own DeathScreen log.")
                .defineInRange("deathRewriteCooldownSec", 120, 5, 3600);
        AUTHOR_BRUSH_MAX_STORY_BLOCKS_PER_BEAT = builder
                .comment("Maximum blocks modified by a single Chinese story beat.")
                .defineInRange("maxStoryBlocksPerBeat", 512, 32, 2048);
        AUTHOR_BRUSH_MAX_ZONES_PER_DIM = builder
                .comment("Maximum active Reality Zones created by Author's Brush per dimension.")
                .defineInRange("maxZonesPerDim", 4, 1, 16);
        builder.pop();

        builder.push("meme006_dayun_2d");
        ENABLE_DAYUN_ANOMALY = builder
                .comment("Enable OOB-Dayun (MEME-006) blind-spot ambush, Mech pursuit, and 2D sub-layer containment.")
                .define("enableDayunAnomaly", true);
        DAYUN_MIN_INTERVAL_SECONDS = builder
                .comment("Minimum seconds between uncontained OOB-Dayun spawns.")
                .defineInRange("dayunMinIntervalSeconds", 180, 20, 7200);
        DAYUN_MAX_INTERVAL_SECONDS = builder
                .comment("Maximum seconds between uncontained OOB-Dayun spawns.")
                .defineInRange("dayunMaxIntervalSeconds", 480, 30, 14400);
        DAYUN_CRASH_DAMAGE_RATIO = builder
                .comment("Damage fraction of max health dealt on flattening impact (clamped 6-28 HP).")
                .defineInRange("dayunCrashDamageRatio", 0.25, 0.0, 1.0);
        DAYUN_MECH_CHASE_TICKS = builder
                .comment("Duration in ticks of the Autobot Mech chase phase after a player dodges the initial truck charge.")
                .defineInRange("dayunMechChaseTicks", 160, 40, 600);
        DAYUN_FLAT_TAME_SECONDS = builder
                .comment("Baseline ride duration in seconds to tame the 2D Dayun entity from 0% to 100%.")
                .defineInRange("dayunFlatTameSeconds", 3, 1, 30);
        DAYUN_KEEP_2D_ACROSS_DEATH = builder
                .comment("Keep 2D paper morphology across player death/respawn (removable via Concept Knife or Author Brush).")
                .define("dayunKeep2dAcrossDeath", true);
        DAYUN_BREAK_SOFT_PLANTS = builder
                .comment("Allow charging Dayun truck to clear fragile flowers/tall grass without breaking solid blocks.")
                .define("dayunBreakSoftPlants", false);
        ENABLE_MONSTER_WALL_CLIMB = builder
                .comment("Allow flattened small/medium melee monsters to briefly climb walls toward elevated targets.")
                .define("enableMonsterWallClimb", true);
        DAYUN_ALLOW_TAMED_JOYRIDE = builder
                .comment("Allow riding a 100%-tamed 2D Dayun across walls and ceilings prior to sealing it in Containment Box.")
                .define("dayunAllowTamedJoyride", true);
        builder.pop();

        builder.push("meme007_impostor");
        ENABLE_IMPOSTOR_ANOMALY = builder
                .comment("Enable OOB-Impostor (MEME-007) uncanny mimic swarms, village shells, and pure-rule containment.")
                .define("enableImpostorAnomaly", true);
        IMPOSTOR_MIN_INTERVAL_SECONDS = builder
                .comment("Minimum seconds between uncontained OOB-Impostor infiltration waves.")
                .defineInRange("impostorMinIntervalSeconds", 240, 20, 7200);
        IMPOSTOR_MAX_INTERVAL_SECONDS = builder
                .comment("Maximum seconds between uncontained OOB-Impostor infiltration waves.")
                .defineInRange("impostorMaxIntervalSeconds", 600, 30, 14400);
        IMPOSTOR_MAX_ACTIVE_PER_WORLD = builder
                .comment("Hard cap on active wild ImpostorEntity instances per world.")
                .defineInRange("impostorMaxActivePerWorld", 8, 1, 24);
        IMPOSTOR_MAX_SHELL_PER_VILLAGE = builder
                .comment("Maximum villagers/pets converted into silent uncanny shells near a settlement.")
                .defineInRange("impostorMaxShellPerVillage", 6, 1, 16);
        IMPOSTOR_IMMERSIVE = builder
                .comment("Multiplayer impostors remember witnessed gear, help travellers and require a targeted accusation with evidence.")
                .define("impostorImmersive", true);
        IMPOSTOR_ENABLE_FAKE_UI = builder
                .comment("Allow safe client-only fourth-wall fake chat/TAB/container edge-peek glitches while Impostors are active.")
                .define("impostorEnableFakeUi", true);
        IMPOSTOR_SILENT_CONTAIN_SECONDS = builder
                .comment("Seconds of not looking back, not attacking, and not replying required for Rule-Horror Silent Containment.")
                .defineInRange("impostorSilentContainSeconds", 12, 4, 60);
        IMPOSTOR_FAKE_CHAT_SCOPE = builder
                .comment("Multiplayer fake chat broadcast scope: TARGET_ONLY, EXCLUDE_IMPERSONATED, or ALL_PLAYERS.")
                .define("impostorFakeChatScope", "EXCLUDE_IMPERSONATED",
                        v -> v instanceof String s && ("TARGET_ONLY".equals(s) || "EXCLUDE_IMPERSONATED".equals(s) || "ALL_PLAYERS".equals(s)));
        IMPOSTOR_CHAT_ECHO_HISTORY_ENABLED = builder
                .comment("Allow multiplayer impostors to repeat recent non-command chat lines spoken by the absent teammate.")
                .define("impostorChatEchoHistoryEnabled", true);
        builder.pop();

        builder.push("photo_camera");
        PHOTO_SELECT = builder.define("allowPlayerTimeSelection", true);
        PHOTO_BEFORE = builder.defineInRange("defaultBeforeMinutes", 15, 0, 1440);
        PHOTO_AFTER = builder.defineInRange("defaultAfterMinutes", 15, 0, 1440);
        PHOTO_MAX_BEFORE = builder.defineInRange("maxBeforeMinutes", 15, 0, 1440);
        PHOTO_MAX_AFTER = builder.defineInRange("maxAfterMinutes", 15, 0, 1440);
        PHOTO_RADIUS = builder.defineInRange("emptyShotRadiusChunks", 1, 0, 16);
        builder.pop();
        SPEC = builder.build();
    }
}
