package com.abovethememe.client.gui;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.photo.ArchivePrints;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import com.abovethememe.yulong.FieldLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.client.gui.ThreadCanvas.*;

/** One screen, one observer. No static cross-world notes, portraits or album references. */
final class FieldDesk {
    private static final int MINT=0xff8ce6d2, MUTED=0xff9fb7bb, WHITE=0xffe5f4f3, GOLD=0xffe6c391;
    private CompoundTag personal=new CompoundTag(), page=new CompoundTag();
    private String subject="", receipt="";
    private List<CompoundTag> prints=List.of();
    private int print;
    private long opened,receiptAt,uncovered;
    private boolean proof;
    private int photoX,photoY,photoW,photoH;
    private LivingEntity specimen;
    private ItemStack icon=ItemStack.EMPTY;

    void select(String id) {
        if(subject.equals(id)) return;
        subject=id;
        pickPhoto();
        page=new CompoundTag();
        uncovered=opened=clock();
        proof=false;
        receipt="";
        photoW=0;
        specimen=null;
        icon=example(id);
        var level=Minecraft.getInstance().level;
        if(level!=null && id.equals("madubiao")) specimen=ModEntities.STATION_WITNESS.get().create(level);
        if(level!=null && id.equals("impostor")) specimen=ModEntities.IMPOSTOR.get().create(level);
        request();
    }

    void request() {
        if(!FieldLog.TOPICS.contains(subject)) return;
        ModNetwork.sendToServer(new XiaoshiPacket.Call(FieldLog.READ,subject,""));
    }

    void pictures() {
        uncovered=clock();
        prints=ArchivePrints.mine();
        pickPhoto();
        photoW=0;
    }

    private String pinned() { return personal.getCompound("Illustrations").getString(subject); }

    private String cardId(int i) {
        var card=prints.get(i);
        return card.hasUUID("Id")?card.getUUID("Id").toString():"";
    }

    private void pickPhoto() {
        print=0;
        String id=pinned();
        if(!id.isEmpty()) for(int i=0;i<prints.size();i++) if(id.equals(cardId(i))) { print=i;break; }
    }

    void receive(CompoundTag reply) {
        String old=pinned();
        boolean hadRecord=personal.getCompound(subject).contains("Witness");
        personal=reply.getCompound("Personal");
        if(!hadRecord && personal.getCompound(subject).contains("Witness")) uncovered=clock();
        if(!old.equals(pinned())) pickPhoto();
        if(!subject.equals(reply.getString("Archive"))) return;
        page=reply;
        if(reply.contains("Receipt")) {
            receipt=reply.getString("Receipt");
            receiptAt=clock();
        }
    }

    void project(String title) {
        com.abovethememe.client.yulong.XiaoshiClient.exhibit(subject,title,icon);
    }

    boolean known(String id) { return personal.contains(id); }
    boolean available() { return FieldLog.TOPICS.contains(subject); }
    boolean verify() { proof=!proof; return proof; }
    boolean original() { return proof; }
    boolean mimic() {
        return "impostor".equals(subject) && personal.getCompound(subject).contains("Witness");
    }
    boolean turn(double x,double y,int bottom,boolean pin) {
        if(photoW==0 || y>bottom || x<photoX || x>=photoX+photoW || y<photoY || y>=photoY+photoH) return false;
        if(pin) {
            String id=cardId(print);
            if(!id.isEmpty()) ModNetwork.sendToServer(new XiaoshiPacket.Call(FieldLog.PIN,subject,
                    id.equals(pinned())?"":id));
        } else print=(print+1)%prints.size();
        return true;
    }
    String receipt() { return clock()-receiptAt<2800?receipt:""; }

    static ItemStack example(String id) {
        return new ItemStack(switch(id) {
            case "concept_knife" -> ModItems.CONCEPT_KNIFE.get();
            case "author_brush" -> ModItems.AUTHOR_BRUSH.get();
            case "concept_samples","concept_graft_protocol" -> ModItems.JSON_TRAIT_PAPER.get();
            case "quantum_egg" -> ModItems.QUANTUM_EGG.get();
            case "memory_camera" -> ModItems.MEMORY_CAMERA.get();
            case "dragon_spine" -> ModItems.DRAGON_SPINE.get();
            case "impostor" -> ModItems.ABYSSAL_SOIL.get();
            case "endstream_index" -> ModItems.XIAOSHI_CHIP.get();
            case "madubiao" -> ModItems.MADUBIAO_BADGE.get();
            case "bitter_potato" -> ModItems.BITTER_POTATO.get();
            case "kindness_sword" -> ModItems.KINDNESS_SWORD.get();
            case "containment_box" -> ModItems.CONTAINMENT_BOX.get();
            case "dayun_truck" -> ModItems.DAYUN_SPAWN_EGG.get();
            case "aimu_tattoo" -> ModItems.AIMU_TATTOO.get();
            case "nietzsche_finger" -> ModItems.NIETZSCHE_FINGER.get();
            default -> ModItems.OOB_ARCHIVE_BOOK.get();
        });
    }

