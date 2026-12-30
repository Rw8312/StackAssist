package cn.local.stackassist;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.EngineTest.*;
/** Runs the three timing profiles through synthetic screenshots with theme and level changes. */
class Sequence {
 static Scan show(int index,Vision.Frames f){
     if(index>=1 && index<8)newSkin(index%6);
     else {
       frame(index%6,true,true);
       for(int j=0;j<3;j++)rect(65+180*j,1060,175+180*j,1120,0x1366ce);
     }
     return f.read(image,1200);
 }
 public static void main(String[] args){
   for(LegacyTempo.Mode mode:LegacyTempo.Mode.values())for(boolean slow:new boolean[]{false,true}){
      LegacyTempo t=new LegacyTempo(mode);
      Vision.Frames f=new Vision.Frames();
      AutoPlay v=new AutoPlay();
      Scan a=show(0,f);v.observe(a);v.observe(show(0,f));
      check(v.stable(),"start");
      int confirmed=0,screens=0;
      for(int i=0;i<12;i++){
        v.reset();
        Planner.Move m=Planner.plan(a,false);
        check(m.tile!=null && m.clears==(i%3==2),"move "+i);
        boolean quick=t.single(m.clears);
        if(slow&&i%2==0){
           check(v.verify(a,m,show(i,f),true,quick)==AutoPlay.Result.WAIT,"ignore stale");
           screens++;
        }
        if(i%6==5)check(v.verify(a,m,new Scan().fail("fade"),true,quick)==AutoPlay.Result.WAIT,"transition");
        boolean success=false;
        for(int j=0;j<3;j++){
            Scan b=show(i+1,f);screens++;
            AutoPlay.Result state=v.verify(a,m,b,true,quick);
            if(state==AutoPlay.Result.WAIT)continue;
            check(i%6==5?state==AutoPlay.Result.NEW_LEVEL:state==AutoPlay.Result.ACCEPT,"status "+i+" "+state);
            a=b;confirmed++;success=true;break;
        }
        check(success,"no hang at "+i);
      }
      System.out.println(mode+" delayed="+slow+" confirmed="+confirmed+" poststep frames="+screens);
   }
 }
}
