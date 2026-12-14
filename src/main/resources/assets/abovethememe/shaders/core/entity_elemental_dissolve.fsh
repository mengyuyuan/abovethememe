#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float Mode;
uniform float Progress;
uniform float Time;
uniform float Seed;
uniform float LayerPass;
uniform vec3 EntityBounds;

in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec3 localPos;
in vec3 viewNormal;
in float diffuseShade;
in float windOnset;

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
    float x00 = mix(n000, n100, f.x);
    float x10 = mix(n010, n110, f.x);
    float x01 = mix(n001, n101, f.x);
    float x11 = mix(n011, n111, f.x);
    return mix(mix(x00, x10, f.y), mix(x01, x11, f.y), f.z);
}

float fbm3(vec3 p) {
    return 0.62 * noise3(p) + 0.28 * noise3(p * 2.13 + 7.1) + 0.10 * noise3(p * 4.37 - 3.4);
}

float voronoi3(vec3 p) {
    vec3 g = floor(p);
    vec3 f = fract(p);
    float m1 = 8.0;
    float m2 = 8.0;
    for (int z = -1; z <= 1; z++) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec3 o = vec3(float(x), float(y), float(z));
                vec3 c = g + o;
                vec3 pt = 0.2 + 0.6 * vec3(hash31(c), hash31(c + 13.1), hash31(c + 29.7));
                float d = length(o + pt - f);
                if (d < m1) {
                    m2 = m1;
                    m1 = d;
                } else if (d < m2) {
                    m2 = d;
                }
            }
        }
    }
    return m2 - m1;
}

