package net.createplant.dcs;

import java.util.Locale;
import net.createplant.block.entity.InstrumentBoardBlockEntity;
import net.createplant.block.entity.InstrumentBoardBlockEntity.GraphNode;

/** What an instrument board's mini nixie tube spells: the DCS tag, an alarm code while it blinks, or with goggles the measured value. At most six characters. */
public final class NixieText {
    public static final int MAX=6;
    private NixieText() { }

    /** The tube's text at game time {@code tick}: a red gauge alternates its tag with its alarm code every half second. */
    public static String text(GraphNode n,boolean goggles,long tick) {
        if (goggles && n.loaded) return value(n);
        if (n.led==InstrumentBoardBlockEntity.RED && tick/10%2==1) return code(n.status,n.tripped);
        return fit(n.info.tag());
    }

    /** LOW for a missing feed, HIGH for a full or blocked outlet, ERR for a trip or any other alarm. */
    public static String code(String status,boolean tripped) {
        if (tripped) return "ERR";
        return switch (status) {
            case "feed","no_feed","input","idle" -> "LOW";
            case "output","gas_output","gas_full","products_full","blocked" -> "HIGH";
            default -> "ERR";
        };
    }

    /** The measured value: opening for a valve, run state for a machine, flow for a sensor, else level, temperature or pressure. */
    public static String value(GraphNode n) {
        return fit(switch (n.info.type()) {
            case CONTROL_VALVE -> Float.isNaN(n.opening) ? "--" : pct(n.opening);
            case PUMP,COMPRESSOR,TURBINE,EQUIPMENT -> n.running ? "RUN" : "OFF";
            case PIPE_SENSOR -> Float.isNaN(n.flowRate) ? "--" : num(n.flowRate)+"F";
            case TANK,STIRRED_TANK -> !Float.isNaN(n.fill) ? pct(n.fill) : temp(n);
            default -> !Float.isNaN(n.tempC) ? temp(n) : !Float.isNaN(n.fill) ? pct(n.fill) : "--";
        });
    }

    /**
     * The text split over the tube bank's two rows so the digits can be larger: a tag at its dash (TK / 101), a value before its unit (100 / %),
     * else in halves. Four characters or fewer, and words without digits (HIGH, RUN), stay on one row.
     */
    public static String[] rows(String text) {
        if (text.length()<=4 || text.chars().noneMatch(Character::isDigit)) return new String[]{text};
        int dash=text.indexOf('-',1);
        if (dash>0) return new String[]{text.substring(0,dash),text.substring(dash+1)};
        int unit=text.length();
        while (unit>1 && !Character.isDigit(text.charAt(unit-1))) unit--;
        if (unit<text.length() && Character.isDigit(text.charAt(unit-1))) return new String[]{text.substring(0,unit),text.substring(unit)};
        int half=(text.length()+1)/2;
        return new String[]{text.substring(0,half),text.substring(half)};
    }

    private static String temp(GraphNode n) {
        if (!Float.isNaN(n.tempC)) return Math.round(n.tempC)+"C";
        return Float.isNaN(n.pressureMPa) ? "--" : num(n.pressureMPa)+"M";
    }
    private static String pct(float fraction) { return Math.round(fraction*100)+"%"; }
    private static String num(float v) { return Math.abs(v)<10 ? String.format(Locale.ROOT,"%.1f",v) : Integer.toString(Math.round(v)); }
    static String fit(String s) { return s.length()<=MAX ? s : s.substring(0,MAX); }
}
