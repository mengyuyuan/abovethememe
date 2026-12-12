#version 150

uniform vec4 ColorModulator;
uniform float Time;
uniform float Progress;
uniform float Seed;

in vec2 texCoord0;
in vec3 sphereDir;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float voronoiSky(vec3 p, out float cellId) {
    vec3 g = floor(p);
    vec3 f = fract(p);
    float m1 = 8.0;
    float m2 = 8.0;
    float bestId = 0.0;
    for (int z = -1; z <= 1; z++) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec3 o = vec3(float(x), float(y), float(z));
                vec3 c = g + o;
                vec3 pt = 0.18 + 0.64 * vec3(hash31(c), hash31(c + 13.7), hash31(c + 27.3));
                float d = length(o + pt - f);
                if (d < m1) {
                    m2 = m1;
                    m1 = d;
                    bestId = hash31(c + 41.1);
                } else if (d < m2) {
                    m2 = d;
                }
            }
        }
    }
    cellId = bestId;
    return m2 - m1;
}

void main() {
    float p = clamp(Progress, 0.0, 1.0);
    float fadeIn = smoothstep(0.0, 0.12, p);
    float fadeOut = 1.0 - smoothstep(0.84, 1.0, p);
    float env = fadeIn * fadeOut;
    if (env <= 0.005) {
        discard;
    }

    vec3 dir = normalize(sphereDir);
    float elev = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);

    // Organic domain warp so celestial dome cracks like shattered porcelain & burning painted silk
    vec3 warp = vec3(
        noise3(dir * 5.0 + vec3(Seed * 0.11)),
        noise3(dir * 5.0 + vec3(19.3, Seed * 0.17, 7.1)),
        noise3(dir * 5.0 + vec3(3.7, 29.1, Seed * 0.23))
    ) - 0.5;
    vec3 warpedDir = dir + warp * 0.22;

    float cellId = 0.0;
    float subCellId = 0.0;
    float crackEdge = voronoiSky(warpedDir * 5.6 + vec3(Seed * 0.17), cellId);
    float fineCrack = voronoiSky(warpedDir * 14.5 - vec3(Seed * 0.31), subCellId);

    // Darken in rolling banks before the cloud ceiling disintegrates.
    vec3 air = warpedDir * 6.1 + vec3(Time*.039, -Time*.044, .0);
    float banks = noise3(air)*.52 + noise3(air*2.13)*.27 + noise3(air*4.47)*.14 + noise3(air*9.33)*.07;
    float veil = smoothstep(.03,.41,p)*(.48+.52*banks);
    float front = smoothstep(.06,.83,p)*1.43 - (1.0-dir.y)*.61 - .31*cellId - .66*banks;
    float peeled = smoothstep(-.022,.056,front);
    float lip = (1.0-smoothstep(.0,.022,abs(front)))*smoothstep(.08,.37,p);
    float fissure = (1.0-smoothstep(.001,.031,crackEdge))*(.13+.87*smoothstep(.41,.61,banks));
    float web = (1.0-smoothstep(.0,.015,fineCrack))*smoothstep(.42,.69,banks);
    float fracture = max(fissure,.55*web)*smoothstep(.06,.26,p)*(1.0-peeled);
    vec3 cloud = mix(vec3(.077,.084,.099),vec3(.38,.38,.36),smoothstep(.16,.85,banks));
    vec3 dark = vec3(.015,.018,.027)+vec3(.058,.054,.049)*banks*banks;
    vec3 col = mix(cloud*(1.0-.51*veil),dark,peeled);
    col = mix(col,vec3(.83,.64,.45),fracture*.63);
    col += vec3(.64,.28,.10)*lip*(.35+.65*subCellId);
    float horizon = smoothstep(-.045,.108,dir.y);
    float alpha = env*horizon*clamp(veil+fracture+.91*peeled+lip,0.,1.);
    fragColor = vec4(col,alpha)*ColorModulator;
}
