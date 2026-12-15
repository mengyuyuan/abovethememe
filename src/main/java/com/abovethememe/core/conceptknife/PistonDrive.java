package com.abovethememe.core.conceptknife;

import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.PistonParts.Part;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;

/** One source of movement for a tool, a meal, a creature or an unpowered surface.
 * Only the endpoint selection differs. No virtual base or temporary head. */
public final class PistonDrive {
    static final String TAG="abovethememe:piston_drive";
    private static final String PUSH="piston_move|push|推出方块", PULL="piston_move|pull|回拉方块";

    private PistonDrive() {}

    static boolean skill(String spec) { return PUSH.equals(spec) || PULL.equals(spec); }
    private static String spec(Part part) { return part==Part.PUSH ? PUSH : PULL; }

    private static boolean has(LivingEntity owner,Part part) {
        var cap=SeveredCapabilityProvider.get(owner).orElse(null);
        return cap!=null && cap.getBorrowedActiveSkills().contains(spec(part));
    }

    private static boolean bind(LivingEntity owner,Part part,boolean install) {
        var cap=SeveredCapabilityProvider.get(owner).orElse(null);
        if (cap==null || cap.getBorrowedActiveSkills().contains(spec(part))==install) return false;
        if (install) cap.addBorrowedActiveSkill(spec(part));
        else cap.removeBorrowedActiveSkill(spec(part));
        SeveredCapabilityProvider.syncToPersistentData(owner,cap);
        ConceptKnifeDispatcher.syncSever(owner);
        return true;
    }

    static String describe(Focus f,Part part) {
        if (f.item() && (ConceptRules.stroke(f.stack())&part.bit)!=0)
            return DeathMeal.canEat(f.stack()) ? "吃完沿准星发动一次并由食用者继承，中断可取回"
                    : RightClickBinding.hint(f.stack(),"piston:"+part.key,"右键沿准星发动，保留原物品优先交互");
        if (f.target() instanceof LivingEntity living && has(living,part)) {
            if (living instanceof Player) return "按技能键沿准星发动，多个技能可切换";
            return living instanceof Chicken ? "每次下蛋沿鸡的朝向发动" : "落地时沿生物朝向发动";
        }
        if (f.block()) return surfaces(f.level()).describe(f.pos(),part);
        return null;
    }

    static boolean toggle(Focus f,Part part,boolean install) {
        if (f.item()) {
            int mask=ConceptRules.stroke(f.stack());
            if (((mask&part.bit)!=0)==install) return false;
            ConceptRules.stroke(f.stack(),mask^part.bit);
            if (!install) RightClickBinding.prune(f.stack());
            return true;
        }
        if (f.target() instanceof LivingEntity living) return bind(living,part,install);
        if (!f.block() || !f.level().hasChunkAt(f.pos()) || f.level().isEmptyBlock(f.pos())) return false;
        return surfaces(f.level()).toggle(f,part,install);
    }

    static PistonSurfaces surfaces(ServerLevel level) {
        return BlockSeverSavedData.get(level).pistons.surfaces;
    }

    static boolean cast(ServerPlayer who,String skill) {
        Part part=PUSH.equals(skill) ? Part.PUSH : Part.PULL;
        return has(who,part) && aim(who,part.bit);
    }

    public static boolean use(Player player,ItemStack item) {
        if (!(player instanceof ServerPlayer who)) return false;
        int mask=ConceptRules.stroke(item);
        return mask!=0 && !DeathMeal.canEat(item) && aim(who,mask);
    }

    public static int meal(ItemStack item) {
        int mask=ConceptRules.stroke(item);
        return mask!=0 && DeathMeal.canEat(item) ? mask : 0;
    }

    // Called only after finishUsingItem returns, never on release/interruption.
    public static void eaten(LivingEntity user,ItemStack serving,ItemStack result,int mask) {
        if (mask==0 || !(user.level() instanceof ServerLevel level)) return;
        if (!serving.isEmpty()) ConceptRules.stroke(serving,0);
        if (result!=serving && ConceptRules.stroke(result)==mask) ConceptRules.stroke(result,0);
        if (user instanceof ServerPlayer player) aim(player,mask);
        else forward(user,mask);
        for (var part:Part.values()) {
            if (!part.portable() || (mask&part.bit)==0) continue;
            if (!user.isAlive() || !bind(user,part,true))
                ConceptKnifeDispatcher.returnFromMeal(level,user,part.sheet());
        }
    }

