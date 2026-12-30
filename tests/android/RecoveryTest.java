package cn.local.stackassist;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.Executor;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAccessibilityService;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Simulates windows and captures using the actual service, handler and gesture objects. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="zh-rCN-port",shadows={RecoveryTest.DisplayHost.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecoveryTest {
    @Implements(AccessibilityService.class)
    public static class DisplayHost extends ShadowAccessibilityService {
        static int requests;
        static AccessibilityService.TakeScreenshotCallback last;
        @Implementation protected void takeScreenshot(int display, Executor executor, AccessibilityService.TakeScreenshotCallback cb) {
            requests++;last=cb;
        }
    }
    ServiceTest h;
    @Before public void create()throws Exception{
        h=new ServiceTest();h.setup(0,0);DisplayHost.requests=0;DisplayHost.last=null;
    }
    @After public void destroy(){DisplayHost.last=null;if(h!=null)h.clean();}
    private void phase(String expected)throws Exception{assertEquals(expected,h.field("phase").toString());}
    private FloatPanel panel()throws Exception{return (FloatPanel)h.field("panel");}
    private void interrupt(String owner,String name,int id){
        AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(owner);e.setClassName(name);e.setWindowId(id);h.service.onAccessibilityEvent(e);
    }
    private void added(){
        AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED);
        e.setWindowChanges(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
        h.service.onAccessibilityEvent(e);
    }
    private AccessibilityWindowInfo window(int id,int type,boolean focus,Rect area){
        AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();
        shadowOf(w).setId(id);shadowOf(w).setType(type);
        shadowOf(w).setFocused(focus);shadowOf(w).setActive(focus);
        shadowOf(w).setBoundsInScreen(area);
        return w;
    }
    private AccessibilityWindowInfo game(int id,boolean focus){
        AccessibilityWindowInfo w=window(id,AccessibilityWindowInfo.TYPE_APPLICATION,focus,new Rect(0,0,1080,2220));
        AccessibilityNodeInfo root=AccessibilityNodeInfo.obtain();
        root.setPackageName(AssistService.WECHAT);root.setClassName("AppBrandUI");
        shadowOf(w).setRoot(root);
        return w;
    }
    private void cover(boolean focus,Rect bounds) {
        h.shadow.setWindows(Arrays.asList(window(31,AccessibilityWindowInfo.TYPE_SYSTEM,focus,bounds),game(8,!focus)));
    }
    private void restored()throws Exception{
        h.setWindow(AssistService.WECHAT);h.waitMs(850);phase("WATCH");
        assertEquals(0,((AutoPlay)h.field("loop")).samples);
    }
    @Test public void volumeBetweenTwoTapsDiscardsTheTail()throws Exception{
        h.send(0,true);h.send(0,true);h.expect(1,1);assertEquals(1,h.gestures());
        cover(false,new Rect(920,360,1080,1520));
        interrupt("com.android.systemui","VolumeDialog",31);
        phase("PAUSED");assertNotNull(panel().bar);assertNull(h.field("batch"));assertNull(h.field("recent"));
        h.waitMs(1700);assertEquals(1,h.gestures());assertEquals(0,DisplayHost.requests);
        restored();assertEquals(1,DisplayHost.requests);
        h.send(1,true);assertEquals(1,h.gestures());
        h.send(1,true);phase("TAP");assertEquals(2,h.gestures());
        Planner.Move m=(Planner.Move)h.field("pending");
        assertTrue(m.tile.x!=300 || m.tile.y!=350);
        h.expect(2,1);h.send(2,true);phase("VERIFY");
        h.send(2,true);assertEquals(1,h.field("steps"));
    }
    @Test public void focusedNotificationWhileGesturePending()throws Exception{
        h.send(0,true);h.send(0,true);
        ShadowAccessibilityService.GestureDispatch old=h.shadow.getGesturesDispatched().get(0);
        cover(true,new Rect(30,35,1050,390));added();phase("PAUSED");
        h.waitMs(1200);assertEquals(0,DisplayHost.requests);
        restored();h.send(4,true);h.send(4,true);
        phase("TAP");assertEquals(2,h.gestures());
        old.callback().onCompleted(old.description());old.callback().onCancelled(old.description());
        h.waitMs(300);phase("TAP");assertEquals(2,h.gestures());
        assertEquals(0,h.field("steps"));
    }
    @Test public void volumeWithoutWindowEventStopsAtDispatchGuard()throws Exception{
        h.send(0);h.send(0);h.expect(1,1);
        cover(false,new Rect(915,465,1070,1420));h.waitMs(500);
        phase("PAUSED");assertEquals(1,h.gestures());assertEquals(0,DisplayHost.requests);
        restored();assertEquals(1,h.gestures());
    }
    @Test public void delayedScreenshotCallbackIsIgnored()throws Exception{
        h.send(0,true);h.waitMs(400);
        assertEquals(1,DisplayHost.requests);
        AccessibilityService.TakeScreenshotCallback old=DisplayHost.last;
        interrupt("com.android.systemui","NotificationShade",31);
        phase("PAUSED");h.waitMs(150);assertEquals(1,DisplayHost.requests);
        restored();
        old.onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS);
        phase("WATCH");assertEquals(0,h.gestures());
        h.send(3,true);assertEquals(0,h.gestures());
        h.send(3,true);phase("TAP");assertEquals(1,h.gestures());
    }
    @Test public void transientLossOfAllWindowsAndRepeatedInterrupts()throws Exception{
        h.send(0);h.shadow.setWindows(Collections.emptyList());
        h.waitMs(440);phase("PAUSED");
        h.service.onInterrupt();h.waitMs(240);h.service.onInterrupt();
        h.setWindow(AssistService.WECHAT);h.waitMs(260);phase("PAUSED");
        assertEquals(0,DisplayHost.requests);h.waitMs(550);
        phase("WATCH");assertEquals(1,DisplayHost.requests);
        h.send(0);assertEquals(0,h.gestures());
        h.send(0);phase("TAP");assertEquals(1,h.gestures());
    }
    @Test public void realChatOrOtherAppDoesNotResume()throws Exception{
        h.service.onInterrupt();phase("PAUSED");
        h.setWindow("other.app");h.waitMs(300);phase("IDLE");
        h.setWindow(AssistService.WECHAT);h.waitMs(1500);assertEquals(0,h.gestures());
        assertTrue(h.service.showPanel(true));h.service.direct();
        interrupt(AssistService.WECHAT,"ChattingUI",8);phase("IDLE");
        h.waitMs(800);assertEquals(0,DisplayHost.requests);
    }
    @Test public void differentWindowIdIsNotTheSameGame()throws Exception{
        h.service.onInterrupt();phase("PAUSED");
        h.shadow.setWindows(Collections.singletonList(game(12,true)));
        h.waitMs(900);phase("IDLE");assertEquals(0,DisplayHost.requests);
    }
    @Test public void userStopDuringCoverNeverRestarts()throws Exception{
        interrupt("com.android.systemui","VolumeDialog",31);phase("PAUSED");
        assertTrue(StartTest.find(panel().bar,"停止").performClick());h.waitMs(5000);
        phase("IDLE");assertEquals(0,h.gestures());assertEquals(0,DisplayHost.requests);
    }
    @Test public void timeoutCannotBeExtendedBySystemEvents()throws Exception{
        cover(true,new Rect(0,0,1080,2220));h.service.onInterrupt();
        for(int i=0;i<9;i++){h.waitMs(4900);h.service.onInterrupt();}
        h.waitMs(1300);phase("IDLE");assertEquals(0,DisplayHost.requests);
        assertEquals("遮挡过久，已停止",panel().label.getText().toString());
    }
    @Test public void normalStatusBarDoesNotBlock()throws Exception{
        cover(false,new Rect(0,0,1080,96));added();h.send(0);h.send(0);
        assertEquals(1,h.gestures());phase("SERIES");
    }
    @Test public void incompleteToolbarShowsReasonAndStops()throws Exception{
        Vision.Scan incomplete=new Vision.Scan();
        for(int i=0;i<2;i++)h.handle.invoke(h.service,incomplete,0);
        assertTrue(panel().label.getText().toString().contains("道具栏"));
        assertEquals(0,h.gestures());
        java.lang.reflect.Field limit=AssistService.class.getDeclaredField("deadline");
        limit.setAccessible(true);limit.setLong(h.service,0);
        h.handle.invoke(h.service,incomplete,0);phase("IDLE");assertEquals("道具栏不完整",panel().label.getText().toString());
    }
    @Test public void separateWechatBannerIsNotAChatSwitch()throws Exception{
        AccessibilityWindowInfo banner=window(23,AccessibilityWindowInfo.TYPE_APPLICATION,true,new Rect(10,70,1000,320));
        h.shadow.setWindows(Arrays.asList(banner,game(8,false)));
        interrupt(AssistService.WECHAT,"ChattingNotification",23);phase("PAUSED");
        h.waitMs(600);assertEquals(0,DisplayHost.requests);
        restored();assertEquals(1,DisplayHost.requests);assertEquals(0,h.gestures());
    }
    @Test public void screenOffCancelsTheResumeTimer()throws Exception{
        h.service.onInterrupt();phase("PAUSED");
        ((android.content.BroadcastReceiver)h.field("screen")).onReceive(h.service,
                new android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF));
        h.waitMs(1200);phase("IDLE");assertNull(panel().bar);
        assertEquals(0,DisplayHost.requests);assertEquals(0,h.gestures());
    }
    @Test public void cancellationOrCoverDuringVerifyDoesNotRetryOldTile()throws Exception{
        h.send(4,true);h.send(4,true);phase("SERIES");
        h.expect(1,1);h.waitMs(100);h.expect(2,1);phase("VERIFY");
        h.service.onInterrupt();phase("PAUSED");restored();
        h.send(6,true);assertEquals(2,h.gestures());
        h.send(6,true);assertEquals(3,h.gestures());phase("TAP");
        ShadowAccessibilityService.GestureDispatch tap=h.shadow.getGesturesDispatched().get(2);
        tap.callback().onCancelled(tap.description());phase("PAUSED");
        tap.callback().onCompleted(tap.description());
        restored();h.send(3,true);assertEquals(3,h.gestures());
        h.send(3,true);assertEquals(4,h.gestures());phase("TAP");
        assertEquals(490,((Planner.Move)h.field("pending")).tile.y);
    }
    @Test public void reopenMidGameAndResumeOnActualFrame()throws Exception{
        String path=System.getenv("STACK_RESUME_SCREEN");
        Assume.assumeTrue(path!=null);
        byte[] png=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path));
        Bitmap input=BitmapFactory.decodeByteArray(png,0,png.length);assertNotNull(input);
        Bitmap image=Screens.normalize(input);input.recycle();
        try{
            h.service.hidePanel();assertTrue(h.service.showPanel(true));
            h.shadow.setWindows(Collections.singletonList(game(8,true)));
            h.waitMs(900);phase("WATCH");assertEquals(1,DisplayHost.requests);
            for(int i=0;i<2;i++){
                if(i==1){h.service.onInterrupt();phase("PAUSED");restored();}
                Vision.Scan s=Screens.read(image);
                System.out.println("Android native normalize "+image.getWidth()+"x"+image.getHeight()+" rail="+s.rail+" err="+s.error+" controls="+s.controls+" spent="+s.spentMask+" x="+s.board.size()+" y="+s.rack.size()+" P="+Integer.toHexString(image.getPixel(70,1280))+" G="+Integer.toHexString(image.getPixel(100,345)));
                assertTrue(s.error,s.good());assertTrue("toolbar",s.controls);assertEquals(1,s.spentMask);
                assertEquals(11,s.board.size());assertEquals(4,s.rack.size());
                h.handle.invoke(h.service,s,0);assertEquals(i,h.gestures());
                h.handle.invoke(h.service,Screens.read(image),0);phase("TAP");assertEquals(i+1,h.gestures());
                GestureDescription g=h.shadow.getGesturesDispatched().get(i).description();
                GestureDescription.TouchPoint p=GestureDescription.MotionEventGenerator.getGestureStepsFromGestureDescription(g,8).get(0).touchPoints[0];
                assertEquals(444*1.8,p.mX,6);assertEquals(792*1.8,p.mY,6);
            }
            System.out.println("Original mid-game frame: reopen and recovery both dispatch one carrot after two observations.");
        } finally {image.recycle();}
    }
    private void toolFrame(int mask,int y,boolean pair)throws Exception{
        Vision.Scan s=new Vision.Scan();
        s.rail=900;s.h=1200;s.controls=true;s.spentMask=mask;s.groups=2;
        for(int j=0;j<3;j++){
            Vision.Tile t=new Vision.Tile(195+j*105,y,72,.98,new int[]{68});
            t.group=1;
            if(pair && j!=1)s.rack.add(t);else s.board.add(t);
        }
        Vision.Tile other=new Vision.Tile(300,720,72,.98,new int[]{168});
        other.group=2;s.board.add(other);
        h.handle.invoke(h.service,s,0);
    }
    @Test public void everyInitialToolStateCanStart()throws Exception{
        for(int state=0;state<8;state++){
            h.service.direct();int n=h.gestures();
            toolFrame(state,363,true);assertEquals(n,h.gestures());
            toolFrame(state,363,true);phase("TAP");assertEquals(n+1,h.gestures());
            assertEquals(363,((Planner.Move)h.field("pending")).tile.y);
        }
    }
    @Test public void everyNewToolCombinationInterruptsStaleVerification()throws Exception{
        int transitions=0;
        for(int from=0;from<8;from++)for(int to=0;to<8;to++) {
            if(from==to || (to&from)!=from)continue;
            h.service.direct();int n=h.gestures();
            toolFrame(from,340,true);toolFrame(from,340,true);
            phase("TAP");h.expect(n+1,1);phase("VERIFY");
            toolFrame(to,340,false);
            phase("WATCH");assertNull(h.field("pending"));assertNull(h.field("reader"));
            assertNull(h.field("recent"));assertEquals(0,((AutoPlay)h.field("loop")).samples);
            assertTrue(panel().label.getText().toString().contains(Vision.Scan.toolNames(to^from)));
            toolFrame(to,531,false);assertEquals(n+1,h.gestures());
            toolFrame(to,531,false);phase("TAP");assertEquals(n+2,h.gestures());
            assertEquals(531,((Planner.Move)h.field("pending")).tile.y);
            assertEquals(0,h.field("steps"));transitions++;
        }
        assertEquals(19,transitions);
        System.out.println("19 tool transitions: old pending move discarded, first move replanned.");
    }
    @Test public void shuffleDuringSeriesResultDropsTheOldTargets()throws Exception{
        h.send(4,true);h.send(4,true);phase("SERIES");
        h.expect(1,1);h.waitMs(95);h.expect(2,1);phase("VERIFY");
        toolFrame(Vision.Scan.SHUFFLE,350,false);
        phase("WATCH");assertNull(h.field("batch"));assertEquals(0,h.field("steps"));
        h.waitMs(819);assertEquals(0,DisplayHost.requests);
        h.waitMs(1);assertEquals(1,DisplayHost.requests);
        toolFrame(4,460,false);toolFrame(4,515,false);assertEquals(2,h.gestures());
        toolFrame(4,515,false);phase("TAP");assertEquals(3,h.gestures());
        assertEquals(515,((Planner.Move)h.field("pending")).tile.y);
    }
    @Test public void unconfirmedToolbarNeverDispatchesAndLevelCanReset()throws Exception{
        // Test toolbar changes in an identified game, not the deliberately
        // four-attempt unknown-root proof. The other tests exercise that bound.
        h.shadow.setWindows(Collections.singletonList(game(8,true)));h.service.direct();
        toolFrame(7,340,true);
        Vision.Scan unknown=new Vision.Scan();unknown.controls=false;
        h.handle.invoke(h.service,unknown,0);
        assertEquals(7,h.field("toolMask"));assertEquals(0,h.gestures());
        toolFrame(0,340,true);
        toolFrame(0,540,true);assertEquals(0,h.gestures());
        toolFrame(0,540,true);assertEquals(1,h.gestures());
        assertEquals(540,((Planner.Move)h.field("pending")).tile.y);
    }
    @Test public void allSpentOnSuppliedMidgameAfterInterruption()throws Exception{
        String path=System.getenv("STACK_RESUME_SCREEN");Assume.assumeTrue(path!=null);
        byte[] png=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path));
        Bitmap input=BitmapFactory.decodeByteArray(png,0,png.length);
        Bitmap norm=Screens.normalize(input);input.recycle();
        int[] raw=new int[Vision.W*norm.getHeight()];
        norm.getPixels(raw,0,Vision.W,0,0,Vision.W,norm.getHeight());norm.recycle();
        int rail=Vision.read(raw,raw.length/Vision.W).rail;
        for(int mask:new int[]{1,3,5,7}){
            int[] copy=raw.clone();
            for(int j=1;j<=2;j++)if((mask&1<<j)!=0)
                for(int y=rail+143;y<Math.min(copy.length/Vision.W,rail+250);y++)
                    for(int x=56+184*j;x<=176+184*j;x++){
                        int k=y*Vision.W+x;copy[k]=0xff000000|((copy[k]&0xfefefe)>>>1);
                    }
            h.service.direct();h.service.onInterrupt();phase("PAUSED");
            restored();int n=h.gestures();
            Vision.Frames stream=new Vision.Frames();
            for(int i=0;i<2;i++){
                Vision.Scan s=stream.read(copy,copy.length/Vision.W);
                assertTrue(s.good() && s.controls);assertEquals(mask,s.spentMask);
                assertEquals(11,s.board.size());assertEquals(4,s.rack.size());
                h.handle.invoke(h.service,s,0);assertEquals(n+i,h.gestures());
            }
            phase("TAP");
            Vision.Tile t=((Planner.Move)h.field("pending")).tile;
            assertEquals(444,t.x,5);assertEquals(792,t.y,5);
        }
    }
    @Test public void supersededCaptureScheduleDispatchesOnlyTheLatestRequest()throws Exception{
        Vision.Scan unknown=new Vision.Scan().fail("synthetic incomplete frame");
        h.handle.invoke(h.service,unknown,0);
        h.handle.invoke(h.service,unknown,0);
        h.waitMs(900);
        assertEquals(1,DisplayHost.requests);
        phase("WATCH");
        assertEquals(0,h.gestures());
    }
    @Test public void expiredVerificationStopsEvenWithAValidFrame()throws Exception{
        toolFrame(0,340,true);
        toolFrame(0,340,true);
        phase("TAP");
        h.expect(1,1);phase("VERIFY");
        java.lang.reflect.Field expires=AssistService.class.getDeclaredField("verifyUntil");
        expires.setAccessible(true);
        expires.setLong(h.service,android.os.SystemClock.uptimeMillis()-1);
        toolFrame(0,340,true);
        phase("IDLE");
        assertEquals(1,h.gestures());
        assertTrue(panel().label.getText().toString().contains("结果核对超时"));
    }

}
