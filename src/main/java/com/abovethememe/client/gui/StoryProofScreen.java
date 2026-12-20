package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.DawnClause;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.StoryProofPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.authorbrush.StoryProof.*;

/** Draft and live page are deliberately separate. Only the lower action row can spend a receipt. */
public final class StoryProofScreen extends Screen {
    private final InkPage leaf=new InkPage();
    private long reviewed=-10000;

    private void drawLeaf(GuiGraphics g,int mx,int my,float dt) {
        var c=leaf.begin(g,width,height,mx,my);
        var book=leaf.book;
        int l=book.x(0),r=book.x(1),top=book.body(),size=book.width(),bottom=book.footer();
        boolean dawn=DawnClause.read(text)!=null;
        leaf.header(c,0,dawn?"候晓":"手稿","校对中");
        leaf.header(c,1,"校样",lines.isEmpty()?"":(1+start/rows)+" / "+((lines.size()+rows-1)/rows));
        leaf.ribbon(c,0,false,"返回",false,"Esc  保留草稿，返回手稿",this::onClose);
        leaf.ribbon(c,1,false,"范例",false,"取一份钟响候晓范例",()->edit(DawnClause.SAMPLE));
        if (dawn) {
            int cy=top+editor.getHeight()+17;
            String[] labels={"钟身","院角甲","院角乙"};
            for (int i=0;i<3;i++) {
                int part=BELL+i;
                leaf.word(c,labels[i],l+i*size/3,cy,size/3,false,"回到世界，瞄准"+labels[i]+"后右键收录",()->aim(part));
            }
            if (canRevise) leaf.word(c,"改为普通生物",l,cy+18,size,true,"修改草稿，不会直接落笔",()->{
                var parsed=DawnClause.read(text);
                if (parsed!=null && parsed.strikes()>0) edit(parsed.revise());
            });
        } else {
            leaf.wrap(c,"墨迹会标明哪些句子生效。点击范例可试写钟响候晓。",l,top+editor.getHeight()+11,
                    size,Math.max(1,(bottom-top-editor.getHeight()-18)/12),InkArt.FAINT);
        }
        leaf.word(c,"重新校对",l,bottom,size,false,"核对本页文字与取景位置",()->send(READ));
        boolean live=review!=null && !review.status().isBlank();
        boolean done=review!=null && (review.flags()&DONE)!=0;
        String note=pending?"墨迹未干…":review==null?"草稿有变，重新校对":review.note();
        if (note.isBlank()) note="已核对，尚未落笔";
        String noteText=note;
        if (leaf.over(r,top,size,14)) leaf.hint=noteText;
        c.text(c.fit(noteText,size),r,top,done||canWrite?InkArt.JADE:InkArt.RED,1);
        float f=ThreadCanvas.ease((ThreadCanvas.clock()-reviewed)/385f);
        InkArt.brush(c,r,top+13,r+size*f,top+12,1.15f,InkArt.GOLD,.78f);
        for (int i=0;i<rows && start+i<lines.size();i++) {
            String s=lines.get(start+i);
            int yy=top+19+i*12;
            c.text(c.fit(s,size),r,yy,s.startsWith("仅旁白")?InkArt.FAINT:InkArt.WORD,1);
            if (leaf.over(r,yy,size,12)) leaf.hint=s;
        }
        if (hasMore) leaf.ribbon(c,0,true,"续页",false,"下一页校样",()->start=start+rows>=lines.size()?0:start+rows);
        if (live) {
            c.text(c.fit(review.status(),size),r,bottom-49,InkArt.JADE,1);
            c.text(c.fit(review.origin(),size),r,bottom-37,InkArt.FAINT,1);
            if (leaf.over(r,bottom-51,size,24)) leaf.hint=my<bottom-39?review.status():review.origin();
        }
        if (canWithdraw) leaf.word(c,"撤回",r,bottom-19,size/2,false,withdrawLabel,()->send(WITHDRAW));
        if (canSave) leaf.word(c,"存活",r+size/2,bottom-19,size/2,true,"改写为存活",()->send(SAVE));
        if (canWrite) {
            InkArt.seal(c,r+8,bottom,"印",InkArt.RED,1);
            leaf.word(c,writeLabel,r+18,bottom,size-18,true,"按校样执行本页",()->send(WRITE));
        } else if (done) {
            InkArt.seal(c,r+8,bottom,"定",InkArt.JADE,1);
            leaf.word(c,"返回手稿",r+18,bottom,size-18,true,"返回手稿",this::onClose);
        } else c.center(pending?"核对中":"待校对",r+size/2f,bottom,InkArt.FAINT,.90f);
        leaf.finish(g,c,dawn?"点击钟身和两个院角取景   ·   右键收录，左键退回":"右页为服务端校样   ·   确认落笔才执行");
        super.render(g,mx,my,dt);
        leaf.nib(g,width,false);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button==0 && leaf.press(mouseX,mouseY)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    static void aimInk(GuiGraphics g,int w,int h) {
        var mc=Minecraft.getInstance();
        if (selecting==null || mc.player!=selecting.writer || mc.screen!=null) return;
        var c=new ThreadCanvas(g,mc.font,ThreadCanvas.clock()%600000,false);
        String title=switch (selecting.request) { case BELL -> "钟"; case CORNER_A -> "甲"; default -> "乙"; };
        var hit=mc.player.pick(24,1,false);
        boolean valid=hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK;
        float x=w*.5f,y=h*.5f;
        InkArt.ring(c,x,y,12+ThreadCanvas.sin(c.time*2),.92f,1.27f,valid?InkArt.GOLDLIGHT:InkArt.PALE,.94f);
        InkArt.seal(c,x+19,y-16,title,valid?InkArt.RED:InkArt.WORD,1);
        if (valid && hit instanceof net.minecraft.world.phys.BlockHitResult surface) {
            var p=surface.getBlockPos();
            var key=mc.level.getBlockState(p).getBlock().getName().getString();
            String line=key+"   "+p.getX()+"  "+p.getY()+"  "+p.getZ();
            int off=c.font.width(line)/2;
            InkArt.box(c,x-off-5,y+19,off*2+10,16,0x1B2825,.82f);
            c.center(line,x,y+27,InkArt.PALE,1);
        }
        c.submit();
    }

    private static StoryProofScreen selecting;
    private final AuthorManuscriptScreen parent;
    private final LocalPlayer writer;
    private String text, sent, surface="";
    private StoryProofPacket review;
    private AuthorUiStyle.CodexTextArea editor;
    private boolean canWrite, canWithdraw, canSave, canRevise, hasMore;
    private String writeLabel="", withdrawLabel="";
    private final List<String> lines=new ArrayList<>();
    private int rows,start,request,wait;
    private boolean pending;

    public StoryProofScreen(AuthorManuscriptScreen parent,String draft) {
        super(Component.literal("手稿校对"));
        this.parent=parent;
        writer=Minecraft.getInstance().player;
        text=draft;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        parent.keepDraft(text);
        minecraft.setScreen(parent);
    }
    @Override protected void init() {
        leaf.fit(width,height,false);
        var b=leaf.book;
        rows=Math.max(2,(b.footer()-b.body()-73)/12);
        editor=new AuthorUiStyle.CodexTextArea(font,b.x(0),b.body(),b.width(),Math.max(45,b.height()/3),
                Component.literal("落笔之前"),title).ink();
        editor.setCharacterLimit(1000);
        editor.setValue(text);
        editor.setValueListener(value->{
            text=value;
            if (!text.equals(sent)) {
                review=null;
                lines.clear();
                refresh();
            }
        });
        addRenderableWidget(editor);
        int op=request;
        request=READ;
        if (!pending) send(op);
        refresh();
    }
    private void edit(String next) {
        if (pending) return;
        editor.setValue(next);
        text=next;
        send(READ);
    }
    private void aim(int part) {
        if (pending) return;
        request=part;
        selecting=this;
        minecraft.setScreen(null);
    }
    public static void tickPick(Minecraft mc) {
        if (selecting==null) return;
        if (mc.player==null || mc.player!=selecting.writer || mc.screen!=null || !mc.player.isAlive()) {
            selecting=null;
            return;
        }
        String mark=switch(selecting.request) {
            case BELL -> "钟身";
            case CORNER_A -> "院角甲";
            default -> "院角乙";
        };
        mc.player.displayClientMessage(Component.literal("手持笔瞄准"+mark+" · 右键收录 / 左键返回"),true);
    }
    public static boolean pick(boolean use) {
        var mc=Minecraft.getInstance();
        if (selecting==null || mc.screen!=null || mc.player!=selecting.writer) return false;
        var page=selecting;
        selecting=null;
        if (!use) page.request=READ;
        else if (mc.player.pick(24,1,false) instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK) {
            var at=hit.getLocation();
            page.surface=hit.getBlockPos().asLong()+","+at.x+","+at.y+","+at.z;
        } else page.surface="miss";
        mc.setScreen(page);
        return true;
    }
    @Override public void tick() {
        if (pending && ++wait>120) {
            pending=false;
            review=null;
            refresh();
        }
    }
    private void send(int op) {
        if (pending) return;
        wait=0;
        pending=true;
        sent=text;
        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.STORY_PROOF,
                op,text,op>=BELL && op<=CORNER_B?surface:review==null?"":review.receipt()));
        refresh();
    }
    public static void accept(StoryProofPacket reply) {
        if (Minecraft.getInstance().screen instanceof StoryProofScreen page && page.pending) {
            page.pending=false;
            page.reviewed=ThreadCanvas.clock();
            page.review=page.sent.equals(page.text)?reply:null;
            page.start=0;
            page.lines.clear();
            if (page.review!=null) page.lines.addAll(List.of(reply.details().split("\n")));
            page.refresh();
        }
    }
    private void refresh() {
        int flags=review==null?0:review.flags();
        canWrite=!pending && (flags&READY)!=0;
        boolean rewrites=(flags&LISTENING)!=0 && DawnClause.read(text)!=null;
        writeLabel=rewrites?"改写并清零响数":"确认落笔";
        hasMore=lines.size()>rows;
        var clause=DawnClause.read(text);
        canRevise=!pending && clause!=null && clause.strikes()>0 && !clause.problem().isEmpty();
        canWithdraw=!pending && (flags&(LISTENING|HELD))!=0;
        withdrawLabel=(flags&HELD)!=0?"撤回 · 继续本次结算":"撤回监听";
        canSave=!pending && (flags&CAN_SAVE)!=0;
    }

    public void renderBackground(GuiGraphics g,int mx,int my,float dt) {}
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        drawLeaf(g,mx,my,dt);
    }
}
