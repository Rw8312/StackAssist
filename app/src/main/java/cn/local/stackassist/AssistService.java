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
    private Tempo tempo=new Tempo(Tempo.Mode.STEADY);
    private void loadOptions(){
        android.content.SharedPreferences pref=getSharedPreferences("local",MODE_PRIVATE);
        safe=pref.getBoolean("safe",false);
        tempo=new Tempo(Tempo.Mode.of(pref.getInt("speed",0)));
        // New installs and 3.1 upgrades start with separate, sequenced taps.
        int style=pref.getInt("input32",0);
        sequenceEnabled=style!=2 && tempo.mode!=Tempo.Mode.STEADY;
        multiEnabled=sequenceEnabled && style==1;
    }
    
    private boolean safe, auto, multiEnabled, sequenceEnabled;
    private int inFlight;
    private long seriesStart;
    private MultiTap batch;
    private Vision.Scan recent;
    private Vision.Scan preview, before;
    private Planner.Move pending;
    private enum Phase { IDLE, ARMED, WATCH, INSPECT, READY, CHECK, TAP, SERIES, VERIFY }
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
            if(!start) {stop("进入对局后预览");return true;}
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
        loadOptions();
        phase=Phase.WATCH;loop.reset();reader=null;recent=null;batch=null;
        deadline=SystemClock.uptimeMillis()+(explicit?18000:75000);
        panel.running(tempo.mode.label+" · 等待稳定牌面");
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
        locked=-1;preview=null;pending=null;before=null;reader=null;batch=null;recent=null;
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

    void inspect() {
        clear();
        Rect b=bounds();width=b.width();height=b.height();
        loadOptions();
        if(width>=height){stop("请竖屏打开游戏");return;}
        locked=foreground();
        if(locked<0){stop("请先进入微信游戏");return;}
        phase=Phase.INSPECT;panel.running("正在识别");
        schedule(220,0);
    }
    void confirm(boolean continuous) {
        if(phase!=Phase.READY || preview==null) return;
        main.removeCallbacksAndMessages(null);
        ++epoch; auto=continuous;phase=Phase.CHECK;loop.reset();
        panel.running("正在复核");
        schedule(200,0);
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
                            if(phase!=Phase.INSPECT && SystemClock.uptimeMillis()-start>3500) {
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
            MultiTap.Result status=batch.verify(s,tempo.mode==Tempo.Mode.FAST);
            if(status==MultiTap.Result.WAIT) {
                panel.progress(batch.description()+"\n等待画面稳定");
                schedule(tempo.rescan(s.good(),batch.lastSet && !s.good()),0);
                return;
            }
            if(status==MultiTap.Result.STOP) {stop("牌面与推演不符，已停");return;}
            int done=batch.confirmed();
            steps+=done;
            tempo.verified(SystemClock.uptimeMillis(),status==MultiTap.Result.NEW_LEVEL,done);
            if(status==MultiTap.Result.PARTIAL || status==MultiTap.Result.UNCHANGED) {
                if(!batch.sequential)multiEnabled=false;
                tempo.missed(done==0);
                panel.progress("确认 "+done+" 张 · 调整节奏");
            }
            before=null;pending=null;batch=null;
        } else if(phase==Phase.VERIFY) {
            boolean end=pending.clears && pending.after.isEmpty() && before.board.size()==1;
            boolean quick=auto && tempo.single(pending.clears);
            AutoPlay.Result status=loop.verify(before,pending,s,auto,quick);
            if(status==AutoPlay.Result.WAIT) {
                boolean expected=s.good() && s.controls && pending.accepts(before,s);
                if(!expected && !end && loop.samples==1)tempo.slow();
                if(end || !expected || loop.samples>1)
                    panel.progress(end?"等待下一关":tempo.mode.label+" · 复核牌面");
                int pause=tempo.rescan(expected,end);
                if(s.good() && before.samePosition(s) && tempo.mode!=Tempo.Mode.FAST)pause=Math.max(pause,610);
                schedule(pause,0);return;
            }
            if(status==AutoPlay.Result.STOP) {
                if(pending.clears && pending.after.isEmpty() && before.board.size()==1)
                    stop("未检测到下一关，已停");
                else stop(s.good()?"未能确认变化，已停":s.error);
                return;
            }
            if(status==AutoPlay.Result.RETRY) {
                Planner.Move fresh=Planner.plan(s,safe);
                if(fresh.tile==null || Math.abs(fresh.tile.x-pending.tile.x)>5 ||
                        Math.abs(fresh.tile.y-pending.tile.y)>5) {stop("未确认原位亮牌");return;}
                panel.progress("核对后重试一次");
                tap(s,fresh,null);return;
            }
            steps++;
            tempo.verified(SystemClock.uptimeMillis(),status==AutoPlay.Result.NEW_LEVEL);
            before=null;pending=null;
            if(!auto){stop("单步完成");return;}
        } else if(phase==Phase.CHECK) {
            if(!s.good() || !s.samePosition(preview)){
                if(auto) {
                    phase=Phase.WATCH;loop.reset();deadline=SystemClock.uptimeMillis()+16000;
                    panel.progress("适配新牌面");schedule(650,0);return;
                }
                stop("牌面有变化");return;
            }
        } else if(!s.good()) {stop(s.error);return;}
        if(!s.controls){stop("对局界面不完整");return;}
        Planner.Move move=Planner.plan(s,safe);
        if(phase==Phase.INSPECT) {
            try {
                preview=s;phase=Phase.READY;panel.preview(s,move,width);
                main.postDelayed(()->stop("预览已过期"),30000);
            } catch(RuntimeException e) {stop("预览失败，请重试");}
            return;
        }
        if(phase!=Phase.CHECK && phase!=Phase.VERIFY && phase!=Phase.WATCH) return;
        if(move.tile==null) {
            if(auto && !safe) {
                if(phase!=Phase.WATCH) {deadline=SystemClock.uptimeMillis()+20000;phase=Phase.WATCH;loop.reset();}
                if(SystemClock.uptimeMillis()<deadline) {
                    panel.progress(move.reason);schedule(1100,0);return;
                }
            }
            stop(move.reason);return;
        }
        preview=null;loop.reset();
        MultiTap group=null;
        if(auto && sequenceEnabled && tempo.groupLimit()>0){
            if(multiEnabled)group=MultiTap.propose(s,move,prior);
            else group=LookAhead.plan(s,move,prior,tempo.groupLimit());
        }
        if(group!=null && group.sequential){beginSeries(group);return;}
        tap(s,move,group);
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
        panel.progress(tempo.label()+" · "+steps+" 张\n"+plan.description());
        sendPart(plan,0,epoch,seriesStart);
    }
    private void checkSeries(MultiTap plan,int count,boolean cut){
        if(cut){
            plan.interrupted(count);
            panel.progress("连点中断 · 等待画面稳定");
        }
        phase=Phase.VERIFY;
        schedule(cut?500:tempo.settleSequence(plan.sets==0),0);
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

    // No assumption about the number of delivered fingers, including on cancellation.
    private void verifyInterruptedGroup(){
        multiEnabled=false;tempo.slow();
        phase=Phase.VERIFY;
        panel.progress("手势中断 · 重新核对");
        schedule(550,0);
    }
    private void tap(Vision.Scan scan,Planner.Move move,MultiTap group) {
        if(!scan.good() || !scan.controls || locked<0 || !allowed(scan,move.tile)) {
            stop("位置或窗口不安全");return;
        }
        if(group!=null) {
            for(Vision.Tile t:group.targets)if(!allowed(scan,t)){
                group=null;break;
            }
        }
        if(foreground()!=locked){stop("已离开游戏窗口");return;}
        Vision.Tile[] targets=group==null?new Vision.Tile[]{move.tile}:group.targets;
        int duration=auto?tempo.press(loop.retried):65;
        GestureDescription gesture;
        try {
            gesture=Touches.build(scan,targets,width,group==null?duration:Math.max(48,duration));
        } catch(RuntimeException e){
            if(group!=null){multiEnabled=false;tap(scan,move,null);return;}
            stop("系统不支持手势");return;
        }
        tempo.start(SystemClock.uptimeMillis());
        final int ticket=epoch;
        phase=Phase.TAP;pending=move;before=scan;batch=group;
        Runnable timeout=()->{ if(epoch==ticket && phase==Phase.TAP) stop("点击超时"); };
        main.postDelayed(timeout,3500);
        try {
            boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch!=ticket || phase!=Phase.TAP)return;
                    phase=Phase.VERIFY;
                    boolean multi=batch!=null;
                    String action=multi?(batch.count()==3?"三指同点":"双指同点"):
                            move.reason;
                    panel.progress((auto?tempo.label():"单步")+" · "+steps+" 张\n"+action);
                    int settle=auto?tempo.after(multi || move.clears):(move.clears?800:610);
                    schedule(settle,0);
                }
                @Override public void onCancelled(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch!=ticket || phase!=Phase.TAP)return;
                    if(batch!=null)verifyInterruptedGroup();else stop("点击被中断");
                }
            },main);
            if(!ok){
                main.removeCallbacks(timeout);
                if(batch!=null)verifyInterruptedGroup();else stop("系统未执行点击");
            }
        } catch(RuntimeException e){
            main.removeCallbacks(timeout);
            if(batch!=null)verifyInterruptedGroup();else stop("点击不可用");
        }
    }
}
