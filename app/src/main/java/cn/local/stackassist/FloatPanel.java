package cn.local.stackassist;

import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import static cn.local.stackassist.Ui.*;
import static android.view.WindowManager.LayoutParams.*;

final class FloatPanel {
    final AssistService service;
    final WindowManager wm;
    final Ui ui;
    LinearLayout bar;
    View markers;
    TextView label;
    FloatPanel(AssistService service) {
        this.service=service;
        wm=service.getSystemService(WindowManager.class);
        ui=new Ui(service);
    }
    private WindowManager.LayoutParams params(boolean mark) {
        int flags=FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL;
        if(mark) flags|=FLAG_NOT_TOUCHABLE|FLAG_LAYOUT_IN_SCREEN|FLAG_LAYOUT_NO_LIMITS;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(mark?MATCH_PARENT:WRAP_CONTENT,
                mark?MATCH_PARENT:WRAP_CONTENT,TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        if(mark) p.layoutInDisplayCutoutMode=LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        else p.y=ui.dp(3);
        p.setTitle("叠牌助手 2");
        return p;
    }
    void show() {
        if(bar!=null) return;
        bar=ui.row(false); bar.setPadding(ui.dp(10),ui.dp(4),ui.dp(4),ui.dp(4));
        bar.setBackground(ui.bg(0xfc0e3f38,19));bar.setElevation(ui.dp(4));
        wm.addView(bar,params(false));
    }
    void removeMarks() {
        if(markers!=null) {
            try { wm.removeViewImmediate(markers); } catch(RuntimeException ignored) { }
            markers=null;
        }
    }
    void close() {
        removeMarks();
        if(bar!=null) {
            try { wm.removeViewImmediate(bar); } catch(RuntimeException ignored) { }
            bar=null;label=null;
        }
    }
    private void message(String text,int maxWidth) {
        bar.removeAllViews();
        label=ui.text(text,12,WHITE,true);
        label.setMaxWidth(ui.dp(maxWidth)); label.setMaxLines(2);
        label.setPadding(ui.dp(3),0,ui.dp(4),0);
        bar.addView(label);
    }
    private void action(String text,int color,int fg,View.OnClickListener fn) {
        TextView t=ui.button(text,color,fg,14,40,fn);
        t.setPadding(ui.dp(10),ui.dp(4),ui.dp(10),ui.dp(4));
        t.setMinWidth(ui.dp(40));t.setSingleLine(true);t.setMinHeight(ui.dp(40));
        if("×".equals(text)) { t.setTextSize(21);t.setContentDescription("关闭浮窗"); }
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
        params.leftMargin=ui.dp(3);
        bar.addView(t,params);
    }
    private void exit(){action("×",0,WHITE,v->service.hidePanel());}
    void idle(String text){
        removeMarks();message(text,128);action("预览",MINT,DARK,v->service.inspect());
        action("自动",ORANGE,0xff482006,v->service.direct());exit();
    }
    void armed() {
        removeMarks();message("等待小游戏",105);
        action("自动",MINT,DARK,v->service.direct());
        action("停止",ORANGE,DARK,v->service.stop("已停止"));exit();
    }
    void running(String s) {
        removeMarks();message(s,165);
        action("停止",ORANGE,0xff482006,v->service.stop("已停止"));exit();
    }
    void progress(String s) { if(label!=null) label.setText(s); }
    void preview(Vision.Scan scan,Planner.Move move,int screenWidth) {
        removeMarks();
        if(move.tile!=null) {
            message("亮牌 "+scan.board.size()+" · 槽 "+scan.rack.size()+"/7\n"+move.reason,115);
            action("单步",MINT,DARK,v->service.confirm(false));
            action("自动",ORANGE,0xff482006,v->service.confirm(true));
            exit();
        } else {
            idle(move.reason);
        }
        markers=new View(service) {
            private final int[] loc=new int[2];
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);getLocationOnScreen(loc);
                canvas.save();
                canvas.translate(scan.inset-loc[0],-loc[1]);
                float scale=(screenWidth-scan.inset*2)/(float)Vision.W;
                canvas.scale(scale,scale);
                Screens.mark(canvas,scan,move.tile,true);
                canvas.restore();
            }
        };
        markers.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        wm.addView(markers,params(true));
    }
    boolean overlaps(float x,float y) {
        if(bar==null || !bar.isShown() || bar.getWidth()<=0) return true;
        int[] pos=new int[2];bar.getLocationOnScreen(pos);
        Rect box=new Rect(pos[0],pos[1],pos[0]+bar.getWidth(),pos[1]+bar.getHeight());
        box.inset(-ui.dp(5),-ui.dp(5));
        return box.contains((int)x,(int)y);
    }
}
