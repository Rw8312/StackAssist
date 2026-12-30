package cn.local.stackassist;

import static cn.local.stackassist.Vision.*;
import java.util.*;

public final class Regression40 {
    static int tests;
    static void check(boolean v,String m){if(!v)throw new AssertionError(m);tests++;}
    static Tile at(int x,int y,int id){
        Tile t=new Tile(x,y,72,.98,new int[]{id*55});t.group=id;return t;
    }
    static Scan state(Tile...board){
        Scan s=new Scan();s.controls=true;s.h=1200;s.rail=900;s.groups=9;
        s.board.addAll(Arrays.asList(board));return s;
    }
    public static void main(String[]args){
        Tile a=at(150,200,1),b=at(155,200,1),c=at(450,200,2);
        Scan original=state(a,b,c);
        Scan merged=state(at(152,200,1),at(300,200,1),at(450,200,2));
        check(!merged.samePosition(original),"one frame tile cannot satisfy two originals");
        Scan swapped=state(at(155,200,1),at(146,200,1),at(450,200,2));
        check(swapped.samePosition(original),"augmenting assignment handles order ambiguity");
        Scan before=state(a,b,c);
        Planner.Move move=new Planner.Move(before,c,"test");
        Scan after=state(at(152,200,1),at(300,200,3));
        after.rack.add(at(68,947,2));
        check(!move.accepts(before,after),"single-move verification rejects missing overlapping tile");
        Tile d=at(450,350,3);
        Scan start=state(a,b,c,d);
        MultiTap batch=new MultiTap(start,new Tile[]{c,d},2,1,true);
        Scan frame=state(at(152,200,1),at(290,200,4));
        frame.rack.add(at(68,947,2));frame.rack.add(at(145,947,3));
        for(int i=0;i<5;i++)check(batch.verify(frame)!=MultiTap.Result.COMPLETE,"batch cannot reuse a matched tile");
        boolean duplicate=false;
        try{new MultiTap(start,new Tile[]{c,c},2,1,true);}catch(IllegalArgumentException x){duplicate=true;}
        check(duplicate,"duplicate gesture target rejected");
        check(Double.isInfinite(a.distance(new Tile(0,0,72,1,new int[]{1,2}))),"mismatched descriptor cannot match");
        check(!Vision.read(null,1200).good(),"null image rejected");
        check(!new Vision.Frames().read(null,1200).good(),"null frame rejected");
        Scan invalid=state(at(300,300,0));
        check(DeepPlan.solve(invalid).first.tile==null,"invalid tile group fails closed");
        invalid=state(at(300,300,2));
        invalid.hints.add(new Underlay.Hint(0,0,1,new int[]{99},.9));
        check(DeepPlan.solve(invalid).first.tile==null,"invalid hint blocker fails closed");
        invalid=state(at(300,300,2));
        invalid.rack.add(at(68,947,1));invalid.rack.add(at(145,947,1));invalid.rack.add(at(222,947,1));
        check(DeepPlan.solve(invalid).first.tile==null,"impossible tray group fails closed");
        Scan s=state(at(300,300,3));
        s.rack.add(at(68,947,1));s.rack.add(at(145,947,1));s.rack.add(at(222,947,2));
        check(s.sameRack(Arrays.asList(at(0,0,2),at(0,0,1),at(0,0,1))),"tray permutation accepted");
        check(!s.sameRack(Arrays.asList(at(0,0,2),at(0,0,2),at(0,0,1))),"tray cardinality preserved");
        AutoPlay auto=new AutoPlay();
        before=state(a,c);
        move=new Planner.Move(before,c,"test");
        Scan changed=state(a,c);changed.spentMask=Scan.SHUFFLE;
        for(int i=0;i<5;i++)check(auto.verify(before,move,changed,true)!=AutoPlay.Result.RETRY,"tool state change never retries old coordinate");
        Tempo pace=new Tempo();pace.tooSoon();int raised=pace.gap();
        for(int i=0;i<5;i++)pace.captureOk();
        check(pace.gap()==raised,"no optimistic throttle reset");
        pace.captureOk();check(pace.gap()<raised,"gradual recovery after six good captures");
        for(int i=0;i<60;i++)pace.captureOk();
        check(pace.gap()==360,"capture gap never below safe default");
        System.out.println("PASS: "+tests+" new v4.0 regression assertions");
    }
}
