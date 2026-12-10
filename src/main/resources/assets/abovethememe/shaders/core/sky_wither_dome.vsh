#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 InvSkyMat;

out vec2 texCoord0;
out vec3 sphereDir;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    sphereDir = normalize((InvSkyMat * vec4(Position, 1.0)).xyz);
}
