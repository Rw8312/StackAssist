package cn.local.stackassist;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.Replay.*;
import static cn.local.stackassist.Accuracy.cast;
import java.util.*;

/** Sweep all eight combinations using counterfactual tool states on three
 * layouts. Inputs are supplied by the tester. No artwork is distributed. */
public class ToolStates {
    static int[] change(int[] base,int rail,int mask,double dim) {
        int[] out=base.clone();
        for(int i=0;i<3;i++)if((mask&1<<i)!=0) {
            for(int y=rail+143;y<Math.min(out.length/W,rail+251);y++)for(int x=55+184*i;x<=177+184*i;x++){
                int ix=y*W+x,c=base[ix];
                out[ix]=0xff000000|((int)((c>>16&255)*dim+.5)<<16)|((int)((c>>8&255)*dim+.5)<<8)|(int)((c&255)*dim+.5);
            }
        }
        return out;
    }
    public static void main(String[] args)throws Exception {
        if(args.length==0 || args.length%3!=0)throw new IllegalArgumentException("Supply sets of three PNG screens");
        int[] passes=new int[8],totals=new int[8];
        Map<String,Integer> failures=new TreeMap<>();
        for(int i=0;i<args.length;i++){
            int[] pixels=pixels(read(args[i]));Scan initial=get(pixels);
            if(!initial.good() || !initial.controls || initial.spentMask!=0)throw new AssertionError("unexpected original");
            for(double dim:new double[]{.40,.50,.60,.66})for(double gain:new double[]{1,.91,1.07}){
                Frames live=new Frames();
                for(int mask=0;mask<8;mask++){
                    int[] test=cast(change(pixels,initial.rail,mask,dim),gain,gain,gain);
                    Scan s=live.read(test,test.length/W);
                    String outcome=!s.controls?"no controls":s.spentMask!=mask?"wrong state":Accuracy.check(s,i%3);
                    totals[mask]++;
                    if("pass".equals(outcome))passes[mask]++;
                    else {
                        failures.merge(outcome,1,Integer::sum);
                        if(totals[mask]-passes[mask]<=2)
                            System.out.println("sample "+i+" dim="+dim+" gain="+gain+" mask="+mask+" "+outcome);
                    }
                }
            }
        }
        for(int i=0;i<8;i++)System.out.println("mask="+i+" "+passes[i]+"/"+totals[i]);
        System.out.println("Total "+Arrays.stream(passes).sum()+"/"+Arrays.stream(totals).sum()+" failures="+failures);
        if(!failures.isEmpty())throw new AssertionError("failed state combinations");
    }
}
