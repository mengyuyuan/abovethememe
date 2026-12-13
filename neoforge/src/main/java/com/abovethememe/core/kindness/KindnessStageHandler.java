package com.abovethememe.core.kindness;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.BitterPotatoAshItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.item.ConceptKnifeItem;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.MadubiaoBadgeItem;
import com.abovethememe.item.MinedEntityBlockItem;
import com.abovethememe.item.OobArchiveBookItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.MonologueToastPacket;
import com.abovethememe.registry.ModDamageTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class KindnessStageHandler {
    private static final UUID ZEALOUS_SPEED_UUID = UUID.fromString("9c5d3a70-2e7e-4d1a-a6a4-7b1f09a01001");
    public static final String TAG_STAGE3_BLISS_TICKS = "abovethememe:stage3_bliss_ticks";
    public static final String TAG_ASCENSION_COUNTDOWN = "abovethememe:over_kindness_countdown";
    public static final String TAG_MOB_BLISS_TICKS = "abovethememe:mob_bliss_ticks";

    private KindnessStageHandler() {
    }

    public static void clearAscensionState(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        CompoundTag pd = entity.getPersistentData();
        pd.remove(TAG_STAGE3_BLISS_TICKS);
        pd.remove(TAG_ASCENSION_COUNTDOWN);
        pd.remove(TAG_MOB_BLISS_TICKS);
    }

    public static boolean isAscensionInterruptible(@javax.annotation.Nullable LivingEntity entity) {
        return entity != null && entity.getPersistentData().getInt(TAG_ASCENSION_COUNTDOWN) > 0;
    }

    public static boolean interruptAscension(ServerLevel level, LivingEntity entity, IKindnessCapability cap) {
        if (level == null || entity == null || cap == null || !isAscensionInterruptible(entity)) {
            return false;
        }
        recover(level,entity,cap);
        return true;
    }

    private static void recover(ServerLevel level,LivingEntity entity,IKindnessCapability cap) {
        cap.setAllowOverKindnessDeath(false);
        cap.setFullyTransformed(false);
        cap.setKindnessProgress(75.0f);
        clearAscensionState(entity);
        KindnessCapabilityProvider.syncToPersistentData(entity, cap);
        KindnessManager.syncEntity(entity);
        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                level, entity, "OOB-Kindness", cap.getStage(), cap.getKindnessProgress());
        level.playSound(null, entity.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.9f, 0.75f);
        if (entity instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.ascension_interrupted")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    public static void tickInfectedEntity(ServerLevel level, LivingEntity entity, IKindnessCapability cap) {
        if (!entity.isAlive() || entity.isRemoved()) {
            return;
        }
        if (KindnessManager.isWorldContained(level)) {
            clearAscensionState(entity);
            if (cap.isFullyTransformed()) {
                return;
            }
            if (cap.getKindnessProgress() > 0.0f) {
                cap.setKindnessProgress(cap.getKindnessProgress() - 0.5f);
            }
            if (cap.getKindnessProgress() <= 0.0f) {
                removeSpeedBoost(entity);
                cap.setInfected(false);
                cap.setSwordHost(false);
                cap.setBoundSwordUuid(null);
                cap.setAttractedToSwordUuid(null);
                cap.setAllowOverKindnessDeath(false);
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
                KindnessManager.syncEntity(entity);
            } else if ((entity.tickCount + entity.getId()) % 20 == 0) {
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
                KindnessManager.syncEntity(entity);
            }
            return;
        }
        int prevStage = cap.getStage();
        boolean wasLocked = cap.isFullyTransformed() || cap.getKindnessProgress() >= 100.0f;
        // Progress grows smoothly: +1.2 per second (+0.06 per tick), scaled by World Law spread_rate
        double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
        cap.setKindnessProgress(cap.getKindnessProgress() + (float) (0.06 * spreadRate));
        int stage = cap.getStage();

        if (entity instanceof Player player) {
            tickBoundPlayer(level, player, cap, stage);
        } else {
            tickInfectedMob(level, entity, cap, stage);
        }
        stage = cap.getStage();

        if (stage != prevStage || (!wasLocked && cap.isFullyTransformed())) {
            com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                    level, entity, "OOB-Kindness", stage, cap.getKindnessProgress());
        }
        if (stage != prevStage) {
            KindnessCapabilityProvider.syncToPersistentData(entity, cap);
            KindnessManager.syncEntity(entity);
            if (entity instanceof ServerPlayer sp) {
                ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".monologue.stage" + stage));
            }
        } else if ((!wasLocked && cap.isFullyTransformed())
                || (entity instanceof ServerPlayer && (entity.tickCount + entity.getId()) % 20 == 0)) {
            KindnessCapabilityProvider.syncToPersistentData(entity, cap);
            KindnessManager.syncEntity(entity);
        }
    }

    private static void tickBoundPlayer(ServerLevel level, Player player, IKindnessCapability cap, int stage) {
        int idOffset = Math.abs(player.getId());

        // Stage 1-3 periodic monologue hint
        if (player instanceof ServerPlayer sp && (player.tickCount + idOffset) % 300 == 0) {
            ModNetwork.sendToPlayer(sp, new MonologueToastPacket("message." + AboveTheMemeMod.MOD_ID + ".monologue.stage" + stage));
        }

        if (player.isSpectator()) {
            clearAscensionState(player);
            return;
        }

        // Stage 2+: +25% speed attribute & golden ring particles + forcibly share 10% current HP while respecting min health floor
        if (stage >= 2) {
            ensureSpeedBoost(player);
            if ((player.tickCount + idOffset) % 10 == 0) {
                double angle = (player.tickCount * 0.35) % (Math.PI * 2);
                double r = Math.max(0.6, player.getBbWidth() * 0.8);
                level.sendParticles(ParticleTypes.WAX_ON,
                        player.getX() + Math.cos(angle) * r,
                        player.getY() + player.getBbHeight() * 0.7,
                        player.getZ() + Math.sin(angle) * r,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        boolean willing = DevotionRules.willing(player);
        if (stage >= 2 && willing && (player.tickCount + idOffset) % 60 == 0) {
            double floor = ServerConfig.PLAYER_MIN_HEALTH_FLOOR.get();
            if (player.getHealth() > floor + 0.5f) {
                List<LivingEntity> injured = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                        e -> e.getHealth() < e.getMaxHealth() * 0.8f && DevotionRules.accepts(player,e,cap.getKindnessProgress()>=85)
                                && player.hasLineOfSight(e));
                if (!injured.isEmpty()) {
                    LivingEntity target = injured.stream().min(Comparator.comparingDouble(e->e.getHealth()/e.getMaxHealth())).orElseThrow();
                    float gift = (float) Math.min(player.getHealth() - floor, player.getHealth() * 0.10f);
                    if (gift > 0.25f) {
                        player.setHealth(player.getHealth() - gift);
                        SinScoreTracker.addRedemption(player,20);
                        target.setHealth(Math.min(target.getMaxHealth(), target.getHealth() + gift * 1.5f));
                        level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight(), target.getZ(), 4, 0.25, 0.25, 0.25, 0.02);
                    }
                }
            }
        }

        // A miner gets a replacement during stage two. Stage three also distributes ordinary alms.
        boolean alms = stage>=3 && (player.tickCount+idOffset)%160==0;
        if (stage>=2 && willing && (alms || (player.tickCount+idOffset)%160==80)) {
            tossConsumableAlms(level,player,cap,!alms);
        }

        // Stage 3: passive 1 HP/s self-heal + 8-block healing/cleanse aura + every 8s (160 ticks) toss alms/XP + 10s interruptible Over-Kindness ascension
        if (stage >= 3) {
            if ((player.tickCount + idOffset) % 20 == 0) {
                if (player.getHealth() < player.getMaxHealth()) {
                    player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + 1.0f));
                }
                AABB auraBox = player.getBoundingBox().inflate(8.0);
                for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, auraBox,
                        e -> willing && DevotionRules.accepts(player,e,cap.getKindnessProgress()>=85))) {
                    if (ally.getHealth() < ally.getMaxHealth()) {
                        ally.setHealth(Math.min(ally.getMaxHealth(), ally.getHealth() + 2.0f));
                    }
                    List<MobEffectInstance> toRemove = new ArrayList<>();
                    for (MobEffectInstance inst : ally.getActiveEffects()) {
                        if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                            toRemove.add(inst);
                        }
                    }
                    for (MobEffectInstance bad : toRemove) {
                        ally.removeEffect(bad.getEffect());
                    }
                }
            }
            if (ServerConfig.ENABLE_PLAYER_OVER_KINDNESS_ASCENSION.get()
                    && !cap.hasAscendedOnce()
                    && cap.getKindnessProgress() >= 100.0f) {
                CompoundTag pd = player.getPersistentData();
                int blissTicks = pd.getInt(TAG_STAGE3_BLISS_TICKS) + 1;
                pd.putInt(TAG_STAGE3_BLISS_TICKS, blissTicks);
                if (blissTicks >= (DevotionRules.waitingForFlower(player)?440:240)) {
                    int countdown = pd.getInt(TAG_ASCENSION_COUNTDOWN);
                    countdown = (countdown <= 0) ? 200 : (countdown - 1);
                    pd.putInt(TAG_ASCENSION_COUNTDOWN, countdown);
                    if (countdown > 0 && countdown % 20 == 0) {
                        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
                                14, 0.55, 0.75, 0.55, 0.04);
                        level.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.1, player.getZ(),
                                8, 0.65, 0.5, 0.65, 0.04);
                        level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + player.getBbHeight() + 0.3, player.getZ(),
                                3, 0.3, 0.2, 0.3, 0.02);
                        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12.0),
                                e -> willing && DevotionRules.accepts(player,e,true))) {
                            if (ally.getHealth() < ally.getMaxHealth()) {
                                ally.setHealth(Math.min(ally.getMaxHealth(), ally.getHealth() + 4.0f));
                            }
                        }
                        float pitch = 1.1f + ((200 - countdown) / 200.0f) * 0.7f;
                        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                                SoundSource.PLAYERS, 0.8f, pitch);
                        if (player instanceof ServerPlayer sp) {
                            int sec = Math.max(1, (countdown + 19) / 20);
                            KindnessAid.warn(level,player,sec);
                            sp.displayClientMessage(Component.translatable(
                                    "message." + AboveTheMemeMod.MOD_ID + ".kindness.ascension_countdown", sec)
                                    .withStyle(ChatFormatting.GOLD), true);
                        }
                    } else if (countdown <= 0) {
                        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(16.0),
                                e -> willing && DevotionRules.accepts(player,e,true))) {
                            ally.setHealth(ally.getMaxHealth());
                            level.sendParticles(ParticleTypes.HEART, ally.getX(), ally.getY() + ally.getBbHeight(), ally.getZ(),
                                    6, 0.35, 0.35, 0.35, 0.03);
                        }
                        level.sendParticles(ParticleTypes.CHERRY_LEAVES, player.getX(), player.getY() + 1.0, player.getZ(),
                                40, 1.2, 1.0, 1.2, 0.08);
                        clearAscensionState(player);
                        if (!triggerOverKindnessDeath(level, player, cap)) return;
                        cap.setAscendedOnce(true);
                        cap.setAllowOverKindnessDeath(false);
                        KindnessCapabilityProvider.syncToPersistentData(player, cap);
                    }
                }
            } else {
                clearAscensionState(player);
            }
        } else {
            clearAscensionState(player);
        }
    }

    private static void tossConsumableAlms(ServerLevel level,Player player,IKindnessCapability cap,boolean urgent) {
        boolean universal=cap.getKindnessProgress()>=85;
        if (DevotionRules.hasChest(player)) {
            if (urgent) return;
            var chest=DevotionRules.chest(level,player);
            if (chest==null) return;
            int i=KindnessAid.slot(player,null,universal,false);
            if (i<0) return;
            ItemStack offered=player.getInventory().getItem(i);
            if (DevotionRules.put(chest,offered.copyWithCount(1),player)) {
                offered.shrink(1);
                player.getInventory().setChanged();
            }
            return;
        }
        var recipients=level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(10),
                e->!SinScoreTracker.isExemptEntity(e) && DevotionRules.accepts(player,e,universal)
                        && (universal || e.getHealth()<e.getMaxHealth()
                            || player instanceof ServerPlayer sp && KindnessAid.canHelp(sp,e))
                        && player.hasLineOfSight(e));
        recipients.sort(Comparator.comparingDouble(KindnessAid::priority));
        boolean sharedXp=false;
        for (var recipient:recipients) {
            Vec3 from=player.getEyePosition();
            Vec3 vel=recipient.position().subtract(from).normalize().scale(.35).add(0,.15,0);
            if (!urgent && !sharedXp && DevotionRules.sharesXp(player) && player.totalExperience>=5) {
                int xpShare=Math.min(player.totalExperience,3+level.random.nextInt(5));
                player.giveExperiencePoints(-xpShare);
                ExperienceOrb orb=new ExperienceOrb(level,from.x,from.y-.2,from.z,xpShare);
                orb.setDeltaMovement(vel);
                level.addFreshEntity(orb);
                sharedXp=true;
            }
            if (recipient instanceof ServerPlayer other && player instanceof ServerPlayer donor) {
                if (!KindnessAid.offer(donor,other,urgent)) continue;
            } else {
                if (urgent) continue;
                int i=KindnessAid.slot(player,recipient,universal,false);
                if (i<0) continue;
                var offered=player.getInventory().getItem(i);
                var dropped=new ItemEntity(level,from.x,from.y-.2,from.z,offered.copyWithCount(1));
                dropped.setPickUpDelay(20);
                dropped.setDeltaMovement(vel);
                if (!level.addFreshEntity(dropped)) return;
                offered.shrink(1);
                player.getInventory().setChanged();
            }
            recipient.setHealth(Math.min(recipient.getMaxHealth(),recipient.getHealth()+4));
            level.sendParticles(ParticleTypes.HEART,recipient.getX(),recipient.getEyeY(),recipient.getZ(),5,.25,.25,.25,.02);
            return;
        }
    }

    static boolean canOffer(ItemStack stack,boolean universal) {
        if (stack.isEmpty() || isProtectedAlmsStack(stack) || KindnessAid.marked(stack) || StackData.hasCustomHoverName(stack)) return false;
        if (stack.getItem() instanceof PotionItem) {
            var effects=PotionUtils.getMobEffects(stack);
            return !effects.isEmpty() && effects.stream().allMatch(e->e.getEffect().value().getCategory()==MobEffectCategory.BENEFICIAL);
        }
        if (StackData.hasTag(stack) || StackData.hasCustomHoverName(stack) || stack.isEnchanted()) return false;
        return StackData.isEdible(stack) || universal && isAlmsValuable(stack);
    }

    private static boolean isProtectedAlmsStack(ItemStack stack) {
        if (stack.isDamageableItem() || stack.isEnchanted()) {
            return true;
        }
        if (ConceptBladeAttachment.isAttached(stack) || ConceptItemGrafting.hasAnyGraft(stack)) {
            return true;
        }
        var item = stack.getItem();
        return item instanceof KindnessSwordItem
                || item instanceof ConceptKnifeItem
                || item instanceof ContainmentBoxItem
                || item instanceof OobArchiveBookItem
                || item instanceof JsonTraitPaperItem
                || item instanceof SeveredHealthBarItem
                || item instanceof MinedEntityBlockItem
                || item instanceof BitterPotatoItem
                || item instanceof BitterPotatoAshItem
                || item instanceof MadubiaoBadgeItem;
    }

    private static boolean isAlmsValuable(ItemStack stack) {
        return stack.is(Items.DIAMOND)
                || stack.is(Items.EMERALD)
                || stack.is(Items.GOLD_INGOT)
                || stack.is(Items.IRON_INGOT)
                || stack.is(Items.LAPIS_LAZULI)
                || stack.is(Items.AMETHYST_SHARD)
                || stack.is(Items.REDSTONE)
                || stack.is(Items.COAL)
                || stack.is(ItemTags.FLOWERS);
    }

    private static void tickInfectedMob(ServerLevel level, LivingEntity entity, IKindnessCapability cap, int stage) {
        int idOffset = Math.abs(entity.getId());

        // Stage 1+: Super regeneration every 20 ticks (5% maxHP + 2.0, bypasses anti-heal via direct setHealth)
        if ((entity.tickCount + idOffset) % 20 == 0 && entity.getHealth() < entity.getMaxHealth()) {
            float heal = entity.getMaxHealth() * 0.05f + 2.0f;
            entity.setHealth(Math.min(entity.getMaxHealth(), entity.getHealth() + heal));
            level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(), 2, 0.3, 0.3, 0.3, 0.01);
        }

        // Stage 2+: +25% speed attribute & golden ring particles
        if (stage >= 2) {
            ensureSpeedBoost(entity);
            if ((entity.tickCount + idOffset) % 10 == 0) {
                double angle = (entity.tickCount * 0.35) % (Math.PI * 2);
                double r = Math.max(0.6, entity.getBbWidth() * 0.8);
                level.sendParticles(ParticleTypes.WAX_ON,
                        entity.getX() + Math.cos(angle) * r,
                        entity.getY() + entity.getBbHeight() * 0.7,
                        entity.getZ() + Math.sin(angle) * r,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
        }

        boolean willing=DevotionRules.willing(entity);
        // Stage 3: 8-block healing aura & cleanse harmful effects every 20 ticks
        if (stage >= 3 && (entity.tickCount + idOffset) % 20 == 0) {
            AABB auraBox = entity.getBoundingBox().inflate(8.0);
            List<LivingEntity> allies = level.getEntitiesOfClass(LivingEntity.class, auraBox,
                    e -> willing && DevotionRules.accepts(entity,e,cap.getKindnessProgress()>=85));
            for (LivingEntity ally : allies) {
                if (ally.getHealth() < ally.getMaxHealth()) {
                    ally.setHealth(Math.min(ally.getMaxHealth(), ally.getHealth() + 2.0f));
                }
                List<MobEffectInstance> toRemove = new ArrayList<>();
                for (MobEffectInstance inst : ally.getActiveEffects()) {
                    if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                        toRemove.add(inst);
                    }
                }
                for (MobEffectInstance bad : toRemove) {
                    ally.removeEffect(bad.getEffect());
                }
            }
        }

        // Loot dispensation countdown
        int cd = cap.getNextDropCooldownTicks();
        if (cd > 0) {
            cap.setNextDropCooldownTicks(cd - 1);
        } else if (cap.getDevotionDropsLeft() > 0 || isInfiniteDropsConfigured(entity)) {
            if (willing && KindnessLootDispenser.distribute(level,entity)) {
                double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
                cap.setKindnessProgress(cap.getKindnessProgress() + (float) (8.0 * spreadRate));
                if (cap.getDevotionDropsLeft() > 0) {
                    cap.setDevotionDropsLeft(cap.getDevotionDropsLeft() - 1);
                }
                int nextCd = stage >= 3 ? 160 + level.random.nextInt(100) : 300 + level.random.nextInt(200);
                cap.setNextDropCooldownTicks(nextCd);
                KindnessCapabilityProvider.syncToPersistentData(entity, cap);
            } else {
                cap.setNextDropCooldownTicks(60);
            }
        }

        // Stage 3: extreme devotion life sacrifice when bound as sword host & drops exhausted or over-devoted
        if (stage >= 3 && willing && cap.isSwordHost() && (entity.tickCount + idOffset) % 40 == 0) {
            List<LivingEntity> woundedFriends = level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(8.0),
                    e -> e.getHealth() < e.getMaxHealth() && DevotionRules.accepts(entity,e,cap.getKindnessProgress()>=85));
            if (!woundedFriends.isEmpty()) {
                float sacrifice = Math.max(4.0f, entity.getMaxHealth() * 0.08f);
                for (LivingEntity friend : woundedFriends) {
                    friend.setHealth(Math.min(friend.getMaxHealth(), friend.getHealth() + sacrifice));
                }
                float remaining = entity.getHealth() - sacrifice;
                if (remaining <= 0.0f) {
                    clearAscensionState(entity);
                    triggerOverKindnessDeath(level, entity, cap);
                    return;
                } else {
                    entity.setHealth(remaining);
                }
            }
        }

        // Stage 3: non-host infected mobs also autonomously ascend once all devotion drops are exhausted at 100% progress
        if (ServerConfig.ENABLE_MOB_AUTONOMOUS_ASCENSION.get()
                && stage >= 3
                && cap.getDevotionDropsLeft() <= 0
                && !isInfiniteDropsConfigured(entity)
                && cap.getKindnessProgress() >= 100.0f
                && (entity.tickCount + idOffset) % 20 == 0) {
            CompoundTag pd = entity.getPersistentData();
            int mobBliss = pd.getInt(TAG_MOB_BLISS_TICKS) + 20;
            pd.putInt(TAG_MOB_BLISS_TICKS, mobBliss);
            level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + entity.getBbHeight() * 0.7, entity.getZ(), 6, 0.4, 0.5, 0.4, 0.03);
            level.sendParticles(ParticleTypes.HEART, entity.getX(), entity.getY() + entity.getBbHeight() + 0.3, entity.getZ(), 2, 0.25, 0.2, 0.25, 0.02);
            if (mobBliss >= 300) {
                clearAscensionState(entity);
                level.playSound(null, entity.blockPosition(), SoundEvents.ALLAY_DEATH, SoundSource.NEUTRAL, 0.9f, 1.25f);
                triggerOverKindnessDeath(level, entity, cap);
            }
        }
    }

    public static boolean triggerOverKindnessDeath(ServerLevel level, LivingEntity entity, IKindnessCapability cap) {
        if (com.abovethememe.core.anomaly.AnomalyRules.spareLastGift(level,entity) || DevotionRules.useFlower(entity)) {
            recover(level,entity,cap);
            level.sendParticles(ParticleTypes.CHERRY_LEAVES,entity.getX(),entity.getEyeY(),entity.getZ(),30,.4,.7,.4,.02);
            return false;
        }
        cap.setAllowOverKindnessDeath(true);
        var okSrc = ModDamageTypes.overKindness(level);
        ModMechanicSeverHandler.executeConceptBypassHit(
                entity, okSrc, Float.MAX_VALUE,
                () -> entity.hurt(okSrc, Float.MAX_VALUE), true);
        if (entity.isAlive() && !entity.isRemoved()) {
            ModMechanicSeverHandler.forceConceptKill(entity, okSrc);
        }
        level.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 1.0, entity.getZ(), 40, 0.8, 1.0, 0.8, 0.12);
        return true;
    }

    private static boolean isInfiniteDropsConfigured(LivingEntity entity) {
        boolean boss = com.abovethememe.core.sin.SinScoreTracker.isBossEntity(entity);
        return boss ? ServerConfig.BOSS_MAX_DROPS.get() == 0 : ServerConfig.NORMAL_MOB_MAX_DROPS.get() == 0;
    }

    private static void ensureSpeedBoost(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && Port.getModifier(speed, ZEALOUS_SPEED_UUID) == null) {
            speed.addTransientModifier(Port.modifier(ZEALOUS_SPEED_UUID, "Kindness Zealous Speed", 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static void removeSpeedBoost(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            Port.removeModifier(speed, ZEALOUS_SPEED_UUID);
        }
    }

    public static boolean isFriendlyOrKind(LivingEntity entity) {
        if (entity instanceof Player || entity instanceof AbstractVillager || entity instanceof Animal || entity instanceof TamableAnimal) {
            return true;
        }
        return KindnessCapabilityProvider.get(entity).map(IKindnessCapability::isInfected).orElse(false);
    }
}
