package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.InkReply;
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
    private static final int PAGE=6;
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
        pages=List.copyOf(targets);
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
                draft=s;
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
        if (focus!=null) drafts.put(focus.scope(),draft);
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
        String start="";
        if (focus.trace()!=null && "EXPLOSION".equals(focus.trace().entry().categoryName())) start="保留="+focus.trace().saved()/2;
        draft=drafts.getOrDefault(focus.scope(),start);
        input.setValue(draft);
        input.setHighlightPos(0);
        setFocused(input);
        problem="";
        query=++sequence;
        send(query,"");
    }
    private void filter(String s) {
        visible=lexicon.filter(words,s,draft);
        page=0;
    }
    private void search(boolean enabled) {
        if (pending>0 || done || searching==enabled) return;
        searching=enabled;
        input.setValue(searching?"":draft);
        filter("");
        setFocused(input);
    }
    private void send(int serial,String text) {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,
                serial,focus.scope(),focus.address(),focus.expect(),dimension,text));
    }
    private void submit(boolean erase) {
        if (pending>0 || done) return;
        if (searching) {
            if (!visible.isEmpty()) insert(visible.get(page*PAGE));
            return;
        }
        if (!erase && draft.isBlank()) { problem="点选一个词，或直接写下新的值"; return; }
        try {
            String line=erase?"涂掉":lexicon.resolveLine(focus,draft);
            if (line.isBlank()) throw InkSentence.error("先写下要改的词");
            submission=++sequence;
            pending=clock();
            problem="";
            send(submission,line);
        } catch (InkSentence.Mistake e) {
            problem=e.getMessage();
        }
    }
    void answer(InkReply reply) {
        if (reply.serial()==query) {
            if (!reply.accepted()) {problem=reply.message();return;}
            var returned=new ArrayList<String>();
            for (String line:reply.words().split("\n")) {
                if (line.isBlank()) continue;
                int split=line.indexOf('\t');
                if (split>=0) {
                    choices.put(InkLexicon.key(line),List.of(line.substring(split+1).split("\\|")));
                    line=line.substring(0,split);
                }
                returned.add(line);
            }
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
                problem="";
                ink.absorb();
            } else {
                problem=reply.message();
                setFocused(input);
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
        if (!word.contains("=")) { input.setValue(word);setFocused(input);return; }
        String key=InkLexicon.key(word),v=InkLexicon.value(word);
        boolean life=bodyPage() && ("生命".equals(key) || "生命上限".equals(key));
        List<String> pieces=life?InkSentence.lifeParts(draft):new ArrayList<>(InkSentence.words(draft));
        if (life) v=edits.getOrDefault(key,v);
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
        int next=Math.floorMod(page+step,Math.max(1,(visible.size()+PAGE-1)/PAGE));
        if (next!=page) {page=next;turned=clock();}
    }
    private String example() {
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
        boolean chosen=edit!=null && (!alternatives.contains(key) || raw.equals(edit));
        String value=lexicon.display(key,chosen?edit:raw);
        int side=(i&1)==0?-1:1;
        int row=i/2,rows=(n+1)/2;
        float f=rows<2?0:row/(float)(rows-1)-.5f;
        int mid=width/2;
        float up=nav+(height<230?45:53),down=y-(height<230?17:27);
        float unit=clamp((width-48)*.218f,66,151);
        float along=Math.min(1,(down-up)/112f);
        float cy=(up+down)*.5f+f*Math.min(130,down-up)+side*along*(row==1?4:-4);
        float cx=mid+side*(unit+Math.min(40,unit*.24f)*cos(2.68f*f)+Math.min(22,width*.024f)*sin(row*3.3f+side*.8f));
        int max=Math.round(Math.min(unit*1.55f,2*Math.min(cx-11,width-11-cx)));
        String shown=c.fit(lexicon.heading(key,raw),Math.max(45,max));
        String detail=c.fit(value,Math.max(45,max));
        int w=Math.max(font.width(shown),font.width(detail));
        float travel=AnomalyHud.reduced()?1:ease((ink.now-turned-23f*i)/370);
        float px=mix(ink.x(),cx,travel),py=mix(ink.y(),cy,travel)-sin(travel*3.14f)*(12+row*6);
        if (!AnomalyHud.reduced()) py+=sin(c.time*1.12f+row+side)*1.3f;
        // Keep the click target on the moving word as it leaves the subject.
        int a=Math.round(px)-w/2-8,b=Math.round(py)-12;
        boolean hot=ink.hit(a,b,w+16,24,"",()->insert(word));
        if (hot) ink.hint=chosen && !raw.equals(edit)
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

    public void renderBackground(GuiGraphics g,int mx,int my,float dt) {}
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        var world=focus.at();
        var p=world==null?null:ThreadMesh.project(world,width,height);
        float mid=width*.5f;
        float ax=p==null?mid:clamp(p.x,14,width-14),ay=p==null?height*.45f:clamp(p.y,16,height-18);
        ink.target(ax,ay,26,31);
        var c=ink.begin(g,width,height,mx,my);
        if (contour!=null) contour.draw(c,width,height,ink.presence());
        int step=Math.min(54,(width-26)/pages.size());
        for (int i=0;i<pages.size();i++) {
            var t=pages.get(i);
            ink.word(c,t.label(),(width-step*pages.size())/2+i*step,nav,step,t==focus,
                    "改写「"+t.title()+"」",()->choose(t));
        }
        String title=focus.title();
        if (contour!=null) title+="    "+contour.description;
        int top=nav+(height<230?17:24);
        String first=font.plainSubstrByWidth(title,span);
        boolean more=first.length()<title.length();
        veil(c,mid,top,more?span*.8f:font.width(first)*.9f+33,more?24:17,INK,.75f*ink.presence());
        if (focus.trace()==null && title.length()<11) {
            ink.letters(c,title,mid,top,clamp(height/22f,12,18),GOLDLIGHT,.99f,5,true);
        } else {
            c.center(first,mid,top-(more?5:0),PALE,1);
            if (more) c.center(c.fit(title.substring(first.length()),span),mid,top+7,PALE,.95f);
        }
        int start=page*PAGE,count=Math.min(PAGE,visible.size()-start);
        for (int i=0;i<count;i++) leaf(c,i,count,visible.get(start+i));
        if (count==0 && searching) c.center("没找到相应的词",mid,y-28,FAINT,1);
        if (pending>0 && clock()-pending>6500) {pending=0;problem="尚未收到落笔回音，请检查连接";}
        veil(c,mid,y+6,span*.81f,26,INK,.94f*ink.presence());
        brush(c,x,y+13,x+span,y+12,1.16f,searching?JADE:GOLDLIGHT,.84f*ink.presence());
        if (input.getValue().isBlank() && !done) c.text(c.fit(example(),span-20),x+9,y+1,FAINT,.78f);
        int total=Math.max(1,(visible.size()+PAGE-1)/PAGE);
        int w=Math.min(56,(width-12)/6),l=(width-w*6)/2;
        if (total>1) {
            ink.word(c,"上页",l,foot,w,false,"滚轮翻页",()->turn(-1));
            veil(c,l+w*1.5f,foot,24,12,INK,.56f);
            c.center((page+1)+" / "+total,l+w*1.5f,foot,WORD,.93f);
            ink.word(c,"下页",l+w*2,foot,w,false,"滚轮翻页",()->turn(1));
        }
        ink.word(c,searching?"返回":"寻词",l+w*3,foot,w,searching,"查找可写的词和目标  ·  Ctrl+F",()->search(!searching));
        if (focus.trace()!=null && !searching)
            ink.word(c,"涂掉",l+w*4,foot,w,false,"抹去这段经过",()->submit(true));
        else ink.word(c,"清空",l+w*4,foot,w,false,"清空本行",()->{input.setValue("");setFocused(input);});
        ink.word(c,searching?"取词":"落笔",l+w*5,foot,w,true,"Enter  确认",()->submit(false));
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
                :"点词改值   ·   分号连写   ·   Enter 落笔   ·   Esc 收笔");
        super.render(g,mx,my,dt);
        ink.nib(g,width,false);
    }
    @Override public void tick() {
        if (ink.finished() || minecraft.player==null || minecraft.level==null ||
                !dimension.equals(minecraft.level.dimension().location().toString()) || !BrushTraces.held(minecraft.player)) onClose();
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==0 && ink.press(x,y)) return true;
        return super.mouseClicked(x,y,button);
    }
    // The 1.20 client sends one scroll axis, newer clients send two.
    public boolean mouseScrolled(double x,double y,double delta) { return scroll(delta); }
    public boolean mouseScrolled(double x,double y,double horizontal,double delta) { return scroll(delta); }
    private boolean scroll(double delta) {
        if (delta==0) return false;
        turn(delta>0?-1:1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scancode,int modifiers) {
        if (key==GLFW.GLFW_KEY_ESCAPE && searching) { search(false);return true; }
        if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) { submit(false); return true; }
        if (key==GLFW.GLFW_KEY_TAB) {choose(pages.get(Math.floorMod(pages.indexOf(focus)+(hasShiftDown()?-1:1),pages.size())));return true;}
        if (key==GLFW.GLFW_KEY_F && hasControlDown()) {search(!searching);return true;}
        if (key==GLFW.GLFW_KEY_PAGE_UP || key==GLFW.GLFW_KEY_PAGE_DOWN) {turn(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;}
        return super.keyPressed(key,scancode,modifiers);
    }
}
