#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 InvCubeMat;

out vec2 texCoord0;
out vec3 cubeLocalPos;
out vec3 camLocalPos;
out vec3 faceNormal;
out float baseAlpha;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    cubeLocalPos = (InvCubeMat * vec4(Position, 1.0)).xyz;
    camLocalPos = (InvCubeMat * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
    texCoord0 = UV0;
    faceNormal = normalize(Color.rgb * 2.0 - 1.0);
    baseAlpha = Color.a;
}
