package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.lang.invoke.MethodType;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Map;

/** Effective item hooks on the running Forge version, shared by the inspector and dispatchers. */
public final class ItemCallbacks {
    private ItemCallbacks() {}

    private enum Hook {
        USE("右键", "use", "m_7203_", InteractionResultHolder.class, Level.class, Player.class, InteractionHand.class),
        USE_ON("方块交互", "useOn", "m_6225_", InteractionResult.class, UseOnContext.class),
        FIRST("方块交互", "onItemUseFirst", null, InteractionResult.class, ItemStack.class, UseOnContext.class),
        INTERACT("生物交互", "interactLivingEntity", "m_6880_", InteractionResult.class, ItemStack.class, Player.class,
                LivingEntity.class, InteractionHand.class),
        RELEASE("蓄力", "releaseUsing", "m_5551_", void.class, ItemStack.class, Level.class, LivingEntity.class, int.class),
        USE_TICK("蓄力", "onUseTick", "m_5929_", void.class, Level.class, LivingEntity.class, ItemStack.class, int.class),
        FINISH("完成使用", "finishUsingItem", "m_5922_", ItemStack.class, ItemStack.class, Level.class, LivingEntity.class),
        LEFT_CLICK("左键", "onLeftClickEntity", null, boolean.class, ItemStack.class, Player.class, Entity.class),
        HIT("命中", "hurtEnemy", "m_7579_", boolean.class, ItemStack.class, LivingEntity.class, LivingEntity.class),
        POST_HIT("命中", "postHurtEnemy", null, void.class, ItemStack.class, LivingEntity.class, LivingEntity.class),
        SWING("挥动", "onEntitySwing", null, boolean.class, ItemStack.class, LivingEntity.class),
        INVENTORY("背包被动", "inventoryTick", "m_6883_", void.class, ItemStack.class, Level.class, Entity.class,
                int.class, boolean.class),
        FORGE_INVENTORY("背包被动", "onInventoryTick", null, void.class, ItemStack.class, Level.class, Player.class,
                int.class, int.class),
        ARMOR("穿戴被动", "onArmorTick", null, void.class, ItemStack.class, Level.class, Player.class),
        SNOW("踏行细雪", "canWalkOnPowderedSnow", null, boolean.class, ItemStack.class, LivingEntity.class),
        PIGLINS("猪灵中立", "makesPiglinsNeutral", null, boolean.class, ItemStack.class, LivingEntity.class),
        ENDER_MASK("末影人面具", "isEnderMask", null, boolean.class, ItemStack.class, Player.class, EnderMan.class),
        START_BREAK("工具挖掘", "canAttackBlock", null, boolean.class, net.minecraft.world.level.block.state.BlockState.class, Level.class, BlockPos.class, Player.class),
        MINE("工具挖掘", "mineBlock", "m_6813_", boolean.class, ItemStack.class, Level.class, BlockState.class,
                BlockPos.class, LivingEntity.class),
        SPEED("工具挖掘", "getDestroySpeed", "m_8102_", float.class, ItemStack.class, BlockState.class),
        CORRECT("工具采集", "isCorrectToolForDrops", "m_8096_", boolean.class, BlockState.class),
        FORGE_CORRECT("工具采集", "isCorrectToolForDrops", null, boolean.class, ItemStack.class, BlockState.class),
        ACTION("工具动作", "canPerformAction", null, boolean.class, ItemStack.class, ItemAbility.class),
        CAN_FLY("鞘翅飞行", "canElytraFly", null, boolean.class, ItemStack.class, LivingEntity.class),
        FLY("鞘翅飞行", "elytraFlightTick", null, boolean.class, ItemStack.class, LivingEntity.class, int.class);

        final String label, official, srg, descriptor;

        Hook(String label, String official, String srg, Class<?> result, Class<?>... parameters) {
            this.label = label;
            this.official = official;
            this.srg = srg;
            this.descriptor = MethodType.methodType(result,parameters).toMethodDescriptorString();
        }
    }

