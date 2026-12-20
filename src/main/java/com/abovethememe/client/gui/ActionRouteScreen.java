package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.BatchPlan;
import com.abovethememe.core.conceptknife.PowerOptions;
import com.abovethememe.core.conceptknife.ActionSettings;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static com.abovethememe.core.conceptknife.ActionSettings.*;

/** The editor sends a choice, never a tool stack, cost, target or permission. */
final class ActionRouteScreen extends Screen {
    private static final String[] LABELS={"吃完以后","方块触发","玩家与生物","作用方向","物品损毁","寄生目标"};
    private static final String[][] CHOICES={MEALS,WALLS,LIVES,DIRECTIONS,MODES,TOOLS};
    private static final String[] WITHOUT_ORIGIN={MODES[PERMANENT],MODES[PARASITE]};
    private static final String[] LINK_LABELS={"发动位置","触发方式"};
    private static final String[][] LINK_CHOICES={{"原方块","触发者脚下"},{"随生物","落地"}};
    private final Screen parent;
    private final OpenTraitSeverScreenPacket target;
    private final TraitEntry row;
    private final String kind,host;
    private ActionSettings settings;
    private final RouteLibrary library;
    private int x,y,w,h,focus,stride;

    static boolean editable(TraitEntry row) {
        return row.kind()==OpenTraitSeverScreenPacket.KIND_RULE && row.keyId().startsWith(EDIT);
    }

    ActionRouteScreen(Screen parent,OpenTraitSeverScreenPacket target,TraitEntry row) {
        super(Component.literal("概念刀 · 接法"));
        this.parent=parent;
        this.target=target;
        this.row=row;
        var fields=row.keyId().split(":");
        kind=fields[1];
        host=fields[2];
        // Piston push already has a multi-field template. Keep the one-bit
        // force direction separate when importing or saving an axis.
        library=new RouteLibrary(axis() ? (host.equals("push") ? "knockback" : host) : kind);
        settings=new ActionSettings(Integer.parseInt(fields[3]));
    }

