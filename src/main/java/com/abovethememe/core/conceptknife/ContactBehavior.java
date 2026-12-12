package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.ContactMotionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import static org.objectweb.asm.Opcodes.*;

/**
 * The actual registered block receives the captured state, never a state read
 * from the new carrier. No block placement, block entity or fake world is needed.
 * A callback is eligible only when its entire body fits the contact vocabulary.
 */
public final class ContactBehavior {
    private ContactBehavior() {}

    private static final int REJECT = -1, NONE = 0, DAMAGE = 1, STICK = 2, MOTION = 4,
            FREEZE = 8, EFFECT = 16, KNOCKBACK = 32;
    private static final class Contact {
        final Level level;
        final BlockPos pos;
        final BlockState state;
        final Entity visitor;
        Vec3 stuck;

        Contact(Level level, BlockPos pos, BlockState state, Entity visitor) {
            this.level = level;
            this.pos = pos.immutable();
            this.state = state;
            this.visitor = visitor;
        }
    }
    private static final ThreadLocal<Contact> CALLING = new ThreadLocal<>();

    public static boolean inCallback() { return CALLING.get() != null; }

    /** A local severance belongs to the underlying block. Ignore it only for
     * this exact borrowed call, never for a different contact caused by a hit. */
    public static boolean inCallback(Level level, BlockPos pos, BlockState state, Entity visitor) {
        Contact c = CALLING.get();
        return c != null && c.visitor == visitor && c.state == state && c.level == level && c.pos.equals(pos);
    }

    public static boolean borrowedSnow(Entity visitor) {
        Contact c = CALLING.get();
        return c != null && c.visitor == visitor && c.state.is(Blocks.POWDER_SNOW);
    }

    public static boolean protectSnowCarrier(Level level, BlockPos pos) {
        Contact c = CALLING.get();
        return c != null && c.level == level && c.pos.equals(pos) && c.state.is(Blocks.POWDER_SNOW);
    }

    /** Only capture a real write to Entity.stuckSpeedMultiplier. An immunity
     * cancelling makeStuckInBlock before that point must also win on the client. */
    public static void recordStuck(Entity visitor, BlockState state, Vec3 multiplier) {
        Contact c = CALLING.get();
        if (c != null && c.visitor == visitor && c.state == state && visitor instanceof ServerPlayer)
            c.stuck = multiplier;
    }

    /** A solid carrier never intersects the centre of a falling entity. Inspect
     * only faces within vanilla honey's 1/16 inset and a small collision epsilon. */
    public static void slideFaces(LivingEntity visitor, Consumer<BlockPos> action) {
        if (visitor.onGround() || visitor.isPassenger() || !visitor.isAlive()
                || visitor.getDeltaMovement().y >= -.08 && !(visitor instanceof ServerPlayer)) return;
        var box = visitor.getBoundingBox();
        double y = box.minY + .063;
        int bx = Mth.floor(visitor.getX()), bz = Mth.floor(visitor.getZ()), by = Mth.floor(y);
        int west = Mth.floor(box.minX-.003), east = Mth.floor(box.maxX+.003);
        int north = Mth.floor(box.minZ-.003), south = Mth.floor(box.maxZ+.003);
        if (west != bx && west+1-box.minX <= .063) action.accept(new BlockPos(west,by,bz));
        if (east != bx && box.maxX-east <= .063) action.accept(new BlockPos(east,by,bz));
        if (north != bz && north+1-box.minZ <= .063) action.accept(new BlockPos(bx,by,north));
        if (south != bz && box.maxZ-south <= .063) action.accept(new BlockPos(bx,by,south));
    }

    private record Hooks(int step, int inside) {
        static final Hooks EMPTY = new Hooks(NONE, NONE), UNKNOWN = new Hooks(REJECT, REJECT);
        // One paper represents one native callback. Never merge an ambiguous pair.
        boolean supported() { return step > 0 && inside == NONE || inside > 0 && step == NONE; }
    }

