#version 150
uniform sampler2D Sampler0;
uniform float Vision;
uniform float Age;
in vec2 texCoord0;
out vec4 fragColor;

float brightness(vec2 p) {
    return dot(texture(Sampler0,clamp(p,0.0,1.0)).rgb,vec3(.25,.62,.13));
}
void main() {
    vec2 uv = texCoord0;
    vec2 d = 2.0 * uv - 1.0;
    int kind = int(Vision + .5);
    float edge = dot(d,d);
    if (kind == 3) {
        // Two central eyes, with small single-facet eyes in the periphery.
        vec2 grid = vec2(4.0, 2.0);
        vec2 cell = floor(uv * grid);
        vec2 local = fract(uv * grid) * 2.0 - 1.0;
        uv = clamp(.5 + local * .42 + (cell - vec2(1.5,.5)) * .06, .005, .995);
        edge = dot(local,local);
    }
    vec3 c = texture(Sampler0,uv).rgb;
    if (kind == 1) c = pow(c,vec3(.75)) * vec3(.89,1.08,.84);
    if (kind == 2) c = vec3(1.0) - c;
    if (kind == 4 || kind == 5) {
        vec2 px = vec2(.003,.005);
        float a = brightness(uv+px.xy) - brightness(uv-px.xy);
        float b = brightness(uv+vec2(px.x,-px.y)) - brightness(uv+vec2(-px.x,px.y));
        float ring = fract(Age*.53);
        float scan = 1.0 - smoothstep(.01,.32,abs(length(d)*.66-ring));
        float outline = smoothstep(.02,.23,length(vec2(a,b)));
        c = kind == 4 ? vec3(.36,.91,.89)*outline*(.035+.965*scan)
                      : vec3(.68,.69,.98)*(outline*(.16+.84*scan)+brightness(uv)*.16);
    }
    float vignette = 1.0 - smoothstep(.33,kind == 3 ? 1.2 : 2.15,edge) * (kind == 3 ? .98 : .45);
    float lid = smoothstep(0.0,.42,Age);
    float aperture = smoothstep(-.03,.045,lid*1.26 - abs(d.y) - .16*d.x*d.x);
    fragColor = vec4(c * vignette * aperture,1.0);
}
