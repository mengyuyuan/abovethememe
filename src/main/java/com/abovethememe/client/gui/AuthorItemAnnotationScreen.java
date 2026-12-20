package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Dual-themed modal for Sneak + Right-Click Vermilion Item Annotation ("物品设定篡改")
 * supporting combat powers, ontological overrides (edible/infinite/soulbound), and bound story scripts.
 */
public class AuthorItemAnnotationScreen extends Screen {

    private record KeywordChip(String keyword, int flag, String effectDesc) {}

    private static final List<KeywordChip> COMBAT_CHIPS = List.of(
            new KeywordChip("引雷", AuthorAnnotationManager.FLAG_LIGHTNING, "攻击降落真实天雷（3 秒冷却）"),
            new KeywordChip("烈焰", AuthorAnnotationManager.FLAG_FLAME, "攻击点燃目标 6 秒"),
            new KeywordChip("吸血", AuthorAnnotationManager.FLAG_LIFESTEAL, "攻击回复造成伤害 25% 的生命"),
            new KeywordChip("破甲", AuthorAnnotationManager.FLAG_PIERCE, "攻击伤害 ×1.30 + 2.0 额外伤害"),
            new KeywordChip("沉重", AuthorAnnotationManager.FLAG_HEAVY, "攻击触发强力击退与挑飞"),
            new KeywordChip("轻盈", AuthorAnnotationManager.FLAG_SWIFT, "手持/穿戴持续赋予速度 II"),
            new KeywordChip("不朽", AuthorAnnotationManager.FLAG_IMMORTAL, "物品永久无法破坏并清零损耗")
    );

    private static final List<KeywordChip> FUNCTION_CHIPS = List.of(
            new KeywordChip("可食用", AuthorAnnotationManager.FLAG_EDIBLE, "将任何方块/物品改写为可吃食物（回饱食并回血）"),
            new KeywordChip("永不消耗", AuthorAnnotationManager.FLAG_INFINITE, "放置方块/吃掉/释放手稿页后均不扣除数量"),
            new KeywordChip("归位防毁", AuthorAnnotationManager.FLAG_SOULBOUND, "免疫火烧/爆炸/仙人掌，死亡自动归位不掉落")
    );

    private final InkPage leaf=new InkPage();
    private float pickedX,pickedY;
    private long collected=-2000;

    private void beginLeaf(String note,String script) {
        leaf.fit(width,height,false);
        var b=leaf.book;
        int y=b.footer()-24;
        noteBox=inkLine(b.x(0)+3,y,b.width()-6,160,note,"朱批");
        scriptBox=inkLine(b.x(1)+3,y,b.width()-6,200,script,"右键剧本");
        setInitialFocus(noteBox);
    }

    private EditBox inkLine(int x,int y,int w,int limit,String value,String name) {
        var edit=new EditBox(font,x,y,w,12,Component.literal(name));
        edit.setMaxLength(limit);
        edit.setBordered(false);
        edit.setValue(value);
        edit.setTextColor(0xFFF7EED3);
        return addRenderableWidget(edit);
    }

    private void toggleKeyword(KeywordChip chip) {
        String cur=noteBox.getValue().trim();
        if (cur.contains(chip.keyword())) {
            noteBox.setValue(cur.replace(chip.keyword(),"").replaceAll("\\s*·\\s*·\\s*"," · ")
                    .replaceAll("^[·\\s]+|[·\\s]+$",""));
        } else noteBox.setValue(cur.isEmpty()?chip.keyword():cur+" · "+chip.keyword());
    }

