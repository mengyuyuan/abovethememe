#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Progress;
uniform float Mode;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm4(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        s += a * vnoise(p);
        p = rot * p * 2.12 + vec2(5.1, -3.7);
        a *= 0.5;
    }
    return s;
}

void main() {
    float baseA = vertexColor.a;
    if (baseA <= 0.01) discard;

    if (Mode < 0.5) {
        // Mode 0.0: Physically-based Planck Blackbody Curl-Warped Flame Mantle (no flat quad seams!)
        vec2 uv = texCoord0;
        float yUp = clamp(uv.y, 0.0, 1.0);
        float sideFade = pow(1.0 - smoothstep(0.14, 0.49, abs(uv.x - 0.5)), 1.35);
        float bottomFade = smoothstep(0.0, 0.08, yUp);

        float warp1 = fbm4(vec2(uv.x * 3.4, uv.y * 2.6 - Time * 3.8));
        float warp2 = fbm4(vec2(uv.x * 6.8 + warp1 * 1.4, uv.y * 5.2 - Time * 6.2));
        float turb = fbm4(vec2(uv.x * 5.6 + (warp1 - 0.5) * 1.8, uv.y * 4.6 - Time * 5.4 + (warp2 - 0.5) * 0.9));
        float lick = fbm4(vec2(uv.x * 12.5 - (warp2 - 0.5) * 2.1, uv.y * 9.8 - Time * 8.4));

        float heightFalloff = 1.0 - pow(yUp, 1.06);
        float shape = (turb * 0.62 + lick * 0.38) * sideFade * heightFalloff * bottomFade;
        float coreLift = (1.0 - smoothstep(0.0, 0.24, yUp)) * sideFade * 0.30;
        float heat = clamp((shape + coreLift - 0.065) * 2.65, 0.0, 1.0);
        if (heat <= 0.025) discard;

        // Planck-inspired blackbody ramp: dark soot tips -> deep crimson -> incandescent amber -> tungsten gold -> blue-white base core
        vec3 sootTip = vec3(0.09, 0.032, 0.028);
        vec3 deepCrimson = vec3(0.86, 0.12, 0.015);
        vec3 moltenAmber = vec3(1.00, 0.48, 0.05);
        vec3 tungstenGold = vec3(1.00, 0.92, 0.64) * 1.50;
        vec3 baseHot = vec3(0.95, 0.98, 1.00) * 1.75;

        vec3 col = mix(sootTip, deepCrimson, smoothstep(0.04, 0.26, heat));
        col = mix(col, moltenAmber, smoothstep(0.24, 0.56, heat));
        col = mix(col, tungstenGold, smoothstep(0.54, 0.86, heat));
        float blueCore = (1.0 - smoothstep(0.02, 0.18, yUp)) * smoothstep(0.76, 0.98, heat) * sideFade;
        col = mix(col, baseHot, blueCore * 0.65);

        float a = clamp(heat * 1.42 * baseA * (1.0 - smoothstep(0.74, 1.0, yUp)), 0.0, 0.96);
        fragColor = vec4(col, a) * ColorModulator;
    } else {
        // Mode 1.0: Organic Charred Obsidian Blast Bed + Ridged Magma Hairline Fissures (ZERO Voronoi honeycomb!)
        vec2 c = texCoord0 - 0.5;
        float r = length(c) * 2.0;
        float nWarp = fbm4(texCoord0 * 6.8) - 0.5;
        float fineSoot = fbm4(texCoord0 * 20.0 + vec2(nWarp * 2.4));
        float radiusMask = 1.0 - smoothstep(0.20, 0.94, r + nWarp * 0.26);
        if (radiusMask <= 0.01) discard;

        float cool = smoothstep(0.22, 0.94, Progress);
        float pulse = 0.70 + 0.30 * sin(Time * 8.5 + fineSoot * 11.0);

        vec3 sootOuter = vec3(0.022, 0.018, 0.020);
        vec3 ashInner = vec3(0.075, 0.068, 0.066);
        vec3 col = mix(sootOuter, ashInner, smoothstep(0.42, 0.90, fineSoot) * 0.60);

        // Organic ridged molten hairline cracks concentrated in the heated inner bed
        float warpF = fbm4(texCoord0 * 7.5) * 1.1;
        float fissure = 1.0 - smoothstep(0.008, 0.075, abs(fbm4(texCoord0 * 14.0 + vec2(warpF, -warpF)) - 0.50));
        float innerHeatZone = 1.0 - smoothstep(0.08, 0.58, r + nWarp * 0.14);
        float moltenGlow = fissure * innerHeatZone * (1.0 - cool * 0.85) * pulse;

        float sparkNoise = vnoise(texCoord0 * 48.0 + vec2(Time * 0.45, -Time * 0.35));
        float sparkMask = pow(smoothstep(0.84, 0.98, sparkNoise), 2.0) * (1.0 - smoothstep(0.14, 0.64, r)) * (1.0 - cool);
        vec3 magmaCol = mix(vec3(0.95, 0.22, 0.02), vec3(1.0, 0.82, 0.36), fissure);
        col += magmaCol * moltenGlow * 1.45 + vertexColor.rgb * (innerHeatZone * 0.35 * (1.0 - cool) + sparkMask * 1.75);

        float a = clamp(radiusMask * (0.48 + 0.44 * fineSoot) * baseA, 0.0, 0.92);
        fragColor = vec4(col, a) * ColorModulator;
    }
}
