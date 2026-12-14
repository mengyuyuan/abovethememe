#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 InvEntityMat;
uniform float Mode;
uniform float LayerPass;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 texCoord0;
out vec3 localPos;
out vec3 viewNormal;
out float diffuseShade;
out float surfaceOnset;

void main() {
    vec3 n = length(Normal) > 0.0001 ? normalize(Normal) : vec3(0.0, 1.0, 0.0);
    vec3 pos = Position;
    if (abs(Mode - 1.0) < 0.25 && LayerPass > 0.5) {
        pos -= n * 0.0075;
    } else if (abs(Mode - 4.0) < 0.25 && LayerPass > 0.5) {
        pos += n * 0.016;
    }
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    localPos = (InvEntityMat * vec4(Position, 1.0)).xyz;
    surfaceOnset = float(UV1.x) / 30000.0;
    vertexColor = Color;
    texCoord0 = UV0;
    lightMapColor = texelFetch(Sampler2, clamp(UV2 / 16, ivec2(0), ivec2(15)), 0);
    viewNormal = n;

    vec3 l0 = length(Light0_Direction) > 0.001 ? normalize(Light0_Direction) : normalize(vec3(0.2, 1.0, -0.7));
    vec3 l1 = length(Light1_Direction) > 0.001 ? normalize(Light1_Direction) : normalize(vec3(-0.2, 1.0, 0.7));
    diffuseShade = min(1.0, max(0.0, dot(l0, n)) * 0.6 + max(0.0, dot(l1, n)) * 0.6 + 0.4);
}
