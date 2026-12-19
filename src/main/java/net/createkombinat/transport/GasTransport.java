package net.createkombinat.transport;

import net.createkombinat.thermal.FluidState;
import net.neoforged.neoforge.fluids.FluidStack;

/** 配管は気体を実体積で運ぶ: 標準状態(293.15 K / 101.325 kPa)の mB で数えた輸送量は、ポンプ容量×(P/101325)×(293.15/T) になる。液体は 1。 */
public final class GasTransport {
    private GasTransport() { }

    public static final double REFERENCE_PASCAL = 101325, REFERENCE_KELVIN = 293.15;

    /** 気体 1 L(配管容積)あたりに入る標準 mB 数。液体・空は 1。 */
    public static double standardPerActual(FluidStack stack) {
        if (stack.isEmpty() || !FluidState.gas(stack)) return 1;
        double factor = FluidState.pascal(stack) / REFERENCE_PASCAL * (REFERENCE_KELVIN / FluidState.kelvin(stack));
        // ponytail: 1/16〜512 に固定(極端な状態量での暴走防止)。上限を変えるなら実圧力上限に合わせて調整する。
        return Math.max(1 / 16.0, Math.min(512, factor));
    }

    /** ポンプ容量 {@code speed}(L/tick)を標準 mB/tick に換算する。最小 1、int あふれなし。 */
    public static int scale(int speed, FluidStack stack) {
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(speed * standardPerActual(stack))));
    }
}
