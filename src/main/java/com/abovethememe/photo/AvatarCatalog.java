package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Used only by the photo compiler thread. An ID selects a locally indexed entry.
 * Neither the name of a player nor any field received over the network becomes a path. */
final class AvatarCatalog {
    private record Pack(Path path,long revision) {}
    private record Edition(Pack pack,String texture) {}
    private final Path manual,ysm;
    private final Map<String,Pack> exact=new HashMap<>(),shortNames=new HashMap<>();
    private final Set<String> ambiguous=new HashSet<>();
    private final Map<Edition,AvatarData.Source> compiled=new LinkedHashMap<>(16,.75f,true);
    private long nextScan=Long.MIN_VALUE;

    AvatarCatalog(Path photos) {
        manual=photos.resolve("models");
        ysm=photos.toAbsolutePath().getParent().getParent().resolve("yes_steve_model");
    }
    private final Map<Path,Pack> inspected=new HashMap<>();
    private void index(Path root,Path path,long stamp) {
        String id=root.relativize(path).toString().replace('\\','/');
        String name=path.getFileName().toString();
        var pack=new Pack(path,stamp);
        exact.putIfAbsent(id,pack);
        exact.putIfAbsent(root.getFileName()+"/"+id,pack);
        var prior=shortNames.putIfAbsent(name,pack);
        if (prior!=null && !prior.equals(pack)) ambiguous.add(name);
    }
    private Pack find(String key) {
        var hit=exact.get(key);
        if (hit==null && !ambiguous.contains(key)) hit=shortNames.get(key);
        return hit;
    }
    // Stat the contents of selected folders only. A library may contain thousands of unused packs.
    private Pack inspect(Pack entry) throws IOException {
        if (!Files.isDirectory(entry.path,LinkOption.NOFOLLOW_LINKS)) return entry;
        var known=inspected.get(entry.path);
        if (known!=null) return known;
        long rev=0;
        try (var tree=Files.find(entry.path,12,(p,a)->a.isRegularFile() &&
                (p.toString().endsWith(".json") || p.toString().endsWith(".png")))) {
            for (var file:tree.limit(4096).toList()) {
                var info=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                rev+=Objects.hash(file,info.size(),info.lastModifiedTime());
            }
        }
        var pack=new Pack(entry.path,rev);
        inspected.put(entry.path,pack);
        return pack;
    }
    private void scan(Path dir) {
        if (!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)) return;
        try {
            Files.walkFileTree(dir,EnumSet.noneOf(FileVisitOption.class),17,new SimpleFileVisitor<>() {
                int count;
                @Override public FileVisitResult preVisitDirectory(Path path,BasicFileAttributes attr) throws IOException {
                    if (++count>8192) return FileVisitResult.TERMINATE;
                    if (!path.equals(dir) && Files.isRegularFile(path.resolve("ysm.json"),LinkOption.NOFOLLOW_LINKS)) {
                        index(dir,path,0);
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path path,BasicFileAttributes attr) {
                    if (++count>8192) return FileVisitResult.TERMINATE;
                    if (attr.isRegularFile() && path.getFileName().toString().endsWith(".zip"))
                        index(dir,path,Objects.hash(attr.size(),attr.lastModifiedTime()));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFileFailed(Path path,IOException error) { return FileVisitResult.CONTINUE; }
            });
        } catch (IOException failure) {
            AboveTheMemeMod.LOGGER.debug("Cannot index local YSM models",failure);
        }
    }
    AvatarData.Source load(String id,String texture,long tick) {
        if (tick>=nextScan) {
            exact.clear();shortNames.clear();ambiguous.clear();inspected.clear();
            scan(manual); // Retain explicit overrides from existing worlds.
            if (Files.isDirectory(ysm,LinkOption.NOFOLLOW_LINKS)) {
                scan(ysm.resolve("custom"));
                scan(ysm.resolve("builtin"));
            }
            nextScan=tick+200;
        }
        String key=id.replace('\\','/');
        Pack pack=find(key);
        if (pack==null && !ambiguous.contains(key) && !key.endsWith(".zip")) pack=find(key+".zip");
        if (pack==null && !ambiguous.contains(key) && key.endsWith(".zip")) pack=find(key.substring(0,key.length()-4));
        if (pack==null) return null;
        Edition edition;
        try { edition=new Edition(inspect(pack),texture); }
        catch (IOException | java.io.UncheckedIOException skipped) {
            AboveTheMemeMod.LOGGER.debug("YSM folder changed during indexing",skipped);
            return null;
        }
        if (compiled.containsKey(edition)) return compiled.get(edition);
        AvatarData.Source source=null;
        try {
            source=AvatarSource.compile(pack.path,texture);
        } catch (Exception | StackOverflowError invalid) {
            AboveTheMemeMod.LOGGER.warn("Could not record the selected YSM model {}",pack.path.getFileName(),invalid);
        }
        compiled.put(edition,source);
        if (compiled.size()>24) compiled.remove(compiled.keySet().iterator().next());
        return source;
    }
}
