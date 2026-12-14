package com.abovethememe.core.authorbrush;

import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.StoryProofPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

import static com.abovethememe.core.authorbrush.StoryScriptCompiler.*;

/** Drafts live only for the connection. A receipt authorizes exactly the version the server showed. */
public final class StoryProof {
    public static final int READ=0, BELL=1, CORNER_A=2, CORNER_B=3, WRITE=4, WITHDRAW=5, SAVE=6;
    public static final int READY=1, LISTENING=2, HELD=4, CAN_SAVE=8, DONE=16;
    private static final Map<ServerPlayer,Draft> drafts=new WeakHashMap<>();
    private static final Pattern VAGUE=Pattern.compile("它们?|(?<!其)他们?|她们?|那只|该目标|其(?!他|余|中)");
    private static final Pattern RESOURCE=Pattern.compile("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}");
    private static boolean known(String name) {
        var id=net.minecraft.resources.ResourceLocation.tryParse(name);
        return id!=null && (BuiltInRegistries.ENTITY_TYPE.containsKey(id) || BuiltInRegistries.ITEM.containsKey(id)
                || BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.MOB_EFFECT.containsKey(id)
                || BuiltInRegistries.POTION.containsKey(id) || BuiltInRegistries.FLUID.containsKey(id));
    }
    private StoryProof() {}

    private static final class Draft {
        DawnBook.Court court;
        String receipt="", text="", preview="";
        UUID page, victim, target;
        long until;
        int flags;
        java.lang.ref.WeakReference<BellBlockEntity> selected=new java.lang.ref.WeakReference<>(null);

        Draft(ServerPlayer author,DawnBook.Page current) {
            court=current==null?new DawnBook.Court(DawnBook.Court.dim(author.serverLevel()),null,null,null):current.court;
        }
        String pick(ServerPlayer author,int part,String location) {
            if (!(author.getMainHandItem().getItem() instanceof AuthorBrushItem
                    || author.getOffhandItem().getItem() instanceof AuthorBrushItem)) return "请手持作者之笔再收录";
            var sl=author.serverLevel();
            var hit=author.pick(24,1,false);
            // The use packet can precede the final look packet. Recast to the indicated surface
            // from the real server eye. Neither a remote coordinate nor a hit behind a wall is trusted.
            if (!location.isBlank()) {
                String[] parts=location.split(",",-1);
                if (parts.length!=4) return "取景已失效，请重新收录";
                try {
                    var selectedPos=BlockPos.of(Long.parseLong(parts[0]));
                    var point=new net.minecraft.world.phys.Vec3(Double.parseDouble(parts[1]),
                            Double.parseDouble(parts[2]),Double.parseDouble(parts[3]));
                    var eye=author.getEyePosition();
                    var ray=point.subtract(eye);
                    if (!(ray.lengthSqr()<=24*24) || selectedPos.distToCenterSqr(point)>.76
                            || !court.visible(author,selectedPos)) return "取景过远或不可操作";
                    var clipped=sl.clip(new net.minecraft.world.level.ClipContext(eye,point.add(ray.normalize().scale(.005)),
                            net.minecraft.world.level.ClipContext.Block.OUTLINE,
                            net.minecraft.world.level.ClipContext.Fluid.NONE,author));
                    if (clipped.getType()!=HitResult.Type.BLOCK || !clipped.getBlockPos().equals(selectedPos))
                        return "视线被挡，请靠近后重选";
                    hit=clipped;
                } catch (NumberFormatException malformed) { return "取景失效，请重选"; }
            }
            if (!(hit instanceof BlockHitResult block) || hit.getType()!=HitResult.Type.BLOCK
                    || !court.visible(author,block.getBlockPos())) return "准星未指向 24 格内可操作的方块";
            var pos=block.getBlockPos().immutable();
            if (part==BELL) {
                if (!(sl.getBlockEntity(pos) instanceof BellBlockEntity be)) return "「这座钟」请指向钟身";
                selected=new java.lang.ref.WeakReference<>(be);
            }
            String dim=DawnBook.Court.dim(sl);
            if (!court.dimension().equals(dim)) court=new DawnBook.Court(dim,null,null,null);
            court=new DawnBook.Court(dim,part==BELL?pos:court.bell(),part==CORNER_A?pos:court.a(),part==CORNER_B?pos:court.b());
            return "";
        }
    }
    static void forget(ServerPlayer author) { drafts.remove(author); }

