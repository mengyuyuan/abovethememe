package com.abovethememe.core.authorbrush;

import static com.abovethememe.core.authorbrush.InkSentence.error;

/** Positive balances are wounds, negative balances are healing. Never count natural
 * regeneration as part of a rewrite, even if it left only a fraction of a heart missing. */
record InkWound(float restored, float baseline, float next, float undo) {
    static InkWound plan(float oldHp, float oldMax, float previous, boolean transfer,
                         float targetHp, float targetMax, float requested) {
        float unbounded = oldHp + previous;
        float restored = Math.min(oldMax, unbounded);
        if (restored <= 0 && (transfer || requested >= restored))
            throw error("上次的治疗仍在维持生命，不能直接移走");
        // Cap *after* the difference. 9/10 HP, four lost then two returned must be 10, never 8.
        float next = Math.max(0, Math.min(targetMax, (transfer ? targetHp : unbounded) - requested));
        return new InkWound(restored, transfer ? targetHp : restored, next, restored - oldHp);
    }

    float balance(float actualHp) {
        return baseline - actualHp;
    }
}
