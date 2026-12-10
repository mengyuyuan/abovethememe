#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Seed;

in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewPos;
in vec3 viewNorm;
in vec3 localCoord;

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
        p = rot * p * 2.15 + vec2(4.7, -2.9);
        a *= 0.5;
    }
    return s;
}

float dragonScalePattern(vec2 p) {
    vec2 sUv = vec2(p.x * 26.0, p.y * 8.0);
    float row = floor(sUv.x);
    sUv.y += mod(row, 2.0) * 0.5;
    vec2 cell = fract(sUv) - 0.5;
    // Overlapping imbricated armor scale bevel
    float imbricate = smoothstep(0.54, 0.08, length(vec2(cell.x * 0.95, cell.y * 1.15)));
    float seam = smoothstep(0.32, 0.49, length(vec2(cell.x * 0.92, cell.y * 1.12)));
    return imbricate * (1.0 - seam * 0.45);
}

void main() {
    vec3 vDir = normalize(-viewPos);
    vec3 n = normalize(viewNorm);
    float ndv = clamp(abs(dot(n, vDir)), 0.0, 1.0);
    float fresnel = pow(max(0.0, 1.0 - ndv), 2.2);

    // Procedural overlapping dragon-scale relief + screen-space bump lighting
    float scaleH = dragonScalePattern(texCoord0);
    float scaleBump = clamp(0.82 + 0.38 * scaleH - dFdx(scaleH) * 1.6 + dFdy(scaleH) * 1.6, 0.55, 1.35);

    // High-voltage domain-warped plasma filaments coursing down the dark thunderhead armor
    vec2 uv = vec2(texCoord0.x * 11.5 - Time * 6.4, texCoord0.y * 5.0 + Seed * 0.17);
    float warp = fbm4(uv * 1.5);
    float stream1 = 1.0 - smoothstep(0.010, 0.115, abs(fbm4(uv + vec2(warp * 1.8, -warp * 1.2)) - 0.50));
    float stream2 = 1.0 - smoothstep(0.008, 0.085, abs(fbm4(uv * 2.4 - vec2(Time * 3.9, warp * 2.1)) - 0.50));
    float crackle = 0.72 + 0.28 * sin(Time * 26.0 + texCoord0.x * 18.0 + warp * 9.5);
    float scaleSeamGlow = pow(1.0 - scaleH, 2.2) * (0.28 + 0.72 * stream1);

    // Deep storm-obsidian indigo body contrasting sharply with blazing electric violet-white filaments
    vec3 stormCore = vec3(0.015, 0.036, 0.105) * scaleBump;
    vec3 ionizedViolet = vec3(0.26, 0.52, 1.00);
    vec3 arcWhite = vec3(0.96, 0.99, 1.00) * 1.65;

    float arcMask = clamp(stream1 * 0.85 + stream2 * 0.65 + scaleSeamGlow * 0.50, 0.0, 1.0);
    vec3 col = mix(stormCore, ionizedViolet, clamp(fresnel * 0.85 + arcMask * 0.52, 0.0, 1.0));
    col = mix(col, arcWhite, clamp((pow(fresnel, 1.45) * 0.78 + pow(arcMask, 1.35) * 0.92) * crackle, 0.0, 1.0));
    col *= mix(vec3(0.94, 0.97, 1.0), vertexColor.rgb * 1.15, 0.45);

    float alpha = clamp(vertexColor.a * (0.90 + fresnel * 0.10), 0.0, 1.0);
    if (alpha < 0.02) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
