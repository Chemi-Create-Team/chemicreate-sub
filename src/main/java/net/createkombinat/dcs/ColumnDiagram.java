package net.createkombinat.dcs;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Shared vertical scale for the column, pipe ends and product tanks. */
public final class ColumnDiagram {
    private ColumnDiagram() { }

    public static int radius(PlantTopologyScanner.Node node,int y,int rows) {
        if (node.columnHeight()<2) return 0;
        return Math.max(0,Math.min((node.columnHeight()+4)/5,Math.min(y-1,rows-1-y)));
    }

    static int offset(PlantTopologyScanner.Node node,BlockPos pipe,int radius) {
        int last=node.columnHeight()-1;
        int layer=Math.clamp(pipe.getY()-node.root().getY(),0,last);
        return Math.round(2f*radius*layer/last)-radius;
    }

    /** Keep a connected tray centred on its rounded pipe row, spreading the intermediate trays between taps. */
    public static float[] dividers(PlantTopologyScanner.Node tower,int index,List<PlantTopologyScanner.Edge> edges,int r) {
        int last=tower.columnHeight()-1;
        var centres=new float[last+1];
        Arrays.fill(centres,Float.NaN);
        centres[0]=-r;centres[last]=r;
        for (var edge:edges) {
            if (edge.pipes().isEmpty() || edge.from()!=index && edge.to()!=index) continue;
            var pipe=edge.from()==index ? edge.pipes().getFirst() : edge.pipes().getLast();
            int layer=pipe.getY()-tower.root().getY();
            if (layer>0 && layer<last) centres[layer]=offset(tower,pipe,r);
        }
        int start=0;
        for (int i=1;i<=last;i++) {
            if (Float.isNaN(centres[i])) continue;
            float step=(centres[i]-centres[start])/(i-start);
            if (step<=0) {
                // On a very small board different taps may share a slot.
                for (int j=0;j<=last;j++) centres[j]=2f*r*j/last-r;
                break;
            }
            for (int j=start+1;j<i;j++) centres[j]=centres[start]+(j-start)*step;
            start=i;
        }
        var result=new float[last];
        for (int i=0;i<last;i++) result[i]=(centres[i]+centres[i+1])*.5f;
        return result;
    }

    /** Limit a column on a shared lane to the space between neighbouring symbols. */
    public static int clearance(int r,int x,int y,int otherX,int otherY,DeviceType other) {
        if (Math.abs(x-otherX)>=(other.wide() ? 3 : 2)) return r;
        int gap=Math.abs(otherY-y)-2;
        if (otherY<y && other.tall()) gap-=2;
        if (other==DeviceType.COLUMN) gap/=2;
        return Math.min(r,Math.max(0,gap));
    }

    static void align(PlantTopologyScanner.Graph graph,int[] x,int[] y,int cols,int rows) {
        var nodes=graph.nodes();
        for (int c=0;c<nodes.size();c++) {
            var tower=nodes.get(c);
            if (tower.columnHeight()<2) continue;
            if (compactFan(graph,c,x,y,cols,rows)) continue;
            boolean free=true;
            for (int i=0;i<x.length;i++) if (i!=c && Math.abs(x[i]-x[c])<(nodes.get(i).type().wide() ? 3 : 2)) free=false;
            if (!free) continue;
            int centre=rows/2,r=radius(tower,centre,rows);
            if (r==0) continue;
            y[c]=centre;
            // Leave straight runs on both sides of the tower when the board has spare columns.
            int left=Arrays.stream(x).min().orElse(0),right=cols-1-Arrays.stream(x).max().orElse(0);
            int dx=Math.max(0,Math.min(3,Math.min(left,right)-1));
            for (int i=0;i<x.length;i++) x[i]+=Integer.compare(x[i],x[c])*dx;
            var outlets=new TreeMap<Integer,List<Integer>>();
            for (var e:graph.edges()) {
                if (e.pipes().isEmpty() || e.from()!=c && e.to()!=c) continue;
                int other=e.from()==c ? e.to() : e.from();
                if (nodes.get(other).type()!=DeviceType.TANK) continue;
                int target=centre+offset(tower,e.from()==c ? e.pipes().getFirst() : e.pipes().getLast(),r);
                if (x[other]>x[c]) outlets.computeIfAbsent(target,k->new ArrayList<>()).add(other);
                else {
                    move(nodes,x,y,other,target);
                    for (var feed:graph.edges()) if (feed.to()==other && x[feed.from()]<x[other] && nodes.get(feed.from()).type()==DeviceType.TANK)
                        move(nodes,x,y,feed.from(),y[other]);
                }
            }
            var tanks=outlets.values().stream().flatMap(List::stream).distinct().toList();
            if (2*tanks.size()>rows-1) continue;
            var occupied=new HashSet<>(tanks);
            int next=1,remaining=tanks.size();
            var desired=y.clone();
            for (var entry:outlets.entrySet()) for (int i:entry.getValue()) if (occupied.remove(i)) {
                desired[i]=Math.clamp(entry.getKey(),next,rows-2*remaining--);
                next=desired[i]+2;
            }
            if (tanks.stream().allMatch(i->clear(nodes,x,desired,i))) for (int i:tanks) y[i]=desired[i];
        }
    }

    /** On a short board, stagger a bank of outlet tanks instead of folding the tower into a row of tanks. */
    private static boolean compactFan(PlantTopologyScanner.Graph graph,int c,int[] x,int[] y,int cols,int rows) {
        if (cols<9 || graph.edges().size()!=x.length-1 || x.length<3 || rows<x.length-1 || rows>2*(x.length-2)) return false;
        var tower=graph.nodes().get(c);
        int centre=rows/2,r=radius(tower,centre,rows);
        if (r==0) return false;
        int feed=-1;
        var outlets=new TreeMap<Integer,Integer>();
        var used=new HashSet<Integer>();
        for (var e:graph.edges()) {
            if (!e.directed() || e.pipes().isEmpty() || e.from()!=c && e.to()!=c) return false;
            int i=e.from()==c ? e.to() : e.from();
            if (!used.add(i) || graph.nodes().get(i).type()!=DeviceType.TANK) return false;
            if (e.to()==c) {
                if (feed!=-1) return false;
                feed=i;
            } else if (outlets.put(e.pipes().getFirst().getY(),i)!=null) return false;
        }
        if (feed<0) return false;
        x[c]=(cols-3)/2;y[c]=centre;
        x[feed]=1;
        for (var e:graph.edges()) if (e.to()==c) y[feed]=centre+offset(tower,e.pipes().getLast(),r);
        int j=0;
        for (int i:outlets.values()) {
            x[i]=cols-2-2*(j%2);
            y[i]=1+Math.round((rows-2f)*j/Math.max(1,outlets.size()-1));
            j++;
        }
        return true;
    }

    private static void move(List<PlantTopologyScanner.Node> nodes,int[] x,int[] y,int i,int target) {
        int old=y[i];y[i]=target;
        if (!clear(nodes,x,y,i)) y[i]=old;
    }

    private static boolean clear(List<PlantTopologyScanner.Node> nodes,int[] x,int[] y,int i) {
        for (int j=0;j<x.length;j++) if (i!=j && GraphicLayout.clash(x[i],y[i],nodes.get(i).type(),x[j],y[j],nodes.get(j).type())) return false;
        return true;
    }
}
