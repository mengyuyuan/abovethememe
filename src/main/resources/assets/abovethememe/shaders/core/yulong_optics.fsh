#version 150

in vec3 point;
in vec3 norm;
in vec2 surface;
in float ambient;
flat in int material;
uniform vec3 Eye;
uniform float Clock;
out vec4 fragColor;

const float TAU = 6.2831853;
const vec3 sun = vec3(1.,.847,.641);
const vec3 ice = vec3(.24,.815,1.);

float sat(float x) {return clamp(x,0.,1.);}
float sq(float x) {return x*x;}
float pool(float x,float width) {return 1./(1.+sq(x/width));}
float rnd(vec2 p) {
    vec3 r=fract(p.xyx*vec3(.1031,.103,.0973));
    r+=dot(r,r.yzx+33.33);
    return fract((r.x+r.y)*r.z);
}
float periodic(float x) {return abs(fract(x+.5)-.5);}
float mark(float x,float w,float aa) {
    aa=max(aa,.00005);
    return smoothstep(-aa,aa,w-abs(x))*sat(w/aa*1.7);
}
vec3 lighting(vec3 d,float rough) {
    float y=d.y;
    float x=dot(d.xz,vec2(.891,-.454));
    vec3 env=mix(vec3(.066,.105,.153),vec3(.4,.56,.69),sat(.34+y*.61));
    env+=smoothstep(.55-rough,1.,y)*vec3(.68,.78,.86);
    env+=pool(y-.37,.021+rough*.086)*(.33+.32*x)*sun;
    env+=pool(y+.27,.015+rough*.19)*vec3(.28,.41,.55);
    env+=pool(x+.24,.02+rough*.13)*sat(y+.52)*vec3(.67,.74,.8);
    return env;
}
// A glass focusing sphere on the axis of the three moving races.
// Work in the sphere's rotated frame. The line of light is refracted twice.
vec3 optic(vec3 N,vec3 V,vec3 R,float f,float grain) {
    vec3 ray=refract(-V,N,.703);
    vec3 inner=N-2.*dot(N,ray)*ray;
    float rim=sat(1.-dot(N,V));
    float l=length(cross(ray,N));
    vec3 dark=vec3(.011,.051,.109);
    vec3 teal=vec3(.034,.45,.628);
    vec3 c=mix(dark,teal,.24+.56*max(0.,inner.y+.13));
    float latitude=inner.y+sin(Clock*.29+inner.z*5.)*.06;
    float flare=pow(max(0.,dot(R,normalize(vec3(-.43,.73,.41)))),18.);
    float scan=pool(latitude-sin(Clock*.49)*.78,.014);
    float swirl=sin(47.*latitude+inner.x*3.+.29*Clock);
    c+=teal*(.078*swirl+.34*pow(max(0.,N.y),6.)+.31*pool(rim-.65,.16));
    c+=ice*(.78*pool(l,.147)+.72*pool(l-.43,.014)+.53*pool(l-.52,.013));
    c+=ice*(.36*scan+.67*pow(rim,2.6)+.11*pool(N.y,.12));
    c+=vec3(.82,1.,1.)*(pool(l,.065)+.40*flare+.32*pool(rim-.72,.025));
    c+=lighting(R,.048)*(.097+.37*f);
    return c+vec3(.011*(grain-.5));
}

void main() {
    vec3 V=normalize(Eye-point),N=normalize(norm);
    if(dot(N,V)<0.)N=-N;
    vec3 R=reflect(-V,N);
    float f=pow(sat(1.-dot(N,V)),4.);
    float g=rnd(floor(surface*vec2(512.,128.)));
    vec3 c;
    if(material==11) {
        c=optic(N,V,R,f,g);
    } else if(material==7) {
        float cut=mark(periodic(surface.x*6.),.041,.016);
        c=mix(vec3(.67,.96,1.),vec3(.15,.22,.28),cut);
    } else {
        vec3 base=material==1?vec3(.82,.9,.94):material==2?vec3(.32,.42,.51):
                     material==4?vec3(.66,.448,.245):vec3(.036,.077,.113);
        float light=.61+.13*N.y+.23*max(dot(N,normalize(vec3(-.48,.781,-.42))),0.);
        c=base*light+lighting(R,.25)*(base+.17)*(.34+.55*f);
        c=(c+.027*(g-.5))*ambient;
    }
    fragColor=vec4(clamp(c,0.,1.),1.);
}
