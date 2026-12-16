package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.*;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

/** Added only by the source fixture. The reader has neither the renderer nor these mod registries. */
final class FilmAtlasTest {
    private final ItemStack held;
    private final BlockState load;
    private final TextureAtlasSprite fire;
    private final Set<Integer> frames=new HashSet<>();
    private final Minecraft mc;

    FilmAtlasTest(Minecraft mc,ResourceLocation item,ResourceLocation block) {
        this.mc=mc;
        held=new ItemStack(BuiltInRegistries.ITEM.get(item));
        load=BuiltInRegistries.BLOCK.get(block).defaultBlockState();
        fire=mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.tryParse("minecraft:block/fire_0"));
        frames.addAll(fireFrames(fire.contents()));
        check(frames.size()>3,"fire source sheet");
        verifyMapping();
    }
    private static Set<Integer> fireFrames(SpriteContents data) {
        var frames=new HashSet<Integer>();
        var sheet=data.getOriginalImage();
        for (int y=0;y+data.height()<=sheet.getHeight();y+=data.height()) {
            for (int x=0;x+data.width()<=sheet.getWidth();x+=data.width()) {
                int[] pixels=new int[data.width()*data.height()];
                for (int j=0;j<data.height();j++) for (int i=0;i<data.width();i++)
                    pixels[j*data.width()+i]=sheet.getPixelRGBA(x+i,y+j);
                frames.add(Arrays.hashCode(pixels));
            }
        }
        return frames;
    }
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError("FILM-FAIL "+message);
    }
    private void verifyMapping() {
        var atlas=(TextureAtlas)mc.getTextureManager().getTexture(fire.atlasLocation());
        var capture=new FilmAtlas();
        var pass=capture.pass(fire.atlasLocation(),atlas);
        float l=fire.getU0(),r=fire.getU1(),t=fire.getV0(),b=fire.getV1();
        var faces=new ArrayList<FilmArt.Quad>();
        var output=new FilmFaces(faces);
        output.layer(-1,VertexFormat.Mode.TRIANGLE_STRIP,0,pass);
        float[] points={l,t,r,t,l,b,r,b};
        for (int i=0;i<8;i+=2) {
            output.open=true;
            output.coordinates(points[i],points[i+1]);
            output.finish();
        }
        var second=faces.get(1).points();
        check(capture.layers.size()==1 && faces.size()==2 && second[3]==0 && second[4]==16384 &&
                second[8]==16384 && second[9]==0 && second[13]==16384 && second[14]==16384 &&
                second[18]==16384 && second[19]==16384,"atlas strip or reuse");
        var local=new short[20];
        check(pass.material(new float[]{l,t,r,b,l+(r-l)*.125f,t+(b-t)*.375f},3,local)==0 &&
                local[13]==2048 && local[14]==6144,"atlas precision");
        check(pass.material(new float[]{0,0,1,0,1,1,0,1},4,local)<0 &&
                pass.material(new float[]{l,t,r,t,Float.NaN,b},3,local)<0,"invalid atlas geometry");
    }

    void render(PoseStack pose,MultiBufferSource out,int light,long tick) {
        int overlay=OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.translate(-1.5,-.22+.12*Math.sin(tick*.1),0);
        pose.scale(-1.1f,-1.1f,1.1f);
        pose.mulPose(Axis.YP.rotationDegrees(20*(float)Math.sin(tick*.09)));
        mc.getItemRenderer().renderStatic(held,ItemDisplayContext.FIXED,light,overlay,pose,out,mc.level,0);
        pose.popPose();
        pose.pushPose();
        pose.translate(1.5,-.2,0);
        pose.scale(-.74f,-.74f,.74f);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(tick*2));
        pose.translate(-.5,-.5,-.5);
        mc.getBlockRenderer().renderSingleBlock(load,pose,out,light,overlay);
        pose.popPose();
        var v=out.getBuffer(RenderType.entityCutoutNoCull(fire.atlasLocation()));
        PhotoClient.weather(v,pose,-.5f,.5f,0,fire.getU0(),fire.getV1(),-1,light);
        PhotoClient.weather(v,pose,.5f,.5f,0,fire.getU1(),fire.getV1(),-1,light);
        PhotoClient.weather(v,pose,.5f,1.5f,0,fire.getU1(),fire.getV0(),-1,light);
        PhotoClient.weather(v,pose,-.5f,1.5f,0,fire.getU0(),fire.getV0(),-1,light);
        pose.popPose();
    }

    private static Set<Integer> palette(FilmArt art) {
        var colors=new HashSet<Integer>();
        for (var tile:art.ink()) colors.add(Arrays.hashCode(tile.rgba()));
        return colors;
    }
    void checkExport(Photo photo) {
        var art=photo.film.art();
        var items=palette(FilmArt.read(art.getByteArray("i/"+BuiltInRegistries.ITEM.getKey(held.getItem()))));
        var blocks=palette(FilmArt.read(art.getByteArray(art.getAllKeys().stream().filter(k->k.startsWith("b/")).findFirst().orElseThrow())));
        int forms=0,max=0;
        for (var key:art.getAllKeys()) if (key.startsWith("e/") || key.startsWith("v/")) {
            var actor=FilmArt.read(art.getByteArray(key));
            int heldFaces=0,blockFaces=0,fireFaces=0;
            for (var face:FilmPose.base(actor)) {
                int hash=Arrays.hashCode(actor.ink().get(face.material()).rgba());
                if (items.contains(hash)) heldFaces++;
                if (blocks.contains(hash)) blockFaces++;
                if (frames.contains(hash)) fireFaces++;
            }
            System.out.println("ATLAS-MESH layers="+actor.ink().size()+" item="+heldFaces+" block="+blockFaces+" fire="+fireFaces);
            check(heldFaces>=2 && blockFaces>=6 && fireFaces>=1,"missing attached sprite "+key);
            max=Math.max(max,actor.ink().size());
            forms++;
        }
        var images=new HashSet<Integer>();
        var track=photo.motion.tracks.values().iterator().next();
        for (var sample:track.entries.values()) {
            var pixels=sample.tiles.select(FilmPixels.decode(sample.surface.layers(),sample.pixels),true);
            boolean found=false;
            for (var layer:pixels) {
                int hash=Arrays.hashCode(layer.rgba());
                if (frames.contains(hash)) { images.add(hash);found=true; }
            }
            check(found,"frame missing from original sheet at "+sample.start);
        }
        check(images.size()>3 && forms>1,"atlas animation or forms lost");
        System.out.println("ATLAS-WRITE checked="+track.entries.size()+" fireFrames="+images.size()+
                " sourceFrames="+frames.size()+" maxLayers="+max);
    }
    static void compare(Photo candidate,Path file) throws java.io.IOException {
        var raw=PhotoPort.read(file);
        raw.remove(FilmMotion.KEY);raw.remove(FilmPixels.KEY);
        var legacy=new Photo(raw,0);
        var wire=new FilmTiles.Sender();
        var identities=new HashSet<java.nio.ByteBuffer>();
        int samples=0,legacySent=0,newSent=0;
        for (var e:candidate.motion.tracks.entrySet()) for (var span:e.getValue().entries.values()) {
            var base=span.surface.layers();
            var image=span.tiles.select(FilmPixels.decode(base,span.pixels),true);
            var combined=FilmPixels.encode(base,image,FilmPose.MAX);
            check(combined!=null && legacy.motion.append(legacy,e.getKey(),span.surface.layout(),span.start,span.end,
                    span.delta,span.surface.form(),combined,span.uv),"cannot reconstruct combined baseline");
            var decoded=FilmPixels.decode(base,combined);
            for (int i=0;i<base.size();i++)
                check(Arrays.equals(image.get(i).rgba(),decoded.get(i).rgba()),"changed layer "+i+" at "+span.start);
            for (var tile:span.tiles.slots) if (tile!=null) identities.add(java.nio.ByteBuffer.wrap(tile));
            legacySent+=combined.length;
            newSent+=span.pixels.length+wire.write(span.tiles).length;
            samples++;
        }
        legacy.motion.save(raw);
        var baseline=Path.of("combined-baseline.oobphoto");
        PhotoPort.write(raw,baseline);
        var reopened=new Photo(PhotoPort.read(baseline),0);
        check(reopened.motion.tileRefs==0 && !reopened.motion.damaged && reopened.motion.entries==samples,"combined read");
        var m=candidate.motion;
        System.out.println("TILES-COMPARE samples="+samples+" refs="+m.tileRefs+" distinct="+identities.size()+
                " tileBytes="+m.tileBytes+" library="+reopened.motion.pixelBytes+"->"+m.pixelBytes+
                " motion="+reopened.motion.bytes+"->"+m.bytes+" wire="+legacySent+"->"+newSent+
                " file="+Files.size(baseline)+"->"+Files.size(file));
        check(m.tileRefs>identities.size() && m.pixelBytes<reopened.motion.pixelBytes && newSent<legacySent &&
                Files.size(file)<Files.size(baseline),"repeating animation did not shrink");
        if (System.getenv("OOB_QA_TILE_BASE")!=null) {
            var prior=new Photo(PhotoPort.read(Path.of(System.getenv("OOB_QA_TILE_BASE"))),0);
            check(!prior.motion.damaged && prior.motion.tileRefs==0 && prior.motion.entries>25,"legacy import");
            for (var t:prior.motion.tracks.values()) for (var s:t.entries.values())
                check(FilmPixels.decode(s.surface.layers(),s.pixels)!=null,"legacy decode");
            System.out.println("TILES-LEGACY read="+prior.motion.entries+" pixels="+prior.motion.pixelBytes);
        }
    }
    private static volatile Set<Integer> itemTiles,blockTiles;
    static void readerMaterials(net.minecraft.nbt.CompoundTag art,ResourceLocation item) {
        itemTiles=palette(FilmArt.read(art.getByteArray("i/"+item)));
        blockTiles=palette(FilmArt.read(art.getByteArray(art.getAllKeys().stream().filter(k->k.startsWith("b/")).findFirst().orElseThrow())));
    }
    static void checkReader(LivingEntity actor,FilmPose.Span expected,FilmWindow.Blend received,int at) {
        var ref=expected.tiles.select(FilmPixels.decode(expected.surface.layers(),expected.pixels),true);
        var image=received.tiles().select(FilmPixels.decode(expected.surface.layers(),received.pixels()),true);
        check(expected.tiles.same(received.tiles()),"tile identity at "+at);
        for (int i=0;i<ref.size();i++) check(Arrays.equals(ref.get(i).rgba(),image.get(i).rgba()),"atlas receiver slot "+i);
        // Observe the bindings issued by the real playback path, not just the importer's NBT.
        var mc=Minecraft.getInstance();
        var pattern=java.util.regex.Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
        var used=new HashSet<ResourceLocation>();
        var drawn=new HashSet<Integer>();
        var sink=new FilmVertices(null);
        check(FilmDisplay.actor(actor,new PoseStack(),type->{
            var match=pattern.matcher(type.toString());
            while (match.find()) {
                var id=ResourceLocation.tryParse(match.group());
                if (id==null || !used.add(id)) continue;
                if (mc.getTextureManager().getTexture(id,null) instanceof DynamicTexture texture) {
                    var pixels=texture.getPixels();
                    var ink=FilmCapture.ink(pixels,pixels.getWidth(),pixels.getHeight(),256);
                    check(ref.stream().anyMatch(i->Arrays.equals(i.rgba(),ink.rgba())), "bound pixels changed at "+at);
                    drawn.add(Arrays.hashCode(ink.rgba()));
                }
            }
            return sink;
        },LightTexture.FULL_BRIGHT),"no actor replay");
        var sprite=mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.tryParse("minecraft:block/fire_0"));
        var sequence=fireFrames(sprite.contents());
        check(!Collections.disjoint(drawn,itemTiles) && !Collections.disjoint(drawn,blockTiles) &&
                !Collections.disjoint(drawn,sequence),"missing bound attachment at "+at+" of "+drawn.size());
        System.out.println("ATLAS-READ tick="+at+" materials="+ref.size()+" drawn="+drawn.size()+" item+block+fire");
    }
}
