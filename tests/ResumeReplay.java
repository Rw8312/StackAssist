package cn.local.stackassist;
import java.awt.image.BufferedImage;
import static cn.local.stackassist.EngineTest.check;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.Replay.*;

/** The provided mid-game screenshot has a dim remove button, three parked
 * cards (bottle and two brushes), two carrots in the tray and one bright carrot. */
public class ResumeReplay {
    static int assertions;
    static void expect(boolean ok,String why){check(ok,why);assertions++;}
    static boolean usable(Scan s) {
        if(!s.good() || !s.controls || s.rack.size()!=4 || s.board.size()!=11 || s.spentMask!=1)return false;
        Planner.Move m=DeepPlan.solve(s).first;
        return m.clears && m.tile==nearest(s,444,792) && Execution.credible(s,m.tile) &&
            m.after.size()==2 && s.parked(nearest(s,222,1029)) && s.parked(nearest(s,300,1029))
            && s.parked(nearest(s,376,1029));
    }
    static void darken(int[] data,int rail,int mask) {
        for(int k=0;k<3;k++)if((mask & 1<<k)!=0){
            int x=116+k*184;
            for(int y=rail+142;y<Math.min(data.length/W,rail+250);y++)for(int u=x-60;u<=x+60;u++){
                int c=data[y*W+u];data[y*W+u]=0xff000000|((c&0xfefefe)>>>1);
            }
        }
    }
    static void masks(int[] raw) {
        Scan initial=get(raw);
        for(int mask=0;mask<8;mask++){
            int[] data=raw.clone();darken(data,initial.rail,mask);
            Scan s=get(data);
            expect(s.controls && s.spentMask==mask && s.good() && initial.samePosition(s),"dim mask "+mask+" gold "+s.gold);
        }
    }
    static void next(int[] input) {
        Scan a=get(input);int[] b=input.clone();
        int cy=a.rail+47;
        // Hypothetical next frame: the two carrots leave the tray with the chosen tile.
        fill(b,399,724,90,120,0xc5fd8b);
        sample(b,input,300,cy,146,cy,77,86);
        for(int u:new int[]{223,300})sample(b,input,455,cy,u,cy,77,86);
        Scan changed=get(b);
        Planner.Move choice=DeepPlan.solve(a).first;
        expect(changed.good() && changed.controls && changed.rack.size()==2 && choice.accepts(a,changed),
                "two tray slots freed "+changed.error);
        AutoPlay play=new AutoPlay();
        expect(play.verify(a,choice,changed,true,false)==AutoPlay.Result.WAIT,"first move after cover needs stability");
        expect(play.verify(a,choice,get(b),true,false)==AutoPlay.Result.ACCEPT,"stable post-tap");
        // Simulate retrieving the bottle and a re-centering of both parked brushes.
        int[] c=b.clone();
        Tile bottle=nearest(changed,222,1029);
        Planner.Move retrieving=new Planner.Move(changed,bottle,"test");
        fill(c,180,988,242,91,0xc5fd8b);
        sample(c,b,299,1030,261,1030,76,84);
        sample(c,b,376,1030,338,1030,76,84);
        sample(c,b,222,1029,223,cy,77,86);
        Scan after=get(c);
        expect(after.controls && after.good() && after.rack.size()==3 && retrieving.accepts(changed,after),"recentered brushes "+after.error);
        // Moving or replacing an unrelated tile must still invalidate the transition.
        after.board.remove(0);
        expect(!retrieving.accepts(changed,after),"changed board rejected");
    }
    public static void main(String[] args)throws Exception{
        BufferedImage raw=read(args[0]);
        int[] data=pixels(raw);Scan first=get(data);
        Frames stream=new Frames();AutoPlay loop=new AutoPlay();
        Scan prior=null;
        for(int i=0;i<3;i++){
            Scan s=stream.read(data,data.length/W);
            expect(usable(s),"supplied screen "+i);
            loop.observe(s);
            expect(loop.stable()==(i>=1),"stability");
            DeepPlan plan=DeepPlan.solve(s);
            expect(Execution.needObservation(s,plan.first.tile,prior)==(i==0),"observation");
            expect(Execution.prefix(s,plan,prior,new Tempo())==null,"single dispatch at four held");
            prior=s;
        }
        int total=0,passed=0;
        for(int width:new int[]{360,410,540,600,685,720,850,1080,1200,1440}){
            int[] sample=pixels(scale(raw,width));
            for(double[] v:Accuracy.variants){
                Scan s=get(Accuracy.cast(sample,v[0],v[1],v[2]));
                if(usable(s))passed++;
                else System.out.println("Unclear width "+width+" "+java.util.Arrays.toString(v)+" "+s.error+
                    " controls="+s.controls+" board="+s.board.size()+" rack="+s.rack.size());
                total++;
            }
        }
        System.out.println("Usable + credible carrot "+passed+"/"+total);
        expect(total==passed,"scaled screenshot");
        for(int k=0;k<3;k++)for(int color:new int[]{0x27517c,0x777777,0x000000,0xc5fd8b}){
            int[] blocked=data.clone();
            fill(blocked,116+184*k-59,first.rail+145,119,96,color);
            Scan s=stream.read(blocked,data.length/W);
            expect(!s.controls,"missing tool "+k);
            expect(usable(stream.read(data,data.length/W)),"reopen after missing button");
        }
        expect(!get(Accuracy.cast(data,.5,.5,.5)).good(),"whole screen dim");
        next(data);
        for(int i=1;i<args.length;i++)masks(pixels(read(args[i])));
        System.out.println("PASS: "+assertions+" mid-game checks; verified dark button, 11 bright, 4 held, carrot first.");
    }
}
