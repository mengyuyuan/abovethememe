#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform float PreviousWeight;
uniform float Rising;
uniform float Turbulence;
uniform vec4 ColorModulator;
uniform float Time;
uniform float SubmergeProgress;
uniform float WaterLevel;
uniform float RefractionStrength;
uniform float ChromaticStrength;
uniform float CausticIntensity;
uniform vec2 Resolution;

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

float swell(vec2 p) {
    mat2 turn = mat2(1.69, 1.17, -1.17, 1.69);
    return vnoise(p)*.61 + vnoise(turn*p)*.27 + vnoise(turn*turn*p)*.12;
}

// MainTarget normally uses point filtering. A manual four-tap reconstruction
// avoids changing the game's sampler state and handles a resized held frame.
vec3 filtered(sampler2D image, vec2 uv) {
    ivec2 last = textureSize(image, 0) - ivec2(1);
    vec2 p = clamp(uv * vec2(last + ivec2(1)) - .5, vec2(0.), vec2(last));
    ivec2 a = ivec2(p);
    ivec2 b = min(a + ivec2(1), last);
    vec2 f = fract(p);
    vec3 lo = mix(texelFetch(image, a, 0).rgb, texelFetch(image, ivec2(b.x,a.y), 0).rgb, f.x);
    vec3 hi = mix(texelFetch(image, ivec2(a.x,b.y), 0).rgb, texelFetch(image, b, 0).rgb, f.x);
    return mix(lo, hi, f.y);
}

// All taps for one pixel see the same world, even along the refracted seam.
vec3 scene(vec2 uv, float front) {
    if (front < 0.) return filtered(Sampler1, uv);
    return filtered(Sampler0, uv);
}

float bubbles(vec2 p, float speed, float scale) {
    p.y -= Time*speed;
    p.x += .016*sin(9.*p.y+Time*1.2);
    vec2 grid = p*scale;
    vec2 cell = floor(grid);
    float id = hash21(cell+18.36);
    vec2 off = (vec2(hash21(cell+7.41),hash21(cell-52.1))-.5)*.54;
    vec2 v = fract(grid)-.5-off;
    v.x += .038*sin(Time*3.7+id*19.);
    v.y *= .81+.38*id;
    float r = .018+.081*pow(fract(37.*id),2.);
    float d = length(v);
    float aa = max(.006,scale/max(1.,Resolution.y));
    float rim = 1.-smoothstep(.0,aa+r*.26,abs(d-r));
    float glint = 1.-smoothstep(.0,aa+r*.41,length(v-vec2(-.34,.54)*r));
    return smoothstep(.69,.96,id)*(.16*rim+.58*glint)*min(1.,r/aa);
}

void main() {
    vec2 uv = texCoord0;
    float aspect = Resolution.x / max(1.,Resolution.y);
    vec2 ratio = vec2(aspect,1.);
    vec2 p = (uv-.5)*ratio;
    float t = Time;
    float px = 1./max(Resolution.y,1.);
    float swellY = sin(6.1*p.x+4.3*t)*.026 + .013*cos(12.*p.x-3.4*t)
                 + .041*(swell(vec2(p.x*6.8-.6*t,t*1.3))-.5);
    float depth = WaterLevel+swellY-uv.y;
    float aa = max(1.45*px,fwidth(depth)*1.18);
    float wet = smoothstep(-aa-.0009,aa+.0009,depth);
    float travel = mix(uv.y, 1.-uv.y, Rising);
    float front = 1.64*(1.-PreviousWeight)-.32-travel + 1.5*swellY;
    if (depth < -.038) {
        fragColor = vec4(scene(uv,front),1.);
        return;
    }

    // Let displacement tend to zero at the frame boundary so the edge texels
    // are not stretched into bands. A narrow curved lens travels with the wave.
    vec2 margin = min(uv,1.-uv)*ratio;
    float edge = smoothstep(.0,.045,min(margin.x,margin.y));
    vec2 flow = vec2(swell(4.3*p+vec2(.41*t,-.56*t)),swell(4.8*p.yx+vec2(.32*t,.46*t)))-.5;
    float lens = exp(-abs(depth)*104.);
    vec2 warped = uv + edge*(flow*RefractionStrength*wet+vec2(.003*flow.x,.012)*lens)/ratio;
    vec3 base = scene(warped,front);
    float radial = length(uv-.5);
    vec2 offset = (uv-.5)*ChromaticStrength*wet*edge;
    vec2 scatter = vec2(.43,.72)*px/ratio*edge*(.54+2.64*Turbulence+1.77*lens);
    vec3 redSide = scene(warped+offset+scatter,front);
    vec3 blueSide = scene(warped-offset-scatter,front);
    // Forward-scatter the active surge, leaving the settled scene legible.
    vec3 diffuse = (redSide+blueSide)*.5;
    base = mix(base,diffuse,(.13+.34*Turbulence+.27*lens)*wet);
    base.rb = mix(base.rb, vec2(redSide.r,blueSide.b),.23*wet);

    float path = clamp(.24+.42*depth+.26*SubmergeProgress,0.,1.);
    vec3 beer = exp(-path*vec3(1.92,.69,.46));
    vec3 scatterLight = mix(vec3(.019,.106,.159),vec3(.106,.329,.396),uv.y*uv.y);
    vec3 sea = base*beer+scatterLight*(1.-beer);
    // Forward-scattered light in the deep water reveals the silhouette of the floor.
    float adaption = smoothstep(.46,1.,SubmergeProgress)*(1.-.62*Turbulence);
    sea += adaption*(vec3(.011,.043,.051)+.18*sqrt(max(sea,vec3(0.))));
    float shaft = swell(vec2((p.x+.26*p.y)*(4.7-uv.y)+.065*t,.093*t));
    sea += vec3(.105,.216,.234)*smoothstep(.45,.88,shaft)*pow(uv.y,2.3);
    // Caustics concentrate where two sets of refracted waves fold together.
    vec2 q = (p+.27*flow)*9.1;
    float fold = abs(sin(1.74*q.x+q.y+.71*t)+.84*cos(q.x-2.77*q.y-.56*t));
    float thread = 1.-smoothstep(.014,.19+fwidth(fold),fold);
    sea += vec3(.087,.18,.2)*thread*CausticIntensity*uv.y*uv.y*shaft;

    float foam = bubbles(p,.24,17.) + .63*bubbles(p,.115,32.);
    sea += vec3(.71,.89,.90)*foam*(.19+Turbulence+.6*lens);
    sea *= 1.-.32*smoothstep(.29,.79,radial);
    // A veil of entrained air conceals motion mismatch between the two scenes.
    float veil = 1.-smoothstep(.023,.20,abs(front));
    vec3 entrained = vec3(.041,.18,.231) + vec3(.07,.14,.15)*(shaft + .6*flow.x + foam);
    sea = mix(sea, entrained, veil);
    vec3 col = mix(base,sea,wet);
    float fleck = swell(vec2(23.*p.x+2.2*t,31.*depth-t));
    float rim = 1.-smoothstep(0.,aa+.0044,abs(depth-.002));
    col = mix(col,vec3(.014,.057,.072),.58*lens);
    col += vec3(.60,.86,.83)*(rim*(.13+.47*fleck)+lens*.4*smoothstep(.48,.86,fleck));
    fragColor = vec4(col,1.)*ColorModulator;
}
