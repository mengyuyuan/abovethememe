package com.abovethememe.yulong;

import java.util.Locale;

/** Ids shared by both registries and the authored station template. */
public enum ModuleType {
    SHELL, DECK, STRUT, PLINTH, RIB, BAND, CAUTION, LIGHT, GLASS, RACK, SEAL, NUMBER,
    MAT, GATE, SEAT, BENCH, RECEIVER, RECORDER, SCANNER, MEDIC, BEACON, CAPSULE,
    PEARL, FOG, JET, SLAB, FIN, SEAM, FROST, BLUE, SUN, RIM, WINDOW, SUITE, CORE,
    STONE, SLATE, ICE, HATCH, FILM, RETURN_GATE, CITY_GATE, HALL_GATE, SUMMIT_GATE,
    LIFT, WAYMARK, SPINE, LENS,
    STAIR, TITANIUM_STAIR, ALLOY, FASCIA, COFFER, SILL, JADE, CABIN, BRACE, PLANTER, LEAF, INLAY;

    public String id() { return "yulong_" + name().toLowerCase(Locale.ROOT); }

    public int light() {
        return switch (this) {
            case LIGHT, BEACON, FROST, BLUE, SUN, CORE, LENS, RIM -> 15;
            case SEAM, WAYMARK, FILM, RETURN_GATE, CITY_GATE, HALL_GATE, SUMMIT_GATE, LIFT -> 12;
            case COFFER -> 15;
            case SILL -> 13;
            case CABIN -> 10;
            case FASCIA, INLAY -> 8;
            case SUITE -> 6;
            case MAT, BAND, RACK, SEAL, NUMBER -> 6;
            case RECEIVER, RECORDER, SCANNER, MEDIC, CAPSULE -> 11;
            default -> 0;
        };
    }

    public boolean interactive() {
        return this == RECEIVER || this == RECORDER || this == SCANNER || this == MEDIC
                || this == GATE || this == HATCH || this == FILM || this == LIFT || portal();
    }

    public boolean portal() {
        return this == RETURN_GATE || this == CITY_GATE || this == HALL_GATE || this == SUMMIT_GATE;
    }
}
