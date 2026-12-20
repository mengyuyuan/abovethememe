package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.BrushTraces.Mark;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** The sentence stays at its world location. Only its editable consequence receives keyboard focus. */
final class TraceEditor extends Screen {
    private final Mark mark;
    private final String original;
    private final InkPage ink=new InkPage();
    private final String[] suggestions;
    private EditBox input;
    private int x,y,span;
    private long pending;
    private String error="";
    private String value;
    private final String category;
    private final String beforeNumber;
    private static final String AFTER_NUMBER=" 格缺口。";
    private static final int NUMBER_WIDTH=29;
    private int numberX;

    TraceEditor(Mark mark) {
        super(Component.literal("改写经过"));
        this.mark=mark;
        category=mark.entry().categoryName();
        original=TraceStory.tell(mark);
        beforeNumber=mark.count()>mark.saved()?"记下的 "+mark.saved()+" 格中，留下 ":"尘埃落定，地上还剩 ";
        suggestions=switch(category) {
            case "EXPLOSION" -> new String[]{"一格不留","留下一半","只留一格"};
            case "DEATH" -> new String[]{"活了下来"};
            case "DAMAGE" -> new String[]{"毫发无伤","减半","反而痊愈"};
            case "SPAWN" -> new String[]{"绵羊","蜜蜂","猫"};
            case "TARGET" -> new String[]{"放弃追赶","成为友军"};
            case "ENTITY" -> new String[]{"满血","定身","友军"};
            case "ITEM" -> new String[]{"钻石","金苹果","羽毛"};
            case "ANOMALY" -> new String[]{"恢复原样"};
            default -> new String[0];
        };
        value=switch(category) {
            case "EXPLOSION" -> Integer.toString(mark.saved()/2);
            case "DAMAGE" -> "0";
            case "DEATH" -> "活了下来";
            case "TARGET" -> "放弃追赶";
            case "SPAWN" -> "minecraft:sheep x1";
            case "ENTITY" -> "hp=FULL";
            case "ITEM" -> "minecraft:diamond x1";
            case "ANOMALY" -> "恢复原样";
            default -> "";
        };
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        ink.fit(width,height,false);
        span=Math.min(284,width-66);
        x=(width-span)/2;
        y=height*58/100;
        boolean blast="EXPLOSION".equals(category);
        numberX=(width+font.width(beforeNumber)-font.width(AFTER_NUMBER)-NUMBER_WIDTH)/2;
        input=new EditBox(font,blast?numberX:x+4,y+1,blast?NUMBER_WIDTH:span-8,13,title);
        input.setBordered(false);
        input.setTextColor(0xFFFBF7EA);
        input.setMaxLength(blast?4:512);
        input.setValue(value);
        input.setResponder(s->{ value=s; error=""; });
        addRenderableWidget(input);
        setInitialFocus(input);
        if(blast) input.setHighlightPos(0);
    }

    private String command(String s) {
        s=s.strip();
        if("EXPLOSION".equals(category)) return switch(s) {
            case "一格不留" -> "0";
            case "留下一半" -> Integer.toString(mark.saved()/2);
            case "只留一格" -> "1";
            default -> s;
        };
        if("DAMAGE".equals(category)) return switch(s) {
            case "毫发无伤" -> "dealt 0";
            case "减半" -> "dealt "+TraceStory.hearts(mark.count()/2);
            case "反而痊愈" -> "healed 10000";
            default -> s.matches("[0-9]+(?:\\.[0-9]+)?")?"dealt "+s:s;
        };
        return switch(s) {
            case "活了下来","存活","复活" -> "survived";
            case "满血" -> "hp=FULL";
            case "定身" -> "frozen=true";
            case "友军" -> "faction=ALLY";
            case "放弃追赶" -> "clear";
            case "成为友军" -> "allied";
            case "绵羊" -> "minecraft:sheep x1";
            case "蜜蜂" -> "minecraft:bee x1";
            case "猫" -> "minecraft:cat x1";
            case "钻石" -> "minecraft:diamond x1";
            case "金苹果" -> "minecraft:golden_apple x1";
            case "羽毛" -> "minecraft:feather x1";
            default -> s;
        };
    }

    private String question() {
        return switch(category) {
            case "DAMAGE" -> "这一次，实际受了多少伤？";
            case "ITEM" -> "换成哪件物品？";
            case "SPAWN" -> "从这里现身的，究竟是谁？";
            case "DEATH" -> "改写这段命数";
            case "TARGET" -> "改写这场追逐";
            default -> "写下新的结果";
        };
    }

