package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.GraftWeave;
import com.abovethememe.core.conceptknife.GraftSlot;
import com.abovethememe.core.conceptknife.KnifeFocus;
import com.abovethememe.photo.PhotoView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Objects;

import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** All drawing is local to the viewer. Only a server receipt can start the travelling inscription. */
public final class PaperThreads {
    private PaperThreads() {}
    private static final int LIFE=890;
    private record Flight(GraftWeave msg,String text,long start,Pin from) {}
    private static java.lang.ref.WeakReference<Slot> pickup=new java.lang.ref.WeakReference<>(null);
    private static Pin fromCell;
    private static long dragTime;
    private record Pin(float x,float y) {}
    private static final ArrayList<Flight> flights=new ArrayList<>();
    private static Object level;
    private static int viewer;
    private static long opened,aimed,sampled;
    private static KnifeFocus focus;
    private static int inscription;
    private static String words="",label="";
    private static ItemStack lastPaper;
    private static long lastRead;
    private static boolean holding;
    private static float reach;
    private static long frame;

    /** Use the regular first-person arm, without touching the stack the game is using. */
    public static boolean showPage(ItemStack rendered) {
        if (!GraftWeave.sheet(rendered)) return false;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        return p!=null && mc.screen==null && !mc.options.hideGui && mc.options.getCameraType().isFirstPerson()
                && !PhotoView.active() && !com.abovethememe.photo.Viewer.lost()
                && mc.getCameraEntity()==p && !p.isSpectator() && GraftWeave.sheet(p.getMainHandItem())
                && !GraftWeave.sheet(p.getOffhandItem()) && ConceptSight.canSee(p);
    }

    // Keep a short, intact name on the leaf. Durations and other numeric details remain in the tooltip.
    static String characters(String name,int ink) {
        String value=name.replaceAll("§.","").strip();
        if (value.endsWith("]") && value.indexOf('[')>0)
            value=value.substring(value.indexOf('[')+1,value.length()-1).strip();
        value=value.replaceFirst("^(?:\\[[^\\]]*]|【[^】]*】)\\s*","")
                .replaceFirst("^(?:方块法则|声音法则|方块特性|技能|特性|声音|药效)\\s*[：·:]\\s*","")
                .replaceFirst("(?:[(（]| Lv\\.).*$","").strip();
        if (value.length()>2 && (value.endsWith("法则") || value.endsWith("概念")))
            value=value.substring(0,value.length()-2);
        if (value.isBlank() || value.equals("剥离特性纸") || value.equals("Severed Trait Paper")) return GraftWeave.seal(ink);
        int count=value.codePointCount(0,value.length());
        int limit=value.codePoints().anyMatch(ch->ch>255)?7:14;
        return count<=limit ? value : value.substring(0,value.offsetByCodePoints(0,limit-1))+"…";
    }

    private static boolean current(Minecraft mc,boolean sight,long now) {
        var p=mc.player;
        boolean ok=p!=null && mc.level!=null && sight && !PhotoView.active();
        if (!ok || mc.level!=level || p.getId()!=viewer) {
            flights.clear();
            pickup.clear();
            fromCell=null;
            focus=null;
            words=label="";
            lastPaper=null;
            reach=0;
            holding=false;
            frame=0;
            level=ok ? mc.level : null;
            viewer=ok ? p.getId() : -1;
        }
        for (int i=flights.size()-1;i>=0;i--) if (now-flights.get(i).start>=LIFE) flights.remove(i);
        return ok;
    }

    public static void accept(GraftWeave msg) {
        var mc=Minecraft.getInstance();
        long now=clock();
        if (!current(mc,ConceptSight.canSee(mc.player),now)) return;
        if (msg.mode()==MODE_CONTAINER_SLOT || msg.mode()==MODE_OFFHAND_ITEM) {
            if (msg.actor()!=viewer) return;
            if (msg.mode()==MODE_CONTAINER_SLOT && msg.menu()!=mc.player.containerMenu.containerId) return;
        }
        String chars=msg.actor()==viewer && now-lastRead<260 && !words.isEmpty() && msg.tone()==inscription
                && msg.mode()!=MODE_CONTAINER_SLOT && !msg.offhand()
                ? words : GraftWeave.seal(msg.tone());
        // Rapid use replaces the previous thread from that hand. Never double up on one paper.
        flights.removeIf(f->f.msg.actor()==msg.actor() && f.msg.offhand()==msg.offhand()
                && (msg.mode()==MODE_CONTAINER_SLOT)==(f.msg.mode()==MODE_CONTAINER_SLOT));
        if (flights.size()>=12) flights.remove(0);
        Pin start=msg.mode()==MODE_CONTAINER_SLOT && now-dragTime<1250 ? fromCell : null;
        flights.add(new Flight(msg,chars,now,start));
    }

