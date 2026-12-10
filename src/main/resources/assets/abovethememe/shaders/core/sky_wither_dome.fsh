#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Progress;
uniform float Seed;

in vec2 texCoord0;
in vec3 sphereDir;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float voronoiSky(vec3 p, out float cellId) {
    vec3 g = floor(p);
    vec3 f = fract(p);
    float m1 = 8.0;
    float m2 = 8.0;
    float bestId = 0.0;
    for (int z = -1; z <= 1; z++) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec3 o = vec3(float(x), float(y), float(z));
                vec3 c = g + o;
                vec3 pt = 0.18 + 0.64 * vec3(hash31(c), hash31(c + 13.7), hash31(c + 27.3));
                float d = length(o + pt - f);
                if (d < m1) {
                    m2 = m1;
                    m1 = d;
                    bestId = hash31(c + 41.1);
                } else if (d < m2) {
                    m2 = d;
                }
            }
        }
    }
    cellId = bestId;
    return m2 - m1;
}

void main() {
    float p = clamp(Progress, 0.0, 1.0);
    float fadeIn = smoothstep(0.0, 0.12, p);
    float fadeOut = 1.0 - smoothstep(0.84, 1.0, p);
    float env = fadeIn * fadeOut;
    if (env <= 0.005) {
        discard;
    }

    vec3 dir = normalize(sphereDir);
    float elev = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);

    // Organic domain warp so celestial dome cracks like shattered porcelain & burning painted silk
    vec3 warp = vec3(
        noise3(dir * 5.0 + vec3(Seed * 0.11)),
        noise3(dir * 5.0 + vec3(19.3, Seed * 0.17, 7.1)),
        noise3(dir * 5.0 + vec3(3.7, 29.1, Seed * 0.23))
    ) - 0.5;
    vec3 warpedDir = dir + warp * 0.22;

    float cellId = 0.0;
    float subCellId = 0.0;
    float crackEdge = voronoiSky(warpedDir * 5.6 + vec3(Seed * 0.17), cellId);
    float fineCrack = voronoiSky(warpedDir * 14.5 - vec3(Seed * 0.31), subCellId);

    // Zenith burns & peels outward toward the horizon like a charred ink-and-gold scroll
    float scrollEdgeNoise = (noise3(dir * 9.0 + vec3(Time * 0.06)) - 0.5) * 0.18;
    float peelWave = smoothstep(0.08, 0.76, p) * 1.26 - (1.0 - elev) * 0.56 - cellId * 0.38 + scrollEdgeNoise;
    float crackGlow = (1.0 - smoothstep(0.0, 0.105, crackEdge)) * smoothstep(0.04, 0.22, p);
    float subWeb = (1.0 - smoothstep(0.0, 0.050, fineCrack)) * 0.70 * smoothstep(0.08, 0.30, p);

    // Withered parchment-slate sky plates vs abyssal ink-void depth + burnt scroll ember lip
    float smokeTex = noise3(dir * 7.5 + vec3(Time * 0.05, -Time * 0.08, 0.0));
    vec3 ashSky = mix(vec3(0.16, 0.15, 0.145), vec3(0.048, 0.046, 0.048), smoothstep(0.12, 0.52, p) * (0.75 + 0.25 * smokeTex));
    vec3 voidBlack = vec3(0.004, 0.004, 0.008) + vec3(0.012, 0.010, 0.018) * smokeTex;
    vec3 goldVein = vec3(0.94, 0.80, 0.50);
    vec3 burnEmber = vec3(1.00, 0.56, 0.22);
    vec3 inkCrack = vec3(0.010, 0.008, 0.012);

    float peeled = smoothstep(0.01, 0.12, peelWave);
    float burnLip = smoothstep(-0.08, 0.02, peelWave) * (1.0 - smoothstep(0.02, 0.14, peelWave));
    float sootVeil = smoothstep(-0.18, 0.01, peelWave) * (1.0 - peeled) * (0.4 + 0.6 * smokeTex);
    float visMask = clamp(max(peeled, max(crackGlow, max(subWeb, max(burnLip, sootVeil * 0.65)))), 0.0, 1.0);
    if (visMask <= 0.01) {
        discard;
    }

    vec3 col = mix(ashSky, voidBlack, peeled);
    col = mix(col, inkCrack, clamp((crackGlow * 0.88 + sootVeil * 0.55) * (1.0 - peeled), 0.0, 1.0));
    col = mix(col, goldVein, clamp(crackGlow * 0.62 + subWeb * 0.48, 0.0, 1.0));
    col = mix(col, mix(goldVein, burnEmber, 0.45) * 1.25, clamp(burnLip * 0.96, 0.0, 1.0));

    // Dying pale-gold embers & abyssal dust stars in peeled void
    float starHash = hash31(floor(dir * 145.0));
    if (starHash > 0.990 && peeled > 0.60) {
        col += vec3(0.82, 0.74, 0.56) * (0.45 + 0.55 * sin(Time * 5.0 + starHash * 40.0)) * peeled;
    }

    float horizonFade = smoothstep(0.04, 0.28, elev);
    float alpha = clamp(visMask * env * horizonFade, 0.0, 1.0);
    fragColor = vec4(col, alpha) * ColorModulator;
}
