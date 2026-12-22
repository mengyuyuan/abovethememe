package com.abovethememe.core.authorbrush;

import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.BlockAnnotation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Only loaded blocks with an explicit step condition need a contact query. Server thread only. */
final class BlockFootsteps {
    private static Map<BlockAnnotation, BlockFootsteps> sites = new IdentityHashMap<>();
    private static boolean dirty = true;

    private final FootstepClause clause;
    private final Set<UUID> standing = new HashSet<>();
    private final Set<UUID> touching = new HashSet<>();

    private BlockFootsteps(BlockAnnotation ann) {
        clause = FootstepClause.read(ann.scriptOrLabel());
    }

    static void changed() { dirty = true; }

    static void clear() {
        sites.clear();
        dirty = true;
    }

    static boolean conditional(BlockAnnotation ann) {
        var site = sites.get(ann);
        return site != null ? site.clause != null : FootstepClause.read(ann.scriptOrLabel()) != null;
    }

    static void tick(ServerLevel level, AuthorManuscriptWorldData data) {
        if (dirty) {
            var previous = sites;
            sites = new IdentityHashMap<>();
            for (var ann : data.getBlockAnnotations().values()) {
                if (!AuthorBlockAnnotationManager.MODE_SCRIPT_TRIGGER.equals(ann.mode())) continue;
                var existing = previous.get(ann);
                sites.put(ann, existing != null ? existing : new BlockFootsteps(ann));
            }
            dirty = false;
        }
        if (sites.isEmpty()) return;
        String dim = level.dimension().location().toString();
        for (var entry : sites.entrySet()) {
            var ann = entry.getKey();
            var site = entry.getValue();
            if (site.clause == null || !dim.equals(ann.dim())) continue;
            if (!level.isLoaded(ann.pos()) || level.getBlockState(ann.pos()).isAir()) {
                site.standing.clear();
                continue;
            }
            site.visit(level, ann);
        }
    }

    private void visit(ServerLevel level, BlockAnnotation ann) {
        var pos = ann.pos();
        // The bounding box is just a broad phase. Require support at the feet, not a flank
        // overlapping this block, a rider above it, or a traveller flying across the floor.
        var entrants = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).expandTowards(0, 0.6, 0),
                e -> e.isAlive() && !e.isSpectator() && e.onGround() && !e.isPassenger()
                        && e.getOnPos().equals(pos) && matches(ann, e));
        if (entrants.isEmpty()) {
            standing.clear();
            return;
        }
        touching.clear();
        for (var e : entrants) {
            touching.add(e.getUUID());
            if (standing.add(e.getUUID()) && e.isAlive()) {
                StoryDirectorScheduler.enqueueFootstep(level, ann.ownerUuid(), e, clause.outcome());
            }
        }
        standing.retainAll(touching);
    }

    // A block can still strike, heal or transform its visitor when its writer is offline.
    // Inventory, equipment and author-only operations must never borrow a bystander's identity.
    static boolean canRunWithoutPlayer(StoryScriptCompiler.ActionKind action) {
        return switch (action) {
            case SUMMON_LIGHTNING, EXPLOSION, ELEMENTAL_STORM, SUMMON_ENTITY, MORPH_ENTITY,
                    MAKE_FRAGILE, TIME_FREEZE, PACIFY_SLEEP, LEVITATE_LAUNCH, FULL_HEAL,
                    NARRATIVE_KILL, SET_ENTITY_HP, APPLY_BUFF, SET_TIME, SET_WEATHER, NARRATION_ONLY -> true;
            default -> false;
        };
    }

    private boolean matches(BlockAnnotation ann, LivingEntity walker) {
        boolean author = walker.getUUID().equals(ann.ownerUuid());
        return switch (clause.who()) {
            case "*" -> true;
            case "player" -> walker instanceof ServerPlayer;
            case "author" -> author;
            case "others" -> walker instanceof ServerPlayer && !author;
            case "animal" -> walker instanceof Animal;
            case "hostile" -> AuthorWorldLawManager.isHostileEntity(walker);
            default -> clause.who().startsWith("@")
                    ? walker instanceof ServerPlayer p && p.getScoreboardName().equalsIgnoreCase(clause.who().substring(1))
                    : clause.who().equals(BuiltInRegistries.ENTITY_TYPE.getKey(walker.getType()).toString());
        };
    }
}
