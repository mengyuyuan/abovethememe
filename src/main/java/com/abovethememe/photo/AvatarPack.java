package com.abovethememe.photo;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** A view of the local files already installed for YSM. Never resolve a path supplied
 * by a player, a recording, or a model manifest outside this pack. */
final class AvatarPack implements AutoCloseable {
    private final Path root;
    private final ZipFile archive;
    private final String prefix;
    private int remaining=96<<20;
    private AvatarPack(Path root,ZipFile archive,String prefix) {
        this.root=root;
        this.archive=archive;
        this.prefix=prefix;
    }
    static AvatarPack open(Path path) throws IOException {
        if (Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS)) return new AvatarPack(path,null,"");
        AvatarData.check(Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) && Files.size(path)<=256L<<20);
        ZipFile zip=new ZipFile(path.toFile());
        try {
            AvatarData.check(zip.size()<=16384);
            if (zip.getEntry("ysm.json")!=null) return new AvatarPack(null,zip,"");
            // Also accept a single wrapper folder, common when zipping a work directory.
            var choices=zip.stream().map(e->e.getName()).filter(n->n.endsWith("/ysm.json") &&
                    valid(n) && !n.startsWith("__MACOSX/")).limit(2).toList();
            AvatarData.check(choices.size()==1);
            String name=choices.get(0);
            return new AvatarPack(null,zip,name.substring(0,name.length()-8));
        } catch (IOException | RuntimeException error) {
            zip.close();
            throw error;
        }
    }
    private static boolean valid(String key) {
        if (key.isBlank() || key.length()>512 || key.startsWith("/") || key.contains("\\") ||
                key.contains(":") || key.indexOf('\0')>=0) return false;
        for (String part:key.split("/",-1)) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }
    private Path local(String key) throws IOException {
        AvatarData.check(valid(key));
        Path at=root;
        for (String part:key.split("/")) {
            at=at.resolve(part);
            AvatarData.check(!Files.isSymbolicLink(at));
        }
        return at;
    }
    boolean has(String key) throws IOException {
        if (!valid(key)) return false;
        return archive!=null ? archive.getEntry(prefix+key)!=null : Files.isRegularFile(local(key),LinkOption.NOFOLLOW_LINKS);
    }
    byte[] file(String key,int max) throws IOException {
        AvatarData.check((key.endsWith(".json") || key.endsWith(".png")) && has(key));
        var entry=archive==null?null:archive.getEntry(prefix+key);
        long length=entry==null?Files.size(local(key)):entry.getSize();
        AvatarData.check(length>0 && length<=max && length<=remaining);
        remaining-=(int)length;
        try (var in=entry==null?Files.newInputStream(local(key),LinkOption.NOFOLLOW_LINKS):archive.getInputStream(entry)) {
            byte[] data=in.readNBytes((int)length+1);
            AvatarData.check(data.length==length);
            return data;
        }
    }
    JsonObject json(String key) throws IOException {
        return JsonParser.parseString(new String(file(key,32<<20),StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static String value(JsonElement e) {
        return e!=null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()?e.getAsString():"";
    }
    private static JsonElement member(JsonElement parent,String key) {
        return parent!=null && parent.isJsonObject()?parent.getAsJsonObject().get(key):null;
    }
    private JsonElement player;
    JsonObject manifest() throws IOException {
        var spec=json("ysm.json");
        player=member(spec.get("files"),"player");
        return spec;
    }
    String asset(String category,String layer,String fallback) {
        String specified=value(member(member(player,category),layer));
        return specified.isEmpty()?fallback:specified;
    }
    private static String leaf(String path) {
        String s=path.substring(path.lastIndexOf('/')+1);
        return s.endsWith(".png")?s.substring(0,s.length()-4):s;
    }
    String skin(String selected,String fallback) throws IOException {
        String name=selected.isBlank() || selected.equals("default") || selected.equals("-")?fallback:selected;
        if (name.isBlank()) name="default";
        AvatarData.check(valid(name));
        var candidates=new LinkedHashSet<String>();
        var matching=new LinkedHashSet<String>();
        var textures=member(player,"texture");
        if (textures!=null && textures.isJsonArray()) for (var spec:textures.getAsJsonArray()) {
            // YSM PBR skins pair a base UV with optional normal and specular maps.
            String file=spec.isJsonObject()?value(member(spec,"uv")):value(spec);
            if (file.isEmpty()) file=value(member(spec,"path"));
            if (!file.endsWith(".png") || !valid(file)) continue;
            if ((name.equals(file) || name.equals(value(member(spec,"id")))) && has(file)) return file;
            if (leaf(file).equals(leaf(name))) matching.add(file);
            candidates.add(file);
        }
        String path=(name.startsWith("textures/")?"":"textures/")+name+(name.endsWith(".png")?"":".png");
        if (has(path)) return path;
        if (matching.size()==1 && has(matching.iterator().next())) return matching.iterator().next();
        if (candidates.size()==1 || !candidates.isEmpty() && fallback.isBlank() &&
                (selected.isBlank() || selected.equals("-") || selected.equals("default"))) return candidates.iterator().next();
        // A pack with several skins must not silently substitute somebody else's texture.
        AvatarData.check(candidates.isEmpty());
        if (archive!=null) {
            archive.stream().map(e->e.getName()).filter(n->n.startsWith(prefix+"textures/") && n.endsWith(".png"))
                    .limit(2).forEach(n->candidates.add(n.substring(prefix.length())));
        } else try (var stream=Files.list(local("textures"))) {
            stream.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) && p.getFileName().toString().endsWith(".png"))
                    .limit(2).forEach(p->candidates.add("textures/"+p.getFileName()));
        }
        AvatarData.check(candidates.size()==1);
        return candidates.iterator().next();
    }
    public void close() throws IOException { if (archive!=null) archive.close(); }
}
