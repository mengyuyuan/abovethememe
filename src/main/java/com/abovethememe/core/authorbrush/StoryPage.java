package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.*;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** Private additions to an existing X reply. No inventory, body NBT or raw item data goes
 * onto the wire. Link rows carry IDs, not authority to mutate a different result. */
public final class StoryPage {
    public static final String PREVIEW="试写", TURN="翻阅";
    private StoryPage() {}

    private static String clean(String s) { return s.replace('\n',' ').replace('\r',' ').replace('\t',' '); }
    private static String limit(String s,int n) { return clean(s).substring(0,Math.min(s.length(),n)); }
    static String bells(ServerPlayer author) {
        var out=new StringBuilder();
        for (var p:InkBells.nearby(author).stream().limit(8).toList()) out.append("\n@bell\t").append(InkBells.format(p));
        return out.toString();
    }
    static InkReply live(ServerPlayer author,int serial,Entity obj) {
        String header="@live\t"+LiveScene.version(obj)+"\t"+LiveScene.pausable(obj)+"\t"+SuspendedInk.mine(author,obj);
        return new InkReply(serial,true,"",header+bells(author)+"\n"+String.join("\n",LiveScene.options(obj)));
    }
    static String row(ServerPlayer writer,RealityLogEntry e) {
        var v=e.toClientView();
        var at=InkArchive.point(e,writer.blockPosition());
        return String.join("\t","@event",String.valueOf(v.id()),v.categoryName(),clean(v.timestamp()),limit(v.text(),512),
                limit(v.subject(),128),limit(v.object(),128),limit(v.detail(),128),String.valueOf(v.count()),String.valueOf(v.saved()),
                InkBells.format(at),SceneHistory.current(e),String.valueOf(e.meta().getLong("storyDay")),
                String.valueOf(e.meta().getBoolean("kept")),String.valueOf(e.meta().getInt("revision")));
    }
    static InkReply inspect(ServerPlayer writer,int serial,RealityLogEntry e) {
        if (e==null || !InkArchive.visible(writer,e) || e.redacted() || e.locked()) throw error("这行经过已经合上了");
        var level=RealityLogRewriter.resolveDim(writer.serverLevel().getServer(),e.dimensionId());
        var info=new StringBuilder(row(writer,e));
        net.minecraft.nbt.CompoundTag meta=e.meta();
        var linked=InkArchive.related(e).stream().filter(other->InkArchive.visible(writer,other) && !other.redacted() && !other.locked() && other!=e).toList();
        var cause=linked.stream().filter(r->r.id()==meta.getInt("wound")).findFirst().orElse(null);
        if (cause==null) cause=linked.stream().filter(r->r.category()==RealityLogEntry.Category.EXPLOSION).findFirst().orElse(null);
        if (cause!=null) info.append("\n@cause\t").append(cause.id());
        for (var r:linked) {
            if (r==cause || r.category()==RealityLogEntry.Category.EXPLOSION) continue;
            if (e.category()==RealityLogEntry.Category.DEATH || e.category()==RealityLogEntry.Category.DAMAGE &&
                    r.id()!=meta.getInt("fatal") && r.id()<e.id()) continue;
            info.append("\n@then\t").append(r.id()).append("\t").append(limit(r.meta().getString("inkObject"),64));
            if (info.length()>1700) break;
        }
        var trade=InkVillage.last(e);
        if (trade!=null) info.append("\n@trade\t").append(trade.id()).append("\t").append(limit(trade.meta().getString("inkSubject"),64));
        if (meta.contains("profession")) info.append("\n@profession\t").append(clean(meta.getString("profession"))).append("\t").append(meta.getInt("rank"));
        if (meta.contains("launch")) info.append("\n@launch\t").append(InkBells.format(BlockPos.of(meta.getLong("launch"))));
        if (meta.getBoolean("projectile") || e.category()==RealityLogEntry.Category.EXPLOSION) info.append(bells(writer));
        if (meta.contains("lastDraft")) {
            String draft=meta.getString("lastDraft");
            if (draft.startsWith("敲钟=") || draft.equals("敲响钟")) draft="敲响了钟";
            if (draft.contains("对象#")) draft="转给"+meta.getString("inkObject");
            info.append("\n@draft\t").append(limit(draft,160));
        }
        if (meta.contains("lastBefore")) info.append("\n@before\t").append(limit(meta.getString("lastBefore"),160))
                .append("\t").append(limit(meta.getString("priorSubject"),96))
                .append("\t").append(limit(meta.getString("priorObject"),96))
                .append("\t").append(limit(meta.getString("priorDetail"),96)).append("\t").append(meta.getInt("priorCount"));
        if (e.category()==RealityLogEntry.Category.DEATH && meta.getBoolean("isPlayer") && !e.entityUuids().isEmpty()) {
            var player=level.getServer().getPlayerList().getPlayer(e.entityUuids().get(0));
            if (player==null || player.isAlive()) info.append("\n@state\t").append(player==null?"本人已经离线":"本人已经醒来");
        }
        if (writer.level()==level && e.originPos().distSqr(writer.blockPosition())>BrushTraces.RANGE*BrushTraces.RANGE)
            info.append("\n@away\t").append(InkBells.format(e.originPos()));
        var words=new LinkedHashSet<String>(InkRevision.choices(writer,level,e));
        if (!meta.getBoolean("trade") && !InkGrudge.memory(e) && !meta.getBoolean("landing") && !meta.contains("lifeEnded") && !meta.getBoolean("superseded")
                && !(meta.getBoolean("isPlayer") && e.category()==RealityLogEntry.Category.DEATH && info.indexOf("@state")>=0)) {
            try { words.addAll(SceneHistory.words(writer,e.id())); }
            catch (Mistake unavailable) { info.append("\n@state\t").append(clean(unavailable.getMessage())); }
        }
        return new InkReply(serial,true,"",info+"\n"+String.join("\n",words));
    }

