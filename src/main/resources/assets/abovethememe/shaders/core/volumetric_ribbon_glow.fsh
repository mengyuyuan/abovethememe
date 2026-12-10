#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float CoreContrast;

in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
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
        p = rot * p * 2.08 + vec2(3.7, -2.4);
        a *= 0.5;
    }
    return s;
}

void main() {
    float u = texCoord0.x;
    float v = texCoord0.y * 2.0 - 1.0;
    float radial = abs(v);

    // Smooth longitudinal end taper so ribbons dissolve organically without hard quad cutoffs
    float endTaper = smoothstep(0.0, 0.10, u) * (1.0 - smoothstep(0.86, 1.0, u));
    if (endTaper <= 0.005) discard;

    // 3-octave domain-warped wind-shear / plasma / ink turbulence
    float warp = fbm3(vec2(u * 4.2 - Time * 3.8, v * 2.6)) - 0.5;
    float flow = fbm3(vec2(u * 7.8 - Time * 5.6 + warp * 1.6, v * 4.8 - warp * 1.1));
    float fineStreak = fbm3(vec2(u * 14.0 - Time * 7.4, v * 9.5 + warp * 2.2));

    if (CoreContrast < 0.5) {
        // Dark / atmospheric wispy veil pass (sumi-e ink mist, storm plasma haze, pressure shear)
        float tatteredEdge = 1.0 - smoothstep(0.32, 0.96, radial + (flow - 0.5) * 0.42 + (fineStreak - 0.5) * 0.22);
        float density = clamp(tatteredEdge * (0.58 + 0.42 * fineStreak) * endTaper, 0.0, 1.0);
        float a = clamp(density * vertexColor.a, 0.0, 1.0);
        if (a < 0.015) discard;
        vec3 shaded = vertexColor.rgb * mix(0.68, 1.18, flow * 0.65 + fineStreak * 0.35);
        fragColor = vec4(shaded, a) * ColorModulator;
    } else {
        // Razor-crisp optical filament + frayed secondary wispy vapor streaks (no flat laser bars)
        float vWarped = v + (flow - 0.5) * 0.22;
        float coreRad = abs(vWarped);
        float filament = exp(-coreRad * coreRad * 18.0) * (0.68 + 0.32 * fineStreak);
        float d1 = (v - 0.36 * sin(u * 8.0 - Time * 4.2 + warp * 2.4)) * 5.2;
        float d2 = (v + 0.32 * cos(u * 6.5 - Time * 3.5 - warp * 2.0)) * 5.6;
        float wisp1 = exp(-(d1 * d1)) * smoothstep(0.28, 0.85, fineStreak);
        float wisp2 = exp(-(d2 * d2)) * smoothstep(0.32, 0.88, flow);
        float halo = exp(-radial * radial * 3.2) * (0.28 + 0.36 * flow);
        float glint = 0.85 + 0.25 * sin(u * 18.0 - Time * 14.0 + warp * 6.0);

        float alpha = clamp((filament * 0.92 + (wisp1 + wisp2) * 0.34 + halo * 0.42) * endTaper * vertexColor.a, 0.0, 1.0);
        if (alpha < 0.01) discard;
        vec3 col = mix(vertexColor.rgb * (0.85 + 0.25 * fineStreak), vec3(1.0), clamp(filament * 0.82 * glint, 0.0, 0.92));
        fragColor = vec4(col, alpha) * ColorModulator;
    }
}
