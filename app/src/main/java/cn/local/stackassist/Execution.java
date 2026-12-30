package cn.local.stackassist;

import static cn.local.stackassist.Vision.*;
import java.util.ArrayList;
import java.util.List;

/** Select a short verified prefix. The depth of the search never extends
 * the lifetime of a screen coordinate. No predicted underlay is a tap target. */
final class Execution {
    private Execution(){}
    static boolean credible(Scan s,Tile first){
        if(first==null || !s.controls || !s.good() || !s.board.contains(first) || first.fit<.72)return false;
        // A weak transitive link between lookalike icons cannot be used to fill
        // the last slot. Check every held match directly against the proposed tile.
        int count=0;
        for(Tile p:s.rack)if(p.group==first.group){
            if(first.distance(p)>19)return false;
            count++;
        }
        if(s.rack.size()>=6 && count!=2)return false;
        if(count>0 || s.rack.size()>=4)
            for(Tile p:s.rack)if(p.group!=first.group && first.distance(p)<25)return false;
        return true;
    }
    static boolean needObservation(Scan s,Tile t,Scan prior){
        if(!MultiTap.compatible(s,prior) || s.gold!=prior.gold)return true;
        boolean stable=false;
        for(Tile a:prior.board)if(Math.abs(t.x-a.x)<=4 && Math.abs(t.y-a.y)<=4 &&
                Math.abs(t.side-a.side)<=4 && t.distance(a)<=16){stable=true;break;}
        if(!stable)return true;
        return (t.fit<.88 || s.rack.size()>=4) && !s.samePosition(prior);
    }
    static MultiTap prefix(Scan s,DeepPlan plan,Scan prior,Tempo tempo) {
        if(tempo.window()==0 || plan.visible.isEmpty() || s.rack.size()>=4 ||
            !MultiTap.compatible(s,prior) || s.gold!=prior.gold)return null;
        List<Tile> picked=new ArrayList<>();
        int groups=0,split=0;
        boolean stopAfter=false;
        for(Tile[] set:plan.visible){
            if(s.rack.size()+picked.size()+set.length>6 || picked.size()+set.length>tempo.window())break;
            boolean eligible=true,exposesStack=false;
            ArrayList<Tile> checked=new ArrayList<>(picked);
            for(Tile t:set){
                if(s.parked(t) || !credible(s,t) || t.fit<.85 || !MultiTap.strong(t,prior) ||
                        !MultiTap.separate(t,s)){eligible=false;break;}
                for(Tile r:s.rack)if(r.group==t.group && t.distance(r)>15)eligible=false;
                for(Tile a:checked){
                    int dx=t.x-a.x,dy=t.y-a.y;
                    if(dx*dx+dy*dy<68*68)eligible=false;
                    if(t.group==a.group && t.distance(a)>15)eligible=false;
                    // Different groups in the same stack area can change when
                    // the first one clears. Re-read them before following up.
                    if(picked.contains(a) && Math.abs(dx)<=76 && Math.abs(dy)<=76)eligible=false;
                }
                if(t.reserve || t.fit<.91)exposesStack=true;
                checked.add(t);
            }
            if(!eligible || (groups>0 && exposesStack))break;
            picked=checked;
            if(groups++==0)split=picked.size();
            stopAfter=exposesStack || s.rack.size()>1 || s.board.size()==picked.size();
            if(stopAfter)break;
        }
        if(picked.size()<2)return null;
        return new MultiTap(s,picked.toArray(new Tile[0]),split,groups,true);
    }
}
