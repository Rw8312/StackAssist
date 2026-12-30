package cn.local.stackassist;

import java.util.ArrayList;
import java.util.List;
import static cn.local.stackassist.Vision.*;
import cn.local.stackassist.Underlay.Hint;

/**
 * Find the cheapest legal path to a triple. A partially seen card has a cost:
 * first remove every overlapping bright tile, with shared blockers counted once.
 * Only bright tiles can be selected. Hypothetical reveals never enter a gesture.
 */
final class Forecast {
    static final double RESERVE_PENALTY=.5;
    final Scan scan;
    final int[] held,seen;
    final double[] utility;
    final int occupied,visible;
    final int[] goal=new int[3];
    final int[] picked;
    int stamp;
    int bestCost;
    Tile first,partner;
    double best=Double.NEGATIVE_INFINITY;
    Forecast(Scan s,int[] held,int[] seen) {
        scan=s;this.held=held;this.seen=seen;occupied=s.rack.size();visible=s.board.size();
        picked=new int[visible];utility=new double[visible];
        for(int i=0;i<visible;i++) {
            Tile t=s.board.get(i);
            utility[i]=Planner.value(t)-(t.reserve?RESERVE_PENALTY:0.0);
        }
        // Accumulate each blocker contribution once. For any individual tile,
        // summation order stays unchanged, so this is an exact optimization.
        for(Hint h:s.hints){
            int n=held[h.group]+seen[h.group];
            double urgency=held[h.group]==2?9:n==2?5:held[h.group]>0?3:1.25;
            double add=urgency*h.confidence/h.blockers.length;
            for(int j:h.blockers)utility[j]+=add;
        }
    }
    double value(Tile t){return utility[scan.board.indexOf(t)];}
    Planner.Move next() {
        if(occupied>=6)return null;
        for(int id=1;id<held.length;id++){
            List<Integer> options=new ArrayList<>();
            for(int i=0;i<visible;i++)if(scan.board.get(i).group==id)options.add(i);
            for(int i=0;i<scan.hints.size();i++)if(scan.hints.get(i).group==id)options.add(visible+i);
            int need=3-held[id];
            if(need>0 && options.size()>=need && need<=7-occupied)choose(id,options,0,0,need);
        }
        if(first==null)return null;
        return new Planner.Move(scan,first,"解锁下层 · 预计 "+bestCost+" 步三消",partner);
    }
    void choose(int id,List<Integer> options,int start,int used,int need){
        if(used==need){evaluate(id,need);return;}
        for(int j=start;j<=options.size()-(need-used);j++) {
            goal[used]=options.get(j);
            choose(id,options,j+1,used+1,need);
        }
    }
    void evaluate(int id,int need){
        int cost=0,covered=0,opening=-1,otherSame=0;
        double quality=0,confidence=1;
        ++stamp;
        for(int n=0;n<need;n++) if(goal[n]<visible){
            int i=goal[n]; picked[i]=stamp; cost++; quality+=utility[i];
        }
        for(int n=0;n<need;n++) if(goal[n]>=visible){
            Hint h=scan.hints.get(goal[n]-visible);
            covered++; cost++; confidence*=h.confidence;
            for(int i:h.blockers){
                if(picked[i]!=stamp) {
                    if(scan.board.get(i).group==id) otherSame++;
                    picked[i]=stamp;
                    cost++;quality+=utility[i];
                }
                if(opening<0 || utility[i]>utility[opening])opening=i;
            }
        }
        if(opening<0 || otherSame!=0 || cost+occupied>7) return;
        // Do not bet the final free slot on a barely identifiable fragment.
        if(cost+occupied==7 && confidence<.72) return;
        double score=held[id]*39-cost*30-covered*6+confidence*40+quality/cost+utility[opening]*.3;
        if(score>best) {
            best=score; first=scan.board.get(opening);bestCost=cost;
            partner=null;
            // Only a single well supported hint with two necessary exposed
            // blockers. Do not enqueue any card that would be revealed.
            if(covered==1 && confidence>=.88 && occupied<=2 && cost+occupied<=6){
                for(int n=0;n<need;n++)if(goal[n]>=visible){
                    int[] pair=scan.hints.get(goal[n]-visible).blockers;
                    if(pair.length==2 && (pair[0]==opening || pair[1]==opening))
                        partner=scan.board.get(pair[0]==opening?pair[1]:pair[0]);
                }
            }
        }
    }
}
