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
import java.util.concurrent.RejectedExecutionException;

public final class AssistService extends AccessibilityService {
    static final String WECHAT="com.tencent.mm";
    static AssistService active;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private FloatPanel panel;
    private boolean registered;
    private volatile int epoch, captureSequence;
    private int locked=-1, excluded=-1, width, height, steps;
    private long lastCapture, deadline, verifyUntil;
    private int gestureFailures;
    private final AutoPlay loop=new AutoPlay();
    private int miniId=-1;
    private int toolMask=-1;
    private static final int COVERED=-1, LEFT=-2;
    private static final long COVER_TIMEOUT=45000, CLEAR_INTERVAL=175;
    private long resumeUntil,quietUntil;
    private boolean clearOnce,singleAfterReset;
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
    private enum Phase { IDLE, ARMED, WATCH, TAP, SERIES, VERIFY, PAUSED }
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
        if(panel==null || panel.bar==null || phase==Phase.IDLE)return;
        if(event.getEventType()==AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            // Non-focusable volume panels may be visible only in the window list.
            int mask=AccessibilityEvent.WINDOWS_CHANGE_ADDED | AccessibilityEvent.WINDOWS_CHANGE_FOCUSED
                    | AccessibilityEvent.WINDOWS_CHANGE_ACTIVE | AccessibilityEvent.WINDOWS_CHANGE_BOUNDS;
            if(locked>=0 && (event.getWindowChanges()&mask)!=0)ready();
            return;
        }
        if(event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
        CharSequence pkg=event.getPackageName();
        if(pkg!=null && getPackageName().contentEquals(pkg))return;
        if(pkg==null || !WECHAT.contentEquals(pkg)) {
            // A system window event does not imply an application switch.
            if(locked>=0)interruption();
            return;
        }
        int id=event.getWindowId();
        String name=String.valueOf(event.getClassName()).toLowerCase(Locale.ROOT);
        // No event text, node text or message data is read. Known non-game screens are excluded.
        boolean otherPage=name.contains("gallery") || name.contains("imagepreview") ||
                name.contains("chatting") || name.contains("wallet") || name.contains("payui") ||
                name.contains("launcherui") || name.contains("webviewui") ||
                name.contains("scanner") || name.contains("luckymoney") ||
                name.contains("payment") || name.contains("adlanding");
        if(id<0){
            if(otherPage && locked>=0)stop("微信页面已切换");
            else if(locked>=0)interruption();
            return;
        }
        if(otherPage) {
            excluded=id;miniId=-1;
            if(locked>=0) {
                if(locked==id)stop("微信页面已切换");
                else interruption(); // a separate banner can also be owned by WeChat
            }
            return;
        }
        if(name.contains("appbrand") || name.contains("wagame")) {
            excluded=-1;miniId=id;
        } else if(locked>=0 && (name.contains("dialog") || name.contains("notification") ||
                name.contains("popupwindow"))) {
            interruption();return;
        }
        if(locked!=-1 && (id!=locked || locked==excluded)) {
            // Mini-program splash and gameplay may occupy different Windows.
            if(phase==Phase.WATCH && steps==0 && !singleAfterReset && id==miniId && id>=0
                    && SystemClock.uptimeMillis()<deadline) {
                long until=deadline;
                startWatch(id,false);
                deadline=until;
            } else if(excluded==id || locked==excluded || (id==miniId && id>=0)) {
                stop("微信页面已切换");
            } else interruption();
        }
    }
    @Override public void onInterrupt(){
        if(locked>=0 && auto)interruption();
        else if(phase!=Phase.ARMED)hidePanel();
    }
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
    // Do not reuse callbacks, observations, coordinates or row caches across a gap.
    private void discardFrame() {
        ++epoch;++inFlight;++captureSequence;main.removeCallbacksAndMessages(null);
        Screens discarded=reader;
        batch=null;pending=null;before=null;recent=null;reader=null;forecast="";
        toolMask=-1;rechecks=0;verifyUntil=0;loop.reset();
        // Frames and scratch pixels belong to the worker. Queue their cleanup
        // after any already-running capture instead of racing it on the UI thread.
        if(discarded!=null && !worker.isShutdown()){
            try{worker.execute(discarded::clear);}catch(RejectedExecutionException ignored){}
        }
    }
    private void startWatch(int id,boolean explicit) {
        discardFrame();
        locked=id;auto=true;singleAfterReset=false;resumeUntil=0;
        tempo=new Tempo();
        phase=Phase.WATCH;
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
        discardFrame();
        locked=-1;auto=false;phase=Phase.IDLE;steps=0;gestureFailures=0;singleAfterReset=false;resumeUntil=0;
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
    private boolean coversPlay(Rect area) {
        // Ignore the normal status and navigation strips at the display edges.
        return !area.isEmpty() && area.intersects(0,Math.round(width*.14f),width,height-Math.round(width*.12f));
    }
    @SuppressWarnings("deprecation")
    private int foreground() {
        try {
            if(getSystemService(KeyguardManager.class).isKeyguardLocked() ||
                    !getSystemService(PowerManager.class).isInteractive())return LEFT;
            Rect display=bounds();
            if(display.width()>=display.height() || display.width()!=width || display.height()!=height)return LEFT;
            boolean covered=false;
            Rect area=new Rect();
            for(AccessibilityWindowInfo w:getWindows()) {
                int type=w.getType();
                if(type==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
                w.getBoundsInScreen(area);
                if(type!=AccessibilityWindowInfo.TYPE_APPLICATION) {
                    if(w.isFocused() || type==AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                            coversPlay(area))covered=true;
                    continue;
                }
                if(!w.isFocused()){
                    if(coversPlay(area))covered=true;
                    continue;
                }
                // OEM volume dialogs can be reported as small application windows.
                if(area.width()<width*.97 || area.height()<height*.80)return COVERED;
                AccessibilityNodeInfo root=w.getRoot();
                if(root==null)return COVERED;
                try {
                    CharSequence pkg=root.getPackageName();
                    if(pkg==null || pkg.length()==0)return COVERED;
                    String owner=pkg.toString();
                    if(!WECHAT.equals(owner)) {
                        if("android".equals(owner) || owner.endsWith(".systemui"))return COVERED;
                        return LEFT;
                    }
                    int id=w.getId();
                    if(phase==Phase.ARMED && (String.valueOf(w.getTitle()).contains("羊了个羊") ||
                           String.valueOf(root.getClassName()).toLowerCase(Locale.ROOT).contains("appbrand"))) {
                        miniId=id;excluded=-1;
                    }
                    if(id<0 || id==excluded || (locked>=0 && id!=locked))return LEFT;
                    return covered?COVERED:id;
                } finally {root.recycle();}
            }
        } catch(RuntimeException ignored){ }
        // Missing focus or a temporary null root blocks all capture and input.
        return COVERED;
    }

    private boolean ready(){
        if(locked<0 || !auto)return false;
        int id=foreground();
        if(id==LEFT){hidePanel();return false;}
        if(id!=locked){pauseForCover();return false;}
        return phase!=Phase.PAUSED;
    }
    private void interruption(){
        if(!auto || locked<0)return;
        if(foreground()==LEFT)hidePanel();
        else pauseForCover();
    }
    private void pauseForCover(){
        if(locked<0 || !auto)return;
        long now=SystemClock.uptimeMillis();
        clearOnce=false;
        quietUntil=now+300;
        if(phase==Phase.PAUSED)return;
        discardFrame();
        tempo.cancelTiming();
        phase=Phase.PAUSED;
        // A stream of events must not keep the assistant armed indefinitely.
        if(resumeUntil==0)resumeUntil=now+COVER_TIMEOUT;
        panel.progress("遮挡暂停 · 等待恢复");
        main.postDelayed(this::probeWindow,CLEAR_INTERVAL);
    }
    private void probeWindow(){
        if(phase!=Phase.PAUSED || !auto || locked<0)return;
        long now=SystemClock.uptimeMillis();
        if(now>=resumeUntil){stop("遮挡过久，已停止");return;}
        int id=foreground();
        if(id==LEFT){hidePanel();return;}
        if(id!=locked || now<quietUntil)clearOnce=false;
        else if(!clearOnce)clearOnce=true;
        else {
            // Same window in two consecutive polls. Require two fresh, stable
            // game frames as well, then verify one move before any new series.
            discardFrame();phase=Phase.WATCH;singleAfterReset=true;
            deadline=Math.min(resumeUntil,now+12000);
            panel.progress("已恢复 · 重新识别");
            schedule(0,0);
            return;
        }
        main.postDelayed(this::probeWindow,CLEAR_INTERVAL);
    }

    private void schedule(long ms,int retries) {
        int ticket=epoch,sequence=++captureSequence;
        Phase wanted=phase;
        long delay=tempo.delay(ms,SystemClock.uptimeMillis()-lastCapture);
        main.postDelayed(()->{
            if(epoch==ticket && captureSequence==sequence && wanted==phase &&
                    (phase==Phase.WATCH || phase==Phase.VERIFY))
                capture(ticket,sequence,retries);
        },delay);
    }
    private boolean currentCapture(int ticket,int sequence){
        return ticket==epoch && sequence==captureSequence;
    }
    private void capture(int ticket,int sequence,int retries) {
        if(!ready())return;
        lastCapture=SystemClock.uptimeMillis();
        long start=lastCapture;
        final int sw=width, sh=height;
        if(reader==null)reader=new Screens();
        final Screens source=reader;
        Runnable timeout=()->{if(currentCapture(ticket,sequence))stop("读取超时，请重试");};
        main.postDelayed(timeout,8000);
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult result) {
                    if(!currentCapture(ticket,sequence) || worker.isShutdown()){
                        result.getHardwareBuffer().close();return;
                    }
                    try{
                        worker.execute(()->{
                            // A cover, stop, or new capture may have invalidated
                            // a queued callback before it reached this worker.
                            if(!currentCapture(ticket,sequence)){
                                result.getHardwareBuffer().close();return;
                            }
                            Vision.Scan s; DeepPlan plan=null;
                            try {
                                s=source.consume(result,sw,sh);
                                // Recognition and lookahead are CPU-heavy. Keep
                                // both off the Android event/gesture thread.
                                if(s.good() && s.controls && currentCapture(ticket,sequence))plan=DeepPlan.solve(s);
                            } catch(RuntimeException|OutOfMemoryError e){s=new Vision.Scan().fail("无法读取屏幕");}
                            final Vision.Scan local=s;
                            final DeepPlan prepared=plan;
                            main.post(()->{
                                main.removeCallbacks(timeout);
                                if(!currentCapture(ticket,sequence))return;
                                if(SystemClock.uptimeMillis()-start>1400) {
                                    if(auto && retries<2){schedule(700,retries+1);return;}
                                    stop("画面读取过慢");return;
                                }
                                tempo.captureOk();
                                handlePrepared(local,retries,prepared);
                            });
                        });
                    }catch(RejectedExecutionException e){
                        result.getHardwareBuffer().close();main.removeCallbacks(timeout);
                        if(currentCapture(ticket,sequence))stop("读取服务已关闭");
                    }
                }
                @Override public void onFailure(int code) {
                    main.removeCallbacks(timeout);
                    if(!currentCapture(ticket,sequence) || !ready())return;
                    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retries<3) {
                        tempo.tooSoon();schedule(tempo.gap(),retries+1);
                    } else if(code==ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR && retries<3) {
                        tempo.slow();schedule(850,retries+1);
                    } else stop("系统未允许读取画面");
                }
            });
        } catch(RuntimeException e){stop("系统截屏不可用");}
    }

    // A newly spent tool invalidates prior predictions, even when the
    // card count is unchanged (shuffle) or an animation hides the tray.
    private boolean toolTransition(Vision.Scan s) {
        if(!s.controls)return false;
        if(toolMask<0){
            if(s.good())toolMask=s.spentMask;
            return false;
        }
        int changed=toolMask^s.spentMask;
        if(changed==0)return false;
        discardFrame();
        tempo.cancelTiming();
        phase=Phase.WATCH;singleAfterReset=true;toolMask=s.spentMask;
        long now=SystemClock.uptimeMillis();
        if(resumeUntil==0)resumeUntil=now+COVER_TIMEOUT;
        deadline=Math.min(resumeUntil,now+12000);
        panel.progress(Vision.Scan.toolNames(changed)+"状态变化"+ "\n重新识别牌面");
        // Do not count the transition as a stable sample. A shuffle can
        // briefly leave the old positions visible below the animation.
        schedule((changed&Vision.Scan.SHUFFLE)!=0?820:390,0);
        return true;
    }
    private void handle(Vision.Scan s,int retries){handlePrepared(s,retries,null);}
    private void handlePrepared(Vision.Scan s,int retries,DeepPlan prepared) {
        if((phase!=Phase.WATCH && phase!=Phase.VERIFY) || !ready())return;
        if(phase==Phase.VERIFY && verifyUntil!=0 && SystemClock.uptimeMillis()>=verifyUntil){
            stop("结果核对超时，已停止");return;
        }
        if(singleAfterReset && SystemClock.uptimeMillis()>=resumeUntil){stop("重新确认超时");return;}
        if(toolTransition(s))return;
        Vision.Scan prior=recent;
        recent=s.good() && s.controls?s:null;
        if(phase==Phase.WATCH) {
            loop.observe(s);
            if(!s.good() || !s.controls || !loop.stable()) {
                if(SystemClock.uptimeMillis()>deadline){
                    stop(!s.good()?s.error:!s.controls?"道具栏不完整":"牌面持续变化");return;
                }
                if(s.good() && !s.controls) {
                    deadline=Math.min(deadline,SystemClock.uptimeMillis()+12000);
                    panel.progress("等待道具栏完整显示");
                } else if(s.good()) {
                    panel.progress("亮牌 "+s.board.size()+" 张 · 确认中"+
                            (s.spentMask==0?"":"\n"+s.toolStatus()));
                } else panel.progress(loop.samples<=2?"等候开局或换肤":s.error);
                schedule(!s.good()?660:!s.controls?520:tempo.rescan(true,false),0);return;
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
            if(done>0)gestureFailures=0;
            tempo.verified(SystemClock.uptimeMillis(),status==MultiTap.Result.NEW_LEVEL,done);
            boolean success=status==MultiTap.Result.COMPLETE || status==MultiTap.Result.NEW_LEVEL;
            if(status!=MultiTap.Result.NEW_LEVEL)tempo.groupResult(success,batch.clean(),done==0);
            if(!success)panel.progress("确认 "+done+" 张 · 调整节奏");
            before=null;pending=null;batch=null;
        } else if(phase==Phase.VERIFY) {
            if(pending==null || before==null){stop("核对状态丢失，已停止");return;}
            boolean end=pending.clears && pending.after.isEmpty() && before.board.size()==1;
            boolean quick=auto && !singleAfterReset;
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
                Planner.Move fresh=(prepared==null?DeepPlan.solve(s):prepared).first;
                if(!Execution.credible(s,fresh.tile) || fresh.tile.distance(pending.tile)>16 ||
                        Math.abs(fresh.tile.x-pending.tile.x)>5 ||
                        Math.abs(fresh.tile.y-pending.tile.y)>5) {stop("未确认原位亮牌");return;}
                panel.progress("核对后重试一次");
                tempo.missed(true);tap(s,fresh);return;
            }
            steps++;gestureFailures=0;
            singleAfterReset=false;resumeUntil=0;
            tempo.verified(SystemClock.uptimeMillis(),status==AutoPlay.Result.NEW_LEVEL,1);
            before=null;pending=null;
        } else {return;}
        if(!s.controls || !s.good() || !auto){stop("未确认对局");return;}
        DeepPlan plan=prepared==null?DeepPlan.solve(s):prepared;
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
        MultiTap group=singleAfterReset?null:Execution.prefix(s,plan,prior,tempo);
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
        if(t.y+t.side/2>=scan.rail || t.y<94 || t.x<34 || t.x>Vision.W-34 ||
                !scan.board.contains(t)){stop("位置不安全");return false;}
        float scale=(width-2*scan.inset)/(float)Vision.W;
        float x=scan.inset+t.x*scale, y=t.y*scale;
        if(panel.overlaps(x,y) || obscured(x,y)){pauseForCover();return false;}
        return true;
    }
    private void beginSeries(MultiTap plan){
        if(locked<0 || !plan.start.good() || !plan.start.controls || !auto){
            stop("未确认游戏窗口");return;
        }
        for(Vision.Tile t:plan.targets)if(!allowed(plan.start,t))return;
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
        verifyUntil=SystemClock.uptimeMillis()+(plan.lastSet?28000:18000);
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
        if(!ready() || !allowed(plan.start,tile))return;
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

    private void recoverGesture(String message){
        if(++gestureFailures>2){stop(message);return;}
        // A gesture may have reached the system even if the callback failed.
        // Never replay this coordinate blindly: require a fresh stable board.
        tempo.missed(true);pauseForCover();
    }
    private void tap(Vision.Scan scan,Planner.Move move) {
        if(!Execution.credible(scan,move.tile)){stop("位置不安全");return;}
        if(!ready() || !allowed(scan,move.tile))return;
        final int ticket=epoch;
        phase=Phase.TAP;pending=move;before=scan;batch=null;
        tempo.start(SystemClock.uptimeMillis());
        Runnable timeout=()->{if(epoch==ticket && phase==Phase.TAP)recoverGesture("重复点击超时");};
        main.postDelayed(timeout,3500);
        try{
            GestureDescription one=Touches.build(scan,new Vision.Tile[]{move.tile},width,tempo.press(loop.retried));
            boolean ok=dispatchGesture(one,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch!=ticket || phase!=Phase.TAP)return;
                    phase=Phase.VERIFY;
                    verifyUntil=SystemClock.uptimeMillis()+
                            (move.clears && move.after.isEmpty() && scan.board.size()==1?28000:18000);
                    panel.progress(forecast+"\n"+tempo.label()+" · "+move.reason);
                    schedule(tempo.after(move.clears),0);
                }
                @Override public void onCancelled(GestureDescription g){
                    main.removeCallbacks(timeout);
                    if(epoch==ticket && phase==Phase.TAP)recoverGesture("重复点击中断");
                }
            },main);
            if(!ok && epoch==ticket && phase==Phase.TAP)recoverGesture("系统反复拒绝点击");
        }catch(RuntimeException e){if(epoch==ticket && phase==Phase.TAP)recoverGesture("点击持续不可用");}
    }
}
