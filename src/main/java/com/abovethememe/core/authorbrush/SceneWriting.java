package com.abovethememe.core.authorbrush;

import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorBrushNetworkHelper;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** One server-side path for inspecting and writing the thing under the nib.
 * A blank line only requests words. Resolve the original subject again on every stroke. */
public final class SceneWriting {
    private SceneWriting() {}
    public static final int REACH=32;

    // Retrying the same stroke must return its first receipt without spending tension
    // or replaying the bell. Edits with a new serial are deliberate new strokes.
    private static final java.util.Map<ServerPlayer,java.util.LinkedHashMap<AuthorFeatureActionPacket,InkReply>> RECEIPTS
            =new java.util.WeakHashMap<>();
    public static void handle(ServerPlayer writer, AuthorFeatureActionPacket request) {
        ModNetwork.sendToPlayer(writer,receipt(writer,request));
    }

    static InkReply receipt(ServerPlayer writer,AuthorFeatureActionPacket request) {
        boolean stroke=request.intParam()>0 && !request.strE().isBlank()
                && !StoryPage.TURN.equals(request.strA()) && !StoryPage.PREVIEW.equals(request.strA());
        var recent=stroke?RECEIPTS.computeIfAbsent(writer,k->new java.util.LinkedHashMap<>()):null;
        if (recent!=null && recent.containsKey(request)) return recent.get(request);
        InkReply receipt;
        try {
            receipt=edit(writer,request);
        } catch (Mistake e) {
            receipt=new InkReply(request.intParam(),false,e.getMessage(),"");
        } catch (RuntimeException e) {
            com.abovethememe.AboveTheMemeMod.LOGGER.warn("Cannot write brush subject {}",request.strA(),e);
            receipt=new InkReply(request.intParam(),false,"这个对象没有接下这一笔，请重新对准它试试","");
        }
        if (recent!=null && receipt.accepted() && receipt.words().isEmpty()) {
            recent.put(request,receipt);
            if (recent.size()>16) recent.remove(recent.keySet().iterator().next());
        }
        return receipt;
    }