    static boolean targeted(StoryBeat beat) {
        return beat.actions().stream().anyMatch(a->switch(a.kind()) {
            case WRITE_REGISTRY_EFFECT,REPLAY_BRUSH_EFFECTS,NARRATIVE_KILL,MAKE_FRAGILE,MORPH_ENTITY,
                    PACIFY_SLEEP,LEVITATE_LAUNCH,TIME_FREEZE,FULL_HEAL,SET_ENTITY_HP -> true;
            default -> false;
        });
    }

    static String error(ServerPlayer actor,List<StoryBeat> beats,LivingEntity aimed) {
        boolean antecedent=false;
        for (var beat:beats) {
            var names=RESOURCE.matcher(beat.clause());
            while (names.find()) if (!known(names.group()))
                return "「"+names.group()+"」未找到对应的生物、物品、方块或状态，请检查模组";
            var pronoun=VAGUE.matcher(beat.clause());
            if (!antecedent && pronoun.find() && beat.actions().stream().noneMatch(a->a.kind()==ActionKind.ANOMALY_RULE))
                return "「"+pronoun.group()+"」没有明确前文，请写「自己」或「准星前的生物」";
            for (var a:beat.actions()) {
                if (a.kind()==ActionKind.WRITE_REGISTRY_EFFECT && BrushImprint.resolve(a.paramA())==null)
                    return "「"+a.paramA()+"」状态未注册，检查模组或拼写";
                if (a.kind()==ActionKind.MOD_SPAWN_RULE && !a.boolParam()
                        && BuiltInRegistries.ENTITY_TYPE.keySet().stream().noneMatch(id->id.getNamespace().equals(a.paramA())))
                    return "「"+a.paramA()+"」没有注册生物，检查模组";
            }
            if (targeted(beat) && beat.subject()==SubjectSelector.AIMED_OR_NEAREST) {
                if (aimed==null) return "「"+clip(beat.clause())+"」找不到目标，请瞄准生物";
                if (!BrushImprint.validTarget(actor,aimed))
                    return "「"+aimed.getName().getString()+"」无权改写此目标，请检查玩家保护和权限";
            }
            if (beat.understood() && (targeted(beat) || beat.subject()==SubjectSelector.SELF
                    || beat.subject()==SubjectSelector.NEARBY_HOSTILES
                    || beat.actions().stream().anyMatch(a->a.kind()==ActionKind.SUMMON_ENTITY))) antecedent=true;
        }
        return "";
    }
    private static String clip(String text) {
        return text.length()>36?text.substring(0,35)+"…":text;
    }
    private static String pos(BlockPos p) { return p==null?"未收录":p.getX()+","+p.getY()+","+p.getZ(); }
    private static UUID id(DawnBook.Page page) { return page==null?null:page.id; }
    private static UUID victim(DawnBook.Page page) { return page==null?null:page.victim; }

    public static void handle(ServerPlayer author,int operation,String text,String receipt) {
        if (operation<READ || operation>SAVE || text.length()>1000) return;
        var reply=review(author,operation,text,receipt);
        ModNetwork.sendToPlayer(author,reply);
    }

