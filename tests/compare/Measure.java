package cn.local.stackassist;
import java.util.*;
import static cn.local.stackassist.Vision.*;

/** Timed part excludes decoding, resizing, UI, printing and reference comparisons. */
public class Measure {
    static final boolean V3=true;
    static String digest(Scan s,Planner.Move m) {
        StringBuilder b=new StringBuilder().append(s.gold).append(s.controls).append(s.rail).append(s.error);
        for(List<Tile> list:Arrays.asList(s.rack,s.board)){
            b.append('|');
            for(Tile t:list)b.append(t.x).append(',').append(t.y).append(',').append(t.side)
                .append(',').append(t.group).append(',').append(Arrays.hashCode(t.patch)).append(';');
        }
        return b.append(s.hints).append(m.tile==null?-1:s.board.indexOf(m.tile)).append(m.reason).toString();
    }
    static int[] next(int[] src,Scan s,Tile t) {
        int[] a=src.clone();
        Replay.fill(a,t.x-36,t.y-36,72,80,s.gold?0xf2a5dc:0xc5fd8b);
        int y=s.rail+47;
        if(s.gold) {
            Replay.sample(a,src,300,y,145,y,77,84);
            for(int x:new int[]{223,300})Replay.sample(a,src,455,y,x,y,78,84);
        } else {
            for(int j=-38;j<=38;j++)for(int i=-38;i<=38;i++)
                a[(y+j)*W+68+i]=src[(t.y+Math.round(j*t.side/77f))*W+t.x+Math.round(i*t.side/77f)];
        }
        return a;
    }
    public static void main(String[] paths)throws Exception {
        for(String path:paths){
            int[] src=Replay.pixels(Replay.read(path));
            Scan a=Replay.get(src);Planner.Move one=Planner.plan(a,false);
            int[] altered=next(src,a,one.tile);
            Scan b=Replay.get(altered);Planner.Move two=Planner.plan(b,false);
            if(!one.accepts(a,b))throw new AssertionError("Edited input not a confirmed step "+path+" "+b.error);
            String[] expected={digest(a,one),digest(b,two)};
            System.out.println("RESULT "+Arrays.toString(expected));
            for(int mode=0;mode<(V3?2:1);mode++) {
                Vision.Frames frames=new Vision.Frames();
                long[] times=new long[54];
                for(int j=-18;j<times.length;j++){
                    int which=j&1;int[] frame=which==0?src:altered;
                    long start=System.nanoTime();
                    Scan s=mode==0?Replay.get(frame):frames.read(frame,frame.length/W);
                    Planner.Move m=Planner.plan(s,false);
                    long elapsed=System.nanoTime()-start;
                    if(!digest(s,m).equals(expected[which]))throw new AssertionError("different decision "+j);
                    if(j>=0)times[j]=elapsed;
                }
                Arrays.sort(times);
                System.out.printf(Locale.ROOT,"%s %s median=%.2fms p90=%.2fms%n",path,
                    mode==0?"full":"changed", (times[26]+times[27])/2e6,times[48]/1e6);
            }
        }
    }
}
