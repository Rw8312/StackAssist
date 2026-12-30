package cn.local.stackassist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Arrays;

/** Normalized screen coordinates. Optional per-session row cache, no template files. */
final class Vision {
    static final int W = 600;
    static final int N = 14;
    static final double MATCH = 22.5;
    static final int CARD = 72, SLOT = 77;

    static final class Tile {
        final int x,y,side;
        final int[] patch;
        final double fit;
        int group;
        boolean gold, reserve;
        double uncover;
        Tile(int x, int y, int side, double fit, int[] patch) {
            this.x = x; this.y = y; this.side = side; this.fit = fit; this.patch = patch;
        }
        double distance(Tile other) {
            if(other==null || patch==null || other.patch==null || patch.length==0 || patch.length!=other.patch.length)
                return Double.POSITIVE_INFINITY;
            int d=0;
            for(int i=0; i<patch.length; ++i) d += Math.abs(patch[i]-other.patch[i]);
            double raw=(double)d/patch.length;
            if(raw<10 || raw>38 || patch.length!=N*N*3) return raw;
            double best=raw;
            // A one-cell offset handles small animation/rim differences.
            for(int v=-1;v<=1;v++) for(int u=-1;u<=1;u++) {
                if(u==0 && v==0) continue;
                int diff=0;
                for(int y=Math.max(-v,0);y<N-Math.max(0,v);y++) {
                    int start=(y*N+Math.max(0,-u))*3;
                    int end=(y*N+N-Math.max(0,u))*3;
                    for(int k=start;k<end;k++)
                        diff+=Math.abs(patch[k]-other.patch[k+3*(v*N+u)]);
                }
                best=Math.min(best,(double)diff/((N-Math.abs(v))*(N-Math.abs(u))*3)+1.75);
            }
            return best;
        }
        boolean sameIcon(Tile other) {
            // Larger colour displacement for an icon moving from a cream to a honey face.
            return other!=null && distance(other) <= (gold==other.gold ? MATCH : 32.0);
        }
    }

    static final class Scan {
        final List<Tile> board = new ArrayList<>(), rack = new ArrayList<>();
        int h, rail, groups, inset;
        boolean gold, controls;
        static final int REMOVE=1, UNDO=2, SHUFFLE=4;
        int spentMask;
        static String toolNames(int mask) {
            StringBuilder labels=new StringBuilder();
            if((mask & REMOVE)!=0)labels.append("移出");
            if((mask & UNDO)!=0)labels.append(labels.length()>0?"、撤回":"撤回");
            if((mask & SHUFFLE)!=0)labels.append(labels.length()>0?"、洗牌":"洗牌");
            return labels.toString();
        }
        String toolStatus(){
            if(!controls)return "道具栏不完整";
            if(spentMask==0)return "三个道具均亮";
            return "已用"+toolNames(spentMask);
        }
        boolean parked(Tile t) {
            // Cards placed just above the tray by the remove tool can re-centre after a tap.
            return t!=null && (spentMask&REMOVE)!=0 && rail-t.y>=49 && rail-t.y<=73 &&
                    Math.abs(t.x-300)<=88 && t.side>=66 && t.side<=82;
        }
        final List<Underlay.Hint> hints=new ArrayList<>();
        String error;
        Scan fail(String message) { error=message; return this; }
        boolean good() { return error==null; }

