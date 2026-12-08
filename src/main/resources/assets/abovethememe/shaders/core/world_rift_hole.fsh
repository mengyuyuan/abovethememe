#version 150

uniform float RiftTime;
uniform float OpenProgress;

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
    if (d > 0.0) {
        discard;
    }
    // Written with opaque blend mode -> punches exact RGBA(0,0,0,0) desktop hole
    fragColor = vec4(0.0, 0.0, 0.0, 0.0);
}
