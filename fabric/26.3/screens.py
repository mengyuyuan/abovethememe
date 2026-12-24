"""Translate the shared screens to render-state extraction and typed input events."""
import re
UI = 'com.abovethememe.fabric.client.Ui26.'
MC = 'net.minecraft.client.Minecraft.getInstance().'
IC = 'com.mojang.blaze3d.platform.InputConstants.'
KEYS = dict(GRAVE_ACCENT='GRAVE',LEFT_ALT='LALT',LEFT_SHIFT='LSHIFT',LEFT_BRACKET='LBRACKET',RIGHT_BRACKET='RBRACKET',
            ENTER='RETURN',KP_ENTER='NUMPADENTER',PAGE_UP='PAGEUP',PAGE_DOWN='PAGEDOWN')
KEY = re.compile(r'(?:org.lwjgl.glfw.)?GLFW\.GLFW_KEY_(\w+)')
TEXT = re.compile(r'\.(drawString|drawCenteredString)\(')
INPUT = re.compile(r'public boolean (mouseClicked|mouseDragged|mouseReleased|keyPressed|keyReleased)\(([^)]+)\)\s*\{')
POSE = re.compile(r'(\b\w+\.pose\(\)\.)(scale|translate)\(')


def ink(match,args):
    if len(args)<5: return None
    if not re.fullmatch('0[xX][0-9a-fA-F]{8}|-1',args[4]):
        args[4] = UI+'ink('+args[4]+')'
    return ('.centeredText(' if match[1]=='drawCenteredString' else '.text(')+', '.join(args)+')'


def pose(match,args):
    if len(args)!=3: return None
    return match[1]+match[2]+'('+', '.join('(float)('+a+')' for a in args[:2])+')'


def event(match):
    op=match[1]
    args=[arg.split()[-1] for arg in match[2].split(',')]
    if len(args)<3: return match[0]
    a,b,c=args[:3]
    base = 'public boolean '+op+'(net.minecraft.client.input.'
    if op.startswith('key'):
        return (base+'KeyEvent oob$key) {\n'
                '        int '+a+'=oob$key.key(), '+b+'=oob$key.key(), '+c+'=oob$key.modifiers();')
    more=', boolean oob$twice' if op=='mouseClicked' else (', double '+args[3]+', double '+args[4] if op=='mouseDragged' else '')
    return (base+'MouseButtonEvent oob$mouse'+more+') {\n'
            '        double '+a+'=oob$mouse.x(), '+b+'=oob$mouse.y();\n'
            '        int '+c+'='+UI+'button(oob$mouse.button());')