float microBumpShade(float bumpHeight) {
    float dx = dFdx(bumpHeight);
    float dy = dFdy(bumpHeight);
    return clamp(1.0 - dx * 2.4 + dy * 2.4, 0.72, 1.24);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.05) {
        discard;
    }

    float bbW = max(0.35, EntityBounds.x);
    float bbH = max(0.55, EntityBounds.y);
    float normY = clamp(localPos.y / bbH, 0.0, 1.0);
    vec3 litBase = tex.rgb * vertexColor.rgb * lightMapColor.rgb * diffuseShade;
    vec3 nSeed = vec3(Seed * 0.37, Seed * 0.71, Seed * 1.13);

    // ---------- MODE 1: WIND (Skin -> Organic Cellular Striated Muscle -> Ivory Bone + Bump Relief) ----------
    if (abs(Mode - 1.0) < 0.25) {
        // Interpolate the same moving exposure grid as the shader-pack renderer.
        // A small tear along the original UVs keeps the seam attached through animation.
        float fiber = noise3(vec3(texCoord0 * vec2(312.0, 208.0), Seed));
        float skinThresh = windOnset + (fiber - .5) * .018;
        float fleshThresh = skinThresh + .269;
        float boneThresh = skinThresh + .53;

        if (LayerPass < 0.5) {
            if (Progress > skinThresh) {
                discard;
            }
            float edge = smoothstep(skinThresh - 0.027, skinThresh, Progress);
            float microTear = fbm3(localPos * 16.0 + nSeed);
            if (skinThresh>.6) {
                fragColor = vec4(litBase * (1.0-.40*edge),tex.a*vertexColor.a) * ColorModulator;
                return;
            }
            vec3 tornArtery = vec3(0.18, 0.014, 0.018) * diffuseShade;
            vec3 frayedSkin = mix(litBase, tornArtery, smoothstep(0.08, 0.78, edge) * (0.72 + 0.28 * microTear));
            float wetRim = smoothstep(0.68, 0.98, edge) * (0.55 + 0.45 * microTear);
            frayedSkin += vec3(0.45, 0.12, 0.14) * wetRim * 0.42 + vec3(0.86, 0.90, 0.94) * smoothstep(0.82, 1.0, edge) * 0.24;
            fragColor = vec4(frayedSkin, tex.a * vertexColor.a) * ColorModulator;
            return;
        } else {
            if (Progress <= skinThresh || Progress > boneThresh) {
                discard;
            }
            float shade = diffuseShade * (0.78 + 0.22 * abs(viewNormal.y));
            if (Progress < fleshThresh) {
                // Organic striated muscle bundles via anisotropic 3D fBM + deep recessed fascia & wet arterial specular
                float warpM = fbm3(localPos * 6.5 + nSeed) * 1.4;
                float grain = fbm3(vec3(localPos.x * 20.0 + warpM, localPos.y * 4.8, localPos.z * 20.0 - warpM) + nSeed);
                float striation = smoothstep(0.22, 0.82, grain);
                float fascia = 1.0 - smoothstep(0.015, 0.145, voronoi3(localPos * 11.5 + nSeed));
                float bump = microBumpShade(striation * 0.85 + fascia * 0.45);
                vec3 deepMuscle = vec3(0.14, 0.012, 0.016);
                vec3 brightMuscle = vec3(0.58, 0.048, 0.056);
                vec3 muscle = mix(deepMuscle, brightMuscle, striation);
                muscle = mix(muscle, vec3(0.76, 0.56, 0.52), fascia * 0.42);
                float fEdge = smoothstep(fleshThresh - 0.09, fleshThresh, Progress);
                muscle = mix(muscle, vec3(0.76, 0.69, 0.58), fEdge * 0.52);
                float wetGlint = pow(striation, 3.8) * 0.22 + pow(max(0.0, viewNormal.y), 3.0) * 0.06;
                fragColor = vec4(muscle * shade * bump * max(lightMapColor.rgb, vec3(0.45)) + vec3(wetGlint, wetGlint * 0.30, wetGlint * 0.28), 1.0) * ColorModulator;
                return;
            } else {
                // Organic aged ivory skeletal relief with sharp porous trabecular micro-bump
                float structNoise = fbm3(vec3(localPos.x * 10.5, localPos.y * 14.5, localPos.z * 10.5) + nSeed);
                float pore = smoothstep(0.28, 0.82, noise3(localPos * 22.0 + nSeed));
                float cavity = smoothstep(0.62, 0.90, 1.0 - structNoise);
                float bump = microBumpShade(structNoise * 0.85 + pore * 0.25);
                vec3 bone = mix(vec3(0.52, 0.48, 0.40), vec3(0.88, 0.84, 0.75), structNoise * 0.68 + pore * 0.32);
                bone *= (1.0 - cavity * 0.24);
                float bEdge = smoothstep(boneThresh - 0.08, boneThresh, Progress);
                bone += vec3(0.84, 0.88, 0.94) * bEdge * 0.26;
                fragColor = vec4(bone * shade * bump * max(lightMapColor.rgb, vec3(0.48)), 1.0 - bEdge * 0.48) * ColorModulator;
                return;
            }
        }
    }

    // ---------- MODE 2: FIRE (Chest Spark -> Blackbody Combustion Front -> Relief Blistered Charcoal) ----------
    if (abs(Mode - 2.0) < 0.25) {
        if (LayerPass > 0.5) {
            discard;
        }
        vec3 sparkOrigin = vec3(bbW * 0.36, bbH * 0.58, -bbW * 0.22);
        float radDist = length(localPos - sparkOrigin) / max(0.65, bbH * 0.78);
        float bNoise = fbm3(localPos * 4.8 + nSeed);
        float burnThresh = clamp(0.10 + radDist * 0.56 + bNoise * 0.30, 0.10, 0.96);
        if (Progress > burnThresh) {
            discard;
        }
        float distFront = burnThresh - Progress;
        if (Progress < 0.20 && radDist < 0.22) {
            float g = (1.0 - smoothstep(0.02, 0.22, radDist)) * smoothstep(0.02, 0.12, Progress);
            vec3 sparkCol = mix(litBase, vec3(1.0, 0.90, 0.56) * 1.65, g);
            fragColor = vec4(sparkCol, tex.a * vertexColor.a) * ColorModulator;
            return;
        }
        if (distFront < 0.095) {
            // Blistered relief matte soot charcoal + deep breathing ember fissures (ZERO honeycomb polygons!)
            float w = fbm3(localPos * 6.5 + nSeed);
            float ridge = 1.0 - smoothstep(0.012, 0.105, abs(fbm3(localPos * 11.5 + nSeed + w * 0.90) - 0.50));
            float blister = fbm3(localPos * 20.0 + nSeed);
            float bump = microBumpShade(blister - ridge * 0.65);
            float breath = 0.70 + 0.30 * sin(Time * 9.5 + localPos.y * 8.0);
            vec3 sootBase = vec3(0.024, 0.020, 0.022) * diffuseShade * bump;
            vec3 emberColor = mix(vec3(0.92, 0.24, 0.02), vec3(1.00, 0.84, 0.38), ridge * ridge) * 1.60 * breath;
            vec3 charCol = mix(sootBase, emberColor, ridge * 0.94);
            fragColor = vec4(charCol, tex.a * vertexColor.a) * ColorModulator;
            return;
        }
        if (distFront < 0.165) {
            float f = clamp((distFront - 0.095) / 0.070, 0.0, 1.0);
            vec3 flameCol = mix(vec3(1.0, 0.90, 0.56) * 1.65, vec3(0.88, 0.22, 0.02) * 1.35, f);
            fragColor = vec4(flameCol, tex.a * vertexColor.a) * ColorModulator;
            return;
        }
        float heat = smoothstep(burnThresh - 0.26, burnThresh - 0.165, Progress);
        vec3 warm = mix(litBase, litBase * vec3(1.18, 0.66, 0.40) + vec3(0.22, 0.045, 0.0), heat);
        fragColor = vec4(warm, tex.a * vertexColor.a) * ColorModulator;
        return;
    }

    // ---------- MODE 3: DEATH (Cold Stone-Ash Petrification with Micro-Fracture Relief + Gold/Ink Edge) ----------
    if (abs(Mode - 3.0) < 0.25) {
        if (LayerPass > 0.5) {
            discard;
        }
        float dNoise = fbm3(localPos * 4.4 + nSeed);
        float dThresh = clamp(0.06 + (1.0 - normY) * 0.54 + dNoise * 0.34, 0.06, 0.95);
        float p = clamp((Progress - 0.06) / 0.88, 0.0, 1.0);
        if (p > dThresh) {
            discard;
        }
        float lum = dot(litBase, vec3(0.299, 0.587, 0.114));
        float fracture = 1.0 - smoothstep(0.008, 0.075, voronoi3(localPos * 12.5 + nSeed));
        float ashGrain = fbm3(localPos * 16.0 + nSeed);
        float bump = microBumpShade(ashGrain - fracture * 0.55);
        vec3 deadCol = mix(litBase, vec3(lum * 0.46, lum * 0.44, lum * 0.43) * bump, clamp(Progress * 1.40, 0.0, 0.96));
        deadCol *= 1.0 - fracture * 0.52 * smoothstep(0.16, 0.70, Progress);
        deadCol += vec3(0.88, 0.80, 0.54) * fracture * smoothstep(0.35, 0.75, Progress) * 0.26;
        float front = smoothstep(dThresh - 0.14, dThresh, p);
        vec3 rimCol = mix(deadCol, vec3(0.66, 0.63, 0.56) * (0.67 + ashGrain * 0.53), smoothstep(0.18, 0.64, front));
        rimCol = mix(rimCol, vec3(0.018, 0.016, 0.022), smoothstep(0.68, 1.0, front));
        fragColor = vec4(rimCol, tex.a * vertexColor.a) * ColorModulator;
        return;
    }

    // ---------- MODE 4: LIFE (Warm Backlit Golden-Emerald Chlorophyll Emergence Matrix) ----------
    float gFront = Progress * 1.24;
    float localH = normY + (fbm3(localPos * 4.2 + nSeed) - 0.5) * 0.22;
    if (LayerPass < 0.5) {
        if (localH > gFront) {
            discard;
        }
        float seam = 1.0 - smoothstep(0.0, 0.17, gFront - localH);
        vec3 subSurface = vec3(0.84, 0.96, 0.72) * (0.85 + 0.35 * diffuseShade);
        vec3 col = mix(litBase, subSurface, seam * 0.84);
        fragColor = vec4(col, tex.a * vertexColor.a) * ColorModulator;
    } else {
        if (localH < gFront - 0.14 || localH > gFront + 0.28) {
            discard;
        }
        float vDist = voronoi3(localPos * 8.5 + nSeed);
        float vein = 1.0 - smoothstep(0.012, 0.175, vDist);
        float bump = microBumpShade(vein);
        float band = 1.0 - abs(localH - (gFront + 0.07)) / 0.21;
        float alpha = clamp((vein * 0.86 + 0.14) * band, 0.0, 0.90);
        if (alpha < 0.04) {
            discard;
        }
        vec3 veinCol = mix(vec3(0.14, 0.52, 0.32), vec3(0.84, 0.96, 0.72) * 1.18, vein) * bump * max(diffuseShade, 0.72);
        fragColor = vec4(veinCol, alpha) * ColorModulator;
    }
}
