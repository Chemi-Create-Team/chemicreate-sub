package net.createkombinat.dcs;

import java.util.*;
import net.minecraft.core.Direction;

/** Places board symbols by process connections, independently of the wall and plant orientation. */
public final class GraphicLayout {
    private GraphicLayout() { }

    /** The slot of every node (x from the viewer's left, y from the bottom), or {@code x==null} when the grid is too small: {@code required} is then the slot count needed. */
    public record Result(int required,int[] x,int[] y) {
        public boolean fits() { return x!=null; }
    }

    public static Result layout(PlantTopologyScanner.Graph graph,Direction facing,int cols,int rows) {
        var plan=place(graph,cols,rows);
        if (plan.fits()) ColumnDiagram.align(graph,plan.x(),plan.y(),cols,rows);
        return plan;
    }

    private static Result place(PlantTopologyScanner.Graph graph,int cols,int rows) {
        int n=graph.nodes().size();
        if (n>cols*rows) return new Result(n,null,null);
        if (n==0) return new Result(0,new int[0],new int[0]);
        var plan=flow(graph,cols,rows);
        if (plan!=null) return plan;

        // Fold connected runs onto successive rows when the full process diagram is too large.
        var order=walk(graph);
        int width=Math.max(1,(cols-2)/2);
        int[][] wanted=new int[n][];
        for (int j=0;j<n;j++) {
            int row=j/width,slot=j%width;
            wanted[order.get(j)]=new int[]{Math.min(cols-1,1+2*((row&1)==0 ? slot : width-1-slot)),Math.max(0,rows-2-2*row)};
        }
        var apart=pack(graph,wanted,cols,rows,false);
        if (apart==null) apart=pack(graph,wanted,cols,rows,true);
        return apart!=null ? apart : settle(graph,wanted,cols,rows);
    }

    /** Walk each connected component, starting at a feed or leaf. Unknown directions only establish proximity. */
    private static List<Integer> walk(PlantTopologyScanner.Graph graph) {
        int n=graph.nodes().size();
        var neighbours=new ArrayList<List<Integer>>();
        for (int i=0;i<n;i++) neighbours.add(new ArrayList<>());
        var incoming=new boolean[n];
        for (var edge:graph.edges()) {
            neighbours.get(edge.from()).add(edge.to());
            neighbours.get(edge.to()).add(edge.from());
            if (edge.directed()) incoming[edge.to()]=true;
        }
        var starts=tagOrder(graph);
        starts.sort(Comparator.comparingInt(i->neighbours.get(i).isEmpty() ? 3 : incoming[i] ? 2 : neighbours.get(i).size()==1 ? 0 : 1));
        var order=new ArrayList<Integer>();
        var seen=new boolean[n];
        for (int start:starts) {
            if (seen[start]) continue;
            int at=order.size();
            order.add(start);seen[start]=true;
            while (at<order.size()) {
                var next=neighbours.get(order.get(at++));
                next.sort(Comparator.comparing(i->graph.nodes().get(i).tag()));
                for (int i:next) if (!seen[i]) { seen[i]=true;order.add(i); }
            }
        }
        return order;
    }

    private static void join(int[] group,int a,int b) {
        int old=group[b];
        if (old!=group[a]) for (int i=0;i<group.length;i++) if (group[i]==old) group[i]=group[a];
    }

    private static boolean utility(PlantTopologyScanner.Graph graph,PlantTopologyScanner.Edge e) {
        return !e.pipes().isEmpty() && (side(graph.nodes().get(e.from()),e.pipes().getFirst())==1
            || side(graph.nodes().get(e.to()),e.pipes().getLast())==1);
    }

