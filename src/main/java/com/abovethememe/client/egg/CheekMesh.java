package com.abovethememe.client.egg;

import com.abovethememe.client.aimu.AimuLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A continuous strip around the lower face, split at the two texture seams.
 * Geometry is cached by baked cube. No shared player model is ever modified. */
final class CheekMesh {
    private static final Map<ModelPart.Cube,CheekMesh> CACHE = new WeakHashMap<>();
    private final List<Vertex> negativeX = new ArrayList<>();
    private final List<Vertex> positiveX = new ArrayList<>();
    private final Corner[] corners = new Corner[4];
    private int count;

    // Distance from the nose to the corner, then from the corner towards the ear.
    // Each section gives surface coordinate, outward and forward offsets and normal.
    private record Section(float t, float out, float forward, float nx, float nz) {}
    private static final Section[] FRONT = {
            new Section(0, 0, 0, 0, -1),
            new Section(.22f, 0, .10f, 0, -1),
            new Section(.30f, 0, .17f, -.36f, -.93f),
            new Section(.42f, .01f, .53f, -.61f, -.79f),
            new Section(.56f, .04f, .89f, -.38f, -.92f),
            new Section(.69f, .11f, .99f, 0, -1),
            new Section(.85f, .25f, .90f, .26f, -.97f),
            new Section(1, .63f, .58f, .65f, -.76f)
    };
    private static final Section[] SIDE = {
            new Section(0, .63f, .58f, .65f, -.76f),
            new Section(.04f, .91f, .38f, .95f, -.32f),
            new Section(.105f, 1.03f, .19f, 1, 0),
            new Section(.20f, .87f, .06f, .91f, .42f),
            new Section(.31f, .39f, .02f, .89f, .46f),
            new Section(.40f, .07f, 0, .94f, .34f),
            new Section(.45f, 0, 0, 1, 0)
    };
    private record Row(float y, float fullness, float ny, int shade) {}
    private static final Row[] ROWS = {
            new Row(.625f, 0, 0, 255), new Row(.66f, .22f, -.39f, 254),
            new Row(.725f, .76f, -.52f, 255), new Row(.79f, 1, -.12f, 255),
            new Row(.86f, .92f, .28f, 249), new Row(.93f, .54f, .53f, 230),
            new Row(.976f, .12f, .35f, 230), new Row(1, 0, 0, 255)
    };
    private record Corner(float x, float y, float z, float u, float v) {}
    private record Vertex(float x, float y, float z, float dx, float dz, float u, float v,
                          float nx, float ny, float nz, int shade, boolean front) {}

    void corner(float x, float y, float z, float u, float v, float nx, float nz) {
        if (nz > -.5f && Math.abs(nx) < .5f) return;
        corners[count++] = new Corner(x,y,z,u,v);
        if (count < 4) return;
        count = 0;
        boolean front = nz < -.5f;
        Corner a = corners[0], b = a;
        for (Corner p : corners) {
            float along = front ? p.x : p.z;
            if (p.y <= a.y && along <= (front ? a.x : a.z)) a = p;
            if (p.y >= b.y && along >= (front ? b.x : b.z)) b = p;
        }
        if (front || nx < 0) strip(a,b,-1,front);
        if (front || nx > 0) strip(a,b,1,front);
    }

    private void strip(Corner a, Corner b, int sign, boolean front) {
        List<Vertex> vertices = sign < 0 ? negativeX : positiveX;
        Section[] sections = front ? FRONT : SIDE;
        Vertex[][] grid = new Vertex[ROWS.length][sections.length];
        for (int i=0; i<ROWS.length; i++) {
            Row row = ROWS[i];
            for (int j=0; j<sections.length; j++) {
                Section s = sections[j];
                float t = front ? .5f + sign*.5f*s.t : s.t;
                float x = a.x + t*(b.x-a.x), z = a.z + t*(b.z-a.z);
                float y = a.y + row.y*(b.y-a.y);
                float u = a.u + t*(b.u-a.u), v = a.v + row.y*(b.v-a.v);
                // Preserve the flat chin and the area under the nose. Only the cheeks round out.
                float curve = front ? Mth.clamp((s.t-.25f)*2.8f,0,1)
                        : Mth.clamp((.45f-s.t)*4,0,1);
                float ny = row.ny*curve;
                float nx = front ? s.nx*row.fullness : 1+(s.nx-1)*row.fullness;
                float nz = front ? -1+(s.nz+1)*row.fullness : s.nz*row.fullness;
                float norm = (float)Math.sqrt(nx*nx + ny*ny + nz*nz);
                float crease = front && s.t >= .22f && s.t < .42f ? 22*row.fullness : 0;
                int shade = Math.round(255-(255-row.shade)*curve-crease);
                // Keep the edge just clear of the original face, including the skin's second layer.
                grid[i][j] = new Vertex(x + sign*.012f*(front ? s.t : 1), y,
                        z - .012f*(front ? 1 : 1-t), sign*row.fullness*s.out, -row.fullness*s.forward,
                        u,v,sign*nx/norm,ny/norm,nz/norm,shade,front);
                if (i==0 || j==0) continue;
                vertices.add(grid[i-1][j-1]);
                vertices.add(grid[i][j-1]);
                vertices.add(grid[i][j]);
                vertices.add(grid[i-1][j]);
            }
        }
    }

    static void draw(ModelPart.Cube face, VertexConsumer out, PoseStack.Pose pose,
                     float roll, float scale, int light) {
        // The egg crosses the centre line behind the lips. Never draw both cheeks.
        float amount = Math.abs(roll);
        if (amount < .001f) return;
        CheekMesh mesh = CACHE.computeIfAbsent(face,HeadUV::capture);
        float sign = Math.signum(roll);
        float puff = scale*amount;
        for (Vertex p : roll < 0 ? mesh.negativeX : mesh.positiveX) {
            int shade = Math.round(Mth.lerp(amount,255f,p.shade));
            float nx = Mth.lerp(amount,p.front ? 0f : sign,p.nx);
            float nz = Mth.lerp(amount,p.front ? -1f : 0f,p.nz);
            AimuLayer.skinVertex(out,pose,p.x + puff*p.dx,p.y,p.z + puff*p.dz,p.u,p.v,
                    light,shade,shade,shade,nx,amount*p.ny,nz);
        }
    }
}
