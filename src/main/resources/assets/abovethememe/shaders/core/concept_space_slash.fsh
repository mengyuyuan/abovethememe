#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float SlashProgress;
uniform float SlashMode;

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

float fbm(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 3; i++) {
        s += a * vnoise(p);
        p = rot * p * 2.1 + vec2(4.1, -3.3);
        a *= 0.5;
    }
    return s;
}

// pow(x, 2.0) is undefined for negative x in GLSL, even when the exponent is integral.
float band(float x) { return exp(-x*x); }

void main() {
    float u = texCoord0.x;
    float v = texCoord0.y * 2.0 - 1.0;
    float absV = abs(v);

    // Taper smoothly along longitudinal arc tips
    float tipTaper = smoothstep(0.0, 0.08, u) * (1.0 - smoothstep(0.90, 1.0, u));
    if (tipTaper <= 0.005) discard;

    float turb = fbm(vec2(u * 10.0 - Time * 6.5, v * 5.0 + Time * 2.0));
    float crack = fbm(vec2(u * 24.0 + Time * 9.0, v * 14.0 - turb * 3.0));

    if (SlashMode < 0.5) {
        // Mode 0: Pitch-black dimensional void rift interior + razor electric cyan/white plasma rim + RGB dispersion
        float front = smoothstep(0.0, 0.23, SlashProgress) * 1.24 - 0.08;
        float flash = band((u - front) * 17.0);
        float trail = 1.0 - smoothstep(front, front + 0.11, u);
        float jagged = (turb - 0.5) * 0.24 + (crack - 0.5) * 0.14;
        float dist = abs(v + jagged * 0.65);

        float voidCore = 1.0 - smoothstep(0.08, 0.36, dist);
        float rimBand = band((dist - 0.30) * 6.8) * (0.75 + 0.35 * crack);
        float razorLine = exp(-dist * dist * 58.0);
        float outerGlow = exp(-dist * dist * 2.8) * (0.35 + 0.45 * turb);

        // RGB chromatic aberration across outer rim
        vec3 baseCol = vertexColor.rgb;
        vec3 rgbShift = vec3(
            baseCol.r * 1.15 + band((dist - 0.40) * 8.0) * 0.55,
            baseCol.g * 1.05 + razorLine * 0.90,
            baseCol.b * 1.25 + band((dist - 0.24) * 8.0) * 0.70
        );

        vec3 col = mix(rgbShift, vec3(0.015, 0.01, 0.035), clamp(voidCore * (1.0 - SlashProgress * 0.45), 0.0, 0.92));
        col += vec3(0.95, 0.98, 1.0) * (rimBand * 0.85 + razorLine * 0.60);

        float threads = band((dist - 0.62 - 0.09 * turb) * 36.0) * smoothstep(0.26,0.66,crack);
        col += baseCol * threads + vec3(0.74, 0.9, 1.0) * flash * 1.1;
        float alpha = clamp((voidCore * 0.92 + rimBand * 0.95 + razorLine * 0.80 + outerGlow * 0.55 + threads + flash * 0.6) * tipTaper * vertexColor.a * (0.14 + 0.86 * trail), 0.0, 1.0);
        if (alpha < 0.015) discard;
        fragColor = vec4(col, alpha) * ColorModulator;
    } else {
        // Mode 1: High-contrast holographic law-ring / clock-fracture plasma filaments
        float wave = sin(u * 28.0 - Time * 12.0 + turb * 4.5) * 0.5 + 0.5;
        float chase = band((fract(3.0 * u - SlashProgress * 1.2) - 0.5) * 13.0);
        float filament = exp(-absV * absV * 24.0) * (0.75 + 0.35 * wave + 0.62 * chase);
        float halo = exp(-absV * absV * 3.4) * (0.32 + 0.45 * crack);
        float tickMarks = smoothstep(0.72, 0.95, sin(u * 62.8318)) * band((absV - 0.35) * 5.0);

        vec3 col = mix(vertexColor.rgb * (0.9 + 0.3 * crack), vec3(1.0), clamp(filament * 0.85 + tickMarks * 0.5, 0.0, 0.95));
        float alpha = clamp((filament * 0.98 + halo * 0.48 + tickMarks * 0.55) * tipTaper * vertexColor.a, 0.0, 1.0);
        if (alpha < 0.015) discard;
        fragColor = vec4(col, alpha) * ColorModulator;
    }
}