    /**
     * The flow layout: the plant read as a process diagram, not a map. Every device stands in the column of its step along the flow (the longest run of
     * lines from a start, a feed tank pulled up to just before what it feeds), two slots apart; the longest run is the main line across the middle row,
     * and the other devices of a column stack above or below it towards the devices they connect to. Null when the board has no lines or no room.
     */
    static Result flow(PlantTopologyScanner.Graph graph,int cols,int rows) {
        var nodes=graph.nodes();
        int n=nodes.size();
        var process=new ArrayList<PlantTopologyScanner.Edge>();
        var incoming=new boolean[n];var outgoing=new boolean[n];
        var group=new int[n];
        for (int i=0;i<n;i++) group[i]=i;
        for (var e:graph.edges()) if (e.directed() && !utility(graph,e)) {
            process.add(e);incoming[e.to()]=true;outgoing[e.from()]=true;
            join(group,e.from(),e.to());
        }
        // Place a downstream-only train after an upstream-only train across a gap in direction evidence.
        // This is a layout constraint only. Keep the actual edge undirected for arrows and control.
        for (var e:graph.edges()) if (!e.directed() && !utility(graph,e)) {
            int a=e.from(),b=e.to();
            if (group[a]==group[b]) continue;
            if (incoming[a] && !outgoing[a] && outgoing[b] && !incoming[b]) process.add(e);
            else if (incoming[b] && !outgoing[b] && outgoing[a] && !incoming[a])
                process.add(new PlantTopologyScanner.Edge(b,a,"",0,false,false,List.of()));
            else continue;
            join(group,a,b);
        }
        if (process.isEmpty()) return null;
        var order=topological(new PlantTopologyScanner.Graph(nodes,process));
        var rank=new int[n];
        for (int i=0;i<n;i++) rank[order.get(i)]=i;
        // A line against the order closes a loop (a recycle): it does not set a step.
        var forward=process.stream().filter(e->e.from()!=e.to() && rank[e.from()]<rank[e.to()]).toList();
        var layer=new int[n];var pred=new int[n];
        Arrays.fill(pred,-1);
        for (int i:order) for (var e:forward) if (e.from()==i && layer[i]+1>layer[e.to()]) { layer[e.to()]=layer[i]+1;pred[e.to()]=i; }
        var main=new boolean[n];
        int end=order.getFirst();
        for (int i:order) if (layer[i]>layer[end]) end=i;
        for (int i=end;i>=0;i=pred[i]) main[i]=true;
        // Pull the whole feed train up to its first merge with the main process.
        // A shorter offshoot can follow the train, but must still fit before the last column.
        var feeds=main.clone();
        var latest=new int[n];
        Arrays.fill(latest,layer[end]);
        for (int j=n-1;j>=0;j--) {
            int i=order.get(j);
            for (var e:forward) if (e.from()==i) {
                latest[i]=Math.min(latest[i],latest[e.to()]-1);
                feeds[i]|=feeds[e.to()];
            }
            if (main[i]) latest[i]=layer[i];
            else if (feeds[i]) layer[i]=latest[i];
        }
        for (int i:order) for (var e:forward) if (e.from()==i)
            layer[e.to()]=Math.max(layer[e.to()],layer[i]+1);
        for (int j=n-1;j>=0;j--) {
            int i=order.get(j);
            if (feeds[i] || forward.stream().anyMatch(e->e.to()==i)) continue;
            int next=forward.stream().filter(e->e.from()==i).mapToInt(e->layer[e.to()]).min().orElse(-1);
            if (next>0) layer[i]=next-1;
        }
        // Keep a utility branch next to its exchanger, outside the process ranking.
        var lift=new int[n];var lone=new boolean[n];
        for (int i=0;i<n;i++) {
            final int k=i;
            var lines=graph.edges().stream().filter(e->e.from()==k || e.to()==k).toList();
            lone[i]=lines.isEmpty();
            if (main[i] || lines.size()!=1 || nodes.get(i).type()!=DeviceType.TANK) continue;
            var line=lines.get(0);
            boolean supply=line.from()==i;
            int hx=supply ? line.to() : line.from();
            if (!line.directed() || nodes.get(hx).type()!=DeviceType.HEAT_EXCHANGER || !utility(graph,line)) continue;
            layer[i]=layer[hx]+(supply ? -1 : 1);
            lift[i]=supply ? -1 : 1;
        }
        // An unconfirmed branch belongs beside its connected machine and cannot advance the process.
        var anchored=new boolean[n];
        for (var e:process) anchored[e.from()]=anchored[e.to()]=true;
        for (int i=0;i<n;i++) if (lift[i]!=0) anchored[i]=true;
        var queue=new ArrayDeque<Integer>();
        for (int i:order) if (anchored[i]) queue.add(i);
        while (!queue.isEmpty()) {
            int i=queue.remove();
            for (var e:graph.edges()) {
                int other=e.from()==i ? e.to() : e.to()==i ? e.from() : -1;
                if (other<0 || anchored[other]) continue;
                anchored[other]=true;layer[other]=layer[i];queue.add(other);
            }
        }
        // Keep each terminal one process step from its nearest constraint. A shared feed
        // precedes its earliest consumer; a collector follows its last producer.
        var earliest=new int[n];var latestInput=new int[n];
        Arrays.fill(earliest,Integer.MAX_VALUE);
        Arrays.fill(latestInput,Integer.MIN_VALUE);
        var uncertain=new boolean[n];
        for (var e:graph.edges()) {
            if (!e.directed()) { uncertain[e.from()]=uncertain[e.to()]=true;continue; }
            earliest[e.from()]=Math.min(earliest[e.from()],layer[e.to()]);
            latestInput[e.to()]=Math.max(latestInput[e.to()],layer[e.from()]);
        }
        for (int i=0;i<n;i++) if (nodes.get(i).type()==DeviceType.TANK && !uncertain[i] && !lone[i]) {
            if (latestInput[i]==Integer.MIN_VALUE) layer[i]=earliest[i]-1;
            else if (earliest[i]==Integer.MAX_VALUE) layer[i]=latestInput[i]+1;
        }
        int first=Arrays.stream(layer).min().orElse(0);
        for (int i=0;i<n;i++) layer[i]-=first;
        int last=Arrays.stream(layer).max().orElse(0);
        for (int i=0;i<n;i++) if (lone[i]) layer[i]=last+1;
        int layers=Arrays.stream(layer).max().orElse(0)+1;
        // Columns two slots apart, one more on each side of a column holding an exchanger, whose long symbol reaches a slot either way.
        var wide=new boolean[layers];
        for (int i=0;i<n;i++) if (nodes.get(i).type().wide()) wide[layer[i]]=true;
        var column=new int[layers];
        for (int l=1;l<layers;l++) column[l]=column[l-1]+2+(wide[l-1] ? 1 : 0)+(wide[l] ? 1 : 0);
        int span=column[layers-1]+1+(wide[0] ? 1 : 0)+(wide[layers-1] ? 1 : 0);
        if (span>cols-2) return null;
        int left=(cols-span)/2+(wide[0] ? 1 : 0);
        for (int gap=1;gap>=0;gap--) {
            var x=new int[n];var y=new int[n];
            boolean fits=true;
            var placed=new boolean[n];
            int centre=Math.max(1,(rows-4)/2);
            for (int l=0;l<layers && fits;l++) {
                var in=new ArrayList<Integer>();
                for (int i:order) if (layer[i]==l) in.add(i);
                if (in.isEmpty()) continue;
                // Where each device's neighbours already stand, the main line's devices at the middle row.
                var bary=new double[n];
                for (int i:in) {
                    double sum=0;int count=0;
                    for (var e:graph.edges()) {
                        int other=e.from()==i ? e.to() : e.to()==i ? e.from() : -1;
                        if (other>=0 && placed[other]) { sum+=y[other];count++; }
                    }
                    bary[i]=main[i] ? centre : lift[i]!=0 ? centre+lift[i]*1e-3 : lone[i] ? rows : count>0 ? sum/count : centre;
                }
                // Leave the centre for the main process. Split branches around it, keeping utility nozzles on their own side.
                if (in.stream().anyMatch(i->main[i])) {
                    int below=0,above=0;
                    for (int i:in) if (!main[i]) {
                        if (lift[i]<0) below++;
                        if (lift[i]>0) above++;
                    }
                    for (int i:in) if (!main[i] && lift[i]==0) {
                        boolean up=bary[i]>centre || bary[i]==centre && below>=above;
                        bary[i]=up ? Math.max(centre+.5,bary[i]) : Math.min(centre-.5,bary[i]);
                        if (up) above++;else below++;
                    }
                }
                in.sort(Comparator.comparingDouble(i->bary[i]));
                int anchor=0;
                for (int j=0;j<in.size();j++) if (main[in.get(j)] || Math.abs(bary[in.get(j)]-centre)<Math.abs(bary[in.get(anchor)]-centre) && !main[in.get(anchor)]) anchor=j;
                int a=in.get(anchor);
                y[a]=main[a] ? centre : (int)Math.round(bary[a]);
                y[a]=Math.max(1,Math.min(y[a],rows-1-above(nodes.get(a).type())));
                for (int j=anchor+1;j<in.size();j++) { int below=in.get(j-1);y[in.get(j)]=y[below]+1+above(nodes.get(below).type())+gap; }
                for (int j=anchor-1;j>=0;j--) { int i=in.get(j);y[i]=y[in.get(j+1)]-1-above(nodes.get(i).type())-gap; }
                // A stack running off the board slides back onto it when it fits.
                int low=in.stream().mapToInt(i->y[i]).min().orElse(1),high=in.stream().mapToInt(i->y[i]+above(nodes.get(i).type())).max().orElse(0);
                int shift=low<1 ? 1-low : high>=rows ? rows-1-high : 0;
                for (int i:in) y[i]+=shift;
                for (int i:in) {
                    x[i]=left+column[l];placed[i]=true;
                    if (y[i]<1 || y[i]+above(nodes.get(i).type())>=rows) fits=false;
                }
            }
            if (fits) {
                // A side feed can follow its consumer vertically once the next column has been placed.
                for (var e:graph.edges()) {
                    int i=e.from(),to=e.to();
                    if (nodes.get(i).type()!=DeviceType.TANK || main[i] || lift[i]!=0 || uncertain[i]
                        || latestInput[i]!=Integer.MIN_VALUE || main[to] || layer[to]!=layer[i]+1) continue;
                    if (graph.edges().stream().filter(other->other.from()==i).count()!=1) continue;
                    boolean free=true;
                    for (int j=0;j<n;j++) if (j!=i && clash(x[i],y[to],DeviceType.TANK,x[j],y[j],nodes.get(j).type())) { free=false;break; }
                    if (free) y[i]=y[to];
                }
                return new Result(n,x,y);
            }
            if (gap==0) {
                var wanted=new int[n][];
                for (int i=0;i<n;i++) wanted[i]=new int[]{left+column[layer[i]],centre+lift[i]*3};
                return pack(graph,wanted,cols,rows,false);
            }
        }
        return null;
    }

