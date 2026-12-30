package cn.local.stackassist;

import java.util.ArrayList;
import java.util.List;
import cn.local.stackassist.Vision.Scan;
import cn.local.stackassist.Vision.Tile;

/** Chooses the first tile. MultiTap checks any additional visible matches. Hidden tiles never count as guaranteed moves. */
final class Planner {
    static final class Move {
        final Tile tile;
        final String reason;
        final List<Tile> after = new ArrayList<>();
        final boolean clears;
        final Tile secondBlocker;
        final boolean forecast;
        Move(Scan scan, Tile tile, String reason) {
            this(scan,tile,reason,null,false);
        }
        Move(Scan scan,Tile tile,String reason,Tile secondBlocker) {
            this(scan,tile,reason,secondBlocker,true);
        }
        private Move(Scan scan,Tile tile,String reason,Tile secondBlocker,boolean forecast) {
            this.tile=tile; this.reason=reason;this.secondBlocker=secondBlocker;
            this.forecast=forecast;
            int matching=0;
            if(tile!=null) for(Tile p:scan.rack) if(p.group==tile.group) ++matching;
            clears=matching==2;
            for(Tile p:scan.rack) if(!clears || p.group!=tile.group) after.add(p);
            if(tile!=null && !clears) after.add(tile);
        }
        boolean accepts(Scan before, Scan next) {
            if(tile==null || !next.good() || before.spentMask!=next.spentMask || before.h!=next.h || before.inset!=next.inset ||
                    Math.abs(before.rail-next.rail)>3 || !next.sameRack(after)) return false;
            // Existing playable tiles cannot disappear on a normal move, except the one picked.
            // Pause on a shuffle, dialog or screen replacement, even if the tray still matches.
            boolean parked=before.parked(tile);
            if(parked && !sameParkedRow(before,next))return false;
            List<Tile> unchanged=new ArrayList<>();
            for(Tile p:before.board)if(p!=tile && !(parked && before.parked(p)))unchanged.add(p);
            return Scan.preserves(unchanged,next.board,6);
        }
        private boolean sameParkedRow(Scan before, Scan next) {
            // Allow a horizontal re-centering of the remaining 0..2 parked
            // tiles, never disappearance or a change of icon or order.
            List<Tile> a=new ArrayList<>(), b=new ArrayList<>();
            for(Tile t:before.board) if(t!=tile && before.parked(t))a.add(t);
            for(Tile t:next.board) if(next.parked(t))b.add(t);
            if(a.size()>2 || b.size()!=a.size())return false;
            a.sort((u,v)->Integer.compare(u.x,v.x));
            b.sort((u,v)->Integer.compare(u.x,v.x));
            for(int i=0;i<a.size();i++){
                Tile u=a.get(i),v=b.get(i);
                if(Math.abs(u.x-v.x)>83 || Math.abs(u.y-v.y)>6 || !u.sameIcon(v))return false;
            }
            return true;
        }
    }

    static Move plan(Scan scan,boolean cautious) {
        if(!scan.good()) return new Move(scan,null,scan.error);
        if(!validGroups(scan)) return new Move(scan,null,"识别分组不完整");
        int occupied=scan.rack.size();
        if(occupied>=7) return new Move(scan,null,"卡槽已满");
        int[] held=new int[scan.groups+1], seen=new int[scan.groups+1];
        for(Tile t:scan.rack) ++held[t.group];
        for(Tile t:scan.board) ++seen[t.group];
        Forecast f=new Forecast(scan,held,seen);
        // Rank complete sets first. Spend temporary space only if the whole set fits.
        double max=Double.NEGATIVE_INFINITY;
        Tile best=null;
        String reason="没有可成组的牌";
        for(Tile t:scan.board) {
            int id=t.group, n=held[id], needed=3-n;
            if(n>2 || seen[id]<needed || occupied+needed-1>6) continue;
            double score=100*n+f.value(t)+Math.min(3,seen[id]-needed)*.3;
            if(score>max) {
                best=t;max=score;
                reason=n==2?"补齐三张":n==1?"与槽内配对":"有三张明牌";
            }
        }
        if(best!=null) return new Move(scan,best,reason);
        if(occupied>=6) return new Move(scan,null,"六格已占用，等待可消牌");
        if(cautious) return new Move(scan,null,"没有可直接凑齐的三张");
        Planner.Move path=f.next();
        if(path!=null)return path;
        boolean pair=false;
        for(int k:held) if(k==2) pair=true;
        // No certain removal. Prefer a card that uncovers a dense stack. Keep isolated
        // duplicates in reserve and avoid expanding the number of types in the tray.
        for(Tile t:scan.board) {
            int n=held[t.group];
            if(occupied==5 && (!pair && n==0 || t.uncover<.32 && !t.reserve))continue;
            // Forecast exhausted the visible routes. Reusing its urgency here
            // would reward the same hints despite their excessive slot costs.
            double score=value(t)+n*(occupied>=4?4.5:1.8)+(seen[t.group]>1?.7:0);
            if(t.reserve)score-=Forecast.RESERVE_PENALTY*(occupied>=4?.25:1);
            else if(t.uncover<.32)score-=6;
            if(occupied>=4) {
                int index=scan.board.indexOf(t);
                for(Underlay.Hint h:scan.hints) {
                    if(h.blockers.length==1 && h.blockers[0]==index) {
                        // A known non-completing reveal is less useful than a new option.
                        score-=6;
                        break;
                    }
                }
            }
            if(score>max) {best=t;max=score;}
        }
        return new Move(scan,best,best==null?"无可行牌路，等待牌面变化":"尝试翻开下层");
    }

    private static boolean validGroups(Scan s) {
        if(s.groups<0 || s.groups>128 || s.board.size()>72)return false;
        for(Tile t:s.board)if(t.group<1 || t.group>s.groups)return false;
        int[] count=new int[s.groups+1];
        for(Tile t:s.rack)if(t.group<1 || t.group>s.groups || ++count[t.group]>2)return false;
        // Forecast accesses hint group and blocker indexes directly. A partial
        // or inconsistent scan must stop before any indexing or gesture.
        for(Underlay.Hint h:s.hints){
            if(h.group<1 || h.group>s.groups || h.blockers==null)return false;
            for(int b:h.blockers)if(b<0 || b>=s.board.size())return false;
        }
        return true;
    }
    static double value(Tile t) {
        double center=1-Math.min(1,Math.abs(t.x-300)/260.0);
        return t.uncover*1.45+center*.8+t.fit*2+(t.side>82?12:0);
    }
}
