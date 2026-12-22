package com.abovethememe.client.slice;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Keep a photograph's skin local to its double, never change the global player profile. */
public abstract class PaperPlayer extends RemotePlayer {
    private ResourceLocation print,cape,wings;
    private int flags;

    protected PaperPlayer(ClientLevel level,GameProfile profile) { super(level,profile); }

    public static ResourceLocation surface(AbstractClientPlayer p) { return p.getSkinTextureLocation(); }
    public static ResourceLocation cloak(AbstractClientPlayer p) { return p.getCloakTextureLocation(); }
    public static ResourceLocation elytra(AbstractClientPlayer p) { return p.getElytraTextureLocation(); }
    public static boolean slim(AbstractClientPlayer p) { return "slim".equals(p.getModelName()); }
    public void dress(ResourceLocation texture,int mask) {
        dress(texture,mask,null,null);
    }
    public void dress(ResourceLocation texture,int mask,ResourceLocation cloak,ResourceLocation elytra) {
        cape=cloak;wings=elytra;
        print=texture;
        flags=mask;
    }
    @Override public boolean isModelPartShown(PlayerModelPart part) {
        return print==null?super.isModelPartShown(part):(flags & part.getMask())!=0;
    }
    @Override public ResourceLocation getSkinTextureLocation() { return print!=null?print:super.getSkinTextureLocation(); }
    @Override public String getModelName() { return print==null?super.getModelName():(flags&128)!=0?"slim":"default"; }
    @Override public ResourceLocation getCloakTextureLocation() { return print!=null?cape:super.getCloakTextureLocation(); }
    @Override public boolean isCapeLoaded() { return print!=null?cape!=null:super.isCapeLoaded(); }
    @Override public ResourceLocation getElytraTextureLocation() { return print!=null?wings:super.getElytraTextureLocation(); }
    @Override public boolean isElytraLoaded() { return print!=null?wings!=null:super.isElytraLoaded(); }
}
