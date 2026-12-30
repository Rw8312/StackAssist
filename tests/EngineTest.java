package cn.local.stackassist;

import java.util.Arrays;
import java.util.Random;
import cn.local.stackassist.Vision.Scan;
import cn.local.stackassist.Vision.Tile;

/** Pure JVM checks. No Android device, external assets or libraries required. */
public class EngineTest {
    static int successful=0;
    static void check(boolean ok,String note){
        if(!ok)throw new AssertionError(note);
        successful++;
    }
    static Tile mock(int id,int pos){
        Tile t=new Tile(128+pos*65,380,72,.95,new int[]{id*45});
        t.group=id;
        return t;
    }
    static Scan state(String held,String visible){
        Scan s=new Scan(); s.h=1200; s.rail=900; s.groups=9;
        for(int i=0;i<held.length();i++)s.rack.add(mock(held.charAt(i)-'0',i));
        for(int i=0;i<visible.length();i++)s.board.add(mock(visible.charAt(i)-'0',i));
        return s;
    }
    static int pick(String rack,String board,boolean safe){
        Tile tile=Planner.plan(state(rack,board),safe).tile;
        return tile==null?0:tile.group;
    }
    static int[] image;
    static void rect(int x1,int y1,int x2,int y2,int color){
        for(int y=y1;y<y2;y++)Arrays.fill(image,y*600+x1,y*600+x2,color);
    }
    static void tile(int x,int y,int r,int color){
        rect(x-r-1,y-r-1,x+r+1,y+r+1,0x20221a);
        rect(x-r+1,y-r+1,x+r-1,y+r-1,0xfaffca);
        for(int i=-r;i<=r;i++) for(int j=-r;j<=r;j++)
            if(i*i+j*j<.38*r*r)image[(y+i)*600+x+j]=color;
    }
    static Scan frame(int count,boolean rack,boolean green){
        image=new int[600*1200];
        Arrays.fill(image,green?0xc5fd8b:0xfafafa);
        if(rack)rect(14,895,586,1015,0x965a1b);
        for(int i=count;i<6;i++)tile(180+(new int[]{1,2,0})[i%3]*120,410+(i/3)*122,36,i<3?0x1854e0:0xf53844);
        if(rack)for(int i=0;i<count%3;i++)tile(68+77*i,942,38,count<3?0x1854e0:0xf53844);
        return Vision.read(image,1200);
    }
    static void visionTests(){
        check(!frame(0,false,true).good(),"missing tray");
        check(!frame(0,true,false).good(),"missing green background");
        check(!frame(6,true,true).good(),"no board");
        Scan start=frame(0,true,true);
        check(start.good()&&start.board.size()==6&&start.rack.isEmpty(),"six symbols");
        check(start.samePosition(frame(0,true,true)),"stable board");
        check(!start.samePosition(frame(1,true,true)),"board changed");
        check(!Planner.plan(start,false).accepts(start,start),"unchanged tray");
        check(!Planner.plan(start,false).accepts(start,frame(4,true,true)),"wrong icon despite same count");
        for(int i=0;i<5;i++){
            Scan a=frame(i,true,true),b=frame(i+1,true,true);
            Planner.Move m=Planner.plan(a,false);
            check(m.tile!=null && m.tile.y==(i<3?410:532),"correct row "+i);
            check(m.accepts(a,b),"expected tray "+i);
            check(m.clears==(i%3==2),"clear "+i);
        }
        Scan moved=frame(1,true,true); moved.board.clear();
        check(!Planner.plan(start,false).accepts(start,moved),"no continuing after board replacement");
        frame(0,true,true);tile(222,942,38,0xf53844);
        check(!Vision.read(image,1200).good(),"gap in tray");
        frame(0,true,true);rect(0,260,600,770,0x808065);
        check(!Vision.read(image,1200).good(),"muted cards");
        frame(0,true,true);
        rect(300-36,410-36,300+36,410+36,0x808065);
        check(Vision.read(image,1200).board.size()==5,"ignore covered symbol");
        check(!Vision.read(new int[0],100).good(),"invalid dimensions");
    }
    static void rules(){
        check(pick("112345","331",false)==1,"six slots, close a pair");
        check(pick("123456","33123456",false)==0,"six slots without a pair");
        check(pick("12345","777",false)==0,"three visible would overflow");
        check(pick("12345","2672",false)==2,"two visible can fit");
        check(pick("1223","1112",false)==2,"clear two before singles");
        check(pick("12","314",true)==0,"cautious");
        check(pick("12","314",false)==1,"explore matching type");
        check(pick("","121223",true)==2,"three identical");
        check(pick("1234567","1234567",false)==0,"full tray");
        Scan s=state("2113","1");
        check(Planner.plan(s,false).accepts(s,state("32","52")),"order independent");
        check(!Planner.plan(s,false).accepts(s,state("24","52")),"wrong remainder");
        check(Planner.plan(s.fail("invalid"),false).tile==null,"invalid scan");
    }
    static void randomStates(){
        Random random=new Random(191);
        for(int i=0;i<6000;i++){
            int[] held=new int[9],visible=new int[9];
            StringBuilder rack=new StringBuilder(),board=new StringBuilder();
            int n=random.nextInt(7);
            while(rack.length()<n){
                int k=1+random.nextInt(8);if(held[k]<2){held[k]++;rack.append(k);}
            }
            int count=1+random.nextInt(9);
            while(board.length()<count){
                int k=1+random.nextInt(8);visible[k]++;board.append(k);
            }
            boolean safe=random.nextBoolean(),possible=false;
            for(int k=1;k<=8;k++)if(held[k]+visible[k]>=3 && n+2-held[k]<=6)possible=true;
            Scan s=state(rack.toString(),board.toString());
            Planner.Move m=Planner.plan(s,safe);
            check((m.tile!=null)==(possible||(!safe&&n<5)),"permit move "+i);
            if(m.tile!=null){
                check(s.board.contains(m.tile),"no tray tap");
                int k=m.tile.group;
                check(m.after.size()<=6 && m.after.size()==(held[k]==2?n-2:n+1),"capacity");
                if(possible) check(visible[k]+held[k]>=3 && n+2-held[k]<=6,"fits");
            }
        }
    }
    static void future(){
        Scan h=state("11234","56");
        h.hints.add(new Underlay.Hint(130,440,1,new int[]{1},.93));
        Planner.Move opening=Planner.plan(h,false);
        check(opening.tile==h.board.get(1) && opening.reason.contains("2 步"),"must uncover missing match");
        check(opening.after.size()==6 && !opening.clears,"blocker fits");
        check(Planner.plan(h,true).tile==null,"cautious won't speculate");
        Scan wrong=state("112346","57");
        check(opening.accepts(h,wrong),"a different reveal still verifies the pickup");
        check(Planner.plan(wrong,false).tile==null,"never tap a guessed tile in the final slot");
        Scan reveal=state("112346","51");
        check(opening.accepts(h,reveal) && Planner.plan(reveal,false).clears,"cash out if confirmed");
        h.hints.clear();
        h.hints.add(new Underlay.Hint(130,440,1,new int[]{1},.55));
        check(Planner.plan(h,false).tile==null,"weak hint insufficient on a tight tray");
        Scan shared=state("1234","56");
        for(int i=0;i<2;i++)shared.hints.add(new Underlay.Hint(130+i*78,440,1,new int[]{1},.94));
        Planner.Move two=Planner.plan(shared,false);
        check(two.tile==shared.board.get(1) && two.reason.contains("3 步"),"count shared blocker only once");
        Scan full=state("112345","67");
        full.hints.add(new Underlay.Hint(130,440,1,new int[]{1},.97));
        check(Planner.plan(full,false).tile==null,"no blocker at six occupied");
        Scan combined=state("1123","56");
        combined.hints.add(new Underlay.Hint(130,440,1,new int[]{0,1},.95));
        check(Planner.plan(combined,false).reason.contains("3 步"),"two blockers required");
        Scan crowded=state("11234","56");
        crowded.hints.add(new Underlay.Hint(130,440,1,new int[]{0,1},.95));
        check(Planner.plan(crowded,false).tile==null,"reject two blockers with one free move");
        Scan bridge=state("12345","16");
        bridge.hints.add(new Underlay.Hint(205,410,1,new int[]{0},.9));
        check(Planner.plan(bridge,false).tile==bridge.board.get(0),"target is itself blocker");
        Scan five=state("12345","16");
        five.board.get(0).uncover=4;
        check(Planner.plan(five,false).tile==five.board.get(0),"create pair by uncovering");
        Scan same=state("11","112");
        same.board.get(0).reserve=true;
        check(Planner.plan(same,false).tile==same.board.get(1),"hold reserve duplicates");
        Scan escape=state("1123","45");
        escape.hints.add(new Underlay.Hint(130,440,1,new int[]{0},.93));
        Planner.Move hopeful=Planner.plan(escape,false);
        Scan changed=state("11234","353");
        changed.board.remove(0); // The actual reveal supplies two playable 3s.
        changed.board.add(mock(3,0));
        check(hopeful.tile==escape.board.get(0) && hopeful.accepts(escape,changed),"different card exposed");
        check(Planner.plan(changed,false).tile.group==3,"replan with the actual reveal");
    }
    static Scan valid(String rack,String board) {
        Scan v=state(rack,board);
        v.controls=true;return v;
    }
    static void loopTests(){
        AutoPlay loop=new AutoPlay();
        Scan start=valid("11","12"), finished=valid("","32");
        Planner.Move m=Planner.plan(start,false);
        loop.observe(state("11","12"));loop.observe(start);
        check(!loop.stable(),"no buttons on the previous frame");
        loop.observe(start);check(loop.stable(),"confirmed controls");
        loop.reset();
        check(loop.verify(start,m,finished,true)==AutoPlay.Result.WAIT,"verify motion");
        check(loop.verify(start,m,finished,true)==AutoPlay.Result.ACCEPT,"settled");
        loop.reset();
        for(int i=0;i<3;i++) check(loop.verify(start,m,start,true)==AutoPlay.Result.WAIT,"wait after stalled touch");
        check(loop.verify(start,m,start,true)==AutoPlay.Result.RETRY,"one retry");
        for(int i=0;i<4;i++) check(loop.verify(start,m,start,true)==AutoPlay.Result.WAIT,"wait after retry");
        check(loop.verify(start,m,start,true)==AutoPlay.Result.STOP,"bound retry");
        loop.reset();
        Scan wrong=valid("3","32");
        for(int i=0;i<4;i++) check(loop.verify(start,m,wrong,true)==AutoPlay.Result.WAIT,"mismatched rack");
        check(loop.verify(start,m,wrong,true)==AutoPlay.Result.STOP,"wrong rack stops");
        loop.reset();
        for(int i=0;i<11;i++)check(loop.verify(start,m,state("","32"),true)==AutoPlay.Result.WAIT,"no tool row");
        check(loop.verify(start,m,state("","32"),true)==AutoPlay.Result.STOP,"timeout without controls");
        loop.reset();
        Scan end=valid("11","1"),level=valid("","333555");
        m=Planner.plan(end,false);
        check(loop.verify(end,m,new Scan().fail("fade"),true)==AutoPlay.Result.WAIT,"level transition");
        check(loop.verify(end,m,level,true)==AutoPlay.Result.WAIT,"stabilize new board");
        check(loop.verify(end,m,level,true)==AutoPlay.Result.NEW_LEVEL,"continue automatically");
        loop.reset();
        for(int i=0;i<25;i++)check(loop.verify(end,m,new Scan().fail("dialog"),true)==AutoPlay.Result.WAIT,"dialog must not tap");
        check(loop.verify(end,m,new Scan().fail("dialog"),true)==AutoPlay.Result.STOP,"level wait bounded");
        loop.reset();
        check(loop.verify(end,m,end,false)==AutoPlay.Result.WAIT,"manual never retries");
        check(loop.verify(end,m,valid("","33"),false)==AutoPlay.Result.ACCEPT,"single step");
    }