        // Order can change as the game inserts the new tile next to a matching one.
        boolean sameRack(List<Tile> expected) {
            int n=rack.size();
            if(expected==null || expected.size()!=n || n>7) return false;
            // Build the compatibility matrix once, then match the tray as a
            // multiset with at most 2^7 reachable subsets. Duplicate icons
            // cannot consume the same physical slot.
            int[] candidates=new int[n];
            for(int i=0;i<n;i++){
                for(int j=0;j<n;j++)if(rack.get(i).sameIcon(expected.get(j)))candidates[i]|=1<<j;
                if(candidates[i]==0)return false;
            }
            boolean[] reachable=new boolean[1<<n];reachable[0]=true;
            for(int mask=0;mask<reachable.length-1;mask++)if(reachable[mask]){
                int next=candidates[Integer.bitCount(mask)]&~mask;
                while(next!=0){int bit=Integer.lowestOneBit(next);reachable[mask|bit]=true;next^=bit;}
            }
            return reachable[reachable.length-1];
        }
        boolean samePosition(Scan ref) {
            if(ref==null || !good() || !ref.good() || h!=ref.h || inset!=ref.inset || Math.abs(rail-ref.rail)>3 ||
                    board.size()!=ref.board.size() || !sameRack(ref.rack)) return false;
            // One-to-one assignment. Greedy matching can accept two nearby
            // observations against one card or miss a legitimate ambiguous
            // ordering. Augmenting paths are cheap because candidates are local.
            return preserves(ref.board,board,5);
        }
        static boolean preserves(List<Tile> old,List<Tile> now,int tolerance) {
            if(old.size()>now.size() || old.size()>72 || now.size()>72)return false;
            boolean[][] matches=new boolean[old.size()][now.size()];
            for(int i=0;i<old.size();i++)for(int j=0;j<now.size();j++){
                Tile a=old.get(i),b=now.get(j);
                matches[i][j]=Math.abs(a.x-b.x)<=tolerance && Math.abs(a.y-b.y)<=tolerance && a.sameIcon(b);
            }
            int[] owner=new int[now.size()];Arrays.fill(owner,-1);
            for(int i=0;i<old.size();i++)if(!assign(i,matches,owner,new boolean[now.size()]))return false;
            return true;
        }
        private static boolean assign(int from,boolean[][] matches,int[] owner,boolean[] seen){
            for(int j=0;j<owner.length;j++)if(matches[from][j]&&!seen[j]){
                seen[j]=true;
                if(owner[j]<0 || assign(owner[j],matches,owner,seen)){owner[j]=from;return true;}
            }
            return false;
        }
    }

