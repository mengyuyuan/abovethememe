package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoShelf;
import com.abovethememe.registry.ModCreativeTabs;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(CreativeModeInventoryScreen.class)
abstract class PhotoAlbumMixin extends Screen implements PhotoShelf {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private EditBox searchBox;
    @Shadow private float scrollOffs;
    @Unique private Button above$folder;
    @Unique private Button above$prints;

    protected PhotoAlbumMixin(Component title) { super(title); }

    @Override public boolean above$albumOpen() {
        return selectedTab==ModCreativeTabs.PHOTOS.get();
    }

    @Override public void above$refreshPhotos() {
        if (!above$albumOpen() || searchBox==null) return;
        var screen=(CreativeModeInventoryScreen)(Object)this;
        PhotoShelf.populate(screen,searchBox.getValue());
        searchBox.setSuggestion(searchBox.getValue().isEmpty()?"片名或拍摄者":null);
        scrollOffs=0;
    }

    @Inject(method="init",at=@At("TAIL"))
    private void above$createFolderButton(CallbackInfo ci) {
        var screen=(CreativeModeInventoryScreen)(Object)this;
        int y=Math.min(height-19,screen.getGuiTop()+screen.getYSize()+32);
        above$prints=addRenderableWidget(Button.builder(Component.literal("我的底片"),b->PhotoShelf.album())
                .bounds(width/2-93,y,91,17).build());
        above$folder=addRenderableWidget(Button.builder(Component.literal("照片文件夹"),b->PhotoShelf.folder())
                .bounds(width/2+2,y,91,17).build());
        above$folder.visible=above$albumOpen();
        above$prints.visible=above$folder.visible;
    }

    @Inject(method="selectTab",at=@At("TAIL"))
    private void above$changedTab(CreativeModeTab tab,CallbackInfo ci) {
        if (above$folder!=null) {
            if (above$folder.visible && !above$albumOpen()) searchBox.setSuggestion(null);
            above$folder.visible=above$albumOpen();
            above$prints.visible=above$folder.visible;
        }
    }

    // This tab changes with the connected server, independently of the vanilla item index.
    @Inject(method="refreshSearchResults",at=@At("HEAD"),cancellable=true)
    private void above$searchAlbum(CallbackInfo ci) {
        if (above$albumOpen()) {
            above$refreshPhotos();
            ci.cancel();
        }
    }

    @Inject(method="getTooltipFromContainerItem",at=@At("HEAD"),cancellable=true)
    private void above$printCaption(ItemStack stack,CallbackInfoReturnable<List<Component>> ci) {
        if (above$albumOpen() && PhotoShelf.hasCaption(stack)) ci.setReturnValue(List.of());
    }
}
