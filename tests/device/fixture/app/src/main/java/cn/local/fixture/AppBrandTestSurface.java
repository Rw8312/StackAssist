package cn.local.fixture;
import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.*;
import android.view.*;
import android.util.Log;

/** Two groups of synthetic targets and a deliberately unresponsive third page. */
public class AppBrandTestSurface extends Activity {
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(new Pad());
        getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
    }
    class Pad extends View {
        boolean[] hit=new boolean[6];
        int count,total,level=1;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Pad(){super(AppBrandTestSurface.this);setClickable(true);}
        boolean gold(){return total>=1 && total<8;}
        void box(Canvas c,int x,int y,int r,int color){
            p.setColor(gold()?0xff774023:0xff21251e);
            c.drawRect(x-r-1,y-r-1,x+r+1,y+r+(gold()?8:1),p);
            p.setColor(gold()?0xfffbd572:0xfff9ffce);
            c.drawRect(x-r+1,y-r+1,x+r-1,y+r+(gold()?5:-1),p);
            p.setColor(color);c.drawCircle(x,y,.62f*r,p);
        }
        int color(int i){return i<3?0xff1854e0:0xfff53844;}
        protected void onDraw(Canvas c){
            c.scale(getWidth()/600f,getWidth()/600f);c.drawColor(gold()?0xffd5a2ed:0xffc4fd89);
            p.setTextSize(24);p.setColor(0xff143331);
            c.drawText("INPUT TEST / "+total+"   PAGE "+level,100,225,p);
            for(int i=0;i<6;i++)if(!hit[i])box(c,180+i%3*120,410+i/3*122,36,color(i));
            if(gold()){
                p.setColor(0xfff5d477);c.drawRect(20,889,580,1008,p);
                p.setColor(0xfffcf0bd);c.drawRect(32,904,568,987,p);
            } else{p.setColor(0xff965a1b);c.drawRect(14,895,586,1015,p);}
            for(int i=0;i<count%3;i++)box(c,68+77*i,942,38,color(count-1));
            p.setColor(0xff1366ce);
            for(int i=0;i<3;i++)c.drawRect(65+180*i,1060,175+180*i,1120,p);
        }
        public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action!=MotionEvent.ACTION_UP && action!=MotionEvent.ACTION_POINTER_UP)return true;
            // Page 1 accepts all pointers. Page 2 models a single-touch host.
            if(level==2 && action==MotionEvent.ACTION_POINTER_UP)return true;
            int index=e.getActionIndex();
            int x=Math.round(e.getX(index)*600/getWidth()),y=Math.round(e.getY(index)*600/getWidth());
            Log.i("TestSurface","pointer "+e.getPointerId(index)+" n="+e.getPointerCount()+" tap "+x+" "+y+" page="+level+" total="+total+" ms="+SystemClock.uptimeMillis());
            if(level==3)return true;
            for(int i=0;i<6;i++)if(!hit[i] && Math.abs(x-(180+i%3*120))<30 &&
                    Math.abs(y-(410+i/3*122))<30) {
                count++;total++;hit[i]=true;invalidate();
                if(count==6)postDelayed(()->{level++;count=0;hit=new boolean[6];invalidate();},1350);
                return true;
            }
            Log.e("TestSurface","MISS");return true;
        }
    }
}
