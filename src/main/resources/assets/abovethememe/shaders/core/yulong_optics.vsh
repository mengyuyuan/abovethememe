#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Clock;

out vec3 point;
out vec3 norm;
out vec2 surface;
out float ambient;
flat out int material;

mat3 tilt(float t) {
    float a=cos(t),b=sin(t);
    return mat3(1.,0.,0.,0.,a,b,0.,-b,a);
}
mat3 pan(float t) {
    float a=cos(t),b=sin(t);
    return mat3(a,0.,-b,0.,1.,0.,b,0.,a);
}

void main() {
    point = Position;
    norm = Normal;
    surface = UV0;
    ambient = Color.g;
    material = int(Color.r * 255.0 + .5);
    int axis = int(Color.b * 255.0 + .5);
    if(axis<3) {
        float t=Clock*20.;
        float yaw=(float(axis)-1.)*t*.21+40.*float(axis);
        float pitch=axis==0?62.:axis==1?-16.+6.*sin(t*.018):103.;
        mat3 rot=pan(radians(yaw))*tilt(radians(pitch))*pan(radians(t*(axis==1?-.46:.46)));
        point=rot*point;
        norm=rot*norm;
    }
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
}