    /**
     * One per recognition worker. Only a validated game area can seed reuse.
     * Compare every pixel, never infer that a matching hash means a matching
     * board. Scratch storage is not accessible to the planner or previous scans.
     */
    static final class Frames {
        private Work work;
        Scan read(int[] data,int height) {
            if(height<850 || height>1660 || data==null || data.length!=height*W) {
                clear();return new Scan().fail("请使用完整竖屏画面");
            }
            if(work==null || work.h!=height){clear();work=new Work(height,true);}
            try {
                Vision current=new Vision(data,work);
                Scan s;
                try {
                    s=current.run();
                    if(s.good() && s.controls)work.commit(current.pixels,s);
                } finally {work.colors.release(current.pixels);}
                if(!s.good() || !s.controls)clear();
                return s;
            } catch(RuntimeException|Error failure) {clear();throw failure;}
        }
        void clear(){
            if(work!=null && work.prior!=null)Arrays.fill(work.prior,0);
            work=null;
        }
    }
    private static final class Work {
        final int h;
        final ColorReference colors=new ColorReference();
        final byte[] cream,edge,wood,honey;
        final int[] prior,changed;
        final Tile[][] rows;
        short[] marks;
        int rail;
        boolean gold, reuse;
        static final Tile[] NONE=new Tile[0];
        Work(int h,boolean continuous) {
            this.h=h;int size=W*h;
            cream=new byte[size];edge=new byte[size];wood=new byte[size];honey=new byte[size];
            prior=continuous?new int[size]:null;
            rows=continuous?new Tile[h*3][]:null;
            changed=new int[h+1];
        }
        void commit(int[] data,Scan s){
            // Exclude system bars and the region at or below the tray.
            int start=60*W,end=W*s.rail;
            System.arraycopy(data,start,prior,start,end-start);
            if(s.rail<rail)Arrays.fill(prior,end,W*rail,0);
            rail=s.rail;gold=s.gold;
        }
        boolean sameRow(int y,int[] data){
            if(y<60 || y>=rail || prior==null)return false;
            int start=y*W;
            for(int i=start;i<start+W;i++)if(prior[i]!=data[i])return false;
            return true;
        }
        void layout(Scan s){
            reuse=rows!=null && rail==s.rail && gold==s.gold;
            if(!reuse && rows!=null)Arrays.fill(rows,null);
        }
        boolean untouched(int y,int radius){
            return reuse && changed[Math.min(h,y+radius+1)]==changed[Math.max(0,y-radius)];
        }
        boolean restore(int key,int y,List<Tile> out){
            if(!untouched(y,64) || rows[key]==null)return false;
            for(Tile t:rows[key]){
                // An earlier Scan may still be checked by the service. No
                // mutable group, exposure or reserve information is shared.
                Tile copy=new Tile(t.x,t.y,t.side,t.fit,t.patch);
                copy.gold=t.gold;out.add(copy);
            }
            return true;
        }
        void save(int key,int start,List<Tile> out) {
            if(rows==null)return;
            rows[key]=start==out.size()?NONE:out.subList(start,out.size()).toArray(NONE);
        }
    }
    private final Work work;
    private final int[] pixels;
    private final int h;
    private final byte[] cream,edge,wood,honey;
    private final Scan scan=new Scan();
    private Vision(int[] data,Work work) {
        this.work=work; pixels=work.colors.apply(data,work.h); scan.h=h=work.h;
        cream=work.cream;edge=work.edge;wood=work.wood;honey=work.honey;
    }
    static Scan read(int[] pixels, int height) {
        if(height<850 || height>1660 || pixels==null || pixels.length!=height*W)
            return new Scan().fail("请使用完整竖屏画面");
        return new Vision(pixels,new Work(height,false)).run();
    }
    private boolean greenFallback(){
        int grass=0,margins=0;
        for(int i=0;i<pixels.length;i++) {
            int c=pixels[i],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
            if(g>=218 && r>=134 && r<=228 && g-r>=25 && g-b>=62 && b>=77) {
                ++grass;
                if(i%W<38 || i%W>=W-38) margins++;
            }
        }
        return grass>=W*h*.105 && margins>=76*h*.18;
    }
    private Scan run() {
        int bottom=(int)(h*.52);
        for(int y=0;y<h;y++) {
            boolean changed=!work.sameRow(y,pixels);
            work.changed[y+1]=work.changed[y]+(changed?1:0);
            if(!changed) continue;
            for(int i=y*W, end=i+W;i<end;i++){
                int c=pixels[i],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                cream[i]=(byte)((r>=216 && g>=219 && b>=152 && g-r<34 && r-b<101)?1:0);
                edge[i]=(byte)((r<173 && g<173 && b<152)?1:0);
                honey[i]=(byte)((r>=220 && g>=166 && g<=240 && b<164 && r-g>=8 && g-b>=50)?1:0);
                if(y>=bottom) wood[i]=(byte)((r>73 && r<237 && g>35 && g<176 && r-g>21 && g-b>18 && b<109)?1:0);
            }
        }
        int rail=findGoldRack();
        scan.gold=rail>=0;
        if(!scan.gold) rail=findRack();
        if(rail<0) return scan.fail("未找到完整的七格槽");
        scan.rail=rail;
        scan.controls=hasTools(rail);
        work.layout(scan);
        if(!scan.controls && !greenFallback())
            return scan.fail("尚未确认对局画面");
        boolean space=false;
        for(int i=0;i<7;i++) {
            int x=W/2+Math.round((i-3)*77.2f), y=rail+47;
            int empty=0;
            for(int dy=-26;dy<=26;dy+=4) for(int dx=-26;dx<=26;dx+=4) {
                int pos=(y+dy)*W+x+dx;
                if(scan.gold) {
                    int p=pixels[pos],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
                    if(r>227 && g>217 && b>161 && b<218 && g-b>25) empty++;
                } else empty+=wood[pos];
            }
            if(empty>=(scan.gold?146:172)) { space=true; continue; }
            if(space) return scan.fail("槽位不连续，等待动画");
            Tile t=scan.gold?goldSlot(x,y):tileAt(x,y,SLOT,false);
            if(t==null) return scan.fail("第 "+(i+1)+" 格不清晰");
            scan.rack.add(t);
        }
        if(scan.rack.size()>=7) return scan.fail("卡槽已满");
        // Gather square candidates. A dark rim plus four pale edges excludes buried tiles.
        ArrayList<Tile> candidates=new ArrayList<>();
        if(scan.gold) collectGold(candidates);
        else collect(CARD,60,rail-5,2,candidates);
        // A tutorial can enlarge the first tile. Search these only in sparse layouts.
        if(!scan.gold && candidates.size()<100) {
            collect(86,94,rail-5,3,candidates);
            collect(98,94,rail-5,3,candidates);
        } else if(work.rows!=null && !scan.gold) {
            Arrays.fill(work.rows,h,3*h,null);
        }
        candidates.sort(Comparator.comparingDouble((Tile a)->a.fit).reversed());
        for(Tile t:candidates) {
            boolean overlap=false;
            for(Tile p:scan.board) {
                int gap=(int)((p.side+t.side)*.43);
                if(Math.abs(p.x-t.x)<gap && Math.abs(p.y-t.y)<gap) {overlap=true;break;}
            }
            if(!overlap) scan.board.add(t.gold?alignTop(t):t);
        }
        if(scan.board.isEmpty()) return scan.fail("未找到可点击的亮牌");
        if(scan.board.size()>72) return scan.fail("亮牌数量异常");
        scan.board.sort(Comparator.comparingInt((Tile t)->t.y).thenComparingInt(t->t.x));
        for(Tile t:scan.board) t.uncover=coverage(t);
        if(!classify()) return scan.fail("图案相似，暂缓点击");
        Underlay.read(scan,pixels);
        return scan;
    }

