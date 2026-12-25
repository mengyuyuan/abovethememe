"""26.3 world and item draw sites, including consumers which must receive the actual mesh."""
import re
R='com.abovethememe.fabric.client.render.Scene.'
U='com.abovethememe.fabric.client.Ui26.'
MC=r'(?:(?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|mc|minecraft)'
LV=r'(?:net\.minecraft\.client\.renderer\.)?LevelRenderer\.getLightColor\('
LIGHT='net.minecraft.util.LightCoordsUtil.'
SUBMIT={'FilmCapture','FilmStudio','EntitySliceRenderHandler','CalligraphyEntityDissolveRenderer','EggScene','PhotoCrossing'}


def translate(name,s,calls):
    if 'net.minecraft.client' not in s and 'blaze3d' not in s: return s
    s=re.sub(MC+r'\.getItemRenderer\(\)\.renderStatic\(', R+'item(',s)
    s=re.sub(MC+r'\.getBlockRenderer\(\)\.renderSingleBlock\(', R+'block(',s)
    s=re.sub(MC+r'\s*\.getTextureAtlas\(',U+'sprites(',s)
    s=re.sub(MC+r'\.getTextureManager\(\)\.register\((?=")',R+'register(',s)
    s=re.sub(r'\.getTextureManager\(\)\.getTexture\((\w+),\s*null\)',r'.getTextureManager().byPath.get(\1)',s)
    if '.getLightColor(' in s:
        s=calls(s,re.compile(LV),lambda _,a:LIGHT+'getLightCoords('+('' if len(a)==2 else LIGHT+'BrightnessGetter.DEFAULT, ')+', '.join(a)+')')
    s=re.sub(r'(\bmc\.getEntityRenderDispatcher\(\)\.getRenderer\(\w+\))\.render\(',R+r'actor(\1,',s)
    if name in SUBMIT:
        s=s.replace('renderer.render(tile,',R+'tile(renderer,tile,')
        s=re.sub(r'\b(renderer|originalRenderer)\.render\(',R+r'actor(\1,',s)
    if name in ('MinedEntityBlockRenderer','ImpostorRenderer','Viewer','SurfaceWindow'):
        s=re.sub(r'(?m)^[ \t]*(?:(?:mc\.getEntityRenderDispatcher\(\)|dispatcher)\.setRenderShadow\([^\n]+|boolean prevShadow = mc\.options\.entityShadows\(\)\.get\(\);)\n','',s)
        s=calls(s,re.compile(r'(?:mc\.getEntityRenderDispatcher\(\)|dispatcher)\.render\('),
                lambda _,a:R+'entity('+', '.join(a)+', '+str(name=='Viewer').lower()+')')
    if name=='SurfaceWindow':
        models='com.abovethememe.fabric.client.render.ModelFaces.'
        s=s.replace('mc.getBlockRenderer().getBlockModel(state)',models+'block(state,random)')
        s=s.replace('model.getQuads(state,pass==0?side:null,random)','model.quads(pass==0?side:null)')
        s=s.replace('quad.getDirection()', 'quad.direction()').replace('quad.getSprite()', 'quad.materialInfo().sprite()')
        s=s.replace('quad.isTinted()?mc.getBlockColors().getColor(state,mc.level,pos,quad.getTintIndex()):-1',
                    models+'tint(state,mc.level,pos,quad.materialInfo().tintIndex())')
        s=s.replace('model.getParticleIcon()', 'model.particle()')
    if name=='CalligraphyEntityDissolveRenderer':
        s=s.replace('renderer.getTextureLocation(entity)',R+'texture(renderer,entity,pt)')
    if name in ('ActorSurface','StrikeProjection'):
        s=re.sub(r'(mc\.getEntityRenderDispatcher\(\)\.getRenderer\((\w+)\))\.getTextureLocation\(\2\)',R+r'texture(\1,\2,1)',s)
        s=s.replace('net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture()','mc.getTextureManager().byPath.get(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())')
    if name=='FilmCapture':
        s=s.replace('import net.minecraft.client.renderer.*;', 'import net.minecraft.client.renderer.*;\nimport net.minecraft.client.renderer.rendertype.RenderType;')
        s=s.replace('var match=LAYER.matcher(type.toString());', 'var bound='+R+'texture(type);\n        if (available(bound) || avatar!=null && avatar.worn(bound)) return bound;\n        var match=LAYER.matcher(type.toString());')
    return s