    private static int side(Player player,boolean off) {
        return (player.getMainArm()==HumanoidArm.LEFT)^off ? -1 : 1;
    }

    // Use the block the crosshair actually touched. A dropped item can be in front of this hit.
    private static KnifeFocus aim(Minecraft mc,Player player,ItemStack paper,long now) {
        if (now-sampled<42) return focus;
        sampled=now;
        var pick=KnifeFocus.pick(player);
        if (pick!=null && pick.mode()==MODE_ITEM_ENTITY) return pick;
        if (mc.hitResult instanceof EntityHitResult entity && entity.getEntity().isAlive())
            return new KnifeFocus(MODE_ENTITY,entity.getEntity().getId(),net.minecraft.core.BlockPos.ZERO);
        if (mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && (GraftWeave.aimsAtBlock(paper,player.isShiftKeyDown())
                    || com.abovethememe.core.conceptknife.BlockReturn.matches(player.level(),hit.getBlockPos(),paper)))
            return new KnifeFocus(MODE_BLOCK,-1,hit.getBlockPos());
        return null;
    }

    private static Pin hand(Player caster,boolean off,int w,int h) {
        float s=side(caster,off);
        Vec3 front=Vec3.directionFromRotation(0,caster.getYRot());
        Vec3 right=Vec3.directionFromRotation(0,caster.getYRot()+90);
        Vec3 palm=caster.getPosition(ThreadMesh.partial()).add(0,caster.getBbHeight()*.48,0)
                .add(front.scale(.25)).add(right.scale(.36*s));
        var at=ThreadMesh.project(palm,w,h);
        return at==null ? null : new Pin(at.x,at.y);
    }

    private static Pin target(int mode,int id,Vec3 point,int w,int h) {
        var mc=Minecraft.getInstance();
        Entity e=mode==MODE_BLOCK || mode==MODE_WORLD || mode==MODE_OFFHAND_ITEM ? null : mc.level.getEntity(id);
        if (e!=null) {
            if (e.isInvisibleTo(mc.player) && e!=mc.player) return null;
            if (e==mc.player && mc.options.getCameraType().isFirstPerson())
                return new Pin(w*.5f+side(mc.player,false)*Math.min(w*.11f,h*.16f),h*.89f);
            if (ThreadMesh.project(e.getBoundingBox().getCenter(),w,h)==null) return null;
            var at=ThreadSight.project(mode==MODE_ITEM_ENTITY ? mode : MODE_ENTITY,id,null,w,h);
            return new Pin(at.x(),at.y());
        }
        if (mode==MODE_OFFHAND_ITEM) return new Pin(w*.5f-side(mc.player,false)*Math.min(w*.3f,h*.54f),h*.77f);
        if (point==null) return null;
        var p=ThreadMesh.project(point,w,h);
        if (p==null) return null;
        return new Pin(p.x,p.y);
    }

    private static Pin aimPoint(KnifeFocus hit,int w,int h) {
        if (hit.mode()!=MODE_BLOCK) return target(hit.mode(),hit.id(),null,w,h);
        var a=ThreadSight.project(MODE_BLOCK,-1,hit.pos(),w,h);
        return new Pin(a.x(),a.y());
    }

