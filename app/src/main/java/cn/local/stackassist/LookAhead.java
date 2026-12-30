package cn.local.stackassist;

import static cn.local.stackassist.Vision.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Project the visible part of the board. Nothing inferred from the underside
 * can be added to the list of actual touches, even after a simulated removal. */
final class LookAhead {
    private LookAhead(){}
    static Scan project(Scan before,Tile[] picks){
        Scan sim=new Scan();
        sim.h=before.h;sim.inset=before.inset;sim.rail=before.rail;sim.gold=before.gold;
        sim.controls=before.controls;sim.groups=before.groups;
        sim.board.addAll(before.board);sim.rack.addAll(before.rack);
        for(Tile t:picks){
            if(t==null || !sim.board.remove(t) || sim.rack.size()>=6)return null;
            Planner.Move pick=new Planner.Move(sim,t,"");
            sim.rack.clear();sim.rack.addAll(pick.after);
        }
        // Re-index the remaining blockers. A fully exposed *guess* is not a
        // known bright tile. It is deliberately absent from the projected board.
        for(Underlay.Hint h:before.hints){
            int[] keep=new int[h.blockers.length];
            int n=0;
            for(int idx:h.blockers){
                int pos=sim.board.indexOf(before.board.get(idx));
                if(pos>=0)keep[n++]=pos;
            }
            if(n>0)sim.hints.add(new Underlay.Hint(h.x,h.y,h.group,Arrays.copyOf(keep,n),h.confidence));
        }
        return sim;
    }
    private static boolean possible(Tile t,Scan scan,Scan prior) {
        if(t==null || !scan.board.contains(t) || !MultiTap.strong(t,prior) || !MultiTap.separate(t,scan))return false;
        for(Tile r:scan.rack)if(t.group==r.group && t.distance(r)>16)return false;
        return true;
    }
    private static boolean distinct(List<Tile> planned,Tile[] extra){
        for(Tile p:extra)for(Tile q:planned) {
            int x=p.x-q.x,y=p.y-q.y;
            if(x*x+y*y<68*68)return false;
        }
        return true;
    }
    static MultiTap plan(Scan start,Planner.Move initial,Scan prior,int limit){
        if(limit<1 || !MultiTap.compatible(start,prior) || start.gold!=prior.gold ||
                start.rack.size()>3 || initial==null || initial.tile==null)return null;
        Scan s=start;
        Planner.Move move=initial;
        List<Tile> route=new ArrayList<>();
        int sets=0,split=0;
        while(sets<Math.min(2,limit) && move.tile!=null){
            if(!possible(move.tile,s,prior))break;
            Tile[] part;
            if(move.clears)part=new Tile[]{move.tile};
            else {
                MultiTap proposed=MultiTap.propose(s,move,prior);
                if(proposed==null){
                    // Never combine exploring a lower layer with an unrelated set.
                    Tile other=move.secondBlocker;
                    if(sets==0 && start.rack.size()<=2 && possible(other,start,prior) &&
                            distinct(Arrays.asList(move.tile),new Tile[]{other})){
                        return new MultiTap(start,new Tile[]{move.tile,other},2,0,true);
                    }
                    break;
                }
                part=proposed.targets;
            }
            // Leave a free cell even if no animation has drained the tray yet.
            if(start.rack.size()+route.size()+part.length>6 || !distinct(route,part))break;
            Scan predicted=project(s,part);
            if(predicted==null || predicted.rack.size()!=s.rack.size()+part.length-3)break;
            route.addAll(Arrays.asList(part));
            if(sets++==0)split=route.size();
            if(sets>=limit || sets==2 || predicted.board.isEmpty())break;
            s=predicted;
            move=Planner.plan(s,true);
        }
        return route.size()>=2?new MultiTap(start,route.toArray(new Tile[0]),split,sets,true):null;
    }
}
