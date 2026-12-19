package net.createkombinat.thermal;

/** The retired 0..16 temperature and pressure levels, kept only to read old saves and datapacks. */
public final class LegacyFluidLevels {
    public static final int MAX=16;
    private static final double[] KELVIN=scale(new double[]{4,223.15,298.15,573.15,1073.15},false);
    private static final double[] BAR=scale(new double[]{.1,1,8,60,300},true);

    private LegacyFluidLevels() { }

    private static double[] scale(double[] anchors,boolean logarithmic) {
        double[] levels=new double[MAX+1];
        for(int band=0;band<anchors.length-1;band++) {
            double first=anchors[band],next=anchors[band+1];
            for(int step=0;step<4;step++) {
                double fraction=step/4d;
                levels[band*4+step]=logarithmic ? first*Math.pow(next/first,fraction) : first+(next-first)*fraction;
            }
        }
        levels[MAX]=anchors[anchors.length-1];
        return levels;
    }

    public static double kelvin(int level) { return KELVIN[Math.clamp(level,0,MAX)]; }
    public static double pascal(int level) { return BAR[Math.clamp(level,0,MAX)]*1e5; }
}