    // Two long horizontal bands and two side posts anchor all seven cells.
    private int findGoldRack() {
        int[] line=new int[h];
        int start=(int)(h*.52);
        for(int y=start;y<h;y++) for(int x=49;x<=550;x+=3) line[y]+=honey[y*W+x];
        for(int y=start; y<h-121; y++) {
            if(line[y]<145 || line[y+5]<140 || line[y+10]<135) continue;
            int band=0;
            for(int j=100;j<=114;j++) if(line[y+j]>=130) ++band;
            if(band<6) continue;
            int sides=0;
            for(int j=24;j<92;j+=2) {
                int off=(y+j)*W;
                sides+=honey[off+26]+honey[off+28]+honey[off+571]+honey[off+573];
            }
            if(sides>=78) return y+6;
        }
        return -1;
    }
    private boolean hasTools(int rail) {
        if(rail+189>=h) return false;
        int spent=0;
        for(int k=0;k<3;k++) {
            int x=116+184*k;
            int blue=0,dim=0,left=0,right=0,text=0,glyph=0;
            for(int j=rail+160;j<=Math.min(rail+231,h-1);j+=3)
                for(int i=x-46;i<=x+46;i+=3) {
                    int c=pixels[j*W+i],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                    if(b>=165 && b-r>75 && b-g>23 && g>75) ++blue;
                    if(ColorReference.dimBlue(r,g,b)) {
                        dim++;
                        if(i<=x-32)left++;
                        if(i>=x+32)right++;
                    } else if(Math.abs(i-x)<=32){
                        if(j>=rail+200 && r>=69 && r<197 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<35)text++;
                        if(j<rail+204 && r>=68 && g>=40 && r<196 && g-b>19 && r-b>27)glyph++;
                    }
                }
            // A moderately dim button may still contain more than 115 bright
            // blue samples. Match the two margins and both internal features first.
            if(dim>=176 && left>=37 && right>=37) {
                if(text<4 || glyph<5)return false;
                spent|=1<<k;
            } else if(blue<115)return false;
        }
        scan.spentMask=spent;
        return true;
    }
    private Tile goldSlot(int x,int y) {
        int brim=0;
        for(int d=-30;d<=30;d+=3) {
            brim+=honey[(y+d)*W+x-31]+honey[(y+d)*W+x+31];
            brim+=honey[(y-31)*W+x+d]+honey[(y+31)*W+x+d];
        }
        if(brim<39) return null;
        int[] a=describe(x,y,SLOT);
        if(a==null) return null;
        Tile t=new Tile(x,y,SLOT,1,a);t.gold=true;
        return t;
    }
    // The biscuit face has a toasted edge. Score bright inner borders and
    // four seams separately, including the short shadow below the symbol.
    private double biscuitScore(int x,int y) {
        int o=y*W+x;
        int l=0,r=0,t=0,b=0,side=0,vert=0,outer=0;
        for(int d=-24;d<=24;d+=4) {
            int a=o+d*W,hz=o+d;
            l+=honey[a-29]; r+=honey[a+29];t+=honey[hz-29*W];b+=honey[hz+31*W];
            side+=honey[a-36]+honey[a+36];
            vert+=honey[hz-36*W]+honey[hz+43*W];
            outer+=honey[a-35]+honey[a+35]+honey[hz-35*W]+honey[hz+42*W];
        }
        if(l<6||r<6||t<4||b<5||l+r+t+b<34||side>14||vert>17) return -1;
        return (l+r+t+b+52-side-vert+(52-outer)*.35)/122.2;
    }
    // A biscuit-coloured icon or another tile directly underneath can move
    // the local peak downwards. Recover the top seam only when the opposite
    // inner rim and the central artwork independently support that geometry.
    private int strip(int x,int y){
        int n=0;
        for(int i=-24;i<=24;i+=3)n+=honey[y*W+x+i];
        return n;
    }
    private Tile alignTop(Tile t){
        int best=16,cy=t.y;
        for(int j=t.y-47;j<=t.y-21;j++){
            int inside=strip(t.x,j)+strip(t.x,j+1);
            if(inside<23)continue;
            int outside=strip(t.x,j-2)+strip(t.x,j-1);
            if(outside>12)continue;
            int score=inside-outside-Math.abs(j+34-t.y)/3;
            if(score<=best || strip(t.x,j+64)+strip(t.x,j+65)+strip(t.x,j+66)<22)continue;
            best=score;cy=j+34;
        }
        if(Math.abs(cy-t.y)<3 || cy+40>=scan.rail)return t;
        int[] patch=describe(t.x,cy,CARD);
        if(patch==null)return t;
        Tile aligned=new Tile(t.x,cy,CARD,t.fit,patch);
        aligned.gold=true;
        return aligned;
    }
    private void collectGold(List<Tile> out){
        if(work.marks==null)work.marks=new short[W*h];
        short[] marks=work.marks;
        if(!work.reuse)Arrays.fill(marks,(short)0);
        for(int y=100;y<scan.rail-44;y++) {
            if(work.untouched(y,44))continue;
            Arrays.fill(marks,y*W,y*W+W,(short)0);
            for(int x=38;x<W-38;x++) {
                int a=y*W+x;
                if(honey[a-27*W-27]+honey[a-27*W+27]+honey[a+27*W-27]+honey[a+27*W+27]<3)continue;
                double score=biscuitScore(x,y);
                if(score>=.67)marks[a]=(short)(score*10000);
            }
        }
        for(int y=100;y<scan.rail-44;y++){
            if(work.restore(y,y,out))continue;
            int start=out.size();
            for(int x=38;x<W-38;x++) {
                int a=y*W+x,score=marks[a];
                if(score==0)continue;
                boolean peak=true;
                for(int j=-5;j<=5&&peak;j++)for(int i=-5;i<=5;i++) {
                    int k=a+j*W+i;
                    if(marks[k]>score || (marks[k]==score && k<a)){peak=false;break;}
                }
                if(!peak)continue;
                int[] desc=describe(x,y,CARD);
                if(desc==null)continue;
                Tile tile=new Tile(x,y,CARD,score/10000.,desc);
                tile.gold=true;out.add(tile);
            }
            work.save(y,start,out);
        }
    }