    /**
     * Guides for the lines that run against the flow (right to left: a recycle or a return closing a loop): each goes up from its sending gauge to a row
     * of its own above every gauge it spans, back along it and down into its receiving gauge, inner loops below outer ones. Others get none.
     */
    public static int[][] loops(int rows,int[] x,int[] y,boolean[] tall,int[][] edges) {
        var guides=new int[edges.length][];
        var back=new ArrayList<Integer>();
        for (int k=0;k<edges.length;k++) if (x[edges[k][0]]>x[edges[k][1]]) back.add(k);
        back.sort(Comparator.comparingInt(k->x[edges[k][0]]-x[edges[k][1]]));
        var taken=new ArrayList<int[]>();
        for (int k:back) {
            int from=edges[k][0],to=edges[k][1],lo=x[to],hi=x[from];
            int row=0;
            for (int i=0;i<x.length;i++) if (x[i]>=lo-1 && x[i]<=hi+1) row=Math.max(row,y[i]+(tall!=null && tall[i] ? 3 : 1));
            for (var t:taken) if (t[0]<=hi+1 && t[1]>=lo-1) row=Math.max(row,t[2]+1);
            if (row>=rows) continue;
            taken.add(new int[]{lo,hi,row});
            var cells=new ArrayList<Integer>();
            for (int r=y[from];r<=row;r++) { cells.add(hi);cells.add(r); }
            for (int c=hi-1;c>=lo;c--) { cells.add(c);cells.add(row); }
            for (int r=row-1;r>=y[to];r--) { cells.add(lo);cells.add(r); }
            guides[k]=cells.stream().mapToInt(Integer::intValue).toArray();
        }
        return guides;
    }

