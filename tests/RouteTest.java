package cn.local.stackassist;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.EngineTest.check;
import static cn.local.stackassist.MultiTap.Result.*;
import java.util.*;

final class RouteTest {
    static Scan make(String tray,String board){
        Scan s=new Scan();s.controls=true;s.rail=1020;s.h=1280;s.groups=9;
        for(int i=0;i<board.length();i++){
            int id=board.charAt(i)-48;
            Tile t=new Tile(120+90*(i%5),270+110*(i/5),72,.96,new int[]{id*49});
            t.group=id;s.board.add(t);
        }
        for(int i=0;i<tray.length();i++){
            int id=tray.charAt(i)-48;
            Tile t=new Tile(70+77*i,1067,77,.98,new int[]{49*id});
            t.group=id;s.rack.add(t);
        }
        return s;
    }
    static MultiTap plan(Scan s){return LookAhead.plan(s,Planner.plan(s,false),s,2);}
    static MultiTap six(){return plan(make("","1112223"));}
    static Scan receipt(MultiTap route,int bits){
        // Generate independent outcomes using modular counts, not the planner's tray code.
        Scan s=make("","");
        s.board.addAll(route.start.board);
        int[] counts=new int[10];
        for(Tile t:route.start.rack)counts[t.group]++;
        for(int i=0;i<route.count();i++){
            if((bits&(1<<i))==0)continue;
            Tile t=route.targets[i];
            check(s.board.remove(t),"unique and visible");
            counts[t.group]=(counts[t.group]+1)%3;
        }
        for(int id=9;id>=1;id--)for(int i=0;i<counts[id];i++)s.rack.add(EngineTest.mock(id,i));
        return s;
    }
    static void receipts(){
        for(int mask=0;mask<64;mask++){
            MultiTap route=six();
            check(route.sets==2 && route.split==3 && route.count()==6,"3+3 path");
            Scan view=receipt(route,mask);
            check(view.sameRack(route.trays.get(mask)),"predicted tray "+mask);
            int n=Integer.bitCount(mask);
            MultiTap.Result state=route.verify(view,true);
            if(n==6)check(state==COMPLETE,"only one frame needed");
            else {
                check(state==WAIT,"incomplete needs more frames");
                state=route.verify(view,true);
                if(n==0){check(state==WAIT,"ignore second stale");state=route.verify(view,true);}
                check(state==(n==0?UNCHANGED:PARTIAL),"subset "+mask+" got "+state);
            }
            check(route.confirmed()==n,"credit "+mask);
        }
        System.out.println("All 64 delivery patterns checked, six accepted in one result frame.");
    }
    static void uncertain(){
        MultiTap r=six();Scan end=receipt(r,63);
        check(r.verify(r.start,true)==WAIT && r.verify(end,true)==COMPLETE,"old screenshot then real one");
        r=six();end=receipt(r,63);end.gold=true;
        check(r.verify(end,true)==WAIT && r.verify(end,true)==COMPLETE,"skin change");
        r=six();end=receipt(r,63);end.controls=false;
        check(r.verify(end,true)==WAIT,"control row missing");
        r=six();end=receipt(r,63);end.rack.add(EngineTest.mock(5,0));
        for(int j=1;j<=5;j++)check(r.verify(end,true)==(j==5?STOP:WAIT),"wrong tray");
        r=six();end=receipt(r,63);end.board.remove(0);end.board.add(EngineTest.mock(4,6));
        check(r.verify(end,true)==WAIT,"unrelated movement");
        r=six();end=receipt(r,63);end.board.add(new Tile(420,800,72,.96,new int[]{35}));
        check(r.verify(end,true)==WAIT,"distant new tile");
        r=six();end=receipt(r,63);end.board.add(r.targets[0]);
        check(r.verify(end,true)==WAIT,"old tile remains");
        r=six();r.interrupted(2);
        check(r.verify(receipt(r,63),true)==WAIT,"never accept unsent actions");
        Scan actual=receipt(r,3);
        check(r.verify(actual,true)==WAIT && r.verify(actual,true)==PARTIAL,"two completed before interrupt");
        r=six();end=receipt(r,63);
        check(r.verify(end,false)==WAIT && r.verify(end,false)==COMPLETE,"balanced always rechecks");
        Scan last=make("","111222");r=plan(last);
        check(r.lastSet,"last pair of sets");
        check(r.verify(new Scan().fail("end"),true)==WAIT,"empty level");
        end=make("","333444555");
        check(r.verify(end,true)==WAIT && r.verify(end,true)==NEW_LEVEL,"transition");
    }
    static void predict(){
        MultiTap r=plan(make("11","12223"));
        check(r!=null && r.count()==4 && r.split==1 && r.after.size()==0,"cash one then three");
        r=plan(make("12","112235"));
        check(r!=null && r.count()==4 && r.split==2 && r.after.size()==0,"2 + 2");
        r=plan(make("3","1112224"));
        check(r.count()==3 && r.after.size()==1,"never reserve seven or more cells");
        check(plan(make("1234","1122"))==null,"crowded");
        Scan s=make("","1112223");
        check(LookAhead.plan(s,Planner.plan(s,false),null,2)==null,"missing history");
        check(LookAhead.plan(s,Planner.plan(s,false),s,0)==null,"disabled");
        check(LookAhead.plan(s,Planner.plan(s,false),s,1).sets==1,"balanced");
        check(s.board.size()==7 && s.rack.isEmpty(),"projection is pure");
        Scan other=make("","1112223");other.inset=10;
        check(LookAhead.plan(s,Planner.plan(s,false),other,2)==null,"screen moved");
        Scan pair=make("11","234");
        pair.hints.add(new Underlay.Hint(165,315,1,new int[]{0,1},.96));
        r=plan(pair);
        check(r!=null && r.sets==0 && r.count()==2 && r.after.size()==4,"strong shared reveal");
        check(LookAhead.plan(pair,Planner.plan(pair,true),pair,2)==null,"respect safe setting");
        Scan result=LookAhead.project(pair,r.targets);
        check(result.board.size()==1 && result.hints.isEmpty(),"do not click projected tile");
        pair.hints.clear();pair.hints.add(new Underlay.Hint(165,315,1,new int[]{0,1},.7));
        check(plan(pair)==null,"do not queue uncertain reveals");
    }
    static void timing(){
        LegacyTempo q=new LegacyTempo(LegacyTempo.Mode.FAST);MultiTap r=six();
        int t=0;
        for(int j=0;j<r.count();j++)t+=q.press(false)+(j==0?0:q.quiet(j==r.split));
        long elapsed=t+q.delay(q.settleSequence(false),t);
        check(t==500 && elapsed==810,"ideal six");
        int old=2*(48+q.after(true)+q.gap());
        check(old==1526,"3.1 two perfect multi groups");
        System.out.println("Ideal timers for six: 3.1="+old+" ms, 3.2="+elapsed+" ms including a "+t+" ms tap chain.");
        q.missed(false);check(q.groupLimit()==1 && q.quiet(false)>44,"slow down on misses");
        q.missed(true);check(q.groupLimit()==0,"temporary single mode");
        for(int i=0;i<3;i++)q.verified(4400+i*500,false,1);
        check(q.groupLimit()==1,"recover after three singles");
        for(int i=0;i<3;i++)q.verified(8100+i*500,false,2);
        check(q.groupLimit()==2,"full recovery");
    }
    static void inputs(String[] paths)throws Exception{
        for(int i=0;i<paths.length;i++){
            int[] data=Replay.pixels(Replay.read(paths[i]));
            Vision.Frames cache=new Vision.Frames();
            Scan prior=cache.read(data,data.length/W);
            Scan s=cache.read(data,data.length/W);
            MultiTap p=LookAhead.plan(s,Planner.plan(s,false),prior,2);
            if(i==2){check(p==null && Planner.plan(s,false).clears,"wool alone");continue;}
            check(p!=null && p.count()==6 && p.sets==2,"two groups on real layout "+i);
            int[] altered=data.clone();
            for(int j=0;j<p.count();j++){
                Tile t=p.targets[j];
                int expected=i==0?(j<3?1:2):(j<3?5:3);
                check(Accuracy.label(t,i)==expected,"hand-checked identifier");
                Replay.fill(altered,t.x-34,t.y-34,68,68,0xffc5fd8b);
            }
            Scan next=cache.read(altered,data.length/W);
            check(p.verify(next,true)==COMPLETE,"one result frame from simulated removal "+i+" / "+next.board.size());
            System.out.println("User layout "+i+" two sets, simulated removal accepted in one follow-up frame.");
        }
    }
    public static void main(String[] paths)throws Exception{
        receipts();uncertain();predict();timing();inputs(paths);
        System.out.println("PASS: "+EngineTest.successful+" sequence and timing checks.");
    }
}