    private int findRack() {
        int[] lines=new int[h];
        for(int y=(int)(h*.52); y<h;y++)
            for(int x=34;x<W-34;x+=2) lines[y]+=wood[y*W+x];
        for(int y=(int)(h*.52);y<=h-123;y++) {
            if(lines[y]<208 || lines[y+2]<211) continue;
            int base=0;
            for(int i=96;i<=113;i++) base=Math.max(base,lines[y+i]);
            if(base<177) continue;
            int posts=0;
            for(int d=7;d<=96;d+=4)
                for(int x:new int[]{19,22,577,580}) posts+=wood[(y+d)*W+x];
            if(posts<39) continue;
            return y;
        }
        return -1;
    }

    private void collect(int s,int top,int bottom,int step,List<Tile> out) {
        final int d=(int)(s*.374), half=s/2;
        for(int y=top+half;y<bottom-half;y+=step) {
            int key=(s==CARD?0:s==86?h:2*h)+y;
            if(work.restore(key,y,out))continue;
            int start=out.size();
            for(int x=half+2;x<W-half-2;x+=step) {
                int off=y*W+x;
                int corners=cream[off-d*W-d]+cream[off-d*W+d]+cream[off+d*W-d]+cream[off+d*W+d];
                if(corners<2) continue;
                Tile tile=tileAt(x,y,s,true);
                if(tile!=null) { out.add(tile); x+=s/6; }
            }
            work.save(key,start,out);
        }
    }

