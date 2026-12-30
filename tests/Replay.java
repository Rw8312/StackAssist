package cn.local.stackassist;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.Arrays;
import static cn.local.stackassist.EngineTest.check;
import static cn.local.stackassist.Vision.*;

/** Optional local regression using three user-supplied screenshots. No files are written. */
public class Replay {
    static BufferedImage scale(BufferedImage im,int width){
        int height=Math.round(im.getHeight()*(float)width/im.getWidth());
        BufferedImage out=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(im,0,0,width,height,null);g.dispose();return out;
    }
    static BufferedImage read(String path) throws Exception {return ImageIO.read(new File(path));}
    static int[] pixels(BufferedImage im) {
        BufferedImage b=scale(im,W);return b.getRGB(0,0,W,b.getHeight(),null,0,W);
    }
    static Scan get(int[] data){return Vision.read(data,data.length/W);}
    static void fill(int[] data,int x,int y,int w,int h,int c){
        for(int j=y;j<y+h;j++)Arrays.fill(data,W*j+x,W*j+x+w,c);
    }
    static void sample(int[] data,int[] ref,int sx,int sy,int dx,int dy,int w,int h){
        for(int j=-h/2;j<h-h/2;j++)
            System.arraycopy(ref,(sy+j)*W+sx-w/2,data,(dy+j)*W+dx-w/2,w);
    }
    static Tile nearest(Scan s,int x,int y){
        for(Tile t:s.board)if(Math.abs(t.x-x)<6 && Math.abs(t.y-y)<6)return t;
        return null;
    }
    static void transition(Scan a,Scan b,Tile selected,int count) {
        check(b.good() && b.controls && b.rack.size()==count,"next tray "+count+" "+b.error);
        check(new Planner.Move(a,selected,"test").accepts(a,b),"verify selected "+selected.x+" "+selected.y);
    }
    // All changes below are counterfactual input frames for recognition and planning only.
    static void goldPath(int[] ref) {
        int[] data=ref.clone();Scan a=get(data);Planner.Move first=Planner.plan(a,false);
        check(first.tile==nearest(a,300,764) && first.clears && first.after.size()==2,"wool first");
        int cy=a.rail+47;
        fill(data,264,727,73,73,0xf2a5dc);
        sample(data,ref,300,cy,145,cy,77,84);
        for(int x:new int[]{223,300})sample(data,ref,455,cy,x,cy,78,84);
        Scan b=get(data);transition(a,b,first.tile,2);
        Planner.Move second=Planner.plan(b,false);
        check(second.tile!=null,"second move");
        System.out.println("After wool: "+second.reason+" "+second.tile.x+","+second.tile.y);
        check(second.tile==nearest(b,335,260),"choose upper wheat");
        // Assume the inferred bottle becomes bright after the blocker leaves.
        fill(data,299,219,73,87,0xbeafe1);
        sample(data,ref,516,259,371,260,72,80);
        sample(data,ref,335,260,223,cy,72,80);
        Scan c=get(data);transition(b,c,second.tile,3);
        Planner.Move third=Planner.plan(c,false);
        check(third.tile!=null && third.tile.group==c.rack.get(1).group,"new bottle or existing bottle");
        int bx=third.tile.x,by=third.tile.y;
        fill(data,bx-36,by-36,72,80,0xcdacec);
        sample(data,ref,300,cy,300,cy,77,84);
        Scan d=get(data);transition(c,d,third.tile,4);
        Planner.Move fourth=Planner.plan(d,false);
        check(fourth.clears && fourth.tile.group==d.rack.get(1).group,"complete bottle triple");
        fill(data,fourth.tile.x-36,fourth.tile.y-36,72,80,0xcdacec);
        for(int x:new int[]{145,223,300})sample(data,ref,455,cy,x,cy,78,84);
        sample(data,ref,335,260,145,cy,72,80);
        Scan e=get(data);transition(d,e,fourth.tile,2);
        System.out.println("Counterfactual path: wool -> wheat -> bottle -> bottle. Rack 4 -> 2 -> 3 -> 4 -> 2.");
    }
    static void slots(int[] ref) {
        int[] data=ref.clone();
        Scan a=get(ref);
        int cy=a.rail+47;
        if(a.gold)for(int i=0;i<4;i++)sample(data,ref,455,cy,68+77*i,cy,78,84);
        for(int i=0;i<7;i++) {
            Tile src=a.board.get(i);
            int tx=68+77*i;
            for(int dy=-38;dy<=38;dy++)for(int dx=-38;dx<=38;dx++) {
                int x=src.x+Math.round(dx*src.side/77f),y=src.y+Math.round(dy*src.side/77f);
                data[(cy+dy)*W+tx+dx]=ref[y*W+x];
            }
            Scan s=get(data);
            if(i==6)check(!s.good(),"no click at seven");
            else {
                check(s.good() && s.rack.size()==i+1,"slots "+(i+1)+" skin "+a.gold+" "+s.error);
                check(s.rack.get(i).sameIcon(src),"slot match "+i+" skin "+a.gold);
            }
        }
    }
    static void cross(int[] white,int[] honey) {
        Scan a=get(white),b=get(honey);
        // Manually verified correspondences of shared printed symbols.
        int[][] pairs={{335,260,335,260},{479,260,83,296},{371,585,83,764},
            {119,764,300,764},{263,764,263,476},{173,836,479,692},{435,837,434,836}};
        for(int[] p:pairs) {
            Tile src=nearest(a,p[0],p[1]);
            Tile dest=nearest(b,p[2],p[3]);
            check(src!=null && dest!=null && src.sameIcon(dest),"theme equivalence "+p[0]);
            for(Tile t:b.board)check(src.sameIcon(t)==(t.group==dest.group),"other icons stay separate");
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("Pass the easy green, dense green and purple full-size screenshots as PNGs.");
        int[] count={9,19,11},rack={0,0,4},groups={3,13,8};
        for(int i=0;i<3;i++){
            BufferedImage raw=read(args[i]);
            for(int w:new int[]{360,540,600,720,1080,1200,1440}){
                Scan s=get(pixels(scale(raw,w)));Planner.Move m=Planner.plan(s,false);
                check(s.good() && s.controls && s.gold==(i==2),"skin "+w);
                check(s.board.size()==count[i] && s.rack.size()==rack[i] && s.groups==groups[i],"counts at "+w);
                Tile desired=i==2?nearest(s,300,764):i==1?nearest(s,155,369):nearest(s,299,441);
                check(desired!=null && m.tile!=null && m.tile.group==desired.group,"first choice "+w);
            }
            System.out.println("7 sizes: "+count[i]+" bright, "+rack[i]+" held, "+groups[i]+" groups");
        }
        int[] green=pixels(read(args[1])),purple=pixels(read(args[2]));
        slots(green);slots(purple);cross(green,purple);
        goldPath(purple);
        System.out.println("PASS: "+EngineTest.successful+" replay checks.");
    }
}
