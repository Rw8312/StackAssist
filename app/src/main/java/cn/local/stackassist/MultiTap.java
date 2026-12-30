package cn.local.stackassist;

import java.util.ArrayList;
import java.util.List;
import static cn.local.stackassist.Vision.*;

/** Verification shared by independent tap sequences and one simultaneous gesture.
 * The result of every subset is predicted before any touch is dispatched. */
final class MultiTap {
    final Scan start;
    final Tile[] targets;
    final List<Tile> after;
    final List<List<Tile>> trays=new ArrayList<>();
    final boolean sequential;
    final int split,sets;
    private int issued;
    private boolean interrupted;
    final boolean lastSet;
    private Scan last;
    private int samples,copies,accepted;
    private boolean transition;
    enum Result { WAIT, COMPLETE, PARTIAL, UNCHANGED, NEW_LEVEL, STOP }

    private MultiTap(Scan scan,Tile[] selected){
        this(scan,selected,selected.length,1,false);
    }
    MultiTap(Scan scan,Tile[] selected,int split,int sets,boolean sequential){
        if(selected.length<2 || selected.length>6 || scan.rack.size()+selected.length>6)
            throw new IllegalArgumentException("unsafe capacity");
        if(split<1 || split>selected.length || sets<0)throw new IllegalArgumentException("invalid route");
        for(int i=0;i<selected.length;i++){
            Tile a=selected[i];
            if(a==null || !scan.board.contains(a))throw new IllegalArgumentException("invalid target");
            for(int j=0;j<i;j++){
                Tile b=selected[j];
                if(a==b || Math.abs(a.x-b.x)<=5 && Math.abs(a.y-b.y)<=5)
                    throw new IllegalArgumentException("duplicate target");
            }
        }
        start=scan;targets=selected.clone();this.split=split;this.sets=sets;this.sequential=sequential;
        issued=selected.length;
        trays.add(new ArrayList<>(scan.rack));
        for(int mask=1;mask<(1<<selected.length);mask++){
            int bit=Integer.highestOneBit(mask);
            List<Tile> prior=trays.get(mask^bit);
            Tile t=selected[Integer.numberOfTrailingZeros(bit)];
            ArrayList<Tile> next=new ArrayList<>(prior);
            int matches=0;
            for(Tile a:prior)if(a.group==t.group)matches++;
            if(matches==2)next.removeIf(a->a.group==t.group);
            else next.add(t);
            trays.add(next);
        }
        after=trays.get(trays.size()-1);
        lastSet=after.isEmpty() && scan.board.size()==targets.length;
    }
    static boolean compatible(Scan a,Scan b){
        return a!=null && b!=null && a.good() && b.good() && a.controls && b.controls &&
            a.spentMask==b.spentMask && a.h==b.h && a.inset==b.inset && Math.abs(a.rail-b.rail)<=3;
    }
    private static boolean still(Tile t,Scan scan,boolean strict) {
        for(Tile p:scan.board){
            if(Math.abs(t.x-p.x)>5 || Math.abs(t.y-p.y)>5)continue;
            if(strict ? p.fit>=.81 && Math.abs(p.side-t.side)<=4 && t.distance(p)<=16 : t.sameIcon(p))return true;
        }
        return false;
    }
    static boolean strong(Tile t,Scan prior){
        return t.side>=66 && t.side<=79 && t.fit>=.81 && still(t,prior,true);
    }
    private static boolean pair(Tile a,Tile b){
        int dx=a.x-b.x,dy=a.y-b.y;
        return dx*dx+dy*dy>=68*68 && a.distance(b)<=16;
    }
    static boolean separate(Tile t,Scan s) {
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
    boolean clean(){return !interrupted && samples==1 && accepted==count();}
    void interrupted(int sent){
        interrupted=true;
        issued=Math.max(0,Math.min(targets.length,sent));
    }
    String description(){
        if(!sequential)return count()==3?"三指同点":"双指同点";
        return sets==0?"连点解锁 2 张":"推演 "+sets+" 组 · 连点 "+count()+" 张";
    }
    private boolean selected(Tile t){
        for(int i=0;i<issued;i++)if(targets[i]==t)return true;
        return false;
    }
    private boolean localChanges(Scan frame) {
        ArrayList<Tile> unchanged=new ArrayList<>();
        for(Tile a:start.board)if(!selected(a))unchanged.add(a);
        if(!Scan.preserves(unchanged,frame.board,5))return false;
        for(Tile a:frame.board) {
            if(still(a,start,false))continue;
            boolean near=false;
            for(int i=0;i<issued;i++){
                Tile p=targets[i];
                if(Math.abs(a.x-p.x)<=75 && Math.abs(a.y-p.y)<=75){near=true;break;}
            }
            if(!near)return false;
        }
        return true;
    }
    private int matches(Scan frame) {
        if(!compatible(start,frame) || !localChanges(frame))return -1;
        int mask=0;
        for(int i=0;i<issued;i++)if(!still(targets[i],frame,false))mask|=1<<i;
        if(mask==0)return start.gold==frame.gold && start.samePosition(frame)?0:-1;
        return frame.sameRack(trays.get(mask)) ? Integer.bitCount(mask) : -1;
    }
    private boolean decisive(Scan frame){
        if(interrupted || lastSet || start.gold!=frame.gold || Math.abs(start.rail-frame.rail)>1 ||
                frame.rack.size()>=5 || start.rack.size()>=5 || !compatible(start,frame))return false;
        for(Tile t:frame.board)if(t.fit<.81 || t.y+t.side/2>=frame.rail)return false;
        for(Tile t:start.board)if(!selected(t) && !still(t,frame,true))return false;
        return true;
    }
    Result verify(Scan frame){return verify(frame,false);}
    Result verify(Scan frame,boolean quick){
        samples++;
        boolean valid=frame.good() && frame.controls;
        copies=valid?(last!=null && frame.gold==last.gold && frame.samePosition(last)?copies+1:1):0;
        last=valid?frame:null;
        if(!valid)transition=true;
        if(valid && (copies>=2 || quick && decisive(frame))){
            int done=matches(frame);
            if(done==count()){accepted=done;return Result.COMPLETE;}
            // A partially accepted gesture or a stale frame is never re-sent.
            // Wait for the animation to settle before planning fresh single taps.
            if(done>0 && copies>=(sequential?2:3)){accepted=done;return Result.PARTIAL;}
            if(done==0 && copies>=(sequential?3:4))return Result.UNCHANGED;
            if(done<0 && copies>=2 && lastSet && !interrupted && transition && frame.rack.isEmpty() && frame.board.size()>=3 &&
                    !start.samePosition(frame) && compatible(start,frame)){
                accepted=count();return Result.NEW_LEVEL;
            }
            if(done<0 && copies>=5 && !lastSet)return Result.STOP;
        }
        return samples>=(lastSet?26:12)?Result.STOP:Result.WAIT;
    }
}
