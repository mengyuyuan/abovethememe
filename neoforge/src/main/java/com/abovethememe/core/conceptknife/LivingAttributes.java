package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/** Living attribute keys encode the modifier operation separately from the registry id. */
public final class LivingAttributes {
    private LivingAttributes() {}

    @Nullable
    private static ResourceLocation attributeId(@Nullable String raw) {
        if (raw == null || raw.startsWith("core:") || "block:light".equals(raw)) return null;
        var id = ResourceLocation.tryParse(raw);
        return id == null || id.getPath().isEmpty() ? null : id;
    }

    @Nullable
    public static String storageKey(String attrId, int operation) {
        var id = attributeId(attrId);
        if (id == null) return null;
        return switch (operation) {
            case 0 -> id.toString();
            case 1 -> "op1|" + id;
            case 2 -> "op2|" + id;
            default -> null;
        };
    }

    private record Grant(ResourceLocation id, int operation, double amount) {
        String label() {
            var attribute = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id);
            return attribute == null ? id.toString() : Component.translatable(attribute.getDescriptionId()).getString();
        }

        String description() {
            if (operation == 0) return String.format(Locale.ROOT, "固定加成 %+.3f", amount);
            return (operation == 1 ? "基础倍率 " : "总倍率 ") + String.format(Locale.ROOT, "%+.2f%%", amount * 100);
        }
    }

    @Nullable
    private static Grant decode(String key, Double amount) {
        if (key == null || amount == null || !Double.isFinite(amount)) return null;
        int operation = key.startsWith("op1|") ? 1 : key.startsWith("op2|") ? 2 : 0;
        var id = attributeId(operation == 0 ? key : key.substring(4));
        return id == null ? null : new Grant(id, operation, amount);
    }

    /** Some equipment attributes are read only from the tool's components, never from a living entity. */
    static ItemStack tool(LivingEntity owner, ItemStack stack) {
        var cap = SeveredCapabilityProvider.get(owner).orElse(null);
        if (cap == null || cap.getBorrowedCustomAttributes().isEmpty()) return stack;
        ItemStack view = stack;
        for (var entry : cap.getBorrowedCustomAttributes().entrySet()) {
            var grant = decode(entry.getKey(), entry.getValue());
            if (grant == null || "minecraft".equals(grant.id().getNamespace())) continue;
            var uuid = java.util.UUID.nameUUIDFromBytes(("tool:" + entry.getKey()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            var attribute = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(grant.id());
            if (attribute == null || owner.getAttribute(Port.attribute(attribute)) != null) continue;
            if (view == stack) view = stack.isEmpty() ? new ItemStack(net.minecraft.world.item.Items.PAPER) : stack.copy();
            var values = view.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            var modifier = Port.modifier(uuid, "Borrowed tool bonus", grant.amount(),
                    AttributeModifier.Operation.BY_ID.apply(grant.operation()));
            view.set(DataComponents.ATTRIBUTE_MODIFIERS,
                    values.withModifierAdded(Port.attribute(attribute), modifier, EquipmentSlotGroup.MAINHAND));
        }
        return view;
    }

    public static void appendEntries(ISeveredCapability cap, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        cap.getBorrowedCustomAttributes().forEach((key, amount) -> {
            Grant grant = decode(key, amount);
            if (grant == null) return;
            String description = grant.description();
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_SELF_BORROWED, 0, "attr:" + key,
                    "[永久属性] " + grant.label() + " · " + description,
                    grant.id() + " · " + description + "（切下保留计算方式）", false));
        });
    }

    static ItemStack take(ISeveredCapability cap, String key, String sourceName) {
        Grant grant = decode(key, cap.getBorrowedCustomAttributes().get(key));
        if (grant == null) return ItemStack.EMPTY;
        // The original equipment slot is not stored on living entities. Return a generic
        // attribute sheet carrying its operation, including when the mod is temporarily absent.
        var paper = JsonTraitPaperItem.createModAttributePaper(
                grant.id().toString(), grant.amount(), grant.label(), sourceName);
        if (grant.operation() != 0) StackData.getOrCreateTag(paper).putInt(JsonTraitPaperItem.TAG_ITEM_OP, grant.operation());
        cap.removeBorrowedCustomAttribute(key);
        return paper;
    }
}
