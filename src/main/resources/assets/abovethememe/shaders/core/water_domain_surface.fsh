#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Mode;

in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewPos;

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

float fbm3(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 3; i++) {
        s += a * vnoise(p);
        p = rot * p * 2.08 + vec2(4.2, -3.1);
        a *= 0.5;
    }
    return s;
}

float waveHeight(vec2 p, float t) {
    float h = sin(p.x * 1.6 + t * 2.1) * cos(p.y * 1.3 - t * 1.7) * 0.38;
    h += sin(p.x * 2.9 - p.y * 2.2 + t * 2.7) * 0.20;
    h += vnoise(p * 2.1 + vec2(t * 0.72, -t * 0.56)) * 0.32;
    h += vnoise(p * 4.8 - vec2(t * 0.95, t * 0.82)) * 0.14;
    return h;
}

void main() {
    float alphaBase = vertexColor.a;
    if (alphaBase <= 0.01) discard;

    vec3 vDir = normalize(-viewPos);
    float radialDist = length(viewPos);

    if (Mode < 0.5) {
        // Mode 0.0: Overhead Snell's Window looking up through deep rippled ocean swells
        vec2 p = texCoord0 * 5.2;
        float h0 = waveHeight(p, Time);
        float hX = waveHeight(p + vec2(0.06, 0.0), Time);
        float hY = waveHeight(p + vec2(0.0, 0.06), Time);
        vec3 n = normalize(vec3((h0 - hX) * 2.8, 1.0, (h0 - hY) * 2.8));
        float ndv = abs(dot(n, normalize(vec3(vDir.x, -vDir.y, vDir.z))));

        float snellWindow = smoothstep(0.46, 0.84, ndv);
        float tirEdge = smoothstep(0.28, 0.52, ndv) * (1.0 - smoothstep(0.52, 0.78, ndv));
        float shimmer = pow(smoothstep(0.54, 0.88, fbm3(texCoord0 * 3.8 + vec2(Time * 0.28, -Time * 0.22))), 2.2);
        float crest = smoothstep(0.64, 0.92, h0);

        vec3 abyssReflect = vec3(0.008, 0.036, 0.088);
        vec3 tirTeal = vec3(0.032, 0.175, 0.265);
        vec3 snellSky = vec3(0.32, 0.64, 0.78);
        vec3 col = mix(abyssReflect, tirTeal, tirEdge * 0.75);
        col = mix(col, snellSky, snellWindow * 0.88);
        col += vec3(0.62, 0.88, 0.96) * shimmer * 0.42 * (0.30 + 0.70 * snellWindow);
        col = mix(col, vec3(0.86, 0.95, 0.99), crest * 0.22);

        float distFade = 1.0 - smoothstep(32.0, 82.0, radialDist);
        float a = clamp(alphaBase * mix(0.88, 0.50, snellWindow) * distFade, 0.0, 0.94);
        fragColor = vec4(col * mix(vec3(1.0), vertexColor.rgb, 0.18), a) * ColorModulator;
    } else if (Mode < 1.5) {
        // Mode 1.0: Deep Abyssal Waterspout / Maelstrom Funnel (Beer-Lambert depth + churning seafoam spray)
        vec2 p = vec2(texCoord0.x * 11.5, texCoord0.y * 5.6 - Time * 2.1);
        float h0 = waveHeight(p, Time * 1.5);
        float hDx = waveHeight(p + vec2(0.07, 0.0), Time * 1.5);
        float hDy = waveHeight(p + vec2(0.0, 0.07), Time * 1.5);
        vec3 wNorm = normalize(vec3((h0 - hDx) * 2.4, 0.85, (h0 - hDy) * 2.4));
        float spec = pow(max(0.0, dot(wNorm, normalize(vec3(0.32, 0.82, 0.48)))), 14.0);

        float streak = smoothstep(0.50, 0.86, fbm3(vec2(texCoord0.x * 15.0 - Time * 2.6, texCoord0.y * 4.5 - Time * 1.9)));
        float topSpray = smoothstep(0.68, 0.96, texCoord0.y) * fbm3(vec2(texCoord0.x * 18.0 - Time * 3.0, texCoord0.y * 8.0 - Time * 2.2));
        float fres = pow(max(0.0, 1.0 - clamp(abs(vDir.z), 0.0, 1.0)), 2.1);

        vec3 deepSea = vec3(0.008, 0.034, 0.082);
        vec3 midSea = vec3(0.035, 0.195, 0.295);
        vec3 crestFoam = vec3(0.84, 0.93, 0.98);

        vec3 col = mix(deepSea, midSea, clamp(h0 * 0.72 + fres * 0.48, 0.0, 1.0));
        col += vec3(0.45, 0.76, 0.88) * spec * 0.48;
        col = mix(col, crestFoam, clamp(streak * 0.42 + smoothstep(0.66, 0.92, h0) * 0.34 + topSpray * 0.55, 0.0, 1.0));

        float vFade = smoothstep(0.0, 0.09, texCoord0.y) * (1.0 - smoothstep(0.70, 1.0, texCoord0.y + (topSpray - 0.3) * 0.22));
        float a = clamp(alphaBase * vFade * (0.64 + 0.34 * h0), 0.0, 0.94);
        if (a < 0.015) discard;
        fragColor = vec4(col * mix(vec3(1.0), vertexColor.rgb, 0.22), a) * ColorModulator;
    } else {
        // Mode 2.0: Overworld Abyssal Ocean Chasm Pool (pitch-black maelstrom throat + Fresnel specular + crisp whitecaps)
        vec2 c = texCoord0 - 0.5;
        float r = length(c) * 2.0;
        float nWarp = fbm3(texCoord0 * 6.4 + vec2(Time * 0.26, -Time * 0.24)) - 0.5;
        float outerMask = 1.0 - smoothstep(0.44, 0.96, r + nWarp * 0.24);
        if (outerMask <= 0.01) discard;

        float theta = atan(c.y, c.x);
        vec2 swirlUv = vec2(r * 6.2 - Time * 0.85, theta * 1.5 + r * 3.4 - Time * 1.05);
        float wH = waveHeight(texCoord0 * 9.5, Time * 1.45);
        float wX = waveHeight(texCoord0 * 9.5 + vec2(0.05, 0.0), Time * 1.45);
        float wZ = waveHeight(texCoord0 * 9.5 + vec2(0.0, 0.05), Time * 1.45);
        vec3 wNorm = normalize(vec3((wH - wX) * 2.8, 1.0, (wH - wZ) * 2.8));
        float spec = pow(max(0.0, dot(wNorm, normalize(vec3(0.32, 0.84, 0.44)))), 14.0);
        float ndv = clamp(abs(dot(wNorm, vDir)), 0.0, 1.0);
        float fresnel = 0.02 + 0.98 * pow(1.0 - ndv, 4.0);

        float throatRing = smoothstep(0.16, 0.34, r + nWarp * 0.08) * (1.0 - smoothstep(0.34, 0.52, r + nWarp * 0.08));
        float foamSwirl = smoothstep(0.54, 0.88, fbm3(swirlUv * 2.4));

        vec3 abyssCore = vec3(0.004, 0.016, 0.044);
        vec3 deepWater = vec3(0.012, 0.086, 0.172);
        vec3 skyReflect = vec3(0.18, 0.36, 0.52);
        vec3 silverFoam = vec3(0.80, 0.91, 0.96);

        vec3 col = mix(abyssCore, deepWater, smoothstep(0.14, 0.70, r + wH * 0.14));
        col = mix(col, skyReflect, fresnel * 0.55);
        col += vec3(0.45, 0.78, 0.92) * spec * 0.58;
        col = mix(col, silverFoam, clamp((throatRing * 0.58 + foamSwirl * 0.40) * (1.0 - smoothstep(0.48, 0.88, r)), 0.0, 1.0));

        float a = clamp(outerMask * 0.96 * alphaBase, 0.0, 0.97);
        fragColor = vec4(col, a) * ColorModulator;
    }
}
