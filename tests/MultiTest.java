package cn.local.stackassist;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.EngineTest.*;
import static cn.local.stackassist.MultiTap.Result.*;
import java.util.*;

public class MultiTest {
    static MultiTap plan(Scan current, Scan earlier){
        return MultiTap.propose(current,Planner.plan(current,false),earlier);
    }
    static Scan start(int fingers){
        Scan s=valid(fingers==3?"23":"213", fingers==3?"11145":"1145");
        s.board.clear();
        for(int i=0;i<5;i++){
            Tile a=new Tile(100+i*92,370,72,.96,new int[]{i<fingers?45:180});
            a.group=i<fingers?1:4;
            s.board.add(a);
        }
        // Never let the unrelated group become a second triple.
        s.board.remove(4);
        return s;
    }
    static Scan after(MultiTap tap,int mask){
        Scan result=valid("","");
        result.board.addAll(tap.start.board);
        result.rack.addAll(tap.start.rack);
        for(int i=0;i<tap.count();i++)if((mask&(1<<i))!=0){
            result.board.remove(tap.targets[i]);
            result.rack.add(tap.targets[i]);
        }
        if(Integer.bitCount(mask)==tap.count())result.rack.removeIf(t->t.group==1);
        Collections.reverse(result.rack);
        return result;
    }
    static void subsets(){
        int n=0;
        for(int fingers=2;fingers<=3;fingers++){
            for(int mask=0;mask<1<<fingers;mask++){
                MultiTap tap=plan(start(fingers),start(fingers));
                check(tap!=null && tap.count()==fingers,"pick whole group");
                Scan observed=after(tap,mask);
                int k=Integer.bitCount(mask);
                for(int i=0;i<2;i++)check(tap.verify(tap.start)==WAIT,"stale frames");
                check(tap.verify(new Scan().fail("moving"))==WAIT,"transition");
                check(tap.verify(observed)==WAIT,"second image required");
                MultiTap.Result r=tap.verify(observed);
                if(k!=fingers){
                    check(r==WAIT,"wait on incomplete result");
                    r=tap.verify(observed);
                    if(k==0){check(r==WAIT,"stale longer"); r=tap.verify(observed);}
                }
                check(r==(k==0?UNCHANGED:k==fingers?COMPLETE:PARTIAL),"mask "+mask+" result "+r);
                check(tap.confirmed()==k,"observed credit only");
                if(k<fingers){
                    Planner.Move next=Planner.plan(observed,false);
                    check(next.tile!=null && observed.board.contains(next.tile) && next.tile.group==1,"fresh continuation");
                }
                n++;
            }
        }
        System.out.println("All "+n+" subsets of two/three touches classified.");
    }
    static void guards(){
        Scan s=start(3),prior=start(3);
        check(plan(s,null)==null,"first frame");
        prior.gold=true;check(plan(s,prior)==null,"skin change");
        prior=start(3);prior.controls=false;check(plan(s,prior)==null,"missing control");
        prior=start(3);prior.board.remove(0);check(plan(s,prior)==null,"new tile");
        s=start(3);s.board.set(1,new Tile(151,370,72,.89,new int[]{45}));s.board.get(1).group=1;
        check(plan(s,s)==null,"points too close");
        s=start(3);s.board.get(0).patch[0]=62;check(plan(s,s)==null,"weak same-group match");
        s=start(3);s.board.get(3).patch[0]=70;check(plan(s,s)==null,"confusing other icon");
        s=start(3);s.rack.add(mock(8,2));s.rack.add(mock(7,3));check(plan(s,s)==null,"tight slots");
        s=start(3);s.board.remove(1);check(plan(s,s)==null,"unknown third tile");
        s=start(2);s.rack.add(mock(1,5));check(plan(s,s)==null,"only one needed");
        s=start(3);s.board.set(1,new Tile(192,370,72,.69,new int[]{45}));s.board.get(1).group=1;
        check(plan(s,s)==null,"low quality");
        for(int mode=0;mode<5;mode++){
            MultiTap tap=plan(start(3),start(3));
            Scan t=after(tap,7);
            if(mode==0)t.board.clear();
            if(mode==1)t.rack.add(mock(6,0));
            if(mode==2)t.board.add(new Tile(350,620,72,.93,new int[]{50}));
            if(mode==3)t.controls=false;
            if(mode==4)t.board.add(tap.targets[0]);
            MultiTap.Result r=WAIT;
            for(int j=0;j<15 && r==WAIT;j++)r=tap.verify(t);
            check(r==STOP && tap.confirmed()==0,"unsafe "+mode);
        }
        MultiTap tap=plan(start(3),start(3));
        Scan t=after(tap,7);
        t.board.add(new Tile(120,394,72,.94,new int[]{145}));
        check(tap.verify(t)==WAIT && tap.verify(t)==COMPLETE,"new tile under a removed one");
        tap=plan(start(2),start(2));t=after(tap,1);
        check(tap.verify(t)==WAIT && tap.verify(t)==WAIT,"partial animation");
        t=after(tap,3);check(tap.verify(t)==WAIT && tap.verify(t)==COMPLETE,"animation completes");
        LegacyTempo speed=new LegacyTempo(LegacyTempo.Mode.FAST);
        speed.start(0);speed.verified(900,false,3);
        check(speed.label().contains("0.3"),"accurate seconds per tile");
        speed.start(1000);speed.verified(1500,false,0);
        check(speed.label().contains("0.3"),"do not count ignored gesture");
        Scan whole=valid("","123456781234");
        Scan missing=valid("1","123456781234");
        missing.board.remove(1);
        check(!new Planner.Move(whole,whole.board.get(0),"test").accepts(whole,missing),"unchosen card cannot disappear");
    }
    static Scan screen(int count,boolean gold){
        if(gold)return newSkin(count);
        frame(count,true,true);
        for(int j=0;j<3;j++)rect(65+180*j,1060,175+180*j,1120,0x1366ce);
        return Vision.read(image,1200);
    }
    static void images(){
        for(boolean gold:new boolean[]{false,true}){
            for(int initial=0;initial<2;initial++){
                Scan s=screen(initial,gold);
                MultiTap tap=plan(s,screen(initial,gold));
                check(tap!=null && tap.count()==3-initial,"simulated screen "+gold+" "+initial);
                Scan next=screen(3,!gold);
                check(tap.verify(next)==WAIT && tap.verify(next)==COMPLETE,"cross-skin full removal");
                MultiTap last=plan(next,screen(3,!gold));
                check(last!=null && last.lastSet,"last group");
                check(last.verify(new Scan().fail("level"))==WAIT,"avoid dialog");
                Scan first=screen(0,gold);
                check(last.verify(first)==WAIT && last.verify(first)==NEW_LEVEL,"next level");
            }
        }
        System.out.println("Simulated two skins, two and three fingers, final set and new level passed.");
    }
    static void screenshots(String[] args)throws Exception{
        for(int i=0;i<3;i++){
            for(int w:Accuracy.widths){
                int[] pixels=Replay.pixels(Replay.scale(Replay.read(args[i]),w));
                Scan s=Replay.get(pixels);
                MultiTap tap=plan(s,Replay.get(pixels));
                if(i==2){check(tap==null && Planner.plan(s,false).clears,"purple wool single");continue;}
                check(tap!=null && tap.count()==3,"real screenshot group");
                for(Tile t:tap.targets)check(Accuracy.label(t,i)==Accuracy.preferred[i],"same group");
                // Put one of the three visibly chosen tiles in the first slot.
                Tile taken=tap.targets[0];
                int[] moved=pixels.clone();
                Replay.fill(moved,taken.x-35,taken.y-35,70,70,0xc5fd8b);
                int cy=s.rail+47;
                for(int y=-38;y<=38;y++)for(int x=-38;x<=38;x++){
                    int px=taken.x+Math.round(x*taken.side/77f),py=taken.y+Math.round(y*taken.side/77f);
                    moved[(cy+y)*W+68+x]=pixels[py*W+px];
                }
                Scan part=Replay.get(moved);
                check(tap.verify(part)==WAIT && tap.verify(part)==WAIT && tap.verify(part)==PARTIAL,"actual single accepted "+i+" "+w);
                MultiTap pair=plan(part,Replay.get(moved));
                check(pair!=null && pair.count()==2,"real pair "+i+" "+w);
            }
        }
        System.out.println("User frames: triple grass, triple carrots, one wool. Partial transition and double touch OK.");
    }
    public static void main(String[] paths)throws Exception{
        subsets();guards();images();
        if(paths.length>0)screenshots(paths);
        System.out.println("PASS: "+successful+" multi-touch checks.");
    }
}
