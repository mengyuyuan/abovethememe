package com.abovethememe.client.vfx;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.PriorityQueue;

/** One shortest-path solve on the ignition pose. UV samples retain their arrival times
 * when the model moves. Thin seams weld together, distant overlapping limbs stay apart. */
final class FireSpread {
    static final float CHAR = .071f;
    static final float ASH = .262f;
    private final float cell;
    private final HashMap<Cell,Node> nodes = new HashMap<>();
    private record Cell(int x, int y, int z) {}
    private record Arrival(Node at, float time) implements Comparable<Arrival> {
        @Override public int compareTo(Arrival other) { return Float.compare(time, other.time); }
    }

    static final class Node {
        final Vector3f point;
        final ArrayList<Node> links = new ArrayList<>(6);
        float cost = Float.POSITIVE_INFINITY;
        float onset;

        Node(float x, float y, float z) { point = new Vector3f(x,y,z); }

        void link(Node b) {
            if (this == b) return;
            links.add(b);
            b.links.add(this);
        }
    }

    FireSpread(float grid) { cell = grid; }

    Node add(float x, float y, float z) {
        Cell address = new Cell(Math.round(x/cell),Math.round(y/cell),Math.round(z/cell));
        return nodes.computeIfAbsent(address, k -> new Node(x,y,z));
    }

    static float travel(Vector3f a, Vector3f b) {
        // Rising flames climb faster than they can propagate down a limb.
        return a.distance(b) - (b.y-a.y)*.17f;
    }

    void solve(Node spark, int seed, float size) {
        var next = new PriorityQueue<Arrival>();
        spark.cost = 0;
        next.add(new Arrival(spark,0));
        while (!next.isEmpty()) {
            var step = next.remove();
            Node a = step.at;
            if (step.time > a.cost) continue;
            for (Node b : a.links) {
                float cost = step.time + travel(a.point,b.point);
                if (cost >= b.cost) continue;
                b.cost = cost;
                next.add(new Arrival(b,cost));
            }
        }

        // Cloth, held objects and separated segments need a finite radiant path.
        // Do not let a single long accessory accelerate the entire body's burn.
        float span = cell;
        for (Node b : nodes.values()) {
            float radiant = travel(spark.point,b.point)*1.52f + cell*1.5f;
            b.cost = Math.min(b.cost,radiant);
            span = Math.max(span, b.cost);
        }
        span = Math.min(span, Math.max(cell, size*1.55f));
        for (var entry : nodes.entrySet()) {
            Node b = entry.getValue();
            float t = Math.min(1,b.cost/span);
            float grain = SurfaceMesh.noise(seed ^ entry.getKey().hashCode())-.5f;
            b.onset = .026f + t*.647f + Math.min(1,t*5)*grain*.064f;
        }
    }
}