    private static final ClassValue<Hooks> INSPECTED = new ClassValue<>() {
        @Override protected Hooks computeValue(Class<?> type) {
            // Both methods on Block/BlockBehaviour are empty in 1.20.1.
            if (type == Block.class) return Hooks.EMPTY;
            if (!Block.class.isAssignableFrom(type)) return Hooks.UNKNOWN;
            String owner = Type.getInternalName(type);
            try (InputStream file = type.getResourceAsStream("/" + owner + ".class")) {
                if (file == null) return Hooks.UNKNOWN;
                ClassReader reader = new ClassReader(file);
                String parent = Type.getInternalName(type.getSuperclass());
                if (!owner.equals(reader.getClassName()) || !parent.equals(reader.getSuperName())) return Hooks.UNKNOWN;
                Hooks inherited = get(type.getSuperclass());
                Audit audit = new Audit(owner, parent, inherited);
                reader.accept(audit, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return audit.result();
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                AboveTheMemeMod.LOGGER.debug("Could not inspect contact callback on {}", owner, unavailable);
                return Hooks.UNKNOWN;
            }
        }
    };

    private static Hooks hooks(BlockState state) {
        if (state == null || state.isAir()) return Hooks.EMPTY;
        Block block = state.getBlock();
        // Audited 1.20.1 implementations only. Never extend the particle-loop,
        // advancement or snow-melting exceptions to a subclass supplied by a mod.
        if (block == Blocks.POWDER_SNOW && block.getClass()==PowderSnowBlock.class) return SNOW;
        if (block == Blocks.HONEY_BLOCK && block.getClass()==HoneyBlock.class
                || block == Blocks.BUBBLE_COLUMN && block.getClass()==BubbleColumnBlock.class) return MOVING;
        if (block instanceof CampfireBlock && state.hasProperty(CampfireBlock.LIT)
                && !state.getValue(CampfireBlock.LIT)) return Hooks.EMPTY;
        // The same class backs the sticky and the decorative resin registrations.
        if (block.getClass().getName().equals("com.github.alexthe666.iceandfire.block.BlockMyrmexResin")) {
            var id = ForgeRegistries.BLOCKS.getKey(block);
            if (id == null || !id.getPath().startsWith("myrmex_resin_sticky_")) return Hooks.EMPTY;
        }
        return INSPECTED.get(block.getClass());
    }

    private static final Hooks MOVING = new Hooks(NONE,MOTION);
    private static final Hooks SNOW = new Hooks(NONE,STICK | FREEZE);

    static boolean verified(Class<? extends Block> block) { return INSPECTED.get(block).supported(); }
    public static boolean supports(BlockState state) { return hooks(state).supported(); }
    public static boolean inside(BlockState state) {
        Hooks h = hooks(state);
        return h.supported() && h.inside > 0;
    }
    public static boolean stepOn(BlockState state) {
        Hooks h = hooks(state);
        return h.supported() && h.step > 0;
    }

    public static String label(BlockState state) {
        Hooks h = hooks(state);
        if (!h.supported()) return "";
        if (state.is(Blocks.MAGMA_BLOCK)) return "踩踏灼伤";
        if (state.is(Blocks.CACTUS)) return "仙人掌刺伤";
        if (state.is(Blocks.CAMPFIRE)) return "营火灼伤";
        if (state.is(Blocks.SOUL_CAMPFIRE)) return "灵魂营火灼伤";
        if (state.is(Blocks.COBWEB)) return "蛛网缠绕";
        if (state.is(Blocks.SLIME_BLOCK)) return "踩踏减速";
        if (state.is(Blocks.WITHER_ROSE)) return "凋零玫瑰侵蚀";
        if (state.is(Blocks.HONEY_BLOCK)) return "蜂蜜贴壁滑落";
        if (state.is(Blocks.POWDER_SNOW)) return "细雪陷足与冻结";
        if (state.is(Blocks.BUBBLE_COLUMN))
            return state.getValue(BubbleColumnBlock.DRAG_DOWN) ? "气泡柱下曳" : "气泡柱上涌";
        if (state.is(Blocks.SWEET_BERRY_BUSH))
            return state.getValue(SweetBerryBushBlock.AGE) > 0 ? "枝条缠绕与刺伤" : "幼枝缠绕";
        int traits = h.step | h.inside;
        var parts = new java.util.ArrayList<String>(4);
        if ((traits & DAMAGE) != 0) parts.add("伤害");
        if ((traits & KNOCKBACK) != 0) parts.add("击退");
        if ((traits & STICK) != 0) parts.add("缠绕");
        if ((traits & MOTION) != 0) parts.add("变速");
        if ((traits & FREEZE) != 0) parts.add("冻结");
        if ((traits & EFFECT) != 0) parts.add("状态效果");
        String source = state.getBlock().getName().getString().replace('|',' ');
        return source.substring(0, Math.min(64,source.length())) + " · "
                + (h.step > 0 ? "踩踏" : "接触") + String.join("与",parts);
    }

    /** True means the callback ran. Native immunities and timing still decide its result. */
    @SuppressWarnings("deprecation")
    public static boolean apply(ServerLevel level, BlockPos pos, BlockState state, LivingEntity visitor) {
        if (level == null || pos == null || visitor == null || visitor.level() != level || !visitor.isAlive()
                || visitor.isSpectator() || !level.getServer().isSameThread() || inCallback()
                || level.isOutsideBuildHeight(pos) || !level.isLoaded(pos)) return false;
        Hooks h = hooks(state);
        if (!h.supported()) return false;
        Contact contact = new Contact(level,pos,state,visitor);
        CALLING.set(contact);
        try {
            if (h.step > 0) state.getBlock().stepOn(level, pos, state, visitor);
            else state.getBlock().entityInside(state, level, pos, visitor);
            if (visitor instanceof ServerPlayer player && (contact.stuck != null || h == SNOW
                    || (h.step | h.inside) == MOTION)) {
                ModNetwork.sendToPlayer(player,new ContactMotionPacket(player.getId(),level.dimension().location(),
                        contact.pos,Block.getId(state),contact.stuck));
            }
            return true;
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Native contact unavailable on {}", state, incompatible);
            return false;
        } finally {
            CALLING.remove();
        }
    }

    /** Local movement prediction uses the local velocity, which can differ from
     * the server's. Never run a damage/status callback a second time on the client. */
    @SuppressWarnings("deprecation")
    public static void clientMotion(Player player, BlockPos pos, BlockState state, Vec3 stuck) {
        Level level = player.level();
        if (!level.isClientSide || !player.isLocalPlayer() || inCallback()) return;
        Hooks h = hooks(state);
        if (!h.supported()) return;
        CALLING.set(new Contact(level,pos,state,player));
        try {
            int traits = h.step | h.inside;
            if (h == SNOW) player.setIsInPowderSnow(true);
            if (stuck != null && (traits & STICK) != 0 && stuck.lengthSqr() <= 16)
                player.makeStuckInBlock(state,stuck);
            if (traits == MOTION) {
                if (h.step > 0) state.getBlock().stepOn(level,pos,state,player);
                else state.getBlock().entityInside(state,level,pos,player);
            }
        } catch (RuntimeException | LinkageError incompatible) {
            AboveTheMemeMod.LOGGER.debug("Unavailable local contact prediction {}",state,incompatible);
        } finally {
            CALLING.remove();
        }
    }

    private static final String WORLD = "net/minecraft/world/", ENTITY = WORLD+"entity/Entity",
            LIVING = WORLD+"entity/LivingEntity", STATE = WORLD+"level/block/state/BlockState",
            LEVEL = WORLD+"level/Level", POS = "net/minecraft/core/BlockPos", VEC = WORLD+"phys/Vec3",
            SOURCES = WORLD+"damagesource/DamageSources", SOURCE = WORLD+"damagesource/DamageSource",
            STATUS = WORLD+"effect/MobEffect", DOSE = STATUS+"Instance",
            PROPERTY = WORLD+"level/block/state/properties/", REGISTRY = "net/minecraftforge/registries/RegistryObject";
    private static final String STEP = "(L"+LEVEL+";L"+POS+";L"+STATE+";L"+ENTITY+";)V";
    private static final String INSIDE = "(L"+STATE+";L"+LEVEL+";L"+POS+";L"+ENTITY+";)V";
    private static final String SPORE = "com/Harbinger/Spore/", SPORE_HELPERS = SPORE+"ExtremelySusThings/";
    private static final Set<String> SPORE_TARGETS = Set.of(SPORE+"Sblocks/Tar",
            SPORE+"Sblocks/FangLump",SPORE+"Sblocks/HangingPlant");

    private static boolean callback(boolean step, String name, String desc) {
        return step ? STEP.equals(desc) && ("stepOn".equals(name) || "m_141947_".equals(name))
                : INSIDE.equals(desc) && ("entityInside".equals(name) || "m_7892_".equals(name));
    }

    private static final class Audit extends ClassVisitor {
        final String owner, parent;
        final Hooks inherited;
        Body step, inside;
        boolean duplicate;

        Audit(String owner, String parent, Hooks inherited) {
            super(ASM9);
            this.owner = owner;
            this.parent = parent;
            this.inherited = inherited;
        }

        @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            boolean onTop = callback(true, name, desc);
            if (!onTop && !callback(false, name, desc)) return null;
            if (onTop ? step != null : inside != null) duplicate = true;
            Body body = new Body(this, onTop);
            if ((access & (ACC_ABSTRACT | ACC_NATIVE | ACC_STATIC | ACC_SYNCHRONIZED)) != 0) body.reject();
            if (onTop) step = body;
            else inside = body;
            return body;
        }

        Hooks result() {
            return duplicate ? Hooks.UNKNOWN : new Hooks(step == null ? inherited.step : step.traits,
                    inside == null ? inherited.inside : inside.traits);
        }
    }