    public static void laid(Chicken chicken) {
        automatic(chicken);
        ActionRoutes.natural(chicken,false);
    }

    static void landed(LivingEntity entity) {
        ActionRoutes.natural(entity,true);
        if (!(entity instanceof Player || entity instanceof Chicken)) automatic(entity);
    }

    private static void automatic(LivingEntity living) {
        if (!(living.level() instanceof ServerLevel) || !living.isAlive()) return;
        SignalGrants.natural(living);
        int mask=(has(living,Part.PUSH) ? Part.PUSH.bit : 0) | (has(living,Part.PULL) ? Part.PULL.bit : 0);
        if (mask!=0) forward(living,mask);
    }

    private static void forward(LivingEntity living,int mask) {
        if (!(living.level() instanceof ServerLevel level)) return;
        Direction face=living.getDirection();
        var at=living.blockPosition();
        boolean push=(mask&Part.PUSH.bit)!=0;
        if (push && move(level,at.relative(face),face,null,false)) return;
        if ((mask&Part.PULL.bit)!=0) move(level,at.relative(face,2),face.getOpposite(),null,true);
    }

    static boolean aim(ServerPlayer player,int mask) {
        var eye=player.getEyePosition();
        var view=Vec3.directionFromRotation(player.getXRot(),player.getYRot());
        var hit=player.level().clip(new ClipContext(eye,
                eye.add(view.scale(ConceptRules.reach(player))),ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,player));
        if (hit.getType()!=HitResult.Type.BLOCK) return false;
        Direction face=hit.getDirection();
        // When both sheets are present, try pushing first, then pulling if blocked.
        if ((mask&Part.PUSH.bit)!=0 && move(player.serverLevel(),hit.getBlockPos(),face.getOpposite(),player,false))
            return true;
        return (mask&Part.PULL.bit)!=0 && move(player.serverLevel(),hit.getBlockPos(),face,player,true);
    }

    static boolean move(ServerLevel level,BlockPos from,Direction dir,ServerPlayer actor,boolean pulling) {
        var to=from.relative(dir);
        if (!level.isLoaded(from) || !level.isLoaded(to) || !level.isInWorldBounds(from) || !level.isInWorldBounds(to)
                || !level.getWorldBorder().isWithinBounds(from) || !level.getWorldBorder().isWithinBounds(to)
                || !level.isEmptyBlock(to) || level.isEmptyBlock(from)) return false;
        if (actor!=null && (!level.mayInteract(actor,from) || !level.mayInteract(actor,to))) return false;
        var book=BlockSeverSavedData.get(level).pistons;
        if (book.bound(from) || book.bound(to) || !MovingBody.unattached(level,from)
                || !MovingBody.unattached(level,to)) return false;
        var state=level.getBlockState(from);
        if (state.getBlock() instanceof MinedEntityBlock) return MovingBody.move(level,from,dir,true);
        if (pulling && state.getPistonPushReaction()==net.minecraft.world.level.material.PushReaction.PUSH_ONLY) return false;
        if (state.hasBlockEntity() || state.is(Blocks.MOVING_PISTON) || state.is(Blocks.PISTON_HEAD)) return false;
        // Leave assemblies intact until all their attached records can travel together.
        var path=new PistonStructureResolver(level,from.relative(dir.getOpposite()),dir,true);
        if (!path.resolve() || !path.getToDestroy().isEmpty()
                || path.getToPush().size()!=1 || !path.getToPush().get(0).equals(from)) return false;
        var progress=Blocks.MOVING_PISTON.defaultBlockState().setValue(MovingPistonBlock.FACING,dir);
        if (!level.setBlock(to,progress,Block.UPDATE_MOVE_BY_PISTON|Block.UPDATE_KNOWN_SHAPE)) return false;
        BlockSurfaces.shift(level,from,to,state);
        if (!level.setBlock(from,Blocks.AIR.defaultBlockState(),
                Block.UPDATE_MOVE_BY_PISTON|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_CLIENTS)) {
            BlockSurfaces.shift(level,to,from,state);
            level.removeBlock(to,false);
            return false;
        }
        level.setBlockEntity(MovingPistonBlock.newMovingBlockEntity(to,progress,state,dir,true,false));
        level.sendBlockUpdated(to,Blocks.AIR.defaultBlockState(),progress,Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(from,state.getBlock());
        level.updateNeighborsAt(to,progress.getBlock());
        return true;
    }
}