def translate(name,s,calls):
    if 'GuiGraphicsExtractor' in s:
        s = calls(s,TEXT,ink)
        s = calls(s,POSE,pose)
        s = s.replace('.pose().pushPose()', '.pose().pushMatrix()').replace('.pose().popPose()', '.pose().popMatrix()')
        s = s.replace('void render(GuiGraphicsExtractor ', 'void extractRenderState(GuiGraphicsExtractor ')
        s = s.replace('void renderBackground(GuiGraphicsExtractor ', 'void extractBackground(GuiGraphicsExtractor ')
        s = s.replace('super.render(', 'super.extractRenderState(')
        s = s.replace('renderBackground(', 'extractBackground(')
        s = s.replace('.renderComponentTooltip(','.setComponentTooltipForNextFrame(')
        s = s.replace('.renderTooltip(','.setTooltipForNextFrame(')
        s = s.replace('.renderOutline(','.outline(')
        s = re.sub(r'(\b(?:g|gui|graphics|guiGraphics))\.renderItem\(',r'\1.item(',s)
        s = re.sub(r'(\b(?:g|gui|graphics|guiGraphics))\.renderItemDecorations\(',r'\1.itemDecorations(',s)
        s = re.sub(r'(\b(?:g|gui|graphics|guiGraphics))\.flush\(\)',r'\1.nextStratum()',s)
        if 'extends Screen' in s:
            s = INPUT.sub(event,s)
            # Screen now extracts its background before the content pass.
            # Keep overrides (including the unblurred reading mode) and the
            # manuscript's explicit super call, but never request blur twice.
            if name in ('OobArchiveScreen', 'AuthorItemAnnotationScreen'):
                s = re.sub(r'(?m)^[ \t]*(?:this\.)?extractBackground\(g, mouseX, mouseY, partialTick\);[ \t]*\n', '', s)
            if name == 'TraitSeverScreen':
                s=s.replace('charTyped(char typed, int modifiers)', 'charTyped(net.minecraft.client.input.CharacterEvent typed)')
                s=s.replace("typed=='f' || typed=='F'", "typed.codepoint()=='f' || typed.codepoint()=='F'")
                s=s.replace('super.charTyped(typed,modifiers)', 'super.charTyped(typed)')
            s = re.sub(r'super\.mouseClicked\([^()]*\)', 'super.mouseClicked(oob$mouse,oob$twice)',s)
            s = re.sub(r'super\.mouseReleased\([^()]*\)', 'super.mouseReleased(oob$mouse)',s)
            s = re.sub(r'super\.mouseDragged\(\s*\w+,\s*\w+,\s*\w+,\s*',r'super.mouseDragged(oob$mouse,',s)
            s = re.sub(r'(\b(?:super|searchBox)\.key(?:Pressed|Released))\([^()]*\)',r'\1(oob$key)',s)
            s = re.sub(r'\.matches\(key,\s*scan\)', '.matches(oob$key)',s)
            if name not in ("PhotoScreen","TraceEditor"):
                s = re.sub(r'public boolean mouseScrolled\(double (\w+),\s*double (\w+),\s*double (\w+)\)',r'public boolean mouseScrolled(double \1,double \2,double oob$horizontal,double \3)',s)
    if 'hasShiftDown' in s or 'hasControlDown' in s or 'hasAltDown' in s:
        s = re.sub(r'(?<![\w.])(?:Screen\.)?(has(?:Shift|Control|Alt)Down)\(\)',MC+r'\1()',s)
    if 'GLFW' in s or 'KEYSYM' in s:
        if name not in ('WindowTransparencyHelper','WindowMixin','DesktopWalkController','Win32DesktopCapture','DesktopWindowScanner'):
            s = s.replace('import org.lwjgl.glfw.GLFW;','')
        s = s.replace('GLFW.glfwGetKeyScancode(km.key.getValue())','km.key.getValue()')
        s = s.replace('GLFW.glfwGetKeyScancode(key.getValue())','key.getValue()')
        s = s.replace('GLFW.glfwGetKeyScancode(GLFW.GLFW_KEY_P)', 'GLFW.GLFW_KEY_P')
        s = s.replace('GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS',UI+'pressed(key.getValue())')
        s = KEY.sub(lambda m: IC+'KEY_'+KEYS.get(m[1],m[1]) if m[1]!='UNKNOWN' else '0',s)
        s = s.replace('GLFW.GLFW_PRESS', IC+'PRESS').replace('GLFW.GLFW_RELEASE',IC+'RELEASE')
        s = s.replace('InputConstants.Type.KEYSYM','InputConstants.Type.KEYBOARD')
        s = s.replace('InputConstants.isKeyDown(window, ', 'InputConstants.isKeyDown(')
        s = s.replace('.matches(keyCode, scanCode)', '.matches(new net.minecraft.client.input.KeyEvent(keyCode,scanCode,0))')
    if name=='ClientSetup':
        s = s.replace('"key.categories.abovethememe"','CATEGORY')
        s = s.replace('public class ClientSetup {','''public class ClientSetup {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("abovethememe","general"));''')
    s = s.replace('.getWindow().getWindow()', '.getWindow().handle()')
    return s
