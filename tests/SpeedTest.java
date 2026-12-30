package cn.local.stackassist;

import java.util.Arrays;
import java.util.Random;
import static cn.local.stackassist.EngineTest.*;
import static cn.local.stackassist.AutoPlay.Result.*;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.LegacyTempo.Mode.*;

/** Tests scheduling as a deterministic clock, independently of phone performance. */
public class SpeedTest {
    static void timeChecks() {
        LegacyTempo fast=new LegacyTempo(FAST),balanced=new LegacyTempo(BALANCED),old=new LegacyTempo(STEADY);
        check(LegacyTempo.Mode.of(0)==FAST && LegacyTempo.Mode.of(2)==STEADY && LegacyTempo.Mode.of(1)==BALANCED,"pref modes");
        check(fast.single(true)&&!balanced.single(true)&&balanced.single(false)&&!old.single(false),"modes");
        check(fast.delay(225,20)==340 && fast.delay(225,325)==225,"respect both minimums");
        check(fast.after(false)<balanced.after(false) && balanced.after(false)<old.after(false),"ordinary order");
        check(fast.after(true)<balanced.after(true) && balanced.after(true)<old.after(true),"clear order");
        check(fast.rescan(true,true)>=650,"slow level transitions");
        check(fast.press(true)==65 && fast.press(false)==36,"retry preserves standard touch");
        for(LegacyTempo t:new LegacyTempo[]{fast,balanced,old}){
            long ordinary=initial(t,false),clear=initial(t,true);
            System.out.println(t.mode.name()+" ideal timer schedule, no device processing: "+ordinary+" / "+clear+" ms");
        }
        check(initial(fast,false)==360 && initial(fast,true)==391,"fast timer bounds");
        check(initial(old,false)==1325 && initial(old,true)==1515,"old timer bounds");
        fast.start(100);fast.start(400);fast.verified(700,false);
        check(fast.label().contains("0.6"),"include time taken by retries");
        fast.start(710);fast.verified(9900,true);
        check(fast.label().contains("0.6"),"ignore level transition");
        fast.tooSoon();check(fast.gap()>=530 && fast.after(false)>225,"system backoff");
        int learned=fast.gap();
        for(int i=0;i<20;i++)fast.verified(10000,false);
        check(fast.after(false)==225 && fast.gap()==learned,"recover but remember system limit");
        for(int i=0;i<40;i++)fast.tooSoon();
        check(fast.gap()<=1400 && fast.after(false)<610,"bounded delay");
    }
    static long initial(LegacyTempo t,boolean clear) {
        int touch=t.press(false);
        long delay=touch+t.delay(t.after(clear),touch);
        if(!t.single(clear))delay+=t.delay(t.rescan(true,false),0);
        return delay;
    }
    static void transitionChecks(){
        AutoPlay loop=new AutoPlay();
        Scan s=valid("11","12"),t=valid("","32");
        Planner.Move move=Planner.plan(s,false);
        check(loop.verify(s,move,t,true,true)==ACCEPT,"expected single clear");
        loop.reset();check(loop.verify(s,move,t,true,false)==WAIT,"steady clear first");
        check(loop.verify(s,move,t,true,false)==ACCEPT,"steady clear second");
        loop.reset();t.gold=true;
        check(loop.verify(s,move,t,true,true)==WAIT && loop.verify(s,move,t,true,true)==ACCEPT,"switch needs two");
        t.gold=false;loop.reset();loop.retried=true;
        check(loop.verify(s,move,t,true,true)==WAIT,"post retry needs two");
        loop.reset();Scan nearFull=valid("112345","16");
        check(loop.verify(nearFull,Planner.plan(nearFull,false),valid("2345","26"),true,true)==WAIT,"near full needs two");
        loop.reset();Scan duplicate=valid("","12");
        check(loop.verify(s,move,duplicate,true,true)==WAIT,"same position identical icon");
        loop.reset();Scan unreachable=valid("","3221");
        check(loop.verify(s,move,unreachable,true,true)==WAIT,"unrelated new target");
        loop.reset();check(loop.verify(s,move,state("","32"),true,true)==WAIT,"controls absent");
        loop.reset();check(loop.verify(s,move,t.fail("fade"),true,true)==WAIT,"ignore fade");
        check(loop.verify(s,move,valid("","32"),true,true)==WAIT,"wait after invalid frame");
        check(loop.verify(s,move,valid("","32"),true,true)==ACCEPT,"resume after stable frame");
        loop.reset();
        for(int i=0;i<3;i++)check(loop.verify(s,move,s,true,true)==WAIT,"never hurry a stalled touch");
        check(loop.verify(s,move,s,true,true)==RETRY,"one retry");
        for(int i=0;i<4;i++)check(loop.verify(s,move,s,true,true)==WAIT,"stall again");
        check(loop.verify(s,move,s,true,true)==STOP,"stall ends");
        loop.reset();Scan end=valid("11","1");Scan next=valid("","333444");
        Planner.Move last=Planner.plan(end,false);
        check(loop.verify(end,last,next,true,true)==WAIT && loop.verify(end,last,next,true,true)==NEW_LEVEL,"level switch");
    }
    static void equivalent(Scan a,Scan b) {
        check(a.good()==b.good() && java.util.Objects.equals(a.error,b.error),"frame validity");
        check(a.gold==b.gold && a.controls==b.controls && a.groups==b.groups,"theme and group count");
        if(!a.good())return;
        check(a.samePosition(b) && b.samePosition(a),"positions");
        check(a.hints.toString().equals(b.hints.toString()),"occluded hints");
        for(int i=0;i<a.board.size();i++){
            Tile x=a.board.get(i),y=b.board.get(i);
            check(x.group==y.group && x.x==y.x && x.y==y.y && x.side==y.side && x.fit==y.fit &&
                 x.uncover==y.uncover && x.reserve==y.reserve && Arrays.equals(x.patch,y.patch),"fresh candidates");
        }
        Planner.Move x=Planner.plan(a,false),y=Planner.plan(b,false);
        check(a.board.indexOf(x.tile)==b.board.indexOf(y.tile) && x.reason.equals(y.reason),"move");
    }
    static void incremental(){
        Vision.Frames frames=new Vision.Frames();Random rnd=new Random(127);
        for(int k=0;k<90;k++){
            int n=(k/3)%6;
            if((k/15)%2==0) {
                frame(n,true,true);
                for(int i=0;i<3;i++)rect(65+180*i,1060,175+180*i,1120,0x1366ce);
            } else newSkin(n);
            if(k%5==1)rect(147,380,214,455,0x686437);
            if(k%5==2)rect(248,192,421,299,0x883311);
            if(k%11==3)rect(0,1030,600,1190,0x6a7f77);
            if(k%13==5)rect(153,911,231,970,0xd3b5a0);
            if(k%17==8)rect(0,0,600,1200,0x555555);
            int[] pixels=image.clone();
            for(int j=0;j<3;j++){
                int location=rnd.nextInt(pixels.length);
                pixels[location]^=0x00040000;
                if(j==2)rectOn(pixels,rnd.nextInt(595),435+k%117);
                Scan reference=Vision.read(pixels,1200),cached=frames.read(pixels,1200);
                equivalent(reference,cached);
            }
        }
        check(!frames.read(new int[4],4).good(),"invalid change in height");
        newSkin(2);
        equivalent(Vision.read(image,1200),frames.read(image,1200));
        int[] tall=Arrays.copyOf(image,600*1280);
        equivalent(Vision.read(tall,1280),frames.read(tall,1280));
    }
    static void rectOn(int[] a,int x,int y){
        for(int i=0;i<5;i++)Arrays.fill(a,(y+i)*600+x,(y+i)*600+x+5,0x6e6111);
    }
    public static void main(String[] args){
        timeChecks();transitionChecks();incremental();
        System.out.println("PASS: "+successful+" speed and cache checks.");
    }
}
