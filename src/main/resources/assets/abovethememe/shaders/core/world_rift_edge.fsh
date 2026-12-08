#version 150

uniform vec4 ColorModulator;
uniform float RiftTime;
uniform float OpenProgress;
uniform float IsPortal;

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

    if (IsPortal > 0.5 && d < -0.015) {
        discard;
    }

    if (IsPortal <= 0.5 && d < 0.0) {
        float swirl = fbm(vec2(p.x * 5.0 + RiftTime * 0.7, p.y * 5.0 - RiftTime * 1.2));
        float stars = smoothstep(0.84, 0.96, vnoise(p * 24.0 + RiftTime * 0.5));
        float edgeGlow = exp(d * 14.0);
        vec3 voidCol = mix(vec3(0.03, 0.01, 0.08), vec3(0.24, 0.08, 0.52), swirl * 0.8)
                     + vec3(0.65, 0.92, 1.0) * (stars * 0.65 + edgeGlow * 0.75);
        fragColor = vec4(voidCol, 0.96) * ColorModulator;
        return;
    }

    float absD = max(0.0, d);
    float flow = fbm(vec2(p.x * 5.2, p.y * 6.0 - RiftTime * 1.9));
    float sparks = vnoise(vec2(p.y * 18.0 - RiftTime * 4.5, p.x * 12.0));

    float darkContrast = exp(-absD * 10.5);
    float razorWhite = exp(-absD * 58.0);
    float cyanPlasma = exp(-absD * 16.5) * (0.72 + 0.48 * flow);
    float violetHalo = exp(-absD * 7.2) * (0.65 + 0.35 * sparks);

    // Subtle opening shockwave when first sliced open
    float wave = 0.0;
    if (OpenProgress < 0.98) {
        float radius = 0.25 + OpenProgress * 0.75;
        float distRing = abs(length(p) - radius);
        wave = exp(-distRing * 28.0) * (1.0 - OpenProgress);
    }

    vec3 darkCol = vec3(0.03, 0.02, 0.07);
    vec3 midCol = IsPortal > 0.5 ? vec3(0.26, 0.92, 1.0) : vec3(0.75, 0.38, 1.0);
    vec3 outerCol = IsPortal > 0.5 ? vec3(0.55, 0.22, 0.98) : vec3(0.45, 0.14, 0.85);

    vec3 glowCol = darkCol * darkContrast * 0.82
                 + outerCol * violetHalo * 0.95
                 + midCol * (cyanPlasma * 1.15 + wave * 1.1)
                 + vec3(1.0, 0.99, 1.0) * (razorWhite * 1.35 + wave * 0.8);

    float alpha = clamp(darkContrast * 0.50 + violetHalo * 0.70 + cyanPlasma * 0.92 + razorWhite + wave, 0.0, 1.0);
    float boxEdge = smoothstep(1.0, 0.76, max(abs(p.x), abs(p.y)));
    alpha *= boxEdge;
    if (alpha < 0.004) {
        discard;
    }
    fragColor = vec4(glowCol, alpha) * ColorModulator;
}
