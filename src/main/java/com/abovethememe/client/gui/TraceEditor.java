package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.InkReply;
import com.abovethememe.core.authorbrush.InkBells;
import com.abovethememe.core.authorbrush.LiveScene;
import com.abovethememe.core.authorbrush.StoryPage;
import com.abovethememe.core.authorbrush.InkSentence;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Ink floats around the original subject. An edit never retargets a moving entity. */
final class TraceEditor extends Screen {
    private static int sequence;
    private InkMargin margin=new InkMargin();
    private final Map<String,InkMoment.Aim> picked=new HashMap<>();
    private InkMoment.Aim target;
    private String part="",following="";
    private int memory;
    private FutureQuill future;
    private int futureQuery;
    private boolean playerPage() {
        return (InkSentence.BODY.equals(focus.scope()) || InkSentence.SELF.equals(focus.scope()))
                && focus.entity() instanceof net.minecraft.world.entity.player.Player;
    }
    private void openFuture() {
        if (!playerPage() || pending>0 || done || reading || future!=null) return;
        future=new FutureQuill(words,draft);
        target=null;
        input.setValue(future.initial());
        futureTab(future.tab);
        requestLines("");
    }
    private void requestLines(String earlier) {
        if (future==null || futureQuery>0) return;
        futureQuery=++sequence;
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,
                futureQuery,FutureQuill.PAGE,focus.address(),earlier,dimension,""));
    }
    private void futureTab(String tab) {
        if (pending>0 || done) return;
        search(false);
        future.tab=tab;
        turned=clock();
        filter("");
        setFocused(input);
    }
    private void leaveFuture() {
        if (future==null || done || pending>0) return;
        String old=future.present();
        future=null;futureQuery=0;searching=false;
        input.setValue(old);
        filter("");
        turned=clock();
        setFocused(input);
    }
    private void fragment(String word) {
        if (word.equals("更早的句子")) { requestLines(future.next); return; }
        try {
            String changed=future.choose(word,draft);
            if (changed.length()>1024) throw InkSentence.error("这句太长了，请分两句写");
            input.setValue(changed);
            if (word.contains("=") && changed.endsWith(word)) input.setHighlightPos(changed.lastIndexOf('=')+1);
            futureTab(future.tab);
        } catch (InkSentence.Mistake e) {problem=e.getMessage();}
    }
    private boolean aiming,dragging,checkHold,starting,reading;
    private int control,proof,age,heldTicks,proofAt=-1,nextCheck,misses;
    private int dragX,dragY;
    private int pageSize() {
        if (future!=null) return y-nav<114?2:y-nav<141?4:6;
        if (!InkMargin.active(focus)) return 6;
        return y-nav<120?2:y-nav<152?4:6;
    }
    private final Screen parent;
    private final List<SceneFocus> pages;
    private final Map<String,String> drafts=new HashMap<>();
    private final InkPage ink=new InkPage();
    private final InkLexicon lexicon=new InkLexicon();
    private final Map<String,List<String>> choices=new HashMap<>();
    private final String dimension;
    private SceneFocus focus;
    private InkContour contour;
    private Map<String,String> edits=Map.of();
    private final java.util.Set<String> alternatives=new java.util.HashSet<>();
    private int page,query,submission;
    private List<String> words=List.of(),visible=List.of();
    private EditBox input;
    private int x,y,span,nav,foot;
    private String draft="",problem="";
    private boolean searching,done;
    private long pending,turned;

    TraceEditor(Screen parent,List<SceneFocus> targets) {
        super(Component.literal("执笔"));
        this.parent=parent;
        pages=new ArrayList<>(targets);
        dimension=Minecraft.getInstance().level.dimension().location().toString();
    }
    static void open(SceneFocus first) {
        var mc=Minecraft.getInstance();
        if (first==null || mc.level==null || mc.player==null) return;
        var other=SceneFocus.scan(null);
        other.removeIf(t->t.scope().equals(first.scope()));
        other.add(0,first);
        mc.setScreen(new TraceEditor(mc.screen,other));
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (minecraft.player==null || minecraft.level==null || !dimension.equals(minecraft.level.dimension().location().toString())) {
            super.onClose();
        } else minecraft.setScreen(parent);
    }
    @Override protected void init() {
        ink.fit(width,height,true);
        span=Math.min(350,width-48);
        x=(width-span)/2;
        nav=Math.max(14,ink.book.top()+5);
        foot=Math.min(height-53,ink.book.bottom()-9);
        y=foot-32;
        String previous=input==null?"":input.getValue();
        input=new EditBox(font,x+6,y+1,span-12,13,title);
        input.setBordered(false);
        input.setTextColor(0xFFFFF3DE);
        input.setMaxLength(1024);
        input.setResponder(s->{
            problem="";
            if (searching) filter(s);
            else {
                if (target!=null && !s.equals(target.text())) target=null;
                draft=s;
                proof=0;
                margin.sites.clear();
                margin.preview="";
                margin.invalid=false;
                proofAt=focus.trace()!=null && !s.isBlank()?age+4:-1;
                if (future!=null) {
                    future.read(s);
                    contour=null; edits=Map.of();
                    return;
                }
                contour=InkContour.read(focus,s);
                preview();
            }
        });
        addRenderableWidget(input);
        setInitialFocus(input);
        if (focus==null) choose(pages.get(0));
        else input.setValue(previous);
    }
    private void choose(SceneFocus next) {
        if (pending>0 || done || next==focus) return;
        leaveFuture();
        if (focus!=null) { saveLine(); release(); }
        margin=new InkMargin();
        target=null; part=""; following=""; memory=0; aiming=dragging=false;
        proof=control=0; proofAt=-1; heldTicks=misses=0; nextCheck=age+6;
        checkHold=focus==null && LiveScene.NOW.equals(next.scope());
        input.visible=true;
        focus=next;
        searching=false;
        words=visible=List.of();
        choices.clear();
        lexicon.bind(new ArrayList<>());
        alternatives.clear();
        edits=Map.of();
        choices.put("身份",List.of("原样","友军","旁观"));
        choices.put("天气",List.of("晴","雨","雷暴"));
        choices.put("锁定天气",List.of("无","晴","雨","雷暴"));
        choices.put("锁定时间",List.of("无","白天","夜晚"));
        choices.put("敌意",List.of("正常","和平","混乱"));
        choices.put("轮廓",List.of("方形","圆盘","圆环","方框"));
        choices.put("羊毛",List.of("白","橙","品红","淡蓝","黄","黄绿","粉","灰","淡灰","青","紫","蓝","棕","绿","红","黑"));
        page=0;
        ink.turn(false);
        turned=clock();
        contour=null;
        draft=drafts.getOrDefault(focus.key(),"");
        target=picked.get(focus.key());
        input.setValue(draft);
        input.setHighlightPos(0);
        setFocused(input);
        problem="";
        inspect("");
    }
    private void filter(String s) {
        if (future!=null) { visible=future.words(s); page=0; return; }
        var found=lexicon.filter(words,s,draft);
        visible=part.isEmpty() || searching?found:found.stream().filter(this::matchesPart).toList();
        if (visible.isEmpty() && !part.isBlank() && !searching) { part=""; visible=found; }
        page=0;
    }
    private void search(boolean enabled) {
        if (pending>0 || done || searching==enabled) return;
        searching=enabled;
        input.setValue(searching?"":draft);
        filter("");
        setFocused(input);
    }
    private boolean matchesPart(String value) {
        String name=InkLexicon.key(value);
        return switch(part) {
            case "引信" -> name.equals("引信");
            case "动作" -> name.matches("熄灭|绽成焰火|扑向骨头|追逐|折返|擦过.*|转向.*|敲响钟|躲过了|原地长出一棵树|每天清晨开一朵花|让花期结束|它只打了个喷嚏");
            case "结果","数值" -> name.matches("伤害|治疗|转给|减半|擦过.*|取回这一笔");
            case "载体" -> name.matches("换成鸡蛋|化成花|明早送给.*");
            case "缺口" -> name.matches("保留|填成|只补缺口|修墙并救人|取回这一笔");
            case "本身" -> name.matches("回到现场|躲过了|复活.*|村民都活了下来|同日附近村民都活了下来|铁傀儡及时赶到|认我为救命恩人");
            case "归属" -> name.matches("归属|折返|转向我");
            default -> true;
        };
    }
    private void saveLine() {
        drafts.put(focus.key(),draft);
        if (target==null) picked.remove(focus.key()); else picked.put(focus.key(),target);
    }
    private void sendAs(int serial,String scope,String text) {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,
                serial,scope,focus.address(),focus.expect(),dimension,text));
    }
    private void memory() {
        if (memory<=0 || pending>0 || reading || done) return;
        reading=true;
        query=++sequence;
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,
                query,InkSentence.LOG,Integer.toString(memory),"",dimension,""));
    }
    private void inspect(String direction) {
        if (done || pending>0) return;
        query=++sequence;
        reading=true;
        if (!following.isBlank() && List.of("之前","之后","最新").contains(direction))
            direction="随人="+following+","+direction;
        sendAs(query,direction.isEmpty()?focus.scope():StoryPage.TURN,direction);
    }
    private void release() {
        if (focus!=null && (starting || margin.held) && LiveScene.NOW.equals(focus.scope())
                && minecraft!=null && minecraft.getConnection()!=null) sendAs(++sequence,LiveScene.RESUME,"");
        starting=margin.held=checkHold=false;
        control=0;
    }
    @Override public void removed() {
        release();
        super.removed();
    }
    private void suspend() {
        checkHold=false;
        if (margin.held || starting) {release();return;}
        if (!LiveScene.NOW.equals(focus.scope())) return;
        starting=true;
        sendAs(control=++sequence,LiveScene.HOLD,"");
    }
    private String written() {
        if (future!=null) return future.submit(draft.strip());
        if (playerPage() && com.abovethememe.core.authorbrush.FutureLine.starts(draft)) return draft.strip();
        if (target!=null && target.text().equals(draft)) return target.draft();
        String raw=draft.strip();
        if (focus.trace()!=null) {
            var event=focus.trace().entry();
            String plain=InkSentence.meaning(event.categoryName(),raw,TraceStory.localized(event.object()));
            if (!margin.bells.isEmpty()) {
                var bell=com.abovethememe.core.authorbrush.InkBells.format(margin.bells.get(0));
                if (plain.equals("敲响钟")) return "敲钟="+bell;
                if (plain.matches("(下次|以后)(爆炸修墙|爆炸修街|来箭敲钟|苦力怕打喷嚏)")) return plain+"="+bell;
            }
            if (!plain.equals(InkSentence.normal(raw))) return plain;
        }
        if (LiveScene.NOW.equals(focus.scope()) && !margin.bells.isEmpty()
                && "转向钟".equals(InkSentence.meaning(LiveScene.NOW,raw,"")))
            return "敲钟="+com.abovethememe.core.authorbrush.InkBells.format(margin.bells.get(0));
        if (LiveScene.NOW.equals(focus.scope()) || raw.startsWith("下次") || raw.startsWith("以后")
                || raw.startsWith("撤回钟律=") || raw.startsWith("敲钟=")
                || focus.trace()!=null && (words.contains(raw) && !raw.contains("=")
                || raw.matches("回到现场|原地长出一棵树|村民都活了下来|躲过了|只补缺口|只救回遇难者|修墙并救人|它只打了个喷嚏|取回这一笔|留底|松开留底|擦过.*|转向钟|敲响钟|减半"))) return raw;
        return lexicon.resolveLine(focus,draft);
    }
    private void pick(InkMoment.Aim a) {
        if (a==null) { problem="把笔尖移到目标身上";return; }
        search(false);
        target=a;
        input.visible=true;
        input.setValue(a.text());
        aiming=dragging=false;
        setFocused(input);
    }
    private void aim(boolean enable) {
        if (enable) search(false);
        aiming=enable;
        dragging=false;
        input.visible=!enable;
        setFocused(enable?null:input);
        problem="";
    }
    private void act(String what) {
        if (pending>0 || done) return;
        if (what.startsWith("关联=") || what.equals("最新")) {inspect(what);return;}
        switch(what) {
            case "停" -> suspend();
            case "此地" -> {
                following="";
                margin.following=false;
            }
            case "提交" -> submit(false);
            case "取景" -> aim(true);
            case "选取" -> { dragging=true;dragX=ink.mx;dragY=ink.my; }
            case "留底","松开留底" -> insert(what);
            case "回看" -> {
                if (words.contains("取回这一笔")) insert("取回这一笔");
                else problem=margin.before+"  →  "+margin.after;
            }
            case "来源" -> {
                if (!margin.earlier.isBlank()) inspect("关联="+margin.earlier);
                else if (!margin.effects.isEmpty()) inspect("关联="+margin.effects.get(0));
                else problem="这已经是记下的第一句";
            }
            default -> {
                search(false);
                part="全部".equals(what) || part.equals(what)?"":what;
                filter("");
                turned=clock();
                if ("引信".equals(part)) words.stream().filter(t->t.startsWith("引信=")).findFirst().ifPresent(this::insert);
                if ("数值".equals(part)) words.stream().filter(t->t.startsWith("伤害=")).findFirst().ifPresent(this::insert);
            }
        }
    }
    private void submit(boolean erase) {
        if (pending>0 || done) return;
        if (searching) {
            if (!visible.isEmpty()) insert(visible.get(page*pageSize()));
            return;
        }
        if (reading && InkMargin.active(focus)) { problem="等这一句显出来";return; }
        if (!erase && draft.isBlank()) { problem="点选一个词，或直接写下新的值"; return; }
        try {
            String line=erase?"涂掉":written();
            if (line.isBlank()) throw InkSentence.error("先写下要改的词");
            submission=++sequence;
            pending=clock();
            problem="";
            sendAs(submission,future==null?focus.scope():FutureQuill.PAGE,line);
        } catch (InkSentence.Mistake e) {
            problem=e.getMessage();
        }
    }
    void answer(InkReply reply) {
        if (done || reply.serial()<=0) return;
        if (future!=null && reply.serial()==futureQuery) {
            futureQuery=0;
            if (!reply.accepted()) { problem=reply.message();return; }
            int previous=page;
            future.accept(reply.words());
            if (future.tab.equals("已写")) {
                filter(searching?input.getValue():"");
                page=Math.min(previous,Math.max(0,(visible.size()-1)/pageSize()));
            }
            return;
        }
        if (reply.serial()==control) {
            control=0;
            starting=false;
            margin.held=reply.accepted() && reply.words().isEmpty();
            if (!reply.accepted()) problem=reply.message();
            else if (!reply.words().isEmpty()) inspect("");
            return;
        }
        if (reply.serial()==proof) {
            proof=0;
            margin.preview=reply.message();
            margin.invalid=!reply.accepted();
            margin.sites.clear();
            if (reply.accepted()) for (String p:reply.words().split("\\n"))
                if (!p.isBlank()) margin.sites.add(InkBells.parse(p));
            return;
        }
        if (reply.serial()==query && reading) {
            reading=false;
            if (!reply.accepted()) {
                problem=reply.message();
                if (LiveScene.NOW.equals(focus.scope())) misses++;
                return;
            }
            var returned=new ArrayList<String>();
            var next=focus;
            var content=new InkMargin();
            int past=0;
            alternatives.clear();
            for (String line:reply.words().split("\n")) {
                if (line.isBlank()) continue;
                if (focus.trace()!=null || next.trace()!=null) {
                    if (line.equals("留底") || line.equals("松开留底")) { content.pin=true;continue; }
                }
                if (line.startsWith("@memory\t")) {
                    past=Integer.parseInt(line.substring(8));
                    continue;
                }
                if (line.startsWith("@") && (InkMargin.active(focus) || next.trace()!=null || line.startsWith("@event\t"))) {
                    next=content.read(line,next);
                    continue;
                }
                int split=line.indexOf('\t');
                if (split>=0) {
                    choices.put(InkLexicon.key(line),List.of(line.substring(split+1).split("\\|")));
                    line=line.substring(0,split);
                }
                returned.add(line);
            }
            var previousTarget=target;
            boolean moved=!next.key().equals(focus.key());
            boolean caught=moved && LiveScene.NOW.equals(focus.scope());
            if (moved) {
                saveLine();
                release();
                searching=false;
                part="";
                choices.clear();
                aiming=dragging=false;
                input.visible=true;
                turned=clock();
            }
            if (next!=focus) {
                if (!InkMargin.active(focus) && next.trace()!=null) {
                    // Keep the body/block page and any draft on it one Tab away.
                    pages.removeIf(p->p.trace()!=null);
                    pages.add(pages.indexOf(focus),next);
                    if (focus.entity()!=null && !InkSentence.DROP.equals(focus.scope()))
                        following=focus.entity().getUUID().toString();
                } else {
                    if (moved && !following.isBlank() && !reply.words().contains("\n@following"))
                        following="";
                    pages.set(pages.indexOf(focus),next);
                }
                focus=next;
            }
            memory=past;
            margin=content;
            margin.following=!following.isBlank();
            if (moved) {
                String keep=draft;
                target=picked.get(focus.key());
                if (caught) {
                    var a=previousTarget;
                    if (a!=null && a.draft().startsWith("敲钟=")) target=a;
                    if (a!=null && a.draft().startsWith("转向=") && "DAMAGE".equals(focus.trace().entry().categoryName())) {
                        target=new InkMoment.Aim("转给"+a.text().substring(2),"转给=对象#"+a.draft().substring(3),a.point());
                        keep=target.text();
                    }
                    keep=switch(keep) {
                        case "转向钟" -> returned.contains("敲响钟")?"敲响钟":"擦过，敲响了钟";
                        case "打了个喷嚏" -> "它只打了个喷嚏";
                        default -> keep;
                    };
                }
                input.setValue(caught?keep:drafts.getOrDefault(focus.key(),""));
                problem=caught?"动作已落定，核对后再落笔":"";
            }
            proof=0;
            if (focus.trace()!=null && !draft.isBlank()) proofAt=age+4;
            lexicon.bind(returned);
            var seen=new java.util.HashSet<String>();
            for (var word:returned) {
                String k=InkLexicon.key(word);
                if (!seen.add(k)) alternatives.add(k);
            }
            words=returned;
            preview();
            filter(searching?input.getValue():"");
        } else if (reply.serial()==submission && pending>0) {
            pending=0;
            if (reply.accepted()) {
                done=true;
                input.visible=false;
                problem=future!=null || InkMargin.active(focus)?reply.message():"";
                ink.absorb();
            } else {
                problem=reply.message();
                setFocused(input);
                if (future==null && (problem.contains("有了新变化") || problem.contains("原动作已经结束") || problem.contains("已被改过")))
                    inspect("");
            }
        }
    }
    String revision(AuthorInk stroke) {
        return pending>0 && focus.trace()!=null && focus.trace().id()==stroke.count() && stroke.kind()==AuthorInk.Kind.EDIT ?
                draft.strip():"";
    }

    private boolean bodyPage() {
        return focus!=null && (InkSentence.SELF.equals(focus.scope()) || InkSentence.BODY.equals(focus.scope())
                || focus.trace()!=null && "ENTITY".equals(focus.trace().entry().categoryName()));
    }

    private void preview() {
        try {
            edits=InkSentence.read(draft,"");
            if (!bodyPage()) return;
            var changes=InkSentence.bodyFields(edits);
            String hp=null,limit=null;
            for (String word:words) {
                if (word.startsWith("生命=")) hp=InkLexicon.value(word);
                if (word.startsWith("生命上限=")) limit=InkLexicon.value(word);
                if (hp!=null && limit!=null) break;
            }
            if (hp!=null && limit!=null) InkSentence.previewLife(changes,hp,limit);
            edits.putAll(changes);
        } catch (InkSentence.Mistake unfinished) {
            edits=Map.of();
        }
    }

    private void insert(String word) {
        if (done || pending>0) return;
        search(false);
        if (future!=null) { fragment(word);return; }
        if (!word.contains("=") || word.startsWith("撤回钟律=")) { input.setValue(word);setFocused(input);return; }
        String key=InkLexicon.key(word),v=InkLexicon.value(word);
        boolean life=bodyPage() && ("生命".equals(key) || "生命上限".equals(key));
        List<String> pieces=life?InkSentence.lifeParts(draft):new ArrayList<>(InkSentence.words(draft));
        if (life) v=edits.getOrDefault(key,v);
        if (key.equals("撤回钟律") || target!=null || LiveScene.NOW.equals(focus.scope()) || InkMargin.active(focus) && !draft.contains("=")) pieces.clear();
        pieces.removeIf(s->!s.contains("=") && (s.equals("复原") || s.equals("恢复三维")));
        String old=null;
        for (String part:pieces) if (part.startsWith(key+"=")) old=InkLexicon.value(part);
        // Moving the chosen field to the end makes its value immediately replaceable by typing.
        for (String k:switch(key) {
            case "治疗","伤害" -> List.of("伤害","治疗");
            case "填成","保留" -> List.of("填成","保留");
            case "填充","方块" -> List.of("填充","方块");
            case "身份","追逐" -> List.of("身份","追逐");
            case "复活","复活成" -> List.of("复活","复活成");
            case "撤回" -> List.<String>of();
            default -> List.of(key);
        }) pieces.removeIf(s->s.startsWith(k+"="));
        if (old!=null && (key.equals("附魔") || key.endsWith(".附魔") || key.equals("效果")) && !old.equals("清除") && !v.equals("清除")) {
            String name=v.split(" ",2)[0];
            var combined=new ArrayList<String>();
            for (var token:old.split("[+、]")) if (!token.strip().split(" ",2)[0].equals(name)) combined.add(token);
            combined.add(v);
            v=String.join("+",combined);
        }
        if (key.equals("撤回")) pieces.clear();
        else pieces.removeIf(s->s.startsWith("撤回="));
        if (v.equals("开") || v.equals("关")) v="开".equals(old==null?v:old)?"关":"开";
        else if (choices.containsKey(key)) {
            var options=choices.get(key);
            int current=options.indexOf(old==null?v:old);
            if (current>=0 && (old!=null || !key.equals("轮廓"))) v=options.get((current+1)%options.size());
        }
        String revised=String.join("；",pieces)+(pieces.isEmpty()?"":"；")+key+(v.isEmpty()?"":"="+v);
        if (revised.length()>1024) {problem="这一行太长，分两次写入";return;}
        input.setValue(revised);
        setFocused(input);
        input.setHighlightPos(revised.length()-v.length());
    }

    private void turn(int step) {
        int next=Math.floorMod(page+step,Math.max(1,(visible.size()+pageSize()-1)/pageSize()));
        if (next!=page) {page=next;turned=clock();}
    }
    private String example() {
        if (future!=null) return searching?"寻找词句":"下次他下线时，留下一尊石像";
        if (LiveScene.NOW.equals(focus.scope()) && !searching)
            return focus.entity() instanceof net.minecraft.world.entity.item.PrimedTnt?"点引信改剩余时间，或写「熄灭」":"点句中的词，或拖动目标改写去向";
        if (searching) return "搜索名称或 ID，输入 @模组名 可单独查看";
        if (focus.trace()!=null) return switch(focus.trace().entry().categoryName()) {
            case "SPAWN" -> "物种=羊；数量=3；生命=5";
            case "EXPLOSION" -> "填成=玻璃";
            case "TERRAIN" -> "方块=玻璃";
            case "TARGET" -> "追逐=最近的牛";
            case "DAMAGE" -> "转给=攻击者；伤害=5";
            case "DEATH" -> "复活=原身";
            case "ITEM" -> "物品=钻石；数量=3";
            case "ANOMALY" -> "进度=0%";
            case "ENTITY" -> "生命=满；发光=开";
            default -> "时间=黄昏；天气=雨";
        };
        return switch(focus.scope()) {
            case "实体" -> "发光=开；重力=关";
            case "天地" -> "时间=黄昏；天气=雷暴；重力=0.4";
            case "方块" -> "方块=玻璃；范围=2";
            case "掉落物","副手" -> "物品=苹果；数量=3；批注=引雷";
            default -> "生命上限=60；生命=45；发光=开";
        };
    }
    private String tip(String key,String value,String word) {
        String original=lexicon.original(key);
        if (original.contains("数据.") || original.contains(":")) return original+"  ·  "+value+"  ·  点选改写";
        if (key.startsWith("技能倍率") || key.contains(".技能倍率"))
            return "只改这一招的伤害  ·  写 2.5 或 50%  ·  写 1 恢复原倍率";
        if (key.equals("储能") || key.endsWith(".储能")) return "输入能量值、百分比、满或清空";
        if (key.matches("储罐[0-9]+")) return "流体 × 毫桶  ·  1000 为一桶  ·  也可写满或清空";
        if (key.matches("槽位[0-9]+")) return "写物品和数量，写无清空  ·  "+value;
        if (value.contains(":")) return value+"  ·  点选取词";
        if (choices.containsKey(key)) return "点选切换  ·  "+String.join(" / ",choices.get(key));
        if ("开".equals(value) || "关".equals(value)) return key+"  ·  点选改为"+("开".equals(value)?"关":"开");
        return switch(key) {
            case "生命" -> "写得更高会抬升上限  ·  写 75/120 可同时改当前值和上限";
            case "生命上限" -> "满血时随上限一起变  ·  写「生命=满」回满";
            case "体型" -> "按倍数缩放  ·  1 恢复原大小，0.5 缩小一半";
            case "跳跃力" -> "起跳力度  ·  玩家通常为 0.42，试试 0.8";
            case "方块交互距离","实体交互距离" -> "按格数填写  ·  写「交互距离=24」同时改两项";
            case "效果" -> "效果 等级 秒数  ·  等级 0 移除这一项  ·  时长可写永久";
            case "头盔","胸甲","护腿","靴子","主手","副手" -> "写物品名以替换，写无清空  ·  选中后可用寻词";
            case "附魔" -> "名称 等级  ·  锋利 5+耐久 3  ·  写 0 移除";
            case "范围" -> "以准星为中心的水平半径  ·  2 对应 5 × 5 格";
            case "高度" -> "向上填正数，向下填负数";
            case "填充" -> "填满范围，包括空处  ·  用「方块」只换同类";
            case "位置" -> "三轴坐标  ·  ~ 表示原位  ·  ~ ~3 ~ 表示升高三格";
            case "物种","方块","物品" -> value+"  ·  寻词可查中文名称";
            case "动量" -> "每刻沿 X、Y、Z 的运动量";
            case "归属" -> "改变实际发射者，点取景可指定其他人";
            case "转向钟" -> "原箭改向，路上仍会被人或墙挡下";
            case "擦过，敲响了钟" -> "收回这一击的伤势，钟在现在响一次";
            case "修墙并救人" -> "只改这一次爆炸，保留后来砌的墙";
            case "引信","年龄" -> "以刻为单位  ·  20 刻约一秒";
            case "燃烧" -> "以秒为单位  ·  0 熄灭";
            case "时间" -> "日出、正午、黄昏、午夜或时刻，如 17:30";
            case "马騳骉","善良模因","伪人","苦闷马铃薯","进度" -> "改写进度  ·  0% 消除  ·  100% 完全异化";
            default -> word+"   ·   点选后直接输入";
        };
    }
    private void leaf(ThreadCanvas c,int i,int n,String word) {
        String key=InkLexicon.key(word),raw=InkLexicon.value(word);
        String edit=searching?null:edits.get(key);
        boolean chosen=word.equals(draft) || edit!=null && (!alternatives.contains(key) || raw.equals(edit));
        String value=future!=null?future.detail(word):lexicon.display(key,chosen && edit!=null?edit:raw);
        if (future!=null) chosen=future.tab.equals("对象") && word.equals(future.person());
        int side=(i&1)==0?-1:1;
        int row=i/2,rows=(n+1)/2;
        float f=rows<2?0:row/(float)(rows-1)-.5f;
        int mid=width/2;
        float up=nav+(InkMargin.active(focus)?height<230?64:73:height<230?45:53);
        if (future!=null) up=nav+(height<230?50:60);
        float down=Math.max(up,y-(future!=null?33:InkMargin.active(focus)?32:height<230?17:27));
        float unit=clamp((width-48)*.218f,66,151);
        float along=Math.min(1,(down-up)/112f);
        float cy=(up+down)*.5f+f*Math.min(130,down-up)+side*along*(row==1?4:-4);
        float cx=mid+side*(unit+Math.min(40,unit*.24f)*cos(2.68f*f)+Math.min(22,width*.024f)*sin(row*3.3f+side*.8f));
        int max=Math.round(Math.min(unit*1.55f,2*Math.min(cx-11,width-11-cx)));
        String shown=c.fit(future!=null?future.head(word):lexicon.heading(key,raw),Math.max(45,max));
        String detail=c.fit(value,Math.max(45,max));
        int w=Math.max(font.width(shown),font.width(detail));
        float travel=AnomalyHud.reduced()?1:ease((ink.now-turned-23f*i)/370);
        float px=mix(ink.x(),cx,travel),py=mix(ink.y(),cy,travel)-sin(travel*3.14f)*(12+row*6);
        if (!AnomalyHud.reduced()) py+=sin(c.time*1.12f+row+side)*1.3f;
        // Keep the click target on the moving word as it leaves the subject.
        int a=Math.round(px)-w/2-8,b=Math.round(py)-12;
        boolean hot=ink.hit(a,b,w+16,24,"",()->insert(word));
        if (hot) ink.hint=future!=null?future.hint(word):chosen && edit!=null && !raw.equals(edit)
                ?key+"   "+lexicon.display(key,raw)+"  →  "+value:tip(key,raw,word);
        float strength=ink.presence()*travel;
        int tint=hot?GOLDLIGHT:chosen?JADE:PALE;
        veil(c,px,py,w*.82f+34,25,INK,strength*(hot?.92f:.73f));
        if (hot || chosen || travel<1 || ink.closing()) {
            trace(c,ink.x(),ink.y(),px-side*(w*.5f+6),py,side*(9+row*4),travel,tint,strength*(hot?.83f:.42f));
            c.glint(px-side*(w*.5f+6),py,hot?3.1f:2.1f,tint,strength);
        }
        c.center(shown,px,py-(detail.isEmpty()?0:5),tint,strength);
        if (!detail.isEmpty()) c.center(detail,px,py+6,hot?PALE:chosen?GOLDLIGHT:JADE,.87f*strength);
    }

    private InkMoment.Aim lookAt() {
        for (var t:SceneFocus.scan(null)) {
            if (InkSentence.SELF.equals(t.scope()) || LiveScene.NOW.equals(t.scope())) continue;
            var a=InkMoment.aim(focus,t,draft);
            if (a!=null) return a;
        }
        return null;
    }
    private void view(ThreadCanvas c,GuiGraphics g,int mx,int my) {
        var a=aiming?lookAt():InkMoment.closest(focus,margin.bells,draft,width,height,mx,my);
        float tx=aiming?width*.5f:mx,ty=aiming?height*.5f:my;
        if (dragging) trace(c,margin.grabX,margin.grabY,tx,ty,-20,1,a==null?PALE:JADE,.95f);
        c.glint(tx,ty,3.6f,a==null?GOLDLIGHT:JADE,1);
        if (a!=null || aiming) {
            String name=c.fit(a==null?"准星取词":a.text(),width-32);
            float rx=clamp(tx,12+c.font.width(name)*.5f,width-12-c.font.width(name)*.5f);
            veil(c,rx,ty-17,22+c.font.width(name),16,INK,.84f);
            c.center(name,rx,ty-17,a==null?PALE:JADE,.99f);
        }
        ink.hint=!problem.isBlank()?problem:aiming?"鼠标移向边缘转身   ·   左键取回   ·   右键返回":"松开改写目标   ·   右键收回";
        ink.finish(g,c,"");
    }
    public void renderBackground(GuiGraphics g,int mx,int my,float dt) {}
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        var world=focus.at();
        var p=world==null?null:ThreadMesh.project(world,width,height);
        float mid=width*.5f;
        float ax=p==null?mid:clamp(p.x,14,width-14),ay=p==null?height*.45f:clamp(p.y,16,height-18);
        ink.target(ax,ay,26,31);
        var c=ink.begin(g,width,height,mx,my);
        if (LiveScene.NOW.equals(focus.scope())) InkMoment.thread(c,focus.entity(),width,height,true);
        if (InkMargin.active(focus)) margin.marks(c,ink,width,height,focus,aiming || dragging);
        if (aiming || dragging) { view(c,g,mx,my);return; }
        if (target!=null) {
            var destination=ThreadMesh.project(target.point(),width,height);
            if (destination!=null) {
                trace(c,ax,ay,destination.x,destination.y,-13,1,JADE,.76f);
                c.glint(destination.x,destination.y,3,JADE,.98f);
            }
        }
        if (contour!=null) contour.draw(c,width,height,ink.presence());
        int step=Math.min(54,(width-26)/pages.size());
        for (int i=0;i<pages.size();i++) {
            var t=pages.get(i);
            String tab=t.label();
            if (LiveScene.NOW.equals(t.scope()) && pages.size()>1 && LiveScene.NOW.equals(pages.get(1).scope())) tab+=" "+(i+1);
            ink.word(c,tab,(width-step*pages.size())/2+i*step,nav,step,t==focus,
                    "改写「"+t.title()+"」",()->choose(t));
        }
        String title=future==null?focus.title():future.title(focus.title());
        if (contour!=null) title+="    "+contour.description;
        int top=nav+(height<230?17:24);
        if (InkMargin.active(focus)) margin.line(c,ink,focus,width,top,part,searching?"":draft,target,this::act);
        else {
            String first=font.plainSubstrByWidth(title,span);
            boolean more=first.length()<title.length();
            veil(c,mid,top,more?span*.8f:font.width(first)*.9f+33,more?24:17,INK,.75f*ink.presence());
            if (focus.trace()==null && title.length()<11) {
                ink.letters(c,title,mid,top,clamp(height/22f,12,18),GOLDLIGHT,.99f,5,true);
            } else {
                c.center(first,mid,top-(more?5:0),PALE,1);
                if (more) c.center(c.fit(title.substring(first.length()),span),mid,top+7,PALE,.95f);
            }
        }
        if (future!=null && !searching) {
            int column=Math.min(46,(width-14)/7);
            int left=(width-column*7)/2;
            ink.word(c,"现在",left,top+17,column,false,"回到此人现在的样子",this::leaveFuture);
            ink.word(c,future.count(),left+column,top+17,column,true,"切换下次、每当、第 3 次或每 3 次，次数可改",
                    ()->{ if (pending==0 && !done) input.setValue(future.cycle(draft)); });
            for (int i=0;i<FutureQuill.TABS.size();i++) {
                String name=FutureQuill.TABS.get(i);
                ink.word(c,name,left+(i+2)*column,top+17,column,name.equals(future.tab),
                        name.equals("已写")?"改写或收回未兑现的句子":"选"+name+" · 每个词都可以再改",()->futureTab(name));
            }
        } else if (playerPage() && !searching && !done) {
            ink.word(c,"· 写下未来",Math.round(mid)+(memory>0?1:-37),top+18,74,false,"为这个人留一句下次或每当",this::openFuture);
        }
        if (future==null && !InkMargin.active(focus) && !searching && memory>0) {
            String label=switch(focus.scope()) {
                case InkSentence.BODY,InkSentence.SELF -> "· 翻阅经历";
                case InkSentence.HAND -> "· 相符记录";
                case InkSentence.DROP -> "· 原物来路";
                default -> "· 此处往事";
            };
            String help=InkSentence.HAND.equals(focus.scope())?"找到一笔数量和物品数据都相符的记录，不能证明是同一件":
                    "翻到与眼前对象有关的最近一行，原稿仍留在本页";
            ink.word(c,label,Math.round(mid)-(playerPage()?75:37),top+18,74,false,help,this::memory);
        }
        int start=page*pageSize(),count=Math.min(pageSize(),visible.size()-start);
        for (int i=0;i<count;i++) leaf(c,i,count,visible.get(start+i));
        if (future!=null && !searching && !done) {
            if (count==0 && future.tab.equals("已写"))
                c.center(futureQuery>0?"翻阅中……":"这里还没有写下的未来",mid,(nav+y)/2+8,PALE,1);
            String info=future.tab.equals("已写")?"选一句，可续改或撤回":future.tip;
            if (future.tab.equals("结果") && !future.person().equals("他")) info="下一段写给 "+future.person()+"  ·  "+info;
            if (info.isEmpty()) info="选时机，也可以直接写一句";
            veil(c,mid,y-12,Math.min(width-20,font.width(info)+20),14,INK,.84f*ink.presence());
            c.center(c.fit(info,width-30),mid,y-12,JADE,.95f);
        }
        if (count==0 && searching) c.center("没找到相应的词",mid,y-28,FAINT,1);
        if (pending>0 && clock()-pending>6500) {pending=0;problem="尚未收到落笔回音，请检查连接";}
        if (!searching && !done && InkMargin.active(focus)) {
            String text=c.fit(margin.preview.isBlank()?margin.state:margin.preview,width-32);
            if (!text.isBlank()) {
                veil(c,mid,y-12,30+font.width(text),14,INK,.81f*ink.presence());
                c.center(text,mid,y-12,margin.invalid?RED:JADE,.94f);
            }
        }
        veil(c,mid,y+6,span*.81f,26,INK,.94f*ink.presence());
        brush(c,x,y+13,x+span,y+12,1.16f,searching?JADE:GOLDLIGHT,.84f*ink.presence());
        if (input.getValue().isBlank() && !done) c.text(c.fit(example(),span-20),x+9,y+1,FAINT,.78f);
        int total=Math.max(1,(visible.size()+pageSize()-1)/pageSize());
        int w=Math.min(56,(width-12)/6),l=(width-w*6)/2;
        if (total>1) {
            ink.word(c,"上页",l,foot,w,false,"滚轮翻页",()->turn(-1));
            veil(c,l+w*1.5f,foot,24,12,INK,.56f);
            c.center((page+1)+" / "+total,l+w*1.5f,foot,WORD,.93f);
            ink.word(c,"下页",l+w*2,foot,w,false,"滚轮翻页",()->turn(1));
        }
        ink.word(c,searching?"返回":"寻词",l+w*3,foot,w,searching,"查找可写的词和目标  ·  Ctrl+F",()->search(!searching));
        if (future!=null && !searching && future.editingLine())
            ink.word(c,"撤回",l+w*4,foot,w,false,"收回选中的那一句",()->{future.erase=true;submit(false);future.erase=false;});
        else if (focus.trace()!=null && !searching)
            ink.word(c,"涂掉",l+w*4,foot,w,false,"抹去这段经过",()->submit(true));
        else ink.word(c,"清空",l+w*4,foot,w,false,"清空本行",()->{if (future!=null && !searching) {future.reset();futureTab("时机");}input.setValue("");setFocused(input);});
        ink.word(c,searching?"取词":future!=null && future.editingLine()?"改写":"落笔",l+w*5,foot,w,true,"Enter  确认",()->submit(false));
        if (pending>0) ink.hint="墨迹未干";
        if (!problem.isEmpty()) ink.hint=problem;
        if (done) {
            c.opacity=1;
            float t=1-ink.presence();
            trace(c,mid,y,ax,ay,-36,t,GOLDLIGHT,.87f);
            String text=c.fit(draft,150);
            float left=mid-font.width(text)*.5f;
            for (int i=0;i<text.length();) {
                String glyph=new String(Character.toChars(text.codePointAt(i)));
                float f=ease((t*1.28f-i*.27f/text.length()));
                float px=mix(left+font.width(glyph)*.5f,ax,f),py=mix(y,ay,f)-sin(f*3.14f)*(30+6*sin(i));
                c.center(glyph,px,py,i%4==0?GOLDLIGHT:JADE,1-unit((f-.81f)/.19f));
                left+=font.width(glyph);
                i+=glyph.length();
            }
        }
        ink.finish(g,c,searching?"点选词条   ·   Enter 取本页首词   ·   Esc 返回"
                :future!=null?"点词续写   ·   Enter 落笔   ·   Esc 回到现在"
                :InkMargin.active(focus)?"点词改写   ·   Enter 落笔   ·   Esc 收笔"
                :"点词改值   ·   分号连写   ·   Enter 落笔   ·   Esc 收笔");
        super.render(g,mx,my,dt);
        ink.nib(g,width,false);
    }
    @Override public void tick() {
        if (ink.finished() || minecraft.player==null || minecraft.level==null ||
                !dimension.equals(minecraft.level.dimension().location().toString()) || !BrushTraces.held(minecraft.player)) {onClose();return;}
        if (done || pending>0) return;
        age++;
        if (aiming && ink.now>0) {
            float yaw=clamp((ink.mx/(float)width-.5f)*2,-1,1);
            float pitch=clamp((ink.my/(float)height-.5f)*2,-1,1);
            if (Math.abs(yaw)>.53f || Math.abs(pitch)>.53f)
                minecraft.player.turn(Math.copySign(Math.max(0,Math.abs(yaw)-.53f)*106,yaw),
                        Math.copySign(Math.max(0,Math.abs(pitch)-.53f)*82,pitch));
        }
        if (LiveScene.NOW.equals(focus.scope())) {
            if (checkHold && !ConceptBladeSlotOverlay.isDissectKeyDown(minecraft)) checkHold=false;
            if (checkHold && ++heldTicks>=4 && margin.pausable && !margin.held) suspend();
            if (margin.held && age%35==0) sendAs(control=++sequence,LiveScene.PULSE,"");
            if (!reading && !starting && !margin.held && misses<4 && focus.entity()!=null && age>=nextCheck
                    && (!InkMoment.happening(focus.entity()) || focus.entity().isRemoved())) {
                nextCheck=age+10;
                inspect("");
            }
        }
        if (!reading && !searching && proofAt>=0 && age>=proofAt && focus.trace()!=null) {
            proofAt=-1;
            try { sendAs(proof=++sequence,StoryPage.PREVIEW,written()); }
            catch (InkSentence.Mistake unfinished) { proof=0; }
        }
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (aiming || dragging) {
            if (button==1) aim(false);
            else if (aiming && button==0) pick(lookAt());
            return true;
        }
        if (button==0 && ink.press(x,y)) return true;
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (button==0 && dragging) {
            dragging=false;
            if (Math.hypot(x-dragX,y-dragY)<5) aim(true);
            else pick(InkMoment.closest(focus,margin.bells,draft,width,height,(int)x,(int)y));
            return true;
        }
        return super.mouseReleased(x,y,button);
    }
    // The 1.20 client sends one scroll axis, newer clients send two.
    public boolean mouseScrolled(double x,double y,double delta) { return scroll(delta); }
    public boolean mouseScrolled(double x,double y,double horizontal,double delta) { return scroll(delta); }
    private boolean scroll(double delta) {
        if (delta==0) return false;
        if (aiming || dragging || margin.scroll(ink.mx,ink.my,delta,this::inspect)) return true;
        turn(delta>0?-1:1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scancode,int modifiers) {
        if (aiming || dragging) {
            if (key==GLFW.GLFW_KEY_ESCAPE) aim(false);
            else if (aiming && key==GLFW.GLFW_KEY_ENTER) pick(lookAt());
            return true;
        }
        if (key==GLFW.GLFW_KEY_ESCAPE && searching) { search(false);return true; }
        if (key==GLFW.GLFW_KEY_ESCAPE && future!=null) {leaveFuture(); return true;}
        if (key==GLFW.GLFW_KEY_ESCAPE && InkMargin.active(focus) && !draft.isBlank() && pending==0 && !done) {
            input.setValue("");return true;
        }
        if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) { submit(false); return true; }
        if (key==GLFW.GLFW_KEY_TAB) {choose(pages.get(Math.floorMod(pages.indexOf(focus)+(hasShiftDown()?-1:1),pages.size())));return true;}
        if (key==GLFW.GLFW_KEY_F && hasControlDown()) {search(!searching);return true;}
        if (key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN) {turn(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;}
        return super.keyPressed(key,scancode,modifiers);
    }
}
