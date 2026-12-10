#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float Time;
uniform float SubmergeProgress;
uniform float WaterLevel;
uniform float RefractionStrength;
uniform float ChromaticStrength;
uniform float CausticIntensity;
uniform vec2 Resolution;

in vec2 texCoord0;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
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

float fbm(vec2 p) {
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        s += a * vnoise(p);
        p *= 2.07;
        a *= 0.5;
    }
    return s;
}

float voronoiCaustic(vec2 uv) {
    vec2 g = floor(uv);
    vec2 f = fract(uv);
    float min1 = 8.0;
    float min2 = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y));
            vec2 cell = g + off;
            vec2 pt = 0.20 + 0.60 * vec2(hash21(cell), hash21(cell + vec2(17.3, 31.7)));
            vec2 diff = off + pt - f;
            float d = length(diff);
            if (d < min1) {
                min2 = min1;
                min1 = d;
            } else if (d < min2) {
                min2 = d;
            }
        }
    }
    return 1.0 - smoothstep(0.008, 0.18, min2 - min1);
}

void main() {
    float aspect = Resolution.x / max(1.0, Resolution.y);
    vec2 uv = texCoord0;
    vec2 centered = uv - 0.5;
    float radial = length(centered);

    float wave = sin(uv.x * 11.0 + Time * 5.2) * 0.024
               + cos(uv.x * 19.0 - Time * 3.8) * 0.012
               + (fbm(vec2(uv.x * 6.0 + Time * 0.7, Time * 0.9)) - 0.5) * 0.032;
    float waveY = WaterLevel + wave * clamp(1.0 - abs(WaterLevel - 0.5) * 0.4, 0.2, 1.0);
    float distBelow = waveY - uv.y;
    float underMask = smoothstep(-0.014, 0.026, distBelow);

    // Underwater fluid refraction & edge chromatic aberration
    float rAmt = RefractionStrength * (0.45 + 0.55 * SubmergeProgress) * underMask;
    vec2 refractVec = vec2(
        fbm(vec2(uv.x * aspect * 4.5 + Time * 0.8, uv.y * 4.5 - Time * 0.5)) - 0.5,
        fbm(vec2(uv.x * aspect * 4.5 - Time * 0.6, uv.y * 4.5 + Time * 0.9)) - 0.5
    );
    vec2 rUv = clamp(uv + refractVec * rAmt, vec2(0.002), vec2(0.998));

    float ca = ChromaticStrength * (0.35 + 1.25 * radial) * underMask;
    vec2 caDir = radial > 0.001 ? normalize(centered) * ca : vec2(0.0);
    float colR = texture(Sampler0, clamp(rUv + caDir, vec2(0.001), vec2(0.999))).r;
    float colG = texture(Sampler0, rUv).g;
    float colB = texture(Sampler0, clamp(rUv - caDir, vec2(0.001), vec2(0.999))).b;
    vec3 sceneCol = vec3(colR, colG, colB);

    // Beer-Lambert oceanic spectral absorption
    float absorbDepth = clamp(underMask * mix(0.32, 0.92, SubmergeProgress) + max(0.0, distBelow) * 0.28, 0.0, 1.0);
    vec3 beerCoeff = exp(-vec3(3.15, 1.15, 0.54) * absorbDepth * 1.42);
    vec3 abyssFloor = vec3(0.003, 0.024, 0.058);
    vec3 col = mix(sceneCol, sceneCol * beerCoeff + abyssFloor * (1.0 - beerCoeff.b * 0.78), underMask * mix(0.46, 0.82, SubmergeProgress));

    // Downwelling volumetric ocean god-rays from surface above
    vec2 rayUv = vec2((uv.x - 0.5) * aspect * (1.4 - uv.y * 0.45) + Time * 0.06, Time * 0.12);
    float godRay = pow(smoothstep(0.36, 0.82, fbm(vec2(rayUv.x * 3.8, rayUv.y))), 2.2);
    col += vec3(0.24, 0.56, 0.72) * godRay * 0.22 * underMask * smoothstep(0.22, 0.98, uv.y) * SubmergeProgress;

    // Dual-layer Voronoi surface caustics near upper viewport
    vec2 cUv1 = vec2(uv.x * aspect, uv.y) * 5.6 + vec2(Time * 0.20, -Time * 0.16);
    vec2 cUv2 = vec2(uv.x * aspect, uv.y) * 8.2 + vec2(-Time * 0.16, Time * 0.22);
    float caus = (voronoiCaustic(cUv1) * 0.62 + voronoiCaustic(cUv2) * 0.48);
    col += vec3(0.42, 0.72, 0.84) * (caus * CausticIntensity * 0.42 * underMask * smoothstep(0.36, 1.0, uv.y));

    // Optical micro-bubbles & drifting marine snow specks
    float bubbleSpec = 0.0;
    float scale = 20.0;
    vec2 bUv = vec2(uv.x * aspect * scale, (uv.y - Time * 0.22) * scale);
    vec2 bg = floor(bUv);
    vec2 bf = fract(bUv) - 0.5;
    float id = hash21(bg + 19.7);
    if (id > 0.88) {
        vec2 off = (vec2(hash21(bg * 2.3), hash21(bg * 3.7)) - 0.5) * 0.52;
        bf -= off;
        bf.x += sin(Time * 3.2 + id * 20.0) * 0.06;
        float r = 0.032 + 0.042 * fract(id * 17.3);
        float d = length(bf);
        float rim = smoothstep(r * 0.55, r * 0.95, d) * (1.0 - smoothstep(r * 0.95, r * 1.15, d));
        float glint = 1.0 - smoothstep(0.0, r * 0.35, length(bf - vec2(-r * 0.35, r * 0.35)));
        bubbleSpec += (rim * 0.36 + glint * 0.65) * underMask;
    }
    col += vec3(0.76, 0.88, 0.95) * clamp(bubbleSpec, 0.0, 0.30) * (0.35 + 0.65 * SubmergeProgress);

    // Turbulent waterline meniscus with aerated foam band and crisp silver specular crest
    float meniscusTurb = fbm(vec2(uv.x * 18.0 + Time * 2.6, Time * 1.9));
    float cDist = (distBelow + (meniscusTurb - 0.5) * 0.010) * 78.0;
    float fDist = (distBelow - 0.002) * 115.0;
    float sDist = (distBelow - 0.003) * 160.0;
    float crestBand = exp(-(cDist * cDist));
    float foamCap = smoothstep(0.48, 0.86, meniscusTurb) * exp(-(fDist * fDist));
    float specRim = exp(-(sDist * sDist));
    col = mix(col, vec3(0.018, 0.088, 0.155), crestBand * 0.78 * clamp(WaterLevel * 2.0, 0.0, 1.0));
    col += (vec3(0.86, 0.95, 0.99) * specRim * (0.60 + 0.40 * meniscusTurb) + vec3(0.74, 0.88, 0.94) * foamCap * 0.45)
            * clamp(WaterLevel * 2.0, 0.0, 1.0);

    // Abyssal edge vignette
    float vig = smoothstep(0.26, 0.92, radial) * underMask;
    col = mix(col, vec3(0.003, 0.018, 0.044), vig * 0.68 * SubmergeProgress);

    fragColor = vec4(col, 1.0) * ColorModulator;
}
