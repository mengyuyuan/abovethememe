#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float RiftTime;
uniform float OpenProgress;
uniform float HitFlash;
uniform float HoverGlow;
uniform vec2 ParallaxOffset;
uniform float ViewportAspect;
uniform float PortalAspect;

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
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        v += a * vnoise(p);
        p = p * 2.03 + vec2(17.1, 31.7);
        a *= 0.5;
    }
    return v;
}

float riftSdf(vec2 p, float t, float openP) {
    float ySpan = max(0.08, openP);
    float yn = p.y / ySpan;
    float env = pow(max(0.0, 1.0 - clamp(yn * yn, 0.0, 1.0)), 0.72);
    float spine = (0.075 * sin(p.y * 3.8 + t * 1.35) + 0.032 * cos(p.y * 7.6 - t * 2.15)) * env;
    float n1 = fbm(vec2(p.y * 4.4, t * 0.55));
    float n2 = fbm(vec2(p.y * 11.2 - t * 1.25, p.x * 2.8 + 4.1));
    float fracture = (n1 - 0.5) * 0.22 + (n2 - 0.5) * 0.10;
    float halfW = max(0.0, (0.42 * env + fracture * env)) * (0.28 + 0.72 * openP);
    float dx = abs(p.x - spine) - halfW;
    float dy = abs(p.y) - 0.84 * ySpan;
    return (dy > 0.0) ? length(vec2(max(0.0, dx), dy)) : dx;
}

void main() {
    vec2 p = (texCoord0 - 0.5) * 2.0;
    float d = riftSdf(p, RiftTime, OpenProgress);

    if (d <= 0.0) {
        float vSpan = 0.76;
        float uSpan = clamp(vSpan * (PortalAspect / max(0.25, ViewportAspect)), 0.16, 0.88);
        vec2 baseUv = vec2(
            0.5 + (texCoord0.x - 0.5) * uSpan + ParallaxOffset.x,
            1.0 - (0.5 + (texCoord0.y - 0.5) * vSpan + ParallaxOffset.y)
        );

        float edgeFactor = exp(d * 18.0);
        vec2 radialDir = normalize(p + vec2(0.0001, 0.0001));
        float lensPush = edgeFactor * 0.022;
        float ripple = sin(length(p) * 26.0 - RiftTime * 16.0) * HitFlash * 0.022;
        vec2 distortedUv = baseUv - radialDir * (lensPush + ripple);

        float chroma = 0.006 * edgeFactor + 0.016 * HitFlash;
        vec2 rUv = clamp(distortedUv + radialDir * chroma, vec2(0.01), vec2(0.99));
        vec2 gUv = clamp(distortedUv, vec2(0.01), vec2(0.99));
        vec2 bUv = clamp(distortedUv - radialDir * chroma, vec2(0.01), vec2(0.99));

        vec3 worldCol = vec3(
            texture(Sampler0, rUv).r,
            texture(Sampler0, gUv).g,
            texture(Sampler0, bUv).b
        );

        float vignette = smoothstep(0.0, -0.18, d);
        worldCol *= mix(0.84, 1.0, vignette);
        vec3 innerRim = mix(vec3(0.32, 0.92, 1.0), vec3(1.0, 0.45, 0.88), HitFlash);
        worldCol += innerRim * (edgeFactor * (0.42 + 0.45 * HitFlash + 0.20 * HoverGlow));
        fragColor = vec4(worldCol, 1.0) * ColorModulator;
        return;
    }

    float flow = fbm(vec2(p.x * 5.2, p.y * 6.0 - RiftTime * 1.9));
    float sparkNoise = vnoise(vec2(p.y * 18.0 - RiftTime * 4.5, p.x * 12.0));

    float darkContrast = exp(-d * 11.0);
    float razorWhite = exp(-d * 62.0);
    float cyanPlasma = exp(-d * 18.0) * (0.72 + 0.48 * flow);
    float violetHalo = exp(-d * 7.8) * (0.65 + 0.35 * sparkNoise);

    vec3 darkCol = vec3(0.03, 0.02, 0.07);
    vec3 cyanCol = mix(vec3(0.28, 0.92, 1.0), vec3(1.0, 0.55, 0.90), HitFlash * 0.85);
    vec3 violetCol = mix(vec3(0.55, 0.22, 0.98), vec3(1.0, 0.28, 0.58), HitFlash);

    vec3 glowCol = darkCol * darkContrast * 0.85
                 + violetCol * violetHalo * (0.95 + 0.35 * HoverGlow)
                 + cyanCol * cyanPlasma * (1.15 + 0.40 * HoverGlow)
                 + vec3(1.0, 0.99, 1.0) * razorWhite * 1.35;

    float alpha = clamp(darkContrast * 0.55 + violetHalo * 0.72 + cyanPlasma * 0.92 + razorWhite, 0.0, 1.0);
    float boxEdge = smoothstep(1.0, 0.78, max(abs(p.x), abs(p.y)));
    alpha *= boxEdge;
    if (alpha < 0.004) {
        discard;
    }
    fragColor = vec4(glowCol, alpha) * ColorModulator;
}
