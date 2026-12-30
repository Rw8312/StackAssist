package cn.local.stackassist;

import static cn.local.stackassist.Vision.Scan;

/** Per-run observation filters. No Android dependencies or disk persistence. */
final class AutoPlay {
    private Scan last;
    private int copies;
    boolean retried;
    int samples;
    void reset() {
        last=null;copies=0;samples=0;retried=false;
    }
    void observe(Scan s) {
        samples++;
        copies=s.good()?(last!=null && last.controls==s.controls && last.spentMask==s.spentMask && last.gold==s.gold && s.samePosition(last)?copies+1:1):0;
        last=s.good()?s:null;
    }
    boolean stable(){return copies>=2;}
    enum Result {WAIT, ACCEPT, NEW_LEVEL, RETRY, STOP}
    Result verify(Scan before,Planner.Move move,Scan frame,boolean auto) {
        return verify(before,move,frame,auto,false);
    }
    // The quick path requires a verified tray transition, exact continuity
    // of all other bright cards and a clear change at the selected position.
    // Never infer two taps from a single screenshot.
    private boolean settled(Scan before,Planner.Move move,Scan frame) {
        if(retried || samples!=1 || !before.controls || !frame.controls ||
                before.gold!=frame.gold || before.rack.size()>=5 || frame.rack.size()>=5 ||
                Math.abs(before.rail-frame.rail)>1 || before.board.size()<=1)return false;
        for(Vision.Tile tile:before.board) {
            boolean present=false;
            for(Vision.Tile other:frame.board) {
                if(Math.abs(tile.x-other.x)<=5 && Math.abs(tile.y-other.y)<=5 &&
                        tile.sameIcon(other)){present=true;break;}
            }
            if((tile==move.tile)==present)return false;
        }
        // New cards may appear underneath the old one. A distant extra
        // candidate could be a tile in flight. Re-read before acting on it.
        for(Vision.Tile t:frame.board) {
            boolean known=false;
            for(Vision.Tile p:before.board) {
                if(p==move.tile) continue;
                if(Math.abs(t.x-p.x)<=5 && Math.abs(t.y-p.y)<=5){known=true;break;}
            }
            if(!known && (Math.abs(t.x-move.tile.x)>70 || Math.abs(t.y-move.tile.y)>70))return false;
        }
        return true;
    }
    Result verify(Scan before,Planner.Move move,Scan frame,boolean auto,boolean quick) {
        observe(frame);
        if(before==null || move==null || move.tile==null)return Result.STOP;
        // Tool changes invalidate a verification, even during a level transition.
        // The service independently resets and observes the new board.
        if(frame.good() && frame.controls && frame.spentMask!=before.spentMask)return Result.STOP;
        boolean ended=move.clears && move.after.isEmpty() && before.board.size()==1;
        if(frame.good() && (!auto || frame.controls)) {
            if(ended && auto && frame.rack.isEmpty() && frame.board.size()>=3)
                return stable()?Result.NEW_LEVEL:(samples>=26?Result.STOP:Result.WAIT);
            if(move.accepts(before,frame)) {
                if(auto && !stable() && !(quick && settled(before,move,frame)))
                    return samples>=12?Result.STOP:Result.WAIT;
                return Result.ACCEPT;
            }
            // A single slow or ignored tap may be retried only after multiple
            // fresh, identical observations. Never chase moving coordinates.
            if(auto && copies>=4 && MultiTap.compatible(before,frame) && before.gold==frame.gold &&
                    before.samePosition(frame) && !retried) {
                retried=true; copies=0;samples=0;last=null;return Result.RETRY;
            }
            if(copies>=5 && (!ended || before.samePosition(frame)))return Result.STOP;
        }
        return samples>=(ended && auto?26:12)?Result.STOP:Result.WAIT;
    }
}