    static void world(GuiGraphics g,int w,int h,boolean sight) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        long now=clock();
        if (!current(mc,sight,now) || mc.getCameraEntity()!=p) return;
        ItemStack stack=p.getMainHandItem();
        boolean paper=GraftWeave.sheet(stack) && !p.isSpectator();
        boolean first=mc.options.getCameraType().isFirstPerson();
        boolean shown=paper && first && !GraftWeave.sheet(p.getOffhandItem());
        if (paper && !holding) { opened=now; sampled=0; }
        holding=paper;
        if (!paper) { focus=null; lastPaper=null; }
        if (!paper && flights.isEmpty()) return;
        if (paper) {
            String next=GraftWeave.inscription(stack);
            int tone=GraftWeave.ink(stack);
            lastRead=now;
            if (stack!=lastPaper || tone!=inscription || !next.equals(label) || words.isEmpty()) {
                lastPaper=stack;
                inscription=tone;
                label=next;
                words=characters(next.isEmpty() ? stack.getHoverName().getString() : next,tone);
                sampled=0;
            }
            var hit=aim(mc,p,stack,now);
            if (!Objects.equals(focus,hit)) {
                focus=hit;
                aimed=now;
            }
        }
        long elapsed=now-opened;
        float dt=frame==0 ? .05f : clamp((now-frame)*.001f,0,.08f);
        frame=now;
        reach=mix(reach,focus==null?0:1,1-(float)Math.exp(-dt*10));
        float s=Math.min(w/470f,h/312f);
        var c=new ThreadCanvas(g,mc.font,now%600000);
        var page=PaperArt.pose(w,h,side(p,false),c.time,ease(elapsed/240f));
        Pin root=new Pin(page.eyeX(),page.cy());
        Flight last=null;
        for (var f:flights) if (f.msg.actor()==viewer && f.msg.mode()!=MODE_CONTAINER_SLOT && !f.msg.offhand()) last=f;
        float progress=last==null ? 1 : (now-last.start)/(float)LIFE;
        boolean releasing=first && progress<.33f;
        boolean leaf=shown && progress>.62f || releasing;
        float fold=releasing ? smooth(progress/.33f) : 0;
        float alpha=releasing ? 1 : smooth((progress-.62f)/.26f)*ease(elapsed/180f);
        if (leaf) PaperArt.sheet(c,page,fold,alpha);
        if (focus!=null && progress>=1) {
            Pin start=first?root:hand(p,false,w,h),end=aimPoint(focus,w,h);
            if (start!=null && end!=null) {
                float u=(now-aimed)/210f;
                PaperArt.sew(c,start.x,start.y,end.x,end.y,u,
                        reach*.93f,s,true,false);
            }
        }
        for (var f:flights) {
            var msg=f.msg;
            if (msg.mode()==MODE_CONTAINER_SLOT) continue;
            if (!(mc.level.getEntity(msg.actor()) instanceof Player caster) || caster.isInvisibleTo(p) && caster!=p) continue;
            Pin start=caster==p && first ? (msg.offhand() ?
                    new Pin(w*.5f+side(p,true)*w*.29f,h*.73f) : root) : hand(caster,msg.offhand(),w,h);
            Pin end=target(msg.mode(),msg.target(),msg.point(),w,h);
            if (start==null || end==null) continue;
            float t=(now-f.start)/(float)LIFE;
            if (msg.restored()) PaperArt.closeSeam(c,start.x,start.y,end.x,end.y,t,s);
            else PaperArt.sew(c,start.x,start.y,end.x,end.y,t,
                    1-smooth((t-.81f)/.19f),s,false,false);
        }
        c.submit();
        if (leaf) PaperTitle.draw(g,page,releasing ? last.text : words,alpha*(1-smooth(fold*1.78f)));
    }

    private static Slot visibleSlot(AbstractContainerMenu menu,int id) {
        var p=Minecraft.getInstance().player;
        if (id<0 || id>=menu.slots.size()) return null;
        if (menu!=p.inventoryMenu && p.isCreative() && menu.containerId==0) {
            if (id>=p.inventoryMenu.slots.size()) return null;
            var actual=p.inventoryMenu.getSlot(id);
            // The catalogue shows only the hotbar. Its indices differ from those in the inventory tab.
            if (menu.getSlot(id).container!=p.getInventory()) {
                for (var s:menu.slots) if (s.container==p.getInventory() &&
                        s.getContainerSlot()==actual.getContainerSlot()) return s;
                return null;
            }
        }
        return menu.getSlot(id);
    }

    /** A single knot in the free corner remains visible after the transfer has settled. */
    private static void knots(GuiGraphics g,AbstractContainerMenu menu,Player player,Slot hovered,int left,int top,long now) {
        ThreadCanvas c=null;
        for (Slot slot:menu.slots) {
            if ((slot.container!=player.getInventory() && slot!=hovered) || !slot.isActive()
                    || !com.abovethememe.core.conceptknife.ConceptItemGrafting.hasAnyGraft(slot.getItem())) continue;
            if (c==null) c=new ThreadCanvas(g,Minecraft.getInstance().font,now%600000);
            float x=left+slot.x+3,y=top+slot.y+3;
            boolean near=hovered==slot;
            int amber=near ? WARM : 0xFFD589;
            c.glow(x,y,near?6:5,INK,.83f);
            c.splinter(x,y,-.94f,3.4f,2.02f,.22f,INK,.91f);
            c.fade(x-1,y+5,x,y,.94f,amber,.06f,.95f);
            c.fade(x,y,x+5,y-1,.94f,amber,.95f,.06f);
            c.splinter(x,y,-.94f,near?3.12f:2.68f,1.35f,.22f,amber,1);
            if (near) c.glint(x,y,2.3f+.44f*sin(c.time*3),PEARL,.92f);
        }
        if (c!=null) c.submit();
    }

    static void bag(GuiGraphics g,AbstractContainerMenu menu,Slot hovered,int left,int top,int mx,int my) {
        var mc=Minecraft.getInstance();
        long now=clock();
        if (!current(mc,ConceptSight.canSee(mc.player),now)) return;
        var carried=menu.getCarried();
        boolean creative=menu!=mc.player.inventoryMenu && mc.player.isCreative() && menu.containerId==0;
        boolean owned=hovered!=null && (!creative || hovered.container==mc.player.getInventory());
        if (carried.isEmpty() && owned && hovered.hasItem() && pickup.get()!=hovered) {
            pickup=new java.lang.ref.WeakReference<>(hovered);
            if (creative) GraftSlot.rememberPickup(mc.player,hovered);
        }
        boolean holdingPaper=GraftWeave.sheet(carried);
        boolean reverse=owned && GraftWeave.sheet(hovered.getItem()) && !carried.isEmpty();
        boolean blade=owned && carried.getItem() instanceof com.abovethememe.item.ConceptKnifeItem
                && hovered.hasItem() && com.abovethememe.core.conceptknife.ConceptBladeAttachment.canAttachTo(hovered.getItem());
        if (holdingPaper || reverse) {
            var origin=creative ? visibleSlot(menu,GraftSlot.pickupSlot()) : pickup.get();
            fromCell=origin!=null && origin.index>=0 && origin.index<menu.slots.size()
                    && menu.getSlot(origin.index)==origin && origin!=hovered
                    ? new Pin(origin.x+8,origin.y+8) : null;
            dragTime=now;
        }
        g.pose().pushPose();
        try {
            g.pose().translate(0,0,345);
            knots(g,menu,mc.player,owned?hovered:null,left,top,now);
            if (!holdingPaper && !reverse && flights.isEmpty() && !blade) return;
            g.pose().translate(0,0,60);
            var c=new ThreadCanvas(g,mc.font,now%600000);
            if (blade) {
                float cx=mc.getWindow().getGuiScaledWidth()*.5f,cy=mc.getWindow().getGuiScaledHeight()-13;
                String tip=c.fit("右键 · 将刀附着到 "+hovered.getItem().getHoverName().getString(),mc.getWindow().getGuiScaledWidth()-32);
                c.tetherLight(cx,cy,mc.font.width(tip)+28,28);
                c.word(tip,cx,cy,mc.getWindow().getGuiScaledWidth()-20,true,true);
            }
            if ((holdingPaper || reverse) && owned && hovered.hasItem() && hovered.isActive()
                    && flights.stream().noneMatch(f->f.msg.mode()==MODE_CONTAINER_SLOT && visibleSlot(menu,f.msg.target())==hovered)) {
                int x=left+hovered.x+8,y=top+hovered.y+8;
                float sx=fromCell==null ? x+(x<left+86?12:-12) : left+fromCell.x;
                float sy=fromCell==null ? y-12 : top+fromCell.y;
                PaperArt.sew(c,sx,sy,mx,my,1,.92f,.86f,true,true);
            }
            for (var f:flights) {
                var msg=f.msg;
                if (msg.mode()!=MODE_CONTAINER_SLOT || msg.menu()!=menu.containerId || msg.target()<0
                        || msg.target()>=menu.slots.size()) continue;
                var dest=visibleSlot(menu,msg.target());
                if (dest==null || !dest.isActive()) continue;
                float x=left+dest.x+8,y=top+dest.y+8;
                float t=(now-f.start)/(float)LIFE;
                float begin=1-smooth(t/.4f);
                int side=x<(left+86)?1:-1;
                float sx=f.from==null ? x+side*18 : left+f.from.x;
                float sy=f.from==null ? y-21 : top+f.from.y;
                if (begin>.01f) {
                    var page=new PaperArt.Sheet(sx+side*7,sy,.2f,.15f*side,side);
                    PaperArt.sheet(c,page,1-begin,begin);
                }
                if (msg.restored()) PaperArt.closeSeam(c,sx,sy,x,y,t,.65f);
                else PaperArt.sew(c,sx,sy,x,y,t,1-smooth((t-.78f)/.22f),.85f,false,true);
            }
            c.submit();
        } finally {
            g.pose().popPose();
        }
    }
}
