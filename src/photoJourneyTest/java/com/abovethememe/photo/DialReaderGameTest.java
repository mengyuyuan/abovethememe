package com.abovethememe.photo;

import net.minecraft.client.*;
import net.minecraft.client.gui.components.EditBox;

final class DialReaderGameTest {
    private static int stage,age;
    private static boolean inspected;
    private static void check(boolean ok,String why) {
        if (!ok) throw new IllegalStateException("Camera back "+stage+" "+why);
    }
    private static void input(PhotoScreen screen,int row,String digits) {
        check(screen.mouseClicked(screen.width/2+(row==0?-58:58),screen.height/2-36,0),"Focus");
        for (char c:digits.toCharArray()) check(screen.charTyped(c,0),"Digit "+c);
    }
    static void tick(Minecraft mc,String name) {
        if (!(mc.screen instanceof PhotoScreen screen)) return;
        var fields=screen.children().stream().filter(w -> w instanceof EditBox).map(w -> (EditBox)w).toList();
        if (fields.size()!=2) return;
        var front=fields.get(0);
        var back=fields.get(1);
        boolean a=name.equals("ReaderA");
        int x=screen.width/2,y=screen.height/2;
        if (a && !inspected) {
            screen.onClose();
            inspected=true;
            System.out.println("DIAL-INSPECT closed=true");
            return;
        }
        if (++age==4) {
            if (stage==0) {
                check(front.getValue().equals("15") && back.getValue().equals("15"),"Another player's settings leaked");
                input(screen,0,a?"3":"0");
                input(screen,1,a?"7":"0");
                if (a) check(screen.mouseScrolled(x+58,y-36,1),"Scroll");
            } else if (stage==1) {
                check(front.getValue().equals("3") && back.getValue().equals("8"),"Personal choice lost");
                screen.mouseClicked(x+16,y-36,0);
                screen.mouseReleased(x+16,y-36,0);
            } else {
                check(!front.active && !back.active && !screen.mouseScrolled(x+58,y-36,1),"Locked wheel");
                check(front.getValue().equals("1") && back.getValue().equals("2"),"Wrong server cap");
            }
        }
        if (age==15) {
            Screenshot.grab(mc.gameDirectory,"dial-"+name+"-"+stage+".png",mc.getMainRenderTarget(),c->{});
            System.out.println("DIAL-READER "+name+" stage="+stage+" value="+front.getValue()+"/"+back.getValue()+" locked="+!front.active);
        }
        if (age==24) {
            if (stage==1) screen.onClose();
            else if (a) screen.keyPressed(257,0,0);
            else screen.mouseClicked(x-75,y+64,0);
            age=0;
            stage++;
        }
    }
}
