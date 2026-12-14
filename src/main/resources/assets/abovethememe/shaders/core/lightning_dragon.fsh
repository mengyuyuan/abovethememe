#version 150

uniform vec4 ColorModulator;
uniform float Charge;

in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    // Gaussian filament and ionized air. Integrate thin forks over the pixel footprint.
    float d = abs(texCoord0.y * 2.0 - 1.0);
    float radius = .108 + .029 * Charge;
    float filterWidth = min(.52, .38 * fwidth(d));
    float sigma = sqrt(radius * radius + filterWidth * filterWidth);
    float core = exp(-d*d/(sigma*sigma)) * radius/sigma;
    float halo = .66 * exp(-d*d*11.0) + .19 * exp(-d*d*3.8);
    vec3 light = core * vec3(1.12, 1.22, 1.42) + vertexColor.rgb * halo;
    fragColor = vec4(light, vertexColor.a) * ColorModulator;
}
