package com.abovethememe.core.resonance;

import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resource ids are the only link between a skill and a visual. No translated names, raw NBT or scripts. */
public final class EchoSource {
    private static final Pattern ID = Pattern.compile("([a-z0-9_.-]+):([a-z0-9_./-]+)");
    private static final Pattern FRAME = Pattern.compile("[_0-9]+$");
    private static final Set<String> GENERIC = Set.of("spell", "entity", "particle", "magic", "effect",
            "projectile", "bullet", "arrow", "attack", "mob", "burst", "trail", "small", "large", "charged");

    private EchoSource() {}

    public static ResourceLocation firstId(String spec, Predicate<ResourceLocation> valid) {
        if (spec == null || spec.length() > 2048) return null;
        Matcher m = ID.matcher(spec);
        int pos = 0;
        for (int n = 0; n < 8 && m.find(pos); n++) {
            String ns = m.group(1), path = m.group(2);
            if (ns.length() + path.length() < 160 && !path.contains("..") && !path.startsWith("/")) {
                ResourceLocation id = ResourceLocation.tryBuild(ns, path);
                if (id != null && valid.test(id)) return id;
            }
            pos = m.start(2); // also handle wrappers such as "effect:mod:burn"
        }
        return null;
    }

    /** The 1.20.1 particles atlas declares source "particle" with an empty sprite prefix. */
    public static ResourceLocation particleKey(ResourceLocation file) {
        String path = file.getPath();
        String directory = "textures/particle/";
        if (!path.startsWith(directory) || !path.endsWith(".png") || path.length() > 240
                || path.length() <= directory.length() + 4) return null;
        return ResourceLocation.tryBuild(file.getNamespace(), path.substring(directory.length(), path.length() - 4));
    }

    public static String stem(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return FRAME.matcher(name).replaceFirst("").replaceFirst("_(particle|particles)$", "");
    }

    /** A weak word such as 'projectile' must never select an unrelated mod's art. */
    public static int match(String source, String candidate) {
        if (source.isEmpty() || candidate.isEmpty()) return 0;
        if (source.equals(candidate)) return 100;
        List<String> tokens = List.of(source.split("[_./-]"));
        int points = 0;
        for (String token : candidate.split("[_./-]")) {
            if (token.length() < 4 || GENERIC.contains(token)) continue;
            if (tokens.contains(token)) points += token.length() >= 6 ? 15 : 8;
        }
        return Math.min(points, 95);
    }

    public static int color(ResourceLocation id) {
        String key = id.getNamespace() + "_" + id.getPath();
        if (key.matches(".*(frost|ice_|_ice|snow|glaci|cryo|freeze|blizzard).*")) return 0x80DDFF;
        if (key.matches(".*(ember|flame|fire|blaz|lava|magma|burn|ignis).*")) return 0xFF793A;
        if (key.matches(".*(spore|venom|poison|acid|bile|toxic|rot_|plague).*")) return 0xBAED54;
        if (key.matches(".*(abyss|sculk|tidal|water|hydro|ocean|coral).*")) return 0x29F4CC;
        if (key.matches(".*(wither|void|ender|shadow|amethyst|gravity|dark).*")) return 0xB68DFF;
        if (key.matches(".*(thunder|lightning|shock|holy|solar|sun_).*")) return 0xFFDB76;
        if (key.matches(".*(blood|crimson|rage|heart|wound|bleed).*")) return 0xFF557C;
        int hash = id.toString().hashCode();
        return 0x606060 | (hash ^ hash >>> 13) & 0x9F9F9F;
    }
}
