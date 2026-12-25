"""Move mesh emission to the feature collector and stateful shader calls to explicit pipelines."""
import re

R='com.abovethememe.fabric.client.render.'
CUSTOM=('ShaderInstance','MultiBufferSource')
STATEMETHODS=re.compile(r'(?:com\.mojang\.blaze3d\.systems\.)?RenderSystem\.(setShaderColor|setShaderTexture|getShaderTexture|setShader|depthMask|defaultBlendFunc|enableBlend|disableBlend|enableDepthTest|disableDepthTest|recordRenderCall)\(')
TEXTURE_IDS={
    "CalligraphyVfxTextures":r'\w+Tex|tex',
    "DynamicCalligraphyTextCache":'texture|dyn',
    'DesktopTearPass':'localWalkFallbackTex|desktopSnapshotTex',
    'PhotoPlate':'surface',
    'EggSurface':'remote',
    'EggHud':'remote',
    'ClientSharedDesktopState':'remoteDesktopTexture',
}


def translate(name,s,calls):
    if name == "PaperHandMixin":
        s=s.replace("ItemInHandRenderer", "FirstPersonHandsAndItemsRenderer").replace("renderArmWithItem", "submitArmWithItem")
        s=s.replace("MultiBufferSource buffers,int light","net.minecraft.client.renderer.SubmitNodeCollector collector,int light")
        s=s.replace("HumanoidArm arm,CallbackInfo ci","HumanoidArm arm,net.minecraft.client.renderer.state.level.PlayerRenderState state,CallbackInfo ci")
        s=s.replace("PaperFolio.draw(poses,buffers,arm,swing,above$holdingPaper);",
                    "if (!above$holdingPaper && !PaperFolio.releasing()) return;\n"
                    "        try (var scope=MultiBufferSource.enter(collector)) {\n"
                    "            PaperFolio.draw(poses,scope.source(),arm,swing,above$holdingPaper);\n"
                    "        }")
    if name == "InkHeadings":
        s=s.replace("texture.setFilter(true,false)",R+"Frames.linear(texture,false)")
        s=s.replace("g.setColor(1,1,1,1);","").replace("g.setColor(((tint>>16)&255)/255f,((tint>>8)&255)/255f,(tint&255)/255f,(tint>>>24)/255f);","")
        s=s.replace("g.blit(ID,0,0,TILE,TILE,(float)u,(float)v,TILE,TILE,SIDE,SIDE);",
                    "g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,ID,0,0,(float)u,(float)v,TILE,TILE,TILE,TILE,SIDE,SIDE,tint);")
    if name == "PhotoScreen":
        s=s.replace("com.mojang.math.Axis.ZP.rotation(angle)","angle")
    if name == "PaperTitle":
        s=s.replace("texture.setFilter(true,false)",R+"Frames.linear(texture,false)")
    if name == "ThreadSight":
        # 26.3 ItemEntityRenderState animates bobbing from ageInTicks, not pickup age.
        s=s.replace("drop.getAge()+partial", "drop.tickCount+partial")
    if not ('net.minecraft.client' in s or 'blaze3d' in s or 'RenderSystem' in s or 'ShaderInstance' in s): return s
    imports=set()
    for cl in CUSTOM:
        s=s.replace('net.minecraft.client.renderer.'+cl,R+cl)
        s=s.replace('net/minecraft/client/renderer/'+cl,R.replace('.','/')+cl)
        if re.search(r'\b'+cl+r'\b',s) and 'import '+R+cl+';' not in s: imports.add(R+cl)
    s = re.sub(r'(?m)^import com\.mojang\.blaze3d\.vertex\.(?:Tesselator|BufferUploader|VertexBuffer);\s*$', '',s)
    if 'VertexFormat ' in s or 'VertexFormat>' in s: imports.add('com.mojang.renderpearl.api.vertex.VertexFormat')
    if 'RenderSystem' in s:
        # Cull mode is part of an immutable effect pipeline now. The vanilla pipeline stays untouched.
        s = re.sub(r'(?:com\.mojang\.blaze3d\.systems\.)?RenderSystem\.(?:disableCull|enableCull)\(\);', '', s)
        s = re.sub(r'(?<![\w.])(?:net\.minecraft\.client\.renderer\.)?GameRenderer(::|\.)(getPosition(?:TexColor|Tex|Color)Shader)',R+r'Effects\1\2',s)
        s = STATEMETHODS.sub(R+r'Effects.\1(',s)
        def blend(m,a):
            factors=tuple(i.split('.')[-1] for i in a)
            op={
                ('SRC_ALPHA','ONE'):'GLOW',
                ('ZERO','ONE','ONE','ONE'):'PORTAL',
                ('SRC_ALPHA','ONE_MINUS_SRC_ALPHA','ZERO','ONE'):'OVER',
                ('ZERO','ZERO','ZERO','ZERO'):'CLEAR',
            }[factors]
            return R+'Effects.blend('+R+'ShaderInstance.Blend.'+op+')'
        s = calls(s,re.compile(r'RenderSystem\.blendFunc(?:Separate)?\('),blend)
        s = s.replace('RenderSystem.applyModelViewMatrix();','')
    s = re.sub(r'(?:com\.mojang\.blaze3d\.vertex\.)?BufferUploader\.drawWithShader\(',R+'Effects.drawWithShader(',s)
    s = re.sub(r'(?:\b(?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|\bmc|\bminecraft|Minecraft\.getInstance\(\))\.renderBuffers\(\)\.bufferSource\(\)',R+'MultiBufferSource.current()',s)
    s = re.sub(r'\b(\w+)\.getColorTextureId\(\)',R+r'TextureRefs.id(\1)',s)
    s = s.replace('.getMainRenderTarget()', '.gameRenderer.mainRenderTarget()')
    if name in TEXTURE_IDS:
        s = re.sub(r'\b('+TEXTURE_IDS[name]+r')\.getId\(\)',R+r'TextureRefs.id(\1)',s)
    if name=='Meshes':
        s=s.replace('Tesselator.getInstance().begin(mode,format)','new BufferBuilder('+R+'MultiBufferSource.Scratch.arena(),mode,format)')
        s=s.replace('Tesselator.getInstance().clear();',R+'MultiBufferSource.Scratch.arena().clear();')
        s=s.replace('InventoryScreen.renderEntityInInventoryFollowsMouse(', 'InventoryScreen.extractEntityInInventoryFollowsMouse(')
    else:
        s=s.replace('Tesselator.getInstance().begin(', 'com.abovethememe.port.Meshes.begin(')
    if 'implements VertexConsumer' in s and name!='FilmVertices':
        def extend(m):
            body=m[0]
            if 'setColor(int color)' not in body and not re.search(r'setColor\(int \w+\)',body):
                body+='''
        @Override public VertexConsumer setColor(int argb) {
            return setColor((argb>>>16)&255,(argb>>>8)&255,argb&255,argb>>>24);
        }'''
            body+='''
        @Override public VertexConsumer setUv3(float a,float b) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }'''
            return body
        s=re.sub(r'implements VertexConsumer\s*\{',extend,s)
    if imports:
        s=re.sub(r'^(package [^;]+;)',lambda x:x[1]+'\n'+'\n'.join('import '+c+';'for c in sorted(imports)),s,flags=re.M)
    return s
