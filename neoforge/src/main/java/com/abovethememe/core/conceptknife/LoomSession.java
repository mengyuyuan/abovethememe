package com.abovethememe.core.conceptknife;

import com.abovethememe.network.LoomPatternsPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Extra pattern choices live only as long as the menu. The server is
 * authoritative, including for a click before the next menu broadcast. */
public final class LoomSession {
    public interface Access { LoomSession abovethememe$loom(); }
    public static final int MAX=1024;
    private final Player owner;
    private final LoomMenu menu;
    private List<Holder<BannerPattern>> shared=List.of();
    private List<Holder<BannerPattern>> sent=List.of();
    private boolean updating;

    public LoomSession(Player owner,LoomMenu menu) {
        this.owner=owner;
        this.menu=menu;
    }

    public static LoomSession of(LoomMenu menu) { return ((Access)menu).abovethememe$loom(); }

    public boolean extended() {
        return !shared.isEmpty() || LoomPattern.has(menu.getPatternSlot().getItem());
    }

    public boolean shared(Holder<BannerPattern> pattern) {
        return menu.getPatternSlot().getItem().isEmpty() && shared.contains(pattern);
    }

    public static ResourceLocation id(Holder<BannerPattern> pattern) {
        return com.abovethememe.port.Port.registries().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getKey(pattern.value());
    }

    public List<Holder<BannerPattern>> options(List<Holder<BannerPattern>> basic) {
        if (!owner.level().isClientSide) shared=LoomPattern.shared(owner);
        if (shared.isEmpty()) return basic;
        var choices=new LinkedHashSet<>(basic);
        choices.addAll(shared);
        return List.copyOf(choices);
    }

    public void receive(List<ResourceLocation> ids) {
        if (!owner.level().isClientSide) return;
        var patterns=new ArrayList<Holder<BannerPattern>>();
        for (var id:ids) com.abovethememe.port.Port.registries().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getHolder(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BANNER_PATTERN,id))
                .ifPresent(patterns::add);
        if (!shared.equals(patterns)) {
            shared=List.copyOf(patterns);
            if (menu.getPatternSlot().getItem().isEmpty()) menu.getPatternSlot().setChanged();
        }
    }

    public boolean refresh() {
        if (updating || !(owner instanceof ServerPlayer player)) return false;
        updating=true;
        try {
            boolean empty=menu.getPatternSlot().getItem().isEmpty();
            var current=empty && menu.getBannerSlot().hasItem() && menu.getDyeSlot().hasItem()
                    ? LoomPattern.shared(player) : List.<Holder<BannerPattern>>of();
            boolean changed=!shared.equals(current);
            shared=current;
            if (player.containerMenu==menu && !sent.equals(current)) {
                ModNetwork.sendToPlayer(player,new LoomPatternsPacket(menu.containerId,
                        current.stream().map(LoomSession::id).toList()));
                sent=current;
            }
            if (changed && empty) menu.getPatternSlot().setChanged();
            return changed;
        } finally { updating=false; }
    }

    public static boolean full(ItemStack banner) {
        var data=com.abovethememe.port.StackData.blockEntityData(banner);
        return data!=null && data.getList("Patterns",net.minecraft.nbt.Tag.TAG_COMPOUND).size()>=6;
    }

    public void select(ServerPlayer player,ResourceLocation requested) {
        if (player!=owner || player.containerMenu!=menu || !menu.stillValid(player) || player.isSpectator()) return;
        refresh();
        var choices=menu.getSelectablePatterns();
        if (!full(menu.getBannerSlot().getItem())) for (int i=0;i<choices.size();i++) {
            if (requested.equals(id(choices.get(i))) && menu.clickMenuButton(player,i)) {
                menu.broadcastChanges();
                return;
            }
        }
        menu.broadcastFullState();
    }
}
