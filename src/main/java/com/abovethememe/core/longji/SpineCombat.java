package com.abovethememe.core.longji;

import com.abovethememe.entity.SpineProjection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;

import java.util.List;

/** Reject weapon use before ammo or durability is spent. Also catch shots from offhand,
 * grafts and mod keybinds that never invoke Item.use. Ordinary utility items still work. */
final class SpineCombat {
    private SpineCombat() {}

    private static TagKey<Item> tag(String id) {
        return TagKey.create(Registries.ITEM,ResourceLocation.parse(id));
    }

    private static final List<TagKey<Item>> RANGED=List.of(
            tag("abovethememe:ranged_weapons"), tag("c:tools/ranged_weapons"),
            tag("c:tools/bow"), tag("c:tools/crossbow"), tag("c:tools/ranged_weapon"), tag("forge:tools/bows"),
            tag("forge:tools/crossbows"), tag("forge:guns"), tag("c:guns"));

    static boolean meleeOnly(Player p) {
        return p.getVehicle() instanceof SpineProjection || SpineBody.giant(p) || SpineEvents.mindless(p)
                || SpineDuel.marked(p);
    }

    static boolean ranged(ItemStack stack) {
        if(stack.isEmpty()) return false;
        var item=stack.getItem();
        if(item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof ThrowablePotionItem
                || item instanceof SnowballItem || item instanceof EggItem) return true;
        for(var tag:RANGED) if(stack.is(tag)) return true;
        var id=BuiltInRegistries.ITEM.getKey(item);
        if(id.getNamespace().equals("minecraft")) return id.getPath().equals("wind_charge");
        // The Concept Blade borrows the bow animation to charge a cut.
        if(id.getNamespace().equals("abovethememe")) return false;
        return switch(stack.getUseAnimation()) {
            case BOW, CROSSBOW, SPEAR -> true;
            default -> false;
        };
    }

    static boolean denyLaunch(Projectile shot) {
        if(shot instanceof ThrownEnderpearl || shot instanceof ThrownExperienceBottle || shot instanceof FishingHook
                || shot instanceof FireworkRocketEntity rocket && !rocket.isShotAtAngle()) return false;
        var owner=shot.getOwner();
        return owner instanceof Player p ? meleeOnly(p) : owner instanceof LivingEntity mob && SpineDuel.engaged(mob);
    }

    static boolean denyDamage(LivingEntity victim,DamageSource source) {
        if(source.getEntity() instanceof net.minecraft.world.entity.Mob mob && SpineDuel.engaged(mob))
            return source.getDirectEntity()!=mob || source.is(DamageTypeTags.IS_PROJECTILE)
                    || !mob.getBoundingBox().inflate(2).intersects(victim.getBoundingBox());
        if(!(source.getEntity() instanceof Player p) || p==victim || !meleeOnly(p)) return false;
        if(source.getDirectEntity() instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE)) return true;
        // Allow only the awakening impact and the local landing wave, not arbitrary magic.
        if(source.getDirectEntity() instanceof SpineProjection e && e.bearerId()==p.getId()
                && (e.form()==SpineForm.NINE || e.form()==SpineForm.STOMP)) return false;
        // Some modded guns and spells raycast without creating a Projectile at all.
        // Compare actual collision boxes, so large melee targets need not have nearby centres.
        double reach=SpineEvents.reach(p).getValue()+(p.isCreative()?.5:0);
        return victim.getBoundingBox().distanceToSqr(p.getEyePosition())>reach*reach;
    }
}
