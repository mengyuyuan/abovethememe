#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(std140) uniform Grade { vec4 Color; };
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    float luma = dot(base.rgb, vec3(0.30, 0.59, 0.11));
    fragColor = vec4(Color.rgb * mix(vec3(luma), base.rgb, Color.a), base.a);
}
