package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContactBehaviorTest {
    @Test void vanillaAndInheritedContactsCanBeVerifiedWithoutRunningThem() {
        assertTrue(ContactBehavior.verified(MagmaBlock.class));
        assertTrue(ContactBehavior.verified(CampfireBlock.class));
        assertTrue(ContactBehavior.verified(CactusBlock.class));
        assertTrue(ContactBehavior.verified(WebBlock.class));
        assertTrue(ContactBehavior.verified(SweetBerryBushBlock.class));
        assertTrue(ContactBehavior.verified(Inherited.class));
        assertTrue(ContactBehavior.verified(Delegating.class));
        assertFalse(ContactBehavior.verified(Block.class));
        assertFalse(ContactBehavior.verified(NetherPortalBlock.class));
        assertFalse(ContactBehavior.verified(EndPortalBlock.class));
    }

    @Test void oneUsefulOperationDoesNotExcuseOtherSideEffects() {
        assertFalse(ContactBehavior.verified(Modify.class));
        assertFalse(ContactBehavior.verified(Wrapped.class));
        assertFalse(ContactBehavior.verified(Drop.class));
        assertFalse(ContactBehavior.verified(Concealed.class));
        assertFalse(ContactBehavior.verified(Teleport.class));
        assertFalse(ContactBehavior.verified(Loop.class));
    }

    // These classes are never constructed. The verifier inspects the class files only.
    static class Contact extends Block {
        Contact(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            e.hurt(level.damageSources().cactus(), 1);
        }
    }
    static class Inherited extends Contact { Inherited(Properties p) { super(p); } }
    static class Delegating extends Contact {
        Delegating(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            super.stepOn(level,pos,state,e);
        }
    }
    static class Modify extends Contact {
        Modify(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            super.stepOn(level,pos,state,e);
            level.removeBlock(pos,false);
        }
    }
    static class Wrapped extends Modify {
        Wrapped(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            super.stepOn(level,pos,state,e);
            e.setTicksFrozen(20);
        }
    }
    static class Drop extends Contact {
        Drop(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            e.setTicksFrozen(20);
            popResource(level,pos,new ItemStack(this));
        }
    }
    static class Concealed extends Contact {
        Concealed(Properties p) { super(p); }
        static void other(Level level, BlockPos pos) { level.destroyBlock(pos,true); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            super.stepOn(level,pos,state,e);
            other(level,pos);
        }
    }
    static class Teleport extends Contact {
        Teleport(Properties p) { super(p); }
        @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity e) {
            e.teleportTo(1,2,3);
        }
    }
    static class Loop extends Contact {
        Loop(Properties p) { super(p); }
        @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
            for (int i=0;i<4;i++) e.setTicksFrozen(i);
        }
    }
}