    static InkReply turn(ServerPlayer writer,int serial,String address,String direction) {
        var sl=writer.serverLevel();
        var current=RealityLogLedger.findById(integer(address,1,Integer.MAX_VALUE));
        if (current==null || !InkArchive.visible(writer,current) || !sl.dimension().location().toString().equals(current.dimensionId())) throw error("原处已不在这一页");
        if (direction.equals("重读")) return inspect(writer,serial,current);
        if (direction.startsWith("关联=")) {
            int target=integer(direction.substring(3),1,Integer.MAX_VALUE);
            var last=InkVillage.last(current);
            if (last!=null && last.id()==target) return inspect(writer,serial,last);
            for (var e:InkArchive.related(current)) if (e.id()==target) return inspect(writer,serial,e);
            throw error("没有证据指向这一句");
        }
        RealityLogEntry chosen;
        boolean byPerson=direction.startsWith("随人=");
        if (byPerson) {
            var which=direction.substring(3).split(",",2);
            if (which.length!=2 || !List.of("之前","之后","最新").contains(which[1])) throw error("没有选中一段经历");
            direction=which[1];
            chosen=InkArchive.history(writer,LiveScene.uuid(which[0]),current,direction);
        } else chosen=InkArchive.turn(writer,current,direction);
        if (chosen==null) throw error("之前".equals(direction)?"这里留存的第一行":"这里留存的最后一行");
        InkReply page=inspect(writer,serial,chosen);
        return byPerson?new InkReply(serial,true,page.message(),page.words()+"\n@following"):page;
    }

    static InkReply preview(ServerPlayer writer,int serial,String address,String expected,String line) {
        var e=RealityLogLedger.findById(integer(address,1,Integer.MAX_VALUE));
        if (e==null || !InkArchive.visible(writer,e) || e.redacted() || e.locked())
            throw error("这一句有了新变化，原稿还在");
        var sl=RealityLogRewriter.resolveDim(writer.serverLevel().getServer(),e.dimensionId());
        var positions=new ArrayList<BlockPos>();
        String raw=meaning(e.category().name(),line,e.meta().getString("inkObject"));
        InkRevision.verify(e,expected,raw);
        String detail=InkRevision.preview(writer,sl,e,raw,positions);
        var body=new StringBuilder();
        for (var p:positions.stream().limit(48).toList()) body.append(InkBells.format(p)).append("\n");
        return new InkReply(serial,true,detail,body.toString());
    }
}
