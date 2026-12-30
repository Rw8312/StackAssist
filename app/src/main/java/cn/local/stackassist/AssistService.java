package cn.local.stackassist;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
    private long lastCapture, deadline;
    private final AutoPlay loop=new AutoPlay();
    private int miniId=-1;
    private Screens reader;
    private Tempo tempo=new Tempo();
    private boolean auto;
    private String forecast="";
    private int rechecks;
    private int inFlight;
    private long seriesStart;
    private MultiTap batch;
    private Vision.Scan recent;
    private Vision.Scan before;
    private Planner.Move pending;
    private enum Phase { IDLE, ARMED, WATCH, TAP, SERIES, VERIFY }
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
            if(phase==Phase.ARMED) miniId=-1;
            if(locked!=-1) hidePanel();
            return;
        }
        int id=event.getWindowId();
        String name=String.valueOf(event.getClassName()).toLowerCase(Locale.ROOT);
        // No event text, node text or message data is read. Known non-game screens are excluded.
        if(name.contains("appbrand") || name.contains("wagame")) {
            excluded=-1;miniId=id;
        }
        else if(name.contains("gallery") || name.contains("imagepreview") ||
                name.contains("chatting") || name.contains("wallet") || name.contains("payui") ||
                name.contains("launcherui") || name.contains("webviewui") ||
                name.contains("scanner") || name.contains("luckymoney") || name.contains("payment") || name.contains("adlanding")) {excluded=id;miniId=-1;}
        if(locked!=-1 && (id!=locked || locked==excluded)) {
            // Mini-program splash and gameplay may occupy different Windows.
            if(phase==Phase.WATCH && steps==0 && id==miniId && id>=0
                    && SystemClock.uptimeMillis()<deadline) {
                long until=deadline;
                startWatch(id,false);
                deadline=until;
            } else stop("微信页面已切换");
        }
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

    boolean showPanel(boolean start) {
        try {
            panel.show(); clear();
            if(!start) {hidePanel();return false;}
            auto=true;phase=Phase.ARMED;miniId=-1;
            deadline=SystemClock.uptimeMillis()+150000;
            panel.armed();
            main.postDelayed(this::poll,400);
            return true;
        } catch(RuntimeException e) {hidePanel();return false;}
    }

    // Wait for a WeChat mini program. No screenshots of the user's chat list
    // or other applications while waiting. A floating button covers OEMs that
    // suppress activity names. It still requires the same game board checks.
    private void poll() {
        if(phase!=Phase.ARMED)return;
        if(SystemClock.uptimeMillis()>deadline){stop("等待对局超时");return;}
        Rect b=bounds();width=b.width();height=b.height();
        int id=foreground();
        if(id<0 || id!=miniId){main.postDelayed(this::poll,510);return;}
        startWatch(id,false);
    }
    private void startWatch(int id,boolean explicit) {
        main.removeCallbacksAndMessages(null);++epoch;
        locked=id;auto=true;
        tempo=new Tempo();rechecks=0;forecast="";
        phase=Phase.WATCH;loop.reset();reader=null;recent=null;batch=null;
        deadline=SystemClock.uptimeMillis()+(explicit?18000:75000);
        panel.running("自动 · 等待稳定牌面");
        schedule(160,0);
    }
    void direct(){
        clear();
        Rect b=bounds();width=b.width();height=b.height();
        int id=foreground();
        if(id<0){stop("请先进入微信游戏");return;}
        startWatch(id,true);
    }
    void hidePanel() {
        clear();if(panel!=null) panel.close();
    }
    private void clear(){
        ++epoch;main.removeCallbacksAndMessages(null);
        locked=-1;rechecks=0;forecast="";pending=null;before=null;reader=null;batch=null;recent=null;
        loop.reset();auto=false;phase=Phase.IDLE;steps=0;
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
                if(ok && phase==Phase.ARMED && (String.valueOf(w.getTitle()).contains("羊了个羊") ||
                        String.valueOf(root.getClassName()).toLowerCase(Locale.ROOT).contains("appbrand"))) miniId=w.getId();
                root.recycle();
                return ok?w.getId():-1;
            }
        } catch(RuntimeException ignored){ }
        return -1;
    }

    private void schedule(long ms,int retries) {
        int ticket=epoch;
        Phase wanted=phase;
        long delay=tempo.delay(ms,SystemClock.uptimeMillis()-lastCapture);
        main.postDelayed(()->{
            if(epoch==ticket && wanted==phase && phase!=Phase.SERIES && phase!=Phase.TAP)
                capture(ticket,retries);
        },delay);
    }
    private void capture(int ticket,int retries) {
        if(locked<0 || foreground()!=locked){stop("前台窗口已改变");return;}
        lastCapture=SystemClock.uptimeMillis();
        long start=lastCapture;
        final int sw=width, sh=height;
        if(reader==null)reader=new Screens();
        final Screens source=reader;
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
                        try { s=source.consume(result,sw,sh); }
                        catch(RuntimeException|OutOfMemoryError e){s=new Vision.Scan().fail("无法读取屏幕");}
                        final Vision.Scan local=s;
                        main.post(()->{
                            main.removeCallbacks(timeout);
                            if(ticket!=epoch) return;
                            if(SystemClock.uptimeMillis()-start>1400) {
                                if(auto && retries<2){schedule(700,retries+1);return;}
                                stop("画面读取过慢");return;
                            }
                            handle(local,retries);
                        });
                    });
                }
                @Override public void onFailure(int code) {
                    main.removeCallbacks(timeout);
                    if(ticket!=epoch) return;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retries<3) {
                        tempo.tooSoon();schedule(tempo.gap(),retries+1);
                    } else if(code==ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR && retries<3) {
                        tempo.slow();schedule(850,retries+1);
                    } else stop("系统未允许读取画面");
                }
            });
        } catch(RuntimeException e){stop("系统截屏不可用");}
    }

    private void handle(Vision.Scan s,int retries) {
        if(locked<0 || foreground()!=locked) {stop("已离开游戏窗口");return;}
        Vision.Scan prior=recent;
        recent=s.good() && s.controls?s:null;
        if(phase==Phase.WATCH) {
            loop.observe(s);
            if(!s.good() || !s.controls || !loop.stable()) {
                if(SystemClock.uptimeMillis()>deadline){
                    stop(!s.good()?s.error:"未确认完整对局");return;
                }
                panel.progress(s.good()?"复核牌面":"等候开局或换肤");
                schedule(s.good()?tempo.rescan(true,false):660,0);return;
            }
        } else if(phase==Phase.VERIFY && batch!=null) {
            MultiTap.Result status=batch.verify(s,true);
            if(status==MultiTap.Result.WAIT) {
                panel.progress(forecast+"\n等待画面稳定");
                schedule(tempo.rescan(s.good(),batch.lastSet && !s.good()),0);
                return;
            }
            if(status==MultiTap.Result.STOP) {stop("牌面与推演不符，已停");return;}
            int done=batch.confirmed();
            steps+=done;
            tempo.verified(SystemClock.uptimeMillis(),status==MultiTap.Result.NEW_LEVEL,done);
            boolean success=status==MultiTap.Result.COMPLETE || status==MultiTap.Result.NEW_LEVEL;
            if(status!=MultiTap.Result.NEW_LEVEL)tempo.groupResult(success,batch.clean(),done==0);
            if(!success)panel.progress("确认 "+done+" 张 · 调整节奏");
            before=null;pending=null;batch=null;
        } else if(phase==Phase.VERIFY) {
            boolean end=pending.clears && pending.after.isEmpty() && before.board.size()==1;
            boolean quick=auto;
            AutoPlay.Result status=loop.verify(before,pending,s,auto,quick);
            if(status==AutoPlay.Result.WAIT) {
                boolean expected=s.good() && s.controls && pending.accepts(before,s);
                if(!expected && !end && loop.samples==1)tempo.slow();
                if(end || !expected || loop.samples>1)
                    panel.progress(end?"等待下一关":"等待牌面稳定");
                int pause=tempo.rescan(expected,end);

                schedule(pause,0);return;
            }
            if(status==AutoPlay.Result.STOP) {
                if(pending.clears && pending.after.isEmpty() && before.board.size()==1)
                    stop("未检测到下一关，已停");
                else stop(s.good()?"未能确认变化，已停":s.error);
                return;
            }
            if(status==AutoPlay.Result.RETRY) {
                Planner.Move fresh=DeepPlan.solve(s).first;
                if(!Execution.credible(s,fresh.tile) || fresh.tile.distance(pending.tile)>16 ||
                        Math.abs(fresh.tile.x-pending.tile.x)>5 ||
                        Math.abs(fresh.tile.y-pending.tile.y)>5) {stop("未确认原位亮牌");return;}
                panel.progress("核对后重试一次");
                tempo.missed(true);tap(s,fresh);return;
            }
            steps++;
            tempo.verified(SystemClock.uptimeMillis(),status==AutoPlay.Result.NEW_LEVEL,1);
            before=null;pending=null;
        } else {return;}
        if(!s.controls || !s.good() || !auto){stop("未确认对局");return;}
        DeepPlan plan=DeepPlan.solve(s);
        Planner.Move move=plan.first;
        forecast=plan.label();
        if(move.tile==null){
            if(phase!=Phase.WATCH){
                deadline=SystemClock.uptimeMillis()+18000;phase=Phase.WATCH;loop.reset();
            }
            if(SystemClock.uptimeMillis()<deadline){
                panel.progress(move.reason);schedule(940,0);return;
            }
            stop(move.reason);return;
        }
        // A newly exposed choice needs its own second observation. Never
        // continue a planned route with stale coordinates or predicted icons.
        if(!Execution.credible(s,move.tile) || Execution.needObservation(s,move.tile,prior)){
            if(++rechecks>=5){stop("目标或槽位不清晰");return;}
            phase=Phase.WATCH;loop.reset();loop.observe(s);deadline=SystemClock.uptimeMillis()+6700;
            panel.progress(forecast+"\n确认新亮牌");schedule(65,0);return;
        }
        rechecks=0;loop.reset();
        MultiTap group=Execution.prefix(s,plan,prior,tempo);
        if(group!=null){beginSeries(group);return;}
        tap(s,move);
    }

    private boolean obscured(float x,float y) {
        try {
            // Windows are listed in descending Z order, including system panels.
            for(AccessibilityWindowInfo w:getWindows()) {
                if(w.getId()==locked) return false;
                Rect area=new Rect();w.getBoundsInScreen(area);
                if(area.contains((int)x,(int)y)) return true;
            }
        } catch(RuntimeException ignored) { }
        return true;
    }
    private boolean allowed(Vision.Scan scan,Vision.Tile t) {
        float scale=(width-2*scan.inset)/(float)Vision.W;
        float x=scan.inset+t.x*scale, y=t.y*scale;
        return t.y+t.side/2<scan.rail && t.y>=94 && t.x>=34 && t.x<=Vision.W-34 &&
                scan.board.contains(t) && !panel.overlaps(x,y) && !obscured(x,y);
    }
    private void beginSeries(MultiTap plan){
        if(locked<0 || !plan.start.good() || !plan.start.controls || !auto){
            stop("未确认游戏窗口");return;
        }
        for(Vision.Tile t:plan.targets)if(!allowed(plan.start,t)){
            stop("目标被遮挡，已停");return;
        }
        before=plan.start;batch=plan;pending=null;phase=Phase.SERIES;
        seriesStart=SystemClock.uptimeMillis();
        tempo.start(seriesStart);
        panel.progress(forecast+"\n"+tempo.label()+" · 连点 "+plan.count()+" 张");
        sendPart(plan,0,epoch,seriesStart);
    }
    private void checkSeries(MultiTap plan,int count,boolean cut){
        if(cut){
            plan.interrupted(count);
            panel.progress("连点中断 · 等待画面稳定");
        }
        phase=Phase.VERIFY;
        schedule(cut?500:tempo.settleSequence(),0);
    }
    private boolean current(MultiTap plan,int ticket){
        return epoch==ticket && phase==Phase.SERIES && auto && plan==batch;
    }
    private void sendPart(MultiTap plan,int index,int ticket,long previousEnd){
        if(!current(plan,ticket))return;
        Vision.Tile tile=plan.targets[index];
        // No queued OS coordinates. Re-check focus, screen and overlays for
        // each single gesture, even when not taking a new screenshot.
        if(locked<0 || foreground()!=locked || !allowed(plan.start,tile)){
            stop("连点已取消 · 窗口或遮挡变化");return;
        }
        long now=SystemClock.uptimeMillis();
        if(now-seriesStart>1050 || now-previousEnd>340){
            checkSeries(plan,index,true);return;
        }
        int serial=++inFlight;
        Runnable timeout=()->{
            if(current(plan,ticket) && inFlight==serial)checkSeries(plan,index+1,true);
        };
        main.postDelayed(timeout,1250);
        try {
            GestureDescription one=Touches.build(plan.start,new Vision.Tile[]{tile},width,tempo.press(false));
            boolean ok=dispatchGesture(one,new GestureResultCallback(){
                private boolean finish(){
                    main.removeCallbacks(timeout);
                    if(!current(plan,ticket) || inFlight!=serial)return false;
                    ++inFlight;return true;
                }
                @Override public void onCompleted(GestureDescription g){
                    if(!finish())return;
                    int next=index+1;
                    if(next==plan.count()){checkSeries(plan,next,false);return;}
                    long ended=SystemClock.uptimeMillis();
                    if(ended-now>260){checkSeries(plan,next,true);return;}
                    main.postDelayed(()->sendPart(plan,next,ticket,ended),tempo.quiet(next==plan.split));
                }
                @Override public void onCancelled(GestureDescription g){
                    if(finish())checkSeries(plan,index+1,true);
                }
            },main);
            if(!ok && current(plan,ticket) && inFlight==serial){
                main.removeCallbacks(timeout);checkSeries(plan,index,true);
            }
        } catch(RuntimeException failure){
            main.removeCallbacks(timeout);
            if(current(plan,ticket) && inFlight==serial)checkSeries(plan,index+1,true);
        }
    }

    private void tap(Vision.Scan scan,Planner.Move move) {
        if(!Execution.credible(scan,move.tile) || locked<0 || !allowed(scan,move.tile)
                 || foreground()!=locked){stop("位置或窗口不安全");return;}
        final int ticket=epoch;
        phase=Phase.TAP;pending=move;before=scan;batch=null;
        tempo.start(SystemClock.uptimeMillis());
        Runnable timeout=()->{if(epoch==ticket && phase==Phase.TAP)stop("点击超时");};
        main.postDelayed(timeout,3500);
        try{
            GestureDescription one=Touches.build(scan,new Vision.Tile[]{move.tile},width,tempo.press(loop.retried));
            boolean ok=dispatchGesture(one,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch!=ticket || phase!=Phase.TAP)return;
                    phase=Phase.VERIFY;
                    panel.progress(forecast+"\n"+tempo.label()+" · "+move.reason);
                    schedule(tempo.after(move.clears),0);
                }
                @Override public void onCancelled(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch==ticket && phase==Phase.TAP)stop("点击被中断");
                }
            },main);
            if(!ok)stop("系统未执行点击");
        }catch(RuntimeException e){stop("点击不可用");}
    }
}