    private void load(int bits) {
        var imported=new ActionSettings(bits);
        if ((tool() || kind.equals("pull") || kind.equals("push")) && imported.custody()==BOUND
                && !row.keyId().endsWith(":origin")) {
            library.message("此接法需要当地原件的绑定，当前选择保留");
            return;
        }
        settings=imported;
        focus=0;
        init();
    }
    private boolean chance() { return kind.equals("chance"); }
    private boolean recipient() { return host.equals("recipient"); }
    private boolean event() { return host.equals("landing") || host.equals("blockedge"); }
    private boolean axis() { return kind.equals("axis"); }
    private String[] axes() {
        if (row.keyId().contains(":direct/")) return switch (host) {
            case "push" -> new String[]{"原推力","反向推力"};
            case "recipient" -> new String[]{"原来","自己","对方","视线","最近","主人"};
            case "landing" -> new String[]{"原来","弹体","近战","主动","受击","落地"};
            case "blockedge" -> new String[]{"原来","踩踏","通电","断电","打开","站攻"};
            case "wear" -> new String[]{"扣除耐久","修复耐久"};
            case "motion" -> new String[]{"原方向","反方向"};
            case "harm" -> new String[]{"直接伤害","直接治疗"};
            default -> new String[]{"直接治疗","魔法伤害"};
        };
        return switch(host) {
            case "vertical" -> new String[]{"向下","向上"};
            case "radial" -> new String[]{"吸引","排斥"};
            case "harm" -> new String[]{"瞬间伤害","瞬间治疗"};
            default -> new String[]{"瞬间治疗","瞬间伤害"};
        };
    }
    private boolean link() { return kind.equals("link"); }
    private boolean power() { return kind.equals("power"); }
    private PowerOptions supply() { return new PowerOptions(settings.bits()); }
    private boolean tool() { return kind.equals("tool") || kind.equals("mix"); }
    private boolean custody() { return !axis() && !link() && !power()
            && (host.equals("new") || host.equals("paper") || host.equals("item")); }
    private int field(int i) { return tool() && i>=REVERSE ? i+1 : i; }
    private int count() {
        if (chance()) return 2;
        if (axis() || link() || power()) return axis() ? 1 : link() ? 2 : 3;
        return (tool()?3:4)+(custody() ? settings.custody()==PARASITE ? 2 : 1 : 0);
    }
    private String[] options(int index) { return chance() ? BatchPlan.OPTIONS[index] : axis() ? axes() : power() ? PowerOptions.CHOICES[index] : link() ? LINK_CHOICES[index] : field(index)==CUSTODY
            && !row.keyId().endsWith(":origin") ? WITHOUT_ORIGIN : CHOICES[field(index)]; }
    private int selected(int i) { return chance() ? (i==0 ? settings.bits()&7 : settings.bits()>>3) : axis() ? settings.bits() : power() ? supply().choice(i) : link() ? settings.bits()>>i&1 : settings.selected(field(i)); }
    private void select(int i,int j) {
        if (chance()) settings=new ActionSettings(i==0 ? (settings.bits()&8)|j : (settings.bits()&7)|(j<<3));
        else if (axis()) settings=new ActionSettings(j);
        else if (power()) settings=new ActionSettings(supply().edit(i,j));
        else settings=link() ? new ActionSettings((settings.bits()&~(1<<i))|(j<<i)) : settings.with(field(i),j);
        if (custody()) init();
    }
    @Override protected void init() {
        w=Math.min(394,width-12);
        stride=Math.max(18,Math.min(22,(height-132)/count()));
        h=132+count()*stride;
        x=(width-w)/2;
        y=(height-h)/2;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private String direction() {
        if (chance()) return BatchPlan.preview(settings.bits());
        if (axis() || link() || power()) return row.detail().split("\n",2)[0];
        if (kind.equals("mix")) return row.detail().split("\n",2)[0];
        if (kind.equals("tool")) return "触地 · 取脚下方块的上表面";
        return (kind.equals("pull") ^ settings.reverse()) ? "回拉 · 从外侧拉近一格" : "推出 · 向外移动一格";
    }

    private String hint(int index) {
        if (chance()) return switch(host) {
            case "egg" -> "接入三份后，命中产三枚，未命中仍产一枚。";
            case "meal" -> "只判定嫁接的药效。每个目标仍保留药效本身的概率。";
            default -> "贴给鸡控制增产。贴给食物控制附加药效。";
        };
        if (axis()) return switch(host) {
            case "push" -> settings.bits()==0 ? "保留原推力方向。" : "水平推力反向，力度和击退抗性照常结算。";
            case "recipient" -> switch (settings.bits()) {
                case 1 -> "给触发者本人。吃东西时给食用者，弹体命中给射手。";
                case 2 -> row.detail().substring(row.detail().indexOf('\n')+1);
                case 3 -> "给触发者看向的第一个生物，实心障碍会挡住视线。";
                case 4 -> "从发动处找最近的可见生物，跳过触发者本人。";
                case 5 -> "给宠物现在的主人。优先认触发者，再认对方。";
                default -> "保留原样本的对象。触发时机和方向保持不变。";
            };
            case "landing" -> switch (settings.bits()) {
                case 1 -> "弹体首次命中时发动。离手后不再跟随改动。";
                case 2 -> "近战打中生物后发动。";
                case 3 -> row.detail().substring(row.detail().indexOf('\n')+1);
                case 4 -> "受伤后发动。可用「给谁」改成自己或攻击者。";
                case 5 -> "落地时发动。手中物品也能响应。";
                default -> "沿用原来的触发方式。";
            };
            case "blockedge" -> switch (settings.bits()) {
                case 1 -> "踏上时发动。站着不动不会反复触发。";
                case 2 -> "无电变为有电时发动一次。";
                case 3 -> "有电变为无电时发动一次。";
                case 4 -> "开门、开活板门或打开箱盖时发动。";
                case 5 -> "站在这块方块上近战命中时发动。";
                default -> "沿用这条效果原来的方块触发方式。";
            };
            case "wear" -> settings.bits()==0 ? "按原数值消耗耐久。" : "按磨损值修复，最多恢复到满耐久。";
            case "motion" -> settings.bits()==0 ? "按原方向运动。" : "只反转所选方向，保留另一轴的运动和碰撞。";
            case "radial" -> settings.bits()==0 ? "向中心靠拢。" : "从中心向外散开。";
            case "vertical" -> settings.bits()==0 ? "沿原重力方向下落。" : "沿重力反方向上浮。";
            default -> "仍作用于原来的目标，改为"+axes()[settings.bits()]+"。";
        };
        if (power()) {
            if (index==2) return "只影响充电。输入和输出分面时，在这里选输入面。";
            int n=supply().amount();
            return supply().reverse() ? "成功后向机器充入 "+n+" FE，面板记录实际充入和溢出。"
                    : "每次发动消耗 "+n+" FE。电量不足不发动，失败不扣费。";
        }
        if (link()) {
            if (index==0) return selected(0)==1 ? "从触发者脚下沿它的朝向发动。" : "保留原方块的贴纸面。震波从面外第一格发动。";
            return selected(1)==1 ? "改在落地时发动，鸡下蛋时不再触发。" : "鸡下蛋成功时发动，其他生物在落地时发动。";
        }
        return switch (field(index)) {
            case CUSTODY -> switch (settings.custody()) {
                case PARASITE -> "在 8 格内就近转移一次，找不到工具就退纸。";
                case BOUND -> "只还给切出能力的原件。原件离线时等它回来。";
                default -> "可反复发动。物品损毁后退纸，背包满时暂存。";
            };
            case FILTER -> "先看持有者的工具，再看附近手持和地上的工具。";
            case MEAL -> switch (settings.meal()) {
                case INHERIT -> "本次不发动。吃完后技能转给食用者。";
                case ONCE -> "发动成功后用尽。没有发动则退回一张纸。";
                default -> "吃完发动一次，剩余耐久与冷却交给食用者。";
            };
            case WALL -> switch (settings.wall()) {
                case RISE -> "从无电到有电时触发。持续供电只算一次。";
                case FALL -> "从有电到无电时触发，重新供电后可再触发。";
                case STEP -> "踏上方块时触发，离开再踩可再次触发。";
                default -> "门和箱子打开时触发，其他方块按原通断方向。";
            };
            case LIVING -> settings.landing() ? "玩家或生物落地时发动。鸡下蛋时不再发动。"
                    : "玩家用技能键。鸡在下蛋时发动，其他生物落地发动。";
            default -> "只反转动作，触发时机和所点的面保持不变。";
        };
    }

    private boolean inside(double mx,double my,int left,int top,int width) {
        return mx>=left && mx<left+width && my>=top && my<top+18;
    }
    private final long opened=ThreadCanvas.clock();

    private void option(ThreadCanvas c,int mx,int my,int left,int top,int width,String text,boolean selected) {
        c.word(text,left+width*.5f,top+9,width,selected,inside(mx,my,left,top,width));
    }

    private int choices(int r) { return (w-88)/options(r).length; }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        var c=new ThreadCanvas(g,font,ThreadCanvas.clock()-opened);
        c.opacity=ThreadCanvas.ease(c.time*4.3f);
        c.shadeWorld(width,height,c.opacity,.8f);
        c.tetherLight(width*.5f,height*.5f,w+78,h+42);
        library.draw(c,mx,my,x+w-184,y+5);
        String tag=chance() ? "概率" : recipient() ? "作用对象" : event() ? "触发时机" : axis() ? "方向反转" : switch(host) {
            case "machine" -> "供能连接"; case "wire" -> "连接纸"; case "new" -> "新接法"; case "paper" -> "特性纸"; case "block" -> "方块";
            case "item" -> "物品"; default -> "生物";
        };
        c.text(c.fit("接法  ·  "+tag,w-202),x+12,y+9,ThreadCanvas.WARM,1);
        c.text(c.fit(row.title().replace("[接法] ",""),w-24),x+12,y+26,ThreadCanvas.PEARL,1);
        int hover=focus;
        float anchorX=x+71, anchorY=y+41;
        for (int i=0;i<count();i++) {
            int top=y+48+stride*i,cy=top+9;
            boolean hot=inside(mx,my,x,top,w);
            if (hot) hover=i;
            String label=chance() ? (i==0 ? "命中率" : "抽取时机") : recipient() ? "给谁" : event() ? "发动" : axis() ? "方向" : power() ? PowerOptions.LABELS[i] : link() ? LINK_LABELS[i] : LABELS[field(i)];
            c.text(c.fit(label,56),x+10,cy-4,hot||i==focus?ThreadCanvas.WARM:ThreadCanvas.SILVER,.93f);
            int span=choices(i);
            float ax=x+76+(selected(i)+.5f)*span;
            var line=new ThreadCanvas.Silk(anchorX,anchorY,ax,cy+6,ThreadCanvas.sin(c.time*.95f+i)*2.3f);
            float drawn=ThreadCanvas.ease((c.time-i*.04f)*3);
            c.silk(line,0,drawn,ThreadCanvas.WARM,hot?.83f:.48f,.66f,hot||i==focus,i);
            c.splinter(ax,cy+6,-1,3.15f,1.02f,0,ThreadCanvas.WARM,drawn);
            anchorX=ax;
            anchorY=cy+6;
            for (int j=0;j<options(i).length;j++)
                option(c,mx,my,x+77+j*span,top,span-2,options(i)[j],selected(i)==j);
        }
        int t=y+h-82;
        c.fade(x+11,t,x+w-12,t,.6f,ThreadCanvas.WARM,.73f,.04f);
        c.text(c.fit(direction(),w-32),x+15,t+5,ThreadCanvas.WARM,1);
        c.text(c.fit(hint(hover),w-32),x+15,t+19,ThreadCanvas.PEARL,.97f);
        String note=chance() ? row.detail() : recipient() && row.keyId().contains("/resume/")
                ? "余波只放一次。转交保留所选角色，视线和最近逐波寻找。"
                : recipient() ? "找不到对象跳过这一波。吃完找不到对象会退回纸。"
                : host.equals("blockedge") ? "通断电和打开沿贴纸面发动。可在「给谁」中选择对象。"
                : event() ? "只切换这一条。取回纸后恢复原触发方式。" : axis() ? "左侧为原方向。保存后再次解构，可随时翻回。" : power() ? "替代普通耐久，工具内部的其他资源仍按原规则消耗。"
                : link() ? "原方块保管动作。拆除或取回动作后触发连接失效。"
                : custody() && field(hover)>=CUSTODY ? "仅管物品损毁。吃完按进食接法，主动切下仍退纸。"
                : host.equals("block") ? "开门和开箱照常。只切触发可让生物代为发动。"
                : "普通物品优先开界面，右键未被占用时才发动。";
        c.text(c.fit(library.messageOr(note),w-32),x+15,t+33,ThreadCanvas.SILVER,.85f);
        int bottom=y+h-27;
        if (host.equals("paper")) option(c,mx,my,x+12,bottom,86,kind.equals("mix") ? "拆回原纸" : "还原普通纸",false);
        option(c,mx,my,x+w-150,bottom,58,"取消",false);
        option(c,mx,my,x+w-88,bottom,76,"保存接法",true);
        c.submit();
    }