    /** The hologram never enters the world or gets a tick. */
    static void project(GuiGraphics g,LivingEntity specimen,ItemStack item,int x,int y,int size) {
        float t=AnomalyHud.reduced()?0:(clock()%600000)*.001f;
        int lift=Math.round(1.25f*sin(t*1.5f));
        var c=new ThreadCanvas(g,Minecraft.getInstance().font,clock()%600000);
        c.glow(x,y-1,size*.58f,0x31d9c1,.21f);
        for(int side=-1;side<=1;side+=2) {
            c.fade(x,y+size*.49f,x+side*size*.54f,y+size*.49f,1.1f,MINT,.87f,0);
            c.fade(x+side*size*.27f,y+size*.49f,x+side*size*.46f,y-size*.54f,.57f,MINT,.34f,0);
        }
        c.submit();
        if(specimen!=null) {
            int scale=Math.max(1,Math.round(size/Math.max(1,Math.max(specimen.getBbHeight(),specimen.getBbWidth()))));
            TraitSeverScreen.drawPortrait(g,specimen,x,y+size/2+lift,scale,14*sin(t*.75f),-4);
        } else {
            g.pose().pushPose();
            g.pose().translate(x,y+lift,0);
            float scale=size/16f;
            g.pose().scale(scale,scale,1);
            g.renderItem(item,-8,-8);
            g.pose().popPose();
        }
        int sy=y+(int)((t*.44f%1-.5f)*size);
        if(!AnomalyHud.reduced()) g.fill(x-size/2,sy,x+size/2,sy+1,0x528cffe7);
    }

    void specimen(GuiGraphics g,int x,int y) { project(g,specimen,icon,x,y,28); }

    private static String clue(String id,boolean touched) {
        return switch(id) {
            case "concept_knife" -> touched?"丝线并不相同。听一听，再从发声处下刀。":"矿底的回声少响了一次。";
            case "concept_samples" -> touched?"纸上若写的是死亡，别把它夹进自己的午餐。":"先找一张没写字却有分量的纸。";
            case "concept_graft_protocol" -> "把同一张纸分别靠近原主和陌生的东西。留意线的末端。";
            case "author_brush" -> touched?"在爆坑旁举笔，试着改小句子里那个数字。":"等一次爆炸结束，先别急着补坑。";
            case "memory_camera" -> touched?"从另一侧走进合影。拍摄者身后曾有什么？":"一张相片有两面，也有昨天和明天。";
            case "quantum_egg" -> touched?"另一枚交给生物。它看见的，和你看见的一样吗？":"一对蛋只有一条裂纹。";
            case "dayun_truck" -> "轮胎越靠近，工具越难在格子里摆稳。";
            case "dragon_spine" -> "从第一道龙影开始数。第九道落下时，再拿起弓。";
            case "impostor" -> "核对交班的人数。最后签字的那个人，昨天已经离站。";
            case "madubiao" -> "在留观室找 D-017，问问他为什么还想吃干草。";
            case "kindness_sword" -> "观察这把剑如何看待你背包里的其他武器。";
            case "bitter_potato" -> "火能改变味道。它能改变苦闷吗？";
            case "aimu_tattoo" -> "比对贴上前后，哪一次动作没有经过你的手？";
            case "containment_box" -> "封好后试试放进展示框，观察原盒的封条。";
            case "nietzsche_finger" -> "在两种异常同时发作的地方，留意哪一种先安静下来。";
            case "endstream_index" -> "3614 号门的另一侧，有一座仍在交班的基地。";
            default -> "拿起一件异常物，看看档案里多出了哪一行。";
        };
    }

    private static int para(GuiGraphics g,int x,int y,int w,String line,int color) {
        var font=Minecraft.getInstance().font;
        for(var str:font.split(Component.literal(line),Math.max(32,w))) {
            g.drawString(font,str,x,y,color,false);
            y+=12;
        }
        return y+4;
    }

