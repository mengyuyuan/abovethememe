package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.BrushTraces;
import com.abovethememe.core.authorbrush.InkBells;
import com.abovethememe.core.authorbrush.InkSentence;
import com.abovethememe.core.authorbrush.LiveScene;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** The punctuation is part of the sentence. The ink dot is a place in time, the comma
 * suspends one act and the closing stop seals exactly what is currently written. */
final class InkMargin {
    final List<BlockPos> bells=new ArrayList<>(), sites=new ArrayList<>();
    final List<String> effects=new ArrayList<>(), names=new ArrayList<>();
    boolean pausable,held,kept,pin,following;
    String earlier="",clock="",state="",before="",after="",preview="";
    private int effect,revision;
    private String manuscript="";
    private long revised;
    boolean invalid;
    private String trade="",buyer="";
    private BlockPos launch;
    private int markerX,markerY;
    int grabX,grabY;
    private record Part(String text,String choice,String hint) {}

    SceneFocus read(String line,SceneFocus focus) {
        var f=line.split("\t",-1);
        switch (f[0]) {
            case "@live" -> {
                pausable=Boolean.parseBoolean(f[2]); held=Boolean.parseBoolean(f[3]);
                return focus.expected(f[1]);
            }
            case "@event" -> {
                var v=new RealityLogEntry.ClientView(Integer.parseInt(f[1]),f[2],f[3],f[4],false,false,
                        f[5],f[6],f[7],Integer.parseInt(f[8]),Integer.parseInt(f[9]));
                var p=InkBells.parse(f[10]);
                long time=Long.parseLong(f[12]);
                long hour=Math.floorMod(time,24000)/1000;
                String period=hour<6?"晨":hour<11?"午":hour<13?"暮":hour<23?"夜":"晓";
                clock="第"+(Math.floorDiv(time,24000)+1)+"日"+period;
                kept=Boolean.parseBoolean(f[13]);
                revision=Integer.parseInt(f[14]);
                return SceneFocus.record(new BrushTraces.Mark(v,p)).expected(f[11]);
            }
            case "@bell" -> bells.add(InkBells.parse(f[1]));
            case "@cause" -> earlier=f[1];
            case "@then" -> { effects.add(f[1]); names.add(TraceStory.localized(f[2])); }
            case "@trade" -> { trade=f[1]; buyer=TraceStory.localized(f[2]); }
            case "@profession" -> {
                String name=f[1].replace("minecraft:","");
                if (!name.equals("none") && !name.isBlank()) {
                    String role=TraceStory.localized("entity.minecraft.villager."+name);
                    state=role+"   ·   等级 "+f[2]+(buyer.isBlank()?"":"   ·   上一位客人是"+buyer);
                } else if (!buyer.isBlank()) state="上一位客人是"+buyer;
            }
            case "@state" -> state=f[1];
            case "@away" -> state=(state.isBlank()?"":state+"   ·   ")+"事发处  "+f[1];
            case "@before" -> {
                if (f.length<6 || focus.trace()==null) before=f[1];
                else {
                    var e=focus.trace().entry();
                    before=TraceStory.tell(new RealityLogEntry.ClientView(e.id(),e.categoryName(),e.timestamp(),f[1],false,false,
                            f[2],f[3],f[4],Integer.parseInt(f[5]),0));
                }
            }
            case "@draft" -> after=f[1].startsWith("转给entity.")?"转给"+TraceStory.localized(f[1].substring(2)):f[1];
            case "@launch" -> launch=InkBells.parse(f[1]);
            default -> {}
        }
        return focus;
    }

