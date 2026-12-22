package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.WorldCodexActionPacket.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.client.gui.AuthorBrushClientCache.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_ENTITY;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_BLOCK;

/** The brush reads and edits the same records as the full editor. The spread has no rule engine of its own. */
final class AuthorFolio {
    static final int LOG=0, LAW=1, STORY=2, CODEX=3, STUDY=4, SUBJECT=5, BLOCK=6, SAVES=7, TOOLS=8;
    private static final String[] SECTIONS={"实录","法则","手稿","法典"};
    private static final String[] FILTERS={"全部","生物","死亡","地形","其他"};
    final InkPage page=new InkPage();
    private final AuthorManuscriptScreen owner;
    int section;
    private int scroll,filter,entry=-1,law,chapter,copyOffset,selection;
    private int subject=-1;
    private BlockPos block;
    private List<RealityLogEntry.ClientView> source;
    private List<RealityLogEntry.ClientView> entries=List.of();
    private InkLayout.Strike line;
    private InkLayout.Strike dragging;
    private float startX,startY,penX,penY;
    private String strokeLabel;
    private final java.util.Map<Integer,String> originals=new java.util.HashMap<>();
    private int confirmed=-1;
    private long rewritten;
    private String chapterSource="",feedback="";
    private long received;
    private boolean writingChapter, clips, deleting;
    private int previous, snippetOffset, clipOffset;
    private List<String> chapterLines=List.of();
    private int waiting=-1;
    private long deadline;
    private String fieldValue="";
    private EditBox field;
    private int fieldKind;
    private String role="",blockMode="";
    private final String[] profile={"","","",""};
    private String blockWords="";
    private boolean hasProfile;
    private String studied="",manuscript="";
    private List<String> samples=List.of();
    private List<StoryScriptCompiler.StoryBeat> beats=List.of();
    private long typed;
    private int templateOffset;
    private boolean causal,more,choosing;
    private int preset,activeOffset;
    private long causeTime;

    AuthorFolio(AuthorManuscriptScreen owner) { this.owner=owner; }

    void focus(int focus) {
        if (focus==0 && getInspectedEntityId()>0) {
            subject=getInspectedEntityId();
            block=null;
            hasProfile=false;
        } else if (focus==1 && getInspectedEntityId()>0) {
            subject=getInspectedEntityId();
            block=null;
            hasProfile=false;
            section=SUBJECT;
        } else if (focus==2 && getInspectedBlockY()!=Integer.MIN_VALUE && !getInspectedBlockName().isBlank()) {
            block=new BlockPos(getInspectedBlockX(),getInspectedBlockY(),getInspectedBlockZ());
            subject=-1;
            blockMode="";
            blockWords="";
            section=BLOCK;
        } else if (focus==1 || focus==2) {
            section=CODEX;
            chapter=focus;
        }
    }

    void receive(String result) { feedback=result; received=clock(); }

    void selectRecord(int id) { if (id>0) entry=id; }

    void open(int next) {
        if (next!=section) page.turn(next<section);
        choosing=more=deleting=false;
        section=next;
        owner.bindFolio();
    }

    int currentChapter() { return switch(section) {
        case SUBJECT,STUDY -> 1;
        case BLOCK -> 2;
        default -> chapter;
    }; }

    void editChapter(int part) {
        chapter=part;
        writingChapter=true;
        open(CODEX);
    }

    void tools() {
        if (section==TOOLS) {
            open(previous);
            return;
        }
        previous=section;
        chapter=currentChapter();
        snippetOffset=clipOffset=0;
        clips=false;
        open(TOOLS);
    }

    void bind(int width,int height) {
        page.fit(width,height,section==SUBJECT || section==BLOCK);
        dragging=line=null;
        field=null;
        var b=page.book;
        if (section==CODEX && writingChapter) {
            owner.chapterEditor(b.x(1),b.body(),b.width(),b.footer()-b.body()-20);
            owner.searchLine(b.x(0)+2,b.body()+2,b.width()-4);
        } else if (section==STORY && !choosing) {
            owner.inkEditor(b.draftX(),b.body(),b.draftWidth(),b.draftHeight());
        } else if (section==SUBJECT) {
            if (!hasProfile) {
                var p=getInspectedProfile();
                java.util.Arrays.fill(profile,"");
                role=p==null?"DEFAULT":p.role();
                if (p!=null) {
                    profile[0]=p.customTitle();
                    profile[1]=p.customDrops();
                    profile[2]=p.projectileOverride();
                    profile[3]=p.deathOutcome();
                }
                hasProfile=true;
                fieldKind=0;
            }
            field=owner.inkField(b.x(1)+3,b.footer()-32,b.width()-6,profile[fieldKind],
                    fieldKind==1?128:96,value->profile[fieldKind]=value);
        } else if (section==BLOCK) {
            if (blockMode.isEmpty()) {
                blockMode="INDESTRUCTIBLE";
                for (var mark:getBlockAnnotations()) if (at(mark.x(),mark.y(),mark.z())) blockMode=mark.mode();
            }
            field=owner.inkField(b.x(1)+3,b.footer()-32,b.width()-6,blockWords,512,value->blockWords=value);
        } else if (section==SAVES) {
            field=owner.inkField(b.x(1)+3,b.body()+25,b.width()-6,fieldValue,48,value->fieldValue=value);
        }
    }

    private boolean at(int x,int y,int z) { return block!=null && block.getX()==x && block.getY()==y && block.getZ()==z; }

    boolean dismiss() {
        if (section==TOOLS) { tools(); return true; }
        if (section==CODEX && writingChapter) {
            writingChapter=false;
            owner.bindFolio();
            return true;
        }
        if (more) {
            more=false;
            return true;
        }
        if (choosing) {
            choose(false);
            return true;
        }
        if (section==LAW && causal) {
            causal=false;
            page.turn(true);
            return true;
        }
        return false;
    }

    private void choose(boolean value) {
        page.turn(!value);
        choosing=value;
        owner.bindFolio();
    }

    private static final String[] MAIN={"实录","法则","手稿","更多"};
    private static final String[] EXTRA={"返回","法典","摹本","书签","卷末","批注"};

