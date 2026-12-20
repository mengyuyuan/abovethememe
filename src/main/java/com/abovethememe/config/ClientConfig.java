package com.abovethememe.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class ClientConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLE_TOOLTIP_POLLUTION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MONOLOGUE_OVERLAY;
    public static final ForgeConfigSpec.BooleanValue ENABLE_HIT_STOP_EFFECT;

    public static final ForgeConfigSpec.BooleanValue ENABLE_TRANSPARENT_WINDOW;
    public static final ForgeConfigSpec.BooleanValue ALLOW_LOCAL_DESKTOP_SPLIT;
    public static final ForgeConfigSpec.BooleanValue SHARE_REAL_DESKTOP_SNAPSHOT;
    public static final ForgeConfigSpec.BooleanValue SHARE_DESKTOP_WINDOW_TITLES;
    public static final ForgeConfigSpec.DoubleValue OVERLOAD_GLITCH_INTENSITY;
    public static final ForgeConfigSpec.IntValue VFX_DENSITY_LEVEL, HUD_STYLE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_RULE_ECHO;
    public static final ForgeConfigSpec.BooleanValue HIDE_MINED_ENTITY_BASE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_FORM_SKINS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("visual");
        ENABLE_TOOLTIP_POLLUTION = builder
                .comment("Enable non-destructive client-side strikethrough annotations on other weapons when bound by Sword of Kindness.")
                .define("enableTooltipPollution", true);
        ENABLE_MONOLOGUE_OVERLAY = builder
                .comment("Show meme monologue overlay messages during Stage 1-3.")
                .define("enableMonologueOverlay", true);
        ENABLE_HIT_STOP_EFFECT = builder
                .comment("Enable contrast hit-feedback effects on swings.")
                .define("enableHitStopEffect", true);
        OVERLOAD_GLITCH_INTENSITY = builder
                .comment("Visual intensity for Concept Knife reality tear effects.")
                .defineInRange("overloadGlitchIntensity", 1.0, 0.0, 2.0);
        ENABLE_RULE_ECHO = builder
                .comment("Display source-mod textures and orbiting marks when extracting, grafting or transcribing rules.")
                .define("enableRuleEcho", true);
        VFX_DENSITY_LEVEL = builder
                .comment("Detail level for Concept Knife, rule echoes, Author Calligraphy and Dissolve VFX (1=Low, 2=Medium, 3=High).")
                .defineInRange("vfxDensityLevel", 3, 1, 3);
        HUD_STYLE = builder
                .comment("HUD style. 1 = contextual, 2 = reduced motion, 3 = full instructions. Hold Alt to inspect.")
                .defineInRange("hudStyle", 1, 1, 3);
        ENABLE_FORM_SKINS = builder
                .comment("Show the player's skin on portal and liquid forms. Leave disabled for the original portal and fluid materials.")
                .define("enableFormSkins", false);
        HIDE_MINED_ENTITY_BASE = builder
                .comment("Globally hide the plinth base under all mined entity/player statues.")
                .define("hideMinedEntityBase", false);
        builder.pop();

        builder.push("desktop");
        ENABLE_TRANSPARENT_WINDOW = builder
                .comment("Enable GLFW transparent framebuffer on Windows so Reality Break slits reveal the real desktop.")
                .define("enableTransparentWindow", true);
        ALLOW_LOCAL_DESKTOP_SPLIT = builder
                .comment("Opt-in local in-memory desktop split shader (1-frame capture in RAM only, destroyed after 5s, never written/uploaded).")
                .define("allowLocalDesktopSplit", false);
        SHARE_REAL_DESKTOP_SNAPSHOT = builder
                .comment("Opt-in compressed desktop JPEG snapshot sharing to multiplayer players walking into YOUR opened rift (captures your active monitor region while visitors are inside, including the Minecraft window if fullscreen; never grants OS control).")
                .define("shareRealDesktopSnapshot", false);
        SHARE_DESKTOP_WINDOW_TITLES = builder
                .comment("Opt-in sharing of truncated real window titles in multiplayer desktop layout mirror (otherwise masked as generic labels).")
                .define("shareDesktopWindowTitles", false);
        builder.pop();

        SPEC = builder.build();
    }

    public static int hudStyle() {
        return SPEC.isLoaded() ? HUD_STYLE.get() : 1;
    }

    public static boolean useFormSkins() {
        return SPEC.isLoaded() && ENABLE_FORM_SKINS.get();
    }

    public static float getVfxDensityMultiplier() {
        int lvl = SPEC.isLoaded() ? VFX_DENSITY_LEVEL.get() : 3;
        return switch (lvl) {
            case 1 -> 0.40f;
            case 2 -> 0.70f;
            default -> 1.0f;
        };
    }
}
