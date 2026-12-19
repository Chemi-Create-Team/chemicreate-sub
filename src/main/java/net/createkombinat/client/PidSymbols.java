package net.createkombinat.client;

import net.createkombinat.dcs.DeviceType;
import net.minecraft.client.gui.GuiGraphics;

/** The 2D P&ID symbols of the DCS screen, drawn with filled rows: every shape is a function from a row (0 top .. 1 bottom) to the part of the width it covers. */
final class PidSymbols {
    /** The box one symbol fits in, in canvas pixels. */
    static final int W=32,H=40;
    private static final int OUTLINE=0xffc9d6e6,DIM=0xff5a6270,BODY=0xff0f2038,LIQUID=0xff2e86c8,GREEN=0xff3cb46e,YELLOW=0xffe2b93b,RED=0xffdc3c32;

    private interface Span { float[] at(float t); }

    private PidSymbols() { }

    /** The colour of a valve with this opening (0..1): closed red, between yellow, open green. */
    static int valveColor(float opening) { return opening<=.01f ? RED : opening>=.99f ? GREEN : YELLOW; }

    /** Draws the symbol of {@code type} in the box at {@code (x,y)}; {@code level} (0..1, NaN for none) fills it, {@code opening} colours a valve. */
    static void draw(GuiGraphics g,DeviceType type,int x,int y,float level,float opening,boolean loaded) {
        int line=loaded ? OUTLINE : DIM;
        float fill=Float.isNaN(level) || !loaded ? 0 : level;
        switch (type) {
            case TANK -> solid(g,x+3,y+6,26,28,t->new float[] {0,1},fill,line,loaded);
            case REACTOR,REACTION_TOWER,COLUMN,ABSORBER -> {
                solid(g,x+7,y+1,18,38,t->{ float u=cap(t,.16f);return new float[] {.5f-u/2,.5f+u/2}; },fill,line,loaded);
                if (type.tall()) { vline(g,x+16,y+10,y+30,line);hline(g,x+11,x+21,y+30,line); }
                else for (int i=0;i<4;i++) hline(g,x+(type==DeviceType.COLUMN && i%2==1 ? 12 : 9),x+(type==DeviceType.COLUMN && i%2==0 ? 20 : 23),y+12+i*6,line);
            }
            case SEPARATOR -> {
                solid(g,x,y+10,32,20,t->{ float u=2*t-1,in=.22f*(1-(float) Math.sqrt(1-u*u));return new float[] {in,1-in}; },fill,line,loaded);
                vline(g,x+7,y+30,y+36,line);vline(g,x+25,y+30,y+36,line);
            }
            case HEAT_EXCHANGER -> {
                solid(g,x,y+9,32,20,t->new float[] {0,1},0,line,loaded);
                vline(g,x+5,y+9,y+29,line);vline(g,x+27,y+9,y+29,line);
                hline(g,x+5,x+23,y+16,line);hline(g,x+5,x+23,y+22,line);vline(g,x+23,y+16,y+22,line);
                g.fill(x+7,y+4,x+10,y+9,line);g.fill(x+22,y+29,x+25,y+34,line);
            }
            case PUMP -> {
                solid(g,x+4,y+8,24,24,t->{ float u=2*t-1,h=(float) Math.sqrt(1-u*u);return new float[] {.5f-h/2,.5f+h/2}; },0,line,loaded);
                g.fill(x+16,y+8,x+32,y+11,line);
                diagonal(g,x+11,y+14,x+21,y+20,line);diagonal(g,x+11,y+26,x+21,y+20,line);
            }
            case COMPRESSOR,TURBINE -> solid(g,x+1,y+6,30,28,t->{
                float reach=Math.min(1,(1-Math.abs(2*t-1))/.55f);
                return type==DeviceType.COMPRESSOR ? new float[] {0,reach} : new float[] {1-reach,1};
            },0,line,loaded);
            case CONTROL_VALVE -> valve(g,x,y,opening,loaded,line);
            case PIPE_SENSOR -> solid(g,x+5,y+9,22,22,t->{ float u=2*t-1,h=(float) Math.sqrt(1-u*u);return new float[] {.5f-h/2,.5f+h/2}; },0,line,loaded);
            default -> solid(g,x+3,y+8,26,24,t->new float[] {0,1},fill,line,loaded);
        }
    }

    /** Width of a vessel at row {@code t}: 1 in the body, an ellipse in the two domes of height {@code cap}. */
    private static float cap(float t,float cap) {
        float d=t<cap ? (cap-t)/cap : t>1-cap ? (t-(1-cap))/cap : 0;
        return (float) Math.sqrt(1-d*d);
    }

    /** A bowtie body with a stem and an actuator dome. */
    private static void valve(GuiGraphics g,int x,int y,float opening,boolean loaded,int line) {
        int color=loaded ? valveColor(Float.isNaN(opening) ? 0 : opening) : DIM;
        for (int c=0;c<28;c++) {
            int half=(int) Math.round(8*Math.abs(c-13.5)/13.5);
            g.fill(x+2+c,y+26-half,x+3+c,y+26+half+1,color);
        }
        diagonal(g,x+2,y+18,x+16,y+26,line);diagonal(g,x+2,y+34,x+16,y+26,line);diagonal(g,x+30,y+18,x+16,y+26,line);diagonal(g,x+30,y+34,x+16,y+26,line);
        vline(g,x+2,y+18,y+34,line);vline(g,x+29,y+18,y+34,line);
        vline(g,x+16,y+13,y+26,line);
        solid(g,x+9,y+4,14,9,t->{ float h=(float) Math.sqrt(1-(1-t)*(1-t));return new float[] {.5f-h/2,.5f+h/2}; },0,line,loaded);
    }

    private static void solid(GuiGraphics g,int x,int y,int w,int h,Span span,float level,int line,boolean loaded) {
        int pl=0,pr=0;
        for (int i=0;i<h;i++) {
            float t=(i+.5f)/h;
            var s=span.at(t);
            int l=x+Math.round(s[0]*w),r=x+Math.round(s[1]*w);
            if (r<=l) continue;
            g.fill(l,y+i,r,y+i+1,level>0 && t>=1-level ? (loaded ? LIQUID : DIM) : BODY);
            if (i==0 || i==h-1 || pr<=pl) g.fill(l,y+i,r,y+i+1,line);
            else {
                g.fill(Math.min(l,pl),y+i,Math.max(l,pl)+1,y+i+1,line);
                g.fill(Math.min(r,pr)-1,y+i,Math.max(r,pr),y+i+1,line);
            }
            pl=l;pr=r;
        }
    }

    private static void hline(GuiGraphics g,int x1,int x2,int y,int color) { g.fill(x1,y,x2+1,y+1,color); }
    private static void vline(GuiGraphics g,int x,int y1,int y2,int color) { g.fill(x,y1,x+1,y2+1,color); }

    private static void diagonal(GuiGraphics g,int x1,int y1,int x2,int y2,int color) {
        int n=Math.max(Math.abs(x2-x1),Math.abs(y2-y1));
        for (int i=0;i<=n;i++) { int px=x1+Math.round((x2-x1)*(float) i/n),py=y1+Math.round((y2-y1)*(float) i/n);g.fill(px,py,px+1,py+1,color); }
    }
}