    private void annotationView(GuiGraphics g,int mx,int my,float dt) {
        float cx=width*.5f,cy=height*.415f;
        float bob=ThreadCanvas.sin(ThreadCanvas.clock()%600000*.0016f)*2.2f;
        float radius=Math.min(width*.073f,height*.137f);
        leaf.target(cx,cy+bob,radius*1.17f,radius*1.17f);
        var c=leaf.begin(g,width,height,mx,my);
        var area=leaf.book;
        int x=area.x(0),right=area.x(1),w=area.width(),base=area.footer();
        leaf.ribbon(c,0,true,"换栏",false,"Tab  在题字和右键剧本之间切换",this::focusNext);
        leaf.ribbon(c,1,true,"收笔",false,"Esc  保留原物品",this::onClose);
        int flags=AuthorAnnotationManager.parseFlags(noteBox.getValue());
        int slots=COMBAT_CHIPS.size()+FUNCTION_CHIPS.size();
        for(int i=0;i<slots;i++) {
            KeywordChip key=i<COMBAT_CHIPS.size()?COMBAT_CHIPS.get(i):FUNCTION_CHIPS.get(i-COMBAT_CHIPS.size());
            boolean active=(flags&key.flag())!=0;
            Runnable toggle=()->{
                toggleKeyword(key);
                pickedX=leaf.mx; pickedY=leaf.my;
                collected=ThreadCanvas.clock();
            };
            leaf.orbit(c,key.keyword(),(i&1)==0?-1:1,i/2,5,active,key.effectDesc(),toggle,()->{
                if(!active) toggle.run();
                submitAnnotation();
            });
        }
        float f=leaf.presence();
        float time=ThreadCanvas.unit((leaf.now-collected)/485f);
        float light=ThreadCanvas.sin(time*3.141593f);
        InkArt.veil(c,cx,cy,radius*1.78f,radius*1.53f,ThreadCanvas.INK,.55f*f);
        c.glow(cx,cy+bob,radius*1.36f,InkArt.JADE,(.16f+light*.21f)*f);
        if(time<1) {
            float t=ThreadCanvas.smooth(time);
            float ax=ThreadCanvas.mix(pickedX,cx,t),ay=ThreadCanvas.mix(pickedY,cy,t)-light*18;
            InkArt.trace(c,pickedX,pickedY,cx,cy,-18,t,InkArt.GOLDLIGHT,1-time);
            c.glow(ax,ay,16,InkArt.GOLDLIGHT,light*.8f);
            c.glint(ax,ay,5,InkArt.PALE,light);
        }
        if(f>.04f) c.receipt(targetStack,ThreadCanvas.mix(width*.18f,cx,f),
                ThreadCanvas.mix(height*.8f,cy+bob,f),radius*(.5f+.5f*f)/8);
        String title=targetStack.isEmpty()?"空白":targetStack.getHoverName().getString();
        c.center(c.fit(title,w),cx,Math.max(19,cy-radius-19),InkArt.PALE,1);
        for(int i=0;i<2;i++) {
            EditBox edit=i==0?noteBox:scriptBox;
            int ix=i==0?x:right;
            c.text(i==0?"题字":"右键剧本",ix,base-39,InkArt.FAINT,.94f);
            InkArt.veil(c,ix+w*.5f,base-20,w*.81f,18,ThreadCanvas.INK,.84f*f);
            if(edit.getValue().isEmpty() && !edit.isFocused())
                c.text(i==0?"输入批注":"可留空",ix+3,base-24,InkArt.PALE,.68f);
            c.fade(ix,base-10,ix+w,base-11,edit.isFocused()?1.2f:.62f,
                    edit.isFocused()?InkArt.GOLDLIGHT:InkArt.FAINT,.81f*f,.12f*f);
        }
        leaf.word(c,"抹去批注",x,base,w,false,"抹去物品上的全部朱批和剧本",this::clearAnnotation);
        leaf.word(c,"落笔",right,base,w,true,"Ctrl + Enter  写入物品",this::submitAnnotation);
        leaf.finish(g,c,"拖一个词到物品上直接落笔   ·   点选多个词后按 Ctrl + Enter");
        if(!leaf.closing()) super.render(g,mx,my,dt);
        leaf.nib(g,width,false);
    }

    void received() { leaf.absorb(); }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if(button==0 && leaf.release(x,y)) return true;
        return super.mouseReleased(x,y,button);
    }

    private EditBox noteBox;
    private EditBox scriptBox;
    private ItemStack targetStack = ItemStack.EMPTY;
    public AuthorItemAnnotationScreen() {
        super(Component.translatable("gui.abovethememe.author_brush.annotate_title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            InteractionHand hand = mc.player.getMainHandItem().getItem() instanceof AuthorBrushItem
                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            targetStack = mc.player.getItemInHand(hand);
        }
        String savedNote = noteBox != null ? noteBox.getValue() : AuthorAnnotationManager.getAnnotationText(targetStack);
        String savedScript = scriptBox != null ? scriptBox.getValue() : AuthorAnnotationManager.getBoundScript(targetStack);

        clearWidgets();
        beginLeaf(savedNote,savedScript);
    }
    private void focusNext() {
        var next=noteBox.isFocused()?scriptBox:noteBox;
        setFocused(next);
        next.setFocused(true);
    }

    @Override
    public void tick() {
        super.tick();
        if(leaf.finished()) { onClose(); return; }
        if (noteBox != null) noteBox.tick();
        if (scriptBox != null) scriptBox.tick();
    }

    private void submitAnnotation() {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                AuthorFeatureActionPacket.Action.ANNOTATE_OFFHAND_EXTENDED, 0,
                noteBox != null ? noteBox.getValue() : "",
                scriptBox != null ? scriptBox.getValue() : "",
                "", "", ""));
    }

    private void clearAnnotation() {
        ModNetwork.sendToServer(new AuthorFeatureActionPacket(
                AuthorFeatureActionPacket.Action.ANNOTATE_OFFHAND_EXTENDED, 0, "", "", "", "", ""));
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        annotationView(g,mouseX,mouseY,partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button==0 && leaf.press(mouseX,mouseY)) return true;
        return super.mouseClicked(mouseX,mouseY,button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode==GLFW.GLFW_KEY_TAB && !Screen.hasShiftDown() && !Screen.hasControlDown()) {
            focusNext();
            return true;
        }
        if (Screen.hasControlDown() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            submitAnnotation();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
