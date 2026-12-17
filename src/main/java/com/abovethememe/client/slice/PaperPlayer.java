package com.abovethememe.client.slice;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Keep a photograph's skin local to its double, never change the global player profile. */
public abstract class PaperPlayer extends RemotePlayer {
    private ResourceLocation print;
    private int flags;

    protected PaperPlayer(ClientLevel level,GameProfile profile) { super(level,profile); }

    public static ResourceLocation surface(AbstractClientPlayer p) { return p.getSkinTextureLocation(); }
    public static boolean slim(AbstractClientPlayer p) { return "slim".equals(p.getModelName()); }
    public void dress(ResourceLocation texture,int mask) {
        print=texture;
        flags=mask;
    }
    @Override public boolean isModelPartShown(PlayerModelPart part) {
        return print==null?super.isModelPartShown(part):(flags & part.getMask())!=0;
    }
    @Override public ResourceLocation getSkinTextureLocation() { return print!=null?print:super.getSkinTextureLocation(); }
    @Override public String getModelName() { return print==null?super.getModelName():(flags&128)!=0?"slim":"default"; }
    @Override public ResourceLocation getCloakTextureLocation() { return print!=null?null:super.getCloakTextureLocation(); }
}
