package com.abovethememe.photo;

import java.util.*;
import com.abovethememe.core.conceptknife.ConceptSight;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

/** The page and filters belong to this reader. Only a seek or loop changes shared playback. */
final class PhotoJournalScreen extends Screen {
    private static final String[] GROUPS={"全部","生物","物品","现场","收容物","书签"};
    private static final int[] COLORS={0xffd8b677,0xff91d0ab,0xffe7be78,0xff8cc7df,0xffdab1df,0xffc1a4e8};
    final PhotoScreen back;
    private final CompoundTag card;
    private final PhotoBookmarks marks;
    private final UUID id;
    private UUID actor;
    private Long cell;
    private int group,page,count,serial,wait,take;
    private boolean lead,waiting,knife;
    private ListTag rows=new ListTag();
    private Button prev,next,bookmark,repeat;
    PhotoJournalScreen(PhotoScreen back,CompoundTag card,PhotoBookmarks marks) {
        super(Component.literal("事件与书签"));
        this.back=back; this.card=card; this.marks=marks; id=card.getUUID("Id");
    }
    @Override public boolean isPauseScreen() { return false; }
    public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    @Override public void onClose() { minecraft.setScreen(back); }
    private Button button(int left,int top,int width,String text,Runnable run) {
        return addRenderableWidget(Button.builder(Component.literal(text),b->run.run())
                .bounds(this.width/2+left,height/2+top,width,17).build());
    }
    @Override protected void init() {
        knife=ConceptSight.canSee(minecraft.player);
        bookmark=button(15,-105,65,"标记此刻",this::mark);
        repeat=button(83,-105,57,"设 A 点",this::loop);
        for (int i=0;i<GROUPS.length;i++) {
            int k=i;
            button(-140+47*i,-83,45,GROUPS[i],()->{
                if (k==0 || k==PhotoJournal.BOOKS) { actor=null; cell=null; }
                group=k; request(0);
            });
        }
        prev=button(-140,87,41,"上页",()->request(page-1));
        next=button(-96,87,41,"下页",()->request(page+1));
        button(-52,87,42,"此刻",()->request(-1));
        button(-7,87,81,lead?"提前 1 秒":"直达事件",()->{ lead=!lead; rebuildWidgets(); });
        button(77,87,63,"时间轴",this::onClose);
        request(page);
    }
    private void loop() {
        int t=back.cursor();
        if (back.loopA<back.loopB) {
            Viewer.send("unloop",back.target());
            back.loopStart=null;
        } else if (back.loopStart==null) {
            back.loopStart=t; onClose();
        } else if (back.loopStart==t) back.loopStart=null;
        else {
            var n=back.target();
            n.putInt("LoopA",Math.min(back.loopStart,t)); n.putInt("LoopB",Math.max(back.loopStart,t));
            Viewer.send("loop",n);
            back.loopStart=null; onClose();
        }
    }
    private void mark() {
        marks.toggle(back.cursor());
        if (group==PhotoJournal.BOOKS) request(-1);
    }
    void edition(CompoundTag update) {
        if (!id.equals(update.getUUID("Id"))) return;
        boolean changed=!card.getList("Cuts",10).equals(update.getList("Cuts",10));
        back.edition(update);
        if (changed) request(page);
    }
    private void request(int number) {
        serial++;wait=0;
        rows=new ListTag();
        waiting=group!=PhotoJournal.BOOKS;
        prev.active=next.active=false;
        if (!waiting) {
            var list=marks.list();
            count=list.size();
            int index=Collections.binarySearch(list,back.cursor());
            int near=Math.max(0,index<0?-index-2:index);
            page=number<0?near/PhotoJournal.PAGE:Math.min(number,Math.max(0,count-1)/PhotoJournal.PAGE);
            for (int i=page*PhotoJournal.PAGE;i<Math.min(count,(page+1)*PhotoJournal.PAGE);i++) {
                int t=list.get(i);
                var row=new CompoundTag();
                row.putInt("T",t); row.putInt("Group",group);
                row.putString("Label",PhotoReel.intact(card,t,t)?"个人书签":"已剪走");
                rows.add(row);
            }
            buttons();
            return;
        }
        var n=back.target();
        n.putInt("Page",number); n.putInt("Group",group); n.putInt("Request",serial);
        if (cell!=null) n.putLong("Cell",cell);
        if (actor!=null) { n.putUUID("Subject",actor); n.putInt("Take",take); }
        Viewer.send("journal",n);
    }
    void receive(CompoundTag n) {
        if (!waiting || !id.equals(n.getUUID("Id")) || serial!=n.getInt("Request")) return;
        rows=n.getList("Rows",10);
        count=n.getInt("Count");page=n.getInt("Page");
        waiting=false;buttons();
    }
    private void buttons() {
        prev.active=page>0;
        next.active=(page+1)*PhotoJournal.PAGE<count;
    }
    @Override public void tick() {
        back.tick();
        if (waiting) wait++;
        if (knife!=ConceptSight.canSee(minecraft.player)) {
            knife=!knife;
            request(0);
        }
        boolean pinned=marks.has(back.cursor());
        bookmark.setMessage(Component.literal(pinned?"移除书签":"标记此刻"));
        repeat.setMessage(Component.literal(back.loopA<back.loopB?"关循环":back.loopStart==null?"设 A 点":
                back.loopStart==back.cursor()?"取消 A":"B 循环"));
    }
    @Override public boolean mouseClicked(double mx,double my,int key) {
        int x=width/2,y=height/2;
        if (key==0 && mx>=x-140 && mx<x+140) {
            if (my>=y-64 && my<y-48 && (actor!=null || cell!=null)) {
                actor=null;cell=null;request(0);return true;
            }
            int index=(int)Math.floor((my-y+47)/20);
            if (index>=0 && index<rows.size()) {
                var row=rows.getCompound(index);
                if (row.getBoolean("Private") && !ConceptSight.canSee(minecraft.player)) return true;
                if (group==PhotoJournal.BOOKS && mx>=x+75) {
                    marks.toggle(row.getInt("T"));request(page);
                } else if (mx>=x+75 && row.contains("Pos")) {
                    cell=row.contains("Cell")?row.getLong("Cell"):ChunkPos.asLong(BlockPos.of(row.getLong("Pos")));request(0);
                } else if (mx>=x && mx<x+75 && row.hasUUID("Subject")) {
                    actor=row.getUUID("Subject");take=row.getInt("Take");request(0);
                } else if (row.getBoolean("Journey") && row.hasUUID("Subject") && !lead &&
                        Viewer.clock().getBoolean("Inside") && id.equals(Viewer.clock().getUUID("Id"))) {
                    var n=back.target();
                    n.putUUID("Subject",row.getUUID("Subject"));
                    n.putInt("Moment",row.getInt("T"));
                    n.putInt("Take",row.getInt("Take"));
                    Viewer.send("focus",n);
                    minecraft.setScreen(null);
                } else back.jump(row.getInt("T")-(lead && group!=PhotoJournal.BOOKS?20:0));
                return true;
            }
        }
        return super.mouseClicked(mx,my,key);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int x=width/2,y=height/2;
        g.fill(0,0,width,height,0x8c070c10);
        g.fill(x-148,y-112,x+148,y+111,0xff172528);
        g.fill(x-148,y-112,x+148,y-110,0xffe5bc7c);
        g.drawString(font,title,x-139,y-100,0xfff5ce91,false);
        g.drawString(font,PhotoScreen.precise(back.cursor()),x-64,y-100,0xffaed8cf,false);
        g.fill(x-139+47*group,y-66,x-96+47*group,y-64,COLORS[group]);
        String filter=(actor!=null?"同一身影 ":"")+(cell==null?"":"同一区块 ");
        String summary=filter.isBlank()?"点事件跳转     点角色或坐标筛选":filter+"  × 清除筛选";
        g.drawString(font,summary,x-139,y-60,0xffb9d2cc,false);
        String total=waiting?"":(page+1)+" / "+Math.max(1,(count+PhotoJournal.PAGE-1)/PhotoJournal.PAGE)+" 页 · "+count+" 条";
        g.drawString(font,total,x+140-font.width(total),y-60,0xffdbc8a9,false);
        if (rows.isEmpty()) g.drawCenteredString(font,waiting?(wait>80?"未收到记录，点此刻重试":"读取中"):
                group==PhotoJournal.BOOKS?"点右上角标记此刻":"这段记录还没有匹配的事件",x,y+6,0xffc6d4d1);
        String details="";
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (row.getBoolean("Private") && !ConceptSight.canSee(minecraft.player)) continue;
            int tick=row.getInt("T"),top=y-47+i*20,accent=COLORS[row.getInt("Group")];
            boolean hover=mx>=x-140 && mx<x+140 && my>=top && my<top+20;
            g.fill(x-140,top,x+140,top+19,hover?0xff435b5c:tick==back.cursor()?0xff39524b:0xff24363a);
            g.fill(x-140,top,x-138,top+19,accent);
            g.drawString(font,PhotoScreen.precise(tick),x-134,top+6,accent,false);
            String label=row.getString("Label")+(row.contains("N")?" ×"+row.getInt("N"):"");
            g.drawString(font,font.plainSubstrByWidth(label,77),x-78,top+6,0xfff6eddf,false);
            if (row.hasUUID("Subject")) {
                String name=PhotoView.display(row.getString("SubjectName"),row.getString("Mob"),row.getInt("Number"));
                g.drawString(font,font.plainSubstrByWidth(name,69),x+3,top+6,hover && mx>=x && mx<x+75?0xffffffff:0xffb4dfd0,false);
            }
            if (row.contains("Pos")) {
                var pos=BlockPos.of(row.getLong("Pos"));
                if (hover) {
                    String action=row.getBoolean("Journey") && row.hasUUID("Subject") && !lead && Viewer.clock().getBoolean("Inside")?
                            "  ·  点事件跟到现场":"";
                    details=row.getString("World")+"  "+pos.getX()+" / "+pos.getY()+" / "+pos.getZ()+action;
                }
                String place=pos.getX()+"  "+pos.getZ();
                g.drawString(font,font.plainSubstrByWidth(place,61),x+78,top+6,hover && mx>=x+75?0xffffffff:0xffb0c7d3,false);
            } else if (group==PhotoJournal.BOOKS) g.drawString(font,"移除",x+98,top+6,0xffdebaae,false);
        }
        String note=back.loopA<back.loopB?"循环  "+PhotoScreen.precise(back.loopA)+"  →  "+PhotoScreen.precise(back.loopB):
                back.loopStart!=null?"A "+PhotoScreen.precise(back.loopStart)+"    选另一刻设置 B 点":
                "书签仅自己可见   ·   播放和循环与同片访客同步";
        if (!details.isEmpty()) note=font.plainSubstrByWidth(details,280);
        g.drawCenteredString(font,marks.error.isEmpty()?note:marks.error,x,y+75,0xffd5bf95);
        super.render(g,mx,my,partial);
    }
}
