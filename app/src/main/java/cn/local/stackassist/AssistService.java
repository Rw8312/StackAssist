package cn.local.stackassist;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AssistService extends AccessibilityService {
    static final String WECHAT="com.tencent.mm";
    static AssistService active;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private FloatPanel panel;
    private boolean registered;
    private volatile int epoch;
    private int locked=-1, excluded=-1, width, height, steps;
    private long lastCapture;
    private boolean safe, auto;
    private Vision.Scan preview, before;
    private Planner.Move pending;
    private enum Phase { IDLE, INSPECT, READY, CHECK, TAP, VERIFY }
    private Phase phase=Phase.IDLE;
    private final BroadcastReceiver screen=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i){hidePanel();}
    };
    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        active=this;
        if(panel==null) panel=new FloatPanel(this);
        if(!registered) {
            IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            if(Build.VERSION.SDK_INT>=33) registerReceiver(screen,f,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen,f);
            registered=true;
        }
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if(panel==null || panel.bar==null || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg=event.getPackageName();
        if(pkg==null || getPackageName().contentEquals(pkg)) return;
        if(!WECHAT.contentEquals(pkg)) {
            if(locked!=-1) hidePanel();
            return;
        }
        int id=event.getWindowId();
        String name=String.valueOf(event.getClassName()).toLowerCase(Locale.ROOT);
        // No event text, node text or message data is read. Known non-game screens are excluded.
        if(name.contains("appbrand") || name.contains("wagame")) excluded=-1;
        else if(name.contains("gallery") || name.contains("imagepreview") ||
                name.contains("chatting") || name.contains("wallet") || name.contains("payui") ||
                name.contains("launcherui") || name.contains("webviewui") ||
                name.contains("scanner") || name.contains("luckymoney")) excluded=id;
        if(locked!=-1 && (id!=locked || locked==excluded)) stop("微信页面已切换");
    }
    @Override public void onInterrupt(){ hidePanel(); }
    @Override public boolean onUnbind(Intent i){
        disconnect(); return super.onUnbind(i);
    }
    @Override public void onDestroy() {
        disconnect();worker.shutdown();super.onDestroy();
    }
    private void disconnect() {
        hidePanel();
        if(active==this) active=null;
        if(registered) { unregisterReceiver(screen); registered=false; }
    }

    boolean showPanel() {
        try {
            panel.show();stop("进入游戏后点识别");return true;
        } catch(RuntimeException e) {hidePanel();return false;}
    }
    void hidePanel() {
        clear();if(panel!=null) panel.close();
    }
    private void clear(){
        ++epoch;main.removeCallbacksAndMessages(null);
        locked=-1;preview=null;pending=null;before=null;
        auto=false;phase=Phase.IDLE;steps=0;
    }
    void stop(String message) {
        clear();
        if(panel!=null && panel.bar!=null) {
            panel.idle(message);
            main.postDelayed(this::hidePanel,5*60*1000L);
        }
    }

    private Rect bounds() {
        return getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
    }
    @SuppressWarnings("deprecation")
    private int foreground() {
        try {
            if(getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                    !getSystemService(PowerManager.class).isInteractive()) return -1;
            Rect display=bounds();
            if(display.width()>=display.height() || display.width()!=width || display.height()!=height) return -1;
            // Check a focused full-size window on the main display, never a cached package alone.
            for(AccessibilityWindowInfo w:getWindows()) {
                if(w.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
                if(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD) return -1;
                if(!w.isFocused()) continue;
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION || w.getId()==excluded) return -1;
                Rect area=new Rect();w.getBoundsInScreen(area);
                if(area.width()<width*.97 || area.height()<height*.80) return -1;
                AccessibilityNodeInfo root=w.getRoot();
                if(root==null) return -1;
                boolean ok=WECHAT.contentEquals(String.valueOf(root.getPackageName()));
                root.recycle();
                return ok?w.getId():-1;
            }
        } catch(RuntimeException ignored){ }
        return -1;
    }

    void inspect() {
        clear();
        Rect b=bounds();width=b.width();height=b.height();
        safe=getSharedPreferences("local",MODE_PRIVATE).getBoolean("safe",false);
        if(width>=height){stop("请竖屏打开游戏");return;}
        locked=foreground();
        if(locked<0){stop("请先进入微信游戏");return;}
        phase=Phase.INSPECT;panel.running("正在识别");
        schedule(220,0);
    }
    void confirm(boolean continuous) {
        if(phase!=Phase.READY || preview==null) return;
        main.removeCallbacksAndMessages(null);
        ++epoch; auto=continuous;phase=Phase.CHECK;
        panel.running("正在复核");
        schedule(200,0);
    }
    private void schedule(long ms,int retries) {
        int ticket=epoch;
        long delay=Math.max(ms,630-(SystemClock.uptimeMillis()-lastCapture));
        main.postDelayed(()->{if(epoch==ticket) capture(ticket,retries);},delay);
    }
    private void capture(int ticket,int retries) {
        if(locked<0 || foreground()!=locked){stop("前台窗口已改变");return;}
        lastCapture=SystemClock.uptimeMillis();
        long start=lastCapture;
        final int sw=width, sh=height;
        Runnable timeout=()->{if(ticket==epoch)stop("读取超时，请重试");};
        main.postDelayed(timeout,8000);
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult result) {
                    if(ticket!=epoch || worker.isShutdown()){
                        result.getHardwareBuffer().close();return;
                    }
                    worker.execute(()->{
                        Vision.Scan s;
                        try { s=Screens.consume(result,sw,sh); }
                        catch(RuntimeException|OutOfMemoryError e){s=new Vision.Scan().fail("无法读取屏幕");}
                        final Vision.Scan local=s;
                        main.post(()->{
                            main.removeCallbacks(timeout);
                            if(ticket!=epoch) return;
                            if(phase!=Phase.INSPECT && SystemClock.uptimeMillis()-start>3500) {stop("画面过期，请重试");return;}
                            handle(local,retries);
                        });
                    });
                }
                @Override public void onFailure(int code) {
                    main.removeCallbacks(timeout);
                    if(ticket!=epoch) return;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retries<2) schedule(850,retries+1);
                    else stop("系统未允许读取画面");
                }
            });
        } catch(RuntimeException e){stop("系统截屏不可用");}
    }

    private void handle(Vision.Scan s,int retries) {
        if(locked<0 || foreground()!=locked) {stop("已离开游戏窗口");return;}
        if(!s.good()){
            if(phase==Phase.VERIFY && retries<1){schedule(650,retries+1);return;}
            if(phase==Phase.VERIFY && pending!=null && pending.clears && pending.after.isEmpty()
                    && before.board.size()==1) stop("未见剩余牌，请确认结果");
            else stop(s.error);
            return;
        }
        if(phase==Phase.CHECK && !s.samePosition(preview)){
            stop("牌面有变化，请重新识别");return;
        }
        if(phase==Phase.VERIFY) {
            if(pending==null || !pending.accepts(before,s)) {
                if(retries<2) {schedule(660,retries+1);return;}
                stop("槽位变化不符，已暂停");return;
            }
            pending=null;before=null;
            if(!auto){stop("单步完成");return;}
        }
        Planner.Move move=Planner.plan(s,safe);
        if(phase==Phase.INSPECT) {
            try {
                preview=s;phase=Phase.READY;panel.preview(s,move,width);
                main.postDelayed(()->stop("预览已过期"),30000);
            } catch(RuntimeException e) {stop("预览失败，请重试");}
            return;
        }
        if(phase!=Phase.CHECK && phase!=Phase.VERIFY) return;
        if(move.tile==null){stop(move.reason);return;}
        if(steps>=600){stop("请重新确认当前局");return;}
        preview=null;
        tap(s,move);
    }

    private void tap(Vision.Scan scan,Planner.Move move) {
        Vision.Tile t=move.tile;
        float scale=width/(float)Vision.W, x=t.x*scale, y=t.y*scale;
        if(t.y+t.side/2>=scan.rail || t.y<94 || t.x<34 || t.x>Vision.W-34 ||
                panel.overlaps(x,y) || locked==-1 || foreground()!=locked) {
            stop("位置或窗口不安全");return;
        }
        Path path=new Path();path.moveTo(x,y);
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,65)).build();
        final int ticket=epoch;
        phase=Phase.TAP;pending=move;before=scan;
        Runnable timeout=()->{ if(epoch==ticket && phase==Phase.TAP) stop("点击超时"); };
        main.postDelayed(timeout,3500);
        try {
            boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch!=ticket || phase!=Phase.TAP)return;
                    ++steps;phase=Phase.VERIFY;
                    panel.progress((auto?"自动":"单步")+" · 已点 "+steps+" 张\n"+move.reason);
                    schedule(move.clears?800:610,0);
                }
                @Override public void onCancelled(GestureDescription g){
                    if(epoch==ticket)stop("点击被中断");
                }
            },main);
            if(!ok)stop("系统未执行点击");
        } catch(RuntimeException e){stop("点击不可用");}
    }
}
