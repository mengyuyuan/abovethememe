package com.abovethememe.fabric;

import net.minecraft.world.level.block.Block;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** Normalise only the vocabulary inspected by the two read-only block visitors.
 * Loom normally remaps code, but it cannot remap names inside class resources or
 * descriptors assembled from strings. Keep the existing owner, signature and
 * side-effect checks. No classes are rewritten or loaded by the inspection. */
public final class BlockCallbackNames extends Remapper {
    private static final BlockCallbackNames INSTANCE = new BlockCallbackNames();
    private static final boolean INTERMEDIARY = Block.class.getName().equals("net.minecraft.class_2248");

    private BlockCallbackNames() {}

    public static ClassVisitor inspect(ClassVisitor visitor) {
        return INTERMEDIARY ? new ClassRemapper(visitor, INSTANCE) : visitor;
    }

    @Override public String map(String name) {
        return switch (name) {
            case "net/minecraft/class_2338" -> "net/minecraft/core/BlockPos";
            case "net/minecraft/class_6880" -> "net/minecraft/core/Holder";
            case "net/minecraft/class_5819" -> "net/minecraft/util/RandomSource";
            case "net/minecraft/class_1267" -> "net/minecraft/world/Difficulty";
            case "net/minecraft/class_1282" -> "net/minecraft/world/damagesource/DamageSource";
            case "net/minecraft/class_8109" -> "net/minecraft/world/damagesource/DamageSources";
            case "net/minecraft/class_1291" -> "net/minecraft/world/effect/MobEffect";
            case "net/minecraft/class_1293" -> "net/minecraft/world/effect/MobEffectInstance";
            case "net/minecraft/class_1294" -> "net/minecraft/world/effect/MobEffects";
            case "net/minecraft/class_1297" -> "net/minecraft/world/entity/Entity";
            case "net/minecraft/class_1299" -> "net/minecraft/world/entity/EntityType";
            case "net/minecraft/class_1309" -> "net/minecraft/world/entity/LivingEntity";
            case "net/minecraft/class_1890" -> "net/minecraft/world/item/enchantment/EnchantmentHelper";
            case "net/minecraft/class_1937" -> "net/minecraft/world/level/Level";
            case "net/minecraft/class_2680" -> "net/minecraft/world/level/block/state/BlockState";
            case "net/minecraft/class_2741" -> "net/minecraft/world/level/block/state/properties/BlockStateProperties";
            case "net/minecraft/class_2746" -> "net/minecraft/world/level/block/state/properties/BooleanProperty";
            case "net/minecraft/class_2753" -> "net/minecraft/world/level/block/state/properties/DirectionProperty";
            case "net/minecraft/class_2754" -> "net/minecraft/world/level/block/state/properties/EnumProperty";
            case "net/minecraft/class_2758" -> "net/minecraft/world/level/block/state/properties/IntegerProperty";
            case "net/minecraft/class_2769" -> "net/minecraft/world/level/block/state/properties/Property";
            case "net/minecraft/class_243" -> "net/minecraft/world/phys/Vec3";
            default -> name;
        };
    }

    @Override public String mapFieldName(String owner, String name, String descriptor) {
        return switch (name) {
            case "field_5801" -> "PEACEFUL";
            case "field_9236" -> "isClientSide";
            default -> name;
        };
    }

    @Override public String mapMethodName(String owner, String name, String descriptor) {
        return switch (name) {
            case "method_37222", "method_6092" -> "addEffect";
            case "method_9496" -> "animateTick";
            case "method_48826" -> "cactus";
            case "method_59917" -> "campfire";
            case "method_48923", "method_48963" -> "damageSources";
            case "method_22352", "method_30093", "method_8651" -> "destroyBlock";
            case "method_9548" -> "entityInside";
            case "method_48830" -> "generic";
            case "method_35230", "method_8321" -> "getBlockEntity";
            case "method_18798" -> "getDeltaMovement";
            case "method_8407" -> "getDifficulty";
            case "method_6063" -> "getMaxHealth";
            case "method_32312" -> "getTicksFrozen";
            case "method_5864" -> "getType";
            case "method_11654" -> "getValue";
            case "method_23317" -> "getX";
            case "method_23318" -> "getY";
            case "method_23321" -> "getZ";
            case "method_6059" -> "hasEffect";
            case "method_8216" -> "hasFrostWalker";
            case "method_48820" -> "hotFloor";
            case "method_5643" -> "hurt";
            case "method_48794" -> "inFire";
            case "method_8608" -> "isClientSide";
            case "method_5679" -> "isInvulnerableTo";
            case "method_21749" -> "isSteppingCarefully";
            case "method_6005" -> "knockback";
            case "method_5844" -> "makeStuckInBlock";
            case "method_18805" -> "multiply";
            case "method_1021" -> "scale";
            case "method_30092", "method_8652" -> "setBlock";
            case "method_8501" -> "setBlockAndUpdate";
            case "method_18799", "method_18800" -> "setDeltaMovement";
            case "method_32317" -> "setTicksFrozen";
            case "method_9591" -> "stepOn";
            case "method_48835" -> "sweetBerryBush";
            case "method_48832" -> "wither";
            default -> name;
        };
    }
}