    /** Whether a line stepping in direction d (0 +x, 1 -x, 2 up, 3 down) keeps to an end's rule: -1 any, 0 across, 1 up or down, 10+d that step only. */
    private static boolean meets(int rule,int d) { return rule<0 || (rule>=10 ? d==rule-10 : d/2==rule); }

    /** Which side of a shell-and-tube exchanger (the fluid heat exchanger) the pipe at its end meets: 0 a tube end (the process), 1 the shell (the utility); -1 for any other device. */
    public static int side(PlantTopologyScanner.Node node,net.minecraft.core.BlockPos pipe) {
        if (node.type()!=DeviceType.HEAT_EXCHANGER || !net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(node.item()).getPath().equals("fluid_heat_exchanger")) return -1;
        return pipe.getY()!=node.root().getY() ? 1 : 0;
    }

    /** Rows a gauge's symbol reaches above its slot: a gauge's 11 px symbol sits on its 4.4 px tag plate over two 8 px slots; a reaction tower stands 24 px tall. */
    private static int above(DeviceType type) { return type.tall() ? 3 : 1; }

    /** Whether two gauges' symbols or tag plates would overlap: plates are almost two slots wide, a gauge with its plate two slots tall. */
    public static boolean clash(int ax,int ay,DeviceType at,int bx,int by,DeviceType bt) {
        if (Math.abs(ax-bx)>=2+(at.wide() ? 1 : 0)+(bt.wide() ? 1 : 0)) return false;
        return by>=ay ? by-ay<1+above(at) : ay-by<1+above(bt);
    }

