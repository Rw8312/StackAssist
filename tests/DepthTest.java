package cn.local.stackassist;

import java.util.*;
import static cn.local.stackassist.EngineTest.check;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.RouteTest.make;

public class DepthTest {
    static void validate(Scan s,DeepPlan p) {
        Set<Tile> unique=new HashSet<>();int[] held=new int[s.groups+1];
        int occupied=s.rack.size();
        for(Tile t:s.rack)held[t.group]++;
        for(Tile[] group:p.visible){
            int g=group[0].group;
            check(group.length==3-held[g],"exactly enough");
            for(Tile t:group){
                check(t.group==g && s.board.contains(t) && unique.add(t),"distinct original tile");
                occupied++;
                if(++held[g]==3){held[g]=0;occupied-=3;}
                check(occupied<=6,"never stranded in seventh slot");
            }
        }
        if(p.first.tile!=null)check(s.board.contains(p.first.tile),"first action visible");
        check(p.certain()<=p.depth && p.depth<=12,"bounded");
    }
    static void depth(){
        Scan s=make("","111222333444555666777888999111222333444");
        DeepPlan p=DeepPlan.solve(s);
        check(p.certain()==12 && p.depth==12,"search depth cap");
        validate(s,p);
        check(s.board.size()==39 && s.rack.isEmpty(),"no mutation");
        s=make("11","2345");s.hints.add(new Underlay.Hint(150,250,1,new int[]{1,2},.97));
        p=DeepPlan.solve(s);
        check(p.projected()==1 && p.certain()==0,"separate future from confirmed");
        check(Execution.prefix(s,p,s,new Tempo())==null,"never blindly remove two blockers");
        check(p.first.tile==s.board.get(1) || p.first.tile==s.board.get(2),"exposed blocker only");
        s=make("112345","16");p=DeepPlan.solve(s);
        check(p.first.clears && Execution.prefix(s,p,s,new Tempo())==null,"full pressure single");
        s=make("123456","234");check(DeepPlan.solve(s).first.tile==null,"no seventh slot");
        s=make("11","123");s.board.get(0).patch[0]+=20;
        check(!Execution.credible(s,s.board.get(0)),"weak tray match rejected");
        s=make("","1112223");p=DeepPlan.solve(s);
        Scan earlier=make("","1112223");earlier.board.remove(p.first.tile==s.board.get(0)?0:s.board.indexOf(p.first.tile));
        check(Execution.needObservation(s,p.first.tile,earlier),"newly visible target checked twice");
        check(Execution.prefix(s,p,earlier,new Tempo())==null,"missing prior target");
        check(Execution.prefix(s,p,null,new Tempo())==null,"no prior");
        Random rng=new Random(63777);
        for(int trial=0;trial<700;trial++){
            StringBuilder tray=new StringBuilder(),board=new StringBuilder();
            int[] counts=new int[10];
            for(int k=rng.nextInt(7);k>0;k--){
                int v=1+rng.nextInt(9);if(counts[v]++<2)tray.append(v);
            }
            for(int k=4+rng.nextInt(19);k>0;k--)board.append(1+rng.nextInt(9));
            Scan sample=make(tray.toString(),board.toString());
            for(int i=0;i<5;i++)sample.hints.add(new Underlay.Hint(120+55*i,200,1+rng.nextInt(9),
                new int[]{rng.nextInt(board.length())},.82+rng.nextDouble()*.15));
            DeepPlan plan=DeepPlan.solve(sample);validate(sample,plan);
            MultiTap batch=Execution.prefix(sample,plan,sample,new Tempo());
            if(batch!=null){
                check(batch.targets[0]==plan.first.tile,"prefix in sync");
                check(batch.count()+sample.rack.size()<=6,"unsettled capacity");
                check(batch.sets>=1 && batch.after.size()==sample.rack.size()+batch.count()-3*batch.sets,"tray simulation");
            }
        }
    }
    static void adaptive(){
        Tempo pace=new Tempo();
        check(pace.interval()==128,"initial interval");
        for(int i=0;i<6;i++)pace.groupResult(true,true,false);
        check(pace.interval()==80,"speed up");
        pace.groupResult(false,false,false);
        check(pace.interval()>=120 && pace.window()==3,"respond to loss");
        for(int i=0;i<20;i++)pace.verified(2000+i*60,false,1);
        check(pace.interval()>=120 && pace.window()==3,"single taps cannot certify a higher frequency");
        pace.groupResult(false,false,true);
        check(pace.window()==0,"pause rapid taps");
        for(int i=0;i<3;i++)pace.verified(3000+i*500,false,1);
        check(pace.window()==3,"restart gradually");
        for(int i=0;i<60;i++)pace.groupResult(true,true,false);
        check(pace.interval()>=140 && pace.window()==6,"learn a floor");
        int old=pace.interval();
        pace.groupResult(true,false,false);
        check(pace.interval()==old && pace.settleSequence()>310,"late image is not a miss");
        pace.tooSoon();check(pace.gap()>=530,"system limits");
        pace.start(10);pace.verified(820,false,6);check(pace.label().contains("0.14"),"average");
    }
    static void actual(String[] paths)throws Exception{
        for(int i=0;i<paths.length;i++){
            int[] pix=Replay.pixels(Replay.read(paths[i]));
            Scan s=Replay.get(pix),prior=Replay.get(pix);
            DeepPlan p=DeepPlan.solve(s);
            validate(s,p);
            MultiTap batch=Execution.prefix(s,p,prior,new Tempo());
            check(Accuracy.preferred[i]==Accuracy.label(p.first.tile,i),"expected opening");
            check(p.certain()==new int[]{2,3,1}[i],"verified set count");
            check(Execution.credible(s,p.first.tile) && !Execution.needObservation(s,p.first.tile,prior),"ready to click");
            System.out.println("Frame "+i+" "+p.label()+" dispatch="+(batch==null?1:batch.count()));
            if(batch!=null){
                int[] later=pix.clone();
                for(Tile t:batch.targets)Replay.fill(later,t.x-34,t.y-34,68,68,0xffc5fd8b);
                check(batch.verify(Replay.get(later),true)==MultiTap.Result.COMPLETE,"fresh image matches batch");
            }
        }
    }
    public static void main(String[] paths)throws Exception{
        depth();adaptive();actual(paths);
        System.out.println("PASS: "+EngineTest.successful+" deep planning / cadence assertions.");
    }
}