    private void send(int value) {
        onClose();
        ModNetwork.sendToServer(new SeverTraitRequestPacket(target.targetMode(),target.entityId(),target.targetPos(),
                SeverTraitRequestPacket.ACTION_RULE,0,row.keyId()+"/"+value,0));
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button!=0) return super.mouseClicked(mx,my,button);
        if (library.click(mx,my,x+w-184,y+5,settings.bits(),this::load)) return true;
        for (int i=0;i<count();i++) for (int j=0;j<options(i).length;j++) {
            if (inside(mx,my,x+77+j*choices(i),y+48+stride*i,choices(i)-2)) {
                select(i,j);
                focus=i;
                return true;
            }
        }
        if (host.equals("paper") && inside(mx,my,x+12,y+h-27,86)) send(RESTORE);
        else if (inside(mx,my,x+w-150,y+h-27,58)) onClose();
        else if (inside(mx,my,x+w-88,y+h-27,76)) send(settings.bits());
        else return false;
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (hasControlDown() && library.shortcut(key,settings.bits(),this::load)) return true;
        switch (key) {
            case GLFW.GLFW_KEY_UP -> focus=Math.floorMod(focus-1,count());
            case GLFW.GLFW_KEY_DOWN -> focus=(focus+1)%count();
            case GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_RIGHT ->
                    select(focus,Math.floorMod(selected(focus)+(key==GLFW.GLFW_KEY_LEFT ? -1 : 1),options(focus).length));
            case GLFW.GLFW_KEY_ENTER,GLFW.GLFW_KEY_KP_ENTER -> send(settings.bits());
            default -> { return super.keyPressed(key,scan,modifiers); }
        }
        return true;
    }
}
