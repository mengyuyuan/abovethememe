package com.abovethememe.core.resonance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.abovethememe.core.resonance.ActionClip.*;
import static org.junit.jupiter.api.Assertions.*;

class ActionMediaTest {
    private static final UUID OWNER = new UUID(101, 902);
    private static final ResourceLocation SPELL = ResourceLocation.fromNamespaceAndPath("sorcery", "frost_shard");
    private static final ResourceLocation MIST = ResourceLocation.fromNamespaceAndPath("sorcery", "cold_mist");
    private static final ResourceLocation CAST = ResourceLocation.fromNamespaceAndPath("sorcery", "spell.cast");
    private static final Vec3 MUZZLE = new Vec3(0, 1.5, .75);
    private static final Vec3 VICTIM = new Vec3(0, 1, 14);
    private static final Vec3 NORTH = new Vec3(0, 0, 1);
    private static final Context SHOT = new Context(OWNER, "sorcery", 50, Vec3.ZERO, new Vec3(0,1.5,0),
            null, Basis.of(NORTH));

    private static Raw mist(long tick, UUID actor, Vec3 position) {
        return new Raw(tick, actor, position, MIST, null, 0, 0, 0, NORTH.scale(1.5), .55f, null);
    }

    private static Cue cast(long tick) {
        return SHOT.bind(SPELL, new Raw(tick, OWNER, Vec3.ZERO, CAST, SoundSource.HOSTILE,
                1.23f, .89f, 0, Vec3.ZERO, 0, null));
    }

