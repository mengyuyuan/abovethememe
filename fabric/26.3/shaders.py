"""Rebuild the mod's shader pairs with explicit vertex and uniform layouts."""
import json
import re
from pathlib import Path

BASE = Path("assets/abovethememe/shaders/core")
ATTRIBUTES = {
    "POSITION_TEX": "Position UV0",
    "POSITION_TEX_COLOR": "Position UV0 Color",
    "POSITION_TEX_COLOR_NORMAL": "Position UV0 Color Normal",
    "ENTITY": "Position Color UV0 UV1 UV2 Normal",
}
GLOBAL = {"ModelViewMat","ProjMat","ColorModulator"}
HEADER = """#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};
"""


def uniform_block(custom):
    # One slot per scalar or vector, four consecutive slots per matrix.
    fields, aliases = [], []
    for row in custom:
        name, width = row['name'], row['count']
        if width == 16:
            fields.append(f'    mat4 {name};')
        else:
            fields.append(f'    vec4 oob_{name};')
            aliases.append(f'#define {name} (oob_{name}.{"xyzw"[:width]})')
    return HEADER+'layout(std140) uniform OobEffects {\n'+'\n'.join(fields)+'\n};\n'+'\n'.join(aliases)+'\n'


def convert(text, header, inputs, outputs):
    text = re.sub(r'^#version .*\n|^uniform (?!sampler)\w+ \w+;\s*', '', text,flags=re.M)
    def location(m):
        direction, name = m[1], m[2]
        index=(inputs if direction=='in' else outputs).index(name)
        return f'layout(location = {index}) '+m[0]
    return header+re.sub(r'^(?:flat )?(in|out) \w+ (\w+);',location,text,flags=re.M)


def generate(port):
    source=port.ROOT/"src/main/resources"/BASE
    metadata=port.read(port.OUT/'source/com/abovethememe/client/ClientSetup.java')
    layouts=dict(re.findall(r'"(\w+)"\),\s*DefaultVertexFormat\.(\w+)',metadata))
    cases=[]
    for p in sorted(source.glob("*.json")):
        key=p.stem
        cfg=json.loads(port.read(p))
        vertex=port.read(source/(cfg["vertex"].split(':')[-1]+'.vsh'))
        fragment=port.read(source/(cfg["fragment"].split(':')[-1]+'.fsh'))
        custom=[r for r in cfg['uniforms'] if r['name'] not in GLOBAL]
        header=uniform_block(custom)
        attrs=ATTRIBUTES[layouts[key]].split()
        varyings=re.findall(r'^(?:flat )?out \w+ (\w+);',vertex,flags=re.M)
        path=port.OUT/'resources'/BASE
        port.write(path/(key+'.vsh'),convert(vertex,header,attrs,varyings))
        port.write(path/(key+'.fsh'),convert(fragment,header,varyings,['fragColor']))
        mask=sum(1<<int(row['name'][7:]) for row in cfg.get('samplers',[]))
        data=[]
        for row in custom:
            values=row['values']
            if len(values)==1:values=values*row['count']
            args=','.join(str(float(x))+'f' for x in values)
            data.append(f'                fx.uniform("{row["name"]}",{args});')
        cases.append(f'            case "{key}" -> {{\n                fx.samplers={mask};\n'+'\n'.join(data)+'\n            }')
    port.write(port.OUT/'source/com/abovethememe/fabric/client/render/EffectLayout.java',
        'package com.abovethememe.fabric.client.render;\n\n'
        'final class EffectLayout {\n    static void load(ShaderInstance fx,String key) {\n'
        '        switch (key) {\n'+'\n'.join(cases)+'\n'
        '            default -> throw new IllegalArgumentException(key);\n        }\n    }\n}\n')
