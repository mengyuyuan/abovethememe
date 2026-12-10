#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float CubeHalfSize;
uniform float Time;
uniform vec4 Impact0;
uniform vec4 Impact1;
uniform vec4 Impact2;
uniform vec4 Impact3;
uniform vec2 Resolution;

in vec2 texCoord0;
in vec3 cubeLocalPos;
in vec3 camLocalPos;
in vec3 faceNormal;
in float baseAlpha;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float crystalNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}

float evalImpact(vec3 localPos, vec4 imp, out vec2 impShift) {
    impShift = vec2(0.0);
    if (imp.w >= 0.999) {
        return 0.0;
    }
    vec3 dVec = localPos - imp.xyz;
    float dist = length(dVec);
    float ringR = mix(0.14, max(2.4, CubeHalfSize * 1.45), imp.w);
    float rDiff = (dist - ringR) * 5.2;
    float ring = exp(-(rDiff * rDiff)) * (1.0 - imp.w);
    float rippleWave = sin((dist - ringR) * 18.0);
    float innerFade = smoothstep(ringR + 0.55, 0.0, dist) * (1.0 - imp.w) * 0.58 * (0.5 + 0.5 * rippleWave);
    float val = clamp(ring * 1.15 + innerFade, 0.0, 1.0);
    vec2 rawDir = vec2(dVec.x + dVec.z * 0.5, dVec.y);
    vec2 dir2 = length(rawDir) > 0.001 ? normalize(rawDir) : vec2(0.0, 1.0);
    impShift = dir2 * (ring * 0.024 + innerFade * 0.015 * rippleWave);
    return val;
}

void main() {
    vec3 localPos = cubeLocalPos;
    vec3 viewDir = normalize(camLocalPos - localPos);
    float ndv = clamp(abs(dot(normalize(faceNormal), viewDir)), 0.0, 1.0);
    float fresnel = pow(max(0.0, 1.0 - ndv), 2.8);

    // Hairline precision beveled spacetime prism rim (ZERO gamey 8x8 digital checkerboard!)
    float edgeDist = min(min(texCoord0.x, 1.0 - texCoord0.x), min(texCoord0.y, 1.0 - texCoord0.y));
    float frameGlow = 1.0 - smoothstep(0.0, 0.012, edgeDist);
    float innerRim = 1.0 - smoothstep(0.010, 0.038, edgeDist);

    // Subtle organic interference caustics revealed strictly at grazing Fresnel angles & impact ripples
    float cA = crystalNoise(texCoord0 * 6.5 + vec2(Time * 0.09, -Time * 0.07));
    float cB = crystalNoise(texCoord0 * 11.5 - vec2(Time * 0.08, Time * 0.11));
    float causticSheen = pow(clamp(1.0 - abs(cA - cB) * 3.8, 0.0, 1.0), 2.5);

    vec2 impShift0, impShift1, impShift2, impShift3;
    float i0 = evalImpact(localPos, Impact0, impShift0);
    float i1 = evalImpact(localPos, Impact1, impShift1);
    float i2 = evalImpact(localPos, Impact2, impShift2);
    float i3 = evalImpact(localPos, Impact3, impShift3);
    float impact = max(max(i0, i1), max(i2, i3));

    // Crystal-clear live screen-space optical refraction over scene snapshot (Sampler0)
    vec2 res = max(Resolution, vec2(1.0));
    vec2 screenUv = gl_FragCoord.xy / res;
    float gx = cA - 0.5;
    float gy = cB - 0.5;
    vec2 prismShift = vec2(faceNormal.x + faceNormal.z * 0.6, faceNormal.y) * (0.0028 + fresnel * 0.011)
                    + vec2(gx, gy) * (0.0018 + fresnel * 0.0045)
                    + impShift0 + impShift1 + impShift2 + impShift3;
    vec2 refrUv = clamp(screenUv + prismShift, vec2(0.002), vec2(0.998));

    // Crisp chromatic dispersion along grazing angles, bevel edges & impact ripples
    float ca = (0.0008 + fresnel * 0.0042 + frameGlow * 0.0032 + impact * 0.0065);
    float rC = texture(Sampler0, clamp(refrUv + vec2(ca, 0.0), vec2(0.001), vec2(0.999))).r;
    float gC = texture(Sampler0, refrUv).g;
    float bC = texture(Sampler0, clamp(refrUv - vec2(ca, 0.0), vec2(0.001), vec2(0.999))).b;
    vec3 refractedScene = vec3(rC, gC, bC);

    // Optical glass interior (sharp & distortion-clear) -> silver-violet Fresnel prism reflection -> impact shockwave
    vec3 glassTint = refractedScene * mix(vec3(0.95, 0.97, 1.0), vec3(0.68, 0.72, 0.88), fresnel);
    vec3 prismSilver = vec3(0.86, 0.88, 1.00);
    vec3 impactViolet = vec3(0.92, 0.86, 1.00);

    float rimMix = clamp(frameGlow * 0.94 + fresnel * 0.42 + innerRim * 0.16 + causticSheen * (fresnel * 0.36 + impact * 0.48), 0.0, 1.0);
    vec3 col = mix(glassTint, prismSilver, rimMix);
    col = mix(col, impactViolet * 1.18, clamp(impact * 0.90, 0.0, 1.0));

    float alpha = clamp(mix(0.42, 0.94, clamp(fresnel * 0.75 + frameGlow + impact, 0.0, 1.0)) * baseAlpha, 0.0, 0.96);
    fragColor = vec4(col, alpha) * ColorModulator;
}
