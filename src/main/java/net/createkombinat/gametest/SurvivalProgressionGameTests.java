package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.LoggerFactory;

@ExplicitGameTest
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivalProgressionGameTests {
    private SurvivalProgressionGameTests() { }

    @GameTest(template = "test_assembly_site", timeoutTicks = 100000)
    public static void waterwheelWorkshopMakesStainlessSheets(GameTestHelper h) {
        var workshop = new SurvivalMetalsWorkshop(h.getLevel(), h.absolutePos(BlockPos.ZERO));
        h.onEachTick(() -> {
            try {
                if (!workshop.tick()) return;
            } catch (RuntimeException error) {
                LoggerFactory.getLogger(SurvivalProgressionGameTests.class).info("SURVIVAL stopped after {}", workshop.measurements());
                throw error;
            }
            LoggerFactory.getLogger(SurvivalProgressionGameTests.class).info("SURVIVAL progression {}", workshop.measurements());
            h.succeed();
        });
    }
}
