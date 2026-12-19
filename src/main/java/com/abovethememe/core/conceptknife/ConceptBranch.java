package com.abovethememe.core.conceptknife;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** The short, spatial view of the catalogue. Keep the original row identity and ordering. */
public enum ConceptBranch {
    GRAFT("嫁接", 0xFFD795), SKILL("技能", 0x8AEBFF), TRAIT("特性", 0xBCACFF),
    FORM("材质", 0xFFB8DA), ACT("行为", 0xAEF5D7), EFFECT("特效", 0xF5BCFF),
    SOUND("声音", 0x9FCFFF), RELATION("关系", 0xFFD4A2), DATA("属性", 0xC7E8FF), LAW("规则", 0xAEC2FE);

    public final String label;
    public final int tint;

    ConceptBranch(String label, int tint) {
        this.label = label;
        this.tint = tint;
    }

    public int bit() { return 1 << ordinal(); }

    /** A row can be reached by more than one strand, e.g. a borrowed skill under both grafts and skills. */
    public static int classify(TraitEntry row, int mode) {
        String key = row.keyId() == null ? "" : row.keyId();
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
        if (graft || key.startsWith("ungraft:")) mask |= GRAFT.bit();
        return mask;
    }
}