    @Test
    void emitterTimeNamespaceAndDistancePreventAmbientCapture() {
        assertNotNull(SHOT.bind(SPELL, mist(47, OWNER, MUZZLE)));
        assertNotNull(SHOT.bind(SPELL, mist(54, OWNER, MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(46, OWNER, MUZZLE)));
        assertNotNull(SHOT.bind(SPELL, mist(50+AFTER, OWNER, MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(51+AFTER, OWNER, MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(50, new UUID(0, 3), MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(50, OWNER, VICTIM)));
        assertNotNull(SHOT.bind(SPELL, mist(49, null, MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(48, null, MUZZLE)));
        assertNull(SHOT.bind(SPELL, mist(50, null, MUZZLE.add(0,0,1))));
        var stray = new Raw(50, null, MUZZLE, ResourceLocation.fromNamespaceAndPath("other", "smoke"),
                null, 0, 0, 1, Vec3.ZERO, 0, null);
        assertNull(SHOT.bind(SPELL, stray));
        assertFalse(actionSound(CAST, SoundSource.MUSIC));
        assertFalse(actionSound(ResourceLocation.fromNamespaceAndPath("sorcery", "mage.hurt"), SoundSource.HOSTILE));
        assertFalse(actionSound(ResourceLocation.fromNamespaceAndPath("sorcery", "shard.impact"), SoundSource.HOSTILE));
        assertTrue(actionSound(ResourceLocation.fromNamespaceAndPath("minecraft", "entity.arrow.shoot"), SoundSource.HOSTILE));
    }

    @Test
    void muzzleDirectionAndImpactUseNewHostAndOnlyLivingContact() {
        Cue directed = SHOT.bind(SPELL, mist(50, OWNER, MUZZLE));
        var east = Basis.of(new Vec3(1,0,0));
        assertEquals(Anchor.EYES, directed.anchor());
        assertEquals(.75, east.world(directed.offset()).x, 1e-6);
        assertEquals(1.5, east.world(directed.vector()).x, 1e-6);
        assertEquals(1.5, directed.replayVector(Basis.of(new Vec3(0,1,0))).y, 1e-6);
        assertEquals(Anchor.FEET, cast(50).anchor());
        var hit = new Context(OWNER, "sorcery", 50, Vec3.ZERO, SHOT.eyes(), VICTIM, SHOT.aim());
        var spread = new Vec3(.3,.2,.8);
        Cue spray = hit.bind(SPELL, new Raw(50, OWNER, VICTIM, MIST, null,
                0, 0, 14, spread, .8f, null));
        assertEquals(Anchor.CONTACT, spray.anchor());
        assertEquals(spread, spray.replayVector(east));
        assertTrue(finite(Basis.of(Vec3.ZERO).forward()));
        assertTrue(finite(Basis.of(new Vec3(0, Double.NaN, 0)).up()));
    }

    @Test
    void perViewerDuplicatesAndLargeBurstsCannotAmplifyTheReplay() {
        ActionClip clip = new ActionClip(SPELL);
        assertTrue(clip.add(cast(51)));
        assertFalse(clip.add(cast(50)));
        assertTrue(clip.add(cast(47)));
        assertFalse(clip.add(cast(54)));
        Cue spark = SHOT.bind(SPELL, mist(50, OWNER, MUZZLE));
        assertTrue(clip.add(spark));
        assertFalse(clip.add(spark));
        for (int i=0;i<16;i++) clip.add(SHOT.bind(SPELL, new Raw(50, OWNER, MUZZLE.add(i*.02,0,0),
                MIST, null, 0,0,21,Vec3.ZERO,.3f,null)));
        var cues = clip.snapshot();
        assertEquals(0, cues.get(0).time());
        assertEquals(4, cues.get(cues.size()-1).time());
        assertEquals(STAGE_PARTICLES, cues.stream().filter(c -> c.source()==null)
                .mapToInt(c -> Math.max(1, c.count())).sum());
        assertFalse(clip.add(SHOT.bind(SPELL,mist(52,OWNER,MUZZLE))));
        ActionClip many = new ActionClip(SPELL);
        for (int i=0;i<32;i++) many.add(SHOT.bind(SPELL,mist(52, OWNER,MUZZLE.add(0,i*.04,0))));
        assertEquals(STAGE_CUES,many.snapshot().size());
        for (int dt : new int[]{8, 37}) {
            for (int i=0;i<32;i++) many.add(SHOT.bind(SPELL,mist(50+dt,OWNER,MUZZLE.add(0,i*.04,0))));
        }
        assertEquals(MAX_CUES, many.snapshot().size());
        assertTrue(many.add(cast(53)));
        assertEquals(MAX_CUES, many.snapshot().size());
        var restored = ActionClip.load(many.save());
        assertEquals(MAX_CUES, restored.snapshot().size());
        assertTrue(restored.seen(CAST));
        assertEquals(BEFORE+37, restored.snapshot().get(MAX_CUES-1).time());
    }

    @Test
    void cataclysmRingParametersAreLosslessButEntityReferencesAreNotPortable() {
        var ring = new CompoundTag();
        ring.putFloat("yaw", .7f);
        ring.putFloat("pitch", -.9f);
        ring.putInt("duration", 23);
        ring.putInt("r", 147);
        ring.putInt("g", 37);
        ring.putInt("b", 9);
        ring.putFloat("a", .53f);
        ring.putFloat("scale", 8.5f);
        ring.putBoolean("facesCamera", false);
        ring.putInt("behavior", 1);
        assertTrue(safeOptions(ring));
        var clip = new ActionClip(SPELL);
        var cue = new Cue(49, Anchor.EYES, Vec3.ZERO, MIST, null, 0,0,0,NORTH,-.25f,ring);
        assertTrue(clip.add(cue));
        var restored = ActionClip.load(clip.save()).snapshot().get(0);
        assertEquals(cue, restored);
        ring.putInt("entityid", 17);
        assertFalse(safeOptions(ring));
        ring.remove("entityid");
        ring.putInt("duration", Integer.MAX_VALUE);
        assertFalse(safeOptions(ring));
        ring.putInt("duration", 12);
        ring.putFloat("pitch", Float.NaN);
        assertFalse(safeOptions(ring));
    }

    @Test
    void onlyRetainedNonemptyClipsSurviveAndAreBoundToTheirOriginalSkill() {
        var store = new ActionLibrary();
        ActionClip clip = new ActionClip(SPELL);
        String keep = store.open(clip);
        assertTrue(ActionLibrary.validId(keep));
        store.retain(keep);
        assertFalse(store.isDirty());
        assertTrue(store.save(new CompoundTag()).getList("clips", Tag.TAG_COMPOUND).isEmpty());
        clip.add(cast(50));
        store.changed(keep,clip);
        assertTrue(store.isDirty());
        ActionClip loose = new ActionClip(SPELL);
        loose.add(cast(53));
        String discard = store.open(loose);
        assertSame(loose, store.find(discard,SPELL));
        for (int i=0;i<ActionLibrary.MAX_RECENT;i++) store.open(new ActionClip(SPELL));
        assertNull(store.find(discard,SPELL));
        var saved = store.save(new CompoundTag());
        assertEquals(1,saved.getList("clips", Tag.TAG_COMPOUND).size());
        var reloaded = ActionLibrary.load(saved);
        assertNull(reloaded.find(discard,SPELL));
        assertNull(reloaded.find(keep,MIST));
        var sound = reloaded.find(keep,SPELL).snapshot().get(0);
        assertEquals(CAST,sound.resource());
        assertEquals(1.23f,sound.volume());
        assertEquals(.89f,sound.pitch());
        for (String id : new String[]{"0000000000000000", "1234", "1".repeat(17), "a".repeat(15)+"G"})
            assertFalse(ActionLibrary.validId(id));
    }

    @Test
    void numericParticleOptionsRoundTripWithoutAcceptingArbitraryData() {
        CompoundTag params = new CompoundTag();
        var color = new ListTag();
        for (float component : new float[]{.1f,.5f,.9f}) color.add(FloatTag.valueOf(component));
        params.put("color",color);
        params.putFloat("scale",1.26f);
        assertTrue(safeOptions(params));
        var clip = new ActionClip(SPELL);
        assertTrue(clip.add(new Cue(3, Anchor.EYES, Vec3.ZERO, MIST, null,0,0,7,
                new Vec3(.2,.1,.4),.38f,params)));
        var saved = clip.save();
        assertEquals(params,ActionClip.load(saved).snapshot().get(0).options());
        params.putString("color","paste");
        assertFalse(safeOptions(params));
        params.putInt("color",0x9933ff);
        params.putFloat("scale", Float.NaN);
        assertFalse(safeOptions(params));
        params.putFloat("scale",33);
        assertFalse(safeOptions(params));
        params.putFloat("scale",1);
        params.putString("command","forbidden");
        assertFalse(safeOptions(params));
        var event = saved.getList("events", Tag.TAG_COMPOUND).getCompound(0);
        event.putFloat("vx", Float.POSITIVE_INFINITY);
        assertNull(ActionClip.load(saved));
        event.putFloat("vx",0);
        event.putString("at","REMOTE");
        assertNull(ActionClip.load(saved));
    }
}