    private void send(boolean erase) {
        if (pending>0) return;
        if (!WorldWriting.current(mark)) { error="这段经过已改变，请重新瞄准。"; return; }
        String revised=command(value);
        boolean redact=erase || ("ANOMALY".equals(category) && "恢复原样".equals(revised))
                || ("DEATH".equals(category) && "survived".equals(revised));
        if (!redact && revised.isBlank()) return;
        if (!redact && "EXPLOSION".equals(category) && (!revised.matches("[0-9]{1,4}") || Integer.parseInt(revised)>=mark.saved())) {
            error="可留下 0 至 "+Math.max(0,mark.saved()-1)+" 格缺口";
            return;
        }
        pending=clock();
        var action=redact?AuthorBrushActionPacket.Action.REDACT_LOG:AuthorBrushActionPacket.Action.EDIT_LOG;
        ModNetwork.sendToServer(new AuthorBrushActionPacket(action,mark.id(),redact?"":revised,""));
    }

    String revision(AuthorInk stroke) {
        return pending>0 && mark.id()==stroke.count() && stroke.kind()==AuthorInk.Kind.EDIT ?
                value.strip() : "";
    }

    void confirm(AuthorInk stroke) {
        if (stroke.count()!=mark.id()) return;
        if(stroke.kind()==AuthorInk.Kind.EDIT || stroke.kind()==AuthorInk.Kind.REDACT) onClose();
        else if(stroke.kind()==AuthorInk.Kind.FAILED) { pending=0; error="未能写入，原来的经过仍在。"; }
    }

    // The 1.21+ screen pipeline normally blurs the terrain beneath the editable sentence.
    public void renderBackground(GuiGraphics g,int mx,int my,float dt) {}
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        var p=ThreadMesh.project(Vec3.atCenterOf(mark.pos()),width,height);
        float focusX=p==null?width*.5f:clamp(p.x,5,width-5);
        float focusY=p==null?height*.5f:clamp(p.y,5,height-5);
        ink.target(focusX,focusY,25,25);
        var c=ink.begin(g,width,height,mx,my);
        float mid=width*.5f;
        int top=height/4;
        trace(c,focusX,focusY,mid,top+21,24,ink.presence(),PALE,.58f);
        veil(c,mid,top,span*.85f,55,INK,.86f);
        String first=font.plainSubstrByWidth(original,span);
        c.center(first,mid,top,PALE,1);
        if (first.length()!=original.length()) c.center(c.fit(original.substring(first.length()),span),mid,top+13,PALE,1);
        c.text(mark.entry().timestamp(),x,top-21,FAINT,.83f);
        veil(c,mid,y+12,span*.85f,68,INK,.95f);
        if ("EXPLOSION".equals(category)) {
            String previous=Integer.toString(mark.count());
            int offset=first.lastIndexOf(previous+" 格");
            if(offset>=0) {
                float start=mid-font.width(first)*.5f+font.width(first.substring(0,offset));
                brush(c,start-2,top+2,start+font.width(previous)+2,top-2,1.25f,RED,.95f);
            }
            c.text(beforeNumber,numberX-font.width(beforeNumber),y+1,PALE,1);
            c.text(AFTER_NUMBER,numberX+NUMBER_WIDTH,y+1,PALE,1);
            brush(c,numberX-2,y+13,numberX+NUMBER_WIDTH,y+12,1.45f,JADE,1);
        } else {
            brush(c,mid-font.width(first)*.46f,top+8,mid+font.width(first)*.46f,top+7,1.15f,GOLDLIGHT,.76f);
            c.text(question(),x,y-18,JADE,1);
            c.fade(x,y+13,x+span,y+13,.8f,GOLDLIGHT,1,.25f);
        }
        for(int i=0;i<suggestions.length;i++) {
            String word=suggestions[i];
            int w=span/suggestions.length;
            ink.word(c,word,x+w*i,y+26,w,false,"改作「"+word+"」",()->{
                String next=command(word);
                input.setValue("EXPLOSION".equals(category)?next:word);
            setFocused(input);
            input.setHighlightPos(0);
            });
        }
        ink.word(c,"涂掉",x,y+48,span/3,false,"撤销这件事",()->send(true));
        ink.word(c,"落笔",x+span*2/3,y+48,span/3,true,"Enter  写入改动",()->send(false));
        if(pending>0 && clock()-pending>4000) { pending=0; error="没有收到落笔回音"; }
        if(pending>0) ink.hint="墨迹未干";
        if(!error.isBlank()) ink.hint=error;
        ink.finish(g,c,"Enter 落笔   ·   Esc 收笔");
        super.render(g,mx,my,dt);
        ink.nib(g,width,false);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button==0 && ink.press(x,y)) return true;
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scancode,int modifiers) {
        if(key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) { send(false); return true; }
        return super.keyPressed(key,scancode,modifiers);
    }
}
