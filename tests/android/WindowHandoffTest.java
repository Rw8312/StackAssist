package cn.local.stackassist;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.Arrays;
import java.util.Collections;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAccessibilityService;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Independent host regression for the reported post-first-touch stall and warm launch.
 * Only logical synthetic boards and window metadata; no user data, game art or real service.
 * The host simulates Android window snapshots, not the target OEM's implementation. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="zh-rCN-port",shadows={RecoveryTest.DisplayHost.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WindowHandoffTest {
    ServiceTest h;
    @Before public void setup()throws Exception{h=new ServiceTest();h.setup(0,0);resetRequests();}
    @After public void teardown(){if(h!=null)h.clean();resetRequests();}
    void resetRequests(){RecoveryTest.DisplayHost.requests=0;RecoveryTest.DisplayHost.last=null;}
    void phase(String expected)throws Exception{assertEquals(expected,h.field("phase").toString());}
    FloatPanel panel()throws Exception{return (FloatPanel)h.field("panel");}
    Rect screen(){return h.service.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();}
    AccessibilityWindowInfo window(int id,int type,boolean focus,String pkg,String cls,String title,Rect area){
        AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();
        shadowOf(w).setId(id);shadowOf(w).setType(type);shadowOf(w).setFocused(focus);shadowOf(w).setActive(focus);
        shadowOf(w).setBoundsInScreen(area);if(title!=null)shadowOf(w).setTitle(title);
        if(pkg!=null){AccessibilityNodeInfo r=AccessibilityNodeInfo.obtain();r.setPackageName(pkg);if(cls!=null)r.setClassName(cls);shadowOf(w).setRoot(r);}
        return w;
    }
    AccessibilityWindowInfo game(String pkg,String cls,String title,boolean focus){return window(8,AccessibilityWindowInfo.TYPE_APPLICATION,focus,pkg,cls,title,screen());}
    void event(String pkg,String cls,int window){
        AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        e.setPackageName(pkg);e.setClassName(cls);e.setWindowId(window);h.service.onAccessibilityEvent(e);
    }
    void changed(int bits){AccessibilityEvent e=AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED);e.setWindowChanges(bits);h.service.onAccessibilityEvent(e);}
    void startSeries()throws Exception{h.send(0,true);h.send(0,true);phase("SERIES");assertEquals(1,h.gestures());}
    void stopThenFreshWatch()throws Exception{h.service.hidePanel();resetRequests();phase("IDLE");}

    @Test public void ownOverlayCoarselyReportedAsFullScreenDoesNotBlockNextTap()throws Exception{
        startSeries();h.expect(1,1);
        // The helper physically occupies only a small top banner, but an OEM may
        // report its accessibility-overlay container as screen-sized.
        AccessibilityWindowInfo own=window(91,AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,false,
            h.service.getPackageName(),"android.widget.LinearLayout","叠牌助手 4.0",screen());
        h.shadow.setWindows(Arrays.asList(own,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(100);assertEquals("nonintersecting own panel must not be treated as foreign full-screen cover",2,h.gestures());phase("SERIES");
    }
    @Test public void foreignAccessibilityOverlayStillBlocks()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo foreign=window(91,AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,false,
            "other.assistant","android.widget.LinearLayout","Foreign overlay",screen());
        h.shadow.setWindows(Arrays.asList(foreign,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(100);assertEquals(1,h.gestures());phase("PAUSED");
    }
    @Test public void genericUnrelatedEventsDoNotCreatePermanentPause()throws Exception{
        startSeries();h.expect(1,1);
        // Input window still foreground and unobscured; unrelated accessibility
        // focus events repeatedly arrive from another window that is no longer shown.
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        for(int n=0;n<7;n++){event("com.android.systemui","android.view.View",71);h.waitMs(160);}
        assertTrue("A stale generic event must not keep extending a no-cover pause forever",h.gestures()>1 || !"PAUSED".equals(h.field("phase").toString()));
    }
    @Test public void UnknownRootCannotDispatchUntilKnownWindowRestored()throws Exception{
        startSeries();h.expect(1,1);
        h.shadow.setWindows(Collections.singletonList(game(null,null,null,true)));h.waitMs(100);phase("PAUSED");
        h.waitMs(900);assertEquals(1,h.gestures());assertEquals(0,RecoveryTest.DisplayHost.requests);
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(900);phase("WATCH");assertEquals(1,RecoveryTest.DisplayHost.requests);assertEquals(1,h.gestures());
        h.send(1,true);assertEquals(1,h.gestures());h.send(1,true);assertEquals(2,h.gestures());
    }
    @Test public void RealVolumeCoverCannotDispatchAfterFirstTouch()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo volume=window(31,AccessibilityWindowInfo.TYPE_SYSTEM,true,"com.android.systemui","VolumeDialog",null,new Rect(900,350,1080,1520));
        h.shadow.setWindows(Arrays.asList(volume,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",false)));
        event("com.android.systemui","VolumeDialog",31);h.waitMs(1500);assertEquals(1,h.gestures());phase("PAUSED");
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(900);phase("WATCH");assertEquals(1,RecoveryTest.DisplayHost.requests);
        h.send(1,true);assertEquals(1,h.gestures());h.send(1,true);assertEquals(2,h.gestures());
    }
    @Test public void RealChatSwitchNoResumeOrNewTouches()throws Exception{
        startSeries();h.expect(1,1);
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"ChattingUI",null,true)));
        event(AssistService.WECHAT,"ChattingUI",8);h.waitMs(1000);phase("IDLE");assertEquals(1,h.gestures());
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));h.waitMs(1500);assertEquals(1,h.gestures());
    }
    @Test public void ScreenOffEndsOldSequence()throws Exception{
        startSeries();h.expect(1,1);
        ((android.content.BroadcastReceiver)h.field("screen")).onReceive(h.service,new Intent(Intent.ACTION_SCREEN_OFF));
        h.waitMs(1500);phase("IDLE");assertEquals(1,h.gestures());assertNull(panel().bar);
    }
    @Test public void PreopenedNamedGameStartsWithoutReentryEvent()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        assertTrue(h.service.showPanel(true));h.waitMs(1100);phase("WATCH");assertTrue(RecoveryTest.DisplayHost.requests>0);assertEquals(0,h.gestures());
        h.send(0,true);assertEquals(0,h.gestures());h.send(0,true);assertEquals(1,h.gestures());
    }
    @Test public void PreviouslyIdentifiedGameSurvivesHelperHandoffWithGenericRoot()throws Exception{
        stopThenFreshWatch();
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        event(AssistService.WECHAT,"AppBrandUI",8);
        h.shadow.setWindows(Collections.singletonList(game(h.service.getPackageName(),"MainActivity",null,true)));
        event(h.service.getPackageName(),"MainActivity",11);
        assertTrue(h.service.showPanel(true));
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"android.widget.FrameLayout","微信",true)));
        h.waitMs(1700);phase("WATCH");assertTrue(RecoveryTest.DisplayHost.requests>0);assertEquals(0,h.gestures());
    }
    @Test public void UnrecognizedChatCannotStartByWarmLaunch()throws Exception{
        stopThenFreshWatch();
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"ChattingUI","微信",true)));
        event(AssistService.WECHAT,"ChattingUI",8);assertTrue(h.service.showPanel(true));h.waitMs(1500);
        assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());assertNotEquals("WATCH",h.field("phase").toString());
    }
    static final String DOUYIN="com.ss.android.ugc.aweme";
    boolean arm(String host,boolean existing)throws Exception{
        java.lang.reflect.Method m=AssistService.class.getDeclaredMethod("showPanel",boolean.class,String.class,boolean.class);
        m.setAccessible(true);return (Boolean)m.invoke(h.service,true,host,existing);
    }
    @Test public void douyinNamedGameStartsAfterHostSelection()throws Exception{
        stopThenFreshWatch();
        h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"com.ss.android.ugc.aweme.minigame.MiniGameActivity","羊了个羊",true)));
        assertTrue(arm(DOUYIN,false));h.waitMs(1200);phase("WATCH");assertTrue(RecoveryTest.DisplayHost.requests>0);assertEquals(0,h.gestures());
        h.send(0,true);assertEquals(0,h.gestures());h.send(0,true);assertEquals(1,h.gestures());
    }
    @Test public void hostSelectionCannotDispatchToOtherPackage()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"MiniGameActivity","羊了个羊",true)));
        event(DOUYIN,"MiniGameActivity",8);assertTrue(arm(AssistService.WECHAT,false));h.waitMs(1500);
        assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());assertNotEquals("WATCH",h.field("phase").toString());
    }
    @Test public void explicitExistingRouteMayProofGenericGameButNeverTapWithoutValidImage()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"android.widget.FrameLayout","抖音",true)));
        assertTrue(arm(DOUYIN,false));h.waitMs(1200);assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());
        h.service.hidePanel();resetRequests();assertTrue(arm(DOUYIN,true));h.waitMs(1200);
        assertTrue("return-existing explicitly permits bounded visual validation",RecoveryTest.DisplayHost.requests>0);
        Vision.Scan unreadable=new Vision.Scan().fail("fixture is not a game");h.handle.invoke(h.service,unreadable,0);h.handle.invoke(h.service,unreadable,0);assertEquals(0,h.gestures());
    }
    @Test public void knownNonGameDouyinFeedDoesNotCaptureEvenWhenExistingSelected()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"com.ss.android.ugc.aweme.main.MainActivity","抖音",true)));
        event(DOUYIN,"com.ss.android.ugc.aweme.main.MainActivity",8);assertTrue(arm(DOUYIN,true));h.waitMs(1200);
        assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());
    }
    @Test public void douyinCoverAndRecoverUsesFreshProof()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"MiniGameActivity","羊了个羊",true)));
        assertTrue(arm(DOUYIN,false));h.waitMs(1200);phase("WATCH");startSeries();h.expect(1,1);int before=RecoveryTest.DisplayHost.requests;
        AccessibilityWindowInfo notification=window(31,AccessibilityWindowInfo.TYPE_SYSTEM,true,"com.android.systemui","NotificationShade",null,screen());
        h.shadow.setWindows(Arrays.asList(notification,game(DOUYIN,"MiniGameActivity","羊了个羊",false)));
        event("com.android.systemui","NotificationShade",31);h.waitMs(1000);phase("PAUSED");assertEquals(1,h.gestures());assertEquals(before,RecoveryTest.DisplayHost.requests);
        h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"MiniGameActivity","羊了个羊",true)));h.waitMs(1000);phase("WATCH");
        assertTrue(RecoveryTest.DisplayHost.requests>before);h.send(1,true);assertEquals(1,h.gestures());h.send(1,true);assertEquals(2,h.gestures());
    }
    @Test public void actualOtherFocusedApplicationCannotRecoverOldPlan()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo other=window(52,AccessibilityWindowInfo.TYPE_APPLICATION,true,"other.app","MainActivity",null,screen());
        h.shadow.setWindows(Arrays.asList(other,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",false)));
        event("other.app","MainActivity",52);h.waitMs(1000);phase("IDLE");assertEquals(1,h.gestures());
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));h.waitMs(1000);assertEquals(1,h.gestures());
    }

    @Test public void persistentNonfocusablePeripheralHandleDoesNotBlockSafeInteriorTap()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo edge=window(92,AccessibilityWindowInfo.TYPE_SYSTEM,false,"com.android.systemui","EdgeHandle",null,new Rect(1072,500,1080,1700));
        h.shadow.setWindows(Arrays.asList(edge,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(100);assertEquals(2,h.gestures());phase("SERIES");
    }
    @Test public void knownExactOwnOverlayReportedAsNonfocusableApplicationCanBeDisambiguated()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo own=window(91,AccessibilityWindowInfo.TYPE_APPLICATION,false,h.service.getPackageName(),"android.widget.LinearLayout","叠牌助手 4.1",screen());
        h.shadow.setWindows(Arrays.asList(own,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(100);assertEquals(2,h.gestures());phase("SERIES");
    }
    @Test public void helperActivityFocusedIsNotItsOwnOverlay()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo main=window(91,AccessibilityWindowInfo.TYPE_APPLICATION,true,h.service.getPackageName(),"cn.local.stackassist.MainActivity","叠牌助手 4.1",screen());
        h.shadow.setWindows(Arrays.asList(main,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",false)));
        event(h.service.getPackageName(),"cn.local.stackassist.MainActivity",91);h.waitMs(150);assertEquals(1,h.gestures());assertNotEquals("SERIES",h.field("phase").toString());
    }
    @Test public void staleKnownGameMarkerMustNotOverrideCurrentSensitivePage()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));event(AssistService.WECHAT,"AppBrandUI",8);
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"ChattingUI","微信",true)));
        assertTrue(h.service.showPanel(true));h.waitMs(1200);assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());assertNotEquals("WATCH",h.field("phase").toString());
    }

    @Test public void unknownFullscreenAccessibilityOverlayMustNotBeAssumedOwn()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo unknown=window(91,AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,false,null,null,null,screen());
        h.shadow.setWindows(Arrays.asList(unknown,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(150);assertEquals(1,h.gestures());phase("PAUSED");
    }

    @Test public void foreignOverlayWithIdenticalTitleStillBlocks()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo fake=window(91,AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,false,"foreign.package","ForeignOverlay","叠牌助手 4.1",screen());
        h.shadow.setWindows(Arrays.asList(fake,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(150);assertEquals(1,h.gestures());phase("PAUSED");
    }
    @Test public void staleTransientEventsWhilePausedDoNotResetQuietTimer()throws Exception{
        startSeries();h.expect(1,1);h.service.onInterrupt();phase("PAUSED");
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        for(int n=0;n<3;n++){event("com.android.systemui","VolumeDialog",71);h.waitMs(150);}
        h.waitMs(350);phase("WATCH");assertEquals(1,RecoveryTest.DisplayHost.requests);assertEquals(1,h.gestures());
    }

    @Test public void ownKnownTypeSystemMisreportedBoundsDoNotBlockInterior()throws Exception{
        startSeries();h.expect(1,1);
        AccessibilityWindowInfo own=window(91,AccessibilityWindowInfo.TYPE_SYSTEM,false,h.service.getPackageName(),"FloatPanel",null,new Rect(200,100,880,240));
        h.shadow.setWindows(Arrays.asList(own,game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.waitMs(100);assertEquals(2,h.gestures());phase("SERIES");
    }
    @Test public void staleExcludedIdCannotPoisonLiveGameEvidence()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"ChattingUI","微信",true)));
        assertTrue(h.service.showPanel(true));event(AssistService.WECHAT,"ChattingUI",8);
        h.shadow.setWindows(Collections.singletonList(game(AssistService.WECHAT,"AppBrandUI","羊了个羊",true)));
        h.service.direct();phase("WATCH");h.waitMs(900);assertTrue(RecoveryTest.DisplayHost.requests>0);assertEquals(0,h.gestures());
    }

    @Test public void launchButtonsUseExactHostAndExistingAvoidsRelaunch()throws Exception{
        org.robolectric.android.controller.ActivityController<MainActivity> c=org.robolectric.Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=c.get();
        try{
            for(String host:new String[]{AssistService.WECHAT,"com.ss.android.ugc.aweme"}){
                android.content.ComponentName launch=new android.content.ComponentName(host,host+".Launcher");
                org.robolectric.shadows.ShadowPackageManager pm=shadowOf(a.getPackageManager());
                pm.addActivityIfNotPresent(launch);
                android.content.IntentFilter filter=new android.content.IntentFilter(Intent.ACTION_MAIN);filter.addCategory(Intent.CATEGORY_LAUNCHER);
                pm.addIntentFilterForActivity(launch,filter);
                String label=host.equals(AssistService.WECHAT)?"开启自动并打开微信":"开启自动并打开抖音";
                assertTrue(StartTest.find(a.findViewById(android.R.id.content),label).performClick());
                Intent next=shadowOf(a).getNextStartedActivity();assertNotNull(next);assertEquals(host,next.getComponent().getPackageName());
                assertEquals(host,h.field("requestedHost"));
            }
            assertTrue(StartTest.find(a.findViewById(android.R.id.content),"返回已有对局并自动").performClick());
            assertNull("return-existing must not launch host homepage",shadowOf(a).getNextStartedActivity());
        }finally{c.pause().stop().destroy();}
    }
    @Test public void manualAutoCannotOverrideSelectedHostEvenAfterStop()throws Exception{
        stopThenFreshWatch();assertTrue(arm(AssistService.WECHAT,false));
        h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"MiniGameActivity","羊了个羊",true)));
        h.service.direct();h.waitMs(400);phase("IDLE");assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());
        assertTrue(arm(AssistService.WECHAT,false));
        assertTrue(StartTest.find(panel().bar,"停止").performClick());phase("IDLE");
        h.service.direct();h.waitMs(400);phase("IDLE");assertEquals(0,RecoveryTest.DisplayHost.requests);assertEquals(0,h.gestures());
    }
    @Test public void exactTitleAndBoundsCannotProveUnknownRootIsOwn()throws Exception{
        java.lang.reflect.Method m=FloatPanel.class.getDeclaredMethod("actualBounds");m.setAccessible(true);
        Rect actual=(Rect)m.invoke(panel());assertNotNull(actual);
        AccessibilityWindowInfo unknown=window(91,AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,false,null,null,"叠牌助手 4.1",actual);
        java.lang.reflect.Method own=AssistService.class.getDeclaredMethod("ownOverlay",AccessibilityWindowInfo.class,Rect.class);own.setAccessible(true);
        assertFalse("title and geometry alone must not prove ownership",(Boolean)own.invoke(h.service,unknown,actual));
    }
    @Test public void genericProofDoesNotRequestMoreThanFourScreens()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"android.widget.FrameLayout","抖音",true)));
        assertTrue(arm(DOUYIN,true));h.waitMs(700);phase("WATCH");assertEquals(1,RecoveryTest.DisplayHost.requests);
        for(int i=0;i<4;i++){
            h.handle.invoke(h.service,new Vision.Scan().fail("not a game"),0);
            h.waitMs(700);
            assertTrue("bounded proof must not request fifth screenshot",RecoveryTest.DisplayHost.requests<=4);assertEquals(0,h.gestures());
        }
        int count=RecoveryTest.DisplayHost.requests;h.waitMs(5000);assertEquals(count,RecoveryTest.DisplayHost.requests);phase("IDLE");
    }
    @Test public void failedCaptureRetriesDoNotExceedProbeBudget()throws Exception{
        stopThenFreshWatch();h.shadow.setWindows(Collections.singletonList(game(DOUYIN,"android.widget.FrameLayout","抖音",true)));
        assertTrue(arm(DOUYIN,true));h.waitMs(700);phase("WATCH");
        for(int i=0;i<4;i++){
            if(!"WATCH".equals(h.field("phase").toString()))break;
            RecoveryTest.DisplayHost.last.onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);h.waitMs(950);
            assertTrue(RecoveryTest.DisplayHost.requests<=4);assertEquals(0,h.gestures());
        }
        int count=RecoveryTest.DisplayHost.requests;h.waitMs(5000);assertEquals(count,RecoveryTest.DisplayHost.requests);phase("IDLE");
    }
}
