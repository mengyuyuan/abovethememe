package com.abovethememe.photo;

import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import java.util.function.Consumer;

public final class FilmItem extends Item {
    public FilmItem() { super(new Properties()); }

    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return FilmItemRenderer.instance();
            }
        });
    }
}