    // Locate each stroke independently, allowing for raster rounding and JPEG fringes.
    private int stroke(int at, int inward, int tangent, int s, int spread) {
        int best=-1, delta=0;
        for(int shift=-spread;shift<=spread;shift++) {
            int p=at+inward*shift;
            int score=0;
            for(int n=-6;n<=6;n++) {
                int j=p+tangent*(n*s/16);
                score+=edge[j]*4+cream[j+inward*5]*2+cream[j+inward*4];
            }
            score=score*4-Math.abs(shift);
            if(score>best){ best=score; delta=shift; }
        }
        return (best<<8)+(delta+32);
    }
    private Tile tileAt(int x,int y,int s,boolean board) {
        int mid=y*W+x, half=s/2, pad=board?4:6;
        if(x<half+pad || x>=W-half-pad || y<half+pad || y>=h-half-pad) return null;
        int d=half-Math.max(6,s/13);
        if(board) {
            int a=0,b=0,c=0,e=0;
            for(int i=-5;i<=5;i++){
                int u=i*s/13;
                a+=cream[mid-d*W+u]; b+=cream[mid+d*W+u];
                c+=cream[mid+u*W-d]; e+=cream[mid+u*W+d];
            }
            if(b<3 || c<4 || e<4 || b+c+e<20 || (s>CARD && a<5)) return null;
        }
        int min=board?157:122;
        int l=stroke(mid-half,1,W,s,pad);
        if((l>>8)<min)return null;
        int r=stroke(mid+half,-1,W,s,pad);
        if((r>>8)<min)return null;
        int b=stroke(mid+half*W,-W,1,s,pad);
        if((b>>8)<min)return null;
        int t=stroke(mid-half*W,W,1,s,board && s==CARD?10:pad);
        int sum=(l>>8)+(r>>8)+(t>>8)+(b>>8);
        if((t>>8)<min || sum<(board?(s==CARD?960:1180):925)) return null;
        int left=x-half+(l&255)-32,right=x+half-(r&255)+32;
        int top=y-half+(t&255)-32,bottom=y+half-(b&255)+32;
        int width=right-left,height=bottom-top;
        if(width<s-5 || height<s-13 || height>s+7 || width>s+6 || height>width+7) return null;
        // The green foot of the tile above can hide the top 10% without covering the icon.
        if (board && s==CARD && height<Math.max(width-3,CARD-4)) { top=bottom-CARD; height=CARD; }
        if(Math.abs(width-height)>8) return null;
        int cx=(left+right+1)/2, cy=(top+bottom+1)/2;
        int size=(width+height+1)/2;
        int[] desc=describe(cx,cy,size);
        if(desc==null) return null;
        return new Tile(cx,cy,size,sum/1456.0-.006*(Math.abs(s-width)+Math.abs(s-height)),desc);
    }