    /** Forward branches only. No helper calls, loops, exception handlers, callbacks
     * through lambdas, field writes, container access or extra world objects. */
    private static final class Body extends MethodVisitor {
        final Audit audit;
        final boolean step;
        final Set<Label> visited = new HashSet<>();
        int traits, calls;
        boolean sporeSelector;

        Body(Audit audit, boolean step) {
            super(ASM9);
            this.audit = audit;
            this.step = step;
        }

        void reject() { traits = REJECT; }
        @Override public void visitLabel(Label label) { visited.add(label); }
        @Override public void visitJumpInsn(int opcode, Label label) {
            if (opcode == JSR || visited.contains(label)) reject();
        }
        @Override public void visitVarInsn(int opcode, int var) { if (opcode == RET) reject(); }
        @Override public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) { reject(); }
        @Override public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) { reject(); }
        @Override public void visitTryCatchBlock(Label start, Label end, Label handler, String type) { reject(); }
        @Override public void visitInvokeDynamicInsn(String name, String desc, Handle handle, Object... args) { reject(); }
        @Override public void visitMultiANewArrayInsn(String desc, int dims) { reject(); }
        @Override public void visitIntInsn(int opcode, int operand) { if (opcode == NEWARRAY) reject(); }
        @Override public void visitLdcInsn(Object value) {
            if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) reject();
        }
        @Override public void visitInsn(int opcode) {
            if (opcode == ATHROW || opcode == MONITORENTER || opcode == MONITOREXIT
                    || opcode >= IASTORE && opcode <= SASTORE || opcode >= IALOAD && opcode <= SALOAD) reject();
        }
        @Override public void visitTypeInsn(int opcode, String type) {
            if (opcode == ANEWARRAY || opcode == NEW && !VEC.equals(type) && !DOSE.equals(type)) reject();
        }

        @Override public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (opcode == GETFIELD) {
                if (owner.equals(audit.owner) && desc.length()==1) return; // e.g. campfire damage, sticky resin
                if (LEVEL.equals(owner) && "Z".equals(desc) && ("isClientSide".equals(name) || "f_46443_".equals(name))) return;
                if ((ENTITY.equals(owner) || LIVING.equals(owner)) && ("D".equals(desc) || "I".equals(desc))) return;
                if (VEC.equals(owner) && "D".equals(desc)) return;
            }
            if (opcode == GETSTATIC) {
                if ((owner.equals(audit.owner) || owner.equals(PROPERTY+"BlockStateProperties"))
                        && desc.startsWith("L"+PROPERTY) && desc.endsWith("Property;")) return;
                if (owner.equals(ENTITY+"Type") && desc.equals("L"+ENTITY+"Type;")) return;
                if (owner.equals(WORLD+"Difficulty") && name.equals("PEACEFUL")
                        && desc.equals("L"+WORLD+"Difficulty;")) return;
                if (owner.equals(STATUS+"s") && desc.equals("L"+STATUS+";")) return;
                // Spore 2.2.0j checks its own immunity and blacklist in a cached
                // predicate. Only these bodies may read that specific selector.
                if (owner.equals(SPORE_HELPERS+"Utilities") && name.equals("TARGET_SELECTOR")
                        && desc.equals("L"+SPORE_HELPERS+"BooleanCache;") && SPORE_TARGETS.contains(audit.owner)) {
                    sporeSelector = true;
                    return;
                }
                if (owner.equals(SPORE+"Core/Seffects") && (name.equals("CORROSION")
                        || sporeSelector && (name.equals("IGNITABLE") || name.equals("MARKER")))
                        && desc.equals("L"+REGISTRY+";")) return;
            }
            reject();
        }

        @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (++calls > 48 || itf) { reject(); return; }
            if (sporeSelector && opcode == INVOKEVIRTUAL && owner.equals(SPORE_HELPERS+"BooleanCache")
                    && name.equals("Test") && desc.equals("(Ljava/lang/Object;)Z")) return;
            if (opcode == INVOKESPECIAL && audit.parent.equals(owner) && callback(step,name,desc)) {
                traits |= step ? audit.inherited.step : audit.inherited.inside;
                return;
            }
            traits |= operation(owner, name, desc);
        }
    }

    /** Exact JVM owners and descriptors, accepting Mojang and production SRG names. */
    private static int operation(String owner, String name, String desc) {
        if (ENTITY.equals(owner) || LIVING.equals(owner)) {
            return switch (name) {
                case "hurt","m_6469_" -> desc.equals("(L"+SOURCE+";F)Z") ? DAMAGE : REJECT;
                case "knockback","m_147240_" -> desc.equals("(DDD)V") ? KNOCKBACK : REJECT;
                case "makeStuckInBlock","m_7601_" -> desc.equals("(L"+STATE+";L"+VEC+";)V") ? STICK : REJECT;
                case "setDeltaMovement","m_20256_" -> desc.equals("(L"+VEC+";)V") ? MOTION : REJECT;
                case "setTicksFrozen","m_146917_" -> desc.equals("(I)V") ? FREEZE : REJECT;
                case "addEffect","m_7292_" -> desc.equals("(L"+DOSE+";)Z") ? EFFECT : REJECT;
                case "hasEffect","m_21023_" -> desc.equals("(L"+STATUS+";)Z") ? NONE : REJECT;
                case "getMaxHealth","m_21233_" -> desc.equals("()F") ? NONE : REJECT;
                case "getDeltaMovement","m_20184_" -> desc.equals("()L"+VEC+";") ? NONE : REJECT;
                case "getTicksFrozen","m_146888_" -> desc.equals("()I") ? NONE : REJECT;
                case "getX","getY","getZ","m_20185_","m_20186_","m_20189_" -> desc.equals("()D") ? NONE : REJECT;
                case "getType","m_6095_" -> desc.equals("()L"+ENTITY+"Type;") ? NONE : REJECT;
                case "isSteppingCarefully","m_20161_" -> desc.equals("()Z") ? NONE : REJECT;
                case "isInvulnerableTo","m_6673_" -> desc.equals("(L"+SOURCE+";)Z") ? NONE : REJECT;
                case "damageSources","m_269291_" -> desc.equals("()L"+SOURCES+";") ? NONE : REJECT;
                default -> REJECT;
            };
        }
        return switch (owner) {
            case LEVEL -> switch (name) {
                case "damageSources","m_269111_" -> desc.equals("()L"+SOURCES+";") ? NONE : REJECT;
                case "getDifficulty","m_46791_" -> desc.equals("()L"+WORLD+"Difficulty;") ? NONE : REJECT;
                case "isClientSide","m_5776_" -> desc.equals("()Z") ? NONE : REJECT;
                default -> REJECT;
            };
            case SOURCES -> switch (name) {
                case "hotFloor","cactus","inFire","sweetBerryBush","generic","wither","m_269251_",
                        "m_269047_","m_269325_","m_269387_","m_269555_","m_269264_" ->
                        desc.equals("()L"+SOURCE+";") ? NONE : REJECT;
                default -> REJECT;
            };
            case VEC -> switch (name) {
                case "<init>" -> desc.equals("(DDD)V") ? NONE : REJECT;
                case "scale","m_82490_" -> desc.equals("(D)L"+VEC+";") ? NONE : REJECT;
                case "multiply","m_82542_" -> desc.equals("(DDD)L"+VEC+";") ? NONE : REJECT;
                default -> REJECT;
            };
            case STATE -> ("getValue".equals(name) || "m_61143_".equals(name))
                    && desc.equals("(L"+PROPERTY+"Property;)Ljava/lang/Comparable;") ? NONE : REJECT;
            case WORLD+"item/enchantment/EnchantmentHelper" -> ("hasFrostWalker".equals(name) || "m_44938_".equals(name))
                    && desc.equals("(L"+LIVING+";)Z") ? NONE : REJECT;
            case REGISTRY -> name.equals("get") && desc.equals("()Ljava/lang/Object;") ? NONE : REJECT;
            case DOSE -> name.equals("<init>") && (desc.equals("(L"+STATUS+";II)V")
                    || desc.equals("(L"+STATUS+";I)V")) ? NONE : REJECT;
            case "java/lang/Boolean" -> name.equals("booleanValue") && desc.equals("()Z") ? NONE : REJECT;
            case "java/lang/Integer" -> name.equals("intValue") && desc.equals("()I") ? NONE : REJECT;
            case "java/lang/Math" -> name.equals("abs") && desc.equals("(D)D") ? NONE : REJECT;
            default -> REJECT;
        };
    }
}
