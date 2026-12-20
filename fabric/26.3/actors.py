"""Bind effects and attached layers to the 26.3 render state extracted for the actual owner."""
import re

RENDER='com.abovethememe.fabric.client.render.'
ACTOR=RENDER+'Actors'
DIRECT={'CarriageRenderer','DayunTruckRenderer','DayunFlatRenderer','KindnessSwordEntityRenderer',
        'SpatialRiftRenderer','SpineRenderer','WirePulseRenderer','SlicedBlockRenderer'}
LAYERS={'AimuLayer','SpineLayer','FingerLayer','FloatingSwordLayer','MadubiaoVisualLayer','BorrowedCurioLayers'}
STATE='net.minecraft.client.renderer.entity.state.LivingEntityRenderState'

def translate(name,s,calls):
    if not ('net.minecraft.client' in s or 'blaze3d' in s): return s
    if name in DIRECT:
        s=s.replace('extends EntityRenderer<','extends '+ACTOR+'.Direct<')
        s=re.sub(r'(public boolean shouldRender\([^)]+)(\))',r'\1,float partialTick\2',s)
        s=s.replace('entityRenderDispatcher.camera.position()',ACTOR+'.camera().pos')
        s=s.replace('entityRenderDispatcher.cameraOrientation()',ACTOR+'.camera().orientation')
        s=re.sub(r'(?m)^ *super\.render\([^\n]+\);\n','',s)
    if name in LAYERS or name=='ClientSetup':
        s=re.sub(r'<T extends LivingEntity,\s*M extends EntityModel<T>> void (\w+)\(LivingEntityRenderer<T,\s*M>',
                 r'<T extends LivingEntity, S extends '+STATE+r', M extends EntityModel<? super S>> void \1(LivingEntityRenderer<T,S,M>',s)
        s=re.sub(r'<T extends LivingEntity,\s*M extends EntityModel<T>> extends RenderLayer<T,\s*M>',
                 '<S extends '+STATE+', M extends EntityModel<? super S>> extends '+ACTOR+'.Layer<S,M>',s)
        s=re.sub(r'RenderLayerParent<T,\s*M>',r'RenderLayerParent<S,M>',s)
        s=re.sub(r'\bT (owner|host|entity)\b',r'LivingEntity \1',s)
    s=re.sub(r'\bLivingEntityRenderer<\?,\s*\?>','LivingEntityRenderer<?,?,?>',s)
    s=re.sub(r'\bEntityRenderer<(\?|E|\? (?:extends|super) [\w.]+)>',r'EntityRenderer<\1,?>',s)
    s=re.sub(r'PlayerModel<(?:\?|ImpostorEntity)>','PlayerModel',s)
    s=s.replace('.getAttackAnim(','.getSwingAnimation(')
    if name in ('SpineLayer','SpineMuscle'):
        s=re.sub(r'(\w+)\.swingingArm',ACTOR+r'.hand(\1)',s).replace('p.swinging','p.isSwinging()')
    if name in ('MinedEntityBlockRenderer','EntitySliceRenderHandler','DesktopEntityRenderer','PhotoHandsViewMixin'):
        s=re.sub(r'\.attackAnim\b','.swingState.animation',s)
        s=re.sub(r'\.oAttackAnim\b','.swingState.oldAnimation',s)
        s=s.replace('dst.swinging = src.swinging;','dst.swingState.currentSwing = src.getCurrentSwing();')
        s=s.replace('src.swinging,','src.isSwinging(),').replace('.swingTime ','.swingState.ticks ').replace('.swingTime;','.swingState.ticks;')
    if '.walkAnimation.update(' in s:
        s=calls(s,re.compile(r'\.walkAnimation\.update\('),lambda _,a:'.walkAnimation.update('+', '.join(a)+', 1.0F)' if len(a)==2 else None)
    if name in ('ClippingMultiBufferSource','LiquidBodyMultiBufferSource','CalligraphyEntityDissolveRenderer','FilmCapture'):
        s=s.replace('.mode()', '.primitiveTopology()')
    if '.entityTranslucentEmissive(' in s:
        s=calls(s,re.compile(r'\.entityTranslucentEmissive\('),lambda _,a:'.entityTranslucentEmissive('+a[0]+')')
    if name=='SpineMuscle':
        s=s.replace('leg.getInitialPose().x+', 'leg.getInitialPose().x()+')
    if name=='AimuPose':
        s=re.sub(r'\bpose\.([xyz](?:Rot)?)\b(?!\()',r'pose.\1()',s)
    return s
