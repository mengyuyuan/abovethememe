package com.abovethememe.photo;

import com.google.gson.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

/** Compiler for owner-provided Bedrock sources only. No entries are extracted to disk.
 * An imported photograph never reaches this reader. */
final class AvatarSource {
    private static final String[] SIDE={"north","south","west","east","up","down"};
    private static final int[][] ORDER={{2,3,1,0},{7,6,4,5},{6,2,0,4},{3,7,5,1},{6,7,3,2},{0,1,5,4}};
    private static final float RAD=(float)Math.PI/180;
    private static final String[] CHANNEL={"rotation","position","scale"};
    private static final Set<String> MAIN=Set.of("idle","run","walk","sneak","sneaking","swim","swim_stand",
            "jump","fly","elytra_fly","sit","ride","death","swing_hand","use_mainhand");
    private final Map<String,Integer> index=new LinkedHashMap<>();
    private final List<JsonObject> bones=new ArrayList<>();
    private final Map<String,byte[]> clips=new LinkedHashMap<>();
    private final Map<String,Integer> durations=new HashMap<>();
    private int faces,clipBytes;
    private static byte[] file(ZipFile z,String key,int limit) throws IOException {
        var entry=z.getEntry(key);
        AvatarData.check(entry!=null && entry.getSize()>0 && entry.getSize()<=limit);
        try (var stream=z.getInputStream(entry)) {
            var bytes=stream.readNBytes(limit+1);
            AvatarData.check(bytes.length==entry.getSize());
            return bytes;
        }
    }
    private static JsonObject json(ZipFile z,String key) throws IOException {
        return JsonParser.parseString(new String(file(z,key,32<<20),StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static float number(JsonObject v,String key,float d) { return v.has(key)?v.get(key).getAsFloat():d; }
    private static String string(JsonObject v,String key) { return v.has(key)?v.get(key).getAsString():""; }
    private static float[] vector(JsonElement v) {
        if (v==null) return new float[3];
        if (v.isJsonObject()) return vector(v.getAsJsonObject().get(v.getAsJsonObject().has("post")?"post":"pre"));
        float[] a=new float[3];
        for (int i=0;i<3;i++) {
            var x=v.isJsonArray()?v.getAsJsonArray().get(i):v;
            if (!x.isJsonPrimitive() || !x.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("dynamic key");
            a[i]=x.getAsFloat();
        }
        return a;
    }
    private static void put(DataOutputStream out,float[] data) throws IOException {
        for (float x:data) out.writeFloat(x);
    }
    private void order(JsonArray raw) throws IOException {
        AvatarData.check(raw.size()>0 && raw.size()<=AvatarData.MAX_BONES);
        while (bones.size()<raw.size()) {
            int before=bones.size();
            for (var element:raw) {
                var b=element.getAsJsonObject();
                String name=string(b,"name"),parent=string(b,"parent");
                if (index.containsKey(name) || (!parent.isEmpty() && !index.containsKey(parent))) continue;
                index.put(name,bones.size());
                bones.add(b);
            }
            AvatarData.check(before<bones.size());
        }
    }
    static AvatarData.Source compile(Path path,String texture) throws IOException {
        try (var z=new ZipFile(path.toFile())) { return new AvatarSource().parse(z,texture); }
    }
    private AvatarData.Source parse(ZipFile z,String texture) throws IOException {
        var props=json(z,"ysm.json").getAsJsonObject("properties");
        if (props==null) props=new JsonObject();
        float width=number(props,"width_scale",1),height=number(props,"height_scale",1);
        var geometry=json(z,"models/main.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        order(geometry.getAsJsonArray("bones"));
        var desc=geometry.getAsJsonObject("description");
        float tw=number(desc,"texture_width",64),th=number(desc,"texture_height",64);
        if (texture.isBlank() || texture.equals("default") || texture.equals("-")) texture=string(props,"default_texture");
        if (texture.isEmpty()) texture="default";
        AvatarData.check(!texture.contains("..") && !texture.contains("/") && !texture.contains("\\"));
        String png="textures/"+texture+(texture.endsWith(".png")?"":".png");
        if (z.getEntry(png)==null) {
            var options=z.stream().map(e->e.getName()).filter(n->n.startsWith("textures/") && n.endsWith(".png")).limit(2).toList();
            AvatarData.check(options.size()==1);
            png=options.get(0);
        }
        byte[] image=file(z,png,24<<20);
        var header=new DataInputStream(new ByteArrayInputStream(image));
        AvatarData.check(header.readLong()==0x89504E470D0A1A0AL && header.readInt()==13 && header.readInt()==0x49484452);
        int iw=header.readInt(),ih=header.readInt();
        AvatarData.check(iw>0 && ih>0 && iw<=8192 && ih<=8192 && (long)iw*ih<=33554432);
        var pixels=ImageIO.read(new ByteArrayInputStream(image));
        AvatarData.check(pixels!=null && pixels.getWidth()==iw && pixels.getHeight()==ih);
        double scale=Math.min(1,2048d/Math.max(iw,ih));
        int sx=Math.max(1,(int)(iw*scale)),sy=Math.max(1,(int)(ih*scale));
        animations(z,"main");
        animations(z,"extra");
        // Two revisions can use the same skin but different timing. Never let a retake replace
        // an older clip with a same-named clip from another revision of the source.
        var revision=new ByteArrayOutputStream();
        var fingerprint=new DataOutputStream(revision);
        for (var name:new TreeSet<>(clips.keySet())) {
            fingerprint.writeUTF(name);
            fingerprint.writeUTF(AvatarData.hash(clips.get(name)));
        }
        byte[] mesh=AvatarData.encode(out->{
            out.writeFloat(width); out.writeFloat(height);
            out.writeShort(sx); out.writeShort(sy); out.writeShort(bones.size());
            for (var b:bones) {
                out.writeShort(index.getOrDefault(string(b,"parent"),-1));
                out.writeByte(switch(string(b,"name")) {
                    case "Head","head" -> AvatarData.HEAD;
                    case "LeftHandLocator" -> AvatarData.LEFT;
                    case "RightHandLocator" -> AvatarData.RIGHT;
                    default -> 0;
                });
                put(out,vector(b.get("pivot"))); put(out,vector(b.get("rotation")));
                var values=new ByteArrayOutputStream();
                if (b.has("cubes")) {
                    var writer=new DataOutputStream(values);
                    for (var cube:b.getAsJsonArray("cubes")) cube(writer,cube.getAsJsonObject(),tw,th);
                }
                out.writeShort(values.size()/(23*4));
                values.writeTo(out);
            }
            for (int y=0;y<sy;y++) for (int x=0;x<sx;x++) {
                int c=pixels.getRGB(x*iw/sx,y*ih/sy);
                out.writeInt((c&0xff00ff00) | ((c&255)<<16) | ((c>>16)&255));
            }
            out.write(HexFormat.of().parseHex(AvatarData.hash(revision.toByteArray())));
        });
        pixels.flush();
        AvatarData.rig(mesh);
        return new AvatarData.Source(AvatarData.hash(mesh),mesh,Map.copyOf(clips),Map.copyOf(durations));
    }
    private void cube(DataOutputStream out,JsonObject c,float tw,float th) throws IOException {
        float[] o=vector(c.get("origin")),s=vector(c.get("size")),p=vector(c.get("pivot")),r=vector(c.get("rotation"));
        float pad=number(c,"inflate",0);
        var matrix=new Matrix4f().translation(p[0],p[1],p[2]).rotateZYX(-r[2]*RAD,r[1]*RAD,-r[0]*RAD).translate(-p[0],-p[1],-p[2]);
        Vector3f[] points=new Vector3f[8];
        for (int i=0;i<8;i++) points[i]=matrix.transformPosition(new Vector3f(o[0]+((i&1)==0?-pad:s[0]+pad),
                o[1]+((i&2)==0?-pad:s[1]+pad),o[2]+((i&4)==0?-pad:s[2]+pad)));
        var uv=c.get("uv");
        if (uv==null) return;
        for (int i=0;i<6;i++) {
            float u,v,w,h;
            if (uv.isJsonObject()) {
                var f=uv.getAsJsonObject().getAsJsonObject(SIDE[i]);
                if (f==null || !f.has("uv_size")) continue;
                var a=f.getAsJsonArray("uv"); var b=f.getAsJsonArray("uv_size");
                u=a.get(0).getAsFloat(); v=a.get(1).getAsFloat(); w=b.get(0).getAsFloat(); h=b.get(1).getAsFloat();
            } else {
                float d=s[2],x=s[0];
                u=uv.getAsJsonArray().get(0).getAsFloat()+switch(i){case 1->2*d+x;case 2->0;case 3,5->d+x;default->d;};
                v=uv.getAsJsonArray().get(1).getAsFloat()+(i<4?d:0);
                w=i==2||i==3?d:x; h=i<4?s[1]:d;
            }
            if (c.has("mirror") && c.get("mirror").getAsBoolean()) { u+=w; w=-w; }
            var a=points[ORDER[i][0]];
            var normal=new Vector3f(points[ORDER[i][1]]).sub(a).cross(new Vector3f(points[ORDER[i][3]]).sub(a));
            if (normal.lengthSquared()<1e-14f) continue;
            AvatarData.check(++faces<=AvatarData.FACES);
            normal.normalize();
            out.writeFloat(normal.x);out.writeFloat(normal.y);out.writeFloat(normal.z);
            for (int j=0;j<4;j++) {
                var q=points[ORDER[i][j]];
                out.writeFloat(q.x);out.writeFloat(q.y);out.writeFloat(q.z);
                out.writeFloat((u+(j==1||j==2?w:0))/tw);out.writeFloat((v+(j>=2?h:0))/th);
            }
        }
    }
    private void animations(ZipFile zip,String type) throws IOException {
        String path="animations/"+type+".animation.json";
        if (zip.getEntry(path)==null) return;
        var animations=json(zip,path).getAsJsonObject("animations");
        for (String name:animations.keySet()) {
            if (clips.size()>=128 || clipBytes>=12<<20) break;
            if (!AvatarData.name(name) || (type.equals("main") && !MAIN.contains(name))) continue;
            var animation=animations.getAsJsonObject(name);
            var joints=animation.getAsJsonObject("bones");
            if (joints==null) continue;
            float length=number(animation,"animation_length",0);
            boolean loop="true".equals(string(animation,"loop"));
            var tracks=new ArrayList<AvatarData.Track>();
            for (String joint:joints.keySet()) {
                if (!index.containsKey(joint)) continue;
                var body=joints.getAsJsonObject(joint);
                for (int i=0;i<3;i++) {
                    var raw=body.get(CHANNEL[i]);
                    if (raw==null) continue;
                    try {
                        var keys=new TreeMap<Float,float[]>();
                        if (raw.isJsonObject()) {
                            for (var e:raw.getAsJsonObject().entrySet()) keys.put(Float.parseFloat(e.getKey()),vector(e.getValue()));
                        } else keys.put(0f,vector(raw));
                        if (keys.isEmpty() || keys.size()>60000) continue;
                        length=Math.max(length,keys.lastKey());
                        float[] values=new float[keys.size()*4];
                        int offset=0;
                        for (var e:keys.entrySet()) {
                            values[offset++]=e.getKey();
                            for (float x:e.getValue()) values[offset++]=x;
                        }
                        tracks.add(new AvatarData.Track(index.get(joint),i,values));
                    } catch (RuntimeException expression) { /* Skip dynamic expressions. No interpreter. */ }
                }
            }
            if (tracks.isEmpty()) continue;
            final float duration=length>0?length:1;
            byte[] bytes=AvatarData.encode(out->{
                out.writeFloat(duration);out.writeBoolean(loop);out.writeShort(tracks.size());
                for (var t:tracks) {
                    out.writeShort(t.bone());out.writeByte(t.channel());out.writeShort(t.keys().length/4);
                    put(out,t.keys());
                }
            });
            try { AvatarData.clip(bytes,bones.size()); } catch (IOException invalid) { continue; }
            String key=type.equals("main")?name:"+"+name;
            clips.put(key,bytes);
            durations.put(key,loop?Integer.MAX_VALUE:(int)Math.ceil(duration*20));
            clipBytes+=bytes.length;
        }
    }
}
