package com.abovethememe.core.conceptknife;

import com.abovethememe.network.StrikeCue;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;

import static org.junit.jupiter.api.Assertions.*;
import static org.objectweb.asm.Opcodes.*;

class SkillTimingTest {
    private static final String MOB = "fixture/Guardian";
    private static final String ANIM = "Lfixture/Animation;";

    // Construct bytecode without loading an optional animation library.
    private static ClassWriter fixture(String name) {
        var cls = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cls.visit(V17, ACC_PUBLIC, name, null, "java/lang/Object", null);
        return cls;
    }

    private static void finish(MethodVisitor visitor) {
        visitor.visitInsn(RETURN);
        visitor.visitMaxs(0,0);
        visitor.visitEnd();
    }

    private static void damage(MethodVisitor m, int tick, int check) {
        var end = new Label();
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAnimationTick","()I",false);
        m.visitIntInsn(SIPUSH,tick);
        m.visitJumpInsn(check,end);
        m.visitVarInsn(ALOAD,0);
        for (float f : new float[]{7f,4f,120f,1.25f}) m.visitLdcInsn(f);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"areaAttack","(FFFFZ)V",false);
        m.visitLabel(end);
    }

    @Test void matchesOnlyHitsInTheSelectedBranchAndKeepsTheirOriginalTiming() {
        var cls = fixture(MOB);
        var m = cls.visitMethod(ACC_PUBLIC,"aiStep","()V",null,null);
        var end = new Label();
        m.visitCode();
        damage(m,3,IF_ICMPNE);
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAnimation","()"+ANIM,false);
        m.visitFieldInsn(GETSTATIC,MOB,"PUNCH",ANIM);
        m.visitJumpInsn(IF_ACMPNE,end);
        damage(m,10,IF_ICMPLT);
        damage(m,28,IF_ICMPNE);
        damage(m,28,IF_ICMPNE);
        damage(m,72,IF_ICMPNE);
        damage(m,245,IF_ICMPNE);
        m.visitLabel(end);
        damage(m,100,IF_ICMPNE);
        finish(m);
        var script = StrikeFrames.inspect(new ClassReader(cls.toByteArray()));
        assertEquals(1,script.size());
        var hits = script.get("PUNCH").hits();
        assertEquals(2,hits.size());
        assertEquals(new StrikeFrames.Hit(28,7,120,1.25f,true),hits.get(0));
        assertEquals(72,hits.get(1).tick());
    }

    @Test void resolvesParticleHelpersOnlyOnTheSelectedFrame() {
        var cls = fixture(MOB);
        var m = cls.visitMethod(ACC_PUBLIC,"aiStep","()V",null,null);
        m.visitCode();
        var end = new Label();
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAnimation","()"+ANIM,false);
        m.visitFieldInsn(GETSTATIC,MOB,"PUNCH",ANIM);
        m.visitJumpInsn(IF_ACMPNE,end);
        damage(m,28,IF_ICMPNE);
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAnimationTick","()I",false);
        m.visitIntInsn(BIPUSH,17);
        m.visitJumpInsn(IF_ICMPNE,end);
        for (int i = 0; i < 2; i++) {
            m.visitVarInsn(ALOAD,0);
            m.visitMethodInsn(INVOKEVIRTUAL,MOB,"strikeParticles","()V",false);
        }
        m.visitLabel(end);
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"otherParticles","()V",false);
        finish(m);
        for (String name : new String[]{"strike","other"}) {
            m = cls.visitMethod(ACC_PUBLIC,name+"Particles","()V",null,null);
            m.visitCode();
            m.visitFieldInsn(GETSTATIC,"fixture/ParticleTypes",name,"Lfixture/SimpleParticleType;");
            m.visitMethodInsn(INVOKESTATIC,"fixture/Level","emit","(Lfixture/ParticleOptions;)V",false);
            finish(m);
        }
        var result = StrikeFrames.inspect(new ClassReader(cls.toByteArray()));
        assertEquals(java.util.List.of(new StrikeFrames.Particle(17,"fixture/ParticleTypes","strike")),
                result.get("PUNCH").particles());
    }

    @Test void matchesANumericAttackOnlyIfTheModelStartsItsAnimation() {
        var cls = fixture(MOB);
        var m = cls.visitMethod(ACC_PUBLIC,"onStateChange","()V",null,null);
        m.visitCode();
        var end = new Label();
        var start = new Label();
        m.visitVarInsn(ALOAD,0);
        m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAttackState","()I",false);
        m.visitLookupSwitchInsn(end,new int[]{15},new Label[]{start});
        m.visitLabel(start);
        m.visitVarInsn(ALOAD,0);
        m.visitFieldInsn(GETFIELD,MOB,"sweepAnimationState","Lfixture/AnimationState;");
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL,"fixture/AnimationState","start","(I)V",false);
        m.visitLabel(end);
        finish(m);
        m = cls.visitMethod(ACC_PUBLIC,"tick","()V",null,null);
        m.visitCode();
        for (int id : new int[]{15,16}) {
            var after = new Label();
            m.visitVarInsn(ALOAD,0);
            m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getAttackState","()I",false);
            m.visitIntInsn(BIPUSH,id);
            m.visitJumpInsn(IF_ICMPNE,after);
            damage(m,26,IF_ICMPNE);
            m.visitLabel(after);
        }
        finish(m);
        var result = StrikeFrames.inspect(new ClassReader(cls.toByteArray()));
        assertEquals(java.util.Set.of("#15_SWEEP"),result.keySet());
        assertEquals(26,result.get("#15_SWEEP").hits().get(0).tick());
    }

    @Test void goalWithItsOwnAnimationBindsOnlyWhenItsSelectorIsUnambiguous() {
        for (boolean ambiguous : new boolean[]{false,true}) {
            var cls = fixture(MOB+"$Strike");
            var m = cls.visitMethod(ACC_PUBLIC,"getAnimation","()"+ANIM,null,null);
            m.visitCode();
            if (ambiguous) {
                m.visitFieldInsn(GETSTATIC,MOB,"OTHER",ANIM);
                m.visitInsn(POP);
            }
            m.visitFieldInsn(GETSTATIC,MOB,"RIBS",ANIM);
            m.visitInsn(ARETURN);
            m.visitMaxs(0,0);
            m.visitEnd();
            m = cls.visitMethod(ACC_PUBLIC,"tick","()V",null,null);
            m.visitCode();
            damage(m,6,IF_ICMPNE);
            finish(m);
            var result = StrikeFrames.inspect(new ClassReader(cls.toByteArray()));
            assertEquals(!ambiguous,result.containsKey("RIBS"));
        }
    }

    @Test void elapsedUseTimeExcludesCooldownsAndOtherParameters() {
        for (int slot : new int[]{4,5}) {
            var scan = new WeaponUseProfile.Scan();
            var method = scan.visitMethod(ACC_PUBLIC, "releaseUsing",
                    "(Lx/ItemStack;Lx/Level;Lx/LivingEntity;I)V",null,null);
            method.visitMethodInsn(INVOKEVIRTUAL,"x/Item","getUseDuration","(Lx/ItemStack;)I",false);
            method.visitVarInsn(ILOAD,slot);
            method.visitInsn(ISUB);
            method.visitVarInsn(ISTORE,6);
            method.visitVarInsn(ILOAD,6);
            method.visitIntInsn(BIPUSH,59);
            method.visitJumpInsn(IF_ICMPLE,new Label());
            method.visitVarInsn(ILOAD,7);
            method.visitIntInsn(SIPUSH,800);
            method.visitJumpInsn(IF_ICMPLT,new Label());
            assertEquals(slot == 4 ? 60 : 0,scan.minimum);
        }
    }

    @Test void onlyUnambiguousReadOnlyItemChecksInCombatListenersSeeTheGrant() {
        for (String variant : new String[]{"direct","repeat","unrelated","store","ambiguous"}) {
            var cls = fixture("fixture/Listener");
            var m = cls.visitMethod(ACC_PUBLIC,"execute","()V",null,null);
            m.visitCode();
            for (int read = 0; read < 2; read++) {
                if (read > 0 && variant.equals("direct")) break;
                m.visitVarInsn(ALOAD,0);
                m.visitMethodInsn(INVOKEVIRTUAL,MOB,"getMainHandItem","()Lfixture/ItemStack;",false);
                if (variant.equals("store")) {
                    m.visitVarInsn(ASTORE,1);
                    m.visitVarInsn(ALOAD,1);
                }
                m.visitMethodInsn(INVOKEVIRTUAL,"fixture/ItemStack","getItem","()Lfixture/Item;",false);
                String key = read > 0 && variant.equals("ambiguous") ? "B" : "A";
                m.visitFieldInsn(GETSTATIC,"fixture/Items",key,"Lfixture/RegistryObject;");
                m.visitMethodInsn(INVOKEVIRTUAL,"fixture/RegistryObject","get","()Ljava/lang/Object;",false);
                var end = new Label();
                m.visitJumpInsn(IF_ACMPNE,end);
                m.visitLabel(end);
            }
            finish(m);
            if (!variant.equals("unrelated")) {
                var handler = cls.visitMethod(ACC_PUBLIC,"handle","(Lfixture/LivingAttackEvent;)V",null,null);
                handler.visitCode();
                finish(handler);
            }
            var result = CombatItemCheck.inspect(new ClassReader(cls.toByteArray()));
            if (variant.equals("repeat") || variant.equals("direct"))
                assertEquals(new CombatItemCheck.Reference("fixture/Items","A"),result.get("execute()V"));
            else assertTrue(result.isEmpty(),variant);
        }
    }

    @Test void remoteStartAndCancellationReferToTheSameAnimation() {
        var start = new StrikeCue(317,ResourceLocation.tryParse("example:guardian"),"PUNCH",
                new Vec3(1.25,72,-16.5),-27f,8888888888L,false);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            StrikeCue.encode(start,buffer);
            StrikeCue.encode(start.stop(),buffer);
            assertEquals(start,StrikeCue.decode(buffer));
            assertEquals(start.stop(),StrikeCue.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }
}
