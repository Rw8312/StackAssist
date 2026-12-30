package cn.local.stackassist;

import java.util.*;
import static cn.local.stackassist.EngineTest.*;
import static cn.local.stackassist.Vision.*;

/** Original synthetic test fixtures; no real game artwork or device data. */
public class IndependentQA {
  static final int[][] SPECS={{10,10},{12,9},{14,12}};
  static final int N=300, SEED=982103;
  static final double[] DIM={.40,.50,.60,.66};
  static final double[] GAIN={.91,1,1.07};
  static int[] brightness(int[] p,double f){int[] q=p.clone();for(int i=0;i<p.length;i++){int c=p[i];q[i]=0xff000000|Math.min(255,(int)(((c>>>16)&255)*f+.5))<<16|Math.min(255,(int)(((c>>>8)&255)*f+.5))<<8|Math.min(255,(int)((c&255)*f+.5));}return q;}
  static int[] toolbar(int step,boolean gold,int mask,double dim,double gain){
    Scan base=gold?newSkin(step):frame(step,true,true);
    int rail=base.rail;
    if(rail<=0)throw new AssertionError("fixture rail");
    // Erase lower area and render generic icon panels with solid color fields,
    // simple yellow squares and white bars to represent glyph and label.
    rect(10,rail+125,590,1200,gold?0xd5a2ed:0xc5fd8b);
    for(int k=0;k<3;k++){
      int x=116+k*184;
      rect(x-57,rail+145,x+58,rail+240,0x119af2);
      rect(x-13,rail+167,x+14,rail+193,0xffcd39);
      rect(x-25,rail+205,x+26,rail+218,0xffffff);
      if((mask & 1<<k)!=0)for(int y=rail+145;y<rail+240;y++)for(int u=x-57;u<x+58;u++){
        int ix=y*600+u,c=image[ix];image[ix]=((int)(((c>>16)&255)*dim+.5)<<16)|((int)(((c>>8)&255)*dim+.5)<<8)|(int)((c&255)*dim+.5);
      }
    }
    return brightness(image,gain);
  }
  static void fixture(){
    int[] total=new int[8],pass=new int[8]; int transition=0,transitionPass=0,blocked=0,blockedPass=0;
    for(boolean gold:new boolean[]{false,true})for(int step=0;step<5;step++)for(double dim:DIM)for(double gain:GAIN){
      Frames stream=new Frames();
      for(int mask=0;mask<8;mask++){
        int[] pixels=toolbar(step,gold,mask,dim,gain);
        Scan s=stream.read(pixels,1200);total[mask]++;
        boolean ok=s.good()&&s.controls&&s.spentMask==mask&&s.board.size()==6-step&&s.rack.size()==step%3;
        if(ok)pass[mask]++;
        else if(total[mask]-pass[mask]<=2)System.out.printf("fixture fail gold=%b step=%d mask=%d dim=%.2f gain=%.2f valid=%b control=%b actual=%d board=%d tray=%d err=%s%n",gold,step,mask,dim,gain,s.good(),s.controls,s.spentMask,s.board.size(),s.rack.size(),s.error);
      }
    }
    for(int mask=0;mask<8;mask++)System.out.printf("toolbar mask %d: %d/%d%n",mask,pass[mask],total[mask]);
    for(boolean gold:new boolean[]{false,true})for(int step=0;step<5;step++)for(int mask=0;mask<8;mask++){
      Scan before=Vision.read(toolbar(step,gold,mask,.5,1),1200);
      Scan next=Vision.read(toolbar(step+1,!gold,mask,.5,1),1200);
      if(!before.good()||!next.good())continue;
      Planner.Move move=Planner.plan(before,false); AutoPlay play=new AutoPlay();transition++;
      if(play.verify(before,move,next,true,false)==AutoPlay.Result.WAIT&&play.verify(before,move,next,true,false)==AutoPlay.Result.ACCEPT)transitionPass++;
      for(int missing=0;missing<3;missing++){
        int[] bad=toolbar(step,gold,mask,.5,1);int x=116+184*missing;int rail=before.rail;
        for(int y=rail+150;y<rail+230;y++)Arrays.fill(bad,y*600+x-50,y*600+x+51,0xff808080);
        Scan unreadable=Vision.read(bad,1200);blocked++;
        if(!unreadable.controls&&(!Execution.credible(unreadable,unreadable.board.isEmpty()?null:unreadable.board.get(0))))blockedPass++;
      }
    }
    System.out.printf("theme-switch verified %d/%d, obscured tool rejected %d/%d%n",transitionPass,transition,blockedPass,blocked);
  }
  static Tile tileAt(int group,int x,int y){Tile t=new Tile(x,y,72,.95,new int[]{group*60});t.group=group;return t;}
  static Scan logical(){Scan s=new Scan();s.controls=true;s.h=1200;s.rail=900;s.groups=9;return s;}
  static void edgeCases(){
    Scan before=logical(),after=logical();
    before.board.add(tileAt(1,100,400));before.board.add(tileAt(1,104,400));
    after.board.add(tileAt(1,102,400));after.board.add(tileAt(2,300,700));
    System.out.println("one-to-one duplicate rejection="+(!before.samePosition(after)&&!after.samePosition(before)));
    Scan moved=logical();Tile selected=tileAt(3,380,500);before.board.add(selected);
    moved.board.add(tileAt(1,102,400));moved.board.add(tileAt(2,600-90,700));moved.rack.add(tileAt(3,70,947));
    System.out.println("single-move duplicate rejection="+(!new Planner.Move(before,selected,"edge").accepts(before,moved)));
    Scan q=logical(),r=logical();q.board.add(tileAt(1,100,400));q.board.add(tileAt(2,300,600));r.board.add(tileAt(1,100,400));r.board.add(tileAt(2,300,600));r.spentMask=2;
    AutoPlay play=new AutoPlay(); boolean retry=false;
    for(int i=0;i<6;i++)if(play.verify(q,new Planner.Move(q,q.board.get(0),"test"),r,true,true)==AutoPlay.Result.RETRY)retry=true;
    System.out.println("core rejects retry after tool mask changed="+!retry+" (service must intercept first regardless)");
    Scan raw=Vision.read(toolbar(0,false,0,.5,1),1200);
    boolean strict=true;
    for(int sent=0;sent<=6;sent++){
      Scan board=logical();for(int i=0;i<7;i++) board.board.add(tileAt(i<3?1:i<6?2:3,90+82*(i%5),300+110*(i/5)));
      DeepPlan p=DeepPlan.solve(board); MultiTap batch=Execution.prefix(board,p,board,new Tempo());
      if(batch==null || batch.count()!=6){strict=false;break;}
      batch.interrupted(sent);
      Scan receipt=logical();receipt.board.addAll(board.board);int[] count=new int[10];
      for(int i=0;i<sent;i++){Tile t=batch.targets[i];receipt.board.remove(t);count[t.group]=(count[t.group]+1)%3;}
      for(int id=1;id<count.length;id++)for(int i=0;i<count[id];i++)receipt.rack.add(tileAt(id,70+i*77,947));
      for(int i=0;i<6;i++) {MultiTap.Result status=batch.verify(receipt,true);if(status!=MultiTap.Result.WAIT)break;}
      if(batch.confirmed()!=sent)strict=false;
    }
    System.out.println("interrupted prefix credit exact for each issued 0..6="+strict);
  }
  static double percentile(long[] values,int percentile){Arrays.sort(values);return values[(values.length-1)*percentile/100]/1e6;}
  static int[] dense(int shift, boolean gold) {
    int[] start=toolbar(0,gold,0,.5,1);image=start;
    rect(0,110,600,850,gold?0xd5a2ed:0xc5fd8b);
    int[] colors={0x1854e0,0xf53844,0x164621,0x793abc,0x76d200,0x151520};
    for(int p=0;p<54;p++)if(p!=shift){int x=69+(p%6)*92,y=170+(p/6)*80;int c=colors[p%colors.length];
      if(gold)gold(x,y,36,c);else tile(x,y,36,c);}
    return image;
  }
  static void visualPerf(){
    int[][] sample=new int[10][];for(int i=0;i<sample.length;i++)sample[i]=toolbar(i%5,i>=5,i%8,.5,1);
    for(boolean denseBoard:new boolean[]{false,true}){
    if(denseBoard)for(int i=0;i<sample.length;i++)sample[i]=dense(i%5,i>=5);
    for(boolean stable:new boolean[]{true,false}){
      long[] times=new long[120];Frames reader=new Frames();
      for(int i=-30;i<times.length;i++){int[] pixels=sample[stable?0:Math.floorMod(i,sample.length)];long t=System.nanoTime();Scan s=reader.read(pixels,1200);long elapsed=System.nanoTime()-t;if(!s.good()||!s.controls)throw new AssertionError("perf invalid");if(i>=0)times[i]=elapsed;}
      long sum=0;for(long t:times)sum+=t;
      System.out.printf("vision %s %s N=%d avg_ms=%.3f p50_ms=%.3f p95_ms=%.3f%n",denseBoard?"dense":"simple",stable?"repeated":"changing",times.length,sum/1e6/times.length,percentile(times,50),percentile(times,95));
    }}
  }
  static class RoundSim {
    final ArrayList<Tile> tiles=new ArrayList<>();final int[] held=new int[10]; final Tempo tempo=new Tempo();final int gate;long clock,lastCapture,lastTouch=-10000;int dispatches,accepted,frames,loops,maxRack,rejected;boolean finish=true;
    RoundSim(int seed,int gate){this.gate=gate;ArrayList<Integer> groups=new ArrayList<>();for(int g=1;g<=9;g++)for(int i=0;i<6;i++)groups.add(g);Collections.shuffle(groups,new Random(seed));for(int i=0;i<groups.size();i++)tiles.add(tileAt(groups.get(i),92+82*(i%6),145+82*(i/6)));}
    Scan scan(){Scan s=logical();s.board.addAll(tiles);for(int k=1;k<held.length;k++)for(int i=0;i<held[k];i++)s.rack.add(tileAt(k,70+s.rack.size()*77,947));return s;}
    Scan snapshot(long requested){clock+=tempo.delay(requested,clock-lastCapture);lastCapture=clock;frames++;return scan();}
    boolean send(Tile tile,int press){dispatches++;boolean accepted=clock-lastTouch>=gate; if(accepted){lastTouch=clock;if(!tiles.remove(tile))throw new AssertionError("stale target");held[tile.group]=(held[tile.group]+1)%3;this.accepted++;int rack=Arrays.stream(held).sum();maxRack=Math.max(maxRack,rack);if(rack>6)throw new AssertionError("overflow");}else rejected++;clock+=press;return accepted;}
    void clear(){Scan s=snapshot(0);s=snapshot(0);
      while(!tiles.isEmpty()&&++loops<200){
        DeepPlan plan=DeepPlan.solve(s);if(plan.first.tile==null){finish=false;break;}
        MultiTap batch=Execution.prefix(s,plan,s,tempo);tempo.start(clock);
        if(batch!=null){
          for(int j=0;j<batch.count();j++){if(j>0)clock+=tempo.quiet(j==batch.split);send(batch.targets[j],tempo.press(false));}
          Scan receipt=snapshot(tempo.settleSequence());
          if(tiles.isEmpty())break; // independent end-of-round marker, no assumed next-board time.
          MultiTap.Result status=batch.verify(receipt,true);for(int k=0;k<12&&status==MultiTap.Result.WAIT;k++){receipt=snapshot(tempo.rescan(receipt.good(),false));status=batch.verify(receipt,true);}
          if(status==MultiTap.Result.WAIT||status==MultiTap.Result.STOP){finish=false;break;}
          tempo.verified(clock,false,batch.confirmed());tempo.groupResult(status==MultiTap.Result.COMPLETE,batch.clean(),batch.confirmed()==0);s=receipt;
        } else {
          boolean hit=send(plan.first.tile,tempo.press(false)); Scan receipt=snapshot(tempo.after(plan.first.clears));
          if(tiles.isEmpty())break;
          AutoPlay play=new AutoPlay();AutoPlay.Result result=play.verify(s,plan.first,receipt,true,true);
          for(int k=0;k<12&&result==AutoPlay.Result.WAIT;k++){receipt=snapshot(tempo.rescan(hit,false));result=play.verify(s,plan.first,receipt,true,true);}
          if(result==AutoPlay.Result.RETRY){tempo.missed(true);send(plan.first.tile,tempo.press(true));receipt=snapshot(tempo.after(plan.first.clears));if(tiles.isEmpty())break;result=play.verify(s,plan.first,receipt,true,true);for(int k=0;k<12&&result==AutoPlay.Result.WAIT;k++){receipt=snapshot(tempo.rescan(true,false));result=play.verify(s,plan.first,receipt,true,true);}}
          if(result!=AutoPlay.Result.ACCEPT){finish=false;break;}
          tempo.verified(clock,false,1);s=receipt;
        }
      }
      if(!tiles.isEmpty() || Arrays.stream(held).sum()!=0 || accepted!=54)finish=false;
    }
  }
  static void rounds(){
    System.out.println("gate_ms,seed,clear,simulated_ms,dispatches,successful_tiles,screenshot_checks,missed,peak_tray");
    for(int gate:new int[]{0,100,125,150})for(int seed=213;seed<225;seed++){RoundSim sim=new RoundSim(seed,gate);sim.clear();System.out.printf("%d,%d,%d,%d,%d,%d,%d,%d,%d%n",gate,seed,sim.finish?1:0,sim.clock,sim.dispatches,sim.accepted,sim.frames,sim.rejected,sim.maxRack);}
  }
  static final class Outcome{boolean clear;int moves;long nanos;int batches;int prefixTiles;int peak;}
  static Outcome round(int types,int stacks,int seed,int reveal,int mistakes){
    StrategyTrial trial=new StrategyTrial(types,stacks,seed);Outcome out=new Outcome();
    int height=trial.height;int[] depth=new int[stacks],held=new int[types+1];int occupied=0;
    for(int step=0;step<trial.draw.length;step++){
      Scan s=new Scan();s.groups=types;s.controls=true;s.rail=900;s.h=1200;
      boolean[] known=new boolean[types+1];
      for(int k=1;k<=types;k++)for(int z=0;z<held[k];z++){s.rack.add(mock(k,z));known[k]=true;}
      int[] stackIndex=new int[stacks];
      for(int j=0;j<stacks;j++)if(depth[j]<height){int v=j*height+depth[j];int i=s.board.size();stackIndex[i]=j;
        Tile t=new Tile(90+(j%6)*82,300+(j/6)*110,72,.95,new int[]{trial.draw[v]*45});t.group=trial.draw[v];t.reserve=j<2;t.uncover=depth[j]+1<height?2:0;
        s.board.add(t);known[t.group]=true;}
      for(int i=0;i<s.board.size();i++){int j=stackIndex[i],v=j*height+depth[j]; if(j<2||depth[j]+1==height||trial.chance[v]>=reveal)continue;
        int guess=trial.error[v]<mistakes?trial.decoy[v]:trial.draw[v+1]; if(known[guess])s.hints.add(new Underlay.Hint(100+50*j,410,guess,new int[]{i},.86));}
      long start=System.nanoTime();DeepPlan plan=DeepPlan.solve(s);out.nanos+=System.nanoTime()-start;
      Tile next=plan.first.tile;if(next==null)return out;
      int pick=s.board.indexOf(next);if(pick<0)throw new AssertionError("outside visible board");
      MultiTap prefix=Execution.prefix(s,plan,s,new Tempo());
      if(prefix!=null){out.batches++;out.prefixTiles+=prefix.count();}
      int j=stackIndex[pick],v=trial.draw[j*height+depth[j]++];occupied++; if(++held[v]==3){held[v]=0;occupied-=3;} if(occupied>6)throw new AssertionError("rack overflow");
      out.moves++;out.peak=Math.max(out.peak,occupied);
    }
    if(occupied!=0)throw new AssertionError("nonempty tray on clear");out.clear=true;return out;
  }
  static void bench(int count){
    for(int[] spec:SPECS)for(int i=0;i<50;i++)round(spec[0],spec[1],SEED-80+i,65,10);
    System.out.println("types,stacks,seed,reveal,mistakes,clear,moves,nanos,batches,prefix_tiles,peak");
    for(int[] spec:SPECS)for(int noise:new int[]{0,10,25})for(int i=0;i<count;i++){
      int seed=SEED+i;Outcome o=round(spec[0],spec[1],seed,65,noise);
      System.out.printf("%d,%d,%d,65,%d,%d,%d,%d,%d,%d,%d%n",spec[0],spec[1],seed,noise,o.clear?1:0,o.moves,o.nanos,o.batches,o.prefixTiles,o.peak);
    }
  }
  public static void main(String[] args){if(args.length>0&&args[0].equals("bench"))bench(args.length>1?Integer.parseInt(args[1]):N);else if(args.length>0&&args[0].equals("perf"))visualPerf();else if(args.length>0&&args[0].equals("round"))rounds();else if(args.length>0&&args[0].equals("edge"))edgeCases();else fixture();}
}
