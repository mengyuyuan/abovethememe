package com.abovethememe.core.conceptknife;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Some weapons implement their on-hit effect entirely in a combat subscriber.
 * Let that subscriber evaluate its own conditions and chance, once, on the real event.
 * Only a read-only comparison to one registered item may see the borrowed identity.
 */
final class CombatItemCheck {
    private static final StackWalker FRAMES = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private final Map<Item,ItemStack> answers = new HashMap<>();
    private boolean lookingUp;

    static CombatItemCheck begin(ServerPlayer actor) {
        var hand = actor.getMainHandItem();
        return cut(hand) || InheritanceEngine.tagged(hand) || MiningGrants.on(hand) != null
                || actor.getPersistentData().contains(MiningGrants.MOUNT)
                || actor.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS)
                ? new CombatItemCheck() : null;
    }

    private static boolean cut(ItemStack hand) {
        return !hand.isEmpty() && (ItemMechanicInspector.isSpecialSevered(hand) || ToolRatings.Part.HIT.missing(hand));
    }

    ItemStack read(ServerPlayer actor, ItemStack held) {
        if (lookingUp || BorrowedEquipment.current(actor,EquipmentSlot.MAINHAND) != null) return held;
        var frame = FRAMES.walk(frames -> frames.limit(8).dropWhile(f -> {
            var c = f.getDeclaringClass();
            return c == CombatItemCheck.class || c == PlayerMeleeSkill.class || c == LivingEntity.class;
        }).findFirst().orElse(null));
        if (frame == null) return held;
        String caller = frame.getClassName();
        if (caller.startsWith("net.minecraft.") || caller.startsWith("net.minecraftforge.")
                || caller.startsWith("net.neoforged.") || caller.startsWith("com.abovethememe.")) return held;
        var check = CHECKS.get(frame.getDeclaringClass()).get(frame.getMethodName() + frame.getDescriptor());
        if (check == null) return held;
        var source = check.resolve(frame.getDeclaringClass().getClassLoader());
        if (source == null || held.is(source) && !cut(held)) return held;
        if (!answers.containsKey(source)) {
            lookingUp = true;
            try {
                answers.put(source,ItemStack.EMPTY);
                InheritanceEngine.any(actor, i -> i == source, stack -> {
                    if (!stack.is(source)) return false;
                    answers.put(source,stack);
                    return true;
                }, ToolRatings.Part.HIT);
            } finally {
                lookingUp = false;
            }
        }
        var found = answers.get(source);
        return !found.isEmpty() || held.is(source) ? found : held;
    }

    private static final ClassValue<Map<String,Reference>> CHECKS = new ClassValue<>() {
        @Override protected Map<String,Reference> computeValue(Class<?> c) {
            var loader = c.getClassLoader();
            if (loader != null) try (var stream = loader.getResourceAsStream(c.getName().replace('.','/') + ".class")) {
                if (stream != null) return inspect(new ClassReader(stream));
            } catch (IOException | RuntimeException | LinkageError ignored) { }
            return Map.of();
        }
    };

    record Reference(String owner, String field) {
        // Resolve only a public constant found in an installed listener. Paper data never provides class names.
        Item resolve(ClassLoader loader) {
            try {
                var type = Class.forName(owner.replace('/','.'),false,loader);
                var f = type.getField(field);
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) return null;
                var name = f.getType().getName();
                boolean registered = name.endsWith(".RegistryObject") || name.endsWith(".DeferredItem")
                        || name.endsWith(".DeferredHolder");
                if (!registered && !Item.class.isAssignableFrom(f.getType())) return null;
                var value = f.get(null);
                if (registered && value instanceof Supplier<?> provider) value = provider.get();
                return value instanceof Item i ? i : null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { return null; }
        }
    }

    static Map<String,Reference> inspect(ClassReader bytes) {
        class Listener extends ClassVisitor {
            boolean combat;
            final Map<String,Reference> checks = new HashMap<>();
            Listener() { super(Opcodes.ASM9); }
            @Override public void visit(int v, int a, String n, String s, String parent, String[] interfaces) {
                for (var type : interfaces) if (type.endsWith("/AttackEntityCallback")
                        || type.contains("/ServerLivingEntityEvents$")) combat = true;
            }
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] errors) {
                if (desc.contains("/LivingAttackEvent;") || desc.contains("/LivingIncomingDamageEvent;")
                        || desc.contains("/LivingHurtEvent;") || desc.contains("/LivingDamageEvent")
                        || desc.contains("/LivingDeathEvent;") || desc.contains("/AttackEntityEvent;")) combat = true;
                return new Comparison() {
                    @Override public void visitEnd() {
                        if (valid()) checks.put(name + desc, matched);
                    }
                };
            }
        }
        var listener = new Listener();
        bytes.accept(listener, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return listener.combat ? Map.copyOf(listener.checks) : Map.of();
    }

    /** Accept repeated reads of the same constant, never a stack saved to a local or used for mutation. */
    private static class Comparison extends MethodVisitor {
        boolean hand, identity, ambiguous;
        Reference pending, matched;
        Comparison() { super(Opcodes.ASM9); }
        boolean valid() { return !hand && !ambiguous && matched != null; }
        void complete() {
            if (pending == null || matched != null && !matched.equals(pending)) ambiguous = true;
            matched = pending;
            pending = null;
            identity = hand = false;
        }
        @Override public void visitFieldInsn(int op, String owner, String name, String desc) {
            if (!hand) return;
            if (op == Opcodes.GETSTATIC && (desc.endsWith("/ItemStack;") || desc.endsWith("/class_1799;"))) return;
            if (op != Opcodes.GETSTATIC || pending != null) ambiguous = true;
            else pending = new Reference(owner,name);
        }
        @Override public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
            if ((name.equals("getMainHandItem") || name.equals("m_21205_") || name.equals("method_6047"))
                    && (desc.endsWith("/ItemStack;") || desc.endsWith("/class_1799;"))) {
                if (hand) ambiguous = true;
                hand = true;
            } else if (hand) {
                if (name.equals("getItem") || name.equals("m_41720_") || name.equals("method_7909")) identity = true;
                else if (pending != null && name.equals("get") && desc.startsWith("()")) return;
                else if ((name.equals("is") || name.equals("m_150930_") || name.equals("method_31574"))
                        && desc.endsWith(")Z")) complete();
                else ambiguous = true;
            }
        }
        @Override public void visitVarInsn(int op, int slot) { if (hand) ambiguous = true; }
        @Override public void visitInsn(int op) { if (hand) ambiguous = true; }
        @Override public void visitJumpInsn(int op, org.objectweb.asm.Label end) {
            if (!hand || op == Opcodes.GOTO) return;
            if (identity && (op == Opcodes.IF_ACMPEQ || op == Opcodes.IF_ACMPNE)) complete();
            else ambiguous = true;
        }
    }
}
