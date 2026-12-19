#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
layout(std140) uniform OobEffects {
    vec4 film;
};

layout(location=0) in vec2 uv;
layout(location=0) out vec4 frag;
uniform sampler2D Sampler0;

void main() {
    vec4 sampleColor=texture(Sampler0,uv);
    float distanceOut=film.x;
    if (distanceOut<0.0) {
        frag=vec4(sampleColor.rgb,distanceOut < -1.5 ? sampleColor.a : 1.0);
        return;
    }
    vec3 c=sampleColor.rgb;
    float l=dot(c,vec3(.2126,.7152,.0722));
    float sky=1.0-smoothstep(.30,.83,uv.y);
    c=mix(c,vec3(l),smoothstep(0.0,8.0,distanceOut));
    c=mix(c,vec3(.782,.795,.801),(.10+.55*sky)*smoothstep(8.0,22.0,distanceOut));
    // Repetition gathers at the horizon before replacing the path underfoot.
    float path=smoothstep(.45,.97,uv.y);
    float weight=1.0-smoothstep(16.0+7.0*path,27.0+4.5*path,distanceOut);
    frag=vec4(c,weight);
}
