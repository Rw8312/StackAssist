package cn.local.stackassist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import static cn.local.stackassist.Vision.*;

/** Guesses about the next layer only. No hint is ever used as a tap target. */
final class Underlay {
    static final class Hint {
        final int x, y, group;
        final int[] blockers;
        final double confidence;
        Hint(int x, int y, int group, int[] blockers, double confidence) {
            this.x=x; this.y=y; this.group=group; this.blockers=blockers;
            this.confidence=confidence;
        }
        @Override public String toString(){
            return "below "+x+","+y+" -> "+group+" ("+Math.round(confidence*100)+"%) "+Arrays.toString(blockers);
        }
    }

    final Scan s;
    final int[] pixels;
    final List<Tile> known=new ArrayList<>();
    final int[] fragment=new int[N*N*3];
    final boolean[] exposed=new boolean[N*N];
    final double[] bestByGroup;
    private Underlay(Scan scan,int[] pix) {
        s=scan; pixels=pix;
        known.addAll(s.board); known.addAll(s.rack);
        bestByGroup=new double[s.groups+1];
    }
    static void read(Scan scan,int[] pix) { new Underlay(scan,pix).find(); }

    private void find() {
        List<Hint> choices=new ArrayList<>();
        // Every occupied six-pixel cell contains at most one accepted point.
        // Look in the nine neighboring cells instead of linearly scanning
        // all preceding probes. Keep exactly the previous order/tolerance.
        final int gridW=(W+5)/6;
        final int[] tested=new int[gridW*((s.h+5)/6)];
        Arrays.fill(tested,-1);
        for(Tile t:s.board) {
            if(t.side>81) continue;
            t.reserve=stack(t);
            for(int y=t.y-36;y<=t.y+36;y+=36) for(int x=t.x-36;x<=t.x+36;x+=36) {
                if(x<36 || x>=W-36 || y<95 || y>=s.rail-40 || x==t.x && y==t.y) continue;
                boolean duplicate=false;
                int gx=x/6,gy=y/6;
                for(int j=gy-1;j<=gy+1&&!duplicate;j++)for(int i=gx-1;i<=gx+1;i++){
                    int k=tested[j*gridW+i];
                    if(k>=0 && Math.abs(k%W-x)<6 && Math.abs(k/W-y)<6){duplicate=true;break;}
                }
                if(duplicate) continue;
                tested[gy*gridW+gx]=y*W+x;
                Hint candidate=readAt(x,y);
                if(candidate!=null)choices.add(candidate);
            }
        }
        choices.sort(Comparator.comparingDouble((Hint z)->z.confidence).reversed());
        for(Hint z:choices) {
            // Two estimates covering the same area cannot both be the next exposed tile.
            boolean clash=false;
            for(Hint q:s.hints) if(Math.abs(z.x-q.x)<62 && Math.abs(z.y-q.y)<62) {clash=true;break;}
            if(!clash) s.hints.add(z);
        }
    }

    // Regular, densely spaced ridges are the side reserve pile, not many separate moves.
    private boolean stack(Tile t) {
        for(int axis=0;axis<=1;axis++) for(int dir=-1;dir<=1;dir+=2) {
            int edges=0, near=0, prev=0, fades=0;
            for(int d=41;d<=128;d++){
                int x=t.x+(axis==0?d*dir:0),y=t.y+(axis==1?d*dir:0);
                if(x<16 || x>=W-16 || y<75 || y>s.rail-20)break;
                int lum=0;
                for(int i=-14;i<=14;i+=7) {
                    int p=pixels[(y+(axis==0?i:0))*W+x+(axis==1?i:0)];
                    lum+=((p>>16)&255)+((p>>8)&255);
                }
                lum/=10;
                if(lum<165)near++;
                if(lum<prev-15 && d>41 && d-fades>=4) {edges++;fades=d;}
                prev=lum;
            }
            if(edges>=6 && near>=68)return true;
        }
        return false;
    }

    private Hint readAt(int x,int y) {
        int[] ids=new int[5]; int count=0;
        for(int i=0;i<s.board.size();i++){
            Tile t=s.board.get(i);
            if(Math.abs(t.x-x)<65 && Math.abs(t.y-y)<65) {
                if(count==ids.length)return null;
                ids[count++]=i;
            }
        }
        if(count==0)return null;
        int visible=0,dim=0,ink=0,rim=0,surface=0;
        Arrays.fill(exposed,false);
        for(int row=0;row<N;row++) for(int col=0;col<N;col++) {
            int ax=x+Math.round((col-6.5f)*4.32f), ay=y+Math.round((row-6.5f)*4.32f);
            boolean hidden=false;
            for(int j=0;j<count;j++) {
                Tile t=s.board.get(ids[j]);
                if(Math.abs(ax-t.x)<t.side*.52+1 && ay>=t.y-t.side*.52-1 && ay<=t.y+t.side*.62+1){
                    hidden=true;break;
                }
            }
            if(hidden)continue;
            ++visible;
            int r=0,g=0,b=0;
            for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
                int p=pixels[(ay+i)*W+ax+j];
                r+=(p>>16)&255;g+=(p>>8)&255;b+=p&255;
            }
            r/=9;g/=9;b/=9;
            if(Math.max(r,Math.max(g,b))>179)continue;
            ++dim;
            boolean face=s.gold?(r>123 && g>95 && g<149 && b<102 && g-b>=29):
                (r>=122 && g>=126 && b>=91 && Math.abs(r-g)<26);
            if(face)surface++; else ink++;
            if(face && (row==0 || row==N-1 || col==0 || col==N-1))rim++;
            int index=row*N+col;
            exposed[index]=true;
            fragment[index*3]=Math.min(255,(r*5+1)/3);
            fragment[index*3+1]=Math.min(255,(g*5+1)/3);
            fragment[index*3+2]=Math.min(255,(b*5+1)/3);
        }
        if(visible<42 || dim<visible*.88 || ink<9 || surface<12 || rim<5) return null;
        Arrays.fill(bestByGroup,999);
        for(Tile t:known) {
            double cost=0; int n=0;
            for(int i=0;i<N*N;i++) if(exposed[i]){
                int j=i*3;
                int diff=Math.abs(fragment[j]-t.patch[j])+Math.abs(fragment[j+1]-t.patch[j+1])+
                    Math.abs(fragment[j+2]-t.patch[j+2]);
                cost+=Math.min(diff,330);
                n++;
            }
            cost/=3*n;
            bestByGroup[t.group]=Math.min(bestByGroup[t.group],cost);
        }
        int type=0;double best=999, second=999;
        for(int id=1;id<bestByGroup.length;id++){
            double c=bestByGroup[id];
            if(c<best) {second=best;best=c;type=id;} else second=Math.min(c,second);
        }
        // A close contest, a narrow sliver, or lack of a reference keeps the identity unknown.
        if(best>21 || second-best<8 || dim<51 || ink<14 || (second==999 && best>11))return null;
        double confidence=Math.max(.52,Math.min(.97,.66+(second-best)*.008+(dim-54)*.002-best*.009));
        return new Hint(x,y,type,Arrays.copyOf(ids,count),confidence);
    }
}
