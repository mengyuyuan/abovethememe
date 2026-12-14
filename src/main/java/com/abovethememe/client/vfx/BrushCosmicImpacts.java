package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;

/** World-space accents beside the existing gateway, mountain mesh and refractive prison. */
final class BrushCosmicImpacts {
    private static final double TAU = Math.PI * 2;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final int INK = 0x0d1016, GLASS = 0xbcd1d5, BONE = 0xf1ebd8;
    private static final Map<String, Vec3> CENTERS = new LinkedHashMap<>();

    private BrushCosmicImpacts() {}

    static void sync(AuthorCalligraphyVfxPacket p) {
        String key = p.customText();
        if (key == null || key.isEmpty()) return;
        CENTERS.remove(key);
        if (p.durationTicks() <= 0) return;
        if (CENTERS.size() >= 128) CENTERS.remove(CENTERS.keySet().iterator().next());
        CENTERS.put(key, new Vec3(p.x(), p.y() + half(p), p.z()));
    }

    // Only client-synced heightmaps are populated in an unmodified received chunk.
    static final Heightmap.Types SURFACE = Heightmap.Types.MOTION_BLOCKING;
    private static ClientLevel terrain;
    private static int allowance;
    private static final Map<Long, Double> HEIGHTS = new LinkedHashMap<>();

    static void terrain(ClientLevel level) {
        if (level != terrain) HEIGHTS.clear();
        terrain = level;
        allowance = 60;
    }

    static void clear() {
        terrain = null;
        HEIGHTS.clear();
        CENTERS.clear();
    }

    static void draw(ImpactCanvas c, AuthorCalligraphyVfxPacket p, float t) {
        switch (p.phase()) {
            case PHASE_BANISH_RIFT -> inflow(c, new BanishRift(p, 0, false), t);
            case PHASE_BANISH_IMPLODE -> sealRift(c, new BanishRift(p, 0, true), t);
            case PHASE_FALLING_MOUNTAIN -> descent(c, p, t);
            case PHASE_MOUNTAIN_IMPACT -> {
                if (p.lookY() > 0 && p.lookY() <= 13) MountainBreakers.draw(c, p, t, terrain);
                else fracture(c, p, t);
            }
            case PHASE_IMPRISON_SYNC -> {
                if (p.durationTicks() > 0) seal(c, p.seed(), half(p), t);
            }
            case PHASE_IMPRISON_IMPACT -> rebound(c, p, t);
            default -> { }
        }
    }

    private static double half(AuthorCalligraphyVfxPacket p) {
        return Math.max(1.5, Math.min(128, p.lookX()));
    }

