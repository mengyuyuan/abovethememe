package com.abovethememe.core.conceptknife;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** The short, spatial view of the catalogue. Keep the original row identity and ordering. */
public enum ConceptBranch {
    GRAFT("嫁接"), SKILL("技能"), TRAIT("特性"),
    FORM("材质"), ACT("行为"), EFFECT("特效"),
    SOUND("声音"), INFECTION("感染"), RELATION("关系"), DATA("属性"), LAW("法则");

    public final String label;

    ConceptBranch(String label) {
        this.label = label;
    }

    public int bit() { return 1 << ordinal(); }

    // Only the two live body rows represent MEME-006. A stored paper or a borrowed
    // "bio:bio:..." power must not look like an infection on its carrier.
    static boolean flatBody(TraitEntry row) {
        return (row.kind()==KIND_SELF_BORROWED && "flat2d_meme:self".equals(row.keyId()))
                || (row.kind()==KIND_BIO_PASSIVE && NativeMobMechanicEngine.BIO_FLAT_2D.equals(row.keyId()));
    }

    public static boolean infection(TraitEntry row) {
        if (row.keyId()==null) return false;
        if (flatBody(row)) return true;
        // A harvested or grafted bio power and an active infection can exist together.
        return switch (row.keyId()) {
            case "kindness_meme:self", "madubiao_meme:self", "bitter_melancholy:self", "impostor_meme:self" ->
                    row.kind()==KIND_SELF_BORROWED;
            case "bio:kindness_meme", "bio:madubiao_meme", "bio:bitter_melancholy", "bio:impostor_mimicry" ->
                    row.kind()==KIND_BIO_PASSIVE;
            case "locked:kindness_irreversible", "locked:madubiao_irreversible",
                 "locked:bitter_potato_irreversible", "locked:impostor_irreversible" -> true;
            default -> false;
        };
    }

    /** A row can be reached by more than one strand, e.g. a borrowed skill under both grafts and skills. */
    /** A rule may live on a carrier as a passive, a physical change or a paper slot.
     *  Use the same row for both branches, so it still has a single server-side identity. */
    private static boolean law(TraitEntry row, String key) {
        if (row.kind()==KIND_WORLD_TRAIT || key.startsWith("rule:") || key.startsWith("combat_law:")) return true;
        if (row.kind()==KIND_SELF_BORROWED) {
            return key.startsWith("bit:") || key.startsWith("block_sp:") || key.startsWith("self:")
                    || key.startsWith("bio:rule:") || key.startsWith("bio:bio:rule_")
                    || key.startsWith("bio:bio:climate_") || key.startsWith("bio:bio:concept_")
                    || key.equals("bio:bio:heavy_gravity") || key.equals("bio:bio:silent_footsteps")
                    || key.equals("bio:bio:explosive_body") || key.startsWith("active_skill:time_stop_dome|");
        }
        if (row.kind()==KIND_BLOCK_TRAIT && key.startsWith("physical:")) return true;
        return (row.kind()==KIND_BLOCK_TRAIT || row.kind()==KIND_ITEM_SPECIAL)
                && row.title()!=null && row.title().startsWith("[已嫁接法则]");
    }

    static String paperPrefix(String key,String fallback) {
        return key.startsWith("rule:") || key.startsWith("world:") || key.startsWith("combat_law:")
                || key.startsWith("bio:rule_") ? "[已嫁接法则] " : fallback;
    }

    /** Use the same mode-aware branches as the visible threads, including borrowed machine rules. */
    public static boolean graftedLaw(int branches) {
        return (branches & GRAFT.bit()) != 0 && (branches & LAW.bit()) != 0;
    }

    public static int classify(TraitEntry row, int mode) {
        String key = row.keyId() == null ? "" : row.keyId();
        if ((mode==MODE_ENTITY || mode==MODE_SELF) && infection(row)) {
            // Preserve the original trait route to the same cut, with no duplicate action.
            return INFECTION.bit() | (flatBody(row) ? TRAIT.bit() : 0);
        }
        if (mode==MODE_WORLD && row.kind()==KIND_WORLD_TRAIT) return LAW.bit();
        var tags = ConceptDirectory.classify(row);
        int mask = 0;
        for (var tag : tags) {
            mask |= switch (tag) {
                case SKILL -> SKILL.bit();
                case FX, RENDER -> EFFECT.bit();
                case SOUND -> SOUND.bit();
                case TEXTURE, MODEL, FORM -> FORM.bit();
                case SENSE, AI, ANIMATION, MOTION -> ACT.bit();
                case RELATION -> RELATION.bit();
                case DATA -> DATA.bit();
                case TIME, SPACE, CAUSE, CONDITION, REDSTONE, STRUCTURE, CHANCE, RANGE, COUNT, SPREAD -> LAW.bit();
                case UNKNOWN -> 0;
                default -> TRAIT.bit();
            };
        }
        if (key.startsWith("skill:") || key.startsWith("active_skill:") || key.startsWith("transfer_skill|")
                || key.startsWith("item_power:") || key.startsWith("item_power_cast:")) mask |= SKILL.bit();
        if (row.kind() == KIND_BIO_PASSIVE) {
            // The legacy catalogue uses BIO_PASSIVE for both body parts and combat powers.
            mask = switch (key) {
                case "bio:voice", "bio:silent_footsteps" -> SOUND.bit();
                case "bio:hostility", "bio:hatred_magnet" -> ACT.bit();
                case "bio:scale", "bio:transparent_body" -> FORM.bit();
                case "bio:explosive_body", "bio:wither_storm_tractor", "bio:wither_storm_devour" -> SKILL.bit();
                default -> TRAIT.bit();
            };
        }
        if (row.kind() == KIND_HUD_TRAIT && key.equals("bio:silent_footsteps")) mask = SOUND.bit();
        if (row.kind() == KIND_BLOCK_TRAIT || row.kind() == KIND_ITEM_FOOD
                || row.kind() == KIND_CORE_JSON || key.startsWith("item_prop:")) {
            mask |= TRAIT.bit();
        }
        if (row.kind() == KIND_RULE && key.startsWith("wiring:")) mask = LAW.bit();
        if (mask == 0) mask = TRAIT.bit();
        // Living hosts can only acquire machine parts by grafting. On a machine or a sheet
        // those same keys also identify native parts, including the halves of a split trait.
        boolean graft = TraitOrder.attached(row);
        if (key.startsWith("part:") && mode != MODE_ENTITY && mode != MODE_SELF) graft = false;
        if (key.startsWith("piston:") && mode == MODE_BLOCK) {
            // PistonParts uses the same key for a native head and an installed one.
            graft = graft && row.title() != null && row.title().startsWith("[已嫁接]");
        }
        if (graft) mask |= GRAFT.bit();
        if (law(row,key)) mask |= LAW.bit();
        return mask;
    }
}
