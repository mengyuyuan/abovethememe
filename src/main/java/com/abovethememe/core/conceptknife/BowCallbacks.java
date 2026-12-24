package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;

/** Classify inherited callbacks separately from custom bows that construct and charge a single arrow directly. */
public final class BowCallbacks {
    private BowCallbacks() {}

    private enum Path { INHERITED, DIRECT, UNKNOWN }
    private static final String STACK="net/minecraft/world/item/ItemStack";
    private static final String RELEASE="(L"+STACK+";Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V";
    private static final String USE="(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;";

    private static final ClassValue<Path> PATH=new ClassValue<>() {
        @Override protected Path computeValue(Class<?> type) {
            if (!BowItem.class.isAssignableFrom(type)) return Path.UNKNOWN;
            var flow=new Flow();
            for (Class<?> c=type;c!=BowItem.class;c=c.getSuperclass()) {
                String name=Type.getInternalName(c);
                try (var bytes=c.getResourceAsStream("/"+name+".class")) {
                    if (bytes==null) return Path.UNKNOWN;
                    var reader=new ClassReader(bytes);
                    if (!name.equals(reader.getClassName())) return Path.UNKNOWN;
                    reader.accept(flow,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
                } catch (IOException | RuntimeException | LinkageError unavailable) {
                    return Path.UNKNOWN;
                }
            }
            if (flow.customStart) return Path.UNKNOWN;
            if (!flow.customRelease) return Path.INHERITED;
            return flow.order==4 ? Path.DIRECT : Path.UNKNOWN;
        }
    };

    /** No class loading of method parameter types and no test casts while the knife menu is open. */
    private static final class Flow extends ClassVisitor {
        boolean customStart,customRelease;
        int order;
        Flow() { super(Opcodes.ASM9); }

        @Override public MethodVisitor visitMethod(int access,String name,String desc,String signature,String[] exceptions) {
            if (USE.equals(desc) && (name.equals("use") || name.equals("m_7203_"))) customStart=true;
            if (customRelease || !RELEASE.equals(desc) || !(name.equals("releaseUsing") || name.equals("m_5551_"))) return null;
            customRelease=true;
            return new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitMethodInsn(int opcode,String owner,String method,String descriptor,boolean itf) {
                    if (owner.equals("net/minecraft/world/entity/player/Player") && (method.equals("getProjectile") || method.equals("m_6298_")))
                        step(0);
                    else if (owner.equals("net/minecraft/world/item/ArrowItem") && (method.equals("createArrow") || method.equals("m_6394_")))
                        step(1);
                    else if (owner.equals("net/minecraft/world/level/Level") && (method.equals("addFreshEntity") || method.equals("m_7967_")))
                        step(2);
                    else if (owner.equals(STACK) && (method.equals("shrink") || method.equals("m_41774_"))) step(3);
                }
            };
        }
        void step(int required) { order=order==required ? order+1 : -1; }
    }

    static boolean supported(Item item) { return item instanceof BowItem && PATH.get(item.getClass())!=Path.UNKNOWN; }

    private static final ThreadLocal<Draw> ACTIVE=new ThreadLocal<>();
    private static final class Draw {
        final Player player;
        final ItemStack bow;
        final boolean free;
        ItemStack real,view;
        int count;
        boolean emitted;

        Draw(Player player,ItemStack bow) {
            this.player=player;
            this.bow=bow;
            this.free=ArrowRules.free(bow);
        }

        ItemStack source(ItemStack actual) {
            if (view!=null) return view;
            real=actual;
            count=actual.getCount();
            var source=ArrowRules.release(player,bow,actual);
            // Keep charge and the generated projectile separate. Let the original callback decide the debit.
            if (!source.isEmpty() && ArrowRules.generateOnly(bow)) view=new ItemStack(Items.ARROW,source.getCount());
            else view=free ? source.copy() : source;
            return view;
        }

        void finish() {
            if (!emitted || free || real==null || real==view || real.isEmpty() || player.level().isClientSide) return;
            int debit=count-view.getCount();
            if (debit>0 && real.getCount()==count) {
                real.shrink(debit);
                if (real.isEmpty()) player.getInventory().removeItem(real);
            }
        }
    }

    /** Only enter this scope for an edited bow that uses the direct release path. */
    public static void release(Player player,ItemStack bow,Runnable callback) {
        if (!ArrowRules.modified(bow) || PATH.get(bow.getItem().getClass())!=Path.DIRECT) {
            callback.run();
            return;
        }
        if (ArrowRules.disconnected(bow)) return;
        var outer=ACTIVE.get();
        var draw=new Draw(player,bow);
        ACTIVE.set(draw);
        try { callback.run(); }
        finally {
            if (outer==null) ACTIVE.remove();
            else ACTIVE.set(outer);
            draw.finish();
        }
    }

    public static ItemStack ammo(Player player,ItemStack bow,ItemStack real) {
        var draw=ACTIVE.get();
        var source=ArrowRules.fallback(player,bow,real);
        return draw!=null && draw.player==player && draw.bow==bow ? draw.source(source) : source;
    }

    static void shot(Entity entity) {
        var draw=ACTIVE.get();
        if (draw==null || draw.view==null || !(entity instanceof AbstractArrow arrow) || arrow.getOwner()!=draw.player) return;
        draw.emitted=true;
        if (draw.free) arrow.pickup=AbstractArrow.Pickup.CREATIVE_ONLY;
    }
}
