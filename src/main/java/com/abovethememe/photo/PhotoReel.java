package com.abovethememe.photo;

import com.abovethememe.core.conceptknife.ConceptRules;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/** Rebase a strip entirely in file coordinates. No player, ticking entity or loaded chunk is moved. */
final class PhotoReel {
    static boolean gap(Photo f,int t) {
        return contiguousFrom(f,t)>t;
    }

    // A pose is normally held for up to four ticks. Never hold a pose across a cut.
    static int contiguousFrom(Photo f,int t) {
        int first=t-4;
        for (Tag tag:f.data.getList("Cuts",10)) {
            var row=(CompoundTag)tag;
            if (t<row.getInt("In")) continue;
            int end=row.getInt("Out");
            if (end>=t) return t+1;
            first=Math.max(first,end+1);
        }
        return first;
    }
    private static boolean free(Photo f,int from,int to) {
        return from<to && from>=-f.before() && to<=f.end && intact(f.data,from,to);
    }
    static boolean intact(CompoundTag data,int from,int to) {
        for (Tag t:data.getList("Cuts",10)) {
            var r=(CompoundTag)t;
            if (r.getInt("Out")>=from && r.getInt("In")<=to) return false;
        }
        return true;
    }

    static ItemStack cut(Photo f,int start,int stop) {
        int from=Math.min(start,stop),to=Math.max(start,stop);
        if (f.flat() || !free(f,from,to)) return ItemStack.EMPTY;
        Photos m=Photos.current;
        CompoundTag tag=new CompoundTag();
        for (String k:List.of("Center","EyeX","EyeY","EyeZ","Yaw","Pitch","Tangent","Aspect","Date","Day",
                "DayTime","PrintDay","PrintRain","Background","World","Author","Photographer","Cover","Print","Skyline",FilmArt.KEY))
            if (f.data.contains(k)) tag.put(k,f.data.get(k).copy());
        tag.putString("Title","剪下的 "+((to-from)/20.0)+" 秒 · "+f.data.getString("Author"));
        tag.putInt("Before",0);
        tag.putInt("End",to-from);
        tag.putInt("After",to-from);
        // Take only the source recording. No current visitors, bindings or live inventories go into the strip.
        var columns=new ListTag();
        for (var e:f.terrain.entrySet()) {
            var c=e.getValue();
            var col=new CompoundTag();
            col.putInt("X",c.getInt("X")); col.putInt("Z",c.getInt("Z"));
            if (c.contains("SourceColumn")) {
                col.putString("World",c.getString("World"));
                col.putLong("SourceColumn",c.getLong("SourceColumn"));
            }
            var base=c.getCompound("Base").copy();
            rebase(f,e.getKey(),base,c.getInt("BaseTime"),from);
            col.put("Base",base);
            if (c.contains("Outline")) col.put("Outline",c.get("Outline").copy());
            for (String key:List.of(PhotoWeather.GRID,PhotoWeather.LANE))
                if (c.contains(key)) col.putInt(key,c.getInt(key));
            columns.add(col);
        }
        tag.put("Chunks",columns);
        if (f.data.contains("Rim")) tag.put("Rim",f.data.get("Rim").copy());
        if (from<=0 && to>=0) {
            var animals=f.list("Creatures").copy();
            for (var raw:animals) ((CompoundTag)raw).putBoolean("Captured",false);
            tag.put("Creatures",animals);
        }
        Photo reel=m.album.create(tag);
        reel.lastUse=m.now();
        var library=f.data.getCompound(AvatarData.KEY);
        AnimalHistory.cut(f,reel,from,to);
        f.motion.cut(reel.motion,from,to);
        f.film.skins.cut(reel.film.skins,from,to);
        f.dust.cut(reel.dust,from,to);
        reel.motion.pruneForms(reel.film.art());
        PhotoCues.cut(f,reel,from,to);
        f.props.cut(reel.props,from,to);
        f.weather.cut(reel,from,to);
        PhotoMotion.edge(f,from,reel,0,library);
        f.frames.subMap(from,true,to,true).forEach((tick,rows)->rows.forEach(row->
                reel.append(true,tick-from,row,0,library)));
        PhotoMotion.edge(f,to,reel,to-from,library);
        f.changes.subMap(from,false,to,true).forEach((tick,rows)->rows.forEach(row->reel.append(false,tick-from,row)));
        var cut=new CompoundTag();
        cut.putInt("In",from); cut.putInt("Out",to);
        f.list("Cuts").add(cut);
        f.gait.changed(from);
        f.dirty=true;
        m.album.save(reel);
        m.album.save(f);
        for (ServerPlayer p:m.server.getPlayerList().getPlayers()) {
            PhotoActions.card(p,reel);
            PhotoActions.card(p,f);
        }
        return paper("strip",reel);
    }

    static ItemStack paper(String key,Photo f) {
        var paper=ConceptRules.paper("photo:"+key,(key.equals("strip")?"经历 · ":"留人 · ")+f.data.getString("Title"),
                "贴给物品、方块或展示框，右键查看或走进这段经历。");
        PhotoPort.edit(paper).putUUID("OobWindowId",f.id);
        return paper;
    }

    // Materialise the exact state at the left cut, without shipping events before or after the chosen span.
    private static void rebase(Photo f,long key,CompoundTag base,int at,int to) {
        if (at==to) return;
        boolean forward=to>at;
        var changes=f.changes.subMap(Math.min(at,to),false,Math.max(at,to),true);
        var palette=base.getList("Palette",10);
        int[] cells=null;
        for (var rows:(forward?changes:changes.descendingMap()).values()) {
            for (int i=0;i<rows.size();i++) {
                var change=rows.get(forward?i:rows.size()-i-1);
                var pos=BlockPos.of(change.getLong("Pos"));
                if (ChunkPos.asLong(pos)!=key || pos.getY()<Scene.LOW || pos.getY()>=Scene.HIGH) continue;
                int x=pos.getX()&15,z=pos.getZ()&15,y=pos.getY();
                var be=base.getList("Blocks",10);
                if (change.contains("From") || change.contains(forward?"Next":"Prev")) {
                    be.removeIf(t -> {
                        var b=(CompoundTag)t;
                        return b.getInt("x")==x && b.getInt("y")==y && b.getInt("z")==z;
                    });
                    if (change.contains(forward?"Next":"Prev")) {
                        var copy=change.getCompound(forward?"Next":"Prev").copy();
                        copy.putInt("x",x); copy.putInt("y",y); copy.putInt("z",z);
                        be.add(copy);
                    }
                }
                if (!change.contains("From")) continue;
                if (cells==null) {
                    cells=new int[Scene.CELLS];
                    int[] old=base.getIntArray("Runs");
                    for (int k=0,n=0;k<old.length;k+=2) {
                        Arrays.fill(cells,n,n+old[k+1],old[k]);
                        n+=old[k+1];
                    }
                }
                var state=change.getCompound(forward?"To":"From");
                int id=palette.indexOf(state);
                if (id<0) { id=palette.size(); palette.add(state.copy()); }
                cells[((y-Scene.LOW)<<8)|(z<<4)|x]=id;
            }
        }
        if (cells==null) return;
        var runs=new IntArrayList();
        for (int i=0;i<cells.length;) {
            int first=i;
            while (i<cells.length && cells[i]==cells[first]) i++;
            runs.add(cells[first]); runs.add(i-first);
        }
        base.putIntArray("Runs",runs.toIntArray());
    }
}
