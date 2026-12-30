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
    static Bitmap normalize(Bitmap b) {
        int h=height(b);
        if(h<850 || h>1660) throw new IllegalArgumentException("需要完整竖屏画面");
        Bitmap target=Bitmap.createBitmap(Vision.W,h,Bitmap.Config.ARGB_8888);
        new Canvas(target).drawBitmap(b,null,new Rect(0,0,Vision.W,h),new Paint(Paint.FILTER_BITMAP_FLAG));
        return target;
    }
    static Vision.Scan read(Bitmap b) {
        int[] data=new int[Vision.W*b.getHeight()];
        b.getPixels(data,0,Vision.W,0,0,Vision.W,b.getHeight());
        return Vision.read(data,b.getHeight());
    }
    static Vision.Scan consume(AccessibilityService.ScreenshotResult res, int w,int h) {
        Bitmap hw=null, cpu=null, normalized=null;
        try(HardwareBuffer buffer=res.getHardwareBuffer()) {
            if(buffer.getWidth()!=w || buffer.getHeight()!=h)
                return new Vision.Scan().fail("屏幕尺寸变动，请用竖屏");
            hw=Bitmap.wrapHardwareBuffer(buffer,res.getColorSpace());
            if(hw==null) return new Vision.Scan().fail("无法读取画面");
            cpu=hw.copy(Bitmap.Config.ARGB_8888,false);
            normalized=normalize(cpu);
            return read(normalized);
        } finally {
            if(normalized!=null) normalized.recycle();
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
}