    private void navigation(ThreadCanvas c) {
        var b=page.book;
        int mid=b.mid(),y=b.navY();
        // A single line of chapter titles. The extended tools replace the line while open.
        String[] labels=more?EXTRA:MAIN;
        int n=labels.length-(more && subject<=0 && block==null?1:0);
        int step=b.nav(1,n)-b.nav(0,n);
        veil(c,mid,y+3,b.half()+22,37,INK,.88f*page.presence());
        for (int i=0;i<n;i++) {
            int k=i,x=b.nav(i,n);
            boolean selected=!more && i==section;
            boolean hot=page.hit(x-step/2,y-11,step,22,more && k==4?"Tab  卷末工具":"",()->{
                if (!more) {
                    if(k==3) more=true;
                    else if (k==section) dismiss();
                    else open(k);
                } else switch(k) {
                    case 0 -> more=false;
                    case 1 -> open(CODEX);
                    case 2 -> open(STUDY);
                    case 3 -> open(SAVES);
                    case 4 -> tools();
                    case 5 -> open(subject>0?SUBJECT:BLOCK);
                }
            });
            page.letters(c,labels[i],x,y,selected?15:12,selected?GOLDLIGHT:hot?JADE:PALE,
                    hot || selected?1:.85f,11+i,true);
            if (selected) brush(c,x-12,y+10,x+14,y+9,1.3f,GOLDLIGHT,.84f);
        }
        int end=mid+b.half();
        page.word(c,"收笔",end-17,y,29,false,"Esc  收笔",owner::onClose);
        if (getCooldownSeconds()>0 || getTension()>0) {
            String value=getCooldownSeconds()>0?getCooldownSeconds()+"s":Integer.toString(getTension());
            int x=mid-b.half()-8;
            c.text(value,x,y-4,getTension()>=75?0xFFD0AD:FAINT,1);
            if (page.over(x-6,y-9,30,19)) page.hint=getCooldownSeconds()>0?"停笔 "+value:"张力 "+value+" / 100";
        }
    }

    private void index(ThreadCanvas c,int row,String text,boolean selected,String hint,Runnable action) {
        var b=page.book;
        int x=b.x(0)+5,w=b.indexWidth(),y=b.indexY(row);
        boolean hot=page.hit(x-6,y-10,w+8,20,hint,action);
        if (selected || hot) {
            c.glow(x,y,8,hot?GOLDLIGHT:JADE,.33f);
            dot(c,x,y,1.45f,hot?GOLDLIGHT:JADE,1);
        }
        c.text(c.fit(text,w-10),x+8,y-4,hot?GOLDLIGHT:selected?JADE:WORD,selected || hot?1:.88f);
    }

    private void pages(ThreadCanvas c,int x,int y,int w,int first,int count,int total,
                       java.util.function.IntConsumer change) {
        if (total<=count) return;
        if (first>0) page.word(c,"<",x,y,18,false,"上一页",()->change.accept(Math.max(0,first-count)));
        if (first+count<total) page.word(c,">",x+w-18,y,18,false,"下一页",()->change.accept(first+count));
        c.center((first/count+1)+"/"+((total+count-1)/count),x+w*.5f,y,FAINT,.85f);
    }

    private void quiet(ThreadCanvas c) {
        var b=page.book;
        float vis=page.presence(),cy=(b.body()+b.footer())/2f;
        veil(c,b.mid(),cy,b.half()*1.5f,b.height()*.84f,INK,.38f*vis);
        if(section!=STORY) {
            veil(c,b.x(0)+b.indexWidth()*.5f,cy,b.indexWidth()+22,b.height()*.63f,INK,.75f*vis);
            veil(c,b.columnX()+b.columnWidth()*.5f,cy,b.columnWidth()*.88f,b.height()*.63f,INK,.78f*vis);
        }
    }

    void draw(GuiGraphics g,int w,int h,int mx,int my) {
        if (section==SUBJECT || section==BLOCK) {
            var anchor=ThreadSight.project(section==SUBJECT?MODE_ENTITY:MODE_BLOCK,subject,block,w,h);
            page.target(anchor.x(),anchor.y(),anchor.radius()*1.3f,anchor.span()*1.72f);
        }
        var c=page.begin(g,w,h,mx,my);
        page.leaves(c,section<=STORY,section==LAW || section==LOG && entries.size()>1);
        if(section<=STORY) {
            quiet(c);
            navigation(c);
        } else {
            for (int i=0;i<SECTIONS.length;i++) {
                int part=i;
                page.ribbon(c,i,false,SECTIONS[i],section==i,"查看"+SECTIONS[i],()->open(part));
            }
            page.ribbon(c,0,true,"摹本",section==STUDY,"查看最近收录的招式与状态",()->open(STUDY));
            page.ribbon(c,1,true,"书签",section==SAVES,"保存或恢复附近的场景",()->open(SAVES));
            page.ribbon(c,2,true,section==TOOLS?"返回":"卷末",section==TOOLS,"Tab  词条、校勘和导入导出",this::tools);
            if (subject>0 || block!=null) {
                int part=subject>0?SUBJECT:BLOCK;
                page.ribbon(c,3,true,"批注",section==part,"回到准心目标",()->open(part));
            }
        }
        String instructions=switch(section) {
            case LAW -> laws(c);
            case STORY -> script(c);
            case CODEX -> chapters(c);
            case TOOLS -> toolsPage(c);
            case SUBJECT -> character(c,w,h);
            case BLOCK -> place(c,w,h);
            case STUDY -> study(c);
            case SAVES -> saves(c);
            default -> history(c);
        };
        if(section<=STORY) {
            page.finish(g,c,instructions);
            return;
        }
        var b=page.book;
        String tension=getCooldownSeconds()>0?"停笔 "+getCooldownSeconds()+"s":"张力 "+getTension();
        int y=b.top()-11;
        c.text(tension,b.mid()-b.half()+4,y-4,getTension()>=75?0xFFD0AD:PALE,1);
        float dx=b.mid()-b.half()+c.font.width(tension)+11;
        c.line(dx,y+1,dx+34,y+1,1,PALE,.58f);
        brush(c,dx,y+1,dx+34*unit(getTension()/100f),y+1,2.2f,GOLDLIGHT,.96f);
        int end=b.mid()+b.half();
        if (page.hit(end-57,y-8,58,16,"Esc  收笔",owner::onClose))
            c.fade(end-51,y+6,end,y+6,1.2f,GOLDLIGHT,1,.1f);
        c.text("收笔  Esc",end-49,y-4,PALE,1);
        page.finish(g,c,instructions);
    }

    void finish(GuiGraphics g,int w) { page.nib(g,w,dragging!=null); }

    boolean press(double x,double y,int button) {
        if(page.closing()) return true;
        if (button!=0) return false;
        if (line!=null && line.contains(x,y) && waiting!=entry) {
            dragging=line;
            startX=penX=(float)x;
            startY=penY=(float)y;
            return true;
        }
        return page.press(x,y);
    }

    boolean drag(double x,double y) {
        if (page.holding()) return true;
        if (dragging==null) return false;
        penX=(float)x; penY=(float)y;
        return true;
    }

    boolean release(double x,double y,int button) {
        if (button==0 && page.release(x,y)) return true;
        if (button!=0 || dragging==null) return false;
        var original=dragging;
        dragging=null;
        if (original.equals(line) && original.done(entry,startX,startY,x,y)) strike(entry);
        return true;
    }

