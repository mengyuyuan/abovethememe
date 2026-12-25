package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;
import java.util.*;
import java.nio.file.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class LivingPhotoGameTest {
    private static Photo inkFilm(int before,int end) {
        var root=new CompoundTag();
        root.putUUID("Id",UUID.randomUUID());
        root.putInt("Before",before); root.putInt("End",end); root.putInt("After",end);
        var columns=new ListTag(); columns.add(new CompoundTag()); root.put("Chunks",columns);
        return new Photo(root,0);
    }
    private static byte[] sparks(FilmDust.Dot... dots) {
        var buf=java.nio.ByteBuffer.allocate(dots.length*FilmDust.STRIDE);
        for (var dot:dots) dot.put(buf);
        return buf.array();
    }
    @GameTest(template="arena",batch="photo_snapshot",timeoutTicks=80)
    public static void brokenChestDoesNotReplaceAnotherInventory(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(5,3,5));
        var near=(at.getX()&15)<8 ? at.east(2) : at.west(2);
        var state=Blocks.CHEST.defaultBlockState();
        level.setBlock(at,state,18);
        level.setBlock(near,state,18);
        level.removeBlockEntity(at);
        var chest=new SnapshotFixture(at);
        level.setBlockEntity(chest);
        try {
            var other=(ChestBlockEntity)level.getBlockEntity(near);
            other.setItem(0,new ItemStack(Items.DIAMOND,19));
            FrameHistory.remember(chest);
            h.assertTrue(PhotoPort.save(chest)!=null,"Healthy chest was skipped");
            chest.unavailable=true;
            h.assertTrue(PhotoPort.save(chest)==null,"Failed save became blank data");
            var result=Scene.capture(level.getChunkAt(at));
            boolean marker=false;
            for (var t:result.getList("Palette",10)) {
                var entry=(CompoundTag)t;
                if (entry.getBoolean("SnapshotUnavailable") && "minecraft:chest".equals(entry.getString("Name"))) {
                    var block=new FilmObjects(new CompoundTag()).resolve(level,entry);
                    marker=block.is(com.abovethememe.registry.ModBlocks.FILM_BLOCK.get());
                }
            }
            h.assertTrue(marker,"Unreadable container would become an empty live chest");
            boolean diamonds=false;
            for (var t:result.getList("Blocks",10)) {
                var entry=(CompoundTag)t;
                if (entry.getInt("x")!=(near.getX()&15) || entry.getInt("y")!=near.getY()
                        || entry.getInt("z")!=(near.getZ()&15)) continue;
                var saved=new ChestBlockEntity(near,state);
                saved.setLevel(level);
                PhotoPort.restore(saved,entry.copy());
                diamonds=saved.getItem(0).is(Items.DIAMOND) && saved.getItem(0).getCount()==19;
            }
            h.assertTrue(diamonds,"A failing block lost a healthy neighbor's contents");
            h.assertTrue(com.abovethememe.core.authorbrush.AuthorRollbackManager
                    .createSnapshotRecord(level,at,state,"test")==null,"Accepted an incomplete rollback");
            chest.unavailable=false;
            h.assertTrue(PhotoPort.save(chest)!=null,"Temporary failure permanently disabled recording");
            chest.unavailable=true;
            h.assertTrue(level.setBlock(at,Blocks.AIR.defaultBlockState(),18),"Failure interrupted block removal");
        } finally {
            chest.unavailable=false;
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(near,Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void portableParticleTracks(GameTestHelper h) {
        byte[] red={1,1,1,-1,0,0,-1},blue={1,1,1,-1,-1,0,0};
        long a=FilmDust.digest(red),b=FilmDust.digest(blue);
        var first=new FilmDust.Dot(7,a,1.25,-58.5,3,.25f,3.1f,0xffff0000,0x00f000a0);
        var next=new FilmDust.Dot(7,b,2.25,-57.5,3,.5f,-3.1f,0x00ff0000,0x00e00090);
        var outside=new FilmDust.Dot(8,a,-.001,-58,3,1,0,-1,0);
        var input=java.nio.ByteBuffer.wrap(sparks(first,next,outside));
        var point=FilmDust.Dot.read(input);
        var half=point.between(FilmDust.Dot.read(input),.5f);
        h.assertTrue(point.light()==first.light() && half.x()==1.75 && half.size()==.375f &&
                Math.abs(half.roll()-Math.PI)<.001 && Math.abs((half.color()>>>24)-128)<=1 &&
                FilmDust.Dot.read(input).x()<0 && point.between(outside,.5f)==point,"particle interpolation or codec");
        var f=inkFilm(12,20);
        var palette=Map.of(a,red,b,blue);
        h.assertTrue(!f.dust.add(-13,0,sparks(first),null,palette) && !f.dust.add(21,0,sparks(first),null,palette)
                && !f.dust.add(1,0,new byte[5],null,palette) && !f.dust.add(1,0,sparks(first),null,Map.of(a,blue))
                && f.dust.icons.isEmpty(),"invalid time, frame or sprite");
        h.assertTrue(f.dust.add(-5,0,sparks(outside,first),null,palette) &&
                !f.dust.add(-5,0,sparks(first),null,palette) &&
                f.list(FilmDust.KEY).getCompound(0).getByteArray("Points").length==FilmDust.STRIDE,"footprint and duplicate");
        f.commit();
        var saved=PhotoSegments.snapshot(f.data);
        h.assertTrue(f.dust.add(0,0,sparks(first),null,palette) && f.dust.add(0,1,sparks(next),null,palette) &&
                f.dust.add(1,0,sparks(next),null,palette) && f.dust.add(2,0,sparks(next),null,palette) &&
                saved.getCompound(FilmDust.ICONS).getAllKeys().size()==1 && saved.getList(FilmDust.KEY,10).size()==1,
                "later exposure mutated earlier snapshot");
        f.commit();
        var copy=new Photo(f.data.copy(),1);
        h.assertTrue(!copy.dust.damaged && copy.dust.frames.size()==4 && copy.dust.has(0,1) &&
                copy.dust.has(0,0) && copy.dust.has(-5,0),"lost separate exposures");
        var clip=inkFilm(0,1);
        copy.dust.cut(clip.dust,1,2);
        clip.commit();
        var read=new Photo(clip.data.copy(),2);
        h.assertTrue(!read.dust.damaged && read.dust.frames.size()==2 && read.dust.has(0,0) &&
                read.dust.has(1,0) && read.dust.icons.keySet().equals(Set.of(b)),"cut retained unused pixels");
        var broken=f.data.copy();
        broken.getCompound(FilmDust.ICONS).remove(Long.toHexString(a));
        var row=broken.getList(FilmDust.KEY,10).getCompound(3);
        row.putInt("Check",~row.getInt("Check"));
        var repair=new Photo(broken,3);
        h.assertTrue(repair.dust.damaged && !repair.dust.has(-5,0) && !repair.dust.has(1,0) &&
                repair.dust.has(0,1) && repair.dust.has(2,0),"corrupt pixels or frame leaked to other samples");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void sharedAnimatedSprites(GameTestHelper h) {
        var f=inkFilm(6,12);
        var ref=new FilmMotion.Ref(FilmObjects.mobKey("fixture:atlas",UUID.randomUUID()),0);
        var second=new FilmMotion.Ref(ref.key(),1);
        var blank=new FilmArt.Ink(2,2,new int[4]);
        var red=new FilmArt.Ink(2,2,new int[]{0xff0000ff,0,-1,1});
        var blue=new FilmArt.Ink(2,2,new int[]{0xffff0000,0,-1,2});
        var a=FilmTiles.pack(red);
        var b=FilmTiles.pack(blue);
        var mesh=new FilmArt("",1,List.of(blank,blank,blank),List.of(new FilmArt.Frame(0,
                List.of(new FilmArt.Quad(0,-1,new short[20])))));
        try { f.film.received(ref.key(),mesh.bytes()); }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
        var base=new FilmPose.Base(mesh);
        var both=new byte[16][];
        both[0]=a;both[2]=b;
        var left=FilmTiles.of(both);
        var swap=both.clone();
        swap[0]=b;swap[2]=a.clone();
        var right=FilmTiles.of(swap);
        var one=new byte[16][];
        one[1]=a.clone();
        var moved=FilmTiles.of(one);
        h.assertTrue(Arrays.equals(left.select(mesh.ink(),true).get(0).rgba(),red.rgba()) &&
                !left.fits(2) && left.fits(3) && !left.same(right),"binding or dimensions");
        var pool=new FilmTiles.Pool();
        var first=pool.retain(left);
        int cost=pool.bytes;
        var copy=pool.retain(right);
        h.assertTrue(cost>0 && pool.bytes==cost && first.slots[0]==copy.slots[2],"history duplicates");
        pool.release(first);
        h.assertTrue(pool.bytes==cost,"early history eviction");
        pool.release(copy);
        h.assertTrue(pool.bytes==0,"history retained after expiry");
        var send=new FilmTiles.Sender();
        var receive=new FilmTiles.Receiver();
        var literal=send.write(left);
        var repeat=send.write(right);
        h.assertTrue(repeat.length==10 && repeat.length<literal.length &&
                receive.read(Arrays.copyOf(literal,literal.length-1),FilmPose.MAX)==null &&
                receive.read(repeat,FilmPose.MAX)==null && receive.read(literal,FilmPose.MAX).same(left) &&
                receive.read(repeat,FilmPose.MAX).same(right) && new FilmTiles.Receiver().read(repeat,FilmPose.MAX)==null &&
                receive.read(repeat,right.weight-1)==null,"truncated, stale or oversized dictionary");
        var still=new byte[]{0};
        var patch=FilmPixels.encode(mesh.ink(),Arrays.asList(null,red,null),FilmPose.MAX);
        h.assertTrue(f.motion.append(f,ref,base.layout(),-3,-3,still,"",patch,FilmUv.NONE,left) &&
                f.motion.append(f,ref,base.layout(),0,0,still,"",patch,FilmUv.NONE,right) &&
                f.motion.append(f,ref,base.layout(),3,3,still,"",patch,FilmUv.NONE,right) &&
                f.motion.append(f,ref,base.layout(),6,6,still,"",FilmPixels.NONE,FilmUv.NONE,moved) &&
                f.motion.append(f,second,base.layout(),0,0,still,"",FilmPixels.NONE,FilmUv.NONE,moved),"tile poses");
        f.commit();
        var saved=PhotoSegments.snapshot(f.data);
        var motion=new Photo(saved.copy(),1).motion;
        var track=motion.tracks.get(ref);
        h.assertTrue(motion.entries==4 && motion.tileRefs==6 && motion.pixelBytes==a.length+b.length+patch.length &&
                motion.tileBytes==a.length+b.length && track.entries.get(0).end==3 &&
                track.entries.get(0).tiles.slots[2]==motion.tracks.get(second).entries.get(0).tiles.slots[1],
                "palette, repeat or exposure sharing");
        var window=new FilmWindow();
        var reverse=new FilmTiles.Sender();
        for (var span:track.entries.descendingMap().values()) {
            var row=new CompoundTag();
            row.putString("Key",ref.key());row.putInt("Layout",base.layout());
            row.putInt("T",span.start);row.putInt("Last",span.end);row.putByteArray("XYZ",span.delta);
            row.putByteArray("Tiles",reverse.write(span.tiles));
            window.accept(row,base);
        }
        h.assertTrue(window.sample(ref,-.1f,-3,6).tiles().same(left) && window.sample(ref,2,-3,6).tiles().same(right) &&
                window.sample(ref,6,-3,6).tiles().same(moved),"backward stream or premature blend");
        var clip=inkFilm(0,1);
        clip.data.put(FilmArt.KEY,f.film.art().copy());
        motion.cut(clip.motion,5,6);
        clip.commit();
        var cropped=new Photo(clip.data.copy(),2).motion;
        h.assertTrue(cropped.tracks.get(ref).entries.get(0).tiles.same(right) &&
                cropped.tracks.get(ref).entries.get(1).tiles.same(moved),"cut starts in hold");
        var last=inkFilm(0,0);
        last.data.put(FilmArt.KEY,f.film.art().copy());
        motion.cut(last.motion,6,6);last.commit();
        h.assertTrue(last.motion.tileBytes==a.length && last.data.getList(FilmPixels.KEY,7).size()==1,
                "trim retains unused tile");
        var broken=saved.copy();
        ((ByteArrayTag)broken.getList(FilmPixels.KEY,7).get(motion.slot(b))).getAsByteArray()[4]^=1;
        var repaired=new Photo(broken,3).motion;
        var kept=repaired.tracks.get(ref).entries.get(0);
        h.assertTrue(repaired.damaged && kept.tiles.mask==4 && Arrays.equals(kept.tiles.slots[2],a) &&
                Arrays.equals(kept.pixels,patch) && repaired.tracks.get(ref).at(0)!=null,"damage leaked to neighbor");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void packedMaterialSlots(GameTestHelper h) {
        var clear=new FilmArt.Ink(2,1,new int[]{0,-1});
        var base=Collections.nCopies(16,clear);
        var patch=new ArrayList<FilmArt.Ink>(Collections.nCopies(16,null));
        for (int slot:new int[]{0,7,8,15}) patch.set(slot,new FilmArt.Ink(2,1,new int[]{slot+1,-1}));
        var encoded=FilmPixels.encode(base,patch,FilmPose.MAX);
        h.assertTrue(encoded!=null && FilmPixels.valid(base,encoded) &&
                !FilmPixels.valid(base.subList(0,15),encoded),"material slots must belong to the mesh");
        var exact=FilmPixels.decode(base,encoded);
        for (int i=0;i<base.size();i++)
            h.assertTrue(exact.get(i).rgba()[0]==(patch.get(i)==null?0:i+1) && exact.get(i).rgba()[1]==-1,
                    "texture crossed slots "+i);
        var preview=FilmPixels.preview(base,patch,FilmPose.MAX);
        h.assertTrue(FilmPixels.decode(base,preview).get(15).rgba()[0]==16 &&
                FilmPixels.encode(Collections.nCopies(17,clear),Collections.nCopies(17,clear),FilmPose.MAX)==null &&
                clear.rgba()[0]==0,"preview, limits or immutable base");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void scrollingForeignTexture(GameTestHelper h) {
        var f=inkFilm(8,12);
        var ref=new FilmMotion.Ref(FilmObjects.mobKey("fixture:scroll",UUID.randomUUID()),0);
        var full=new FilmArt.Quad(0,-1,new short[]{0,0,0,0,0, 1,0,0,16384,0, 1,1,0,16384,16384, 0,1,0,0,16384});
        var cell=new FilmArt.Quad(0,-1,new short[]{0,0,0,0,0, 1,0,0,4096,0, 1,1,0,4096,4096, 0,1,0,0,4096});
        var mesh=List.of(full,full,cell);
        var art=new FilmArt("",1,List.of(new FilmArt.Ink(1,1,new int[]{-1})),List.of(new FilmArt.Frame(0,mesh)));
        try { f.film.received(ref.key(),art.bytes()); }
        catch (java.io.IOException exception) { throw new AssertionError(exception); }
        var base=new FilmPose.Base(art);
        var uv=base.uv();
        var sheet=new FilmArt.Quad(0,-1,cell.points().clone());
        for (int j=3;j<20;j+=5) sheet.points()[j]+=4096;
        var alternate=List.of(full,full,sheet);
        h.assertTrue(FilmUv.same(mesh,alternate) && FilmUv.shape(mesh)==FilmUv.shape(alternate) &&
                FilmPose.layout(mesh)!=FilmPose.layout(alternate) && !FilmUv.same(mesh,List.of(cell,full,full)),
                "topology must keep edges and order");
        var origin=FilmUv.origins(alternate);
        var anchor=FilmUv.capture(origin,mesh);
        h.assertTrue(uv.rebase(origin,anchor).length==0 && uv.decode(uv.rebase(origin,FilmUv.NONE))[4]==4096,
                "wrong shutter reference");
        sheet.points()[3]+=1;
        h.assertTrue(!FilmUv.same(mesh,alternate),"non-translation collapsed");
        var a=FilmUv.pack(new short[]{15872,0,15872,0,12288,0});
        var b=FilmUv.pack(new short[]{256,1536,256,1536,0,0});
        var c=FilmUv.pack(new short[]{128,512,128,512,128,512});
        var bad=b.clone();bad[7]=2;
        h.assertTrue(a.length==12 && c.length==6 && !uv.valid(bad) && !uv.valid(Arrays.copyOf(a,6)) &&
                !uv.valid(new byte[4]) && FilmOffset.unit(1.25f)==4096 && FilmOffset.unit(-1.25f)==-4096,"invalid run or period");
        int layout=base.layout();
        byte[] still={0};
        h.assertTrue(f.motion.append(f,ref,layout,-6,-6,still) &&
                f.motion.append(f,ref,layout,-3,-3,still,"",FilmPixels.NONE,a) &&
                f.motion.append(f,ref,layout,0,0,still,"",FilmPixels.NONE,b) &&
                f.motion.append(f,ref,layout,3,3,still,"",FilmPixels.NONE,b.clone()) &&
                f.motion.append(f,ref,layout,6,6,still),"sampling");
        f.commit();
        var data=PhotoSegments.snapshot(f.data);
        var motion=new Photo(data.copy(),1).motion;
        var track=motion.tracks.get(ref);
        h.assertTrue(motion.entries==4 && motion.uvBytes==24 && !motion.damaged && track.entries.get(0).end==3,
                "lost UV-only motion or missed repeat");
        var window=new FilmWindow();
        for (var span:track.entries.descendingMap().values()) {
            var row=new CompoundTag();
            row.putString("Key",ref.key());row.putInt("Layout",layout);
            row.putInt("T",span.start);row.putInt("Last",span.end);row.putByteArray("XYZ",span.delta);
            if (span.uv.length>0) row.putByteArray("UV",span.uv);
            window.accept(row,base);
        }
        var mid=window.sample(ref,-1.5f,-6,6);
        h.assertTrue(mid.shift(0)==16256 && mid.shift(1)==768 && mid.shift(4)==12288 &&
                window.sample(ref,0,-6,6).shift(4)==0 && window.sample(ref,-2,-6,6).shift(2)==16128 &&
                window.sample(ref,6,-6,6).shift(1)==0 && window.sample(ref,-2,-1,6)==null,
                "wrap, atlas hold, seek or legacy frame");
        var clip=inkFilm(0,1);
        clip.data.put(FilmArt.KEY,f.film.art().copy());
        motion.cut(clip.motion,-2,-1);
        clip.commit();
        var trimmed=new Photo(clip.data.copy(),2).motion.tracks.get(ref);
        h.assertTrue(trimmed.uvAt(0)[0]==16128 && trimmed.uvAt(1)[0]==16384 && trimmed.uvAt(0)[3]==512 &&
                trimmed.uvAt(1)[4]==12288,"cut UV in wrap or atlas jump");
        data.getList(FilmMotion.KEY,10).getCompound(0).getList("Poses",10).getCompound(1).getByteArray("UV")[2]^=1;
        var repaired=new Photo(data,3).motion;
        h.assertTrue(repaired.damaged && repaired.tracks.get(ref).entries.floorEntry(-3).getValue().uv.length==0 &&
                repaired.tracks.get(ref).at(-3)!=null && Arrays.equals(repaired.tracks.get(ref).entries.get(0).uv,b),
                "one corrupt UV affected motion or later frames");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void animatedForeignTexture(GameTestHelper h) {
        var f=inkFilm(8,12);
        String key=FilmObjects.mobKey("fixture:animated",UUID.randomUUID());
        var one=new FilmMotion.Ref(key,0);
        var two=new FilmMotion.Ref(key,1);
        var face=new FilmArt.Quad(1,-1,new short[20]);
        var clear=new FilmArt.Ink(256,256,new int[65536]);
        var art=new FilmArt("",1,List.of(new FilmArt.Ink(1,1,new int[]{123}),clear),
                List.of(new FilmArt.Frame(0,List.of(face))));
        try { f.film.received(key,art.bytes()); }
        catch (java.io.IOException exception) { throw new AssertionError(exception); }
        var red=new FilmArt.Ink(256,256,clear.rgba().clone());
        var blue=new FilmArt.Ink(256,256,clear.rgba().clone());
        red.rgba()[65535]=0x80ff0000;
        blue.rgba()[0]=-1;blue.rgba()[65535]=0xff0000ff;
        var a=FilmPixels.encode(art.ink(),Arrays.asList(null,red),FilmPose.MAX);
        var b=FilmPixels.encode(art.ink(),Arrays.asList(null,blue),FilmPose.MAX);
        var result=FilmPixels.decode(art.ink(),b);
        h.assertTrue(a.length<40 && b.length<2048 && result.get(0)==art.ink().get(0) &&
                Arrays.equals(result.get(1).rgba(),blue.rgba()) && clear.rgba()[65535]==0 &&
                FilmPixels.decode(art.ink(),Arrays.copyOf(a,a.length-1))==null &&
                FilmPixels.decode(art.ink(),Arrays.copyOf(b,b.length+1))==null &&
                FilmPixels.decode(List.of(clear),a)==null && FilmPixels.decode(art.ink(),new byte[]{127,-1,-1,-1,0})==null,
                "texture edges, immutable base, truncated or oversized delta");
        var noisy=clear.rgba().clone();
        var random=new java.util.Random(7744);
        for (int y=9;y<210;y++) for (int x=7;x<174;x++) noisy[y*256+x]=random.nextInt()|0xff000000;
        var high=Arrays.asList(null,new FilmArt.Ink(256,256,noisy));
        var preview=FilmPixels.preview(art.ink(),high,FilmPose.MAX);
        h.assertTrue(FilmPixels.encode(art.ink(),high,FilmPose.MAX)==null &&
                preview!=null && preview.length<=FilmPose.MAX && FilmPixels.valid(art.ink(),preview) &&
                FilmPixels.preview(art.ink(),high,8)==null,"noisy texture fallback budget");
        var limited=FilmPixels.decode(art.ink(),preview);
        var output=limited.get(1).rgba();
        h.assertTrue(limited.get(0)==art.ink().get(0) && output[0]==0 && output[8*256+7]==0 &&
                output[9*256+7]==noisy[11*256+9] && output[209*256+173]==noisy[209*256+173] &&
                output[210*256+173]==0 && output[209*256+174]==0,"downsampled rectangle leaked outside bounds");
        var base=new FilmPose.Base(art);
        int layout=base.layout();
        byte[] rest={0};
        var moved=FilmPose.pack(new short[]{60,0,0,0,0,0,0,0,0,0,0,0},base.rest());
        h.assertTrue(f.motion.append(f,one,layout,-3,-3,rest) &&
                f.motion.append(f,one,layout,0,0,rest,"",a) && f.motion.append(f,one,layout,3,3,moved,"",b) &&
                f.motion.append(f,one,layout,6,6,rest,"",a.clone()) && f.motion.append(f,two,layout,0,0,rest,"",b.clone()) &&
                f.motion.append(f,two,layout,3,3,rest,"",b.clone()),"texture samples");
        f.commit();
        var saved=PhotoSegments.snapshot(f.data);
        var copy=new Photo(saved.copy(),1);
        var motion=copy.motion;
        h.assertTrue(!motion.damaged && motion.entries==5 && motion.pixelBytes==a.length+b.length &&
                saved.getList(FilmPixels.KEY,7).size()==2 && motion.tracks.get(one).entries.get(0).pixels==
                motion.tracks.get(one).entries.get(6).pixels,"repeated textures or pose-only collapse");
        var window=new FilmWindow();
        var sent=new HashSet<Integer>();
        for (var ref:List.of(one,two)) for (var span:motion.tracks.get(ref).entries.descendingMap().values()) {
            var row=new CompoundTag();
            row.putInt("Take",ref.take());row.putString("Key",key);row.putInt("Layout",layout);
            row.putInt("T",span.start);row.putInt("Last",span.end);row.putByteArray("XYZ",span.delta);
            if (span.pixels.length>0) {
                int id=motion.slot(span.pixels);
                row.putInt("Pixel",id);
                if (sent.add(id)) row.putByteArray("Pixels",span.pixels);
            }
            window.accept(row,base);
        }
        var mid=window.sample(one,1.5f,-3,6);
        h.assertTrue(mid.coord(0)==30 && Arrays.equals(mid.pixels(),a) &&
                Arrays.equals(window.sample(two,1.5f,-3,6).pixels(),b) &&
                Arrays.equals(window.sample(one,3,-3,6).pixels(),b) &&
                window.sample(one,-1,-3,6).pixels().length==0 &&
                window.sample(one,1.5f,1,6)==null,"texture crossed time, exposure or cut");
        var clip=inkFilm(0,1);
        clip.data.put(FilmArt.KEY,f.film.art().copy());
        motion.tracks.remove(two);
        motion.cut(clip.motion,1,2);
        clip.commit();
        var strip=new Photo(clip.data.copy(),2);
        var track=strip.motion.tracks.get(one);
        h.assertTrue(strip.motion.pixelBytes==a.length && track.at(0)[0]==20 && track.at(1)[0]==40 &&
                Arrays.equals(track.entries.get(1).pixels,a),"trim inside texture hold");
        var broken=saved.copy();
        ((ByteArrayTag)broken.getList(FilmPixels.KEY,7).get(0)).getAsByteArray()[4]^=1;
        var repaired=new Photo(broken,3);
        var kept=repaired.motion.tracks.get(one);
        h.assertTrue(repaired.motion.damaged && kept.at(1)[0]==20 && kept.entries.floorEntry(0).getValue().pixels.length==0 &&
                Arrays.equals(kept.entries.get(3).pixels,b),"bad image discarded neighboring motion");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void pulsingForeignLayer(GameTestHelper h) {
        var f=inkFilm(0,6);
        var ref=new FilmMotion.Ref(FilmObjects.mobKey("fixture:light",UUID.randomUUID()),0);
        var face=new FilmArt.Quad(0,0xff000000,new short[20]);
        var art=new FilmArt("",1,List.of(new FilmArt.Ink(1,1,new int[]{-1})),
                List.of(new FilmArt.Frame(0,Collections.nCopies(16,face))));
        try { f.film.received(ref.key(),art.bytes()); }
        catch (java.io.IOException exception) { throw new AssertionError(exception); }
        var base=new FilmPose.Base(art);
        int[] colors=new int[16];
        for (int i=0;i<16;i++) colors[i]=0x3f60c090+i*3;
        var changed=FilmTint.attach(new byte[]{0},FilmTint.runs(colors),base.tint());
        var corrupt=changed.clone();
        corrupt[4]=0;
        h.assertTrue(Arrays.equals(FilmTint.colors(base,changed),colors) && base.decode(corrupt)==null &&
                base.decode(new byte[]{2,0,6,0,16})==null,"color run bounds");
        int layout=base.layout();
        h.assertTrue(f.motion.append(f,ref,layout,0,0,new byte[]{0}) &&
                f.motion.append(f,ref,layout,3,3,changed) && !f.motion.append(f,ref,layout,6,6,corrupt),"tint-only change");
        var clip=inkFilm(0,1);
        clip.data.put(FilmArt.KEY,f.film.art().copy());
        f.motion.cut(clip.motion,1,2);
        clip.commit();
        var read=new Photo(clip.data.copy(),2);
        var track=read.motion.tracks.get(ref);
        h.assertTrue(read.motion.entries==2 && !read.motion.damaged &&
                track.colorsAt(0)[0]==0xbf204030 && track.colorsAt(1)[0]==0x7f408060,
                "RGBA interpolation across edit");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void changingForeignSurfaces(GameTestHelper h) {
        var f=inkFilm(12,20);
        var ref=new FilmMotion.Ref(FilmObjects.mobKey("fixture:shape",UUID.randomUUID()),0);
        var tag=new FilmArt.Quad(0,-1,new short[20]);
        var coat=new FilmArt.Ink(1,1,new int[]{0xff123456});
        var rest=new FilmArt("",1,List.of(coat),List.of(new FilmArt.Frame(0,List.of(tag))));
        var other=new FilmArt("",1,List.of(new FilmArt.Ink(1,1,new int[]{0xff778899})),rest.frames());
        var extra=new FilmArt("",1,List.of(coat),List.of(new FilmArt.Frame(0,List.of(tag,tag))));
        String skin,shape;
        try {
            var a=other.bytes();var b=extra.bytes();
            skin=FilmForm.key(a);shape=FilmForm.key(b);
            f.film.received(ref.key(),rest.bytes());
            f.film.received(skin,a);
            f.film.received(shape,b);
            var packet=FilmForm.pack(b);
            h.assertTrue(Arrays.equals(FilmForm.unpack(packet,b.length),b) && FilmForm.unpack(packet,b.length-1)==null
                    && FilmForm.read(skin,b)==null && FilmForm.unpack(Arrays.copyOf(packet,packet.length-1),b.length)==null,
                    "form identity, truncated packet or decoded size");
        } catch (java.io.IOException exception) { throw new AssertionError(exception); }
        byte[] fixed={0};
        int layout=new FilmPose.Base(rest).layout(),changed=new FilmPose.Base(extra).layout();
        h.assertTrue(f.motion.append(f,ref,layout,-6,-6,fixed,skin) &&
                f.motion.append(f,ref,layout,-3,-3,fixed) && f.motion.append(f,ref,layout,0,0,fixed) &&
                f.motion.append(f,ref,changed,3,3,fixed,shape) && f.motion.append(f,ref,layout,6,6,fixed,skin) &&
                !f.motion.append(f,ref,changed,9,9,fixed,skin),"wrong shape received");
        f.commit();
        var data=f.data.copy();
        FilmArt.clean(data);
        var read=new Photo(data,1);
        var track=read.motion.tracks.get(ref);
        h.assertTrue(read.card().getInt("MotionForms")==2 && !read.motion.damaged && read.motion.entries==4 &&
                track.at(2).length==12 && track.at(3).length==24 && track.at(5).length==24,"shape boundary or deduplication");
        var window=new FilmWindow();
        for (var span:track.entries.descendingMap().values()) {
            var row=new CompoundTag();
            row.putString("Key",ref.key());row.putInt("T",span.start);row.putInt("Last",span.end);
            row.putInt("Layout",span.surface.layout());row.putByteArray("XYZ",span.delta);
            window.accept(row,span.surface);
        }
        h.assertTrue(window.sample(ref,5.99f,-6,6).form().equals(shape) &&
                window.sample(ref,-3.01f,-6,6).form().equals(skin) && window.sample(ref,-3,-6,6).form().isEmpty() &&
                window.sample(ref,2.999f,-6,6).a().length==12 && window.sample(ref,3,-6,6).a().length==24,
                "blended across mesh or skin switch");
        var clip=inkFilm(0,3);
        clip.data.put(FilmArt.KEY,read.film.art().copy());
        read.motion.cut(clip.motion,2,5);
        clip.motion.pruneForms(clip.film.art());
        clip.commit();
        var strip=new Photo(clip.data.copy(),2);
        var cut=strip.motion.tracks.get(ref);
        h.assertTrue(cut.at(0).length==12 && cut.at(1).length==24 && cut.at(3).length==24 &&
                !strip.film.art().contains(skin) && read.film.art().contains(skin),"trim leaked or broke form");
        data.getCompound(FilmArt.KEY).putByteArray(shape,new byte[]{1,2});
        FilmArt.clean(data);
        var damaged=new Photo(data,3);
        h.assertTrue(damaged.motion.damaged && damaged.motion.entries==3 &&
                damaged.motion.tracks.get(ref).at(3)==null && damaged.motion.tracks.get(ref).at(6).length==12,
                "one damaged form blocked other appearances");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void foreignPoseWindow(GameTestHelper h) {
        var f=inkFilm(20,90);
        String key=FilmObjects.mobKey("fixture:visitor",UUID.randomUUID());
        var one=new FilmMotion.Ref(key,0);
        var two=new FilmMotion.Ref(key,1);
        var face=new FilmArt.Quad(0,-1,new short[20]);
        var art=new FilmArt("test",1,List.of(new FilmArt.Ink(1,1,new int[]{-1})),
                List.of(new FilmArt.Frame(0,List.of(face))));
        try { f.film.received(key,art.bytes()); }
        catch (java.io.IOException error) { throw new AssertionError(error); }
        var base=new FilmPose.Base(art);
        var point=base.rest().clone();
        point[0]=300;
        point[2]=-900;
        byte[] a={0},b=FilmPose.pack(point,base.rest());
        int layout=base.layout();
        face.points()[3]=99;
        int changed=FilmPose.layout(List.of(face));
        h.assertTrue(layout!=changed && !f.motion.append(f,one,changed,0,0,a) &&
                !f.motion.append(f,one,layout,0,0,new byte[]{4}) &&
                !f.motion.append(f,one,layout,-21,0,b),"UV, invalid stream or time accepted");
        h.assertTrue(f.motion.append(f,one,layout,-3,-3,a) && f.motion.append(f,one,layout,0,0,a) &&
                f.motion.append(f,one,layout,3,3,b) && f.motion.append(f,one,layout,9,9,a) &&
                f.motion.append(f,two,layout,0,0,b) && !f.motion.append(f,two,layout,0,0,a),"row merge or duplicate");
        f.commit();
        var old=PhotoSegments.snapshot(f.data);
        f.motion.append(f,one,layout,12,12,b);
        f.commit();
        var copy=old.copy();
        var read=new Photo(copy,1);
        var track=read.motion.tracks.get(one);
        h.assertTrue(!read.motion.damaged && read.motion.entries==4 && track.at(1)[0]==100 &&
                track.at(4)==null && read.motion.tracks.get(two).at(0)[0]==300,"motion cross-talk or snapshot mutated");
        var clip=inkFilm(0,1);
        read.motion.cut(clip.motion,1,2);
        var trimmed=clip.motion.tracks.get(one);
        h.assertTrue(trimmed.at(0)[2]==-300 && trimmed.at(1)[0]==200 && clip.motion.entries==2,"cut not interpolated");
        var window=new FilmWindow();
        for (var span:track.entries.descendingMap().values()) {
            var packet=new CompoundTag();
            packet.putString("Key",key);
            packet.putInt("Layout",layout);packet.putInt("T",span.start);
            packet.putInt("Last",span.end);packet.putByteArray("XYZ",span.delta);
            window.accept(packet,base);
        }
        h.assertTrue(window.sample(one,1.5f,-3,9).coord(0)==150 &&
                window.sample(one,1.5f,-3,2).coord(0)==0 && window.sample(two,0,-3,9)==null &&
                window.sample(one,7,-3,9)==null,"reverse, cut, missing section or second exposure");
        copy.getList(FilmMotion.KEY,10).getCompound(0).getList("Poses",10).getCompound(1).putInt("Check",0);
        var damaged=new Photo(copy,2);
        h.assertTrue(damaged.motion.damaged && damaged.motion.entries==3 &&
                damaged.motion.tracks.get(two).at(0)[0]==300,"bad row spread to other take");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void outfitCutAndExport(GameTestHelper h) {
        var track=new CompoundTag();
        track.putUUID("Key",UUID.randomUUID());
        track.putString("Mob","minecraft:skeleton");
        var mob=EntityType.SKELETON.create(h.getLevel());
        mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
        mob.setAggressive(true);
        mob.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        PhotoLook.track(track,-18,mob);
        int ticks=mob.getUseItemRemainingTicks();
        h.assertTrue(ticks>18,"draw did not begin");
        mob.stopUsingItem();
        mob.setAggressive(false);
        mob.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);
        PhotoLook.track(track,3,mob);
        var looks=track.getList(PhotoLook.KEY,10);
        var raw=looks.getCompound(0).getCompound(PhotoMob.KEY);
        raw.putString("WearOFFHAND","absentmod:lantern");
        raw.putString("WearHEAD","invalid hat");
        raw.putString("Owner","not a visual");
        var tracks=new ListTag(); tracks.add(track);
        var data=new CompoundTag(); data.put("AnimalTracks",tracks);
        var contents=new PhotoContents(data);
        h.assertTrue(contents.models.equals(PhotoContents.models(data)),"shutter skipped a worn model");
        h.assertTrue(contents.models.containsKey("i/absentmod:lantern") &&
                contents.missing.contains("absentmod:lantern"),"missing cross-mod manifest");
        PhotoLook.cut(track,-5,9);
        var row=new CompoundTag();
        PhotoLook.wardrobe(track,row,6);
        var changes=row.getList(PhotoMob.KEY,10);
        var first=changes.getCompound(0);
        h.assertTrue(changes.size()==2 && first.getInt("T")==0 && first.getInt("Draw")==ticks-13 &&
                first.getInt("Flags")==PhotoMob.ATTACK && first.getString("Hand").equals("minecraft:bow") &&
                !first.contains("Owner") && !first.contains("WearHEAD"),"cut mid draw "+changes);
        h.assertTrue(changes.getCompound(1).getInt("T")==8 && !changes.getCompound(1).contains("Hand"),"empty hand");
        PhotoLook.cut(track,9,11);
        h.assertTrue(!track.contains(PhotoLook.KEY) && new PhotoContents(data).models.isEmpty(),"stale accessory");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void villageHistory(GameTestHelper h) {
        var history=new PhotoLook();
        var v=EntityType.VILLAGER.create(h.getLevel());
        v.setVillagerData(new net.minecraft.world.entity.npc.VillagerData(
                net.minecraft.world.entity.npc.VillagerType.TAIGA,net.minecraft.world.entity.npc.VillagerProfession.FARMER,4));
        v.setUnhappyCounter(30);
        history.observe(v,100);
        v.setUnhappyCounter(26);
        history.observe(v,104);
        v.setUnhappyCounter(0);
        history.observe(v,132);
        var track=new CompoundTag();
        history.write(v.getUUID(),track,140,35);
        h.assertTrue(track.getList(PhotoLook.KEY,10).size()==1,"constant wardrobe duplicated");
        var row=new CompoundTag();
        PhotoLook.wardrobe(track,row,-16);
        var state=row.getList(PhotoMob.KEY,10).getCompound(0);
        h.assertTrue(state.getString("Job").equals("minecraft:farmer") && state.getString("Region").equals("minecraft:taiga")
                && state.getInt("Rank")==4 && state.getInt("Shake")==14,"worker "+state);
        var pig=EntityType.PIG.create(h.getLevel());
        h.assertTrue(PhotoMob.capture(pig).isEmpty(),"idle animal acquired metadata");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void matchingForeignCoats(GameTestHelper h) {
        var data=new CompoundTag();
        var tracks=new ListTag();
        var frames=new ListTag();
        data.put("AnimalTracks",tracks);
        data.put("Frames",frames);
        for (int i=0;i<2;i++) {
            var track=new CompoundTag();
            track.putUUID("Key",UUID.randomUUID());
            track.putUUID("CueActor",UUID.randomUUID());
            track.putString("Mob","absentmod:fox");
            tracks.add(track);
            var frame=new CompoundTag();
            frame.putUUID("Key",track.getUUID("CueActor"));
            frame.putString("Mob","absentmod:fox");
            frames.add(frame);
        }
        var models=new PhotoContents(data).models;
        h.assertTrue(models.size()==2,"local roles duplicated art");
        for (var raw:tracks) {
            var track=(CompoundTag)raw;
            var name=FilmObjects.mobKey("absentmod:fox",FilmObjects.actorId(track));
            h.assertTrue(models.containsKey(name) && models.get(name).getUUID("Who").equals(track.getUUID("CueActor")),
                    "wrong animal in a group shot");
        }
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void portableObjectAndHull(GameTestHelper h) {
        var scene=inkFilm(0,8);
        var object=EntityType.BOAT.create(h.getLevel());
        h.assertTrue(!FilmObjects.extra(object),"dedicated boat captured twice");
        var pose=FilmObjects.motion(object,"absentmod:airship");
        scene.append(true,0,pose);
        String key=FilmObjects.mobKey("absentmod:airship",object.getUUID());
        h.assertTrue(scene.film.extras.contains(key) && new Photo(scene.data.copy(),1).film.extras.contains(key)
                && new PhotoContents(scene.data).models.containsKey(key),"lost foreign object");
        var views=new ArrayList<FilmArt.Ink>();
        for (int face=0;face<6;face++) {
            int[] pixels=new int[32*32];
            for (int y=0;y<32;y++) for (int x=0;x<32;x++)
                if (face>=4 || y>=16 || x>=12 && x<20) pixels[32*y+x]=-1;
            views.add(new FilmArt.Ink(32,32,pixels));
        }
        var hull=FilmHull.build("tower",1,views,.5f,.5f,1);
        h.assertTrue(hull!=null && hull.frames().get(0).faces().size()>6,"lost silhouette");
        for (var view:views) Arrays.fill(view.rgba(),0);
        h.assertTrue(FilmHull.build("empty",1,views,.5f,.5f,1)==null && FilmHull.icon("empty",views.get(0))==null,
                "invisible renderer produced a box");
        h.succeed();
    }
    private static ListTag brushAt(Photo f,int tick) {
        var packet=new CompoundTag();
        f.time=tick;
        f.ink.window(f,new Vec3(f.dx+6,70,f.dz+7),packet);
        return packet.getList("Ink",10);
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void cheekAndKnuckle(GameTestHelper h) {
        var f=inkFilm(0,8);
        var row=new CompoundTag();
        row.putUUID("Key",UUID.randomUUID());
        row.putUUID("Skin",UUID.randomUUID());
        row.putDouble("X",3);row.putDouble("Z",4);
        // Cross the 80 tick wrap while the egg is entering and the hand is recoiling.
        int cheek=PhotoGesture.pack(79,2,77);
        row.putInt(PhotoGesture.MOUTH,cheek);
        row.putShort(PhotoGesture.HAND,(short)(26 | 5<<5 | 512 | 1024));
        f.append(true,0,row);
        PhotoGesture.edge(row,2);
        f.append(true,2,row);
        var dest=inkFilm(0,1);
        PhotoMotion.edge(f,1,dest,0,null);
        var pose=new PhotoGesture.Pose();
        var boundary=dest.frames.get(0).get(0);
        pose.sample(boundary,.5f);
        h.assertTrue(pose.held() && pose.roll()==.5f && pose.bite()==3.5f && pose.breath()==78.5f
                && pose.joined() && pose.self() && pose.reach()>.6 && pose.reach()<.8 && pose.recoil()>.7,
                "Cut reset the egg or gesture");
        var track=new CompoundTag();
        var look=new CompoundTag();
        look.putInt("T",-3);
        look.putInt(PhotoGesture.MOUTH,cheek);
        var looks=new ListTag();
        looks.add(look);
        var clear=new CompoundTag();
        clear.putInt("T",2);
        looks.add(clear);
        track.put(PhotoLook.KEY,looks);
        PhotoLook.cut(track,-1,3);
        var animal=new CompoundTag();
        animal.putInt("T",2);
        PhotoLook.pose(track,animal);
        pose.sample(animal,0);
        h.assertTrue(pose.held() && pose.roll()==3 && pose.bite()==6 && !pose.joined(),"Animal mouth phase");
        var free=new CompoundTag();
        free.putInt("T",3);
        PhotoLook.pose(track,free);
        pose.sample(free,0);
        h.assertTrue(!pose.held() && !pose.joined() && pose.recoil()==0 && pose.reach()==0,"Stale shell or hand");
        pose.sample(f.frames.get(0).get(0),0);
        h.assertTrue(pose.roll()==79 && pose.reach()==1 && pose.recoil()==0,"Rewind mutated source");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void noFutureFace(GameTestHelper h) {
        var film=inkFilm(6,9);
        var imp=com.abovethememe.registry.ModEntities.IMPOSTOR.get().create(h.getLevel());
        imp.moveTo(5,70,5,0,0);
        imp.setMobDisguise("minecraft:villager","first");
        var older=PhotoFace.record(imp);
        older.putString("Name","private");
        film.append(true,-6,older);
        imp.setMimicIdentity(UUID.randomUUID(),"Guest",ItemStack.EMPTY);
        film.append(true,0,PhotoFace.record(imp));
        imp.setMobDisguise("minecraft:cow","third");
        film.append(true,4,PhotoFace.record(imp));
        var index=film.focus.cast(film);
        for (int t:new int[]{0,5,-6,-1,0}) {
            film.time=t;
            var page=index.page(film,0,imp.getUUID()).getList("Roles",10).getCompound(0);
            String name=t==0?"Guest":"";
            String mob=t==5?"minecraft:cow":t==-6?"minecraft:villager":"";
            h.assertTrue(name.equals(page.getString("SubjectName")) && mob.equals(page.getString("Mob"))
                    && page.getInt("Number")==1,"Name or role leaked across a change at "+t+" "+page);
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void paperFoldTiming(GameTestHelper h) {
        var viewer=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"origami"));
        var cap=com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(viewer).orElseThrow();
        var track=new CompoundTag();
        PhotoLook.track(track,0,viewer);
        h.assertTrue(!track.contains(PhotoLook.KEY),"unnecessary empty pose");
        cap.set2d(true);
        cap.setSurfaceMode(com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.WALL_SPLAT);
        cap.setAttachedFace(net.minecraft.core.Direction.NORTH);
        cap.setSplatTicks(23);
        PhotoLook.track(track,4,viewer);
        PhotoLook.track(track,5,viewer);
        cap.set2d(false);
        PhotoLook.track(track,10,viewer);
        PhotoLook.cut(track,7,12);
        h.assertTrue(track.getList(PhotoLook.KEY,10).size()==2,"fold change lost during cut");
        var first=new CompoundTag();
        PhotoLook.pose(track,first);
        var display=PhotoFold.display(PhotoFold.read(first));
        h.assertTrue(display!=null && display.getSplatTicks()==23 && display.getAttachedFace()==net.minecraft.core.Direction.NORTH
                && !cap.is2d(),"rendering activated a real attachment");
        var last=new CompoundTag();
        last.putInt("T",3);
        PhotoLook.pose(track,last);
        h.assertTrue(PhotoFold.read(last)==0,"unfolding skipped");
        last.putInt(PhotoFold.KEY,3<<12|1);
        h.assertTrue(PhotoFold.read(last)==0,"unknown fold");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void dayunClockAndCut(GameTestHelper h) {
        var id=UUID.randomUUID();
        var left=new PhotoProps.Page(id,0,ChunkPos.asLong(-1,0),100,PhotoDayun.TRUCK,"",1);
        left.rig=new PhotoDayun();
        for (int i=0;i<=12;i++) {
            left.sample(i,new Vec3(-.25,65,2),175,0);
            left.rig.put(i,new com.abovethememe.core.dayun.DayunPose(3,i+18,100+i,0,1,6.20f,.25f,0,i,2.5f,-.75f),0);
        }
        var right=new PhotoProps.Page(id,13,0,113,PhotoDayun.TRUCK,"",1);
        right.rig=new PhotoDayun();
        right.sample(0,new Vec3(.25,65,2),-175,0);
        right.rig.put(0,new com.abovethememe.core.dayun.DayunPose(3,31,113,0,1,.08f,.75f,0,13,2.5f,-.75f),0);
        var before=left.write(9,12,left.chunk);
        var after=right.write(0,0,right.chunk);
        after.putInt("T",4);
        var clip=new ListTag();
        clip.add(before); clip.add(after);
        var pose=PhotoProps.pose(clip,before,3.5);
        var truck=pose.truck();
        h.assertTrue(left.used==4 && before.getIntArray("Rig").length==12
                && PhotoProps.pose(clip,before,0).truck().smash()==9,"stationary rig lost clipped punch");
        h.assertTrue(Math.abs(pose.at().x)<.001 && truck.smash()==12.5f && truck.reach()==2.5f
                && truck.rise()==-.75f && Math.abs(truck.weight()-.5f)<.01 && Math.cos(truck.step())>.999,
                "truck at seam "+truck);
        h.assertTrue(PhotoProps.Page.read(before,0).write(0,3,left.chunk).equals(before)
                && PhotoProps.pose(clip,before,3.5).equals(pose),"resume or reverse changed the punch");
        after.putInt("Take",1);
        h.assertTrue(PhotoProps.pose(clip,before,3.5).truck().smash()==12,"crossed exposures");
        before.putIntArray("Rig",new int[]{0,0,0});
        h.assertTrue(PhotoProps.Page.read(before,0)==null,"short rig data");
        after.putIntArray("Rig",new int[]{7,0,0});
        h.assertTrue(PhotoProps.Page.read(after,4)==null,"unknown truck form");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void dayunSuppressionAndPaper(GameTestHelper h) {
        var coast=new PhotoProps.Page(UUID.randomUUID(),0,0,40,PhotoDayun.TRUCK,"",1);
        coast.rig=new PhotoDayun();
        var paused=new com.abovethememe.core.dayun.DayunPose(1,7,7,13,0,0,0,0,0,2,0);
        for (int i=0;i<2;i++) {
            coast.sample(i,new Vec3(2+i,66,3),90,0);
            coast.rig.put(i,paused,330+i*100);
        }
        var row=coast.write(0,1,0);
        var pose=PhotoProps.pose(new ListTag(),row,.5);
        h.assertTrue(pose.at().x==2.5 && pose.truck().ticks()==7 && pose.truck().quiet()==13
                && Math.abs(net.minecraft.util.Mth.wrapDegrees(pose.truck().spin())-20)<.01,"wheel angle or suppression");
        var flat=new PhotoProps.Page(UUID.randomUUID(),0,0,0,PhotoDayun.FLAT,"",1);
        flat.sample(0,new Vec3(1,65,1),0,0,9);
        flat.sample(1,new Vec3(1,65,1),0,0,12);
        var path=flat.write(0,1,0);
        h.assertTrue(PhotoProps.Page.read(path,0)!=null && PhotoProps.pose(new ListTag(),path,.95).state()==9
                && PhotoProps.pose(new ListTag(),path,1).state()==12,"interpolated an invalid wall normal");
        path.putIntArray("Drive",new int[]{8,15});
        h.assertTrue(PhotoProps.Page.read(path,0)==null,"invalid wall face");
        var tires=net.minecraft.resources.ResourceLocation.tryParse("abovethememe:dayun_tires");
        h.assertTrue(PhotoCues.soundAllowed(tires,net.minecraft.sounds.SoundSource.HOSTILE)
                && !PhotoCues.soundAllowed(tires,net.minecraft.sounds.SoundSource.MUSIC),"wrong tire channel");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void bladeDeliveries(GameTestHelper h) {
        var level=h.getLevel();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"courier"));
        var at=Vec3.atCenterOf(h.absolutePos(new BlockPos(2,2,2)));
        p.setPos(at.x,at.y,at.z);
        var request=new com.abovethememe.network.SeverTraitRequestPacket(p.getId(),
                com.abovethememe.network.SeverTraitRequestPacket.ACTION_CORE_JSON,0,"",0);
        var old=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        p.getInventory().setItem(31,old);
        PhotoBlade.observe(p,request,()->{});
        PhotoBlade.observe(p,request,()->p.getInventory().setItem(30,new ItemStack(ModItems.JSON_TRAIT_PAPER.get())));
        PhotoBlade.observe(p,request,()->p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,
                new ItemStack(ModItems.JSON_TRAIT_PAPER.get())));
        var drop=new net.minecraft.world.entity.item.ItemEntity(level,at.x,at.y,at.z,new ItemStack(ModItems.JSON_TRAIT_PAPER.get()));
        PhotoBlade.observe(p,request,()->level.addFreshEntity(drop));
        drop.discard();
        var pick=new ItemStack(Items.IRON_PICKAXE);
        p.getInventory().setItem(4,pick);
        var slot=new net.minecraft.world.inventory.Slot(p.getInventory(),4,0,0);
        var paper=com.abovethememe.item.JsonTraitPaperItem.createItemUnbreakablePaper("tool");
        h.assertTrue(paper.getItem().overrideStackedOnOther(paper,slot,net.minecraft.world.inventory.ClickAction.SECONDARY,p)
                && paper.isEmpty(),"item graft failed");
        h.runAfterDelay(2,()->{
            var events=Photos.current.history.history.stream().map(FrameHistory.Record::body)
                    .filter(r->r.hasUUID("Author") && r.getUUID("Author").equals(p.getUUID())).toList();
            var routes=events.stream().filter(r->r.getString("Cue").equals("Lift")).map(r->r.getInt("Route")).toList();
            h.assertTrue(routes.equals(List.of(PhotoBlade.BAG,PhotoBlade.OFF,PhotoBlade.FLOOR)),"wrong delivery or phantom cut "+routes);
            h.assertTrue(events.size()==4 && events.get(3).getString("Cue").equals("Graft")
                    && events.get(3).getInt("Host")==PhotoBlade.ITEM,"missing item graft");
            h.succeed();
        });
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void bladeSecrecyAndSeek(GameTestHelper h) {
        var viewer=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"witness"));
        var f=inkFilm(25,45);
        var row=PhotoCues.at("Lift",new Vec3(7,70,6));
        row.putInt("Host",PhotoBlade.BLOCK); row.putInt("Route",PhotoBlade.OFF);
        row.putString("LocalPaper","机密内容");
        row.putString("RuleKey","not public");
        row.putFloat("DX",.83f);
        PhotoCues.append(f,-6,row,0);
        var eye=new Vec3(f.dx+7,70,f.dz+6);
        var hidden=new CompoundTag();
        PhotoBlade.window(f,eye,hidden,PhotoBlade.visible(f,viewer));
        PhotoCues.marker(f,hidden,PhotoBlade.visible(f,viewer));
        h.assertTrue(hidden.isEmpty() && PhotoCues.nearby(f,false,false)==null,"exposed metadata without a knife");
        viewer.getInventory().setItem(23,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var packet=new CompoundTag();
        PhotoBlade.window(f,eye,packet,PhotoBlade.visible(f,viewer));
        PhotoCues.marker(f,packet,PhotoBlade.visible(f,viewer));
        var sheet=packet.getList(PhotoBlade.KEY,10).getCompound(0);
        h.assertTrue(sheet.getInt("Route")==PhotoBlade.OFF && !sheet.contains("RuleKey") && !sheet.contains("LocalPaper")
                && packet.getString("PrevCueName").contains("机密内容"),"knife in inventory, wrong title or route");
        var cut=inkFilm(0,26);
        PhotoCues.cut(f,cut,3,29);
        var frame=new CompoundTag();
        PhotoBlade.window(cut,eye,frame,true);
        h.assertTrue(frame.getList(PhotoBlade.KEY,10).getCompound(0).getInt("Age")==9 && cut.bladeMarks.isEmpty(),
                "cut restarted a paper or invented a second marker");
        var copy=f.data.copy(); PhotoBlade.portable(copy);
        var imported=new Photo(copy,20);
        var moved=new CompoundTag(); PhotoBlade.window(imported,eye.add(imported.dx,0,imported.dz),moved,true);
        h.assertTrue(!copy.toString().contains("机密内容") && !copy.toString().contains("not public") &&
                moved.getList(PhotoBlade.KEY,10).getCompound(0).getDouble("X")==7+imported.dx &&
                f.bladeMarks.get(-6).contains("机密内容"),"portable cue leaked or changed the original");
        var gap=new CompoundTag(); gap.putInt("In",-4); gap.putInt("Out",-3); f.list("Cuts").add(gap);
        var stopped=new CompoundTag(); PhotoBlade.window(f,eye,stopped,true);
        h.assertTrue(stopped.isEmpty(),"sheet crossed a physical cut");
        row.putFloat("DX",Float.NaN);
        PhotoCues.append(f,1,row,0);
        var invalid=new CompoundTag(); PhotoBlade.window(f,eye,invalid,true);
        h.assertTrue(invalid.isEmpty(),"unsafe coordinates reached the client");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void animalShellTrim(GameTestHelper h) {
        var track=new CompoundTag();
        var looks=new ListTag();
        PhotoLook.sample(looks,-18,"minecraft:cow");
        PhotoLook.sample(looks,2,"missing");
        PhotoLook.sample(looks,7,"");
        track.put(PhotoLook.KEY,looks);
        PhotoLook.cut(track,-5,14);
        for (int t:new int[]{0,6,7,11,12,17,3}) {
            var pose=new CompoundTag();
            pose.putInt("T",t); pose.putString("Mob","minecraft:pig");
            PhotoLook.pose(track,pose);
            h.assertTrue(pose.getString("Mob").equals(t<7?"minecraft:cow":"minecraft:pig") &&
                    pose.getBoolean("MissingSkin")==(t>=7 && t<12),"wrong appearance after trim "+t);
        }
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void longLivedPrison(GameTestHelper h) {
        var m=new PhotoInk.Memory();
        var guard=UUID.randomUUID();
        var prisoner=UUID.randomUUID();
        var rec=new com.abovethememe.core.authorbrush.VoidPrisonManager.PrisonRecord(prisoner,guard,
                net.minecraft.world.level.Level.OVERWORLD.location(),6,70,7,2,4,826);
        m.remember(new FrameHistory.Record(1,0,false,PhotoInk.box(rec,true)));
        m.remember(new FrameHistory.Record(4991,0,false,PhotoInk.box(rec,false)));
        m.prune(4900);
        var root=new CompoundTag(); m.save(root);
        var loaded=new PhotoInk.Memory();
        loaded.load(root,5000,100);
        var f=inkFilm(60,80);
        var shot=PhotoTake.start(f,f.data,false);
        shot.area.add(0L);
        loaded.copy(shot,0,5000,0);
        var list=brushAt(f,-20);
        h.assertTrue(list.size()==1 && list.getCompound(0).getInt("Age")==4939 &&
                list.getCompound(0).getInt("Stop")==-9 && list.getCompound(0).getUUID("Actor").equals(prisoner),
                "lost the standing barrier or its owner");
        h.assertTrue(!f.markers.containsKey(-60) && "解囚".equals(f.markers.get(-9)) && brushAt(f,5).isEmpty(),
                "invented a second opening or failed to stop");
        var cut=inkFilm(0,25);
        PhotoCues.cut(f,cut,-26,-1);
        var clipped=brushAt(cut,6).getCompound(0);
        h.assertTrue(clipped.getInt("Age")==4973 && clipped.getInt("Stop")==17,"lost cage on trim");
        var again=new Photo(cut.data.copy(),6);
        h.assertTrue(brushAt(again,6).getCompound(0).getDouble("X")==again.dx+6,"foreign island coordinates");
        loaded.prune(5000);
        var retired=new CompoundTag(); loaded.save(retired);
        h.assertTrue(!retired.contains("InkMemory"),"expired cage still loaded");
        h.succeed();
    }
    @GameTest(template="arena",timeoutTicks=100)
    public static void seekIntoCalligraphy(GameTestHelper h) {
        var f=inkFilm(80,100);
        var row=PhotoCues.at("Ink",new Vec3(7,70,6));
        row.putString("Phase","SkyAsh"); row.putInt("Span",160);
        row.putLong("Cast",888); row.putLong("Pattern",444);
        row.putUUID("Author",UUID.randomUUID());
        row.putString("Label","天穹 寿尽"); row.putString("Command","private");
        PhotoCues.append(f,-70,row,2);
        var copy=inkFilm(0,50);
        PhotoCues.cut(f,copy,50,100);
        var frame=brushAt(copy,11);
        var part=frame.getCompound(0);
        h.assertTrue(frame.size()==1 && part.getInt("Age")==120 && part.getLong("Cast")==888 &&
                part.getInt("Take")==2 && part.getLong("Pattern")==444 && !part.contains("Command"),"lost skill phase or leaked raw data");
        h.assertTrue(brushAt(copy,49).isEmpty() && frame.equals(brushAt(copy,11)) && copy.markers.isEmpty(),
                "retriggered spent effect on backwards seek");
        var cut=new CompoundTag(); cut.putInt("In",10); cut.putInt("Out",13);
        f.list("Cuts").add(cut);
        h.assertTrue(brushAt(f,12).isEmpty() && brushAt(f,14).isEmpty(),"bridged a missing strip");
        var corrupt=row.copy();
        corrupt.putFloat("HX",Float.NaN);
        PhotoCues.append(f,20,corrupt,0);
        h.assertTrue(brushAt(f,20).isEmpty(),"invalid direction reached renderer");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void rideSeamsAndSeats(GameTestHelper h) {
        UUID boat=UUID.randomUUID(),a=UUID.randomUUID(),b=UUID.randomUUID();
        var front=new PhotoRide.Seat(a,0,128,256);
        var rear=new PhotoRide.Seat(b,0,128,-256);
        var both=new PhotoRide(3,List.of(front,rear));
        var one=new PhotoRide(3,List.of(front));
        var left=new PhotoProps.Page(boat,0,ChunkPos.asLong(-1,0),20,PhotoRide.BOAT,"",1);
        left.ride=both;
        for (int i=0;i<=9;i++) left.sample(i,new Vec3(-.25,64,2),-45,0,0xf000);
        h.assertTrue(left.used==4,"stationary boat was recorded repeatedly");
        var right=new PhotoProps.Page(boat,10,0,30,PhotoRide.BOAT,"",1);
        right.ride=one;
        right.sample(0,new Vec3(.25,64,2),45,0,0x1000);
        right.sample(1,new Vec3(.25,64,2),45,0,0x3000);
        right.sample(2,new Vec3(14,64,2),90,0,0);
        var clip=new ListTag();
        var before=left.write(6,9,left.chunk);
        var after=right.write(0,2,0);
        after.putInt("T",4);
        clip.add(before); clip.add(after);
        var pose=PhotoProps.pose(clip,before,3.5);
        h.assertTrue(pose.state()==0 && Math.abs(pose.yaw())<.001,"paddle phase or yaw spun back");
        h.assertTrue(PhotoRide.Seat.world(pose,front.local()).distanceToSqr(0,64.25,2.5)<1e-8 &&
                PhotoRide.Seat.world(pose,rear.local()).distanceToSqr(0,64.25,1.5)<1e-8,"seats slid on turn");
        h.assertTrue(PhotoProps.Page.read(before,0).ride.equals(both) && PhotoProps.Page.read(after,4).ride.equals(one)
                && PhotoProps.pose(clip,before,4)==null && PhotoProps.pose(clip,after,3.99)==null,"seat hand-off");
        h.assertTrue(PhotoProps.pose(clip,after,4.5).state()==0x2000 && PhotoProps.pose(clip,after,5.5).at().x==.25,
                "paddling in place or teleport");
        h.assertTrue(PhotoProps.pose(clip,before,3.5).equals(pose),"reverse seat changed");
        after.putInt("Take",1);
        h.assertTrue(PhotoProps.pose(clip,before,3.5).at().x==-.25,"borrowed seat from another exposure");
        after.putIntArray("Drive",new int[]{1});
        h.assertTrue(PhotoProps.Page.read(after,4)==null,"broken phase data retained");
        before.getList("Seats",10).getCompound(0).putIntArray("Offset",new int[]{0,Integer.MIN_VALUE,1});
        h.assertTrue(PhotoProps.Page.read(before,0)==null,"invalid offset retained");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void followTheSamePig(GameTestHelper h) {
        CompoundTag root=new CompoundTag();
        root.putUUID("Id",UUID.randomUUID());
        root.putInt("Before",16); root.putInt("End",18); root.putInt("After",18);
        var f=new Photo(root,0);
        for (int i:new int[]{-1,0,18}) {
            var c=new CompoundTag(); c.putInt("X",i);
            f.terrain.put(ChunkPos.asLong(i,0),c); f.list("Chunks").add(c);
        }
        var who=UUID.randomUUID();
        for (int i=0;i<6;i++) {
            var key=i==0?who:UUID.randomUUID();
            var row=new CompoundTag();
            row.putUUID("Key",key); row.putString("Mob","minecraft:pig");
            row.putInt("Release",17);
            row.putBoolean("Outside",true);
            row.putIntArray("Points",new int[]{
                -12,-64,64,32,0, -8,-48,64,32,0, -4,0,0,0,Integer.MIN_VALUE,
                0,64+i*80,64,32,0, 4,128,64,32,0, 8,288*64,64,32,0, 12,289*64,64,32,0, 16,290*64,64,32,0
            });
            f.subject(key);
            f.list("AnimalTracks").add(row);
        }
        var index=f.focus.cast(f);
        var role=index.byId.get(who);
        h.assertTrue(index.byId.size()==6 && role.place.getX()==1 && role.previous(-1)==-5 && role.next(-1)==0,
                "Subjects with the same name or holes in visibility merged");
        var page=index.page(f,99,who);
        h.assertTrue(page.getList("Roles",10).getCompound((role.number-1)%4).getUUID("Subject").equals(who),
                "Preferred subject did not appear on requested page");
        var cut=new CompoundTag(); cut.putInt("In",3); cut.putInt("Out",7);
        f.list("Cuts").add(cut);
        f.commit();
        var moved=new Photo(f.data.copy(),8);
        for (var source:List.of(f,moved)) {
            var target=source.focus.cast(source).byId.get(who);
            h.assertTrue(target.number==role.number && target.previous(4)==2 && target.next(4)==8,"Cut leaked a pose or changed identity");
            for (int tick=-16;tick<=18;tick++) {
                source.time=tick;
                boolean seen=FrameHistory.poses(source).stream().anyMatch(t->who.equals(((CompoundTag)t).getUUID("Key")));
                h.assertTrue(seen==target.visible(tick),"Finder disagreed with rendered poses at "+tick);
            }
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void followPlayerBreaks(GameTestHelper h) {
        var root=new CompoundTag();
        root.putUUID("Id",UUID.randomUUID()); root.putInt("End",32);
        var f=new Photo(root,0);
        f.terrain.put(0L,new CompoundTag());
        UUID key=UUID.randomUUID();
        var row=new CompoundTag();
        row.putUUID("Key",key); row.putUUID("Skin",UUID.randomUUID()); row.putString("Name","Guest");
        row.putFloat("Eye",1.62f);
        f.append(true,0,row);
        row.putFloat("Eye",1.27f);
        f.append(true,2,row);
        row.putBoolean("Absent",true); f.append(true,3,row);
        row.remove("Absent"); f.append(true,24,row);
        var role=f.focus.cast(f).byId.get(key);
        h.assertTrue(role.visible(1) && role.previous(5)==2 && role.next(5)==24 && !role.visible(29),
                "Borrowed skin, disappearance or stale pose moved the lens");
        f.time=1;
        var p=FrameHistory.poses(f).getCompound(0);
        h.assertTrue(p.getFloat("Eye")==1.62f && p.getList("Ahead",10).getCompound(0).getFloat("Eye")==1.27f,
                "Eye height missing from fractional samples");
        var clip=new Photo(root.copy(),2);
        clip.frames.clear();
        PhotoMotion.edge(f,1,clip,0,new CompoundTag());
        h.assertTrue(Math.abs(clip.frames.get(0).get(0).getFloat("Eye")-1.445)<.001,"Crouch jumped at cut");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void skyWindowsAndPrints(GameTestHelper h) {
        var root=new CompoundTag();
        root.putUUID("Id",UUID.randomUUID());
        root.putInt("Before",100); root.putInt("End",20); root.putInt("After",20);
        var cols=new ListTag();
        for (int i=0;i<2;i++) {
            var c=new CompoundTag();
            c.putInt("X",i); c.putInt(PhotoWeather.LANE,i);
            c.putInt(PhotoWeather.GRID,i==0?0x55555555:0xaaaaaaaa);
            cols.add(c);
        }
        root.put("Chunks",cols);
        var f=new Photo(root,0);
        int clear=PhotoWeather.pack(0,0,true),storm=PhotoWeather.pack(1,.7f,false);
        var screen=f.weather.track(0);
        for (int i=-100;i<3;i++) screen.add(i,6100+i,8000+i,clear,f);
        for (int i=3;i<=20;i++) screen.add(i,18000,8000+i,storm,f);
        for (int i=0;i<=20;i++) f.weather.track(1).add(i,900+i,500+i,clear,f);
        h.assertTrue(screen.encode(-100,20).length==10,"Steady sky was sampled per tick");
        h.assertTrue(f.markers.containsKey(3),"Missing weather transition");
        f.commit();
        var saved=new Photo(f.data.copy(),4);
        saved.time=4;
        var out=new CompoundTag();
        out.putBoolean("Inside",true);
        saved.weather.window(saved,new Vec3(saved.dx+1,70,saved.dz+1),out);
        var keys=out.getLongArray(PhotoWeather.KEY);
        var sky=PhotoWeather.sample(keys,4.5);
        h.assertTrue(sky!=null && sky.day()==18000 && sky.rain()==1 && Math.abs(sky.thunder()-.7)<.001
                && sky.phase()==8004.5,"Frozen clock or weather phase lost");
        h.assertTrue(PhotoWeather.sample(keys,2.5).rain()==.5f && PhotoWeather.sample(keys,2.5).day()==6102,
                "Intensity did not interpolate or day command smeared");
        h.assertTrue(PhotoWeather.sample(keys,13)==null && PhotoWeather.sample(keys,-5)==null,"Window too wide");
        var grid=out.getIntArray(PhotoWeather.GRID);
        h.assertTrue(PhotoWeather.type(grid[6],-1,-1)==1 && PhotoWeather.type(grid[7],17,3)==2,
                "Biome coordinates or sign bits were lost");
        var other=new CompoundTag();
        other.putBoolean("Inside",true);
        saved.weather.window(saved,new Vec3(saved.dx+19,70,saved.dz+1),other);
        h.assertTrue(PhotoWeather.sample(other.getLongArray(PhotoWeather.KEY),4).day()==904,
                "Mixed exposures shared the wrong sky");
        var clip=root.copy();
        clip.remove(PhotoWeather.KEY);
        clip.putInt("Before",0); clip.putInt("End",4);
        var reel=new Photo(clip,1);
        saved.weather.cut(reel,4,8);
        reel.commit();
        var viewed=new Photo(clip.copy(),2);
        var inside=new CompoundTag();
        viewed.weather.window(viewed,Vec3.ZERO,inside);
        h.assertTrue(PhotoWeather.sample(inside.getLongArray(PhotoWeather.KEY),.5).equals(sky)
                && clip.getInt("DayTime")==18000,"Cut weather restarted");
        var gap=new CompoundTag(); gap.putInt("In",2); gap.putInt("Out",5);
        saved.list("Cuts").add(gap);
        var blank=new CompoundTag();
        saved.weather.window(saved,Vec3.ZERO,blank);
        h.assertTrue(!blank.contains(PhotoWeather.KEY),"Cut displayed a sky");
        saved.time=1;
        saved.weather.window(saved,Vec3.ZERO,blank);
        h.assertTrue(PhotoWeather.sample(blank.getLongArray(PhotoWeather.KEY),2)==null,"Seek looked into a cut");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void weatherNegative(GameTestHelper h) {
        var ramp=new PhotoWeather.Track();
        for (int i=0;i<=16;i++) ramp.add(i-8,23998+i,5000+i,PhotoWeather.pack(i/16f,i/32f,true),null);
        var raw=ramp.encode(-8,8);
        var small=PhotoWeather.compact(raw);
        h.assertTrue(small.length<raw.length/3,"Weather window was not compacted");
        for (int i=-32;i<=32;i++) h.assertTrue(PhotoWeather.sample(raw,i*.25).equals(PhotoWeather.sample(small,i*.25)),
                "Fractional ramp or midnight changed during compaction");
        ramp.add(9,6000,5017,PhotoWeather.pack(0,0,true),null);
        var jump=ramp.encode(-7,9);
        h.assertTrue(PhotoWeather.compact(jump)==jump,"Smoothed a discontinuous clock");
        var a=new FrameHistory();
        a.now=8300; a.age=300;
        int wet=PhotoWeather.pack(.75f,.3f,true);
        for (int i=7600;i<=8300;i++) a.weather.add(i,20000+i,i,wet,null);
        var b=new FrameHistory();
        PhotoMemory.restore(b,8304,250,PhotoMemory.snapshot(a));
        b.weather.add(8304,28500,8304,wet,null);
        var pre=b.weather.encode(7600,8400);
        h.assertTrue(pre.length==10 && pre[0]==8054 && PhotoWeather.sample(pre,8302)==null,
                "Restart filled a missing interval or retained expired weather");
        var copy=new PhotoWeather.Track();
        b.weather.copy(copy,8280,8304,-8304,null);
        var keys=copy.encode(-24,0);
        h.assertTrue(PhotoWeather.sample(keys,-24).day()==28280 && PhotoWeather.sample(keys,-4).rain()==.75f
                && PhotoWeather.sample(keys,-2)==null,"Pre-roll cursor shifted on load");
        b.weather.expire(8305);
        h.assertTrue(b.weather.encode(0,8400).length==0,"Expired weather survived");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void propSeamsAndCuts(GameTestHelper h) {
        long a=ChunkPos.asLong(-1,0),b=ChunkPos.asLong(0,0);
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        data.putInt("Before",10); data.putInt("After",20); data.putInt("End",20);
        data.putLong("Taken",200);
        var cols=new ListTag();
        for (int x:new int[]{-1,0}) {
            var col=new CompoundTag();
            col.putInt("X",x);
            cols.add(col);
        }
        data.put("Chunks",cols);
        var f=new Photo(data,0);
        var shot=PhotoTake.start(f,data,false);
        var id=UUID.randomUUID();
        var first=new PhotoProps.Page(id,190,a,2,PhotoProps.ARROW,"minecraft:arrow",1);
        for (int i=0;i<9;i++) first.sample(i,new Vec3(-1,-50,.75),179,0);
        first.sample(9,new Vec3(-.25,-50,.75),179,0);
        h.assertTrue(first.used==12,"Still section was expanded");
        var next=new PhotoProps.Page(id,200,b,12,PhotoProps.ARROW,"minecraft:arrow",1);
        next.sample(0,new Vec3(.25,-50,.75),-179,0);
        for (int i=1;i<40;i++) next.sample(i,new Vec3(.25+i*.125,-50,.75),-179,0);
        f.props.attach(shot,first,200);
        f.props.attach(shot,next,200);
        f.props.attach(shot,next,200);
        f.commit();
        h.assertTrue(f.list("Props").size()==2 && f.list("Props").getCompound(1).getInt("Span")==20,
                "Shutter overlap duplicated a page or leaked the future");
        var film=new Photo(f.data.copy(),0);
        film.time=-1;
        var packet=new CompoundTag();
        var eye=new Vec3(0,-50,0);
        film.props.window(film,eye,packet);
        var rows=packet.getList("Props",10);
        h.assertTrue(rows.size()==2,"Page boundary dropped");
        var left=rows.stream().map(t->(CompoundTag)t).filter(r->r.getInt("T")<0).findFirst().orElseThrow();
        var seam=PhotoProps.pose(rows,left,-.5);
        h.assertTrue(seam.at().distanceToSqr(0,-50,.75)<1e-8 && Math.abs(seam.yaw())==180,"Chunk or angle seam jumped");
        h.assertTrue(PhotoProps.pose(rows,left,-2.5).at().x==-1,"Still point drifted before release");
        h.assertTrue(PhotoProps.pose(rows,left,0)==null && PhotoProps.pose(rows,left,-.5).equals(seam),"Reverse is inconsistent");
        var strip=new PhotoProps();
        film.props.cut(strip,-4,2);
        var clip=new CompoundTag();
        strip.save(clip);
        var cut=clip.getList("Props",10);
        h.assertTrue(cut.size()==2 && cut.getCompound(0).getInt("Age")==8 && cut.getCompound(1).getInt("Span")==2
                && PhotoProps.pose(cut,cut.getCompound(0),3.5).equals(seam),"Cut lost phase or exposed extra points");
        var skip=new CompoundTag(); skip.putInt("In",0); skip.putInt("Out",3);
        film.list("Cuts").add(skip);
        var before=new CompoundTag();
        film.props.window(film,eye,before);
        h.assertTrue(before.getList("Props",10).size()==1,"Interpolated across a cut");
        film.time=1;
        var gap=new CompoundTag();
        film.props.window(film,eye,gap);
        h.assertTrue(!gap.contains("Props"),"Visible inside a cut");
        film.time=4;
        var after=new CompoundTag();
        film.props.window(film,eye,after);
        h.assertTrue(after.getList("Props",10).getCompound(0).getInt("T")==4,"Replayed a removed point");
        var far=new CompoundTag();
        film.props.window(film,eye.add(200,0,0),far);
        h.assertTrue(!far.contains("Props"),"Distant packet included motion");
        var foreign=new CompoundTag();
        var paths=new ListTag();
        var page=new PhotoProps.Page(UUID.randomUUID(),0,b,0,PhotoProps.DROP,"testpack:sigil",1);
        page.sample(0,Vec3.ZERO,0,0);
        paths.add(page.write(0,0,b)); foreign.put(PhotoProps.KEY,paths);
        var info=new PhotoContents(foreign);
        h.assertTrue(info.models.containsKey("i/testpack:sigil") && info.missing.contains("testpack:sigil"),
                "Foreign drops were omitted from the portable item manifest");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void fallingBoundary(GameTestHelper h) {
        var f=inkFilm(20,20);
        var shot=PhotoTake.start(f,f.data,false);
        var stone=new PhotoProps.Page(UUID.randomUUID(),197,0,4,PhotoProps.FALL,"",1);
        stone.block=NbtUtils.writeBlockState(Blocks.ANVIL.defaultBlockState()
                .setValue(net.minecraft.world.level.block.AnvilBlock.FACING,net.minecraft.core.Direction.WEST));
        stone.sample(0,new Vec3(2.5,71,2.5),0,0);
        stone.sample(1,new Vec3(2.5,70.5,2.5),0,0);
        stone.sample(2,new Vec3(2.5,69.75,2.5),0,0);
        var end=new PhotoProps.Page(stone.id,200,0,7,PhotoProps.FALL,"",1);
        end.block=stone.block;
        end.settled=true;
        end.sample(0,new Vec3(2.5,69,2.5),0,0);
        var fuse=new PhotoProps.Page(UUID.randomUUID(),192,0,3,PhotoProps.FUSE,"",1);
        fuse.fuse=22;
        fuse.sample(0,Vec3.ZERO,0,0);
        fuse.sample(7,Vec3.ZERO,0,0);
        for (var page:List.of(stone,end,fuse)) f.props.attach(shot,page,200);
        f.commit();
        var reload=new Photo(f.data.copy(),0);
        var film=inkFilm(0,2);
        reload.props.cut(film.props,-2,0);
        var packet=new CompoundTag();
        film.props.window(film,Vec3.ZERO,packet);
        var rows=packet.getList("Props",10);
        h.assertTrue(rows.size()==3 && packet.getBoolean("FuseTrail"),"Lost a page crossing the ten-second seam");
        var a=rows.getCompound(0);
        var b=rows.getCompound(1);
        var c=rows.getCompound(2);
        h.assertTrue(a.getCompound("Falling").equals(stone.block) && PhotoProps.pose(rows,a,1.5).at().y==69.375 &&
                PhotoProps.pose(rows,a,2)==null && PhotoProps.pose(rows,b,2)==null,"Landing had a gap or duplicate");
        h.assertTrue(c.getInt("Fuse")==16 && PhotoProps.pose(rows,c,1).state()==15,"Clip restarted the fuse");
        c.putInt("Fuse",-1);
        h.assertTrue(PhotoProps.Page.read(c,0)==null,"Invalid fuse");
        var foreign=a.getCompound("Falling");
        foreign.putString("Name","testpack:fallen_star");
        foreign.putString("Body","private");
        var restored=PhotoProps.Page.read(a,0);
        h.assertTrue(restored!=null && !restored.block.contains("Body") &&
                new PhotoContents(packet).models.containsKey(FilmObjects.blockKey(restored.block)),
                "Lost portable mesh key or carried unexpected NBT");
        film.film.inFlight(restored.block);
        int revision=film.film.revision;
        film.film.inFlight(restored.block);
        h.assertTrue(film.film.needsMesh(FilmObjects.blockKey(restored.block)) &&
                film.film.palette().isEmpty() && revision==film.film.revision,
                "Airborne art should be requested once without occupying a terrain slot");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void smokeAfterCut(GameTestHelper h) {
        var f=inkFilm(80,80);
        var blast=PhotoCues.at("Burst",Vec3.ZERO);
        blast.putFloat("Radius",3);
        blast.putInt("Seed",81);
        blast.putString("Extra","private");
        PhotoCues.append(f,-41,blast,0);
        var reload=new Photo(f.data.copy(),0);
        var clip=inkFilm(0,30);
        PhotoCues.cut(reload,clip,0,30);
        var rows=PhotoCues.window(clip,Vec3.ZERO);
        var row=rows.getCompound(0);
        h.assertTrue(rows.size()==1 && row.getInt("Age")==41 && row.getInt("Seed")==81 &&
                row.getFloat("Radius")==3 && !row.contains("Extra") && clip.markers.isEmpty(),
                "Late smoke or clip origin lost");
        clip.time=19;
        h.assertTrue(PhotoCues.window(clip,Vec3.ZERO).isEmpty(),"Old smoke did not expire");
        var gap=new CompoundTag();
        gap.putInt("In",-12);gap.putInt("Out",-6);
        reload.list("Cuts").add(gap);
        h.assertTrue(PhotoCues.window(reload,Vec3.ZERO).isEmpty(),"Smoke crossed a cut");
        var copy=inkFilm(0,10);
        PhotoCues.cut(reload,copy,0,10);
        h.assertTrue(copy.cues.isEmpty(),"Second edit reached through a gap");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void propHistoryAndSharing(GameTestHelper h) {
        try {
            var key=ChunkPos.asLong(0,0);
            var item=new PhotoProps.Page(UUID.randomUUID(),400,key,10,PhotoProps.DROP,"minecraft:diamond",3);
            item.sample(0,new Vec3(4,70,2),0,0);
            item.sample(1,new Vec3(4,69,2),0,0);
            var stored=item.write(0,1,key);
            stored.putLong("Start",400);
            var rows=new ListTag(); rows.add(stored);
            var root=new CompoundTag(); root.put("Props",rows); root.putLong("Tick",900);
            var hist=new FrameHistory();
            PhotoMemory.restore(hist,900,1000,root);
            h.assertTrue(PhotoMemory.snapshot(hist).getList("Props",10).size()==1,"Restart lost the rolling track");
            var dir=Files.createTempDirectory(PhotoPort.folder(),"prop-strips");
            var origin=UUID.randomUUID();
            for (int zero:new int[]{800,900}) {
                var tag=new CompoundTag();
                tag.putUUID("Id",UUID.randomUUID()); tag.putUUID("Origin",origin);
                tag.putLong("Taken",zero); tag.putInt("Before",800);
                var f=new Photo(tag,0);
                var shot=PhotoTake.start(f,tag,false);
                hist.props.copyColumn(shot,key,zero);
                f.commit();
                h.assertTrue(!tag.contains("Props"),"Motion created a new column");
                var col=new CompoundTag();
                f.terrain.put(key,col); f.list("Chunks").add(col);
                shot.area.add(key);
                hist.props.copyColumn(shot,key,zero);
                f.commit();
                var saved=PhotoSegments.snapshot(tag);
                PhotoSegments.pack(dir,saved);
                h.assertTrue(saved.getList("Segments",10).size()==1 && saved.getList("Props",10).isEmpty(),"Not packed");
                PhotoSegments.expand(dir,saved);
                var reopened=new Photo(saved,0);
                reopened.time=400-zero;
                var packet=new CompoundTag();
                reopened.props.window(reopened,new Vec3(4,70,2),packet);
                var view=packet.getList("Props",10);
                h.assertTrue(view.size()==1 && view.getCompound(0).getInt("N")==3 &&
                        PhotoProps.pose(view,view.getCompound(0),400.5-zero).at().y==69.5,"Shifted or lost portable path");
            }
            try (var files=Files.list(dir)) {
                h.assertTrue(files.count()==1,"Two photos of the same drop wrote duplicate strips");
            }
            var expired=new FrameHistory();
            PhotoMemory.restore(expired,920,100,root);
            h.assertTrue(!PhotoMemory.snapshot(expired).contains("Props"),"Expired motion resurrected");
        } catch (Exception e) { throw new RuntimeException(e); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void betweenAnimalSamples(GameTestHelper h) {
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        data.putInt("End",8);
        var f=new Photo(data,0);
        var row=new CompoundTag();
        row.putString("Mob","minecraft:sheep");
        row.putUUID("Key",UUID.randomUUID());
        row.putInt("Release",9);
        int ground=1<<25;
        row.putIntArray("Points",new int[]{0,0,64,0,ground|248,4,128,64,0,ground|8|(1<<30),8,128,64,0,ground});
        f.list("AnimalTracks").add(row);
        var graze=PhotoCues.at("Graze",Vec3.ZERO);
        graze.putUUID("Actor",row.getUUID("Key"));
        PhotoCues.append(f,0,graze,0);
        PhotoCues.append(f,0,PhotoCues.at("Sound",Vec3.ZERO),0);
        PhotoCues.append(f,2,PhotoCues.at("Burst",Vec3.ZERO),0);
        var dest=new CompoundTag();
        dest.putUUID("Id",UUID.randomUUID());
        dest.putInt("End",2);
        var piece=new Photo(dest,0);
        AnimalHistory.cut(f,piece,1,3);
        PhotoCues.cut(f,piece,1,3);
        var poses=FrameHistory.poses(piece);
        h.assertTrue(poses.size()==1,"Short cut lost animal");
        var begin=poses.getCompound(0);
        h.assertTrue(begin.getDouble("X")==.5 && begin.getFloat("Yaw")==-5.625f &&
                begin.getInt("GrazeAt")==-1 && begin.contains("GrazeAt") && !begin.getBoolean("Sheared"),"Wrong first sample");
        piece.time=2;
        var end=FrameHistory.poses(piece).getCompound(0);
        h.assertTrue(end.getDouble("X")==1.5 && end.getFloat("Yaw")==5.625f && !end.getBoolean("Sheared"),
                "Wrong last sample or angle wrap");
        h.assertTrue(piece.list("Cues").size()==2 && piece.cues.get(1).get(0).getString("Cue").equals("Burst"),
                "One-shot before clip replayed or effect not rebased");
        var cut=new CompoundTag();
        cut.putInt("In",2); cut.putInt("Out",2); f.list("Cuts").add(cut);
        var gap=new Photo(dest.copy(),0);
        gap.data.remove("AnimalTracks");
        AnimalHistory.cut(f,gap,1,3);
        h.assertTrue(gap.list("AnimalTracks").isEmpty(),"Interpolated through a cut");
        f.list("Cuts").clear();
        row.getIntArray("Points")[6]=6400;
        AnimalHistory.cut(f,gap,1,3);
        h.assertTrue(gap.list("AnimalTracks").isEmpty(),"Interpolated through a teleport");
        row.getIntArray("Points")[6]=128;
        row.getIntArray("Points")[9]=Integer.MIN_VALUE;
        AnimalHistory.cut(f,gap,1,3);
        h.assertTrue(gap.list("AnimalTracks").isEmpty(),"Interpolated through an absence");
        h.succeed();
    }

    private static CompoundTag animalAt(Photo f,UUID id,int t) {
        f.time=t;
        for (var raw:FrameHistory.poses(f)) {
            var pose=(CompoundTag)raw;
            if (pose.getUUID("Key").equals(id)) return pose;
        }
        return null;
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void encounterAfterEmptyView(GameTestHelper h) {
        var sl=h.getLevel();
        var f=inkFilm(0,0);
        var view=new CompoundTag();
        view.putLong("Taken",sl.getGameTime()-1);
        view.putInt("After",30);
        view.putBoolean("Outside",true);
        var shot=PhotoTake.start(f,view,false);
        var point=h.absolutePos(new BlockPos(4,2,4));
        long key=ChunkPos.asLong(point);
        f.terrain.clear();
        f.terrain.put(key,new CompoundTag());
        shot.area.add(key);
        var cow=h.spawn(EntityType.COW,new BlockPos(4,2,4));
        cow.setNoAi(true);
        var history=new FrameHistory();
        var hurt=PhotoCues.at("Hurt",cow.position());
        hurt.putUUID("Actor",cow.getUUID());
        hurt.put("Combatant",AnimalHistory.description(cow));
        history.cue(sl.getGameTime(),hurt);
        history.tick(sl,List.of(shot));
        var id=cow.getUUID();
        h.assertTrue(shot.localActors.contains(id) && !shot.subjects.contains(id) &&
                animalAt(f,id,0)==null && animalAt(f,id,1).getInt("HurtAt")==1,"Missed first visitor to empty view");
        cow.moveTo(point.getX()+18,point.getY(),point.getZ(),0,0);
        history.tick(sl,List.of(shot));
        h.assertTrue(animalAt(f,id,2)==null && shot.area.size()==1,"An incidental encounter extended the footprint");
        cow.moveTo(point.getX()+.5,point.getY(),point.getZ()+.5,0,0);
        history.tick(sl,List.of(shot));
        h.assertTrue(animalAt(f,id,3)!=null && f.list("AnimalTracks").size()==1,"Duplicate or missing returning cow");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void pastEncounter(GameTestHelper h) {
        var sl=h.getLevel();
        var wolf=h.spawn(EntityType.WOLF,new BlockPos(4,2,4));
        var sheep=h.spawn(EntityType.SHEEP,new BlockPos(4,2,4));
        for (var actor:List.of(wolf,sheep)) {
            actor.setNoAi(true);
            actor.setNoGravity(true);
        }
        var id=sheep.getUUID();
        var pack=wolf.getUUID();
        long key=sheep.chunkPosition().toLong();
        h.runAfterDelay(7,()->{
            wolf.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            sheep.hurt(sl.damageSources().mobAttack(wolf),30);
            sheep.setDeltaMovement(Vec3.ZERO);
        });
        h.runAfterDelay(17,wolf::discard);
        h.runAfterDelay(33,()->{
            h.assertTrue(sl.getEntity(id)==null && sl.getEntity(pack)==null,"Subjects remained in world");
            var restored=new FrameHistory();
            PhotoMemory.restore(restored,sl.getGameTime(),400,PhotoMemory.snapshot(Photos.current.history));
            var tag=new CompoundTag();
            tag.putUUID("Id",UUID.randomUUID());
            tag.putLong("Taken",sl.getGameTime());
            tag.putInt("Before",35);
            tag.putBoolean("Outside",true);
            var f=new Photo(tag,0);
            var take=PhotoTake.start(f,tag,false);
            take.area.add(key);
            f.terrain.put(key,new CompoundTag());
            restored.collect(take,sl);
            f.commit();
            var labels=new HashMap<String,Integer>();
            f.cues.forEach((time,rows)->rows.forEach(r->{
                h.assertTrue(!r.contains("Combatant"),"Leaked history descriptor");
                if (r.hasUUID("Actor") && (id.equals(r.getUUID("Actor")) || pack.equals(r.getUUID("Actor"))))
                    labels.put(r.getString("Cue"),time);
            }));
            h.assertTrue(labels.keySet().containsAll(Set.of("Swing","Strike","Hurt","Death")),"Missing contact "+labels);
            int at=labels.get("Death");
            h.assertTrue("死亡".equals(f.markers.get(at)) && at<0,"Wrong marker "+f.markers);
            var hit=animalAt(f,id,at+2);
            var swing=animalAt(f,pack,at+2);
            h.assertTrue(hit!=null && hit.getInt("DeathAt")==at && hit.getInt("HurtAt")==at &&
                    swing!=null && swing.getInt("SwingAt")==at && !swing.contains("DeathAt"),"Mixed or missing actors");
            h.assertTrue(animalAt(f,pack,at+9)!=null && animalAt(f,pack,at+10)==null,"Removal held a stale pose");
            h.assertTrue(animalAt(f,id,at+15)!=null && animalAt(f,id,at+21)==null &&
                    animalAt(f,id,0)==null && f.subjects.isEmpty(),"Death duration or footprint");
            var excerpt=inkFilm(0,5);
            AnimalHistory.cut(f,excerpt,at+3,at+8);
            PhotoCues.cut(f,excerpt,at+3,at+8);
            var clipped=animalAt(excerpt,id,0);
            h.assertTrue(clipped!=null && clipped.getInt("DeathAt")==-3 && clipped.getInt("HurtAt")==-3,
                    "Cut restarted the fall");
            h.succeed();
        });
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void pastureHistory(GameTestHelper h) {
        var sl=h.getLevel();
        var history=Photos.current.history;
        var pos=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,2,4)));
        var mother=EntityType.SHEEP.create(sl);
        var mate=EntityType.SHEEP.create(sl);
        for (var sheep:List.of(mother,mate)) {
            sheep.moveTo(pos.x,pos.y,pos.z,0,0);
            sheep.setNoAi(true);
            sl.addFreshEntity(sheep);
        }
        var missing=EntityType.SHEEP.create(sl);
        missing.setBaby(true);
        missing.moveTo(pos.x,pos.y,pos.z,0,0);
        history.newborns.add(missing); // A proposed spawn that never passed entity admission.
        h.runAfterDelay(5,()->mother.setColor(DyeColor.BLUE));
        h.runAfterDelay(6,()->mother.shear(net.minecraft.sounds.SoundSource.PLAYERS));
        h.runAfterDelay(7,()->{
            mother.setInLove(null);
            mate.setInLove(null);
            mother.spawnChildFromBreeding(sl,mate);
        });
        h.runAfterDelay(8,mother::ate);
        h.runAfterDelay(11,()->{
            var child=sl.getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class,
                    mother.getBoundingBox().inflate(2),LivingEntity::isBaby).get(0);
            var memory=new FrameHistory();
            PhotoMemory.restore(memory,sl.getGameTime(),400,PhotoMemory.snapshot(history));
            var tag=new CompoundTag();
            tag.putUUID("Id",UUID.randomUUID());
            tag.putLong("Taken",sl.getGameTime());
            tag.putInt("Before",16);
            tag.putBoolean("Outside",true);
            var f=new Photo(tag,0);
            var take=PhotoTake.start(f,tag,false);
            long key=mother.chunkPosition().toLong();
            f.terrain.put(key,new CompoundTag());
            take.area.add(key);
            take.subject(mother.getUUID());
            take.subject(child.getUUID());
            memory.collect(take,sl);
            memory.expose(take,mother);
            memory.expose(take,child);
            var stamps=new HashMap<String,Integer>();
            f.cues.forEach((t,rows)->rows.forEach(c->{
                if (!c.hasUUID("Actor")) return;
                var id=c.getUUID("Actor");
                h.assertTrue(!id.equals(missing.getUUID()),"Phantom birth");
                if (id.equals(mother.getUUID()) || id.equals(child.getUUID())) stamps.put(c.getString("Cue"),t);
            }));
            h.assertTrue(stamps.keySet().containsAll(Set.of("Dye","Shear","Birth","Fleece")),"Missing cues "+stamps);
            int b=stamps.get("Birth");
            var id=mother.getUUID();
            h.assertTrue(stamps.get("Dye")==b-2 && stamps.get("Shear")==b-1 && stamps.get("Fleece")==b+1,"Timing "+stamps);
            h.assertTrue(animalAt(f,id,b-3).getInt("Color")==DyeColor.WHITE.getId() &&
                    animalAt(f,id,b-2).getInt("Color")==DyeColor.BLUE.getId() &&
                    !animalAt(f,id,b-2).getBoolean("Sheared") && animalAt(f,id,b-1).getBoolean("Sheared") &&
                    !animalAt(f,id,b+1).getBoolean("Sheared"),"Missed a wool transition");
            h.assertTrue(animalAt(f,child.getUUID(),b-1)==null && animalAt(f,child.getUUID(),b).getBoolean("Baby"),"Birth boundary");
            var clip=inkFilm(0,2);
            AnimalHistory.cut(f,clip,b-1,b+1);
            PhotoCues.cut(f,clip,b-1,b+1);
            h.assertTrue(animalAt(clip,child.getUUID(),0)==null && animalAt(clip,child.getUUID(),1).getBoolean("Baby") &&
                    "幼崽出生".equals(clip.markers.get(1)),"Clip created child early or lost marker");
            h.succeed();
        });
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void liveWorldCues(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var sheep=EntityType.SHEEP.create(sl);
        var pos=Vec3.atCenterOf(h.absolutePos(new BlockPos(4,2,4)));
        sheep.moveTo(pos.x,pos.y,pos.z,0,0);
        long tick=sl.getGameTime();
        sl.broadcastEntityEvent(sheep,(byte)10);
        sl.broadcastEntityEvent(sheep,(byte)18);
        sheep.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,pos.x,pos.y,pos.z,8,.1,.2,.1,.01);
        sl.playSound(null,sheep.blockPosition(),net.minecraft.sounds.SoundEvents.SHEEP_AMBIENT,
                net.minecraft.sounds.SoundSource.NEUTRAL,1,1);
        h.runAfterDelay(3,()->{
            var restored=new FrameHistory();
            PhotoMemory.restore(restored,sl.getGameTime(),400,PhotoMemory.snapshot(m.history));
            var root=new CompoundTag();
            root.putUUID("Id",UUID.randomUUID());
            root.putLong("Taken",tick+2);
            root.putInt("Before",4);
            var f=new Photo(root,0);
            var take=PhotoTake.start(f,root,false);
            long key=sheep.chunkPosition().toLong();
            f.terrain.put(key,new CompoundTag());
            take.area.add(key);
            take.subject(sheep.getUUID());
            restored.collect(take,sl);
            var found=new HashSet<String>();
            for (var raw:f.list("Cues")) {
                var row=(CompoundTag)raw;
                if (row.getInt("T")==-2 && row.getDouble("X")==pos.x && row.getDouble("Z")==pos.z)
                    found.add(row.getString("Cue"));
            }
            h.assertTrue(found.containsAll(Set.of("Graze","Love","Swing","Sound","Dust")),"Missing live events "+found);
            h.assertTrue(PhotoCues.window(f,pos).size()>=3 && PhotoCues.window(f,pos.add(200,0,0)).isEmpty(),"Spatial cue window");
            h.assertTrue(f.changes.values().stream().flatMap(List::stream).noneMatch(e->e.contains("Cue")),"Visual rewrote a block");
            h.succeed();
        });
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void soundCrossing(GameTestHelper h) {
        var a=new CompoundTag();
        a.putUUID("Id",UUID.randomUUID()); a.putInt("Time",6); a.putBoolean("Playing",true);
        var b=a.copy(); b.putInt("Time",8);
        h.assertTrue(PhotoCues.crossed(a,b,7) && PhotoCues.crossed(a,b,8) && !PhotoCues.crossed(a,b,6)
                && !PhotoCues.crossed(b,b,8) && !PhotoCues.crossed(b,a,7),"Audio interval repeated");
        b.putInt("Seek",1);
        h.assertTrue(!PhotoCues.crossed(a,b,7),"Seek replayed a one-shot");
        b.putBoolean("Playing",false);
        h.assertTrue(PhotoCues.audible(a,b,8,true) && !PhotoCues.audible(a,b,7,true)
                && !PhotoCues.audible(a,b,8,false) && !PhotoCues.audible(b,b,8,true),"Incorrect seek accent");
        b.putBoolean("Playing",true);
        b.putInt("Seek",0);
        b.putBoolean("Gap",true);
        h.assertTrue(!PhotoCues.crossed(a,b,7),"Cut leaked sound");
        b.putBoolean("Gap",false);a.putBoolean("Playing",false);
        h.assertTrue(!PhotoCues.crossed(a,b,7),"Pause replayed a one-shot");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void frozenWalkCounter(GameTestHelper h) {
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        data.putInt("End",14);
        var film=new Photo(data,0);
        var row=new CompoundTag();
        var id=UUID.randomUUID();
        row.putUUID("Key",id);
        row.putUUID("Skin",id);
        row.putBoolean("Ground",true);
        row.putFloat("Stride",545);
        row.putFloat("Pace",Float.MIN_VALUE);
        for (int i=0;i<4;i++) {
            row.putDouble("X",i*.25);
            film.append(true,i*2,row);
        }
        row.putDouble("X",20);
        film.append(true,8,row);
        row.putBoolean("Riding",true);
        film.append(true,10,row);
        film.time=6;
        var last=FrameHistory.poses(film).getCompound(0);
        h.assertTrue(last.getFloat("Stride")==548 && last.getList("Ahead",10).isEmpty(),"Stalled gait or teleport blended");
        film.time=2;
        var first=FrameHistory.poses(film).getCompound(0);
        h.assertTrue(first.getFloat("Stride")==546 && first.getList("Ahead",10).getCompound(0).getFloat("Stride")==547,
                "Gait changed when rewinding");
        h.assertTrue(film.frames.get(2).get(0).getFloat("Stride")==545,"Playback modified the negative");
        film.time=10;
        h.assertTrue(!FrameHistory.poses(film).getCompound(0).getBoolean("GroundGait"),"Walking on a mount");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void animalHistorySurvivesRestart(GameTestHelper h) {
        var sheep=EntityType.SHEEP.create(h.getLevel());
        sheep.setColor(DyeColor.BLUE);
        var old=new FrameHistory();
        old.age=8;
        old.now=100;
        for (int tick=88;tick<100;tick+=4) {
            sheep.moveTo(4+(tick-88)/4.,65,5,0,0);
            old.animals.observe(sheep,tick);
        }
        var resumed=new FrameHistory();
        PhotoMemory.restore(resumed,100,8,PhotoMemory.snapshot(old));
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        data.putInt("Before",8);
        data.putLong("Taken",100);
        var photo=new Photo(data,0);
        var take=PhotoTake.start(photo,data,false);
        take.area.add(sheep.chunkPosition().toLong());
        take.outside=true;
        take.subject(sheep.getUUID());
        resumed.animals.capture(take,sheep,null);
        photo.time=-7;
        var pose=FrameHistory.poses(photo).getCompound(0);
        h.assertTrue(pose.getUUID("Key").equals(sheep.getUUID()) && pose.getDouble("X")==5 &&
                pose.getInt("Color")==DyeColor.BLUE.getId() && pose.getList("Ahead",10).getCompound(0).getDouble("X")==6,
                "Interrupted sheep motion after restart");
        photo.time=0;
        h.assertTrue(FrameHistory.poses(photo).size()==1,"Expected one sheep at the shutter");
        var strip=new Photo(data.copy(),1);
        strip.data.remove("AnimalTracks");
        strip.end=4;
        AnimalHistory.cut(photo,strip,-8,-4);
        strip.time=2;
        var clipped=FrameHistory.poses(strip).getCompound(0);
        h.assertTrue(clipped.getInt("T")==0 && clipped.getDouble("X")==5+strip.dx &&
                clipped.getList("Ahead",10).getCompound(0).getInt("T")==4,"Rebased animal lost time or position");
        resumed.animals.expire(109,8);
        h.assertTrue(PhotoMemory.snapshot(resumed).getList("AnimalTracks",10).isEmpty(),"Expired history retained");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void portableMotionWindow(GameTestHelper h) {
        try {
            var dir=Files.createTempDirectory(PhotoPort.folder(),"motion");
            byte[] mesh=AvatarData.encode(o->{
                o.writeFloat(1);o.writeFloat(1);
                o.writeShort(1);o.writeShort(1);o.writeShort(1);
                o.writeShort(-1);o.writeByte(0);
                for (int i=0;i<6;i++) o.writeFloat(0);
                o.writeShort(1);
                for (int i=0;i<23;i++) o.writeFloat(0);
                o.writeInt(-1);
            });
            byte[] clip=AvatarData.encode(o->{
                o.writeFloat(2);o.writeBoolean(false);o.writeShort(1);
                o.writeShort(0);o.writeByte(0);o.writeShort(2);
                for (float value:new float[]{0,0,0,0,2,45,0,0}) o.writeFloat(value);
            });
            String id=AvatarData.hash(mesh);
            var clips=new CompoundTag();
            clips.putByteArray("+wave",clip);
            clips.putByteArray("+wink",clip);
            clips.putByteArray("broken",new byte[]{1,2});
            var group=new CompoundTag();
            group.putByteArray("Mesh",mesh);
            group.put("Clips",clips);
            var library=new CompoundTag();
            library.put(id,group);
            library.put("invalid-id",group.copy());
            var tag=new CompoundTag();
            tag.putUUID("Id",UUID.randomUUID());
            tag.put(AvatarData.KEY,library);
            AvatarData.clean(tag);
            library=tag.getCompound(AvatarData.KEY);
            h.assertTrue(library.size()==1 && library.getCompound(id).getCompound("Clips").size()==2,"Damaged extras must be isolated");
            var shutter=new CompoundTag();
            shutter.putUUID("Origin",UUID.randomUUID());
            shutter.putLong("Taken",20000);
            for (String key:List.of("Before","After","End")) {
                shutter.putInt(key,18000);
                tag.putInt(key,18000);
            }
            var takes=new ListTag();
            takes.add(shutter);
            tag.put("Takes",takes);
            var f=new Photo(tag,27);
            var a=new CompoundTag();
            a.putString(AvatarData.RIG,id);
            a.putString(AvatarData.ACTION,"+wave");
            a.putUUID("Key",UUID.randomUUID());
            var b=a.copy();
            b.putUUID("Key",UUID.randomUUID());
            b.putString(AvatarData.ACTION,"+wink");
            // All 180 ten-second boundaries, including both endpoints of the half-hour window.
            for (int t=-18000;t<=18000;t+=2) {
                if (Math.floorMod(t+4,200)>8) continue;
                a.putDouble("X",3+Math.floorMod(t+4,200)*.25);
                a.putInt(AvatarData.AGE,Math.floorMod(t+4,200)+12);
                f.append(true,t,a);
                f.append(true,t,b);
            }
            h.assertTrue(f.avatarBytes==mesh.length+2*clip.length,"Shared rig size grew with the number of actors");
            var saved=PhotoSegments.snapshot(f.data);
            PhotoSegments.pack(dir,saved);
            h.assertTrue(saved.getList("Segments",10).size()==180 && !saved.getCompound(AvatarData.KEY).getCompound(id).contains("Mesh")
                    && f.data.getCompound(AvatarData.KEY).getCompound(id).contains("Mesh"),"Packing mutated the playing photo or lost strips");
            var missing=saved.copy();
            PhotoSegments.expand(dir,saved);
            AvatarData.clean(saved);
            var fresh=new Photo(saved,33);
            h.assertTrue(fresh.frames.firstKey()==-18000 && fresh.frames.lastKey()==18000 && fresh.avatarBytes==f.avatarBytes,
                    "Motion missing after cold load");
            fresh.time=-1;
            var poses=FrameHistory.poses(fresh);
            var wave=poses.getCompound(0).getString(AvatarData.ACTION).equals("+wave")?poses.getCompound(0):poses.getCompound(1);
            var ahead=wave.getList("Ahead",10);
            h.assertTrue(poses.size()==2 && ahead.size()==3 && ahead.getCompound(0).getInt("T")==0 &&
                    ahead.getCompound(0).getString(AvatarData.ACTION).equals("+wave"),"Mixed actors across shutter");
            var strip=new CompoundTag();
            strip.putUUID("Id",UUID.randomUUID());
            var dest=new Photo(strip,54);
            PhotoMotion.edge(fresh,-1,dest,0,library);
            var first=dest.frames.get(0).stream().filter(row->row.getUUID("Key").equals(a.getUUID("Key"))).findFirst().orElseThrow();
            h.assertTrue(first.getInt(AvatarData.AGE)==15 && first.getDouble("X")==3.75 && !first.contains("Ahead"),
                    "Mid-gesture splice lost gesture phase or leaked studio coordinates");
            fresh.append(true,0,a,1);
            var anchor=fresh.frames.get(-2).get(0).copy();
            PhotoMotion.window(fresh,fresh.frames.get(-2).get(0),anchor);
            h.assertTrue(anchor.getList("Ahead",10).isEmpty(),"Retake must break interpolation");
            var cut=new CompoundTag();
            cut.putInt("In",0);cut.putInt("Out",3);
            fresh.list("Cuts").add(cut);
            var other=fresh.frames.get(-2).get(1).copy();
            PhotoMotion.window(fresh,fresh.frames.get(-2).get(1),other);
            h.assertTrue(other.getList("Ahead",10).isEmpty(),"Interpolated over a cut");
            Files.delete(dir.resolve(id+".avatar"));
            PhotoSegments.expand(dir,missing);
            AvatarData.clean(missing);
            h.assertTrue(!missing.contains(AvatarData.KEY) && new Photo(missing,0).frames.size()==f.frames.size(),
                    "Missing model lost world history");
            h.succeed();
        } catch (Exception error) { throw new RuntimeException(error); }
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void portableNegative(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var pos=h.absolutePos(new BlockPos(2,2,2));
        var root=new CompoundTag();
        root.putLong("Center",pos.asLong());
        root.putInt("Before",8);
        var f=m.album.create(root);
        long key=f.key(pos);
        Scene.add(f,sl,key);
        var base=f.terrain.get(key).getCompound("Base");
        var tile=new CompoundTag();
        tile.putString("Name","oob_missing:stairs");
        var palette=new ListTag();
        palette.add(NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
        palette.add(tile);
        int i=(pos.getY()-Scene.LOW)*256+(pos.getZ()&15)*16+(pos.getX()&15);
        base.put("Palette",palette);
        base.putIntArray("Runs",new int[]{0,i,1,1,0,Scene.CELLS-i-1});
        base.remove("Blocks");
        var creature=new CompoundTag();
        var body=new CompoundTag();
        var who=UUID.randomUUID();
        body.putString("id","oob_missing:owl");
        creature.put("Body",body);
        creature.putUUID("Original",who);
        creature.putDouble("X",pos.getX()+.5);
        creature.putDouble("Y",pos.getY()+1);
        creature.putDouble("Z",pos.getZ()+.5);
        f.list("Creatures").add(creature);
        // Scene.add also records loose objects from the column. Compare the whole
        // negative, including their order and the missing creature's original body.
        var negative=f.list("Creatures").copy();
        System.out.println("PHOTO-NEGATIVE entries="+f.list("Creatures").size()+" owl="+f.list("Creatures").indexOf(creature));
        var row=creature.copy();
        row.remove("Body");
        row.putUUID("Key",who);
        row.putUUID("Skin",who);
        row.putBoolean("FilmTrack",true);
        row.putString("Mob","oob_missing:owl");
        f.append(true,-4,row);
        row.putDouble("X",pos.getX()+1.5);
        f.append(true,0,row);
        var item=new CompoundTag();
        item.putString("id","oob_missing:seed");
        item.putByte("Count",(byte)3);
        item.putByte("Slot",(byte)7);
        var nested=new ListTag();
        nested.add(item);
        f.film.inventory(nested);
        h.assertTrue(item.getString("id").equals("abovethememe:film_item") && item.getByte("Slot")==7 &&
                item.getInt(item.contains("count")?"count":"Count")==3,"nested count/slot");
        var art=new CompoundTag();
        art.putByteArray("e/oob_missing:owl",new byte[]{1,2,3});
        root.put(FilmArt.KEY,art);
        FilmArt.clean(root);
        h.assertTrue(!root.contains(FilmArt.KEY),"malformed drawing survived");
        try {
            Scene.validate(f);
            Scene.load(f,m.studio(),key);
            h.assertTrue(m.studio().getBlockState(f.toWorld(pos)).getBlock() instanceof FilmBlock,"missing block was air");
            f.time=-2;
            var poses=FrameHistory.poses(f);
            h.assertTrue(poses.size()==1 && Math.abs(poses.getCompound(0).getDouble("X")-f.toWorld(pos).getX()-1)<.001,
                    "actor was lost or did not interpolate");
            f.time=0;
            h.assertTrue(FrameHistory.poses(f).size()==1,"duplicate at shutter");
            Scene.retire(f,m.studio(),Set.of());
            h.assertTrue(new PhotoContents(root).missing.containsAll(List.of("oob_missing:stairs","oob_missing:owl")),
                    "sleep overwrote unresolved ids");
            Scene.reset(f,m.studio());
            h.assertTrue(f.list("Creatures").equals(negative) && !root.contains("Live"),"reset changed the negative or left active residents");
            tile.putString("Name","minecraft:command_block");
            boolean rejected=false;
            try { Scene.validate(f); } catch (java.io.IOException invalid) { rejected=true; }
            tile.putString("Name","oob_missing:stairs");
            h.assertTrue(rejected,"control block allowed");
        } catch (java.io.IOException ex) { throw new RuntimeException(ex); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void oneBody(GameTestHelper h) {
        var sl=h.getLevel();
        var token=UUID.randomUUID();
        var key=UUID.randomUUID();
        var placed=new BlockPos(3,2,3);
        h.setBlock(placed,com.abovethememe.registry.ModBlocks.MINED_ENTITY_BLOCK.get());
        var block=(com.abovethememe.block.MinedEntityBlockEntity)sl.getBlockEntity(h.absolutePos(placed));
        block.setPlayerName("Lens");
        block.setPlayerUuid(key);
        block.setCapturedPlayerToken(token);
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        data.putLong("Center",block.getBlockPos().asLong());
        var film=new Photo(data,7);
        long k=new ChunkPos(block.getBlockPos()).toLong();
        Scene.add(film,sl,k);
        var base=film.terrain.get(k).getCompound("Base");
        boolean seen=false;
        for (var raw:base.getList("Blocks",10)) {
            var be=(CompoundTag)raw;
            if (!"Lens".equals(be.getString("playerName"))) continue;
            h.assertTrue(!be.hasUUID("capturedPlayerToken") && !be.getBoolean("liveCapturedPlayer")
                    && key.equals(be.getUUID("playerUuid")),"copied the tether or lost the face");
            seen=true;
        }
        h.assertTrue(seen && token.equals(block.getCapturedPlayerToken()),"changed original");
        var water=new ItemStack(Items.WATER_BUCKET);
        var payload=PhotoPort.edit(water);
        payload.putUUID("abovethememe:liquid_player_token",token);
        payload.putUUID("abovethememe:liquid_player_uuid",key);
        payload.putString("abovethememe:liquid_player_name","Lens");
        var entity=new net.minecraft.world.entity.item.ItemEntity(sl,0,0,0,water);
        var copy=Scene.animal(entity,0,0,false);
        h.assertTrue(!copy.toString().contains("liquid_player_")
                && token.equals(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.extractToken(water)),
                "bucket copy or original");
        var change=new CompoundTag();
        change.put("Prev",PhotoPort.save(block));
        var box=new CompoundTag();
        var slots=new ListTag();
        slots.add(payload.copy());
        box.put("Items",slots);
        change.put("Next",box);
        film.append(false,-8,change);
        var stored=film.changes.get(-8).get(0);
        h.assertTrue(!stored.getCompound("Prev").hasUUID("capturedPlayerToken") &&
                !stored.toString().contains("liquid_player_") && change.getCompound("Prev").hasUUID("capturedPlayerToken")
                && slots.getCompound(0).hasUUID("abovethememe:liquid_player_token"),"history changed shared state");
        var live=PhotoPort.save(block);
        film.terrain.get(k).put("Now",live);
        stored.put("Prev",change.get("Prev").copy());
        var reload=new Photo(film.data.copy(),8);
        h.assertTrue(!reload.changes.get(-8).get(0).getCompound("Prev").hasUUID("capturedPlayerToken") &&
                reload.terrain.get(k).getCompound("Now").hasUUID("capturedPlayerToken"),"legacy negative vs live room");
        block.setCapturedPlayerToken(null);
        var owner=new FakePlayer(sl,new GameProfile(key,"Lens"));
        film.append(true,-2,FrameHistory.describe(owner,key,"Lens"));
        owner.setInvisible(true);
        film.append(true,0,FrameHistory.describe(owner,key,"Lens"));
        film.time=0;
        h.assertTrue(FrameHistory.poses(film).isEmpty(),"held an invisible player's previous pose");
        film.time=-2;
        h.assertTrue(FrameHistory.poses(film).size()==1,"lost visible pose before the cut");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void coastingTruck(GameTestHelper h) {
        var sl=h.getLevel();
        for (int x=1;x<=9;x++) for (int z=1;z<=11;z++)
            h.setBlock(new BlockPos(x,1,z),Blocks.STONE);
        var p=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"road"));
        Finger.attach(p,true);
        var at=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5,2,2)));
        var truck=com.abovethememe.registry.ModEntities.DAYUN_TRUCK.get().create(sl);
        truck.moveTo(at.x,at.y,at.z,0,0);
        truck.setOnGround(true);
        sl.addFreshEntity(truck);
        p.moveTo(at.x+2,at.y,at.z+1,0,0);
        truck.beginAmbush(p,0);
        for (int i=0;i<21;i++) truck.tick();
        var speed=truck.getDeltaMovement().z;
        var tick=truck.getStateTicks();
        Finger.touch(p,truck.getId());
        h.assertTrue(Finger.remaining(truck,5)==240 && speed>1.5,"Failed to press a moving truck");
        var cow=h.spawn(EntityType.COW,new BlockPos(5,2,6));
        cow.setNoAi(true);
        cow.setDeltaMovement(Vec3.ZERO);
        p.moveTo(at.x-2,at.y,at.z,0,0);
        var start=truck.position();
        truck.tick();
        h.assertTrue(Math.abs(truck.getZ()-start.z-speed)<.001 && truck.getDeltaMovement().z<speed,
                "Did not retain first displacement or slow down");
        h.assertTrue(cow.getDeltaMovement().z>0 &&
                !com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(cow).orElseThrow().is2d(),
                "Coasting should push without flattening");
        for (int x=3;x<=7;x++) for (int y=2;y<=5;y++) h.setBlock(new BlockPos(x,y,9),Blocks.STONE);
        for (int i=0;i<12;i++) truck.tick();
        h.assertTrue(truck.getStateTicks()==tick && truck.getYRot()==0 && truck.getDeltaMovement().horizontalDistanceSqr()<.0001
                && truck.getZ()<at.z+7,"Pursuit continued or truck passed through wall");
        truck.getPersistentData().putLong("Nietzsche5",sl.getGameTime());
        truck.tick();
        h.assertTrue(truck.getStateTicks()==tick+1,"No recovery");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void handAndBurden(GameTestHelper h) {
        var sl=h.getLevel();
        var p=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"patient"));
        p.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,2,4))));
        Finger.attach(p,true);
        var cap=com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(p).orElseThrow();
        var event=new net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish(p,
                new ItemStack(Items.APPLE),0,ItemStack.EMPTY);
        com.abovethememe.core.authorbrush.FingerWriterGameTest.bitter(sl,p,80);
        p.getFoodData().setSaturation(6);
        com.abovethememe.core.bitter.BitterPotatoManager.onFoodEaten(event);
        h.assertTrue(p.getFoodData().getSaturationLevel()==3,"Missing unpressed control");
        Finger.touch(p,-1);
        com.abovethememe.core.bitter.BitterPotatoManager.onFoodEaten(event);
        h.assertTrue(p.getFoodData().getSaturationLevel()==3 && Finger.paused(p,4),"Food still affected");
        com.abovethememe.core.authorbrush.FingerWriterGameTest.bitter(sl,p,20);
        h.assertTrue(Finger.paused(p,4) && cap.getProgress()==20,"Brush did not write through");
        p.getPersistentData().putLong("Nietzsche4",sl.getGameTime());
        h.assertTrue(!Finger.paused(p,4) && cap.getProgress()==20,"Old burden restored");
        Finger.touch(p,-1);
        var focus=new com.abovethememe.core.conceptknife.RuleLayer.Focus(p,0,p,null,ItemStack.EMPTY);
        var paper=new com.abovethememe.core.bitter.GriefRules().cut(focus,"heart");
        h.assertTrue(!paper.isEmpty() && !cap.isAfflicted(),"Could not sever under pressure");
        p.getPersistentData().putLong("Nietzsche4",sl.getGameTime());
        h.assertTrue(!Finger.paused(p,4) && cap.getProgress()==0,"Cured root restored");
        Finger.touch(p,-1);
        com.abovethememe.core.authorbrush.FingerWriterGameTest.bitter(sl,p,100);
        com.abovethememe.core.bitter.BitterPotatoManager.onFoodEaten(event);
        h.assertTrue(cap.isFullyTransformed() && !Finger.paused(p,4) && p.getFoodData().getSaturationLevel()==1.5,
                "Completed condition did not return immediately");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void borrowedFace(GameTestHelper h) {
        var sl=h.getLevel();
        var skin=UUID.randomUUID();
        var real=new FakePlayer(sl,new GameProfile(skin,"Guest"));
        var imp=com.abovethememe.registry.ModEntities.IMPOSTOR.get().create(sl);
        imp.setMimicIdentity(skin,"Guest",new ItemStack(Items.APPLE));
        imp.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
        var lens=new PhotoLens(new Vec3(7,75.6,6),0,0,.7,16./9);
        imp.moveTo(7.5,74,10,180,0);
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        lens.save(data);
        var f=new Photo(data,3);
        var body=Scene.animal(imp,0,0,true);
        f.list("Creatures").add(body);
        var room=Photos.current.studio();
        var view=new PhotoPortrait(f,room).capture(true).getCompound(0);
        h.assertTrue(view.getUUID("Key").equals(imp.getUUID()) && skin.equals(view.getUUID("Skin"))
                && !view.contains("Mob") && view.getString("Name").equals("Guest")
                && view.getString("WearHEAD").equals("minecraft:iron_helmet")
                && view.getString("Hand").equals("minecraft:apple") && f.loaded.isEmpty(),"Dormant face changed");
        body.remove("Look");
        var legacy=new PhotoPortrait(f,room).capture(true).getCompound(0);
        h.assertTrue(!legacy.contains("Mob") && skin.equals(legacy.getUUID("Skin"))
                && legacy.getString("Hand").equals("minecraft:apple"),"Older negative lost its borrowed face");
        f.append(true,-30,FrameHistory.describe(real,skin,"Guest"));
        f.append(true,-30,PhotoFace.record(imp));
        imp.getPersistentData().putLong("Nietzsche5",sl.getGameTime()+10);
        var reveal=PhotoFace.record(imp);
        h.assertTrue(reveal.getBoolean("Revealed") && reveal.getString("Shape").equals("minecraft:player")
                && !imp.isExposed(),"Finger did not record a temporary change");
        f.append(true,-20,reveal);
        imp.getPersistentData().remove("Nietzsche5");
        h.assertTrue(!PhotoFace.record(imp).contains("Mob"),"Finger permanently exposed the role");
        imp.setMobDisguise("minecraft:cow","cow");
        f.append(true,-10,PhotoFace.record(imp));
        f.time=-10;
        h.assertTrue(FrameHistory.poses(f).getCompound(0).getString("Mob").equals("minecraft:cow"),"Animal face leaked");
        f.time=-30;
        var actors=FrameHistory.poses(f);
        var a=actors.getCompound(0);
        var b=actors.getCompound(1);
        h.assertTrue(actors.size()==2 && !a.getUUID("Key").equals(b.getUUID("Key")) &&
                skin.equals(a.getUUID("Skin")) && skin.equals(b.getUUID("Skin")) && !a.contains("Mob") && !b.contains("Mob"),
                "Shared face merged independent paths or rewrote history");
        f.time=-20;
        h.assertTrue(FrameHistory.poses(f).getCompound(0).getBoolean("Revealed"),"Past suppression did not survive rewind");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void fixedPerformance(GameTestHelper h) {
        var actor=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"replay"));
        actor.moveTo(4.5,74,4.5,20,-15);
        actor.setYHeadRot(50);
        actor.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET));
        actor.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.TORCH));
        var data=new CompoundTag();
        data.putUUID("Id",UUID.randomUUID());
        var f=new Photo(data,2);
        f.append(true,0,FrameHistory.describe(actor,actor.getUUID(),"replay"));
        actor.moveTo(7.5,74,5,90,30);
        actor.setYHeadRot(105);
        actor.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
        f.append(true,2,FrameHistory.describe(actor,actor.getUUID(),"replay"));
        f.time=2;
        var last=FrameHistory.poses(f).getCompound(0);
        h.assertTrue(last.getFloat("Yaw")==105 && !last.contains("WearHEAD"),"Scrub mixed adjacent frames");
        f.time=0;
        f.edited.add(new BlockPos(4,74,4).asLong());
        var first=FrameHistory.poses(f).getCompound(0);
        h.assertTrue(first.getDouble("X")==f.dx+4.5 && first.getFloat("Yaw")==50 &&
                first.getString("WearHEAD").equals("minecraft:golden_helmet") &&
                first.getString("WearOFFHAND").equals("minecraft:torch"),"Head, gear or position did not rewind");
        first.putFloat("Yaw",0);
        f.commit();
        var reopened=new Photo(data.copy(),4);
        var replay=FrameHistory.poses(reopened).getCompound(0);
        h.assertTrue(replay.getDouble("X")==reopened.dx+4.5 && replay.getFloat("Yaw")==50,
                "Viewer or island placement changed the original performance");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=120)
    public static void separateShutters(GameTestHelper h) {
        var sl=h.getLevel();
        var one=UUID.randomUUID();
        var two=UUID.randomUUID();
        var first=new CompoundTag();
        var center=h.absolutePos(new BlockPos(4,2,4));
        first.putLong("Center",center.asLong());
        first.putUUID("Origin",one);
        first.putInt("Before",18000);
        first.putInt("After",0);
        try {
            var dir=Files.createTempDirectory(PhotoPort.folder(),"shutters");
            var album=new Album(dir);
            var f=album.create(first);
            var base=PhotoTake.start(f,first,false);
            long key=f.key(center);
            base.add(sl,key,0);
            var old=f.terrain.get(key);
            f.edited.add(center.asLong());
            var extra=first.copy();
            extra.putUUID("Origin",two);
            extra.putInt("Before",3600);
            extra.putInt("After",9600);
            var take=PhotoTake.start(f,extra,true);
            var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"latecomer"));
            actor.moveTo(center.getX(),center.getY(),center.getZ(),0,0);
            take.subject(actor.getUUID());
            take.add(sl,key,0);
            var history=new FrameHistory();
            history.now=25000;
            var row=FrameHistory.describe(actor,actor.getUUID(),"latecomer");
            for (int t:new int[]{21399,21400,25000}) history.history.add(new FrameHistory.Record(t,key,true,row));
            history.history.add(new FrameHistory.Record(24900,key,false,new CompoundTag()));
            history.footstep(actor.getUUID(),22000,key+1);
            history.footstep(UUID.randomUUID(),24000,key+2);
            history.collect(take,sl);
            h.assertTrue(f.terrain.get(key)==old && f.terrain.size()==2 && take.owns(key+1) && !take.owns(key) &&
                    f.changes.isEmpty() && f.frames.keySet().equals(Set.of(-3600,0)),"Append replaced old scenery or used the wrong trail");
            history.tick(sl,List.of(take));
            h.assertTrue(f.before()==18000 && f.after()==9600 && f.end==1 && base.end==0,"Independent windows moved together");
            album.close();
            var reopened=new Album(dir);
            reopened.open();
            reopened.resume(one);
            h.assertTrue(reopened.active.isEmpty(),"The wrong world continued a delayed exposure");
            reopened.resume(two);
            var shot=reopened.active.get(f.id);
            h.assertTrue(shot!=null && shot.takes.size()==2 && shot.takes.get(1).end==1 && shot.edited.contains(center.asLong()),
                    "The supplement lost its cursor or a local edit on reload");
            var held=PhotoCatalog.paper(f.card());
            h.assertTrue(PhotoActions.appendTarget(reopened,f.id,held,24)==shot &&
                    PhotoActions.appendTarget(reopened,f.id,ItemStack.EMPTY,24)==null,"Wrong exposure after reload or hand swap");
            shot.suppressed=25;
            h.assertTrue(PhotoActions.appendTarget(reopened,f.id,held,24)==null &&
                    PhotoActions.appendTarget(reopened,f.id,held,25)==shot,"Late image bypassed pressure");
            shot.suppressed=0;
            var exported=PhotoPort.read(reopened.export(shot));
            h.assertTrue(!exported.contains("Takes") && !exported.contains("Origin") && exported.getInt("After")==1,
                    "Portable copy included a live recorder");
            reopened.close();
        } catch (Exception e) { throw new RuntimeException(e); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=120)
    public static void albumPackages(GameTestHelper h) {
        try {
            var dir=Files.createTempDirectory(PhotoPort.folder(),"imports");
            var data=new CompoundTag();
            data.putUUID("Id",UUID.randomUUID());
            data.putString("Title","Same name");
            data.putString("Format","OOB_PHOTO_1");
            data.putString("Version",PhotoPort.VERSION);
            data.putBoolean("Ordinary",true);
            var album=new Album(dir);
            var cut=new CompoundTag();
            cut.putInt("In",2);
            cut.putInt("Out",4);
            var cuts=new ListTag();
            cuts.add(cut);
            data.put("Cuts",cuts);
            Album.write(dir.resolve("first.oobphoto"),data);
            album.open();
            var id=data.getUUID("Id");
            h.assertTrue(album.get(id)!=null,"First import failed");
            data.putUUID("Id",UUID.randomUUID());
            Album.write(dir.resolve("copy.oobphoto"),data);
            h.assertTrue(!album.scan() && album.active.size()==1,"Duplicate content reset the original progress");
            data.putUUID("Id",id);
            data.putLong("Day",5);
            Album.write(dir.resolve("same-title.oobphoto"),data);
            h.assertTrue(album.scan() && album.active.size()==2 && album.get(id).data.getLong("Day")==0,"Different takes collided");
            var missing=UUID.randomUUID();
            data.putUUID("Id",missing);
            var row=new CompoundTag();
            row.putString("Hand","oob_missing:test");
            row.putUUID("Key",UUID.randomUUID());
            row.putUUID("Skin",UUID.randomUUID());
            var frames=new ListTag();
            frames.add(row);
            data.put("Frames",frames);
            var path=dir.resolve("orphan.oobphoto");
            Album.write(path,data);
            h.assertTrue(album.scan() && album.get(missing)!=null && album.pending(missing)==null
                    && PhotoPort.read(path).equals(data),"Missing registry entry lost its package");
            album.close();
            // Simulate a library created before import-time cut lists were retained.
            var base=dir.resolve("library");
            var old=PhotoPort.read(base.resolve(id+".nbt"));
            old.remove("InitialCuts");
            old.remove("Cuts");
            Album.write(base.resolve(id+".nbt"),old);
            var meta=PhotoPort.read(base.resolve(id+".card"));
            meta.remove("EditionSaved");
            Album.write(base.resolve(id+".card"),meta);
            var next=new Album(dir);
            next.open();
            h.assertTrue(next.active.isEmpty() && next.get(id)!=null && next.get(missing)!=null,"Reopening the library duplicated a package");
            var legacy=next.get(id);
            h.assertTrue(!PhotoReel.gap(legacy,3),"Migration overwrote the current edition");
            Scene.reset(legacy,h.getLevel());
            h.assertTrue(PhotoReel.gap(legacy,3),"Missing baseline from earlier release");
            next.close();
            h.assertTrue(PhotoPort.read(base.resolve(id+".nbt")).contains("InitialCuts"),"Recovered edition was not saved");
        } catch (Exception e) { throw new RuntimeException(e); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void sharedStrips(GameTestHelper h) {
        try {
            var dir=Files.createTempDirectory(PhotoPort.folder(),"strips");
            var lib=new Album(dir);
            UUID source=UUID.randomUUID();
            var ids=new ArrayList<UUID>();
            var actor=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"recorder"));
            var row=FrameHistory.describe(actor,actor.getUUID(),"recorder");
            for (int shutter:new int[]{20000,26000}) {
                var settings=new CompoundTag();
                settings.putUUID("Origin",source);
                settings.putLong("Taken",shutter);
                settings.putInt("Before",18000);
                settings.putBoolean("Ordinary",true);
                var f=lib.create(settings);
                ids.add(f.id);
                PhotoTake.start(f,settings,false);
                for (int tick:new int[]{16000,16198}) f.append(true,tick-shutter,row);
                PhotoCues.append(f,16000-shutter,PhotoCues.at("Burst",Vec3.ZERO),0);
            }
            lib.close();
            try (var files=Files.list(dir.resolve("segments"))) {
                h.assertTrue(files.count()==2,"Expected one shared pose segment and one shared cue segment");
            }
            var next=new Album(dir);
            next.open();
            int i=0;
            for (UUID id:ids) {
                var f=next.get(id);
                int t=i++==0?-4000:-10000;
                h.assertTrue(f!=null && f.frames.keySet().equals(Set.of(t,t+198)),"Local cursor offsets were lost");
                h.assertTrue(f.cues.size()==1 && f.cues.containsKey(t),"Cues failed to expand from the shared segment");
                var portable=PhotoPort.read(next.export(f));
                h.assertTrue(portable.getList("Cues",10).size()==1,"Export dropped cues");
                h.assertTrue(!portable.contains("Segments") && portable.getList("Frames",10).size()==2,
                        "A reference to the server library leaked into the package");
            }
            next.close();
        } catch (Exception e) { throw new RuntimeException(e); }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=180)
    public static void emptyViews(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var base=h.absolutePos(new BlockPos(3,2,3));
        var box=base.east(2);
        sl.setBlockAndUpdate(box,Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity)sl.getBlockEntity(box)).setItem(0,new ItemStack(Items.APPLE));
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"landscape"));
        actor.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,-90);
        actor.getPersistentData().putInt("OobBefore",0);
        actor.getPersistentData().putInt("OobAfter",0);
        var sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(actor.getX(),actor.getY(),actor.getZ(),0,0);
        sheep.setNoAi(true);
        sl.addFreshEntity(sheep);
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        var lens=new PhotoLens(actor.getEyePosition(),0,-90,.5,1);
        // Changing the live TOML repeatedly in a tick races the loader's asynchronous config watcher.
        var shots=new ArrayList<Photo>();
        for (int radius:new int[]{1,2,0}) {
            var old=new HashSet<>(m.album.active.keySet());
            m.shoot(actor,camera,false,null,null,lens,new Photos.Defaults(0,0,radius));
            var f=m.album.active.values().stream().filter(p->!old.contains(p.id)).findFirst().orElseThrow();
            shots.add(f);
            h.assertTrue(f.subjects.contains(sheep.getUUID()) && f.loaded.isEmpty() && !sheep.isRemoved() &&
                    FrameHistory.poses(f).stream().anyMatch(t -> ((CompoundTag)t).getUUID("Key").equals(sheep.getUUID())),
                     "Empty view removed a background animal or started ticking the world");
        }
        h.assertTrue(shots.get(0).terrain.size()==9 && shots.get(1).terrain.size()==25 && shots.get(2).terrain.size()==1,
                "Empty capture radius leaked into earlier photographs");
        var original=shots.get(0);
        Scene.load(original,m.studio(),original.key(base));
        Scene.load(original,m.studio(),original.key(box));
        var copied=(ChestBlockEntity)m.studio().getBlockEntity(original.toWorld(box));
        h.assertTrue(copied!=null && copied.getItem(0).is(Items.APPLE) && original.residents.values().stream()
                .noneMatch(e->e.getType()==EntityType.SHEEP) && !sheep.isRemoved(),"No sheep or usable chest behind the lens");
        Scene.retire(original,m.studio(),Set.of());
        actor.moveTo(base.getX()+.5,base.getY(),base.getZ()-2.5,0,0);
        var old=new HashSet<>(m.album.active.keySet());
        m.shoot(actor,camera,false,null,null,new PhotoLens(actor.getEyePosition(),0,12,.2,1));
        var closeup=m.album.active.values().stream().filter(k->!old.contains(k.id)).findFirst().orElseThrow();
        h.assertTrue(!sheep.isRemoved() && closeup.subjects.contains(sheep.getUUID()) && closeup.terrain.size()==1 &&
                original.terrain.size()==9,"A subject inherited the empty view radius or changed the first print");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=120)
    public static void followPigBeyondLens(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var base=h.absolutePos(new BlockPos(5,2,5));
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"observer"));
        actor.moveTo(base.getX()+.5,base.getY(),base.getZ()-2.5,0,0);
        actor.getPersistentData().putInt("OobBefore",0);
        actor.getPersistentData().putInt("OobAfter",1);
        var pig=EntityType.PIG.create(sl);
        pig.setNoAi(true);
        double x=base.getX()+.5;
        pig.moveTo(x,base.getY(),base.getZ()+.5,0,0);
        sl.addFreshEntity(pig);
        var id=pig.getUUID();
        var lens=new PhotoLens(actor.getEyePosition(),0,14,.2,1);
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        m.shoot(actor,camera,false,null,null,lens);
        var f=m.album.active.values().stream().filter(k->k.subjects.contains(id)).findFirst().orElseThrow();
        h.assertTrue(sl.getEntity(id)==pig && f.terrain.size()==1 && f.loaded.isEmpty(),"Pig left source world");
        h.assertTrue("record".equals(f.card().getString("Mode")) && !PhotoActions.sealing(camera),"Record default");
        rename(h,actor,f,"猪探险");
        checkPig(h,f,id,0,x);
        var expected=new HashSet<Long>();
        expected.add(pig.chunkPosition().toLong());
        // Keep the pig away from the neighbouring arena's entity cleanup.
        // The offset may be outside the randomized game-test arena's loaded columns.
        // Load the destination before moving, as a player accompanying the pig would.
        sl.getChunkAt(base.offset(16,0,-16));
        pig.moveTo(x+16,base.getY(),base.getZ()-15.5,0,0);
        expected.add(pig.chunkPosition().toLong());
        h.runAfterDelay(6,()->{
            h.assertTrue(f.terrain.containsKey(pig.chunkPosition().toLong()) && f.loaded.isEmpty(),
                    "Pig did not extend the sleeping photo: end="+f.end+" removed="+pig.isRemoved()+
                            " position="+pig.chunkPosition()+" terrain="+f.terrain.keySet()+" loaded="+f.loaded.size());
            checkPig(h,f,id,4,x+16);
            f.commit();
            var resumed=new Photo(f.data.copy(),15);
            sl.getChunkAt(base.offset(17,0,-16));
            pig.moveTo(x+17,base.getY(),base.getZ()-15.5,0,0);
            // A randomly located arena can place the last step on a third column.
            expected.add(pig.chunkPosition().toLong());
            var restored=resumed.takes.get(0);
            for (int i=0;i<4;i++) new FrameHistory().tick(sl,List.of(restored));
            checkPig(h,resumed,id,8,x+17);
            try {
                var file=m.album.export(resumed);
                var notice=FilmLink.exportMessage(file);
                h.assertTrue(notice.contains(file.getFileName().toString()) && notice.endsWith(FilmLink.fileSize(Files.size(file)))
                        && FilmLink.fileSize(1576926).equals("1.58 MB") && FilmLink.fileSize(240425).equals("240.4 KB")
                        && FilmLink.fileSize(999).equals("999 B"),"wrong exported size");
                var imported=new Photo(PhotoPort.read(file),16);
                h.assertTrue("猪探险".equals(imported.card().getString("Title")),"Lost recorded photo name");
                checkPig(h,imported,id,8,x+17);
                checkPig(h,imported,id,0,x);
                h.assertTrue(expected.size()>=2 && imported.terrain.keySet().equals(expected) && imported.takes.isEmpty(),
                        "Incomplete portable footprint: expected "+expected+" got "+imported.terrain.keySet());
            } catch (Exception e) { throw new RuntimeException(e); }
            m.seek(f,0);
            m.release(actor,f,actor.position(),false);
            h.assertTrue(sl.getEntity(id)==pig && f.subjects.size()==1,"Paper duplicated an outside animal");
            pig.discard();
            h.succeed();
        });
    }
    private static void rename(GameTestHelper h,FakePlayer p,Photo f,String title) {
        var paper=PhotoCatalog.paper(f.card());
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,paper);
        var request=new CompoundTag();
        request.putUUID("Id",f.id);
        request.putString("Title"," "+title+" ");
        PhotoActions.request(p,"rename",request);
        paper.getItem().inventoryTick(paper,p.level(),p,0,false);
        h.assertTrue(title.equals(f.card().getString("Title")) && title.equals(paper.getHoverName().getString()),
                "Photo title did not reach held paper");
    }
    private static void checkPig(GameTestHelper h,Photo f,UUID id,int tick,double x) {
        f.time=tick;
        var rows=FrameHistory.poses(f).stream().map(t->(CompoundTag)t)
                .filter(r->id.equals(r.getUUID("Key"))).toList();
        h.assertTrue(rows.size()==1 && rows.get(0).getDouble("X")==x+f.dx,"Wrong pig pose at "+tick);
    }

    @GameTest(template="arena",timeoutTicks=200)
    public static void cutScene(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        h.assertTrue(m!=null && m.studio()!=null,"Missing studio or recorder");
        // Only the sheep's chunk exists in this photo. Keep its north wall inside that chunk
        // even when the GameTest origin puts the sheep exactly on the north boundary.
        var origin=h.absolutePos(new BlockPos(5,2,5));
        var base=(origin.getZ()&15)==0?origin.south():origin;
        var spot=base.offset((base.getX()&15)==15?-1:1,0,0);
        sl.setBlockAndUpdate(spot,Blocks.CHEST.defaultBlockState());
        var original=(ChestBlockEntity)sl.getBlockEntity(spot);
        original.setItem(0,new ItemStack(Items.DIAMOND,3));
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"photographer"));
        actor.moveTo(base.getX()+.5,base.getY(),base.getZ()-2.5,0,0);
        var sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        sheep.setNoAi(true);
        sl.addFreshEntity(sheep);
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,camera);
        var choice=new CompoundTag();
        choice.putBoolean("Seal",true);
        PhotoActions.request(actor,"mode",choice);
        h.assertTrue(PhotoActions.sealing(camera.copy()) && !PhotoActions.sealing(new ItemStack(ModItems.MEMORY_CAMERA.get())),
                "Mode is not attached to one camera");
        m.shoot(actor,camera,false,null);
        var f=m.album.active.values().stream().filter(p->p.subjects.contains(sheep.getUUID())).findFirst().orElseThrow();
        h.assertTrue("seal".equals(f.card().getString("Mode")),"Sealed print missing mode");
        rename(h,actor,f,"封印的小羊");
        choice.putBoolean("Seal",false);
        PhotoActions.request(actor,"mode",choice);
        h.assertTrue(!PhotoActions.sealing(camera) && "seal".equals(f.card().getString("Mode")),"Changing mode changed a print");
        h.assertTrue(sheep.isRemoved() && f.terrain.size()==1,"Shutter did not take exactly the visible sheep's chunk");
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).size()==1 && f.loaded.isEmpty(),
                "Dormant sheep missing in preview or viewing forced a chunk load");
        Scene.load(f,m.studio(),f.key(spot));
        h.assertTrue(f.terrain.containsKey(f.key(base.north())),"Occluder outside the captured chunk");
        var screen=f.toWorld(base.north());
        for (int i=0;i<3;i++) m.studio().setBlockAndUpdate(screen.above(i),Blocks.STONE.defaultBlockState());
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).isEmpty(),"Saw the sheep through a wall");
        for (int i=0;i<3;i++) m.studio().setBlockAndUpdate(screen.above(i),Blocks.AIR.defaultBlockState());
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).size()==1,"Removing the wall did not reveal the sheep");
        PhotoPortrait.print(f,m.studio());
        h.assertTrue(PhotoPortrait.display(f,m.studio()).size()==1,"Could not seal a portrait");
        var chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(spot));
        h.assertTrue(chest!=null && chest.getItem(0).getCount()==3,"Chest data did not survive the move");
        chest.removeItem(0,3);
        h.assertTrue(f.edited.contains(spot.asLong()),"Removing a stack without a click was not protected");
        f.data.putInt("Before",20);
        var row=new CompoundTag();
        row.putUUID("Key",actor.getUUID());
        row.putUUID("Skin",actor.getUUID());
        row.putString("Name","photographer");
        row.putDouble("Y",base.getY());
        row.putDouble("X",base.getX());
        f.append(true,-10,row);
        var change=new CompoundTag();
        change.putLong("Pos",spot.asLong());
        change.put("From",NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
        change.put("To",NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState()));
        f.append(false,-5,change);
        m.seek(f,-10);
        h.assertTrue(FrameHistory.poses(f).size()==1 && chest.isEmpty(),"Scrub rewrote edits or lost the actor");
        m.reset(f);
        chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(spot));
        h.assertTrue(chest.getItem(0).getCount()==3 && original.getItem(0).getCount()==3,"Reset damaged the source");
        h.assertTrue(!f.data.contains("Portrait"),"Reset kept a sealed portrait");
        h.assertTrue(f.time==0 && !f.playing && f.edited.isEmpty(),"Bad reset cursor");
        var scheduled=f.toWorld(spot).above();
        m.studio().scheduleTick(scheduled,Blocks.STONE,50);
        m.studio().scheduleTick(scheduled,net.minecraft.world.level.material.Fluids.WATER,60);
        Scene.retire(f,m.studio(),Set.of());
        h.assertTrue(f.loaded.isEmpty() && f.list("Live").stream().filter(t -> ((CompoundTag)t).getBoolean("Captured")).count()==1,
                "Bad sleep. Live="+f.list("Live").size()+" Captured="+f.list("Creatures").size()+" Loaded="+f.loaded.size()+" Residents="+f.residents.size());
        Scene.load(f,m.studio(),f.key(spot));
        h.assertTrue(m.studio().getBlockTicks().hasScheduledTick(scheduled,Blocks.STONE) &&
                m.studio().getFluidTicks().hasScheduledTick(scheduled,net.minecraft.world.level.material.Fluids.WATER),
                "Sleeping lost scheduled ticks");
        m.seek(f,-10);
        Scene.store(f,m.studio());
        try {
            var file=m.album.export(f);
            var root=Files.createTempDirectory(file.getParent(),"other-instance");
            var other=new Album(root);
            var imported=PhotoPort.read(file);
            Scene.validate(new Photo(imported,1));
            Files.copy(file,root.resolve(file.getFileName()));
            other.open();
            Photo x=other.get(imported.getUUID("Id"));
            h.assertTrue(x!=null && !x.id.equals(f.id) && x.frames.containsKey(-10),"Independent import failed");
            h.assertTrue("封印的小羊".equals(x.card().getString("Title")),"Lost sealed photo name");
            h.assertTrue(x.time==0 && x.terrain.get(x.key(spot)).getInt("BaseTime")==-10,"Lost source cursor in transit");
            // The studio permits timeline writes only on the current album's real islands.
            // A fixed slot may be occupied by an unrelated test, or still hold a prior run's blocks.
            x=m.album.create(x.data.copy());
            Scene.load(x,m.studio(),x.key(spot));
            h.assertTrue(m.studio().getBlockState(x.toWorld(spot)).is(Blocks.CHEST),"Copy started at wrong point of recording");
            Scene.retire(x,m.studio(),Set.of());
            other.close();
        } catch (Exception e) { throw new RuntimeException(e); }
        m.seek(f,0);
        int oldCount=f.subjects.size();
        m.release(actor,f,actor.position(),true);
        h.assertTrue(f.subjects.size()==oldCount+1,"Released animal no longer contributes to its own developing photo");
        h.assertTrue(f.list("Live").stream().noneMatch(t -> ((CompoundTag)t).getBoolean("Captured")),"Release duplicated captives");
        Scene.beginVisit(f,m.studio());
        Scene.load(f,m.studio(),f.key(base));
        h.assertTrue(f.residents.values().stream().noneMatch(e -> e.getPersistentData().getBoolean("OobInFrame")),
                "Re-entry recaptured a released sheep");
        Scene.retire(f,m.studio(),Set.of());
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=80)
    public static void exposureWindow(GameTestHelper h) {
        var sl=h.getLevel();
        var tag=new CompoundTag();
        tag.putUUID("Id",UUID.randomUUID());
        var spot=h.absolutePos(new BlockPos(3,1,3));
        tag.putLong("Center",spot.asLong());
        tag.putInt("Before",18000);
        Photo f=new Photo(tag,22);
        var past=new FrameHistory();
        past.now=24000;
        var who=UUID.randomUUID();
        f.subject(who);
        long key=f.key(spot);
        past.footstep(who,6000,key);
        past.footstep(who,5999,key+1);
        past.footstep(UUID.randomUUID(),20000,key+2);
        for (int t:new int[]{5999,6000,23999,24001}) past.history.add(new FrameHistory.Record(t,key,false,new CompoundTag()));
        past.age=18000;
        var resumed=new FrameHistory();
        PhotoMemory.restore(resumed,past.now,18000,PhotoMemory.snapshot(past));
        h.assertTrue(resumed.age==18000 && resumed.history.size()==2,"Restart changed the history window");
        resumed.collect(f,sl);
        h.assertTrue(f.terrain.size()==1 && f.terrain.containsKey(key),"The past leaked an expired or unrelated trail");
        h.assertTrue(f.changes.keySet().equals(Set.of(-18000,-1)),"Wrong capture interval");
        var empty=tag.copy();
        empty.remove("Chunks");
        empty.remove("Changes");
        empty.putInt("Before",0);
        var still=new Photo(empty,23);
        past.footstep(who,24000,key+3);
        past.collect(still,sl);
        h.assertTrue(still.terrain.isEmpty(),"An instant photo acquired a neighbouring footprint");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void reelAndMounts(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var at=h.absolutePos(new BlockPos(4,2,4));
        sl.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        var tag=new CompoundTag();
        tag.putLong("Center",at.asLong());
        tag.putInt("Before",200);
        tag.putInt("End",100);
        tag.putInt("After",100);
        var f=m.album.create(tag);
        Scene.add(f,sl,f.key(at));
        var event=new CompoundTag();
        event.putLong("Pos",at.asLong());
        event.put("From",NbtUtils.writeBlockState(Blocks.DIRT.defaultBlockState()));
        event.put("To",NbtUtils.writeBlockState(Blocks.STONE.defaultBlockState()));
        f.append(false,-40,event);
        var owner=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"editor"));
        var row=FrameHistory.describe(owner,owner.getUUID(),"editor");
        for (int t:new int[]{-130,-90,-40,-10,44}) f.append(true,t,row);
        var cut=PhotoReel.cut(f,-100,-10);
        h.assertTrue(!cut.isEmpty() && PhotoReel.gap(f,-40) && !PhotoReel.gap(f,-110),"Incorrect cut");
        h.assertTrue(PhotoReel.cut(f,-75,-35).isEmpty(),"Cut the same moment twice");
        h.assertTrue(PhotoReel.cut(f,-15,-15).isEmpty(),"Zero-length strip");
        f.time=-10;
        h.assertTrue(PhotoPortrait.display(f,m.studio()).isEmpty(),"The wall still displayed a cut frame");
        f.time=-9;
        h.assertTrue(FrameHistory.poses(f).isEmpty(),"Last cut pose leaked across the white edge");
        f.time=45;
        h.assertTrue(FrameHistory.poses(f).size()==1,"Post-cut frame was not held normally");
        f.time=0;
        var clip=m.album.get(PhotoPort.tag(cut).getUUID("OobWindowId"));
        h.assertTrue(clip.before()==0 && clip.end==90 && clip.frames.keySet().equals(Set.of(10,60,90)) &&
                clip.changes.keySet().equals(Set.of(60)),"Out-of-range events leaked into clip");
        Scene.load(clip,m.studio(),clip.key(at));
        h.assertTrue(m.studio().getBlockState(clip.toWorld(at)).is(Blocks.DIRT),"Clip did not start before the change");
        m.seek(clip,60);
        h.assertTrue(m.studio().getBlockState(clip.toWorld(at)).is(Blocks.STONE),"Clip did not reproduce the change");
        var rules=new PhotoCuts();
        var map=new ItemStack(Items.MAP);
        var item=new com.abovethememe.core.conceptknife.RuleLayer.Focus(owner,0,null,null,map);
        h.assertTrue(rules.apply(item,cut,"strip") && clip.id.equals(PhotoCatalog.id(map)),"Failed to paste to map");
        var paper=rules.cut(item,"hold");
        h.assertTrue(!paper.isEmpty() && PhotoCatalog.id(map)==null,"Map retained detached entrance");
        var block=new com.abovethememe.core.conceptknife.RuleLayer.Focus(owner,
                com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_BLOCK,null,at,ItemStack.EMPTY);
        h.assertTrue(rules.apply(block,paper,"hold") && clip.id.equals(PhotoMounts.lookup(sl,at)),"Block did not inherit");
        sl.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        h.assertTrue(PhotoMounts.lookup(sl,at)==null,"Broken block left a portal");
        Scene.reset(f,m.studio());
        h.assertTrue(!PhotoReel.gap(f,-40) && clip.frames.size()==3,"Reset touched the independent reel");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void naturalSites(GameTestHelper h) {
        var sl=h.getLevel();
        var origin=h.absolutePos(new BlockPos(1,1,1));
        for (var name:List.of("photo_studio","silent_site")) {
            var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("abovethememe",name);
            var registry=sl.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
            h.assertTrue(registry.containsKey(id),"Unregistered site "+name);
            var template=sl.getStructureManager().get(id).orElseThrow();
            h.assertTrue(template.placeInWorld(sl,origin,origin,new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                    sl.getRandom(),2),"Could not place "+name);
            boolean studio=name.equals("photo_studio");
            var pos=studio?origin.offset(2,3,7):origin.offset(5,3,5);
            var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)sl.getBlockEntity(pos);
            h.assertTrue(barrel!=null && barrel.hasCustomName(),"Missing named exhibit");
            PhotoSites.prepare(sl,barrel,false);
            var state=barrel.getPersistentData();
            var tag=studio?"StudioPrint":"Witness";
            h.assertTrue(state.hasUUID(tag),"Missing exhibit before opening");
            var original=state.getUUID(tag);
            if (studio) {
                var frames=sl.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class,
                        new net.minecraft.world.phys.AABB(pos).inflate(10),e->original.equals(PhotoCatalog.id(e.getItem())));
                h.assertTrue(frames.size()==1 && !state.getBoolean("Wiped"),"Expected one untouched print");
            } else h.assertTrue(sl.getEntity(original) instanceof net.minecraft.world.entity.npc.Villager v &&
                    v.isNoAi() && v.isSilent(),"Silent site was already moving");
            PhotoSites.prepare(sl,barrel,false);
            PhotoSites.inspect(sl,barrel,true);
            h.assertTrue(state.getUUID(tag).equals(original) && (!studio || state.getBoolean("Wiped")),"Opening replaced exhibit");
            boolean main=false,print=false;
            for (int i=0;i<barrel.getContainerSize();i++) {
                var stack=barrel.getItem(i);
                if (stack.is(studio?ModItems.MEMORY_CAMERA.get():ModItems.NIETZSCHE_FINGER.get())) {
                    main=true;
                    if (!studio) barrel.removeItemNoUpdate(i);
                }
                if (PhotoCatalog.id(stack)!=null) {
                    var f=Photos.current.album.get(PhotoCatalog.id(stack));
                    print=f!=null && f.data.getBoolean("FirstVisit") && f.list("Creatures").size()==1;
                }
            }
            h.assertTrue(main && (!studio || print),"Missing loot or live portrait in "+name);
            PhotoSites.inspect(sl,barrel,false);
            h.assertTrue(studio || state.getBoolean("Disturbed") &&
                    sl.getEntity(original) instanceof net.minecraft.world.entity.npc.Villager v &&
                    !v.isNoAi() && !v.isSilent(),"The original witness did not wake");
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=80)
    public static void pressureDoesNotRewrite(GameTestHelper h) {
        var local=Photos.current.memory;
        var key=UUID.randomUUID();
        local.recall(key,true,true);
        local.recall(key,true,true);
        h.assertTrue(local.onlyPressure(key,true,0) && local.onlyPressure(key,false,0),"Offline pressure sequence");
        local.recall(key,false,false);
        local.recall(key,true,true);
        h.assertTrue(!local.onlyPressure(key,true,0) && local.onlyPressure(key,false,0),"Shake overrides only captive recall");
        local.recall(key,true,false);
        local.recall(key,true,true);
        h.assertTrue(!local.onlyPressure(key,false,0) && !local.onlyPressure(key,true,0),"Destroyed photo must release everyone");
        var sl=h.getLevel();
        var p=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"nietzsche"));
        var item=new ItemStack(ModItems.NIETZSCHE_FINGER.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,item);
        item.use(sl,p,net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(Finger.attached(p) && item.isEmpty(),"Finger did not attach");
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,camera);
        Finger.touch(p,-1);
        h.assertTrue(PhotoPort.tag(camera).getLong("QuietUntil")>sl.getGameTime(),"Camera was not suppressed");
        var host=h.spawn(EntityType.COW,new BlockPos(3,2,3));
        p.moveTo(host.getX(),host.getY(),host.getZ()-1,0,0);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
        var horse=com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(host).orElseThrow(IllegalStateException::new);
        var sorrow=com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider.get(host).orElseThrow(IllegalStateException::new);
        horse.setHasBadge(true);
        horse.setProgress(99);
        sorrow.setAfflicted(true);
        sorrow.setProgress(80);
        Finger.touch(p,host.getId());
        h.assertTrue(Finger.pause(host,5) && Finger.pause(host,4) && horse.getProgress()==99,"99 percent should pause");
        com.abovethememe.core.madubiao.MadubiaoManager.reviseTransformation(sl,host,horse,20);
        host.getPersistentData().putLong("Nietzsche5",sl.getGameTime());
        h.assertTrue(!Finger.pause(host,5) && horse.getProgress()==20,"Pressure undid a rewrite");
        horse.setProgress(100);
        Finger.touch(p,host.getId());
        h.assertTrue(!Finger.pause(host,5) && horse.isFullyTransformed() && Finger.pause(host,4),
                "Final horse and unfinished sorrow must be handled independently");
        sorrow.setProgress(100);
        h.assertTrue(!Finger.pause(host,4),"A finalized rewrite should take effect during pressure");
        var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
        h.assertTrue(Finger.box(p,box,"") && !Finger.attached(p),"Finger was not contained");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=80)
    public static void portableLinks(GameTestHelper h) {
        var previous=UUID.randomUUID();
        var next=UUID.randomUUID();
        var data=new CompoundTag();
        var list=new ListTag();
        var stack=new CompoundTag();
        var tag=new CompoundTag();
        stack.putString("id","abovethememe:living_photo");
        stack.put("tag",tag);
        tag.putUUID("Photo",previous);
        tag.putUUID(PhotoMounts.WINDOW,previous);
        tag.putUUID("OobWindowId",UUID.randomUUID());
        tag.putUUID("OobGuest",UUID.randomUUID());
        tag.putUUID("abovethememe:egg_case",UUID.randomUUID());
        tag.putUUID("abovethememe:shell",UUID.randomUUID());
        tag.put("abovethememe:entangled_shell",new CompoundTag());
        list.add(stack);
        var other=new CompoundTag();
        other.putString("id","third_party:album");
        other.putUUID("Photo",previous);
        list.add(other);
        data.put("Creatures",list);
        PhotoContents.remap(data,previous,next);
        h.assertTrue(next.equals(tag.getUUID("Photo")) && next.equals(tag.getUUID(PhotoMounts.WINDOW)) &&
                !tag.hasUUID("OobWindowId") && !tag.hasUUID("OobGuest") && tag.getBoolean("abovethememe:egg_imprint") &&
                !tag.contains("abovethememe:entangled_shell") && !tag.contains("abovethememe:shell") &&
                !tag.contains("abovethememe:egg_case") && previous.equals(other.getUUID("Photo")),
                "Package links gained authority or unrelated third-party data changed");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=160)
    public static void tenShutters(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"ten-shots"));
        var pos=h.absolutePos(new BlockPos(3,3,3));
        actor.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,-90);
        var lens=new PhotoLens(actor.getEyePosition(),0,-90,.5,1);
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,camera);
        var initial=Photos.Defaults.current();
        var defaults=new Photos.Defaults(initial.before(),initial.after(),0);
        int age=m.history.age;
        int[][] windows={{15,0},{0,15},{3,8},{0,0}};
        var shots=new ArrayList<Photo>();
        try {
            m.history.age=18000;
            for (int i=0;i<10;i++) {
                if (i==4) {
                    defaults=new Photos.Defaults(1,2,0);
                    actor.getPersistentData().remove("OobBefore");
                    actor.getPersistentData().remove("OobAfter");
                }
                if (i<4) {
                    actor.getPersistentData().putInt("OobBefore",windows[i][0]);
                    actor.getPersistentData().putInt("OobAfter",windows[i][1]);
                }
                var previous=new HashSet<>(m.album.active.keySet());
                m.shoot(actor,camera,false,null,null,lens,defaults);
                var f=m.album.active.values().stream().filter(item -> !previous.contains(item.id)).findFirst().orElseThrow();
                shots.add(f);
                h.assertTrue(f.time==0 && !f.playing && f.end==0 && f.terrain.size()==1 && f.loaded.isEmpty(),
                        "Shutter started playback, advanced or loaded its studio");
            }
            for (int i=0;i<10;i++) {
                var f=shots.get(i);
                int[] expected=i<4?windows[i]:new int[]{1,2};
                var take=f.takes.get(0);
                h.assertTrue(f.before()==expected[0]*1200 && f.after()==expected[1]*1200 &&
                        take.after==f.after() && take.running(m.origin)==(expected[1]>0),"The config changed a previous exposure "+i);
            }
            Photo f=shots.get(3);
            Scene.load(f,m.studio(),f.key(pos));
            h.assertTrue(f.loaded.size()==1 && shots.stream().filter(item -> !item.loaded.isEmpty()).count()==1,
                    "A visit woke up an adjacent photo");
            Scene.retire(f,m.studio(),Set.of());
            h.assertTrue(shots.stream().allMatch(item->item.loaded.isEmpty()),"An unvisited studio stayed awake");
        } finally {
            m.history.age=age;
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=160)
    public static void villageRoute(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var center=h.absolutePos(new BlockPos(3,3,3));
        var tag=new CompoundTag();
        tag.putLong("Center",center.asLong());
        tag.putInt("Before",18000);
        tag.putLong("Taken",20000);
        var f=m.album.create(tag);
        var past=new FrameHistory();
        var actor=UUID.randomUUID();
        var pig=UUID.randomUUID();
        f.subject(actor);
        f.subject(pig);
        var a=f.key(center);
        var b=f.key(center.east(16));
        var c=f.key(center.east(32));
        var d=f.key(center.east(32).south(16));
        var church=f.key(center.north(16));
        past.footstep(actor,3000,a);
        past.footstep(actor,4000,b);
        past.footstep(actor,5000,c);
        past.footstep(pig,4000,c);
        past.footstep(pig,5000,d);
        past.footstep(UUID.randomUUID(),5000,church);
        past.collect(f,sl);
        var other=new CompoundTag();
        other.putLong("Center",center.asLong());
        var adjacent=m.album.create(other);
        Scene.add(adjacent,sl,church);
        Scene.landscape(f,sl);
        h.assertTrue(f.terrain.keySet().equals(Set.of(a,b,c,d)) && !f.contains(f.toWorld(center.north(16))),
                "The church or another print became real");
        var resident=EntityType.PIG.create(sl);
        resident.moveTo(center.getX()+.5,center.getY(),center.getZ()+.5,0,0);
        resident.setNoAi(true);
        f.list("Creatures").add(Scene.animal(resident,0,0,true));
        Scene.load(f,m.studio(),a);
        var live=f.residents.values().stream().filter(e -> e.getType()==EntityType.PIG).findFirst().orElseThrow();
        var dest=f.toWorld(center.east(16));
        live.moveTo(dest.getX()+.5,dest.getY(),dest.getZ()+.5,0,0);
        Scene.followResidents(f,m.studio());
        h.assertTrue(f.loaded.contains(b),"A pig could not enter a sleeping real column");
        m.studio().setBlockAndUpdate(dest.below(),Blocks.BRICKS.defaultBlockState());
        Scene.retire(f,m.studio(),Set.of());
        f.commit();
        var restored=new Photo(f.data.copy(),44);
        Scene.load(restored,m.studio(),b);
        Scene.load(restored,m.studio(),a);
        h.assertTrue(restored.residents.values().stream().filter(e -> e.getType()==EntityType.PIG).count()==1 &&
                m.studio().getBlockState(restored.toWorld(center.east(16).below())).is(Blocks.BRICKS),
                "Sleep or reload lost the house or duplicated the pig");
        Scene.retire(restored,m.studio(),Set.of());
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void airbornePhotoReturn(GameTestHelper h) {
        var level=h.getLevel();
        var floor=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        var ground=Vec3.atBottomCenterOf(floor.above()).add(.16,0,-.08);
        // Stay below the optional NeoForge test-arena roof. Check a blocked ticket separately.
        var air=ground.add(0,12.125,0);
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"visitor"));
        var exits=new PhotoExits(Photos.current,new CompoundTag());
        var ticket=new CompoundTag();
        ticket.putString("Dim",level.dimension().location().toString());
        ticket.putDouble("X",air.x);ticket.putDouble("Y",air.y);ticket.putDouble("Z",air.z);
        player.getAbilities().mayfly=true;
        player.getAbilities().flying=true;
        h.assertTrue(Photos.returnFlying(player,ticket),"Old tickets should respect current flight");
        ticket.putBoolean("Flying",true);
        player.getAbilities().flying=false;
        var back=exits.resolve(null,ticket,player,null,Photos.returnFlying(player,ticket));
        h.assertTrue(back!=null && back.level()==level && back.pos().equals(air),"Lost the floating entrance");
        var obstacle=BlockPos.containing(air);
        level.setBlockAndUpdate(obstacle,Blocks.BARRIER.defaultBlockState());
        var rerouted=exits.resolve(null,ticket,player,null,true);
        h.assertTrue(rerouted!=null && rerouted.level()==level && !rerouted.pos().equals(air)
                && rerouted.pos().distanceToSqr(air)<16 && level.noCollision(player.getBoundingBox()
                .move(player.position().scale(-1)).move(rerouted.pos())),"Unsafe fallback at an obstructed entrance");
        level.removeBlock(obstacle,false);
        var door=new PhotoExits.Point(level,ground);
        var cut=exits.resolve(null,ticket,player,door,true);
        h.assertTrue(door.equals(cut),"A cut at a specific print should win over the personal ticket");
        var id=UUID.randomUUID();
        exits.mark(id,level,ground);
        exits.mark(id,level,air);
        h.assertTrue(door.equals(exits.resolve(id,ticket,player,null,true)),"A thrown print lost its safe backup");
        h.assertTrue(door.equals(exits.resolve(null,ticket,player)),"Released creatures cannot borrow flight");
        player.getAbilities().mayfly=false;
        h.assertTrue(!Photos.returnFlying(player,ticket) && door.equals(exits.resolve(null,ticket,player,null,false)),
                "The visitor should land below the ticket when flight is lost");
        level.setBlockAndUpdate(floor,Blocks.STONE_SLAB.defaultBlockState());
        var slab=exits.resolve(null,ticket,player,null,false);
        h.assertTrue(slab!=null && slab.pos().equals(ground.add(0,-.5,0)),"Missed the slab below the entrance");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void dormantPaper(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var pos=h.absolutePos(new BlockPos(3,2,3));
        var tag=new CompoundTag();
        tag.putLong("Center",pos.asLong());
        var f=m.album.create(tag);
        m.album.save(f);
        m.album.active.remove(f.id);
        sl.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var box=(ChestBlockEntity)sl.getBlockEntity(pos);
        var paper=PhotoCatalog.paper(f.card());
        box.setItem(0,paper);
        h.runAfterDelay(3,()->{
            var at=Vec3.atBottomCenterOf(pos.above());
            var exit=m.exits.current(f.id);
            h.assertTrue(exit!=null && exit.level()==sl && exit.pos().equals(at) && !m.album.active.containsKey(f.id),
                    "A sleeping print must follow its chest without loading its terrain");
            box.removeItemNoUpdate(0);
            var unsafe=at.add(0,30,0);
            m.exits.mark(f.id,sl,unsafe);
            m.exits.mark(f.id,m.studio(),at);
            var copy=new PhotoExits(m,m.memory.exits.copy());
            var traveller=EntityType.PIG.create(sl);
            var home=copy.resolve(f.id,new CompoundTag(),traveller);
            h.assertTrue(copy.current(f.id).pos().equals(unsafe) && home.level()==sl && home.pos().distanceTo(at)<1.5,
                    "A new service could not recover the earlier usable exit");
            for (var block:List.of(Blocks.LAVA,Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.CAMPFIRE)) {
                sl.setBlock(pos,block.defaultBlockState(),2);
                h.assertTrue(!Photos.safeSurface(sl,pos.above(),pos),"Dangerous return surface "+block);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void isolatedShutterBuffers(GameTestHelper h) {
        var sl=h.getLevel();
        var at=h.absolutePos(new BlockPos(2,2,2));
        sl.setBlock(at,Blocks.GOLD_BLOCK.defaultBlockState(),2);
        var chunk=sl.getChunkAt(at);
        var col=new CompoundTag();
        Scene.terrain(col,chunk,at.getY());
        var original=col.copy();
        sl.setBlock(at,Blocks.DIAMOND_BLOCK.defaultBlockState(),2);
        var now=Scene.capture(chunk);
        h.assertTrue(col.equals(original) && !now.equals(col.getCompound("Base")),"scratch runs leaked");
        col.put("Now",now);
        col.putInt("Cursor",5);
        var tile=new CompoundTag();
        tile.putString("id","oob_missing:machine");
        var nested=new CompoundTag();
        nested.putString("id","oob_missing:gear");
        nested.putInt("count",1);
        tile.put("Item",nested);
        now.getList("Blocks",10).add(tile);
        var root=new CompoundTag();
        var columns=new ListTag(); columns.add(col);root.put("Chunks",columns);
        var before=root.copy();
        var writing=PhotoSegments.snapshot(root);
        var other=PhotoSegments.column(col);
        h.assertTrue(writing.equals(root) && other.equals(col),"snapshot dropped a field");
        h.assertTrue(other.getCompound("Base").get("Runs")==col.getCompound("Base").get("Runs")
                && other.get("Outline")==col.get("Outline"),"immutable terrain duplicated");
        sl.setBlock(at,Blocks.IRON_BLOCK.defaultBlockState(),2);
        nested.putInt("count",9);
        col.put("Now",Scene.capture(chunk));
        col.putInt("Cursor",12);
        col.getCompound("Base").putIntArray("Runs",new int[]{0,Scene.CELLS});
        col.putIntArray("Outline",new int[128]);
        columns.clear();
        h.assertTrue(writing.equals(before) && other.equals(before.getList("Chunks",10).getCompound(0)),
                "later edits changed an in-flight save");
        var models=PhotoContents.models(writing);
        h.assertTrue(models.containsKey("i/oob_missing:gear") && models.equals(new PhotoContents(writing).models),
                "shutter missed a nested item");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void shutterSightlines(GameTestHelper h) {
        var sl=h.getLevel();
        var cp=new ChunkPos(h.absolutePos(new BlockPos(2,2,2)));
        for (var center:List.of(new BlockPos(cp.getMinBlockX(),80,cp.getMaxBlockZ()),
                new BlockPos(cp.getMaxBlockX(),80,cp.getMinBlockZ()),new BlockPos(-1,80,-16))) {
            int[] expected=new int[PhotoRelief.RAYS*PhotoRelief.BANDS];
            for (int ray=0;ray<PhotoRelief.RAYS;ray++) {
                double angle=ray*(2*Math.PI/PhotoRelief.RAYS);
                for (int r=24;r<=176;r+=3) {
                    int x=center.getX()+(int)Math.round(Math.cos(angle)*r);
                    int z=center.getZ()+(int)Math.round(Math.sin(angle)*r);
                    var c=sl.getChunkSource().getChunkNow(x>>4,z>>4);
                    if (c==null) continue;
                    int i=(r<54?0:r<100?1:2)*PhotoRelief.RAYS+ray;
                    int top=c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x,z)+1;
                    expected[i]=Math.max(expected[i],top-Scene.LOW);
                }
            }
            h.assertTrue(Arrays.equals(expected,PhotoRelief.skyline(sl,center)),"changed panorama at "+center);
        }
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void rememberedHills(GameTestHelper h) {
        var sl=h.getLevel();
        var history=new FrameHistory();
        history.now=410;
        history.age=400;
        var here=new ChunkPos(h.absolutePos(new BlockPos(2,2,2)));
        var side=sl.getChunk(here.x-1,here.z+1);
        long key=side.getPos().toLong();
        var start=side.getPos().getWorldPosition().above(140);
        sl.setBlock(start,Blocks.COBBLESTONE.defaultBlockState(),2);
        history.relief.left(here.toLong());
        for (int i=0;i<4;i++) history.relief.tick(sl,407+i,400);
        var measured=history.relief.copy(key,68);
        h.assertTrue(measured!=null && Arrays.equals(measured,PhotoRelief.outline(side,68)),"missed measured road");
        var saved=PhotoMemory.snapshot(history);
        var old=new FrameHistory();
        PhotoMemory.restore(old,421,400,saved);
        var held=old.relief.copy(key,68);
        h.assertTrue(Arrays.equals(measured,held),"restart changed profile");
        measured[0]=0;
        h.assertTrue(history.relief.copy(key,68)[0]==held[0],"profile shared mutable array");
        history.relief.changed(key);
        h.assertTrue(history.relief.copy(key,68)==null,"exposed stale measurements");
        sl.setBlock(start.above(),Blocks.WATER.defaultBlockState(),2);
        history.relief.tick(sl,411,400);
        int water=PhotoRelief.sample(history.relief.copy(key,68),0,0);
        h.assertTrue(PhotoRelief.top(water)==start.getY()+2 && (water&7)==PhotoRelief.WATER,"missing new surface");
        old.relief.tick(sl,811,400);
        h.assertTrue(old.relief.copy(key,68)==null,"profile outlived history window");
        history.relief.tick(sl,412,0);
        h.assertTrue(!PhotoMemory.snapshot(history).contains("TrailRelief"),"zero history retained silhouettes");
        sl.removeBlock(start.above(),false);
        sl.removeBlock(start,false);
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void remoteHorizonWithoutTickets(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var history=m.history;
        int x=-12147,z=16236;
        long path=ChunkPos.asLong(x,z),bank=ChunkPos.asLong(x,z+1);
        var source=new CompoundTag();
        var data=new ListTag();
        for (int i=0;i<4;i++) {
            var entry=new CompoundTag();
            entry.putLong("Tick",history.now-(i==1?500:0));
            entry.putLong("Cell",bank+i);
            var pixels=new int[i==2?7:128];
            pixels[0]=(99-Scene.LOW)<<3 | PhotoRelief.WOOD;
            entry.putIntArray("Surface",pixels);
            data.add(entry);
        }
        source.put("TrailRelief",data);
        history.relief.restore(source,history.now,400);
        h.assertTrue(history.relief.copy(bank+1,69)==null && history.relief.copy(bank+2,69)==null,"expired/malformed outline");
        int before=sl.getChunkSource().getLoadedChunksCount();
        var shot=new CompoundTag();
        shot.putUUID("Id",UUID.randomUUID());
        shot.putLong("Center",new BlockPos(x*16,69,z*16).asLong());
        var f=new Photo(shot,5);
        f.terrain.put(path,new CompoundTag());
        Scene.landscape(f,sl);
        var rim=f.data.getCompound("Rim");
        var shape=rim.getIntArray(Long.toString(bank));
        h.assertTrue(shape.length==128 && rim.size()==1 && f.terrain.size()==1 && f.loaded.isEmpty(),"wrong border area");
        h.assertTrue(PhotoRelief.top(PhotoRelief.sample(shape,0,0))==99 && PhotoRelief.top(PhotoRelief.sample(shape,1,0))==69,
                "pre-shutter height or void fallback changed");
        h.assertTrue(sl.getChunkSource().getLoadedChunksCount()==before && sl.getChunkSource().getChunkNow(x,z+1)==null,"loaded a real neighbour");
        history.relief.changed(bank);
        history.relief.changed(bank+3);
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void horizonDoesNotGrowThePrint(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var start=h.absolutePos(new BlockPos(3,2,3));
        var tag=new CompoundTag();
        tag.putLong("Center",start.asLong());
        var f=m.album.create(tag);
        Scene.add(f,sl,f.key(start));
        var cp=new ChunkPos(start);
        var neighbour=sl.getChunk(cp.x+1,cp.z+1);
        var at=new BlockPos(neighbour.getPos().getMinBlockX(),start.getY()+40,neighbour.getPos().getMinBlockZ());
        // Reused GameTest worlds retain retired terrain. Start the placement test in actual air.
        while (at.getY()<sl.getMaxBuildHeight()-5 && !m.studio().getBlockState(f.toWorld(at)).isAir())
            at=at.above();
        h.assertTrue(m.studio().getBlockState(f.toWorld(at)).isAir(),"No free cell for relief fixture");
        sl.setBlock(at,Blocks.COBBLESTONE.defaultBlockState(),2);
        sl.setBlock(at.east().above(3),Blocks.OAK_LEAVES.defaultBlockState(),2);
        int resident=sl.getChunkSource().getLoadedChunksCount();
        Scene.landscape(f,sl);
        var visual=Scene.rim(f,cp.x+(f.dx>>4),cp.z+(f.dz>>4));
        var key=new ChunkPos(f.toWorld(at));
        int[] shape=visual.getIntArray(Long.toString(key.toLong()));
        int a=PhotoRelief.sample(shape,0,0),b=PhotoRelief.sample(shape,1,0);
        h.assertTrue(f.terrain.size()==1 && f.loaded.isEmpty() && sl.getChunkSource().getLoadedChunksCount()==resident,
                "Panorama loaded terrain");
        h.assertTrue(shape.length==128 && PhotoRelief.top(a)==at.getY()+1 && (a&7)==PhotoRelief.ROAD &&
                PhotoRelief.top(b)==at.getY()+4 && (b&7)==PhotoRelief.LEAVES && (b>>>12)>1,"Mixed packed neighbours");
        h.assertTrue(visual.getIntArray("Skyline").length==PhotoRelief.RAYS*3 &&
                BlockPos.of(visual.getLong("Center")).equals(f.toWorld(start)),"Skyline did not follow island offset");
        int[] older=new int[16],legacy=new int[64];
        older[15]=73;
        legacy[63]=((90-Scene.LOW)<<3)|PhotoRelief.WATER;
        h.assertTrue(PhotoRelief.top(PhotoRelief.sample(older,15,15))==73 &&
                PhotoRelief.top(PhotoRelief.sample(legacy,15,15))==90,"Legacy relief shifted");
        Scene.load(f,m.studio(),f.key(start));
        var gray=f.toWorld(at);
        h.assertTrue(!m.studio().setBlock(gray,Blocks.WATER.defaultBlockState(),2) &&
                !m.studio().setBlock(gray,Blocks.BRICKS.defaultBlockState(),2) &&
                m.studio().getBlockState(gray).isAir(),"Water or building turned relief into blocks");
        Scene.add(f,sl,f.key(at));
        Scene.load(f,m.studio(),f.key(at));
        h.assertTrue(!f.data.getCompound("Rim").contains(Long.toString(f.key(at))) &&
                m.studio().getBlockState(gray).is(Blocks.COBBLESTONE),"A newly recorded column stayed grey");
        Scene.retire(f,m.studio(),Set.of());
        sl.removeBlock(at,false);
        sl.removeBlock(at.east().above(3),false);
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void recordedHands(GameTestHelper h) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"witness"));
        var box=new net.minecraft.world.SimpleContainer(27);
        var pos=h.absolutePos(new BlockPos(3,2,3));
        var menu=net.minecraft.world.inventory.ChestMenu.threeRows(5,p.getInventory(),box);
        var hands=new PhotoHands();
        var sample=new CompoundTag();
        box.setItem(0,new ItemStack(Items.DIAMOND,3));
        hands.observe(p,menu,pos,1);
        box.removeItem(0,1); // a hopper, or another player
        hands.observe(p,menu,pos,3);
        hands.write(sample,3);
        h.assertTrue(sample.isEmpty(),"Unrelated inventory change was attributed to the viewer");
        menu.setCarried(box.removeItem(0,1));
        hands.observe(p,menu,pos,5);
        hands.write(sample,9);
        h.assertTrue(sample.getBoolean("Taking") && sample.getString("Exchange").equals("minecraft:diamond")
                && sample.getInt("Reach")==4 && sample.getAllKeys().size()==4,"Expected a gesture without inventory data");
        box.setItem(4,menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        hands.observe(p,menu,pos,10);
        hands.close();
        hands.write(sample,12);
        h.assertTrue(!sample.getBoolean("Taking") && sample.getInt("Reach")==2 &&
                sample.getLong("ExchangeAt")==pos.asLong(),"Reverse gesture did not survive closing the chest");
        h.assertTrue(!hands.write(new CompoundTag(),24),"A stale transfer followed the viewer");
        h.succeed();
    }

    private static CompoundTag blockChange(BlockPos source,net.minecraft.world.level.block.Block from,
                                           net.minecraft.world.level.block.Block to) {
        var row=new CompoundTag();
        row.putLong("Pos",source.asLong());
        row.put("From",NbtUtils.writeBlockState(from.defaultBlockState()));
        row.put("To",NbtUtils.writeBlockState(to.defaultBlockState()));
        return row;
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void sharedVisit(GameTestHelper h) {
        var m=Photos.current;
        var studio=m.studio();
        var src=h.absolutePos(new BlockPos(4,2,4));
        var tag=new CompoundTag();
        tag.putLong("Center",src.asLong());
        tag.putString("Title","合照");
        tag.putInt("End",9);
        tag.putLongArray("InitialEdits",new long[]{src.below().asLong()});
        var f=m.album.create(tag);
        long key=f.key(src);
        h.getLevel().setBlockAndUpdate(src,Blocks.EMERALD_BLOCK.defaultBlockState());
        Scene.add(f,h.getLevel(),key);
        var sheep=EntityType.SHEEP.create(h.getLevel());
        sheep.moveTo(src.getX()+.5,src.getY()+1,src.getZ()+.5,0,0);
        var animal=Scene.animal(sheep,0,0,true);
        f.list("Creatures").add(animal);
        var cut=new CompoundTag();
        cut.putInt("In",2);
        cut.putInt("Out",4);
        f.list("Cuts").add(cut);
        var dest=f.toWorld(src);
        Scene.load(f,studio,key);
        var inside=f.residents.values().stream().filter(e -> e.getType()==EntityType.SHEEP).findFirst().orElseThrow();
        inside.discard();
        studio.setBlockAndUpdate(dest,Blocks.BRICKS.defaultBlockState());
        studio.scheduleTick(dest,Blocks.BRICKS,55);
        Scene.retire(f,studio,Set.of());
        var other=new FakePlayer(studio,new GameProfile(UUID.randomUUID(),"visitor"));
        other.getPersistentData().putUUID(Photos.IN,f.id);
        studio.players().add(other);
        try {
            Scene.beginVisit(f,studio);
        } finally { studio.players().remove(other); }
        Scene.load(f,studio,key);
        h.assertTrue(studio.getBlockState(dest).is(Blocks.BRICKS) && f.edited.contains(src.asLong()) &&
                f.residents.values().stream().noneMatch(e->e.getType()==EntityType.SHEEP),
                "Joining a friend or waking a column reset the print");
        Scene.retire(f,studio,Set.of());
        f.commit();
        var legacy=f.data.copy();
        legacy.remove("VisitSnapshot");
        h.assertTrue(new Photo(legacy,12).list("Creatures").stream().noneMatch(t->((CompoundTag)t).getBoolean("Captured")),
                "Legacy checkpoint regained a released animal");
        m.seek(f,7);
        Scene.beginVisit(f,studio);
        h.assertTrue(f.time==7 && "合照".equals(f.data.getString("Title")) && f.list("Cuts").contains(cut) &&
                f.edited.equals(Set.of(src.below().asLong())) && f.loaded.isEmpty() &&
                !f.data.contains("Live") && !f.terrain.get(key).contains("Now") && !f.terrain.get(key).contains("Cursor"),
                "Fresh visit changed the edition, eagerly loaded terrain or retained temporary edits");
        Scene.load(f,studio,key);
        h.assertTrue(studio.getBlockState(dest).is(Blocks.EMERALD_BLOCK) &&
                !studio.getBlockTicks().hasScheduledTick(dest,Blocks.BRICKS) &&
                f.residents.values().stream().filter(e->e.getType()==EntityType.SHEEP).count()==1,
                "Missing original landscape or resident");
        Scene.retire(f,studio,Set.of());
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void quietBlockReplay(GameTestHelper h) {
        var m=Photos.current;
        var sl=h.getLevel();
        var studio=m.studio();
        var source=h.absolutePos(new BlockPos(4,2,4));
        var sand=source.above(3);
        sl.setBlockAndUpdate(source,Blocks.CHEST.defaultBlockState());
        var original=(ChestBlockEntity)sl.getBlockEntity(source);
        original.setItem(0,new ItemStack(Items.DIAMOND,3));
        var tag=new CompoundTag();
        tag.putLong("Center",source.asLong());
        tag.putInt("End",4);
        var f=m.album.create(tag);
        long key=f.key(source);
        Scene.add(f,sl,key);
        var remove=blockChange(source,Blocks.CHEST,Blocks.AIR);
        remove.put("Prev",PhotoPort.save(original));
        f.append(false,1,remove);
        f.append(false,2,blockChange(sand,Blocks.AIR,Blocks.SAND));
        f.append(false,3,blockChange(sand,Blocks.SAND,Blocks.GOLD_BLOCK));
        Scene.load(f,studio,key);
        var box=f.toWorld(source);
        var falling=f.toWorld(sand);
        var chest=(ChestBlockEntity)studio.getBlockEntity(box);
        var loot=chest.removeItem(0,3);
        h.assertTrue(loot.getCount()==3 && f.edited.contains(source.asLong()),"Extraction not protected");
        for (int i=0;i<10;i++) {
            m.seek(f,2);
            h.assertTrue(studio.getBlockState(falling).is(Blocks.SAND) &&
                    !studio.getBlockTicks().hasScheduledTick(falling,Blocks.SAND),"Replay scheduled a new fall");
            m.seek(f,4);
            h.assertTrue(studio.getBlockState(falling).is(Blocks.GOLD_BLOCK),"Out-of-order forward seek");
            m.seek(f,0);
            h.assertTrue(studio.getBlockState(falling).isAir() && studio.getBlockEntity(box)==chest && chest.isEmpty(),
                    "History refilled the edited chest or failed to rewind");
        }
        h.assertTrue(original.getItem(0).getCount()==3 && loot.getCount()==3 && f.edited.size()==1,"Source or edits changed");
        Scene.reset(f,studio);
        var restored=(ChestBlockEntity)studio.getBlockEntity(box);
        h.assertTrue(restored.getItem(0).getCount()==3 && f.edited.isEmpty(),"Explicit reset failed");
        m.seek(f,4);
        h.assertTrue(studio.getBlockState(box).isAir() && studio.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(box).inflate(1)).isEmpty(),"Replayed chest dropped a second stack");
        m.seek(f,0);
        h.assertTrue(((ChestBlockEntity)studio.getBlockEntity(box)).getItem(0).getCount()==3,"Rewound chest missing contents");
        studio.setBlockAndUpdate(falling,Blocks.SAND.defaultBlockState());
        h.assertTrue(studio.getBlockTicks().hasScheduledTick(falling,Blocks.SAND) && f.edited.contains(sand.asLong()),
                "Live placement lost native behavior");
        Scene.retire(f,studio,Set.of());
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void stickyHistory(GameTestHelper h) {
        var m=Photos.current;
        var sl=h.getLevel();
        var base=h.absolutePos(new BlockPos(4,2,4));
        var dir=(base.getX()&15)<13?net.minecraft.core.Direction.EAST:net.minecraft.core.Direction.WEST;
        var near=base.relative(dir);
        var far=base.relative(dir,2);
        sl.setBlockAndUpdate(far,Blocks.AIR.defaultBlockState());
        sl.setBlockAndUpdate(base,Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING,dir));
        sl.setBlockAndUpdate(near,Blocks.GOLD_BLOCK.defaultBlockState());
        h.runAfterDelay(3,()->sl.setBlockAndUpdate(base.above(),Blocks.REDSTONE_BLOCK.defaultBlockState()));
        h.runAfterDelay(10,()->{
            h.assertTrue(sl.getBlockState(far).is(Blocks.GOLD_BLOCK),"Piston did not extend");
            sl.setBlockAndUpdate(base.above(),Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(18,()->{
            h.assertTrue(sl.getBlockState(near).is(Blocks.GOLD_BLOCK),"Piston did not retract");
            var memory=new FrameHistory();
            PhotoMemory.restore(memory,sl.getGameTime(),120,PhotoMemory.snapshot(m.history));
            var tag=new CompoundTag();
            tag.putLong("Center",base.asLong());
            tag.putLong("Taken",sl.getGameTime());
            tag.putInt("Before",17);
            var f=m.album.create(tag);
            var take=PhotoTake.start(f,tag,false);
            long key=f.key(base);
            take.add(sl,key,0);
            memory.collect(take,sl);
            var moments=new HashMap<String,Integer>();
            f.cues.forEach((t,rows)->rows.forEach(row->{
                if ("minecraft:gold_block".equals(row.getCompound("Moved").getString("Name")))
                    moments.put(row.getString("Cue"),t);
            }));
            h.assertTrue(moments.size()==2,"Missing sticky strokes "+moments);
            int extend=moments.get("Extend"),pull=moments.get("Retract");
            h.assertTrue(extend<pull && pull<0,"Reversed order");
            var studio=m.studio();
            Scene.load(f,studio,key);
            var eye=Vec3.atCenterOf(f.toWorld(base));
            for (int t:new int[]{extend,pull}) {
                m.seek(f,t+1);
                var window=new CompoundTag();
                PhotoPistons.window(f,eye,window);
                h.assertTrue(window.getList(PhotoPistons.KEY,10).size()==2,"Missing head or cargo at "+t);
                h.assertTrue(studio.getBlockEntity(f.toWorld(near))==null && studio.getBlockEntity(f.toWorld(far))==null &&
                        studio.getBlockEntity(f.toWorld(base))==null,"A working piston entered playback");
                var strip=inkFilm(0,1);
                strip.terrain.put(key,new CompoundTag());
                PhotoCues.cut(f,strip,t+1,t+2);
                var clipped=new CompoundTag();
                PhotoPistons.window(strip,Vec3.atCenterOf(strip.toWorld(base)),clipped);
                h.assertTrue(clipped.getList(PhotoPistons.KEY,10).size()==2 &&
                        clipped.getList(PhotoPistons.KEY,10).getCompound(0).getInt("Start")==-1,"Clip restarted motion");
            }
            m.seek(f,extend+4);
            h.assertTrue(studio.getBlockState(f.toWorld(far)).is(Blocks.GOLD_BLOCK),"Missing extended endpoint");
            m.seek(f,0);
            h.assertTrue(studio.getBlockState(f.toWorld(near)).is(Blocks.GOLD_BLOCK) && f.edited.isEmpty(),"Retracted endpoint edited");
            Scene.retire(f,studio,Set.of());
            h.succeed();
        });
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void automaticInventory(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        var pos=h.absolutePos(new BlockPos(3,2,3));
        sl.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var chest=(ChestBlockEntity)sl.getBlockEntity(pos);
        chest.setItem(0,new ItemStack(Items.DIAMOND,3));
        h.runAfterDelay(2,()->{
            chest.removeItem(0,2);
            chest.setChanged();
            h.runAfterDelay(2,()->{
                var event=m.history.history.stream().filter(r -> !r.actor() && r.body().getLong("Pos")==pos.asLong() &&
                        r.body().contains("Next")).reduce((a,b)->b).orElseThrow().body();
                var tag=new CompoundTag();
                tag.putLong("Center",pos.asLong());
                tag.putInt("Before",3);
                var f=m.album.create(tag);
                Scene.add(f,sl,f.key(pos));
                f.append(false,-1,event);
                Scene.load(f,m.studio(),f.key(pos));
                var at=f.toWorld(pos);
                var replica=(ChestBlockEntity)m.studio().getBlockEntity(at);
                h.assertTrue(replica.getItem(0).getCount()==1,"Wrong shutter inventory");
                m.history.watch(m.studio(),at);
                m.seek(f,-2);
                h.assertTrue(replica.getItem(0).getCount()==3 && f.edited.isEmpty(),"Visiting froze the chest or automation lost the previous state");
                m.seek(f,0);
                h.assertTrue(replica.getItem(0).getCount()==1,"Inventory did not advance");
                replica.removeItem(0,1);
                m.seek(f,-2);
                h.assertTrue(replica.isEmpty() && chest.getItem(0).getCount()==1,"New work overwritten by replay");
                Scene.retire(f,m.studio(),Set.of());
                h.succeed();
            });
        });
    }
    @GameTest(template="arena",timeoutTicks=160)
    public static void journeyColumnsAndEvents(GameTestHelper h) {
        var sl=h.getLevel();
        var other=sl.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(other!=null,"No Nether in test server");
        var origin=h.absolutePos(new BlockPos(1,1,1));
        var pos=new BlockPos(origin.getX(),65,origin.getZ());
        var tag=new CompoundTag();
        tag.putUUID("Id",UUID.randomUUID());
        tag.putLong("Center",pos.asLong());
        tag.putInt("Before",12);
        tag.putInt("End",24);
        tag.putInt("After",40);
        tag.putBoolean("Outside",true);
        var f=new Photo(tag,0);
        var shot=PhotoTake.start(f,tag,false);
        long k=ChunkPos.asLong(pos);
        h.assertTrue(shot.add(sl,k,0) && shot.add(other,k,8),"Shared coordinates overwrote the first landscape");
        long remote=shot.mapped(other,k);
        h.assertTrue(shot.mapped(sl,k)==k && remote!=k && f.terrain.size()==2 &&
                !shot.add(other,k,9),"Same source was not reused");
        var next=pos.east(16);
        long adj=f.atlas.place(PhotoAtlas.name(other),ChunkPos.asLong(next));
        h.assertTrue(ChunkPos.getX(adj)==ChunkPos.getX(remote)+1 && ChunkPos.getZ(adj)==ChunkPos.getZ(remote),
                "Neighbouring Nether columns separated");
        var trail=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"Witness"));
        trail.moveTo(pos.getX()+.5,65,pos.getZ()+.5,0,0);
        shot.subject(trail.getUUID());
        var frame=FrameHistory.describe(trail,trail.getUUID(),"Witness");
        var mapped=PhotoAtlas.project(new FrameHistory.Record(108,k,true,frame),remote);
        var event=PhotoCues.at("Dimension",trail.position());
        event.putString("World","minecraft:the_nether");
        event.putUUID("Actor",trail.getUUID());
        shot.record(new FrameHistory.Record(107,k,true,frame),7);
        shot.record(mapped,8);
        shot.record(PhotoAtlas.project(new FrameHistory.Record(108,k,false,event),remote),8);
        h.assertTrue(!PhotoMotion.connects(f,f.frames.get(7).get(0),f.frames.get(8).get(0)),
                "Interpolated across a portal");
        var block=new CompoundTag();
        block.putLong("Pos",pos.asLong());
        var moved=PhotoAtlas.project(new FrameHistory.Record(108,k,false,block),remote);
        h.assertTrue(f.key(BlockPos.of(moved.body().getLong("Pos")))==remote &&
                block.getLong("Pos")==pos.asLong(),"Block edit leaked to another world");
        var dot=new FilmDust.Dot(2,123,trail.getX(),65,trail.getZ(),.4f,0,-1,0);
        byte[] points=FilmStream.projectDust(sparks(dot),shot,PhotoAtlas.name(other));
        h.assertTrue(FilmDust.Dot.read(java.nio.ByteBuffer.wrap(points)).cell()==remote &&
                FilmStream.projectDust(sparks(dot),shot,"example:missing").length==0,
                "Foreign particle escaped its dimension");
        f.commit();
        var reload=new Photo(f.data.copy(),0);
        h.assertTrue(reload.atlas.key(PhotoAtlas.name(other),k)==remote &&
                reload.atlas.original(BlockPos.of(moved.body().getLong("Pos"))).equals(pos) &&
                reload.takes.get(0).worlds.size()==2,"Reload lost the location");
        reload.time=8;
        var journal=PhotoJournal.page(reload,new CompoundTag(),false).getList("Rows",10);
        h.assertTrue(journal.size()==1 && journal.getCompound(0).getString("Label").equals("进入下界")
                && journal.getCompound(0).getLong("Pos")==pos.asLong() && journal.getCompound(0).getLong("Cell")==remote
                && journal.getCompound(0).hasUUID("Subject"),"Portal marker not associated with original actor and place");
        var stripTag=new CompoundTag();
        stripTag.putUUID("Id",UUID.randomUUID());
        var strip=new Photo(stripTag,1);
        PhotoCues.cut(reload,strip,7,11);
        h.assertTrue(strip.cues.size()==1 && strip.cues.containsKey(1) &&
                strip.cues.get(1).get(0).getString("World").equals(PhotoAtlas.name(other)) &&
                PhotoCues.duration("Descend")==1 && PhotoCues.duration("Respawn")==1,
                "Cut lost or misplaced the portal marker");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=100)
    public static void equipmentAppearanceAndWorldAudio(GameTestHelper h) {
        var stack=new ItemStack(Items.LEATHER_HELMET);
        stack.setDamageValue(11);
        WardrobeFixture.dress(stack,128);
        var image=new CompoundTag();
        PhotoWardrobe.capture(image,EquipmentSlot.HEAD,stack);
        WardrobeFixture.dress(stack,129);
        var later=new CompoundTag();
        PhotoWardrobe.capture(later,EquipmentSlot.HEAD,stack);
        var shown=new ItemStack(Items.LEATHER_HELMET);
        PhotoWardrobe.dress(image,EquipmentSlot.HEAD,shown);
        h.assertTrue(shown.getDamageValue()==11 && WardrobeFixture.matches(shown,128)
                && !image.toString().contains("PrivatePayload") && !image.equals(later),
                "Lost visible variant or retained private data");
        var id=net.minecraft.resources.ResourceLocation.tryParse("example:skill.wings.unfold");
        var music=net.minecraft.resources.ResourceLocation.tryParse("example:music.wings");
        var voice=net.minecraft.resources.ResourceLocation.tryParse("example:voice_chat");
        h.assertTrue(PhotoCues.soundAllowed(id,net.minecraft.sounds.SoundSource.PLAYERS) &&
                !PhotoCues.soundAllowed(id,net.minecraft.sounds.SoundSource.MUSIC) &&
                !PhotoCues.soundAllowed(voice,net.minecraft.sounds.SoundSource.PLAYERS) &&
                !PhotoCues.soundAllowed(music,net.minecraft.sounds.SoundSource.PLAYERS),"Sound channel routing");
        h.succeed();
    }
}