    private static List<Integer> tagOrder(PlantTopologyScanner.Graph graph) {
        var order=new ArrayList<Integer>();
        for (int i=0;i<graph.nodes().size();i++) order.add(i);
        order.sort(Comparator.comparing(i->graph.nodes().get(i).tag()));
        return order;
    }

    /** Keep gauges inside the board and clear of one another. If the preferred slots fragment the space, pack from the bottom edge, largest gauges first. */
    private static Result pack(PlantTopologyScanner.Graph graph,int[][] wanted,int cols,int rows,boolean compact) {
        int n=wanted.length;
        var x=new int[n];var y=new int[n];
        var placed=new ArrayList<Integer>();
        var nodes=graph.nodes();
        var order=tagOrder(graph);
        if (compact) order.sort(Comparator.<Integer>comparingInt(i->-(1+above(nodes.get(i).type()))*(nodes.get(i).type().wide() ? 4 : 2))
            .thenComparingInt(i->-above(nodes.get(i).type())).thenComparingInt(i->wanted[i][1]).thenComparingInt(i->wanted[i][0]));
        for (int i:order) {
            int bx=wanted[i][0],by=wanted[i][1];
            var type=nodes.get(i).type();
            int bestX=-1,bestY=-1,best=Integer.MAX_VALUE;
            for (int cx=1;cx<cols-1;cx++) for (int cy=1;cy+above(type)<rows;cy++) {
                int d=compact ? cy*cols+cx : (cx-bx)*(cx-bx)+(cy-by)*(cy-by);
                if (d>=best) continue;
                boolean free=true;
                for (int j:placed) if (clash(cx,cy,type,x[j],y[j],nodes.get(j).type())) { free=false;break; }
                if (free) { best=d;bestX=cx;bestY=cy; }
            }
            if (bestX<0) return null;
            x[i]=bestX;y[i]=bestY;placed.add(i);
        }
        return new Result(n,x,y);
    }

