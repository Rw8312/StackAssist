package cn.local.stackassist;
import java.util.Random;
import static cn.local.stackassist.Vision.*;

/**
 * Paired, deterministic simulations of limited information, not a game emulator.
 * In each stack only the top item can be selected. Choice gets no private state.
 */
public final class StrategyTrial {
    static final int ROUNDS=1000;
    static Tile oldPolicy(Scan s) {
        int n=s.rack.size();
        int[] held=new int[s.groups+1], seen=new int[s.groups+1];
        for(Tile t:s.rack)held[t.group]++;
        for(Tile t:s.board)seen[t.group]++;
        Tile best=null;double score=-Double.MAX_VALUE;
        for(Tile t:s.board) {
            int k=t.group, cost=3-held[k];
            if(seen[k]<cost || n+cost>7)continue;
            double value=100*held[k]+Planner.value(t)+Math.min(3,seen[k]-cost)*.3;
            if(value>score) {score=value;best=t;}
        }
        if(best!=null || n>=5)return best;
        for(Tile t:s.board) {
            double value=Planner.value(t)+1.8*held[t.group]+(seen[t.group]>1?.7:0);
            if(value>score) {score=value;best=t;}
        }
        return best;
    }
    final int types, stacks, height;
    boolean trace;
    final int[] draw,chance,error,decoy;
    StrategyTrial(int types,int stacks,int seed) {
        this.types=types;this.stacks=stacks;height=types*6/stacks;
        int total=height*stacks;
        if(total!=types*6)throw new IllegalArgumentException();
        draw=new int[total];chance=new int[total];error=new int[total];decoy=new int[total];
        Random rng=new Random(seed);
        for(int i=0;i<total;i++) {
            int j=rng.nextInt(i+1);draw[i]=draw[j]; draw[j]=1+i%types;
            chance[i]=rng.nextInt(100);error[i]=rng.nextInt(100);decoy[i]=rng.nextInt(types)+1;
        }
    }
    boolean clear(int policy,int reveal,int mistakes) {
        int[] depth=new int[stacks],count=new int[types+1];
        int occupied=0;
        for(int step=0;step<draw.length;step++){
            Scan s=new Scan();s.groups=types;
            boolean[] known=new boolean[types+1];
            for(int k=1;k<=types;k++)for(int z=0;z<count[k];z++){
                s.rack.add(EngineTest.mock(k,z));known[k]=true;
            }
            int[] stackIndex=new int[stacks];
            for(int j=0;j<stacks;j++)if(depth[j]<height){
                int v=j*height+depth[j];
                int i=s.board.size();stackIndex[i]=j;
                Tile t=EngineTest.mock(draw[v],j);
                t.reserve=j<2;
                t.uncover=depth[j]+1<height?2:0;
                s.board.add(t);known[t.group]=true;
            }
            if(policy!=0)for(int i=0;i<s.board.size();i++){
                int j=stackIndex[i],v=j*height+depth[j];
                if(j<2 || depth[j]+1==height || chance[v]>=reveal)continue;
                int guess=error[v]<mistakes?decoy[v]:draw[v+1];
                if(known[guess])s.hints.add(new Underlay.Hint(100+50*j,410,guess,new int[]{i},.86));
            }
            Tile next=policy==0?oldPolicy(s):policy==2?DeepPlan.solve(s).first.tile:Planner.plan(s,false).tile;
            if(trace) {
                System.out.printf("step=%d held=",step+1);
                for(Tile r:s.rack)System.out.print(r.group+" ");
                System.out.print(" tops=");
                for(Tile t:s.board)System.out.print(t.group+" ");
                System.out.print(" hints=");
                for(Underlay.Hint h:s.hints) System.out.print((stackIndex[h.blockers[0]]+1)+"->"+h.group+" ");
                System.out.println(next==null?" STOP":" pickStack="+(stackIndex[s.board.indexOf(next)]+1)+" icon="+next.group);
            }
            if(next==null)return false;
            int chosen=s.board.indexOf(next);
            if(chosen<0)throw new AssertionError("unavailable selection");
            int j=stackIndex[chosen], value=draw[j*height+depth[j]++];
            occupied++;
            if(++count[value]==3){count[value]=0;occupied-=3;}
            if(occupied>6)throw new AssertionError("overflow");
        }
        if(occupied!=0)throw new AssertionError("bad remainder");
        return true;
    }
    public static void main(String[] args) {
        if(args.length>0){
            StrategyTrial single=new StrategyTrial(10,10,Integer.parseInt(args[0]));
            single.trace=true;
            System.out.println("Old: "+single.clear(0,0,0));
            System.out.println("New: "+single.clear(1,65,10));
            return;
        }
        for(int[] spec:new int[][]{{10,10},{12,9},{14,12}}) {
            StringBuilder missed=new StringBuilder();
            int old=0,none=0,partial=0,noisy=0,worse=0,better=0;
            for(int i=0;i<ROUNDS;i++){
                StrategyTrial test=new StrategyTrial(spec[0],spec[1],170119+i);
                boolean x=test.clear(0,0,0),y=test.clear(1,65,10);
                if(x)old++;
                if(test.clear(1,0,0))none++;
                if(test.clear(1,65,0))partial++;
                if(y)noisy++;
                if(x&&!y){worse++;missed.append(170119+i).append(" ");}
                if(!x&&y)better++;
            }
            System.out.printf("%d types, %d stacks, %d trials: old=%d new(blind)=%d new(partial)=%d new(noisy)=%d better=%d worse=%d%n",
                    spec[0],spec[1],ROUNDS,old,none,partial,noisy,better,worse);
            if(worse>0)System.out.println("Seeds completing only with old policy: "+missed);
        }
    }
}