    static boolean active(SceneFocus focus) {
        return LiveScene.NOW.equals(focus.scope()) || focus.trace()!=null;
    }
    boolean overTime(int x,int y) {
        return !clock.isEmpty() && Math.abs(markerX-x)<30 && Math.abs(markerY-y)<11;
    }
    private List<Part> parts(SceneFocus focus) {
        if (LiveScene.NOW.equals(focus.scope()) && focus.entity() instanceof net.minecraft.world.entity.item.PrimedTnt t) {
            String who=t.getOwner()==null?"这枚":t.getOwner().getName().getString()+"的";
            return List.of(new Part(who+" TNT ","全部","查看这一枚引信"),
                    new Part("即将炸开","动作","让这一次爆炸绽成焰火"),new Part("，引信还剩 "+t.getFuse()+" 刻","引信","直接改写引信剩余的刻数"));
        }
        if (LiveScene.NOW.equals(focus.scope()) && focus.entity()!=null && InkMoment.quarry(focus.entity())!=null && !pausable) {
            return List.of(new Part(focus.entity().getName().getString(),"全部","查看这次追赶"),
                    new Part("正追着","动作","改变追逐或停下"),
                    new Part(InkMoment.quarry(focus.entity()).getName().getString(),"选取","拖到另一个目标，狼也可以追逐地上的骨头"));
        }
        if (focus.entity() instanceof Projectile p) {
            var target=InkMoment.along(p);
            String who=p.getOwner()==null?"":p.getOwner().getName().getString()+"射出的";
            return List.of(new Part(who,"归属","查看这次发射的归属"),new Part(p.getName().getString(),"载体","把飞行物换成鸡蛋或花"),
                    new Part("正飞向","动作","改动方向或让它折返"),new Part(target==null?"前方":target.getName().getString(),"选取","拖到另一个目标或一口钟上"));
        }
        if (focus.trace()!=null) {
            var m=focus.trace().entry();
            String who=TraceStory.localized(m.subject()),body=TraceStory.localized(m.object());
            String d=m.detail();
            if (m.categoryName().equals("DAMAGE") && d.equals("arrow") && m.count()>0) {
                return List.of(new Part(who.isBlank()?"一支箭":who+"的箭","来源","查看确有记录的来路"),
                        new Part("射中了","动作","把射中改成擦过"),new Part(body,"选取","将落点引到另一位生灵或一口钟上"),
                        new Part("，夺走了","结果","改为治疗或转交"),new Part(TraceStory.hearts(m.count())+" 点生命","数值","改这一次实际受的伤"));
            }
            if (m.categoryName().equals("DEATH")) {
                String full=focus.title();
                String name=body.isBlank()?"":body;
                if (full.startsWith(name) && !name.isBlank())
                    return List.of(new Part(name,"本身","救回原来的生命"),new Part(full.substring(name.length()).replace("。",""),"动作","改写这一条命的结局"));
            }
            if (m.categoryName().equals("EXPLOSION") && m.count()>0) {
                String title=focus.title().replace("。","");
                int i=title.indexOf(String.valueOf(m.count())+" 格");
                if (i>0) return List.of(new Part(title.substring(0,i),"来源","沿起因寻找同场的伤亡"),
                        new Part(title.substring(i),"缺口","只改仍然敞开的缺口"));
            }
        }
        String title=focus.title().replaceFirst("[。…]+$","");
        return List.of(new Part(title,"全部","查看这件事还可以怎么写"));
    }

