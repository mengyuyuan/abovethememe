package com.abovethememe.core.authorbrush;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InkWoundTest {
    private static InkWound wound(float hp,float old,float next) {
        return InkWound.plan(hp,20,old,false,hp,20,next);
    }

    @Test void twoEditsNeverRefundALaterFall() {
        var lighter=wound(11,6,2);
        assertEquals(15,lighter.next());
        var miss=wound(lighter.next(),lighter.balance(15),0);
        assertEquals(17,miss.next());
        assertEquals(17,wound(17,miss.balance(17),0).next());
        assertEquals(15,wound(17,0,miss.undo()).next());
    }

    @Test void regenerationCannotTurnARefundIntoDamageOrUndoIntoAnExtraHit() {
        var half=wound(19,4,2);
        assertEquals(20,half.next());
        assertEquals(0,half.balance(20));
        assertEquals(1,half.undo());
        assertEquals(19,wound(20,0,half.undo()).next());
        var full=wound(20,4,2);
        assertEquals(20,full.next());
        assertEquals(0,full.undo());
    }

    @Test void transferAndUndoRespectBothActualHealthPools() {
        var moved=InkWound.plan(19,20,4,true,8,10,4);
        assertEquals(20,moved.restored());
        assertEquals(4,moved.next());
        var back=InkWound.plan(4,10,moved.balance(4),true,20,20,moved.undo());
        assertEquals(8,back.restored());
        assertEquals(19,back.next());
    }

    @Test void noHealthCanBeTakenFromADeadOrDependentDonor() {
        assertThrows(InkSentence.Mistake.class,()->InkWound.plan(3,20,-6,true,8,10,-6));
        assertThrows(InkSentence.Mistake.class,()->wound(3,-6,0));
        assertEquals(3,wound(3,-6,-6).next());
        var cure=wound(17,2,-6);
        assertEquals(20,cure.next());
        assertEquals(-1,cure.balance(20));
        assertEquals(17,wound(20,-1,cure.undo()).next());
    }
}