    boolean wheel(double x,double y,double delta) {
        int step=delta>0?-1:1;
        if (page.closing() || page.holding()) return true;
        if (dragging!=null || delta==0) return false;
        if (section==LOG) selectEntry(find()+step);
        else if (section==LAW && causal) {
            if (x<page.book.columnX()) {
                preset=Math.floorMod(preset+step,AuthorManuscriptScreen.LAW_PRESETS.size());
                causeTime=clock();
            } else activeOffset=Math.max(0,activeOffset+step);
        }
        else if (section==LAW) law=Math.floorMod(law+step,Rule.VALUES.size());
        else if (section==STORY && choosing) templateOffset=Math.max(0,templateOffset+4*step);
        else if (section==STUDY) copyOffset=Math.max(0,copyOffset+step);
        else if (section==SAVES) selection=Math.max(0,selection+step);
        else if (section==TOOLS) {
            if (x<page.book.mid()) snippetOffset=Math.max(0,snippetOffset+step);
            else if (clips) clipOffset=Math.max(0,clipOffset+step);
        }
        else if (section==CODEX && (x<page.book.mid() || !writingChapter))
            selectPart(Math.floorMod(chapter+step,WorldCodexEngine.CHAPTER_COUNT));
        else return false;
        return true;
    }

    private void refreshEntries() {
        var list=getLogEntries();
        if (list==source) return;
        source=list;
        entries=owner.folioLogs(filter);
        int idx=find();
        if (idx<0 && !entries.isEmpty()) {
            idx=0;
            for (int i=0;i<entries.size();i++) if (strikeText(entries.get(i))!=null) { idx=i; break; }
            entry=entries.get(idx).id();
        }
        if (idx>=0) scroll=idx/logCount()*logCount();
    }

    private int find() {
        for(int i=0;i<entries.size();i++) if (entries.get(i).id()==entry) return i;
        return -1;
    }
    private int logCount() { return 4; }

    private void selectEntry(int index) {
        if (entries.isEmpty()) return;
        int i=Math.max(0,Math.min(entries.size()-1,index));
        entry=entries.get(i).id();
        scroll=i/logCount()*logCount();
        dragging=line=null;
    }

    private static String strikeText(RealityLogEntry.ClientView e) {
        if (e.locked() || e.redacted()) return null;
        return switch(e.categoryName()) {
            case "DEATH" -> "改写为存活";
            case "EXPLOSION","TERRAIN" -> "复原地形";
            case "DAMAGE" -> "撤销伤害";
            case "SPAWN","ENTITY" -> "抹去实体";
            case "ITEM","TARGET" -> "抹去此事";
            case "ANOMALY" -> e.text().startsWith("[DAYUN_2D_FLATTEN]")?"恢复三维":
                    e.text().startsWith("[DAYUN_") || e.text().startsWith("[IMPOSTOR_")?null:"撤销异化";
            default -> null;
        };
    }