    /** Puts every node on its wanted slot, or the nearest free one when that is taken. */
    private static Result settle(PlantTopologyScanner.Graph graph,int[][] wanted,int cols,int rows) {
        int n=wanted.length;
        var x=new int[n];var y=new int[n];
        var taken=new boolean[cols][rows];
        for (int i:tagOrder(graph)) {
            int bx=wanted[i][0],by=wanted[i][1];
            if (taken[bx][by]) {
                int bestX=-1,bestY=-1,best=Integer.MAX_VALUE;
                for (int r=1;r<=Math.max(cols,rows) && bestX<0;r++) for (int dx=-r;dx<=r;dx++) for (int dy=-r;dy<=r;dy++) {
                    if (Math.max(Math.abs(dx),Math.abs(dy))!=r) continue;
                    int cx=wanted[i][0]+dx,cy=wanted[i][1]+dy;
                    if (cx<0 || cy<0 || cx>=cols || cy>=rows || taken[cx][cy] || dx*dx+dy*dy>=best) continue;
                    best=dx*dx+dy*dy;bestX=cx;bestY=cy;
                }
                bx=bestX;by=bestY;
            }
            taken[bx][by]=true;x[i]=bx;y[i]=by;
        }
        return new Result(n,x,y);
    }

    /**
     * Routes every edge {from, to} over the slot grid, from the receiving gauge's slot to the sending one's, avoiding other gauges and the lines
     * already drawn: running along another line or turning on it costs much, crossing it a little. Lines from the same gauge or into the same
     * gauge may share a run, which reads as a branch. Returns per edge the slots as x, y pairs.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges) { return route(cols,rows,x,y,edges,new int[edges.length][]); }

    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides) { return route(cols,rows,x,y,edges,guides,null); }

    /**
     * As above, each line leaving its receiving gauge and reaching its sending one along the axis {@code axes[k]} asks for ({to, from}; 0 across the
     * board, 1 up or down, -1 any): an exchanger's process lines pass through it from the sides, its utility lines meet it from above or below.
     * A line that cannot keep to them is routed freely.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes) { return route(cols,rows,x,y,edges,guides,axes,null); }

    /**
     * As above, with each gauge's symbol and plate kept clear: its tag plate hangs over the slot below it, and a tall gauge's symbol ({@code tall[i]})
     * reaches two slots up. A line running across the slot under a plate, or through another gauge's plate or tall symbol, would be hidden behind them.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall) { return route(cols,rows,x,y,edges,guides,axes,tall,null); }

    /**
     * As above; when {@code joined} is given, two lines may share a slot only where their pipes join ({@code joined[a][b]}, a tee in the plant),
     * not merely because they leave or reach the same gauge: separate nozzles get separate lines.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall,boolean[][] joined) { return route(cols,rows,x,y,edges,guides,axes,tall,joined,null,null); }

    /**
     * As above, a long gauge ({@code wide[i]}) also taking the slot on either side of its own, and a line's ends moved where {@code ends[k]} says
     * ({to x, to y, from x, from y}: an exchanger's shell nozzle a slot off its centre).
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall,boolean[][] joined,boolean[] wide,int[][] ends) {
        return route(cols,rows,x,y,edges,guides,axes,tall,joined,wide,ends,new int[x.length]);
    }

    static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall,boolean[][] joined,boolean[] wide,int[][] ends,int[] radii) {
        var gauge=new int[cols][rows];
        for (var g:gauge) Arrays.fill(g,-1);
        for (int i=0;i<x.length;i++) if (x[i]>=0 && y[i]>=0 && x[i]<cols && y[i]<rows) gauge[x[i]][y[i]]=i;
        var plate=new int[cols][rows];var symbol=new int[cols][rows];
        for (var g:plate) Arrays.fill(g,-1);
        for (var g:symbol) Arrays.fill(g,-1);
        for (int i=0;i<x.length;i++) if (x[i]>=0 && y[i]>=0 && x[i]<cols && y[i]<rows) {
            int label=y[i]-radii[i]-1;
            if (label>=0 && gauge[x[i]][label]<0) plate[x[i]][label]=i;
            for (int u=-radii[i];u<=radii[i];u++) if (u!=0) gauge[x[i]][y[i]+u]=i;
            if (tall!=null && tall[i]) for (int u=1;u<=2 && y[i]+u<rows;u++) if (gauge[x[i]][y[i]+u]<0) symbol[x[i]][y[i]+u]=i;
            if (wide!=null && wide[i]) for (int u=-1;u<=1;u+=2) if (x[i]+u>=0 && x[i]+u<cols && gauge[x[i]+u][y[i]]<0) symbol[x[i]+u][y[i]]=i;
        }
        @SuppressWarnings("unchecked") List<Integer>[][][] use=new List[cols][rows][4];
        var result=new ArrayList<int[]>(Collections.nCopies(edges.length,new int[0]));
        var byLength=new ArrayList<Integer>();
        for (int k=0;k<edges.length;k++) byLength.add(k);
        byLength.sort(Comparator.comparingInt(k->Math.abs(x[edges[k][0]]-x[edges[k][1]])+Math.abs(y[edges[k][0]]-y[edges[k][1]])));
        int[] dx={1,-1,0,0},dy={0,0,1,-1};
        for (int k:byLength) {
            int sx=x[edges[k][1]],sy=y[edges[k][1]],gx=x[edges[k][0]],gy=y[edges[k][0]];
            if (ends!=null && ends[k]!=null) { sx=ends[k][0];sy=ends[k][1];gx=ends[k][2];gy=ends[k][3]; }
            if (sx==gx && sy==gy) { result.set(k,new int[]{sx,sy});continue; }
            var guide=new boolean[cols][rows];
            boolean guided=guides[k]!=null && guides[k].length>0;
            if (guided) for (int i=0;i+1<guides[k].length;i+=2) guide[guides[k][i]][guides[k][i+1]]=true;
            int states=cols*rows*4;
            var cost=new int[states];Arrays.fill(cost,Integer.MAX_VALUE);
            var prev=new int[states];Arrays.fill(prev,-1);
            var queue=new PriorityQueue<int[]>(Comparator.comparingInt(a->a[0]));
            int end=-1;
            int atTo=axes==null || axes[k]==null ? -1 : axes[k][0],atFrom=axes==null || axes[k]==null ? -1 : axes[k][1];
            for (int pass=0;pass<2 && end<0;pass++) {
            if (pass==1) { if (atTo<0 && atFrom<0) break;atTo=atFrom=-1;Arrays.fill(cost,Integer.MAX_VALUE);Arrays.fill(prev,-1);queue.clear(); }
            for (int d=0;d<4;d++) if (meets(atTo,d)) relax(-1,sx,sy,d,0,k,gx,gy,cols,rows,gauge,plate,symbol,use,edges,joined,cost,prev,queue,dx,dy,guided ? guide : null);
            while (!queue.isEmpty()) {
                var top=queue.poll();int st=top[1];
                if (top[0]>cost[st]) continue;
                int cell=st/4,d=st%4,cx=cell/rows,cy=cell%rows;
                if (cx==gx && cy==gy) { if (meets(atFrom,d)) { end=st;break; } continue; }
                for (int nd=0;nd<4;nd++) if (nd!=(d^1)) relax(st,cx,cy,nd,top[0],k,gx,gy,cols,rows,gauge,plate,symbol,use,edges,joined,cost,prev,queue,dx,dy,guided ? guide : null);
            }
            }
            var path=new ArrayList<Integer>();
            for (int st=end;st>=0;st=prev[st]) path.add(st/4);
            path.add(sx*rows+sy);
            Collections.reverse(path);
            var cells=new int[path.size()*2];
            for (int i=0;i<path.size();i++) {
                int cx=path.get(i)/rows,cy=path.get(i)%rows;cells[i*2]=cx;cells[i*2+1]=cy;
                if (i>0) {
                    int px=path.get(i-1)/rows,py=path.get(i-1)%rows;
                    var segment=use[Math.min(cx,px)][Math.min(cy,py)];
                    int axis=cx==px ? 3 : 2;
                    if (segment[axis]==null) segment[axis]=new ArrayList<>();
                    segment[axis].add(k);
                }
                for (int a=0;a<2;a++) {
                    boolean along=i>0 && (a==0)==(path.get(i-1)/rows!=cx) || i<path.size()-1 && (a==0)==(path.get(i+1)/rows!=cx);
                    if (along) { if (use[cx][cy][a]==null) use[cx][cy][a]=new ArrayList<>();use[cx][cy][a].add(k); }
                }
            }
            result.set(k,cells);
        }
        return result;
    }

    /** One step from {@code st} (the slot cx, cy, or the start when st is -1) in direction d. */
    private static void relax(int st,int cx,int cy,int d,int base,int k,int gx,int gy,int cols,int rows,int[][] gauge,int[][] plate,int[][] symbol,List<Integer>[][][] use,int[][] edges,boolean[][] joined,
                              int[] cost,int[] prev,PriorityQueue<int[]> queue,int[] dx,int[] dy,boolean[][] guide) {
        int bx=cx+dx[d],by=cy+dy[d];
        if (bx<0 || by<0 || bx>=cols || by>=rows) return;
        int axis=d<2 ? 0 : 1,c=base+2;
        // Charge the segment itself, including the first and last step at a shared device.
        if (foreign(use[Math.min(cx,bx)][Math.min(cy,by)][axis+2],k,edges,joined)) c+=240;
        if (guide==null && Math.abs(bx-gx)>Math.abs(cx-gx)) c+=8;
        if (st>=0 && st%4!=d) c+=3+(foreign(use[cx][cy][0],k,edges,joined) || foreign(use[cx][cy][1],k,edges,joined) ? 40 : 0);
        if (bx!=gx || by!=gy) {
            if (gauge[bx][by]>=0) c+=80;
            boolean own=symbol[bx][by]==edges[k][0] || symbol[bx][by]==edges[k][1];
            if (symbol[bx][by]>=0 && !own) c+=80;
            // Under a plate a line may only leave or reach that plate's own gauge, straight up or down.
            own=plate[bx][by]==edges[k][0] || plate[bx][by]==edges[k][1];
            if (plate[bx][by]>=0) c+=axis==0 || !own ? 160 : 16;
            if (foreign(use[bx][by][axis],k,edges,joined)) c+=40;
            if (foreign(use[bx][by][1-axis],k,edges,joined)) c+=8;
            if (guide!=null && !guide[bx][by]) c+=6;
        }
        if (st>=0 && axis==0 && plate[cx][cy]>=0) c+=80;
        int ns=(bx*rows+by)*4+d;
        if (c<cost[ns]) { cost[ns]=c;prev[ns]=st;queue.add(new int[]{c,ns}); }
    }