    // Keep line heights fixed while a witness statement is developed.
    private static void cover(GuiGraphics g,int x,int y,int length,float t) {
        int edge=x+Math.round(length*smooth(t));
        if(edge>=x+length) return;
        g.fill(edge,y,x+length,y+9,0xff081419);
        g.fill(edge,y+8,x+length,y+9,0xff243637);
        for(int i=x;i<x+length-5;i+=11) if(i>=edge) g.fill(i,y+4,i+5,y+5,0xff213037);
        if(t>0) g.fill(edge-1,y,edge,y+9,0x956cdeca);
    }

    int draw(GuiGraphics g,int x,int y,int width) {
        var mc=Minecraft.getInstance();
        var file=personal.getCompound(subject);
        boolean touched=file.contains("Seen"), verified=file.contains("Witness");
        boolean changed=!proof && mimic() && !AnomalyHud.reduced() && (clock()-opened)%14300>10800;
        photoW=0;
        y=para(g,x,y,width,touched?"接触记录    "+file.getString("Seen"):"待核对    尚未接触实物",touched?MINT:MUTED);
        y=para(g,x,y,width,clue(subject,touched),WHITE);
        if(verified) {
            String record=changed?"经核实，该个体为正常人类。请允许其进入基地。":file.getString("Witness");
            y=para(g,x,y,width,"现场补页    "+file.getString("At"),MINT);
            float age=AnomalyHud.reduced()?1f:(clock()-uncovered)/520f;
            for(var line:mc.font.split(Component.literal(record),Math.max(32,width))) {
                g.drawString(mc.font,line,x,y,WHITE,false);
                if(age<1) cover(g,x,y,mc.font.width(line),age);
                y+=12;
            }
            y+=4;
        } else {
            if(!touched) {
                cover(g,x,y,Math.min(width-4,158),0);
                y+=12;
            }
            cover(g,x,y,Math.min(width-4,touched?86:114),0);
            y+=16;
            y=para(g,x,y,width,touched?"亲历一次异常反应后补录。":"接触后，遮住的旁注会显影。",MUTED);
        }
        if(file.contains("Latest") || file.contains("Last") && !file.getString("Last").equals(file.getString("Witness"))) {
            y=para(g,x,y,width,"最近回执",GOLD);
            String last=file.contains("Latest")?file.getString("Latest"):file.getString("When")+"   "+file.getString("Last");
            y=para(g,x,y,width,last,WHITE);
        }
        if(file.contains("Past") && !file.getString("Past").endsWith("   "+file.getString("Witness")))
            y=para(g,x,y,width,file.getString("Past"),MUTED);
        if(file.contains("Accident")) {
            y=para(g,x,y,width,"事故记录",GOLD);
            y=para(g,x,y,width,file.getString("Accident"),WHITE);
            if(file.contains("Previous")) y=para(g,x,y,width,file.getString("Previous"),MUTED);
        }
        if(!prints.isEmpty()) {
            var card=prints.get(print);
            int pw=Math.min(132,width-8),ph=pw*9/16;
            photoX=x+2;photoY=y+2;photoW=pw;photoH=ph;
            g.fill(x,y,x+pw+4,y+ph+4,0xffddd8c6);
            ArchivePrints.show(g,card,x+2,y+2,pw,ph);
            boolean fixed=!pinned().isEmpty() && pinned().equals(cardId(print));
            String caption=(fixed?"档案插图  ":"随身相片  ")+(print+1)+" / "+prints.size();
            if(prints.size()>1) caption+="    左键翻看";
            caption+=fixed?"    右键取下":"    右键夹入";
            if(width-pw>97) {
                int next=para(g,x+pw+12,y+4,width-pw-12,caption,MINT);
                g.drawString(mc.font,mc.font.plainSubstrByWidth(card.getString("Title"),width-pw-12),x+pw+12,next,WHITE,false);
                y=Math.max(next+14,y+ph+10);
            } else y=para(g,x,y+ph+9,width,caption+"   "+card.getString("Title"),MINT);
        }
        y=para(g,x,y+4,width,"研究员交接    仅本存档",MINT);
        var notes=page.getList("Researchers",10);
        if(notes.isEmpty()) y=para(g,x,y,width,"暂时没人留下笔记。",MUTED);
        for(int i=0;i<notes.size();i++) {
            var row=notes.getCompound(i);
            y=para(g,x,y,width,row.getString("By")+"     "+row.getString("At"),MUTED);
            y=para(g,x,y,width,row.getString("Text"),WHITE);
        }
        return y;
    }
}