    private static final Map<String,Hook> SIGNATURES = new HashMap<>();
    static {
        // The hand-aware overload can be the only swing callback on 1.21.
        SIGNATURES.put("onEntitySwing"+MethodType.methodType(boolean.class,ItemStack.class,LivingEntity.class,
                InteractionHand.class).toMethodDescriptorString(),Hook.SWING);
        for (Hook hook : Hook.values()) {
            SIGNATURES.put(hook.official + hook.descriptor, hook);
            if (hook.srg != null) SIGNATURES.put(hook.srg + hook.descriptor, hook);
        }
    }

    // Class.getMethod can resolve unrelated client-only method types (e.g. ModelState)
    // on dedicated servers. Inspect only public JVM descriptors, never invoking the item.
    private static void collectDeclared(Class<?> type, EnumSet<Hook> hooks) {
        String name = Type.getInternalName(type);
        try (var bytes = type.getResourceAsStream("/" + name + ".class")) {
            if (bytes == null) return;
            var reader = new ClassReader(bytes);
            if (!name.equals(reader.getClassName())) return;
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String method, String desc,
                                                            String signature, String[] exceptions) {
                    if ((access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) != Opcodes.ACC_PUBLIC)
                        return null;
                    Hook hook = SIGNATURES.get(method + desc);
                    if (hook != null) hooks.add(hook);
                    return null;
                }
            },ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (IOException | RuntimeException | LinkageError unavailable) {
            // A class loader may omit an individual resource. Keep verified parent hooks.
        }
    }

    private record Profile(EnumSet<Hook> hooks, String label, boolean defaultArmorUse) {}
    private static final Profile NONE = new Profile(EnumSet.noneOf(Hook.class), "",false);
    private static final ClassValue<Profile> PROFILES = new ClassValue<>() {
        @Override protected Profile computeValue(Class<?> type) {
            if (type == BlockItem.class || type.isAssignableFrom(Item.class)) return NONE;
            var hooks = EnumSet.noneOf(Hook.class);
            collectDeclared(type,hooks);
            var inherited = type.getSuperclass() != null ? get(type.getSuperclass()) : NONE;
            boolean swap = hooks.contains(Hook.USE) ? type == ArmorItem.class : inherited.defaultArmorUse;
            hooks.addAll(inherited.hooks);
            for (var parent : type.getInterfaces()) hooks.addAll(get(parent).hooks);
            if (hooks.isEmpty()) return NONE;
            var labels = new LinkedHashSet<String>();
            for (var hook : hooks) labels.add(hook.label);
            return new Profile(hooks, String.join("·", labels),swap);
        }
    };

    private static Profile profile(Item item) { return item == null ? NONE : PROFILES.get(item.getClass()); }
    public static String describe(Item item) {
        String label=profile(item).label;
        if (item==null || !item.components().has(net.minecraft.core.component.DataComponents.TOOL)) return label;
        return label.isEmpty() ? "工具组件" : label+"·工具组件";
    }
    public static java.util.Set<String> customHookNames(Item item) {
        return item==null ? java.util.Set.of() : CUSTOM.get(item.getClass());
    }
    private static final ClassValue<java.util.Set<String>> CUSTOM = new ClassValue<>() {
        @Override protected java.util.Set<String> computeValue(Class<?> type) {
            return customHooks(type);
        }
    };
    private static java.util.Set<String> customHooks(Class<?> implementation) {
        var custom = EnumSet.noneOf(Hook.class);
        var queue = new java.util.ArrayDeque<Class<?>>();
        var visited = new java.util.HashSet<Class<?>>();
        queue.add(implementation);
        while (!queue.isEmpty()) {
            Class<?> type = queue.removeFirst();
            String name = type.getName();
            if (!visited.add(type) || name.startsWith("net.minecraft.") || name.startsWith("net.neoforged.neoforge.")
                    || name.startsWith("java.")) continue;
            collectDeclared(type,custom);
            if (type.getSuperclass()!=null) queue.add(type.getSuperclass());
            java.util.Collections.addAll(queue,type.getInterfaces());
        }
        return custom.stream().map(Hook::name).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
    public static java.util.Set<String> hookNames(Item item) {
        return profile(item).hooks.stream().map(Hook::name).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
    public static String describeClass(Class<? extends Item> type) { return PROFILES.get(type).label; }

    static boolean useTick(Item item) { return profile(item).hooks.contains(Hook.USE_TICK); }
    public static boolean use(Item item) {
        return profile(item).hooks.contains(Hook.USE) || ObservedItemUse.confirmed(item,ObservedItemUse.Trigger.USE);
    }
    /** ArmorItem.use only swaps the real equipment slot. A subclass override owns its own use. */
    public static boolean defaultArmorUse(Item item) {
        return profile(item).defaultArmorUse || flight(item) && item instanceof net.minecraft.world.item.Equipable;
    }
    public static boolean flight(Item item) { return profile(item).hooks.contains(Hook.CAN_FLY); }
    public static boolean useOn(Item item) {
        var hooks = profile(item).hooks;
        return hooks.contains(Hook.USE_ON) || hooks.contains(Hook.FIRST)
                || ObservedItemUse.confirmed(item,ObservedItemUse.Trigger.BLOCK)
                || ObservedItemUse.confirmed(item,ObservedItemUse.Trigger.FIRST);
    }
    public static boolean firstUse(Item item) {
        return profile(item).hooks.contains(Hook.FIRST) || ObservedItemUse.confirmed(item,ObservedItemUse.Trigger.FIRST);
    }
    public static boolean interact(Item item) {
        return profile(item).hooks.contains(Hook.INTERACT) || ObservedItemUse.confirmed(item,ObservedItemUse.Trigger.ENTITY);
    }
    public static boolean leftClick(Item item) { return profile(item).hooks.contains(Hook.LEFT_CLICK); }
    public static boolean hit(Item item) {
        var hooks=profile(item).hooks;
        return hooks.contains(Hook.HIT) || hooks.contains(Hook.POST_HIT);
    }
    public static boolean swing(Item item) { return profile(item).hooks.contains(Hook.SWING); }
    public static boolean vanillaInventory(Item item) { return profile(item).hooks.contains(Hook.INVENTORY); }
    public static boolean forgeInventory(Item item) { return profile(item).hooks.contains(Hook.FORGE_INVENTORY); }
    public static boolean inventory(Item item) {
        var hooks = profile(item).hooks;
        return hooks.contains(Hook.INVENTORY) || hooks.contains(Hook.FORGE_INVENTORY);
    }
    public static boolean armor(Item item) { return profile(item).hooks.contains(Hook.ARMOR); }
    public static boolean snow(Item item) { return profile(item).hooks.contains(Hook.SNOW); }
    public static boolean piglins(Item item) { return profile(item).hooks.contains(Hook.PIGLINS); }
    public static boolean enderMask(Item item) { return profile(item).hooks.contains(Hook.ENDER_MASK); }
    public static boolean startBreak(Item item) { return profile(item).hooks.contains(Hook.START_BREAK); }
    public static boolean mine(Item item) { return profile(item).hooks.contains(Hook.MINE); }
    static int ratingMask(ItemStack stack) {
        var hooks=profile(stack.getItem()).hooks;
        int mask=hooks.contains(Hook.SPEED) ? 1 : 0;
        if (hooks.contains(Hook.CORRECT) || hooks.contains(Hook.FORGE_CORRECT)) mask|=2;
        var tool=stack.get(net.minecraft.core.component.DataComponents.TOOL);
        if (tool!=null) {
            if (tool.defaultMiningSpeed()!=1 || tool.rules().stream().anyMatch(r->r.speed().isPresent())) mask|=1;
            if (tool.rules().stream().anyMatch(r->r.correctForDrops().orElse(false))) mask|=2;
        }
        return mask;
    }
    static boolean hasMiningRatings(Item item) {
        var hooks = profile(item).hooks;
        return hooks.contains(Hook.SPEED) || hooks.contains(Hook.CORRECT) || hooks.contains(Hook.FORGE_CORRECT)
                || item!=null && item.components().has(net.minecraft.core.component.DataComponents.TOOL);
    }
    public static boolean tool(Item item) {
        return startBreak(item) || mine(item) || hasMiningRatings(item);
    }
    public static boolean mining(Item item) {
        return tool(item) || profile(item).hooks.contains(Hook.ACTION);
    }
}