    /** Whether a slot carries a line that is not a branch of edge k (one sharing its sending or its receiving gauge). */
    private static boolean foreign(List<Integer> lines,int k,int[][] edges,boolean[][] joined) {
        if (lines==null) return false;
        for (int e:lines) if (joined!=null ? !joined[e][k] : edges[e][0]!=edges[k][0] && edges[e][1]!=edges[k][1]) return true;
        return false;
    }

    /** Kahn's algorithm, upstream first; a cycle falls back to the lowest remaining scan index. */
    private static List<Integer> topological(PlantTopologyScanner.Graph graph) {
        int n=graph.nodes().size();
        var in=new int[n];
        for (var e:graph.edges()) in[e.to()]++;
        var order=new ArrayList<Integer>();
        var done=new boolean[n];
        var tags=tagOrder(graph);
        var fed=new boolean[n];
        while (order.size()<n) {
            int next=-1;
            for (int i:tags) if (next<0 && !done[i] && in[i]==0) next=i;
            // Break a recycle where the feed enters it, before considering an arbitrary tag.
            for (int i:tags) if (next<0 && !done[i] && fed[i]) next=i;
            for (int i:tags) if (next<0 && !done[i]) next=i;
            done[next]=true;order.add(next);
            for (var e:graph.edges()) if (e.from()==next) { in[e.to()]--;fed[e.to()]=true; }
        }
        return order;
    }
}
