#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Progress;
uniform float Seed;
uniform vec3 StormDir;

in vec2 texCoord0;
in vec3 sphereDir;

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
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm5(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 5; i++) {
        s += a * vnoise(p);
        p = rot * p * 2.08 + vec2(7.3, -4.1);
        a *= 0.5;
    }
    return s;
}

void main() {
    float p = clamp(Progress, 0.0, 1.0);
    float env = smoothstep(0.0, 0.14, p) * (1.0 - smoothstep(0.74, 1.0, p));
    if (env <= 0.005) discard;

    vec3 dir = normalize(sphereDir);
    if (dir.y < -0.02) discard;

    vec3 centerDir = length(StormDir) > 0.001 ? normalize(StormDir) : vec3(0.0, 1.0, 0.0);
    float focus = dot(dir, centerDir);
    float canopyMask = smoothstep(-0.10, 0.65, focus) * smoothstep(0.0, 0.24, dir.y);
    if (canopyMask <= 0.005) discard;

    // Project sphere onto overhead billowing cumulonimbus supercell coordinates
    vec2 cloudUv = dir.xz / max(0.28, dir.y + 0.34);
    vec2 flow = vec2(Time * 0.085, Time * 0.042) + vec2(Seed * 0.19, Seed * 0.37);
    float swirl = atan(cloudUv.y - centerDir.z, cloudUv.x - centerDir.x);
    vec2 warpBase = vec2(cos(swirl), sin(swirl)) * fbm5(cloudUv * 2.1 + flow);
    vec2 warpedUv = cloudUv * 1.48 + flow + 0.28 * warpBase;

    float h0 = fbm5(warpedUv);
    float hDetail = fbm5(warpedUv * 2.4 - flow * 1.3);
    float anvilMass = h0 * 0.72 + hDetail * 0.28;
    float hTowardEye = fbm5(warpedUv + (centerDir.xz - cloudUv * 0.12) * 0.09);
    float slope = (hTowardEye - h0) * 3.4;

    float density = smoothstep(0.30, 0.74, anvilMass * canopyMask + focus * 0.30);
    if (density <= 0.01) discard;

    // Brooding thunderhead underbelly + Beer-Lambert occlusion + silver-indigo anvil rim scattering
    vec3 belly = vec3(0.018, 0.022, 0.036);
    vec3 midCloud = vec3(0.072, 0.086, 0.124);
    vec3 rimSilver = vec3(0.38, 0.48, 0.66);
    vec3 col = mix(belly, midCloud, smoothstep(0.32, 0.80, anvilMass));
    col = mix(col, rimSilver, clamp(slope * 0.72 + (1.0 - density) * 0.30, 0.0, 0.70));

    // Branching ridged internal sheet-lightning veins illuminating supercell pockets from within
    float cell = vnoise(warpedUv * 2.8 + floor(Time * 11.5) * 3.7);
    float strobe = pow(max(0.0, sin(Time * 24.0 + cell * 19.0)), 6.0) * smoothstep(0.52, 0.90, cell);
    float veinRidge = 1.0 - smoothstep(0.010, 0.090, abs(fbm5(warpedUv * 3.4 + vec2(floor(Time * 9.0) * 1.7)) - 0.50));
    float pocket = smoothstep(0.46, 0.84, anvilMass) * strobe;
    col += vec3(0.66, 0.82, 1.0) * pocket * 1.35 + vec3(0.92, 0.96, 1.0) * veinRidge * pocket * 2.15;

    float alpha = clamp(density * 0.94 * env * canopyMask, 0.0, 0.96);
    fragColor = vec4(col, alpha) * ColorModulator;
}
