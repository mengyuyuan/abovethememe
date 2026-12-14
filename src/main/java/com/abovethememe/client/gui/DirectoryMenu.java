package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptDirectory;
import com.abovethememe.core.conceptknife.ConceptDirectory.Group;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** An overlay on the trait list. It only returns a filter, never a sever request. */
final class DirectoryMenu {
    private static final int HEIGHT=19;
    private ConceptDirectory directory;
    private List<Group> choices;
    private Group selected;
    private int x,y,w,h,cols,first,rows,left,top,width;
    boolean open;

    DirectoryMenu(List<TraitEntry> entries) { refresh(entries,false); }

    void refresh(List<TraitEntry> entries, boolean sameTarget) {
        directory=new ConceptDirectory(entries);
        choices=directory.available();
        if (!sameTarget || directory.count(selected)==0) reset();
        scroll(0);
    }

    void reset() { selected=null; first=0; open=false; }
    boolean includes(TraitEntry row) { return directory.includes(row,selected); }
    boolean matches(TraitEntry row,String q) { return directory.matches(row,q); }
    String labels(TraitEntry row) { return directory.labels(row); }

    void layout(int right,int top,int x,int y,int w,int h) {
        this.width=Math.min(92,Math.max(61,w/4));
        this.left=right-width;
        this.top=top;
        this.x=x; this.y=y; this.w=w; this.h=h;
        cols=Math.max(1,(w-7)/108);
        rows=Math.max(1,(h-4)/HEIGHT);
        scroll(0);
    }

    boolean button(double mx,double my) { return mx>=left && mx<left+width && my>=top && my<top+15; }
    int headerEnd() { return left-5; }
    void scroll(double delta) {
        int max=Math.max(0,choices.size()/Math.max(1,cols)+1-rows);
        first=Math.min(max,Math.max(0,first-(int)Math.signum(delta)));
    }
    private int cell(double mx,double my) {
        int cw=(w-7)/cols;
        if (mx<x+2 || mx>=x+2+cols*cw || my<y+2 || my>=y+2+rows*HEIGHT) return -1;
        return (first+(int)(my-y-2)/HEIGHT)*cols+(int)(mx-x-2)/cw;
    }
    boolean select(double mx,double my) {
        int i=cell(mx,my);
        open=false;
        if (i<0 || i>choices.size()) return false;
        selected=i==0?null:choices.get(i-1);
        return true;
    }
    void draw(GuiGraphics g,Font font,int mx,int my) {
        boolean active=selected!=null || open;
        g.fill(left,top,left+width,top+15,button(mx,my)?0xFF325771:active?0xFF285464:0xFF233A53);
        g.fill(left,top,left+width,top+1,active?0xFF90E8CF:0xFF74B5CF);
        String title=open?"关闭目录":selected==null?"概念目录":selected.label;
        g.drawCenteredString(font,font.plainSubstrByWidth(title,width-4),left+width/2,top+3,active?0xFFADFFE0:0xFFDDF4FF);
        if (!open) return;
        g.fill(x,y,x+w,y+h,0xFF101E2F);
        int cellWidth=(w-7)/cols;
        int hover=cell(mx,my);
        for(int k=0;k<cols*rows;k++) {
            int i=first*cols+k;
            if(i>choices.size()) break;
            Group group=i==0 ? null : choices.get(i-1);
            int dx=x+2+(k%cols)*cellWidth,dy=y+2+(k/cols)*HEIGHT;
            g.fill(dx,dy,dx+cellWidth-2,dy+HEIGHT-2,i==hover?0xFF385770:
                    selected==group?0xFF205664:0xFF1B3046);
            String num=group==null?"--":group.number;
            String count=Integer.toString(directory.count(group));
            int countX=dx+cellWidth-7-font.width(count);
            g.drawString(font,num,dx+4,dy+4,0xFF8DD5DA);
            g.drawString(font,font.plainSubstrByWidth(group==null?"全部概念":group.label,
                    countX-dx-24),dx+20,dy+4,0xFFEDF6FF);
            g.drawString(font,count,countX,dy+4,0xFFF4D08A);
        }
        int total=choices.size()/cols+1;
        if(total>rows) {
            int sy=y+first*h/total;
            g.fill(x+w-4,sy,x+w-2,sy+h*rows/total,0xFF8DD5DA);
        }
    }
}
