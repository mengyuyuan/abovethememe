"""Rendering API changes that have an exact equivalent during extraction."""
import re
PIPE = 'com.mojang.renderpearl.api.pipeline.'
RT = 'net.minecraft.client.renderer.rendertype.'
TEX = 'net.minecraft.client.renderer.texture.'
UI = 'com.abovethememe.fabric.client.Ui26'
MC = 'net.minecraft.client.Minecraft.getInstance()'
FORMATS = re.compile(r'\b(?:com\.mojang\.(?:blaze3d|renderpearl\.api)\.vertex\.)?VertexFormat\.Mode\b')
LAYER = re.compile(r'\b(?:net\.minecraft\.client\.renderer\.(?:rendertype\.)?)?RenderType\.([a-z]\w*)\(')


def translate(name,s,calls):
    s = s.replace('import net.minecraft.Util;', 'import net.minecraft.util.Util;')
    if 'net.minecraft.client' not in s and 'blaze3d' not in s and 'LightTexture' not in s and 'VertexFormat' not in s: return s
    s = s.replace('import net.minecraft.client.renderer.LightTexture;', 'import net.minecraft.util.LightCoordsUtil;')
    s = s.replace('net.minecraft.client.renderer.LightTexture.', 'net.minecraft.util.LightCoordsUtil.').replace('LightTexture.', 'net.minecraft.util.LightCoordsUtil.')
    s = s.replace('com.mojang.blaze3d.vertex.VertexFormat','com.mojang.renderpearl.api.vertex.VertexFormat')
    s = FORMATS.sub(PIPE+'PrimitiveTopology',s)
    s = s.replace('DefaultVertexFormat.NEW_ENTITY','DefaultVertexFormat.ENTITY')
    s = s.replace('.mulPose(','.rotate(')
    s = s.replace('.getMainCamera()', '.mainCamera()')
    s = re.sub(r'\b(cam|camera|mainCamera\(\)|getCamera\(\))\.getPosition\(\)',r'\1.position()',s)
    s = s.replace('.getEntityRenderDispatcher().cameraOrientation()', '.gameRenderer.mainCamera().rotation()')
    s = s.replace('.getSkin().texture()', '.getSkin().body().texturePath()')
    s = re.sub(r'(cam|camera|mainCamera\(\)|getCamera\(\))\.get([XY])Rot\(\)',lambda m:m[1]+'.'+m[2].lower()+'Rot()',s)
    s = s.replace('.getLookVector()', '.forwardVector()').replace('.getLeftVector()', '.leftVector()').replace('.getUpVector()', '.upVector()')
    if 'RenderType.' in s:
        def layer(m):
            if m[1] in ('gui','cutout'): return m[0]
            method={'entityCutoutNoCull':'entityCutout','entityCutout':'entityCutoutCull'}.get(m[1],m[1])
            return RT+'RenderTypes.'+method+'('
        s = LAYER.sub(layer,s)
    s = s.replace('.setPixelRGBA(', '.setPixelABGR(').replace('.getPixelRGBA(','.getPixelABGR(')
    if 'DynamicTexture' in s:
        s = re.sub(r'new ((?:net\.minecraft\.client\.renderer\.texture\.)?DynamicTexture)\(',r'new \1(() -> "abovethememe/'+name+r'", ',s)
    s = s.replace('.options.hideGui','.gui.hud.isHidden()')
    s = re.sub(r'\.gui\.(getChat|getGuiTicks|getBossOverlay|getTabList|getDebugOverlay|setOverlayMessage)\(',r'.gui.hud.\1(',s)
    if 'BLOCK_ATLAS' in s:
        s = re.sub(r'(?:net\.minecraft\.world\.inventory\.)?InventoryMenu\.BLOCK_ATLAS',TEX+'TextureAtlas.LOCATION_BLOCKS',s)
    if '.getTextureAtlas(' in s:
        s = re.sub(r'(?:\b(?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|\bmc)\.getTextureAtlas\(',UI+'.sprites(',s)
    s = s.replace('Items.WHITE_BANNER', 'Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE)')
    s = s.replace('InputConstants.getKey(event.getKey(), event.getScanCode())','InputConstants.Type.KEYBOARD.getOrCreate(event.getKey())')
    return s