    static Scan newSkin(int count) {
        image=new int[600*1200];Arrays.fill(image,0xd5a2ed);
        rect(20,889,580,1008,0xf5d477);rect(32,904,568,987,0xfcf0bd);
        for(int i=count;i<6;i++)gold(180+(new int[]{1,2,0})[i%3]*120,410+i/3*122,36,i<3?0x1854e0:0xf53844);
        for(int i=0;i<count%3;i++)gold(68+77*i,942,38,count<3?0x1854e0:0xf53844);
        for(int i=0;i<3;i++)rect(65+180*i,1060,175+180*i,1120,0x1366ce);
        return Vision.read(image,1200);
    }
    static void gold(int x,int y,int r,int color){
        rect(x-r-1,y-r-1,x+r+1,y+r+8,0x774023);
        rect(x-r+1,y-r+1,x+r-1,y+r+5,0xfbd572);
        for(int i=-r;i<=r;i++)for(int j=-r;j<=r;j++)if(i*i+j*j<.38*r*r)image[(y+i)*600+x+j]=color;
    }
    static void skins(){
        for(int i=0;i<5;i++){
            Scan a=frame(i,true,true),b=newSkin(i+1);
            check(b.good() && b.controls && b.gold && b.board.size()==5-i && b.rack.size()==(i+1)%3,
                "gold skin count "+i+" "+b.error);
            Planner.Move pick=Planner.plan(a,false);
            check(pick.accepts(a,b),"skin change "+i);
            Scan c=newSkin(i);
            check(Planner.plan(c,false).accepts(c,frame(i+1,true,true)),"reverse skin "+i);
            AutoPlay loop=new AutoPlay();
            check(loop.verify(a,pick,b,true)==AutoPlay.Result.WAIT && loop.verify(a,pick,b,true)==AutoPlay.Result.ACCEPT,
                    "cross skin recheck "+i);
        }
        newSkin(1);rect(0,1050,600,1200,0xd5a2ed);
        check(!Vision.read(image,1200).good(),"missing control row on purple");
        frame(0,true,false);for(int i=0;i<3;i++)rect(65+180*i,1060,175+180*i,1120,0x1366ce);
        Scan white=Vision.read(image,1200);
        check(white.good() && !white.gold && white.controls,"classic symbols, neutral background");
        newSkin(2);rect(0,125,600,800,0x735566);
        check(!Vision.read(image,1200).good(),"gold hidden");
        newSkin(0);gold(222,942,38,0xf53844);
        check(!Vision.read(image,1200).good(),"gap on gold tray");
    }
    public static void main(String[] args){
        rules();visionTests();future();loopTests();skins();randomStates();
        System.out.println("PASS: "+successful+" checks including 6,000 randomized positions.");
    }
}
