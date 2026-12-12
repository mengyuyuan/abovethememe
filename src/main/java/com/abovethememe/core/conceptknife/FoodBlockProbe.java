package com.abovethememe.core.conceptknife;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Identifies blocks with no serving property from the bytecode of the interaction.
 * A nutrition call in a random tick or an unrelated callback does not qualify. */
final class FoodBlockProbe {
    private FoodBlockProbe() {}

    private static final String USE = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;"
            + "Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;";
    private static final ResourceLocation ENDLESS = new ResourceLocation("avaritia", "endless_cake");
    private enum Result { FEEDS, OTHER, UNAVAILABLE }

    private static final ClassValue<Result> CACHE = new ClassValue<>() {
        @Override protected Result computeValue(Class<?> type) {
            if (type == Block.class || !Block.class.isAssignableFrom(type)) return Result.OTHER;
            String name = Type.getInternalName(type);
            try (InputStream in = type.getResourceAsStream("/" + name + ".class")) {
                if (in == null) return Result.UNAVAILABLE;
                ClassReader reader = new ClassReader(in);
                if (!reader.getClassName().equals(name)) return Result.UNAVAILABLE;
                Scan scan = new Scan(name);
                reader.accept(scan, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (scan.entry == null) return get(type.getSuperclass());
                return scan.reachesFood() ? Result.FEEDS : Result.OTHER;
            } catch (Exception | LinkageError unavailable) {
                return Result.UNAVAILABLE;
            }
        }
    };

    static boolean feedsOnUse(Block block) {
        Result result = CACHE.get(block.getClass());
        return result == Result.FEEDS || (result == Result.UNAVAILABLE && ENDLESS.equals(ForgeRegistries.BLOCKS.getKey(block)));
    }

    private static final class Scan extends ClassVisitor {
        final String owner;
        final Map<String, List<String>> calls = new HashMap<>();
        final Set<String> meals = new HashSet<>();
        String entry;

        Scan(String owner) {
            super(Opcodes.ASM9);
            this.owner = owner;
        }

        @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
            if (name.startsWith("<")) return null;
            String here = name + desc;
            if (desc.equals(USE) && (name.equals("use") || name.equals("m_6227_"))) entry = here;
            return new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitMethodInsn(int opcode, String target, String method, String descriptor, boolean itf) {
                    if (target.equals(owner)) {
                        calls.computeIfAbsent(here, ignored -> new ArrayList<>()).add(method + descriptor);
                    } else if (target.equals("net/minecraft/world/food/FoodData")
                            && (method.equals("eat") || method.equals("m_38707_") || method.equals("m_38712_"))
                            && (descriptor.equals("(IF)V") || descriptor.startsWith(
                                    "(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;"))) {
                        meals.add(here);
                    }
                }
            };
        }

        boolean reachesFood() {
            if (meals.isEmpty()) return false;
            var visited = new HashSet<String>();
            var pending = new ArrayDeque<String>();
            pending.add(entry);
            while (!pending.isEmpty() && visited.size() < 64) {
                String method = pending.removeFirst();
                if (!visited.add(method)) continue;
                if (meals.contains(method)) return true;
                pending.addAll(calls.getOrDefault(method, List.of()));
            }
            return false;
        }
    }
}
