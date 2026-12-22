"""Preserve mod serialization while vanilla now exposes typed ValueInput/ValueOutput."""
import re

IO = 'com.abovethememe.fabric.StorageIO.'
ST = 'net.minecraft.world.level.storage.'
def translate(name,s,calls):
    if name in ('EntityMemoryMixin','BlockMemoryMixin'):
        s = s[:s.index("    @Inject(")]
        save,load = ("saveWithoutId","load") if name=="EntityMemoryMixin" else ("saveAdditional","loadAdditional")
        return s+f'''    @Inject(method="{save}",at=@At("TAIL"))
    private void oob$save({ST}ValueOutput output, CallbackInfo ci) {{
        {IO}writeMemory(output,oob$state);
    }}

    @Inject(method="{load}",at=@At("HEAD"))
    private void oob$load({ST}ValueInput input, CallbackInfo ci) {{
        oob$state = {IO}readMemory(input);
    }}
}}
'''
    if 'AdditionalSaveData' in s or name == 'MinedEntityBlockEntity':
        for method,writing in [('readAdditionalSaveData',False),('addAdditionalSaveData',True),
                               ('loadAdditional',False),('saveAdditional',True)]:
            method_arg = "ValueOutput" if writing else "ValueInput"
            pattern = re.compile(r'(public|protected) void '+method+r'\(CompoundTag (\w+)(?:, net\.minecraft\.core\.HolderLookup\.Provider registries)?\)\s*\{')
            if not pattern.search(s):
                continue
            parent = 'super.'+method+'(' in s
            if parent:
                s = re.sub(r'super\.'+method+r'\([^;]*\);','',s)
            wrapper = r'\1 void '+method+'('+ST+method_arg+' stream) {\n'
            if parent:
                wrapper += '        super.'+method+'(stream);\n'
            if writing:
                wrapper += ('        CompoundTag fields = new CompoundTag();\n'
                            '        oob$'+method+'(fields);\n'
                            '        '+IO+'fields(stream, fields);\n')
            else:
                wrapper += '        oob$'+method+'('+IO+'fields(stream));\n'
            wrapper += '    }\n\n    private void oob$'+method+r'(CompoundTag \2) {'
            s = pattern.sub(wrapper,s)
    s = re.sub(r'\b(\w+)\.saveWithoutId\(',IO+r'save(\1, ',s)
    s = re.sub(r'\b(spawned|entity|created|remote|living|mob|secondHalf|shot|arrow|creeper)\.load\((safe|full|backup|base|copy|nbt|copyNbt|fresh)\)',
               IO+r'load(\1, \2)',s)
    s = s.replace('bestMob.save(mobData)', IO+'saveWithId(bestMob, mobData, false)')
    s = s.replace('e.saveAsPassenger(body)', IO+'saveWithId(e, body, true)')
    s = s.replace('drop.addAdditionalSaveData(data);',IO+'save(drop, data);')
    s = calls(s,re.compile(r'\.loadWithComponents\('),
              lambda m,a:'.loadWithComponents('+IO+'input('+a[0]+', '+a[1]+'))' if len(a)==2 else None)
    s = s.replace('canChangeDimensions(', 'canTeleport(')
    if 'boolean hurt(' in s:
        s = re.sub(r'public boolean hurt\(((?:net\.minecraft\.world\.damagesource\.)?DamageSource )',r'public boolean hurtServer(net.minecraft.server.level.ServerLevel damageLevel, \1',s)
        s = s.replace('super.hurt(', 'super.hurtServer(damageLevel, ')
    s = re.sub(r'\b(lt|list)\.getElementType\(\)', r'(\1.isEmpty() ? 0 : \1.get(0).getId())', s)
    return s
