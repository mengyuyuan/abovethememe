package com.abovethememe.photo;

import com.abovethememe.entity.ImpostorEntity;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;

/** Record what was visible at exposure. The role key is never the borrowed skin's UUID. */
final class PhotoFace {
    private static final String ACTOR="abovethememe:impostor";
    private static final String PLAYER="minecraft:player";

    static CompoundTag record(ImpostorEntity imp) {
        var row=FrameHistory.describe(imp,imp.getMimicProfileUuid(),imp.getMimicName());
        row.putBoolean("Crouch",imp.isCrouchMimicking());
        if (!imp.getSyncedHeldItem().isEmpty())
            row.putString("Hand",BuiltInRegistries.ITEM.getKey(imp.getSyncedHeldItem().getItem()).toString());
        boolean exposed=imp.isExposed() || Finger.quiet(imp,5);
        if (!exposed && imp.getMutationMask()==0 && !imp.isMelting() && imp.getGazeFreezeTicks()==0
                && Math.abs(imp.getNeckTiltDeg())<.01f && !imp.isVillagerDisguise()) {
            if (!imp.isPlayerDisguise()) creature(row,imp.getDisguiseKind());
        } else {
            // The articulated renderer needs the facial state, never the AI or its live target.
            row.putString("Mob",ACTOR);
            row.putString("Shape",imp.getDisguiseKind());
            if (!imp.isPlayerDisguise()) {
                row.remove("Name");
                row.remove("Skin");
            }
            row.putBoolean("Revealed",exposed);
            row.putFloat("Tilt",imp.getNeckTiltDeg());
            row.putFloat("Locked",imp.getLockedBodyYaw());
            row.putInt("Mask",imp.getMutationMask());
            row.putFloat("Progress",imp.getMutationProgress());
            row.putInt("Gaze",imp.getGazeFreezeTicks());
            row.putInt("Melt",imp.getMeltTicks());
            row.putInt("Variant",imp.getVillagerVariant());
        }
        return row;
    }

    private static void creature(CompoundTag row,String kind) {
        row.putString("Mob",kind);
        row.remove("Name");
        row.remove("Skin");
    }

    static void sleep(CompoundTag data,ImpostorEntity imp) {
        var face=record(imp);
        for (String key:new String[]{"Key","X","Y","Z"}) face.remove(key);
        face.putFloat("Eye",imp.getEyeHeight());
        data.put("Look",face);
    }

    /** Pre-0.18.19 negatives contain the disguise in the saved body only. */
    static void sleeping(CompoundTag row,CompoundTag data,CompoundTag body) {
        if (!ACTOR.equals(body.getString("id"))) return;
        if (data.contains("Look",10)) {
            var look=data.getCompound("Look");
            for (String field:look.getAllKeys()) {
                switch (field) {
                    case "Skin","Name","Hand","Body","Pitch","Yaw","Crouch","Swing","SwingProgress","Eye",
                         "Ground","Stride","Pace","Riding","Using","Sprint","Swim","Flying","Death",PhotoGesture.MOUTH,
                         "WearOFFHAND","WearHEAD","WearCHEST","WearLEGS","WearFEET",
                         "Shape","Revealed","Tilt","Locked","Mask","Progress","Gaze","Melt","Variant","Mob" ->
                        row.put(field,look.get(field).copy());
                }
            }
            if (!look.contains("Mob") && look.hasUUID("Skin")) row.remove("Mob");
            return;
        }
        var shape=body.getString("DisguiseKind");
        if (shape.isEmpty()) shape="minecraft:villager";
        var skin=row.getUUID("Key");
        try { skin=UUID.fromString(body.getString("MimicUuid")); }
        catch (IllegalArgumentException ignored) { }
        row.putUUID("Skin",skin);
        row.putString("Name",body.getString("MimicName"));
        var held=body.getCompound("MimicHeld").getString("id");
        if (!held.isEmpty()) row.putString("Hand",held);
        if (body.getBoolean("Exposed") || body.getInt("MutationMask")!=0 || body.getInt("MeltTicks")>0
                || shape.contains("villager") || shape.contains("wandering_trader")) {
            row.putString("Shape",shape);
            row.putBoolean("Revealed",body.getBoolean("Exposed"));
            row.putFloat("Tilt",body.getFloat("NeckTiltDeg"));
            row.putFloat("Locked",body.getFloat("LockedBodyYaw"));
            row.putInt("Mask",body.getInt("MutationMask"));
            row.putFloat("Progress",body.getInt("MutationMask")==0?0:1);
            row.putInt("Melt",body.getInt("MeltTicks"));
            row.putInt("Variant",body.getInt("VillagerVariant"));
        } else if (PLAYER.equals(shape)) {
            row.remove("Mob");
            row.putFloat("Eye",1.62f);
        } else creature(row,shape);
    }

    // The tracking panel only identifies the surface in this frame. Old photos can
    // have a stale player name under a villager or animal disguise.
    static String kind(CompoundTag pose) {
        String mob=pose.getString("Mob");
        if (!ACTOR.equals(mob)) return mob;
        String shape=pose.getString("Shape");
        return PLAYER.equals(shape) || ACTOR.equals(shape)?"":shape;
    }
    static String name(CompoundTag pose) {
        if (!kind(pose).isEmpty()) return "";
        return pose.getString("Name");
    }
}
