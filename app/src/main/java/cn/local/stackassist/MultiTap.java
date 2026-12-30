package cn.local.stackassist;

import java.util.ArrayList;
import java.util.List;
import static cn.local.stackassist.Vision.*;

/** A single simultaneous gesture. Every non-empty subset must independently
 * fit the tray regardless of the OS order. Only known complete triples qualify. */
final class MultiTap {
    final Scan start;
    final Tile[] targets;
    final List<Tile> after=new ArrayList<>();
    final boolean lastSet;
    private Scan last;
    private int samples,copies,accepted;
    private boolean transition;
    enum Result { WAIT, COMPLETE, PARTIAL, UNCHANGED, NEW_LEVEL, STOP }

    private MultiTap(Scan scan,Tile[] selected){
        start=scan;targets=selected;
        for(Tile t:scan.rack)if(t.group!=selected[0].group)after.add(t);
        lastSet=after.isEmpty() && scan.board.size()==targets.length;
    }
    private static boolean compatible(Scan a,Scan b){
        return a!=null && b!=null && a.good() && b.good() && a.controls && b.controls &&
            a.h==b.h && a.inset==b.inset && Math.abs(a.rail-b.rail)<=3;
    }
    private static boolean still(Tile t,Scan scan,boolean strict) {
        for(Tile p:scan.board){
            if(Math.abs(t.x-p.x)>5 || Math.abs(t.y-p.y)>5)continue;
            if(strict ? p.fit>=.81 && Math.abs(p.side-t.side)<=4 && t.distance(p)<=16 : t.sameIcon(p))return true;
        }
        return false;
    }
    private static boolean strong(Tile t,Scan prior){
        return t.side>=66 && t.side<=79 && t.fit>=.81 && still(t,prior,true);
    }
    private static boolean pair(Tile a,Tile b){
        int dx=a.x-b.x,dy=a.y-b.y;
        return dx*dx+dy*dy>=68*68 && a.distance(b)<=16;
    }
    private static boolean separate(Tile t,Scan s) {
        for(Tile q:s.board)if(q.group!=t.group && t.distance(q)<26)return false;
        for(Tile q:s.rack)if(q.group!=t.group && t.distance(q)<26)return false;
        return true;
    }
    static MultiTap propose(Scan scan,Planner.Move move,Scan prior) {
        if(!compatible(scan,prior) || scan.gold!=prior.gold || scan.rack.size()>3 ||
                move==null || move.tile==null || move.clears || !scan.board.contains(move.tile))return null;
        Tile first=move.tile,held=null;
        for(Tile r:scan.rack)if(r.group==first.group){
            if(held!=null || r.distance(first)>16)return null;
            held=r;
        }
        int count=held==null?3:2;
        if(scan.rack.size()+count>6 || scan.board.size()<count || !strong(first,prior))return null;
        ArrayList<Tile> options=new ArrayList<>();
        for(Tile p:scan.board)if(p!=first && p.group==first.group && strong(p,prior) &&
            pair(p,first) && (held==null || held.distance(p)<=16))options.add(p);
        if(options.size()<count-1 || !separate(first,scan))return null;
        Tile[] pick=null;
        double best=-Double.MAX_VALUE;
        for(int i=0;i<options.size();i++){
            Tile p=options.get(i);
            if(!separate(p,scan))continue;
            if(count==2){
                double quality=Planner.value(p);
                if(quality>best){best=quality;pick=new Tile[]{first,p};}
            } else for(int j=i+1;j<options.size();j++){
                Tile q=options.get(j);
                if(!pair(p,q) || !separate(q,scan))continue;
                double quality=Planner.value(p)+Planner.value(q);
                if(quality>best){best=quality;pick=new Tile[]{first,p,q};}
            }
        }
        return pick==null?null:new MultiTap(scan,pick);
    }
    int count(){return targets.length;}
    int confirmed(){return accepted;}
    private boolean selected(Tile t){
        for(Tile a:targets)if(t==a)return true;
        return false;
    }
    private boolean localChanges(Scan frame) {
        for(Tile a:start.board)if(!selected(a) && !still(a,frame,false))return false;
        for(Tile a:frame.board) {
            if(still(a,start,false))continue;
            boolean near=false;
            for(Tile p:targets)if(Math.abs(a.x-p.x)<=75 && Math.abs(a.y-p.y)<=75){near=true;break;}
            if(!near)return false;
        }
        return true;
    }
    private int matches(Scan frame) {
        if(!compatible(start,frame) || !localChanges(frame))return -1;
        int changed=0;
        List<Tile> partial=new ArrayList<>(start.rack);
        for(Tile p:targets)if(!still(p,frame,false)){changed++;partial.add(p);}
        if(changed==0)return start.gold==frame.gold && start.samePosition(frame)?0:-1;
        // A triple with an empty initial tray leaves it empty. The tray alone
        // cannot confirm that all three positions changed.
        return frame.sameRack(changed==count()?after:partial) ? changed : -1;
    }
    Result verify(Scan frame){
        samples++;
        boolean valid=frame.good() && frame.controls;
        copies=valid?(last!=null && frame.gold==last.gold && frame.samePosition(last)?copies+1:1):0;
        last=valid?frame:null;
        if(!valid)transition=true;
        if(valid && copies>=2){
            int done=matches(frame);
            if(done==count()){accepted=done;return Result.COMPLETE;}
            // A partially accepted gesture or a stale frame is never re-sent.
            // Wait for the animation to settle before planning fresh single taps.
            if(done>0 && copies>=3){accepted=done;return Result.PARTIAL;}
            if(done==0 && copies>=4)return Result.UNCHANGED;
            if(done<0 && lastSet && transition && frame.rack.isEmpty() && frame.board.size()>=3 &&
                    !start.samePosition(frame) && compatible(start,frame)){
                accepted=count();return Result.NEW_LEVEL;
            }
            if(done<0 && copies>=5 && !lastSet)return Result.STOP;
        }
        return samples>=(lastSet?26:12)?Result.STOP:Result.WAIT;
    }
}
