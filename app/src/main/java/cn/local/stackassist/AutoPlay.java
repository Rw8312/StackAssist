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
        copies=s.good()?(last!=null && last.controls==s.controls && last.gold==s.gold && s.samePosition(last)?copies+1:1):0;
        last=s.good()?s:null;
    }
    boolean stable(){return copies>=2;}
    enum Result {WAIT, ACCEPT, NEW_LEVEL, RETRY, STOP}
    Result verify(Scan before,Planner.Move move,Scan frame,boolean auto) {
        observe(frame);
        if(before==null || move==null || move.tile==null)return Result.STOP;
        boolean ended=move.clears && move.after.isEmpty() && before.board.size()==1;
        if(frame.good() && (!auto || frame.controls)) {
            if(ended && auto && frame.rack.isEmpty() && frame.board.size()>=3)
                return stable()?Result.NEW_LEVEL:(samples>=26?Result.STOP:Result.WAIT);
            if(move.accepts(before,frame)) {
                // Reconfirm all accepted automatic transitions, including newly uncovered tiles.
                if(auto && !stable())return samples>=12?Result.STOP:Result.WAIT;
                return Result.ACCEPT;
            }
            // A single slow or ignored tap may be retried only after multiple
            // fresh, identical observations. Never chase moving coordinates.
            if(auto && copies>=4 && before.samePosition(frame) && !retried) {
                retried=true; copies=0;samples=0;last=null;return Result.RETRY;
            }
            if(copies>=5 && (!ended || before.samePosition(frame)))return Result.STOP;
        }
        return samples>=(ended && auto?26:12)?Result.STOP:Result.WAIT;
    }
}