    static InkReply edit(ServerPlayer writer, AuthorFeatureActionPacket request) {
        var level=writer.serverLevel();
        if (!BrushTraces.held(writer) || !writer.isAlive()) throw error("落笔时需要拿着作者之笔");
        if (!RealityLogRewriter.hasPermission(level.getServer(),writer)) throw error("当前世界未允许执笔");
        if (!level.dimension().location().toString().equals(request.strD())) throw error("已经离开这一页的维度");
        String scope=request.strA(), address=request.strB(), expected=request.strC(), line=request.strE().strip();
        int serial=request.intParam();
        if (StoryPage.TURN.equals(scope)) return StoryPage.turn(writer,serial,address,line);
        if (StoryPage.PREVIEW.equals(scope)) return StoryPage.preview(writer,serial,address,expected,line);
        if (FutureBook.PAGE.equals(scope) || (SELF.equals(scope) || BODY.equals(scope)) && FutureBook.accepts(line)) {
            Entity target=SELF.equals(scope) || FutureBook.PAGE.equals(scope) && address.isEmpty()?writer:near(writer,level,address);
            if (!(target instanceof ServerPlayer subject) || !subject.isAlive()) throw error("请把未来写在玩家身上");
            var book=InkArchive.book(level.getServer());
            if (book==null) throw error("这本手稿还没打开");
            if (line.isEmpty()) {
                int before=expected.isEmpty()?Integer.MAX_VALUE:integer(expected,1,Integer.MAX_VALUE);
                return words(serial,book.lines(writer,subject,before));
            }
            boolean recall=line.startsWith(FutureBook.REMOVE);
            if (!recall && !RealityLogRewriter.canSpendTension(writer)) throw error("叙事张力尚未平复");
            String summary=book.write(writer,subject,line);
            if (!recall) RealityLogRewriter.consumeTension(writer,3);
            BrushTraces.invalidate(writer);
            return new InkReply(serial,true,summary,"");
        }
        if (!line.isEmpty() && !line.equals(InkRevision.KEEP) && !line.equals(InkRevision.RELEASE)
                && !RealityLogRewriter.canSpendTension(writer)) throw error("叙事张力尚未平复");
        if (LiveScene.NOW.equals(scope) || LiveScene.HOLD.equals(scope)
                || LiveScene.RESUME.equals(scope) || LiveScene.PULSE.equals(scope)) return LiveScene.handle(writer,request);
        int entityId=-1, count=1, cost=3;
        BlockPos site=writer.blockPosition();
        AuthorInk.Kind kind=AuthorInk.Kind.SUBJECT;
        String note;
        switch (scope) {
            case LOG -> {
                int id=integer(address,0,Integer.MAX_VALUE);
                if (line.isEmpty()) return StoryPage.inspect(writer,serial,RealityLogLedger.findById(id));
                note=SceneHistory.write(writer,id,expected,line);
                // The historical rewrite owns the ledger, tension and its original ink mark.
                kind=null;
                cost=0;
            }
            case BODY, SELF -> {
                Entity subject=SELF.equals(scope)?writer:near(writer,level,address);
                if (!(subject instanceof LivingEntity body) || !body.isAlive()) throw error("这一位已经离开");
                if (line.isEmpty()) return words(serial,SceneBody.words(body),InkArchive.history(writer,body.getUUID(),null,"最新"));
                entityId=body.getId();
                note=SceneBody.write(writer,body,read(line,"名字"));
                site=body.blockPosition();
            }
            case OBJECT -> {
                Entity subject=near(writer,level,address);
                if (subject instanceof LivingEntity || subject instanceof ItemEntity) throw error("这支笔已指向别处");
                if (line.isEmpty()) return words(serial,SceneObjects.words(subject),InkArchive.history(writer,subject.getUUID(),null,"最新"));
                SuspendedInk.check(writer,subject);
                SceneObjects.write(writer,subject,read(line,subject instanceof net.minecraft.world.entity.decoration.ItemFrame?"物品":"名字"));
                entityId=subject.getId();
                site=subject.blockPosition();
                note="已改写"+subject.getName().getString();
            }
            case DROP, HAND -> {
                boolean otherHand=HAND.equals(scope);
                boolean mainBrush=writer.getMainHandItem().getItem() instanceof AuthorBrushItem;
                ItemEntity drop=null;
                if (!otherHand) {
                    if (!(near(writer,level,address) instanceof ItemEntity item)) throw error("物品已被拾起");
                    drop=item;
                    site=item.blockPosition();
                    entityId=item.getId();
                }
                ItemStack source=drop!=null?drop.getItem():mainBrush?writer.getOffhandItem():writer.getMainHandItem();
                if (source.isEmpty()) throw error("另一只手里还没有物品");
                if (!expected.equals(BuiltInRegistries.ITEM.getKey(source.getItem()).toString())) throw error("物品已经换了，重新看它一眼");
                if (line.isEmpty()) {
                    var options=SceneMatter.itemWords(source);
                    if (drop!=null) SceneObjects.physicalWords(options,drop);
                    return words(serial,options,InkArchive.item(writer,source,drop==null?null:drop.getUUID()));
                }
                var fields=read(line,"物品");
                if (drop!=null) {
                    var motion=new java.util.ArrayList<Runnable>();
                    for (String key:List.of("位置","动量","速度矢量","发光","无敌","静音","隐身","重力","无重力","燃烧"))
                        if (fields.containsKey(key)) motion.add(SceneObjects.physical(writer,drop,key,fields.remove(key)));
                    ItemStack revised=fields.isEmpty()?source:SceneMatter.item(writer,source,fields);
                    if (!fields.isEmpty()) drop.setItem(revised);
                    motion.forEach(Runnable::run);
                    site=drop.blockPosition();
                    source=revised;
                }
                else {
                    source=SceneMatter.item(writer,source,fields);
                    writer.setItemInHand(mainBrush?net.minecraft.world.InteractionHand.OFF_HAND:net.minecraft.world.InteractionHand.MAIN_HAND,source);
                    writer.getInventory().setChanged();
                    writer.containerMenu.broadcastChanges();
                }
                kind=AuthorInk.Kind.ITEM;
                note=source.getHoverName().getString()+" ×"+source.getCount();
            }
            case BLOCK -> {
                String[] a=coords(address);
                site=new BlockPos(integer(a[0],-30000000,30000000),integer(a[1],-30000000,30000000),integer(a[2],-30000000,30000000));
                if (writer.distanceToSqr(site.getX()+.5,site.getY()+.5,site.getZ()+.5)>REACH*REACH || !editable(level,site))
                    throw error("原处太远，走近再写");
                var source=level.getBlockState(site);
                if (!expected.equals(BuiltInRegistries.BLOCK.getKey(source.getBlock()).toString())) throw error("这里的方块已经换了");
                if (line.isEmpty()) {
                    var list=new java.util.ArrayList<>(InkFuture.words(level,site));
                    list.addAll(SceneMatter.blockWords(level,site,source));
                    return words(serial,list,InkArchive.at(writer,site));
                }
                if (InkFuture.law(line)) {
                    note=InkFuture.set(writer,site,line);
                    kind=AuthorInk.Kind.ZONE;
                    cost=5;
                    break;
                }
                count=SceneMatter.blocks(writer,level,site,source,read(line,"方块"));
                kind=AuthorInk.Kind.BLOCK;
                note="改写了 "+count+" 格";
            }
            case WORLD -> {
                if (line.isEmpty()) return words(serial,SceneLaws.words(level));
                note=SceneLaws.write(writer,read(line,"时间"));
                cost=5;
                kind=AuthorInk.Kind.ZONE;
            }
            default -> throw error("这页没有落笔处");
        }
        if (cost!=0) RealityLogRewriter.consumeTension(writer,cost);
        if (kind!=null) AuthorInk.mark(writer,kind,entityId,count,site);
        BrushTraces.invalidate(writer);
        if (WORLD.equals(scope) || LOG.equals(scope)) AuthorBrushNetworkHelper.sendSync(writer,0,-1);
        return new InkReply(serial,true,note,"");
    }

    private static InkReply words(int serial,List<String> entries,RealityLogEntry memory) {
        if (memory==null) return words(serial,entries);
        return new InkReply(serial,true,"","@memory\t"+memory.id()+"\n"+String.join("\n",entries));
    }
    private static InkReply words(int serial,List<String> entries) {
        return new InkReply(serial,true,"",String.join("\n",entries));
    }
    static String on(boolean value) { return value?"开":"关"; }
    static boolean clear(String value) {
        return "无".equals(value) || "清除".equals(value) || "去掉".equals(value) || "清空".equals(value);
    }
    static boolean editable(ServerLevel level,BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos) && level.hasChunkAt(pos);
    }
    private static Entity near(ServerPlayer author,ServerLevel level,String address) {
        UUID id;
        try { id=UUID.fromString(address); }
        catch (IllegalArgumentException e) { throw error("目标已经离开"); }
        var entity=level.getEntity(id);
        if (entity==null || entity.isRemoved() || entity.distanceToSqr(author)>REACH*REACH)
            throw error("目标已经离开，走近再写");
        return entity;
    }
}
