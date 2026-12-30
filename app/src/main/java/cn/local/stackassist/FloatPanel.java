package cn.local.stackassist;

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
    TextView label;
    FloatPanel(AssistService service) {
        this.service=service;
        wm=service.getSystemService(WindowManager.class);
        ui=new Ui(service);
    }
    private WindowManager.LayoutParams params() {
        int flags=FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL;
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(WRAP_CONTENT,
                WRAP_CONTENT,TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        p.y=ui.dp(3);
        p.setTitle(AssistService.PANEL_TITLE);
        return p;
    }
    void show() {
        if(bar!=null) return;
        bar=ui.row(false); bar.setPadding(ui.dp(10),ui.dp(4),ui.dp(4),ui.dp(4));
        bar.setBackground(ui.bg(0xfc0e3f38,19));bar.setElevation(ui.dp(4));
        wm.addView(bar,params());
    }
    void close() {
        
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
        message(text,145);
        action("自动",ORANGE,0xff482006,v->service.direct());exit();
    }
    void armed() {
        message("等待小游戏",105);
        action("自动",MINT,DARK,v->service.direct());
        action("停止",ORANGE,DARK,v->service.stop("已停止"));exit();
    }
    void running(String s) {
        message(s,174);
        action("停止",ORANGE,0xff482006,v->service.stop("已停止"));exit();
    }
    void progress(String s) { if(label!=null && !s.contentEquals(label.getText()))label.setText(s); }
    private Rect actualBounds(){
        if(bar==null || !bar.isShown() || bar.getWidth()<=0 || bar.getHeight()<=0)return null;
        int[] pos=new int[2];bar.getLocationOnScreen(pos);
        return new Rect(pos[0],pos[1],pos[0]+bar.getWidth(),pos[1]+bar.getHeight());
    }
    boolean sameBounds(Rect reported){
        Rect box=actualBounds();
        if(box==null || reported.isEmpty())return false;
        int tolerance=ui.dp(8);
        return Math.abs(box.left-reported.left)<=tolerance && Math.abs(box.right-reported.right)<=tolerance &&
                Math.abs(box.top-reported.top)<=tolerance && Math.abs(box.bottom-reported.bottom)<=tolerance;
    }
    boolean overlaps(float x,float y) {
        Rect box=actualBounds();
        if(box==null)return true;
        box.inset(-ui.dp(5),-ui.dp(5));
        return box.contains((int)x,(int)y);
    }
}