    // Area averages, including colour, distinguish cards without shipping any game artwork.
    private int[] describe(int x,int y,int s) {
        int[] a=new int[N*N*3]; int k=0, ink=0;
        float z=.84f*s/N;
        int[] xs=new int[N*4], ys=new int[N*4];
        for(int k0=0;k0<N*4;k0++) {
            float f=(k0/4-N/2+(k0%4+.5f)/4)*z;
            xs[k0]=Math.round(x+f);
            ys[k0]=Math.round(y+f)*W;
        }
        for(int row=0;row<N;row++) for(int col=0;col<N;col++) {
            int r=0,g=0,b=0;
            for(int v=0;v<4;v++) for(int u=0;u<4;u++) {
                int p=pixels[ys[row*4+v]+xs[col*4+u]];
                r+=(p>>16)&255; g+=(p>>8)&255; b+=p&255;
            }
            if(scan.gold ? (r/16<209 || g/16<161 || b/16>182 || b/16<80) :
                    (r/16<207 || g/16<203 || b/16<141)) ++ink;
            a[k++]=r/16;a[k++]=g/16;a[k++]=b/16;
        }
        return ink<(scan.gold?15:21) || ink>187 ? null : a;
    }

    private boolean classify() {
        List<Tile> all=new ArrayList<>(scan.rack);
        all.addAll(scan.board);
        // Descriptors do not mutate during classification. Each expensive
        // colour/offset distance is computed at most once per pair.
        double[][] distances=new double[all.size()][];
        for(int i=0;i<all.size();++i) {
            Tile tile=all.get(i);
            distances[i]=new double[i];
            int group=0;
            for(int j=0;j<i;++j) {
                Tile other=all.get(j);
                double d=distances[i][j]=tile.distance(other);
                if(d <= (tile.gold==other.gold ? MATCH : 32.0)) {
                    if(group!=0 && group!=other.group) {
                        int old=other.group;
                        for(int k=0;k<i;k++) if(all.get(k).group==old) all.get(k).group=group;
                    }
                    group=other.group;
                }
            }
            tile.group=group>0?group:++scan.groups;
        }
        for(int i=0;i<all.size();i++) for(int j=0;j<i;j++) {
            Tile a=all.get(i),b=all.get(j);
            if(a.group==b.group && distances[i][j]>MATCH+4) return false;
        }
        int[] freq=new int[scan.groups+1];
        for(Tile t:scan.rack) if(++freq[t.group]>2) return false;
        return true;
    }

    // Estimate how much of the next layer is present around each card.
    private double coverage(Tile t) {
        double count=0;
        for(int j=-1;j<=1;j++) for(int i=-1;i<=1;i++) {
            if(i==0 && j==0) continue;
            int x=t.x+i*47,y=t.y+j*47+(j>0?6:0);
            if(x<8 || x>=W-8 || y<8 || y>scan.rail-10) continue;
            boolean occupied=false;
            for(Tile p:scan.board) if(Math.abs(p.x-x)<p.side*.52 && Math.abs(p.y-y)<p.side*.55)
                { occupied=true;break; }
            if(occupied) continue;
            int dark=0;
            for(int dy=-6;dy<=6;dy+=3) for(int dx=-6;dx<=6;dx+=3)
                dark+=edge[(y+dy)*W+x+dx];
            count+=Math.min(dark/18.0,1)*(i*j==0?1:.6);
        }
        return count;
    }
}
