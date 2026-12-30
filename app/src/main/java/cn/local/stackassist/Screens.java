package cn.local.stackassist;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;

final class Screens {
    static int height(Bitmap b) {
        return Math.round((float)b.getHeight()*Vision.W/b.getWidth());
    }
    // Some phones preserve aspect ratio with symmetrical black pillars.
    static int inset(Bitmap b) {
        int max=b.getWidth()/8, first=-1;
        for(int x=0;x<max;x+=2) {
            int black=0;
            for(int j=1;j<=15;j++){
                int y=b.getHeight()*j/16;
                if(dark(b.getPixel(x,y)) && dark(b.getPixel(b.getWidth()-1-x,y))) black++;
            }
            if(black<14){first=x;break;}
        }
        return first>=6?first:0;
    }
    private static boolean dark(int c){return ((c>>16)&255)<24 && ((c>>8)&255)<24 && (c&255)<24;}
    static Bitmap normalize(Bitmap b) {return normalize(b,inset(b));}
    static Bitmap normalize(Bitmap b,int inset) {
        int h=Math.round(b.getHeight()*Vision.W/(float)(b.getWidth()-2*inset));
        if(h<850 || h>1660) throw new IllegalArgumentException("需要完整竖屏画面");
        Bitmap target=Bitmap.createBitmap(Vision.W,h,Bitmap.Config.ARGB_8888);
        new Canvas(target).drawBitmap(b,new Rect(inset,0,b.getWidth()-inset,b.getHeight()),new Rect(0,0,Vision.W,h),new Paint(Paint.FILTER_BITMAP_FLAG));
        return target;
    }
    static Vision.Scan read(Bitmap b) {
        int[] data=new int[Vision.W*b.getHeight()];
        b.getPixels(data,0,Vision.W,0,0,Vision.W,b.getHeight());
        return Vision.read(data,b.getHeight());
    }
    // Confined to a single worker and a single session. No persisted frames.
    private final Vision.Frames frames=new Vision.Frames();
    private int[] storage;
    private Bitmap surface;
    private final Paint scalePaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private int lastInset=-1;
    void clear(){
        frames.clear();
        if(storage!=null){java.util.Arrays.fill(storage,0);storage=null;}
        if(surface!=null){surface.eraseColor(0);surface.recycle();surface=null;}
        lastInset=-1;
    }
    private Bitmap workingSurface(Bitmap source,int left){
        int h=Math.round(source.getHeight()*Vision.W/(float)(source.getWidth()-2*left));
        if(h<850 || h>1660)throw new IllegalArgumentException("需要完整竖屏画面");
        if(surface==null || surface.getHeight()!=h){
            if(surface!=null){surface.eraseColor(0);surface.recycle();surface=null;}
            surface=Bitmap.createBitmap(Vision.W,h,Bitmap.Config.ARGB_8888);
        }
        new Canvas(surface).drawBitmap(source,new Rect(left,0,source.getWidth()-left,source.getHeight()),
                new Rect(0,0,Vision.W,h),scalePaint);
        return surface;
    }
    Vision.Scan consume(AccessibilityService.ScreenshotResult res, int w,int h) {
        Bitmap hw=null, cpu=null, normalized=null;
        try(HardwareBuffer buffer=res.getHardwareBuffer()) {
            if(buffer.getWidth()!=w || buffer.getHeight()!=h)
                return new Vision.Scan().fail("屏幕尺寸变动，请用竖屏");
            hw=Bitmap.wrapHardwareBuffer(buffer,res.getColorSpace());
            if(hw==null) return new Vision.Scan().fail("无法读取画面");
            cpu=hw.copy(Bitmap.Config.ARGB_8888,false);
            if(cpu==null)return new Vision.Scan().fail("屏幕读取不可用");
            int left=inset(cpu);
            normalized=workingSurface(cpu,left);
            if(lastInset!=left){frames.clear();lastInset=left;}
            int size=normalized.getHeight()*Vision.W;
            if(storage==null || storage.length!=size)storage=new int[size];
            normalized.getPixels(storage,0,Vision.W,0,0,Vision.W,normalized.getHeight());
            Vision.Scan scan;
            try { scan=frames.read(storage,normalized.getHeight()); }
            finally { java.util.Arrays.fill(storage,0); }
            scan.inset=left;
            return scan;
        } finally {
            if(normalized!=null) normalized.eraseColor(0);
            if(cpu!=null) cpu.recycle();
            if(hw!=null) hw.recycle();
        }
    }
    static void mark(Canvas canvas, Vision.Scan s, Vision.Tile choice, boolean all) {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        if(all) for(Vision.Tile t:s.board) {
            p.setStrokeWidth(3);
            p.setColor(0xff147967);
            float r=t.side*.44f;
            canvas.drawRoundRect(t.x-r,t.y-r,t.x+r,t.y+r,8,8,p);
            if(t!=choice) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xea074e47);
                canvas.drawCircle(t.x-r+5,t.y-r+6,12,p);
                p.setColor(0xffffffff);p.setTextAlign(Paint.Align.CENTER); p.setTextSize(16);
                p.setFakeBoldText(true);
                canvas.drawText(String.valueOf(t.group),t.x-r+5,t.y-r+12,p);
                p.setStyle(Paint.Style.STROKE);
            }
        }
        for(Vision.Tile t:s.rack) {
            p.setStyle(Paint.Style.FILL);p.setColor(0xff074e47);canvas.drawCircle(t.x,t.y+27,12,p);
            p.setColor(0xffffffff); p.setTextSize(16); p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(String.valueOf(t.group),t.x,t.y+33,p);
        }
        if(choice!=null) {
            float r=choice.side*.52f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(11);p.setColor(0xff512b16);canvas.drawCircle(choice.x,choice.y,r,p);
            p.setStrokeWidth(7);p.setColor(0xffffa53a);canvas.drawCircle(choice.x,choice.y,r,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xffffa53a);canvas.drawCircle(choice.x,choice.y-r,14,p);
            p.setTextSize(17);p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff522500);
            canvas.drawText(String.valueOf(choice.group),choice.x,choice.y-r+6,p);
        }
    }
    static void order(Canvas canvas,DeepPlan plan){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextAlign(Paint.Align.CENTER);p.setFakeBoldText(true);p.setTextSize(21);
        int i=0;
        for(Vision.Tile[] group:plan.visible)for(Vision.Tile tile:group){
            float r=tile.side*.465f;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);
            p.setColor(0xffff8919);canvas.drawRoundRect(tile.x-r,tile.y-r,tile.x+r,tile.y+r,8,8,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff522500);
            canvas.drawCircle(tile.x+17,tile.y+16,17,p);
            p.setColor(0xffffad48);canvas.drawCircle(tile.x+17,tile.y+16,15,p);
            p.setColor(0xff462000);canvas.drawText(Integer.toString(++i),tile.x+17,tile.y+23,p);
        }
    }
}