    // A new verb displaces the old one in the same line. Hover the original
    // sentence to see its words again without losing the draft.
    private String correction(SceneFocus focus,String draft,InkMoment.Aim target) {
        if (draft.isBlank() || invalid) return "";
        if (LiveScene.NOW.equals(focus.scope())) {
            var who=focus.entity().getName().getString();
            if (target!=null) {
                if (target.draft().startsWith("明早送给")) return target.text()+"的，是原来那支箭";
                if (target.draft().startsWith("敲钟=")) return who+"在半空转弯，飞向了这口钟";
                if (target.draft().startsWith("落点=")) return who+"改道，飞向了"+target.text();
                return who+target.text();
            }
            var word=InkSentence.meaning(LiveScene.NOW,draft,"");
            if (word.matches("引信=[1-9][0-9]{0,4}") && Integer.parseInt(word.substring(3))<=32767)
                return "这枚 TNT 的引信还要烧 "+word.substring(3)+" 刻";
            return switch(word) {
                case "转向钟" -> bells.isEmpty()?"":who+"在半空转弯，飞向了钟";
                case "折返" -> who+"循着来路，飞向原来的射手";
                case "转向我" -> who+"转而朝我飞来";
                case "擦过" -> who+"向旁边一偏，擦身而过";
                case "熄灭" -> focus.entity() instanceof net.minecraft.world.entity.item.PrimedTnt?
                        "火星灭了，地上只剩下一块 TNT":who+"打消了引爆自己的念头";
                case "绽成焰火" -> "引信燃尽，火星绽成了一束焰火";
                case "换成鸡蛋" -> "飞来的东西变成了一枚鸡蛋";
                case "化成花" -> who+"在半空化作了一枝花";
                case "打了个喷嚏" -> who+"鼓足了气，却只打了个喷嚏";
                case "扑向骨头" -> who+"撇下了猎物，朝骨头扑去";
                case "追逐=无" -> who+"停下了这次追赶";
                case "追逐=我" -> who+"转身朝我追来";
                case "轻轻落下" -> who+"轻轻落地，毫发无伤";
                case "明早送给我" -> "第二天日出，这支箭才会落在我脚边";
                default -> "";
            };
        }
        if (focus.trace()==null) return "";
        var event=focus.trace().entry();
        String name=TraceStory.localized(event.object());
        String word=target==null?InkSentence.meaning(event.categoryName(),draft,name):target.draft();
        if ((word.startsWith("敲钟=") || word.equals("敲响钟")) && !bells.isEmpty())
            return event.categoryName().equals("DAMAGE")?"这一箭擦过"+name+"，敲响了钟":"这一箭敲响了钟";
        if (target!=null && word.startsWith("转给=")) return target.text();
        if (word.startsWith("铁傀儡及时赶到")) return "这一次铁傀儡及时赶到，村民都活了下来";
        if (word.startsWith("合救村民=")) return "这 "+word.substring(5)+" 位村民都活了下来";
        if (event.categoryName().equals("DAMAGE") && word.matches("伤害=[0-9]+([.][0-9]+)?"))
            return word.equals("伤害=0")?"这一击擦过了"+name:name+"受到了 "+word.substring(3)+" 点伤害";
        if (event.categoryName().equals("EXPLOSION") && word.matches("保留=[0-9]+"))
            return word.equals("保留=0")?"硝烟散尽，缺口重新合拢":"烟尘落定，只留下 "+word.substring(3)+" 格缺口";
        return switch(word) {
            case "下次来箭敲钟" -> "下一支飞进钟声范围的箭会转向这口钟";
            case "以后来箭敲钟" -> "从今往后，飞进这里的箭都会转向这口钟";
            case "下次爆炸修街" -> "下一声爆炸，会把钟边的新旧缺口一起补好";
            case "以后爆炸修街" -> "今后，爆炸将替钟边的人们修补整条街";
            case "下次爆炸修墙" -> "下一次爆炸过后，钟声会把缺口补上";
            case "以后爆炸修墙" -> "此后每一场爆炸过后，钟声都会把缺口补上";
            case "减半" -> "这一击留下的伤，只有原来的一半";
            case "回到现场" -> name+"沿着旧路，回到倒下的地方";
            case "井底多了一格水" -> name+"从高处坠下，所幸落脚处还有一格水";
            case "擦过" -> "这一击擦过了"+name;
            case "躲过了" -> name+"躲过了这一劫，重新站了起来";
            case "修墙并救人" -> "断墙合拢，遇难的人重新站了起来";
            case "只补缺口" -> "墙上的缺口合拢了，其余的事照旧";
            case "只救回遇难者" -> "人回来了，墙上还留着那一夜的缺口";
            case "它只打了个喷嚏" -> "苦力怕只是打了个喷嚏";
            case "每天清晨开一朵花" -> "此后每逢天亮，"+name+"倒下的地方就会开一朵花";
            case "让花期结束" -> "今天的花，成了最后一朵";
            case "原谅这一次" -> name+"原谅了"+TraceStory.localized(event.subject())+"，只此一次";
            case "这笔买卖不占次数" -> "货物已经交了出去，他还能再卖一次";
            case "记住这份善意" -> name+"记下了那位客人的好意";
            case "认我为救命恩人" -> name+"醒了过来，记得是我救了他";
            case "村民都活了下来" -> "这一次遇险的村民都活了下来";
            case "同日附近村民都活了下来" -> "这一天，在此遇难的村民都活了下来";
            case "原地长出一棵树" -> name+"倒下的地方，生出了一棵树";
            default -> "";
        };
    }
    void line(ThreadCanvas c,InkPage ink,SceneFocus focus,int w,int y,String filter,String draft,InkMoment.Aim target,Consumer<String> action) {
        String change=correction(focus,draft,target);
        if (!change.equals(manuscript)) { manuscript=change;revised=ink.now; }
        float t=AnomalyHud.reduced()?1:unit((ink.now-revised)/355f);
        int max=Math.min(470,w-46);
        var original=parts(focus);
        int originalWidth=original.stream().mapToInt(p->c.font.width(p.text)).sum();
        // A short replacement must not drag the full stop away from the pointer when
        // moving between the original sentence and the corrected one.
        int stableEnd=(w+Math.min(max,Math.round(Math.max(originalWidth,c.font.width(change))*1.19f)))/2;
        boolean rewrite=!change.isEmpty() && (Math.abs(ink.my-y)>10 || ink.mx>=stableEnd);
        boolean replaced=rewrite && t>.43f;
        var parts=replaced?List.of(new Part(change,"全部","移到句中重新选词")):original;
        int total=parts.stream().mapToInt(p->c.font.width(p.text)).sum();
        float scale=Math.min(1.19f,max/(float)Math.max(1,total));
        float start=(w-total*scale)*.5f;
        if (scale<.83f) {
            parts=List.of(new Part(c.fit(replaced?change:focus.title(),max),"全部",focus.title()));
            scale=1;
            start=(w-c.font.width(parts.get(0).text))*.5f;
        }
        float a=ink.presence();
        veil(c,w*.5f,y,w-2*start+32,21,INK,.76f*a);
        float x=start;
        for (var p:parts) {
            if (p.text.isBlank()) continue;
            float width=c.font.width(p.text)*scale;
            int left=Math.round(x);
            boolean hot=ink.hit(left,y-9,Math.round(width),18,p.hint,()->action.accept(p.choice));
            if (p.choice.equals("选取")) { grabX=Math.round(x+width*.5f);grabY=y; }
            boolean selected=p.choice.equals(filter);
            int color=hot || selected?GOLDLIGHT:p.choice.equals("选取") || p.choice.equals("数值")?JADE:PALE;
            if (replaced) {
                float f=ease((t-.43f)/.57f);
                c.text(p.text,x,y-scale*4.6f-3*(1-f),RED,f*a,scale);
                brush(c,x,y+6,x+width*f,y+5.5f,.8f,LACQUER,.86f*a);
            } else c.text(p.text,x,y-scale*4.6f,color,a,scale);
            if (hot || selected || color==JADE) brush(c,x,y+6,x+width-1,y+6.4f,.85f,color,(hot?.95f:.48f)*a);
            x+=width;
        }
        if (rewrite && !replaced) {
            float tip=mix(start,x,ease(t/.43f));
            brush(c,start,y+2,tip,y-2,1.6f,LACQUER,.9f*a);
            brush(c,start+1,y+3,tip,y-.6f,.6f,RED,.77f*a);
        }
        int point=(change.isEmpty()?Math.round(x):stableEnd)+2;
        if (point>x+6) c.fade(x+2,y+5,point,y+5,.6f,RED,.28f*a,.08f*a);
        boolean comma=pausable && LiveScene.NOW.equals(focus.scope()) && draft.isBlank();
        boolean hot=ink.hit(point,y-11,17,22,comma?(held?"让原动作顺着这一笔继续":"悬笔 · 只按住眼前这一次动作"):"写下这一句",
                ()->action.accept(comma?"停":"提交"));
        c.glow(point+6,y+3,10,held?JADE:GOLDLIGHT,(hot?.56f:.17f)*a);
        c.text(comma?"，":"。",point,y-6,held?JADE:GOLDLIGHT,a,1.36f);
        int by=y+18;
        onEffect=false;
        var labels=new ArrayList<String>();
        var keys=new ArrayList<String>();
        if (!clock.isBlank()) { labels.add("· "+clock);keys.add("最新"); }
        if (following) { labels.add("经历");keys.add("此地"); }
        if (!earlier.isBlank()) { labels.add("因为");keys.add("关联="+earlier); }
        if (!effects.isEmpty()) {
            if (effect>=effects.size()) effect=0;
            labels.add("后来"+(effects.size()>1?" "+(effect+1)+"/"+effects.size():""));
            keys.add("关联="+effects.get(effect));
        }
        if (!trade.isEmpty()) { labels.add("生前买卖");keys.add("关联="+trade); }
        if (pausable) { labels.add(held?"续行":"悬笔");keys.add("停"); }
        if (focus.entity() instanceof Projectile || focus.entity()!=null && InkMoment.quarry(focus.entity())!=null || focus.trace()!=null && ("DAMAGE".equals(focus.trace().entry().categoryName())
                || "TARGET".equals(focus.trace().entry().categoryName()) || "EXPLOSION".equals(focus.trace().entry().categoryName()))) {
            labels.add("取景"); keys.add("取景");
        }
        if (pin) { labels.add(kept?"已留底":"留底");keys.add(kept?"松开留底":"留底"); }
        if (revision>0) { labels.add("第"+revision+"稿");keys.add("回看"); }
        if (!filter.isBlank()) { labels.add("全部");keys.add("全部"); }
        int length=labels.stream().mapToInt(c.font::width).sum()+labels.size()*12;
        int cursor=Math.max(3,(w-length)/2);
        for (int n=0;n<labels.size();n++) {
            String label=labels.get(n),key=keys.get(n);
            int width=Math.min(c.font.width(label)+12,(w-8)/labels.size());
            if (key.equals("最新")) { markerX=cursor+width/2;markerY=by; }
            String help=switch(key) {
                case "最新" -> following?"在墨点上滚动，只翻此人的经历   ·   点这里回到最新":"在墨点上滚动，翻阅同处往事   ·   点这里回到最新";
                case "此地" -> "只在翻这位的经历   ·   点这里改为翻阅事发地";
                case "取景" -> "重新瞄准远处的目标，左键取回，右键返回";
                case "停" -> held?"让它恢复原来的进度":"暂停这一笔，周围照常活动";
                case "回看" -> "上一稿  "+before+"    落笔  "+after;
                case "留底" -> "保留这一页及现有证据，收笔后仍可找到";
                case "松开留底" -> "松开这一页，恢复按世界设置保存";
                default -> label.startsWith("后来")?"查看后果   "+names.get(effect)+(effects.size()>1?"    滚轮换一个结果":""):label;
            };
            boolean hover=ink.word(c,label,cursor,by,width,held && key.equals("停") || kept && key.equals("松开留底"),help,()->action.accept(key));
            if (label.startsWith("后来")) onEffect=hover;
            cursor+=width;
        }
    }
    boolean onEffect;
    boolean scroll(int mx,int my,double delta,Consumer<String> turn) {
        if (overTime(mx,my)) { turn.accept(delta>0?"之前":"之后");return true; }
        if (onEffect && effects.size()>1) { effect=Math.floorMod(effect+(delta>0?-1:1),effects.size()); return true; }
        return false;
    }