    public static StoryProofPacket review(ServerPlayer author,int op,String text,String receipt) {
        var sl=author.serverLevel();
        var server=sl.getServer();
        if (!author.isAlive() || author.isSpectator() || !AuthorBrushItem.hasAuthorBrushInInventory(author)
                || !RealityLogRewriter.hasPermission(server,author) || WorldConceptHandler.isActionFrozen(author)) {
            forget(author);
            return new StoryProofPacket("",0,"「执笔人」权限不足、缺少笔或正处于时停","","","");
        }
        var book=DawnBook.get(server);
        var page=book.page(author);
        long now=server.overworld().getGameTime();
        Draft draft=drafts.computeIfAbsent(author,key->new Draft(key,book.page(key)));
        boolean commit=op==WRITE || op==WITHDRAW || op==SAVE;
        boolean current=!draft.receipt.isEmpty() && draft.receipt.equals(receipt) && now<=draft.until
                && draft.text.equals(text) && java.util.Objects.equals(draft.page,id(page))
                && java.util.Objects.equals(draft.victim,victim(page));
        String problem="";
        String done="";
        if (commit && (!current || op==WRITE && (draft.flags&READY)==0)) problem="校样已变化，请核对后再确认";
        if (op>=BELL && op<=CORNER_B) problem=draft.pick(author,op,receipt);
        var clause=DawnClause.read(text);
        var court=draft.court;
        String details="";
        UUID target=null;
        if (op==WITHDRAW || op==SAVE) {
            if (problem.isEmpty()) {
                if ((draft.flags & (op==SAVE?CAN_SAVE:LISTENING|HELD))==0) problem="校样未授权该项操作";
                else problem=book.withdraw(author,op==SAVE);
                if (problem.isEmpty()) done=op==SAVE?"已改写为存活":draft.victim!=null?"已撤回 · 继续本次结算":"已撤回 · 停止听钟";
            }
        } else if (text.trim().startsWith(AuthoredLaws.RECALL)) {
            var laws=com.abovethememe.world.AuthorRealityWorldData.get(server).authoredLaws;
            var plan=laws.recall(author,text.trim(),false);
            details=plan.details();
            if (problem.isEmpty() && !plan.ready()) problem=plan.note();
            if (op==WRITE && problem.isEmpty()) {
                if (!draft.preview.equals(details)) problem="法则现值已变化，请重新校对";
                else {
                    var applied=laws.recall(author,text.trim(),true);
                    if (applied.ready()) done="已撤回本人的法则";
                    else problem=applied.note();
                }
            }
        } else if (clause!=null) {
            if (problem.isEmpty()) problem=clause.problem();
            if (problem.isEmpty()) problem=court.problem(author);
            if (problem.isEmpty() && page!=null && page.victim!=null) problem="请先处理已留下的最后一息";
            if (problem.isEmpty()) {
                var bell=(BellBlockEntity)sl.getBlockEntity(court.bell());
                if (op==WRITE && draft.selected.get()!=bell) problem="「这座钟」已变化，请重新收录";
                if (op!=WRITE) draft.selected=new java.lang.ref.WeakReference<>(bell);
            }
            if (op==WRITE && problem.isEmpty() && current && (draft.flags & READY)!=0) {
                problem=book.write(author,court,clause.strikes());
                if (problem.isEmpty()) done="已立下候晓 · 从零开始听钟";
            }
            details="钟 "+pos(court.bell())+"  甲 "+pos(court.a())+"  乙 "+pos(court.b())+"\n"+court.range()
                    +"\n"+(clause.strikes()==0?"请按范例写明响数":clause.strikes()+" 次独立敲响 → 院内首个倒下的普通生物")
                    +"\n只等一次日出 · 仅 1 名 · 立律后 24000 刻内触发"
                    +"\n不含玩家、有主生物、无敌或生命上限超过 100 者";
        } else {
            var beats=StoryScriptCompiler.compile(text);
            boolean aim=beats.stream().anyMatch(b->targeted(b) && b.subject()==SubjectSelector.AIMED_OR_NEAREST);
            var entity=aim?StoryDirectorScheduler.proofTarget(author):null;
            if (entity!=null) target=entity.getUUID();
            if (problem.isEmpty()) problem=text.isBlank()?"请先写下愿望":error(author,beats,entity);
            if (problem.isEmpty() && op==WRITE && !java.util.Objects.equals(target,draft.target))
                problem="目标已变化，请重新核对";
            var lines=new StringBuilder();
            if (entity!=null) lines.append("当前目标 · ").append(clip(entity.getName().getString())).append('\n');
            for (var beat:beats) {
                lines.append(beat.understood()?beat.previewSummary():"仅旁白 · 未识别「"+clip(beat.clause())+"」").append('\n');
                if (lines.length()>3900) break;
            }
            details=lines.toString();
            if (op==WRITE && current && problem.isEmpty() && (draft.flags & READY)!=0) {
                StoryDirectorScheduler.enqueueReviewed(author,text,target);
                done="剧本已交付 · 以各幕执行结果为准";
            }
        }
        page=book.page(author);
        int flags=done.isEmpty()?(problem.isEmpty() && op<=CORNER_B?READY:0):DONE;
        if (page!=null && !page.committed)
            flags|=page.victim==null?LISTENING:HELD|(DawnBook.canSave(author)?CAN_SAVE:0);
        draft.flags=flags;
        draft.receipt=UUID.randomUUID().toString();
        draft.page=id(page);
        draft.victim=victim(page);
        draft.target=target;
        draft.preview=details;
        draft.text=text;
        draft.until=now+1200;
        String status=page==null?"":page.status(now);
        String origin=page==null?"":page.court.dimension()+" · 钟 "+pos(page.court.bell())+" · "+page.court.range();
        return new StoryProofPacket(draft.receipt,flags,done.isEmpty()?problem:done,details,status,origin);
    }
}
