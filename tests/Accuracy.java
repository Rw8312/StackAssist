package cn.local.stackassist;
import static cn.local.stackassist.Vision.*;
import static cn.local.stackassist.Replay.*;
import java.awt.image.BufferedImage;
import java.util.*;

/** Locations in the normalized image. Labels denote true icon identity, not classifier outputs.
 *  Calibrated from the three supplied screenshots. No input pixels are saved to disk. */
public final class Accuracy {
    static final int[][][] key={
        {{191,440,1},{299,440,1},{407,440,1},{191,584,1},{299,584,1},{407,584,2},
         {191,702,2},{300,702,3},{407,702,2}},
        {{335,260,1},{479,260,2},{83,297,3},{335,333,4},{155,368,5},{408,405,6},
         {227,441,5},{479,477,7},{299,512,5},{119,548,7},{371,585,8},{191,621,9},
         {443,656,3},{263,692,7},{515,729,3},{119,764,10},{263,764,11},{173,836,12},{435,837,13}},
        {{516,259,3},{335,260,4},{83,296,5},{263,476,6},{479,692,7},{155,764,4},
         {83,764,1},{228,764,5},{300,764,2},{173,836,7},{434,836,8}}
    };
    static final int[][] held={{},{},{1,2,2,3}};
    static final int[] preferred={1,5,2};
    static int label(Tile t,int i) {
        if(t!=null)for(int[] k:key[i])if(Math.abs(t.x-k[0])<=7 && Math.abs(t.y-k[1])<=7)return k[2];
        return -1;
    }
    static String check(Scan s,int i) {
        if(!s.good())return "reject";
        if(s.gold!=(i==2) || !s.controls || s.rack.size()!=held[i].length)return "tray";
        if(s.board.size()!=key[i].length)return "count";
        int[] toLabel=new int[80], toGroup=new int[80];
        for(int j=0;j<s.board.size()+s.rack.size();j++){
            boolean rack=j>=s.board.size();
            Tile a=rack?s.rack.get(j-s.board.size()):s.board.get(j);
            int k=rack?held[i][j-s.board.size()]:label(a,i);
            if(k<0)return "position";
            if((toLabel[a.group]!=0 && toLabel[a.group]!=k) || (toGroup[k]!=0 && toGroup[k]!=a.group))return "icon";
            toLabel[a.group]=k; toGroup[k]=a.group;
        }
        return label(DeepPlan.solve(s).first.tile,i)==preferred[i]? "pass":"pick";
    }
    static int[] cast(int[] data, double r,double g,double b){
        int[] out=new int[data.length];
        for(int j=0;j<out.length;j++){
            int c=data[j];
            out[j]=0xff000000 | Math.min(255,(int)((c>>16&255)*r+.5))<<16 |
                Math.min(255,(int)((c>>8&255)*g+.5))<<8 | Math.min(255,(int)((c&255)*b+.5));
        }
        return out;
    }
    static final double[][] variants={{1,1,1},{.90,.90,.90},{.94,.94,.94},{.97,.97,.97},
            {1.04,1.04,1.04},{1.08,1.08,1.08},{1,.97,.90},{.91,.96,1},{1,.93,1}};
    static final int[] widths={410,600,850,1220};
    public static void main(String[] paths)throws Exception{
        int exact=0,total=0,clean=0;
        for(int i=0;i<3;i++){
            BufferedImage im=read(paths[i]);
            StringBuilder report=new StringBuilder();
            for(int w:widths){
                int[] base=pixels(scale(im,w));
                report.append(" ").append(w).append("=");
                for(int j=0;j<variants.length;j++){
                    double[] v=variants[j];int[] changed=cast(base,v[0],v[1],v[2]);
                    Scan s=get(changed); String r=check(s,i);
                    if("pass".equals(r)){exact++;if(j==0)clean++;report.append('.');}
                    else report.append(r.equals("pick")?'m':r.charAt(0));
                    total++;
                }
            }
            System.out.println("Case "+i+report);
        }
        System.out.println("Exact full frame incl. choice "+exact+"/"+total+" clean "+clean+"/"+(3*widths.length));
        if(clean!=3*widths.length) throw new AssertionError("unmodified screens");
    }
}
