package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.*;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Drive the real holder ledger and borrowed block traits in the isolated test world. */
public final class PhotoFormsGameTest {
    public static void change(ServerPlayer player,int kind) {
        var ledger=GateLedger.get(player.serverLevel().getServer());
        var links=ledger.links;
        var previous=links.host(player.getUUID());
        if (previous!=null) {
            GateTransit.show(player,previous,0);
            links.remove(previous);
        }
        var cap=SeveredCapabilityProvider.get(player).orElseThrow();
        cap.removeBorrowedBlockSpecial("fluid_flow_water");
        cap.removeBorrowedBlockSpecial("fluid_flow_lava");
        cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
        cap.setPigment(-1,0);
        if (kind<0) {
            String name=kind==-1?"water":"lava";
            cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL,ISeveredCapability.PERMANENT_DURATION);
            cap.addBorrowedBlockSpecial("fluid_flow_"+name,"minecraft:"+name);
            if (kind==-1) cap.setPigment(0x20b5a0,500);
        } else if (kind>0) {
            var link=new GateLinks.Link("minecraft:overworld",kind,List.of(player.blockPosition()),player.getUUID());
            links.register(link);
            links.bind(link,player.getUUID());
        }
        ledger.setDirty();
    }
}