    private void strike(int id) {
        if (waiting==id || id!=entry || section!=LOG) return;
        int index=find();
        if (index<0 || strikeText(entries.get(index))==null) return;
        originals.put(id,narrative(entries.get(index)));
        waiting=id;
        deadline=clock()+3200;
        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REDACT_LOG,id,"",""));
    }

    private void edit(RealityLogEntry.ClientView e,String edit) {
        ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.EDIT_LOG,e.id(),edit,""));
    }

    private String narrative(RealityLogEntry.ClientView e) {
        return TraceStory.tell(e);
    }

    private static String caption(RealityLogEntry.ClientView e) {
        if (e.redacted()) return "已修订  "+e.timestamp();
        String subject=switch(e.categoryName()) {
            case "DEATH","DAMAGE","EXPLOSION" -> TraceStory.localized(e.object());
            case "SPAWN" -> TraceStory.name("entity",e.subject());
            case "ITEM" -> TraceStory.name("item",e.object());
            default -> TraceStory.localized(e.subject());
        };
        String kind=switch (e.categoryName()) {
            case "TARGET" -> "追逐";
            case "ITEM" -> "craft".equals(e.detail())?"合成":"拾取";
            case "SPAWN" -> "现身";
            case "ENTITY" -> "收录";
            case "TERRAIN" -> "break".equals(e.detail())?"挖掘":"筑造";
            default -> AuthorManuscriptScreen.categoryLabelZh(e.categoryName());
        };
        return kind+"  "+(subject.isBlank()?e.timestamp():subject);
    }

    private String history(ThreadCanvas c) {
        refreshEntries();
        if (page.now>deadline) waiting=-1;
        line=null;
        var b=page.book;
        int l=b.x(0),top=b.body(),bottom=b.footer();
        for(int i=0;i<FILTERS.length;i++) {
            int k=i;
            page.word(c,FILTERS[i],b.filterX(i)-18,top-5,36,filter==i,"",()->{
                filter=k;source=null;scroll=0;entry=-1;dragging=line=null;
            });
        }
        if(entries.isEmpty()) {
            c.center(filter==0?"墨迹未落，世间尚无实录。":"这一页尚无墨迹。",b.mid(),(top+bottom)*.5f,PALE,1);
            return "";
        }
        int count=logCount();
        boolean single=entries.size()==1;
        if(!single) {
            for(int i=scroll;i<entries.size() && i<scroll+count;i++) {
                var item=entries.get(i);
                int index=i;
                index(c,i-scroll,caption(item),entry==item.id(),item.timestamp(),()->selectEntry(index));
            }
            pages(c,l,bottom,b.indexWidth(),scroll,count,entries.size(),this::selectEntry);
        }
        int idx=find();
        if (idx<0) return "";
        var e=entries.get(idx);
        String name=e.redacted()?originals.get(e.id()):null;
        if (name==null) name=narrative(e);
        int w=single?Math.min(b.draftWidth(),Math.max(136,c.font.width(name)+12)):b.columnWidth();
        int r=single?b.mid()-w/2:b.columnX();
        int stamp=top+23;
        if(single) {
            veil(c,b.mid(),(top+bottom)*.5f,b.half(),(bottom-top)*.74f,INK,.72f*page.presence());
            c.center(e.timestamp(),b.mid(),stamp,FAINT,.95f);
        } else c.text(e.timestamp(),r,stamp-4,FAINT,.95f);
        boolean entity="ENTITY".equals(e.categoryName());
        int start=stamp+15,end=bottom-(entity?49:35);
        int textWidth=Math.min(w,Math.max(39,c.font.width(name)));
        if(single && !entity && !"SPAWN".equals(e.categoryName())) { w=textWidth; r=b.mid()-textWidth/2; }
        int last=page.wrap(c,name,r,start,w,Math.max(1,(end-start)/12),WORD);
        strokeLabel=strikeText(e);
        if (waiting==e.id() && e.redacted()) {
            waiting=-1;
            rewritten=page.now;
            confirmed=e.id();
        }
        if (e.redacted() || e.locked() || strokeLabel==null) {
            if(e.redacted()) {
                float t=confirmed==e.id()?ease((page.now-rewritten)/390f):1;
                if (originals.containsKey(e.id()) || !"survived".equals(e.text())) {
                    brush(c,r,start+5,r+textWidth-1,start+2,1.87f,RED,.94f);
                    if (last+23<bottom-18) {
                        String change=switch(e.categoryName()) {
                            case "DEATH" -> "存活";
                            case "DAMAGE" -> "未曾受伤";
                            case "EXPLOSION" -> e.text().contains("被填成了")?e.text():"地貌如初";
                            default -> "此事已从实录中抹去";
                        };
                        c.text(c.fit(change,w-9),r+9,last+10,JADE,t);
                        brush(c,r+9,last+22,r+9+Math.min(w-10,c.font.width(change))*t,last+21,1.1f,JADE,.81f);
                    }
                }
                ring(c,r+9,bottom-15,8+17*t,1,.88f,RED,1-t);
                seal(c,r+9,bottom-15,"改",RED,t);
            }
            c.text(e.redacted()?"已修订":e.locked()?"此条已封缄":"已载入史册",r+(e.redacted()?23:1),bottom-18,FAINT,1);
            if (!e.redacted() && !e.locked() && !"ANOMALY".equals(e.categoryName()))
                page.word(c,"改写原句",r,bottom,w,true,"在原处落笔",()->TraceEditor.open(SceneFocus.log(e)));
        } else {
            line=new InkLayout.Strike(e.id(),r-2,start-5,textWidth+4,Math.max(17,last-start+4));
            if (dragging!=null && !line.equals(dragging)) dragging=null;
            if (dragging!=null) {
                brush(c,startX,startY,clamp(penX,r-5,r+w+5),clamp(penY,start-5,end+3),2.7f,RED,.92f);
            } else if (line.contains(page.mx,page.my)) {
                page.pen();
                page.hint="按住左键划过这句话，松开"+strokeLabel;
                c.fade(r,start+13,r+textWidth,start+13,1.3f,RED,.91f,.24f);
            }
            if ("ENTITY".equals(e.categoryName())) {
                int u=w/2;
                page.word(c,"友军",r,bottom-38,u,false,"改为友军",()->edit(e,"faction=ALLY"));
                boolean frozen=e.text().endsWith("frozen=true");
                page.word(c,frozen?"解冻":"定身",r+u,bottom-38,u,false,"修改定身状态",()->edit(e,"frozen="+!frozen));
                page.word(c,"满血",r,bottom-21,u,false,"恢复生命",()->edit(e,"hp=FULL"));
                page.word(c,"一滴血",r+u,bottom-21,u,false,"改为一滴血",()->edit(e,"hp=1.0"));
            } else if ("SPAWN".equals(e.categoryName())) {
                page.word(c,"改作绵羊",r,bottom-23,w,false,"将这一批改为绵羊",()->edit(e,"minecraft:sheep x1"));
            }
            int center=single?b.mid():r+w/2;
            int choice=Math.min(78,(single?b.draftWidth():w)/2);
            page.word(c,"改写原句",center-choice,bottom,choice,true,"逐词改写这段经过",()->TraceEditor.open(SceneFocus.log(e)));
            page.word(c,waiting==entry?"落笔中":strokeLabel,center,bottom,choice,false,
                    "也可以按住左键划掉原句",()->strike(e.id()));
        }
        return "";
    }

    /** Exact server keys. The hovering index only changes the miniature. */
    private record Rule(String name,String key,boolean game,String fallback,String[] words,String[] values) {
        static final List<Rule> VALUES=List.of(
                new Rule("重力","global_gravity_scale",false,"1.0",new String[]{"低重力","如常","高重力"},new String[]{"0.25","1.0","2.2"}),
                new Rule("昼夜","lock_time",false,"NONE",new String[]{"流转","长昼","永夜"},new String[]{"NONE","DAY","NIGHT"}),
                new Rule("天气","lock_weather",false,"NONE",new String[]{"自然","晴空","雷暴"},new String[]{"NONE","CLEAR","THUNDER"}),
                new Rule("伤害","global_damage_scale",false,"1.0",new String[]{"无伤","减半","如常","双倍"},new String[]{"0.0","0.5","1.0","2.0"}),
                new Rule("生物意志","mod_ai_aggression",false,"NORMAL",new String[]{"如常","和平","混战"},new String[]{"NORMAL","PEACEFUL","CHAOS"}),
                toggle("保留物品","keepInventory",true,false),toggle("摔落伤害","fallDamage",true,true),
                toggle("火焰蔓延","doFireTick",true,true),toggle("生物生成","doMobSpawning",true,true),
                toggle("模组破坏","mod_terrain_grief",false,true),toggle("感染扩散","mod_infection_spread",false,true));
        static Rule toggle(String title,String key,boolean game,boolean normal) {
            return new Rule(title,key,game,String.valueOf(normal),new String[]{"禁止","允许"},new String[]{"false","true"});
        }
        String current() {
            if (game) {
                for (var gamerule:getGameRules()) if (gamerule.name().equalsIgnoreCase(key)) return gamerule.value();
                return fallback;
            }
            return getWorldLaws().getOrDefault(key,fallback);
        }
        int selected(String value) {
            for (int i=0;i<values.length;i++) {
                if (values[i].equalsIgnoreCase(value)) return i;
                if ((key.equals("global_damage_scale") || key.equals("global_gravity_scale")) && numeric(values[i])==numeric(value))
                    return i;
            }
            return -1;
        }
        static double numeric(String raw) {
            try { return Double.parseDouble(raw); } catch (NumberFormatException ex) { return Double.NaN; }
        }
        String label() {
            String value=current();
            int i=selected(value);
            return i<0?value:words[i];
        }
        void apply(int i) {
            ModNetwork.sendToServer(new AuthorBrushActionPacket(game?AuthorBrushActionPacket.Action.EDIT_GAME_RULE:
                    AuthorBrushActionPacket.Action.EDIT_WORLD_LAW,0,key,values[i]));
        }
    }

    private String laws(ThreadCanvas c) {
        var b=page.book;
        int left=b.x(0),r=b.columnX(),t=b.body(),w=b.columnWidth(),foot=b.footer();
        if(causal) return causes(c);
        mode(c,false);
        page.word(c,"自由改写",r,foot,w,true,"任意时刻、天气、倍率、服务器规则",()->TraceEditor.open(SceneFocus.world()));
        int count=4,begin=law/count*count;
        for (int i=begin;i<Math.min(Rule.VALUES.size(),begin+count);i++) {
            Rule rule=Rule.VALUES.get(i);
            int row=i;
            index(c,i-begin,rule.name,i==law,"",()->law=row);
        }
        pages(c,left,foot,b.indexWidth(),begin,count,Rule.VALUES.size(),i->law=i);
        Rule current=Rule.VALUES.get(law);
        int actual=current.selected(current.current()),selected=-1;
        int n=current.words.length;
        for (int i=0;i<n;i++) {
            int space=Math.min(62,w/n),a=r+(w-n*space)/2+i*space,d=a+space,k=i;
            if (page.word(c,current.words[i],a,foot-18,d-a,actual==i,
                    "点击改写全服的"+current.name,()->current.apply(k))) selected=i;
        }
        String gravity=Rule.VALUES.get(0).current();
        String time=Rule.VALUES.get(1).current(),weather=Rule.VALUES.get(2).current();
        if (selected>=0) {
            if (law==0) gravity=current.values[selected];
            if (law==1) time=current.values[selected];
            if (law==2) weather=current.values[selected];
        }
        float scale=(float)Rule.numeric(gravity);
        if(!Float.isFinite(scale)) scale=1;
        var world=Minecraft.getInstance().level;
        boolean night="NIGHT".equals(time) || ("NONE".equals(time) && world!=null && world.getDayTime()%24000>13000
                && world.getDayTime()%24000<23000);
        boolean rain="THUNDER".equals(weather) || ("NONE".equals(weather) && world!=null && world.isRaining());
        int height=b.height()+2*b.top()+10;
        sky(c,b.mid()*2,height,clamp(scale,.1f,4),night,rain,page.presence());
        String glyph=selected<0?current.label():current.words[selected];
        float x=r+w*.5f,y=(t+foot-11)*.5f;
        veil(c,x,y,w*.63f,45,INK,.53f*page.presence());
        page.letters(c,glyph,x,y,Math.min(26,w*.68f/Math.max(1,glyph.length())),
                selected<0?PALE:GOLDLIGHT,1,3,true);
        if (selected>=0 && selected!=actual) c.center("预演",x,y+25,JADE,.9f);
        return "";
    }

    private void mode(ThreadCanvas c,boolean cause) {
        var b=page.book;
        int x=b.x(0),y=b.body()-5;
        page.word(c,"天地",x,y,34,!cause,"调整世界法则",()->{
            if(causal) { causal=false; page.turn(true); }
        });
        page.word(c,"因果",x+38,y,34,cause,"改写事件、掉落与配方",()->{
            if(!causal) {
                causal=true;
                causeTime=clock();
                page.turn(false);
            }
        });
    }

    private String causes(ThreadCanvas c) {
        var b=page.book;
        int l=b.x(0),r=b.columnX(),w=b.columnWidth(),y=b.body(),foot=b.footer();
        mode(c,true);
        var presets=AuthorManuscriptScreen.LAW_PRESETS;
        int count=4,first=preset/count*count;
        for(int i=first;i<Math.min(first+count,presets.size());i++) {
            var lp=presets.get(i);
            int row=i;
            String label=lp.label();
            int arrow=label.indexOf(" → ");
            if(arrow>0) {
                String consequence=label.substring(arrow+3);
                label=consequence.length()<=9?consequence:label.substring(0,arrow);
            }
            index(c,i-first,label,i==preset,lp.hint(),()->{
                preset=row;
                causeTime=clock();
            });
        }
        pages(c,l,foot,b.indexWidth(),first,count,presets.size(),i->{preset=i;causeTime=clock();});
        var lp=presets.get(preset);
        var active=AuthorManuscriptScreen.activeEntries();
        float t=ease((page.now-causeTime)/540f);
        seal(c,r+9,y+8,"因",JADE,1);
        float start=r+20,finish=r+w-20,tip=mix(start,finish,t);
        brush(c,start,y+7,tip,y+8,1.75f,RED,.87f);
        dot(c,tip,y+8,1.75f,RED,1);
        seal(c,r+w-9,y+8,"果",RED,smooth(.1f+t));
        page.wrap(c,lp.label(),r,y+22,w,2,WORD);
        if(page.over(r,y,w,45)) page.hint=lp.hint();
        page.word(c,lp.isCausality()?"写入因果":"先校对手稿",r,y+54,w,true,lp.hint(),()->owner.enact(lp));
        int top=y+74,visible=Math.max(1,Math.min(2,(foot-top-8)/20));
        if (!active.isEmpty()) c.fade(r,top-4,r+w,top-4,.8f,GOLD,.9f,.15f);
        activeOffset=Math.min(activeOffset,Math.max(0,active.size()-visible));
        for(int i=0;i<visible && i+activeOffset<active.size();i++) {
            var item=active.get(i+activeOffset);
            int cy=top+8+i*17;
            String hint=item.title()+"  "+item.sub();
            int before=w-30;
            if (item.toggleAct()!=null) {
                before-=26;
                page.word(c,item.isEnabled()?"停用":"启用",r+before,cy,26,false,hint,item.toggleAct());
            }
            page.word(c,"抹去",r+w-29,cy,29,false,"抹去  "+item.title(),item.delAct());
            c.text(c.fit(item.title(),before-2),r,cy-4,item.isEnabled()?JADE:FAINT,1);
            if(page.over(r,cy-8,before,16)) page.hint=hint;
        }
        if(active.size()>visible) {
            page.word(c,"上页",r,foot,34,false,"上一页",()->activeOffset=Math.max(0,activeOffset-visible));
            page.word(c,"下页",r+w-34,foot,34,false,"下一页",()->activeOffset+=visible);
        }
        return "";
    }

    private String script(ThreadCanvas c) {
        var b=page.book;
        int left=b.draftX(),mid=b.mid(),w=b.draftWidth(),foot=b.footer(),y=b.body();
        String draft=owner.draft();
        if(choosing) {
            var templates=AuthorManuscriptScreen.sentences;
            int count=4;
            templateOffset=Math.min(templateOffset,Math.max(0,templates.size()-1));
            int first=templateOffset/count*count;
            for(int i=first;i<first+count && i<templates.size();i++) {
                var template=templates.get(i);
                int row=i-first;
                int cy=y+8+row*Math.min(29,(foot-y-33)/3);
                String sentence=template.script();
                boolean hot=page.word(c,template.title(),left,cy,w,draft.contains(sentence),sentence,()->{
                    owner.keepDraft(draft.isBlank()?sentence:draft+"\n"+sentence);
                    choose(false);
                });
                if(hot) c.glow(left+8,cy,5,JADE,.6f);
            }
            pages(c,mid-44,foot,88,first,count,templates.size(),i->templateOffset=i);
            page.word(c,"返回",left-5,foot,38,false,"Esc  继续写作",()->choose(false));
            return "";
        }
        if (!draft.equals(manuscript)) {
            manuscript=draft;
            typed=clock();
            beats=StoryScriptCompiler.compile(draft);
        }
        int baseline=y+b.draftHeight()+4;
        float center=y+b.draftHeight()*.5f;
        for(int i=-1;i<=1;i++) veil(c,mid+w*.32f*i,center,w*.48f,b.draftHeight()*1.04f,INK,.92f*page.presence());
        c.fade(left,baseline,left+w,baseline,.9f,PALE,.48f,.11f);
        if(!draft.isBlank()) {
            float progress=ease((page.now-typed)/335f);
            float inkTip=left+Math.min(w,c.font.width(draft))*progress;
            brush(c,left,baseline,inkTip,baseline-1,1.25f,JADE,.8f);
            if(progress<1) InkArt.tip(c,inkTip,baseline,progress,1-progress*.66f,1);
            if(!beats.isEmpty()) {
                var beat=beats.get(beats.size()-1);
                String value=beat.understood()?beat.previewSummary():"旁白";
                c.text(c.fit(value,w-65),left+2,baseline+9,beat.understood()?JADE:FAINT,.95f);
            }
        }
        page.word(c,"选句",mid-86,foot,65,false,"选一句接在稿末",()->choose(true));
        page.word(c,"校对落笔",mid+7,foot,82,true,"Ctrl + Enter  校对手稿",owner::castStory);
        return "";
    }

    private void selectPart(int next) {
        if (next==chapter) return;
        page.turn(next<chapter);
        chapter=next;
        owner.bindFolio();
    }

    private String toolsPage(ThreadCanvas c) {
        var b=page.book;
        int l=b.x(0),r=b.x(1),w=b.width(),y=b.body(),foot=b.footer();
        page.header(c,0,"词条","卷 "+(chapter+1));
        var snippets=WorldCodexEngine.getSnippetsForChapter(chapter);
        int count=Math.max(1,(foot-y-10)/17);
        snippetOffset=Math.min(snippetOffset,Math.max(0,snippets.size()-count));
        for (int i=0; i<count && i+snippetOffset<snippets.size(); i++) {
            var s=snippets.get(i+snippetOffset);
            page.row(c,s.label(),"",0,y+9+i*17,false,s.tooltip()+"  ·  "+s.line(),()->owner.appendLine(s.line()));
        }
        if (snippets.isEmpty()) page.wrap(c,"这一卷还没有例句。",l,y+7,w,3,FAINT);
        page.word(c,"查原文",l,foot,w/2,false,"本卷内查找  ·  Ctrl + F",()->{
            editChapter(chapter);
            owner.seek();
        });
        page.word(c,"修订",l+w/2,foot,w/2,true,"展开本卷原文",()->editChapter(chapter));
        page.header(c,1,clips?"副本":"校勘",clips?"卷外":"卷内");
        if (clips) {
            var list=getClipboardFiles();
            int n=Math.max(1,(foot-y-29)/17);
            clipOffset=Math.min(clipOffset,Math.max(0,list.size()-n));
            for (int i=0; i<n && i+clipOffset<list.size(); i++) {
                String file=list.get(i+clipOffset);
                page.row(c,file,"载入",1,y+9+i*17,false,"载入 "+file,()->owner.send(Action.IMPORT_CLIPBOARD,file,""));
            }
            if (list.isEmpty()) page.wrap(c,"还没有副本。可抄下副手物品或本世界的规则。",r,y+6,w,Math.max(1,n),FAINT);
            page.word(c,"抄副手",r,foot-20,w/2,false,"导出副手物品",()->owner.send(Action.EXPORT_CLIPBOARD,"OFFHAND_ITEM","offhand_export"));
            page.word(c,"抄规则",r+w/2,foot-20,w/2,false,"导出规则与经济",()->owner.send(Action.EXPORT_CLIPBOARD,"RULES_AND_ECONOMY","codex_bundle"));
        } else {
            int dy=Math.max(16,Math.min(29,(foot-y-9)/5));
            page.row(c,"重读法典","",1,y+8,false,"载入服务器原文，保留未提交的修改",()->owner.send(Action.REFRESH_CODEX,"",""));
            page.row(c,"照见目标","",1,y+8+dy,false,"重新读取准心下的生物或方块",()->owner.send(Action.REQUEST_INSPECT_AIMED,"",""));
            page.row(c,"撤回地形","",1,y+8+2*dy,false,"撤销上一次地形改写",()->owner.send(Action.UNDO_TERRAIN,"",""));
            page.row(c,"本地法典","",1,y+8+3*dy,false,"打开法典文本文件",owner::localCopy);
            page.row(c,"重读实录","",1,y+8+4*dy,false,"重读世界事件",()->
                    ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_TERMINAL,-1,"","")));
        }
        page.word(c,clips?"校勘":"副本与导出",r,foot,w,true,clips?"回到卷内工具":"切换到副本页",()->{
            clips=!clips;
            page.turn(!clips);
        });
        if (page.now-received<3200 && !feedback.isBlank()) page.hint=feedback;
        return "滚轮翻阅   ·   选词条加入本卷草稿   ·   Tab 返回";
    }

    private String chapters(ThreadCanvas c) {
        var b=page.book;
        int r=b.x(1),w=b.width(),y=b.body(),foot=b.footer();
        page.header(c,0,"宇宙法典","六卷");
        page.header(c,1,writingChapter?"修订":"目录",owner.isChapterDirty(chapter)?"待落笔":"原文");
        int first=writingChapter?y+35:y;
        int stride=Math.min(28,Math.max(13,(foot-first-5)/6));
        for(int i=0;i<WorldCodexEngine.CHAPTER_COUNT;i++) {
            int k=i;
            String title=WorldCodexEngine.CHAPTER_TITLES[i];
            String shortTitle=title.replace("第","").replace("章 · ","  ").replace(" GameRules ","规则");
            if (writingChapter && stride<16) {
                int col=i%2, row=i/2;
                page.word(c,shortTitle,b.x(0)+col*w/2,first+8+row*18,w/2,chapter==i,title,()->selectPart(k));
            } else page.row(c,shortTitle,owner.isChapterDirty(k)?"稿":"",0,first+8+i*stride,chapter==i,title,()->selectPart(k));
        }
        if (page.now-received<3200 && !feedback.isBlank()) page.hint=feedback;
        if (writingChapter) {
            int l=b.x(0);
            c.fade(l,y+14,l+w,y+14,.76f,JADE,.91f,.13f);
            page.word(c,"‹",l,y+25,18,false,"上一处",()->owner.stepSearchMatch(-1));
            page.word(c,owner.matchStatus(),l+19,y+25,w-38,false,"Ctrl + F  查找本卷",owner::seek);
            page.word(c,"›",l+w-18,y+25,18,false,"下一处",()->owner.stepSearchMatch(1));
            var check=owner.validation();
            String state=check.unknownLines()==0?"规则就绪  "+check.validRules():"存疑 "+check.unknownLines()+" 行";
            int ink=check.unknownLines()==0?JADE:RED;
            c.text(c.fit(state,w-34),b.x(0),foot-5,ink,1);
            if (owner.isChapterDirty(chapter))
                page.word(c,"还原",l+w-33,foot,33,false,"撤销本卷草稿，恢复服务器原文",owner::revert);
            if (page.over(b.x(0),foot-10,w,18) && !check.hints().isEmpty()) page.hint=check.hints().get(0);
            page.word(c,"收笔",r,foot,w/2,false,"保留草稿，回到目录",()->{
                writingChapter=false;
                owner.bindFolio();
            });
            page.word(c,"落笔",r+w/2,foot,w/2,true,"Ctrl + S  写入此卷",owner::applyCurrentChapter);
            return "Ctrl + F 查找   ·   Ctrl + S 落笔   ·   Tab 词条";
        }
        page.word(c,"撤回上一版",b.x(0),foot,w,false,"还原上一次法典改写",owner::undoEdition);
        int lineY=y;
        String str=owner.chapterText(chapter);
        if (!str.equals(chapterSource)) {
            chapterSource=str;
            chapterLines=str.lines().map(String::strip)
                    .filter(s->!s.isBlank() && !s.startsWith("===")).limit(24).toList();
        }
        for(String s:chapterLines) {
            if(lineY+11>foot-10) break;
            boolean comment=s.startsWith("#");
            String text=comment?s.substring(1).stripLeading():s;
            if(text.isEmpty() || text.startsWith("===")) continue;
            c.text(c.fit(text,w),r,lineY,comment?FAINT:WORD,1);
            if(page.over(r,lineY,w,12)) page.hint=text;
            lineY+=13;
        }
        if(lineY==y) page.wrap(c,"这一卷尚空。可在卷末重读法典。",r,y+8,w,4,FAINT);
        page.word(c,"修订本卷",r,foot,w,true,"在右页直接修改原文",()->{
            writingChapter=true;
            owner.bindFolio();
        });
        return "滚轮选卷   ·   Ctrl + F 查找   ·   Tab 卷末";
    }

    private String study(ThreadCanvas c) {
        var b=page.book;
        int l=b.x(0),r=b.x(1),w=b.width(),y=b.body(),foot=b.footer();
        page.header(c,0,"摹本","最近收录");
        page.header(c,1,"残卷","复写");
        String raw=getCodexChapter(1);
        if (!raw.equals(studied)) {
            studied=raw;
            var list=new ArrayList<String>();
            for (String s:raw.split("\n")) if (s.startsWith("# 我的摹本  ") || s.startsWith("# 增益  ")
                    || s.startsWith("# 减益  ") || s.startsWith("# 言出法随  复写招式") || s.startsWith("# 摹本来源未加载")) list.add(s.substring(2));
            samples=List.copyOf(list);
            copyOffset=0;
        }
        String name=samples.isEmpty()?"尚无摹本":TraceStory.name("entity",samples.get(0).replace("我的摹本  ","").split("  ·  ",2)[0]);
        boolean available=!samples.isEmpty() && samples.get(0).startsWith("我的摹本");
        boolean skill=available && samples.size()>1 && samples.get(1).startsWith("言出法随");
        int rows=Math.max(1,(foot-y-39+15)/16),off=skill?2:1;
        copyOffset=Math.min(copyOffset,Math.max(0,samples.size()-rows-off));
        int mid=l+w/2,cy=(foot+y)/2-8;
        float radius=Math.min((foot-y)*.32f,w*.36f);
        for (int i=0;i<3;i++) ring(c,mid,cy,radius-3*i,.8f+sin(c.time*.76f+i)*.09f,1.65f,JADE,.32f+i*.13f);
        for(int i=0;i<7;i++) {
            float k=i*.9f+c.time*.24f;
            dot(c,mid+cos(k)*radius,cy+sin(k)*radius*.92f,1+.75f*sin(k*3),i==0?RED:WORD,.65f);
        }
        seal(c,mid,cy,skill?"招":available?"态":"空",available?RED:FAINT,1);
        c.center(c.fit(name,w),mid,foot-6,WORD,1);
        if (page.over(l,foot-20,w,25)) page.hint=name;
        if (!available) page.wrap(c,samples.isEmpty()?"左键收录带有招式或状态的生物。副手放普通纸，主手持笔右键复写。":name,r,y+6,w,6,FAINT);
        else {
            int row=y;
            for(int i=off+copyOffset;i<samples.size() && row<foot-39;i++) {
                String line=samples.get(i);
                String[] fields=line.split("  ",3);
                if(fields.length==3) line=fields[0]+"  "+TraceStory.name("effect",fields[1])+"  "+fields[2];
                c.text(c.fit(line,w),r,row,line.startsWith("增益")?JADE:RED,1);
                if(page.over(r,row,w,14)) page.hint=line;
                row+=16;
            }
            if (skill) page.word(c,"复写招式",r,foot-36,w,false,"写入手稿进行校对",()->insert("复写招式"));
            if (samples.size()>off) page.word(c,"复写状态",r,foot-18,w,false,"写入手稿进行校对",()->insert("给我复写增益，给周围敌人复写减益"));
        }
        page.word(c,"原文",r,foot,w,true,"查看第二卷",()->editChapter(1));
        return "左键收录生物   ·   副手普通纸，主手持笔右键复写";
    }

    private void insert(String clause) {
        String old=owner.draft();
        owner.keepDraft(old.isBlank()?clause:old+"\n"+clause);
        open(STORY);
    }

    private void blank(ThreadCanvas c,int y,String label,String example) {
        int x=page.book.x(1),w=page.book.width();
        c.text(c.fit(label,w),x,y-14,FAINT,1);
        if (field!=null && field.getValue().isEmpty() && !field.isFocused())
            c.text(c.fit(example,w-5),x+3,y+2,FAINT,.85f);
        c.fade(x,y+14,x+w,y+14,.88f,field!=null && field.isFocused()?RED:WORD,.95f,.23f);
    }

    private static final String[] FIELDS={"称号","掉落","弹幕","结局"};
    private static final String[] EXAMPLES={"写下称号","minecraft:diamond","minecraft:arrow","minecraft:sheep"};
    private static final String[] ROLES={"DEFAULT","ALLY","BACKGROUND"};
    private static final String[] NAMES={"原有阵营","友军","退为背景"};

    private void nameAt(ThreadCanvas c,String title,String note) {
        int w=page.book.width();
        float x=clamp(page.x(),page.book.mid()-w*.52f,page.book.mid()+w*.52f);
        float y=page.book.top()+13;
        veil(c,x,y,Math.min(148,w),32,INK,.76f*page.presence());
        String text=c.fit(title,Math.max(60,w-12));
        c.center(text,x,y,PALE,1);
        if(!note.isBlank()) c.center(c.fit(note,w),x,y+14,FAINT,.86f);
    }

    private String character(ThreadCanvas c,int w,int h) {
        var b=page.book;
        int l=b.x(0),r=b.x(1),size=b.width(),bottom=b.footer();
        var level=Minecraft.getInstance().level;
        if (level==null || !(level.getEntity(subject) instanceof net.minecraft.world.entity.LivingEntity target) || !target.isAlive())
            return page.closing()?"收录入稿":"目标已离开  ·  Esc 收笔";
        String hp=String.format(java.util.Locale.ROOT,"生命 %.1f / %.1f",target.getHealth(),target.getMaxHealth());
        nameAt(c,target.getName().getString(),hp);
        for(int i=0;i<3;i++) {
            int k=i;
            page.orbit(c,NAMES[i],-1,i,3,ROLES[i].equals(role),
                    "点选预览，或拖到身上直接写成「"+NAMES[i]+"」",()->role=ROLES[k],()->{
                role=ROLES[k];
                writeCharacter();
            });
        }
        for(int i=0;i<4;i++) {
            int k=i;
            String label=profile[i].isBlank()?"点选后输入":profile[i];
            page.orbit(c,FIELDS[i],1,i,4,fieldKind==i,FIELDS[i]+"  "+label,()->{
                fieldKind=k;
                owner.bindFolio();
                owner.focusInk(field);
            },profile[i].isBlank()?null:this::writeCharacter);
        }
        if (!(target instanceof net.minecraft.world.entity.player.Player))
            page.word(c,"收为手稿",l,bottom,Math.min(size,b.mid()-l-36),false,"将眼前的生物收进手稿页",
                    ()->feature(AuthorFeatureActionPacket.Action.CAPTURE_ENTITY_PAGE,subject,"",""));
        page.word(c,"自由改写",b.mid()-34,bottom,68,true,"改写属性、状态和行动",()->TraceEditor.open(SceneFocus.entity(target)));
        blank(c,bottom-34,FIELDS[fieldKind],EXAMPLES[fieldKind]);
        page.word(c,"落笔",Math.max(r,b.mid()+36),bottom,Math.min(size,b.mid()-l-36),true,"把拟好的词句写入目标  ·  张力 14",this::writeCharacter);
        return "拖动阵营到目标身上   ·   点选文字修改   ·   Tab 卷末";
    }

    private void writeCharacter() {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.APPLY_ENTITY_PROFILE,
                subject,role,profile[1],profile[2],profile[3],profile[0]));
    }

    private static final String[] BLOCK_MODES={"INDESTRUCTIBLE","SCRIPT_TRIGGER","INFINITE_CONTAINER"};
    private static final String[] BLOCK_LABELS={"不可破坏","触发剧本","永续补货"};
    private String place(ThreadCanvas c,int w,int h) {
        var b=page.book;
        int l=b.x(0),r=b.x(1),size=b.width(),bottom=b.footer();
        if (block==null || Minecraft.getInstance().level==null) return "收笔后重新瞄准方块";
        String pos=block.getX()+","+block.getY()+","+block.getZ();
        var state=Minecraft.getInstance().level.getBlockState(block);
        nameAt(c,state.getBlock().getName().getString(),pos);
        for (var item:getBlockAnnotations()) if (at(item.x(),item.y(),item.z())) {
            page.word(c,"抹去批注",l,bottom,Math.min(size,b.mid()-l-36),false,item.label(),
                    ()->feature(AuthorFeatureActionPacket.Action.REMOVE_BLOCK_ANNOTATION,0,pos,""));
            break;
        }
        for (int i=0;i<3;i++) {
            int k=i;
            boolean requiresText=i==1 && blockWords.isBlank();
            Runnable select=()->{
                blockMode=BLOCK_MODES[k];
                if (requiresText) owner.focusInk(field);
            };
            page.orbit(c,BLOCK_LABELS[i],i==1?1:-1,i==2?1:0,2,BLOCK_MODES[i].equals(blockMode),
                    i==2?"挖掉后原位长回，箱中取多少补多少":i==1?"点选后输入触发剧本":"拖回方块，写入不可破坏",
                    select,requiresText?null:()->{ select.run(); writeBlock(pos); });
        }
        page.word(c,"自由改写",b.mid()-34,bottom,68,true,"改写材质、状态与范围",()->TraceEditor.open(SceneFocus.block(block)));
        boolean script="SCRIPT_TRIGGER".equals(blockMode);
        blank(c,bottom-34,script?"触发时执行":"题记",script?"猪踩在上面时，落雷":"可留空");
        page.word(c,"落笔",Math.max(r,b.mid()+36),bottom,Math.min(size,b.mid()-l-36),true,"把设定写进此处  ·  张力 12",()->writeBlock(pos));
        if ("INFINITE_CONTAINER".equals(blockMode)) return "落笔后，挖掉的方块会长回，容器按原数补齐";
        if (script) return "写明谁踩上来，只在它踏上时触发   ·   例  猪踩在上面时，落雷";
        return "拖回方块直接落笔   ·   选中「触发剧本」可以写入故事";
    }

    private void writeBlock(String pos) {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.ANNOTATE_BLOCK,
                0,blockMode,blockWords,pos,"",""));
    }

    void confirm(com.abovethememe.core.authorbrush.AuthorInk stroke) {
        switch(stroke.kind()) {
            case CAPTURE, SUBJECT -> {
                if(section==SUBJECT && subject==stroke.target()) page.absorb();
            }
            case BLOCK, ERASE -> {
                if(section==BLOCK && stroke.sites().contains(block)) page.absorb();
            }
            default -> {}
        }
    }

    private void feature(AuthorFeatureActionPacket.Action action,int id,String a,String b) {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(action,id,a,b));
    }

    private String saves(ThreadCanvas c) {
        var b=page.book;
        int r=b.x(1),l=b.x(0),t=b.body(),w=b.width(),foot=b.footer();
        page.header(c,0,"书签","附近底稿");
        page.header(c,1,"立区","底稿与边界");
        var list=getBookmarks();
        int count=Math.max(1,b.rows(18)-1);
        selection=Math.min(selection,Math.max(0,list.size()-count));
        for(int i=0;i<count && i+selection<list.size();i++) {
            var bm=list.get(i+selection);
            page.row(c,bm.name(),deleting?"删除":"复原",0,t+9+18*i,false,
                    (deleting?"删除书签 · ":"复原 ")+bm.x()+", "+bm.y()+", "+bm.z()+" · "+bm.blockCount()+" 个方块",()->{
                feature(deleting?AuthorFeatureActionPacket.Action.DELETE_BOOKMARK:AuthorFeatureActionPacket.Action.RESTORE_BOOKMARK,
                        0,bm.id(),"");
                deleting=false;
            });
        }
        if (list.isEmpty()) page.wrap(c,"在右页给此处起个名字，留下方圆八格的底稿。",l,t+5,w,4,FAINT);
        page.word(c,deleting?"取消":"删书签",l+w/2,foot,w/2,deleting,"点选要删除的书签",()->deleting=!deleting);
        page.word(c,"局部撤回",l,foot,w/2,false,"撤回周围的地形和死亡记录  ·  沿用 Shift + Z",
                ()->feature(AuthorFeatureActionPacket.Action.QUICK_UNDO_REGION,56,"",""));
        blank(c,t+23,"给此处题名","新书签");
        page.word(c,"留作书签",r,t+51,w,true,"记录附近的方块  ·  张力 14",
                ()->feature(AuthorFeatureActionPacket.Action.CREATE_BOOKMARK,8,fieldValue,""));
        var zones=getZones();
        int tail=t+72;
        if (zones.isEmpty()) page.wrap(c,"副手放特性纸，潜行右键可将对应规则写入周围。",r,tail,w,Math.max(1,(foot-tail)/12),FAINT);
        for (var zone:zones) {
            if(tail+8>foot-6) break;
            page.row(c,zone.label(),"抹去",1,tail,false,"移除 "+zone.label(),
                    ()->ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.REMOVE_ZONE,0,zone.id(),"")));
            tail+=17;
        }
        return "滚轮翻书签   ·   Tab 卷末   ·   Esc 收笔";
    }
}
