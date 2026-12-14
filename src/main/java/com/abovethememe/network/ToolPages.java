package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import java.util.List;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Keep the original table and all field sizes. Only the focused tool can
 * have continuation pages, with no new action id or clickable list entry. */
final class ToolPages {
    private static final int PAGE=256, MAX_EXTRA=32;
    private ToolPages() {}

    private static boolean tool(TraitEntry row) {
        return row.kind()==KIND_ITEM_SPECIAL && row.keyId()!=null
                && (row.keyId().startsWith("item_power:") || row.keyId().startsWith("observe_use:"));
    }

    static void write(FriendlyByteBuf buf,List<TraitEntry> entries,int count) {
        for (int i=0;i<count;i++) {
            var row=entries.get(i);
            if (!tool(row)) continue;
            if (row.detail()==null || row.detail().length()<=PAGE) break;
            String text=PacketWireUtil.clampUtf(row.detail(),8192);
            int start=PacketWireUtil.clampUtf(text,PAGE).length();
            buf.writeVarInt(i+1);
            while (start<text.length()) {
                int end=Math.min(start+PAGE,text.length());
                if (Character.isHighSurrogate(text.charAt(end-1))) end--;
                buf.writeUtf(text.substring(start,end),PAGE);
                start=end;
            }
            buf.writeUtf("",PAGE);
            return;
        }
        buf.writeVarInt(0);
    }

    static void read(FriendlyByteBuf buf,List<TraitEntry> entries) {
        int index=buf.readVarInt()-1;
        if (index==-1) return;
        if (index<0 || index>=entries.size() || !tool(entries.get(index)))
            throw new IllegalArgumentException("Invalid tool page index");
        var row=entries.get(index);
        var text=new StringBuilder(row.detail());
        for (int i=0;i<=MAX_EXTRA;i++) {
            String next=buf.readUtf(PAGE);
            if (next.isEmpty()) {
                entries.set(index,new TraitEntry(row.kind(),row.traitBit(),row.keyId(),row.title(),
                        text.toString(),row.severed(),row.sourceItem()));
                return;
            }
            if (text.length()+next.length()>8192) break;
            text.append(next);
        }
        throw new IllegalArgumentException("Invalid tool page count");
    }
}