    private static double noise(long seed, int i) {
        long n = seed + (i + 1L) * 0x9e3779b97f4a7c15L;
        n = (n ^ n >>> 30) * 0xbf58476d1ce4e5b9L;
        n = (n ^ n >>> 27) * 0x94d049bb133111ebL;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    private static double sat(double t) {
        return Math.max(0, Math.min(1, t));
    }

    private static double smooth(double t) {
        t = sat(t);
        return t * t * (3 - 2 * t);
    }

    private static Vec3 radial(double angle) {
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    private static int count(ImpactCanvas c, int n) {
        return Math.min(n, c.count(n));
    }

    private static double drift(long seed, int i) {
        return 2 * noise(seed, i) - 1;
    }

    // Material palette shared by airborne scree, dust and the freshly exposed banks.
    private static int mineral(AuthorCalligraphyVfxPacket p) {
        return switch (Math.round(p.lookX())) {
            case AuthorCalligraphySpell.THEME_AMETHYST_GEODE -> 0xae9daa;
            case AuthorCalligraphySpell.THEME_GLACIAL_FJORD -> 0xb2c8cd;
            case AuthorCalligraphySpell.THEME_VOLCANIC_OBSIDIAN -> 0x96897f;
            case AuthorCalligraphySpell.THEME_CANYON_MESA -> 0xcc9569;
            case AuthorCalligraphySpell.THEME_WILD_RANDOM_CRAG -> 0x9b9883;
            default -> 0xb8a384;
        };
    }

    // A tumbling broken slab. Adjacent planes alternate between occlusion and grazing light.
    private static void chip(ImpactCanvas c, Vec3 center, double yaw, double roll, double r,
                             int face, int side, double alpha) {
        Vec3 a = radial(yaw).scale(r);
        Vec3 b = radial(yaw + TAU / 4).scale(.58 * r);
        Vec3 u = b.scale(Math.cos(roll)).add(Y.scale(r * .58 * Math.sin(roll)));
        Vec3 v = b.scale(-.61 * Math.sin(roll)).add(Y.scale(r * .35 * Math.cos(roll)));
        Vec3 p = center.subtract(a).subtract(u), q = center.add(a.scale(.83)).subtract(u.scale(.64));
        Vec3 m = center.add(a).add(u), n = center.subtract(a.scale(.68)).add(u.scale(.71));
        Vec3 k = p.add(v), l = q.add(v.scale(1.24)), h = m.add(v), j = n.add(v.scale(.71));
        c.quad(p, q, m, n, side, alpha);
        c.quad(p, k, l, q, INK, alpha);
        c.quad(m, h, j, n, side, alpha);
        c.quad(k, p, n, j, side, alpha);
        c.quad(q, l, h, m, INK, alpha);
        c.quad(k, l, h, j, face, alpha * (.57 + .4 * Math.abs(Math.cos(roll))));
    }

    // Dust skims both lips. The entire field follows the same stroke as the incision.
    private static void inflow(ImpactCanvas c, BanishRift rift, double t) {
        long seed = rift.seed;
        double edge = smooth(t/.22);
        double fade = smooth(t/.18)*smooth((1-t)/.16);
        for (int i = 0; i < count(c, 134); i++) {
            int k = i * 9;
            double u = noise(seed,k) + t*(.68 + 1.22*noise(seed,k+1));
            u -= Math.floor(u);
            double a = TAU*noise(seed,k+2) + 3.4*u*u;
            double section = .5 + drift(seed,k+3)*(.48 - .21*u*u);
            if (section > edge) continue;
            Vec3 lip = rift.spine(section);
            double reach = 1.4 + Math.pow(1-u,1.25)*(3.5 + 4*noise(seed,k+4));
            Vec3 at = lip.add(rift.local(0,Math.cos(a)*reach,Math.sin(a)*reach*.54));
            Vec3 wake = lip.add(rift.local((section-.5)*2,Math.cos(a-.25)*reach*1.21,Math.sin(a-.25)*reach*.69));
            double f = fade * Math.sin(Math.PI*u);
            if (i % 4 == 0) {
                double size = .41 + 1.38*noise(seed,k+5);
                c.plume(at,wake,size*1.2,size*.55,0x151822,.39*f,i&3);
                c.puff(at,size,size*.65,a,INK,.42*f,(i>>2)&3);
            } else {
                c.beam(at,at.lerp(wake,.26),.025+.041*noise(seed,k+6),.006,
                        i%5 == 0 ? BONE : INK,.89*f);
                if (i%9 == 0) c.spark(at,.093,BONE,f*.75);
            }
        }
    }

    private static void sealRift(ImpactCanvas c, BanishRift rift, double t) {
        long seed = rift.seed;
        for (int i = 0; i < count(c, 82); i++) {
            int k = i*7;
            double a = TAU*noise(seed,k);
            double u = smooth(t/(.48+.51*noise(seed,k+1)));
            double side = drift(seed,k+2)*.49;
            Vec3 at = rift.spine(.5+side*(1-u)).add(rift.local(0,Math.cos(a)*2.4,Math.sin(a)*1.6).scale(1-u));
            double f = smooth((1-u)/.61);
            Vec3 trail = at.add(rift.local(side*(.6+u*3),.48*Math.cos(a),.28*Math.sin(a)));
            if (i%3==0) {
                c.plume(at,trail,.57,.21,0x262a34,.6*f,i&3);
            } else {
                c.beam(at,trail,.045,.004,i%4==0 ? 0xd29b71 : GLASS,.78*f);
            }
        }
        c.puff(Vec3.ZERO,2.3,.65,0,BONE,.69*Math.exp(-Math.pow((t-.42)*9,2)),3);
    }

    private static double drop(double t) {
        return MountainDescent.drop(t);
    }

    private static void descent(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t) {
        double gap = p.lookY() - p.y();
        double base = gap * drop(t);
        double alpha = smooth(t / .17) * smooth((1 - t) / .045);
        long seed = p.seed();
        // Loose layers of vapour peel up from uneven parts of the leading face. The wake
        // stretches according to the actual vertical distance travelled over its lifetime.
        for (int i = 0; i < count(c, 98); i++) {
            int k = i * 17;
            double a = TAU * noise(seed,k);
            double u = noise(seed,k+1) + t * (1.2 + 1.8 * noise(seed,k+2));
            u -= Math.floor(u);
            double f = Math.sin(Math.PI * u) * alpha;
            double r = 19 + 4 * Math.sin(5 * a) + noise(seed,k+3) * 6;
            double h = base + u * (7 + t * 13) - 3.3;
            Vec3 at = radial(a).scale(r + 3 * u).add(0,h,0);
            double lag = gap * drop(Math.max(0, t - .15)) - base;
            Vec3 wake = radial(a + .17 * drift(seed,k+4)).scale(r + 3 + 4 * u).add(0,h + lag + 6,0);
            double width = 2 + 5 * noise(seed,k+5);
            c.plume(at,wake,width,width * 1.41,i % 4 == 0 ? 0x48494d : 0xe0ddd0,.64*f,i & 3);
            c.puff(at,width*.77,width*.42,a + u,i % 3 == 0 ? 0x323337 : 0xc7c8c5,.52*f,(i+1) & 3);
            double compression = smooth((t - .6 - .23 * noise(seed,k+6)) / .2);
            if (compression > 0 && p.lookZ() <= 0) {
                Vec3 dirt = radial(a).scale(r + compression * 10).add(0,gap + 1.4,0);
                c.puff(dirt,width,width*.47,.29*drift(seed,k+7), mineral(p),.63*compression*alpha,i & 3);
            }
        }
    }

    // The actual mountain replaces the central 46 blocks. Ray roots start just beyond that footprint.
    // Query only loaded heightmaps, so distant casts do not request terrain from the render thread.
    private static Vec3 ground(ClientLevel level, AuthorCalligraphyVfxPacket p, Vec3 offset) {
        if (level == null) return offset;
        int x = Mth.floor(p.x() + offset.x), z = Mth.floor(p.z() + offset.z);
        long key = p.seed() ^ (((long) x << 32) | (z & 0xffffffffL));
        Double height = HEIGHTS.get(key);
        if (height == null) {
            if (allowance <= 0 || !level.hasChunk(x >> 4, z >> 4)) return offset;
            allowance--;
            height = (double) level.getHeight(SURFACE, x, z);
            if (HEIGHTS.size() >= 4096) HEIGHTS.remove(HEIGHTS.keySet().iterator().next());
            HEIGHTS.put(key, height);
        }
        double dy = height - p.y();
        return offset.add(0, dy < -14 || dy > 10 ? 0 : dy, 0);
    }

    // Fracture banks lie in the ground plane. Their apparent width changes with viewing angle.
    // Carry the last bank across each turn so the dark interior is continuous at the joints.
    private static void fault(ImpactCanvas c, AuthorCalligraphyVfxPacket p, Vec3 origin, double angle,
                              int key, double span, double reach, double width, double fade, boolean fork) {
        int n = fork ? 4 : 10;
        long seed = p.seed();
        Vec3 prev = ground(terrain,p,origin);
        Vec3 bank = radial(angle + TAU / 4).scale(width * fade);
        Vec3 local = origin;
        for (int i = 0; i < n; i++) {
            double f = sat(span * n - i);
            if (f <= 0) break;
            double a = angle + .91 * drift(seed,key+i);
            angle += .35 * drift(seed,key+i+10);
            local = local.add(radial(a).scale(reach / n * (.74 + .58 * noise(seed,key+i+20))));
            Vec3 next = ground(terrain,p,local);
            Vec3 head = prev.lerp(next,f);
            double w = width * (1 - (i+1.0)/n) * (.43 + .96 * noise(seed,key+i+30)) * fade;
            Vec3 outer = radial(a + TAU/4).scale(w * f);
            if (Math.abs(prev.y - next.y) < 3) {
                Vec3 l = prev.subtract(bank), r = prev.add(bank);
                Vec3 m = head.subtract(outer), b = head.add(outer);
                c.quad(l,r,b,m,0x170f0d,.97*fade);
                c.quad(r,r.add(bank.scale(.64)).add(0,.09,0),b.add(outer.scale(.43)).add(0,.05,0),b,
                        mineral(p),.71*fade);
                if (!fork) {
                    c.quad(l,l.subtract(bank).add(0,.13,0),m.subtract(outer).add(0,.08,0),m,0x4a372b,.83*fade);
                    c.plume(r,b,width * 2,width * 3,0x2c201b,.6*fade,i&3);
                }
            }
            if (!fork && f >= 1 && (i == 1 || i == 4 || i == 6)) {
                double side = drift(seed,key+i+40);
                fault(c,p,local,angle + Math.copySign(1.05,side),key+64+i*50,
                        sat((span*n-i-1)*.51),reach*(.23+.28*Math.abs(side)),width*.43,fade,true);
            }
            prev = next;
            bank = outer;
        }
    }

    private static void fracture(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t) {
        long seed = p.seed();
        int rgb = mineral(p);
        double shock = sat(t * (3200.0 / 1900.0));
        double fade = smooth((1-t)/.48);
        // Broken, low banks travel faster than the higher suspended dust.
        // Each foot samples its own column so the front can roll over steps.
        if (shock < 1) {
            int sectors = Math.max(25, count(c,60));
            double speed = 1 - Math.pow(1-shock,1.9);
            double lift = Math.sin(Math.PI * shock);
            Vec3 prev = null;
            for (int i=0; i<=sectors; i++) {
                double a = TAU*i/sectors;
                Vec3 d = radial(a);
                double r = 17.8 + 1.9*Math.sin(a*5+seed%71) + speed*(22+3.1*Math.cos(a*3));
                Vec3 at = ground(terrain,p,d.scale(r).add(0,.34,0));
                double u = noise(seed,920+i%sectors);
                double opacity = smooth((1-shock)/.52)*(.62+.36*u);
                Vec3 lip = at.add(d.scale(-1.6)).add(0,.84+lift*(1.8+u*2),0);
                if (prev!=null && Math.abs(prev.y-at.y)<2.1) {
                    c.plume(prev,at,3.4,3.9,0x382c22,opacity*.9,i&3);
                }
                c.puff(at,3.5+u,1+lift,.13,rgb,opacity,i&3);
                c.plume(at,lip,3.3,3.8,rgb,opacity,(i+1)&3);
                prev=at;
            }
        }
        // At first contact the foundation kicks out short, dense streaks of displaced soil.
        // They precede the airborne grit, which has a slower, staggered release.
        if (shock < .36) {
            double u = shock / .36;
            for (int i = 0; i < count(c,24); i++) {
                int key = 5010 + i*12;
                Vec3 dir = radial(noise(seed,key)*TAU);
                Vec3 base = dir.scale(17 + noise(seed,key+1)*6).add(0,.82,0);
                Vec3 lip = base.add(dir.scale(4 + u*(7 + 8*noise(seed,key+2)))).add(0,2.1*u,0);
                c.plume(base,lip,6.3,3.8,0x483d32,.82*(1-u),i&3);
                c.puff(lip,3+u,1.1+1.3*u,.32*drift(seed,key+3),rgb,.7*(1-u),(i+1)&3);
            }
        }
        int n = count(c,8);
        for (int i = 0; i < n; i++) {
            int key = i * 419;
            double a = i * 2.39996 + .51 * drift(seed,key+401);
            double radius = 19 + 5 * noise(seed,key+403);
            Vec3 root = radial(a).scale(radius).add(0,.145,0);
            double span = 1 - Math.pow(1 - sat((shock - .12 * noise(seed,key+402)) * 1.62),2.5);
            fault(c,p,root,a + .41*drift(seed,key+404),key,span,18+22*noise(seed,key+405),
                    .55 + .8*noise(seed,key+406),fade,false);
        }
        // Coarse rock follows ballistic arcs. Attached wakes disperse before the slower
        // dust, which drifts forward, curls up and separates into a light cap and dark foot.
        for (int i = 0; i < count(c,41); i++) {
            int k = 7021+i*32;
            double a = TAU*noise(seed,k);
            Vec3 dir = radial(a);
            Vec3 origin = ground(terrain,p,dir.scale(20 + 8*noise(seed,k+1)).add(0,.18,0));
            double u = sat((t - .08*noise(seed,k+2)) / (.28 + .46*noise(seed,k+3)));
            if (u <= 0 || u >= 1) continue;
            double height = 3 + 14*Math.pow(noise(seed,k+4),2);
            double distance = 6 + 16*noise(seed,k+5);
            Vec3 thrown = origin.add(dir.scale(distance*u)).add(0,4*u*(1-u)*height,0);
            Vec3 wake = thrown.subtract(dir.scale(distance*.14)).add(0,(2*u-1)*height*.57,0);
            double f = smooth((1-u)/.13);
            double size = .28 + .86*noise(seed,k+6);
            c.plume(thrown,wake,size*2,size*4,rgb,.72*f,i&3);
            c.puff(wake,size*2.2,size*1.6,a+u,0x53483f,.49*f,(i+1)&3);
            chip(c,thrown,a,u*(6+10*noise(seed,k+7)),size,rgb,0x463d37,.99*f);
        }
        for (int i = 0; i < count(c,62); i++) {
            int k = 9231+i*27;
            double a = TAU*noise(seed,k);
            double age = sat((t-.095*noise(seed,k+1))*1.15);
            double travel = 1 - Math.exp(-5*age);
            double f = smooth(age*11)*smooth((1-age)/.5);
            double radius = 18 + 4*noise(seed,k+2) + travel*(5+22*noise(seed,k+3));
            Vec3 foot = ground(terrain,p,radial(a).scale(radius).add(0,.82,0));
            double w = 2.4 + 5*travel*noise(seed,k+4);
            Vec3 cap = foot.add(radial(a).scale(-1.9)).add(age*3, .8+age*(4+12*noise(seed,k+5)), 0);
            c.puff(foot,w*1.45,w*.55,.29*drift(seed,k+6),0x3b2d25,.86*f,i&3);
            c.plume(foot,cap,w,w*2,rgb,.58*f,(i+1)&3);
            c.puff(cap,w,w*.84,a+age,rgb,.7*f,(i+2)&3);
        }
    }

    private static void splinter(ImpactCanvas c, long seed, int key, Vec3 start, Vec3 tangent, Vec3 inward,
                                 double reach, double advance, double opacity) {
        Vec3 prev = start;
        for (int j = 0; j < 6; j++) {
            double f = sat(advance * 6 - j);
            if (f <= 0) return;
            Vec3 next = prev.add(inward.scale(reach * (.09 + noise(seed,key+j)*.13) * f))
                    .add(tangent.scale(drift(seed,key+j+6)*reach*.14*f));
            double w = (.015 + .023*(1-j/6.0))*Math.min(1.45,reach);
            c.beam(prev,next,w*1.8,w,INK,.63*opacity);
            c.beam(prev.add(tangent.scale(w)),next.add(tangent.scale(w*.63)),w,.46*w,0xedf4f4,.86*opacity);
            if (j == 1 || j == 4) {
                Vec3 twig = next.add(tangent.scale(.18*reach*drift(seed,key+j+12))).add(inward.scale(.12*reach));
                c.beam(next,twig,w,.002,GLASS,.83*opacity);
            }
            prev = next;
        }
    }

    // Let the existing scene refraction show through. Only the outer margins collect frost.
    private static void seal(ImpactCanvas c, long seed, double r, double t) {
        double travel = 4.2*Math.pow(1 - sat(t/.293),3);
        double advance = smooth((t-.21)/.32);
        double f = smooth((1-t)/.46);
        for (int k = 0; k < 6; k++) {
            Vec3 normal = (k < 2 ? X : k < 4 ? Y : Z).scale(k%2==0 ? 1 : -1);
            Vec3 side = k < 2 ? Y : X;
            Vec3 up = normal.cross(side);
            Vec3 mid = Y.scale(r).add(normal.scale(r+.035+travel));
            for (int i = 0; i < 4; i++) {
                int key = k*256+i*51;
                Vec3 x = (i%2 == 0 ? side : up).scale(i < 2 ? 1 : -1);
                Vec3 y = normal.cross(x);
                double station = .65*drift(seed,key+20);
                Vec3 root = mid.add(x.scale(station*r)).add(y.scale(-r));
                double width = (.21+.14*noise(seed,key+21))*r;
                Vec3 left = root.subtract(x.scale(width)), right = root.add(x.scale(width));
                Vec3 tip = root.add(y.scale(width*.93));
                c.quad(left,right,tip,root.add(y.scale(width*.67)).subtract(x.scale(width*.41)),
                        GLASS,.15*f);
                c.beam(left,tip,.018,.003,GLASS,.56*f);
                c.plume(root,tip,width*1.76,width*.32,GLASS,.39*f,key&3);
                splinter(c,seed,key,root,x,y,width*(.83+noise(seed,key+22)),advance,f);
                for (int j = 0; j < 2; j++) {
                    Vec3 pos = root.add(x.scale(.61*width*drift(seed,key+23+j))).add(normal.scale(.12+travel*.32));
                    chip(c,pos,key+j,t*(2+j),.085 + .057*noise(seed,key+25+j),GLASS,0x4f6470,.57*f);
                }
            }
        }
    }

    private static void rebound(ImpactCanvas c, AuthorCalligraphyVfxPacket p, double t) {
        Vec3 center = CENTERS.get(p.customText());
        Vec3 normal = c.view();
        if (center != null) {
            Vec3 d = new Vec3(p.x(), p.y(), p.z()).subtract(center);
            double x = Math.abs(d.x), y = Math.abs(d.y), z = Math.abs(d.z);
            if (Math.max(x, Math.max(y, z)) > .1) {
                normal = x >= y && x >= z ? X.scale(Math.signum(d.x))
                        : z >= y ? Z.scale(Math.signum(d.z)) : Y.scale(Math.signum(d.y));
            }
        }
        Vec3 u = normal.cross(Math.abs(normal.y) > .98 ? X : Y).normalize(), v = normal.cross(u);
        long seed = p.seed() ^ Double.doubleToLongBits(p.x() + 1.37*p.y() - 2.3*p.z());
        double fade = smooth((1-t)/.64), radius = Math.min(2.65,half(p)*.64);
        Vec3 origin = normal.scale(.046);
        Vec3 delta = center == null ? Vec3.ZERO : new Vec3(p.x(),p.y(),p.z()).subtract(center);
        for (int i = 0; i < count(c,10); i++) {
            double a = TAU*noise(seed,i);
            Vec3 d = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            double edge = center == null ? radius : Math.max(.01,half(p) -
                    Math.max(Math.abs(delta.dot(u)),Math.abs(delta.dot(v))));
            double reach = Math.min(edge*.89,radius*(.36+.73*noise(seed,i+16)));
            splinter(c,seed,i*33,origin,normal.cross(d),d,reach,smooth(t*4.6),fade);
        }
        for (int i = 0; i < count(c,24); i++) {
            int k = 512 + i*12;
            double a = TAU*noise(seed,k), speed = .32 + noise(seed,k+1);
            Vec3 tangent = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 point = origin.add(tangent.scale(t*speed*1.53)).add(normal.scale(t*speed*1.33))
                    .add(0,-2.1*t*t,0);
            chip(c,point,a,t*(5 + 11*noise(seed,k+2)),.021+.074*noise(seed,k+3),GLASS,0x475560,.79*fade);
        }
        c.puff(origin,.44+t,.29+t,.12,GLASS,.47*fade*fade,1);
    }
}
