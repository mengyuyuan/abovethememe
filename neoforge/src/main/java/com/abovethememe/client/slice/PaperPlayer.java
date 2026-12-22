package com.abovethememe.client.slice;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Keep a photograph's skin local to its double, never change the global player profile. */
public abstract class PaperPlayer extends RemotePlayer {
    private ResourceLocation print,cape,wings;
    private int flags;

    protected PaperPlayer(ClientLevel level,GameProfile profile) { super(level,profile); }

    public static ResourceLocation surface(AbstractClientPlayer p) { return p.getSkin().texture(); }
    public static ResourceLocation cloak(AbstractClientPlayer p) { return p.getSkin().capeTexture(); }
    public static ResourceLocation elytra(AbstractClientPlayer p) { return p.getSkin().elytraTexture(); }
    public static boolean slim(AbstractClientPlayer p) { return "slim".equals(p.getSkin().model().id()); }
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
    @Override public PlayerSkin getSkin() {
        return print==null?super.getSkin():new PlayerSkin(print,null,cape,wings,
                (flags&128)!=0?PlayerSkin.Model.SLIM:PlayerSkin.Model.WIDE,false);
    }
}
