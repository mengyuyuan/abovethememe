package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PaperGraftGameTest {
    @GameTest(template="arena",batch="paper_grafts",timeoutTicks=100)
    public static void capacity(GameTestHelper h) {
        ready(h,()->{
            PaperGraftGameTestCases.capacity(h.getLevel(),PaperGraftGameTestCases.survivor(h));
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_grafts",timeoutTicks=100)
    public static void malformed(GameTestHelper h) {
        ready(h,()->{
            PaperGraftGameTestCases.malformed(h.getLevel(),PaperGraftGameTestCases.survivor(h));
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_grafts",timeoutTicks=100)
    public static void material(GameTestHelper h) {
        ready(h,()->{
            PaperGraftGameTestCases.material(h.getLevel(),PaperGraftGameTestCases.survivor(h));
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_grafts",timeoutTicks=100)
    public static void blockCallbacks(GameTestHelper h) {
        ready(h,()->{
            PaperGraftGameTestCases.blockCallbacks(h);
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_grafts",timeoutTicks=100)
    public static void abilities(GameTestHelper h) {
        ready(h,()->{
            PaperGraftGameTestCases.abilities(h.getLevel(),PaperGraftGameTestCases.survivor(h));
            h.succeed();
        });
    }
}
