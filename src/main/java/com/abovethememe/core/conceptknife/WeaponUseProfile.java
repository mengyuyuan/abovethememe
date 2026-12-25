package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.util.function.Supplier;

/** Optional conventions on installed use/release methods. Never read a class name from a sheet.
 * Unknown methods keep the normal release time and real off hand. */
final class WeaponUseProfile {
    private WeaponUseProfile() {}
    private record Use(int charge, Item pair) {}
    private static final Use NONE = new Use(0, null);
    private static final ClassValue<Use> CACHE = new ClassValue<>() {
        @Override protected Use computeValue(Class<?> type) {
            if (type == Item.class || !Item.class.isAssignableFrom(type)) return NONE;
            var inherited = CACHE.get(type.getSuperclass());
            String path = "/" + type.getName().replace('.', '/') + ".class";
            try (InputStream stream = type.getResourceAsStream(path)) {
                if (stream == null) return inherited;
                Scan scan = new Scan();
                new ClassReader(stream).accept(scan, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return new Use(scan.release ? scan.minimum : inherited.charge,
                        scan.use ? scan.pair(type) : inherited.pair);
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                return inherited;
            }
        }
    };

    static int releaseAt(ItemStack stack, int fallback) {
        return Math.max(fallback, CACHE.get(stack.getItem().getClass()).charge);
    }

    /** One logical weapon in both hands only during the callback. Never manufacture a spare stack. */
    static BorrowedEquipment grip(LivingEntity actor, ItemStack stack) {
        if (stack.isEmpty() || CACHE.get(stack.getItem().getClass()).pair != stack.getItem()) return null;
        return BorrowedEquipment.open(actor, BorrowedEquipment.index(actor,EquipmentSlot.OFFHAND), stack);
    }

    static final class Scan extends ClassVisitor {
        private boolean release, use, off, check, started;
        private String owner, field;
        int minimum;
        Scan() { super(Opcodes.ASM9); }

        @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] errors) {
            if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_BRIDGE)) != 0) return null;
            if ((name.equals("releaseUsing") || name.equals("m_5551_") || name.equals("method_7840"))
                    && desc.contains(";I)")) {
                release = true;
                return new Charge();
            }
            if ((name.equals("use") || name.equals("m_7203_") || name.equals("method_7836"))
                    && (desc.contains("/InteractionHand;") || desc.contains("/class_1268;"))) {
                use = true;
                return new Grip();
            }
            return null;
        }

        // Recognize only "elapsed = duration - remaining; if (elapsed >= n)".
        // Damage constants, cooldowns and unrelated loop bounds are not release times.
        private final class Charge extends MethodVisitor {
            int state, elapsed = -1, value;
            Charge() { super(Opcodes.ASM9); }
            @Override public void visitMethodInsn(int op, String owner, String name, String desc, boolean iface) {
                state = switch (name) {
                    case "getUseDuration", "m_8105_", "m_41779_", "method_7881", "method_7935" -> 1;
                    default -> 0;
                };
            }
            @Override public void visitVarInsn(int op, int slot) {
                if (state == 1 && op == Opcodes.ILOAD && slot == 4) state = 2;
                else if (state == 3 && op == Opcodes.ISTORE) { elapsed = slot; state = 0; }
                else {
                    if (slot == elapsed && op == Opcodes.ISTORE) elapsed = -1;
                    state = op == Opcodes.ILOAD && slot == elapsed ? 4 : 0;
                }
            }
            @Override public void visitInsn(int op) { state = state == 2 && op == Opcodes.ISUB ? 3 : 0; }
            @Override public void visitIntInsn(int op, int n) {
                if ((state == 4 || state == 3) && (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH)) { state = 5; value = n; }
                else state = 0;
            }
            @Override public void visitJumpInsn(int op, org.objectweb.asm.Label label) {
                if (state == 5 && (op == Opcodes.IF_ICMPLT || op == Opcodes.IF_ICMPLE
                        || op == Opcodes.IF_ICMPGE || op == Opcodes.IF_ICMPGT)) {
                    int ticks = value + (op == Opcodes.IF_ICMPLE || op == Opcodes.IF_ICMPGT ? 1 : 0);
                    if (ticks > 0 && ticks < 72000) minimum = Math.max(minimum,ticks);
                }
                state = 0;
            }
        }

        private final class Grip extends MethodVisitor {
            Grip() { super(Opcodes.ASM9); }
            @Override public void visitFieldInsn(int op, String holder, String key, String desc) {
                if (op != Opcodes.GETSTATIC) return;
                if (key.equals("OFF_HAND") || key.equals("field_5810")) off = true;
                if (off && !check && !desc.contains("/InteractionHand;") && !desc.contains("/class_1268;")) {
                    owner = holder;
                    field = key;
                }
            }
            @Override public void visitMethodInsn(int op, String holder, String name, String desc, boolean iface) {
                if (off && field != null && (name.equals("is") || name.equals("m_150930_") || name.equals("method_31574"))
                        && (desc.endsWith("/Item;)Z") || desc.endsWith("/class_1792;)Z"))) check = true;
                if (check && (name.equals("startUsingItem") || name.equals("m_6672_") || name.equals("method_6019"))) started = true;
            }
        }

        private Item pair(Class<?> type) {
            if (!started) return null;
            try {
                var f = Class.forName(owner.replace('/','.'),false,type.getClassLoader()).getField(field);
                if (!Modifier.isStatic(f.getModifiers()) || !Modifier.isFinal(f.getModifiers())) return null;
                Object value = f.get(null);
                if (value instanceof Supplier<?> supplier) value = supplier.get();
                return value instanceof Item item ? item : null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
                return null;
            }
        }
    }
}