    void marks(ThreadCanvas c,InkPage ink,int width,int height,SceneFocus page,boolean aim) {
        var a=ink.presence();
        var p=page.at();
        var root=p==null?null:ThreadMesh.project(p,width,height);
        if (launch!=null && root!=null) {
            var tail=ThreadMesh.project(Vec3.atCenterOf(launch),width,height);
            if (tail!=null) trace(c,tail.x,tail.y,root.x,root.y,-14,1,JADE,.34f*a);
        }
        int n=0;
        for (var pos:sites) {
            var point=ThreadMesh.project(Vec3.atCenterOf(pos),width,height);
            if (point==null || point.x<0 || point.x>width || point.y<0 || point.y>height) continue;
            float size=clamp(height/(point.z*2.3f),2,12);
            float wind=AnomalyHud.reduced()?1:.81f+.17f*sin(c.time*2f+n++);
            c.glint(point.x,point.y,2.2f,JADE,wind*a);
            brush(c,point.x-size,point.y+size,point.x+size,point.y+size,.75f,JADE,wind*a*.7f);
            if (sites.size()==2 && root!=null) trace(c,root.x,root.y,point.x,point.y,-12,1,GOLDLIGHT,.65f*a);
        }
        if (aim) for (var pos:bells) {
            var point=ThreadMesh.project(InkBells.aimPoint(pos),width,height);
            if (point==null) continue;
            c.glint(point.x,point.y,3.4f,GOLDLIGHT,a);
            c.center("钟",point.x,point.y-11,GOLDLIGHT,a);
        }
    }
}
