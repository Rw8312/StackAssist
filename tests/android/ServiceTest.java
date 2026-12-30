package cn.local.stackassist;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.graphics.Rect;
import android.view.WindowManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAccessibilityService;
import java.util.*;
import java.lang.reflect.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="zh-rCN-port")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ServiceTest {
    AssistService service;
    ShadowAccessibilityService shadow;
    ServiceController<AssistService> sc;
    Method handle;
    void setWindow(String app){
        AccessibilityNodeInfo root=AccessibilityNodeInfo.obtain();
        root.setPackageName(app);
        AccessibilityWindowInfo game=AccessibilityWindowInfo.obtain();
        shadowOf(game).setType(AccessibilityWindowInfo.TYPE_APPLICATION);
        shadowOf(game).setId(8);
        shadowOf(game).setFocused(true);shadowOf(game).setActive(true);
        shadowOf(game).setBoundsInScreen(service.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds());
        shadowOf(game).setRoot(root);
        shadow.setWindows(Collections.singletonList(game));
    }
    void setup(boolean enabled,int speed)throws Exception{setup(enabled?1:2,speed);}
    void setup(int style,int speed)throws Exception{
        sc=Robolectric.buildService(AssistService.class).create();
        service=sc.get(); service.onServiceConnected();
        service.getSharedPreferences("local",0).edit().putInt("input32",style).putInt("speed",speed).commit();
        service.getResources().getConfiguration().windowConfiguration.setMaxBounds(new Rect(0,0,1080,2220));
        service.getResources().getConfiguration().windowConfiguration.setBounds(new Rect(0,0,1080,2220));
        shadow=shadowOf(service);
        shadow.setCanDispatchGestures(true);
        setWindow(AssistService.WECHAT);
        assertTrue(service.showPanel(true));
        shadowOf(android.os.Looper.getMainLooper()).idleFor(80,java.util.concurrent.TimeUnit.MILLISECONDS);
        service.direct();
        // Inject scans deterministically instead of starting a system screenshot.
        ((android.os.Handler)field("main")).removeCallbacksAndMessages(null);
        handle=service.getClass().getDeclaredMethod("handle",Vision.Scan.class,int.class);
        handle.setAccessible(true);
        assertEquals("WATCH",field("phase").toString());
    }
    Object field(String name)throws Exception{
        Field f=AssistService.class.getDeclaredField(name);f.setAccessible(true);return f.get(service);
    }
    void send(int count)throws Exception{send(count,false);}
    void send(int count,boolean extra)throws Exception{
        Vision.Scan s=new Vision.Scan();s.rail=900;s.controls=true;s.groups=2;s.h=1200;
        for(int i=0;i<6;i++){
            int id=i<3?1:2;
            Vision.Tile a=new Vision.Tile(300+(new int[]{0,-1,1})[i%3]*105,350+140*(i/3),72,.98,new int[]{id*68});
            a.group=id;
            if(i>=count)s.board.add(a);
            else if(i>=count-count%3)s.rack.add(a);
        }
        if(extra){
            Vision.Tile t=new Vision.Tile(300,670,72,.98,new int[]{207});
            t.group=3;s.groups=3;s.board.add(t);
        }
        handle.invoke(service,s,0);
    }
    void expect(int n,int fingers)throws Exception{
        assertEquals(field("phase")+" / "+((FloatPanel)field("panel")).label.getText(),n,shadow.getGesturesDispatched().size());
        ShadowAccessibilityService.GestureDispatch call=shadow.getGesturesDispatched().get(n-1);
        assertEquals(fingers,call.description().getStrokeCount());
        call.callback().onCompleted(call.description());
    }
    @org.junit.After public void clean(){if(sc!=null)sc.destroy();}
    void waitMs(int ms){shadowOf(android.os.Looper.getMainLooper()).idleFor(ms,java.util.concurrent.TimeUnit.MILLISECONDS);}
    int gestures(){return shadow.getGesturesDispatched().size();}
    @Test public void simultaneousFailureUsesSequence()throws Exception{
        setup(true,0);
        send(0);send(0);expect(1,3);
        send(1);send(1);assertEquals(1,gestures());
        send(1);expect(2,1);
        assertEquals(1,field("steps"));assertEquals(false,field("multiEnabled"));
        assertEquals("SERIES",field("phase").toString());
        waitMs(95);expect(3,1);
        assertEquals("VERIFY",field("phase").toString());
    }
    @Test public void twoGroupsOneFrame()throws Exception{
        setup(0,0);
        send(0,true);assertEquals(0,gestures());
        send(0,true);assertEquals("SERIES",field("phase").toString());
        MultiTap series=(MultiTap)field("batch");assertEquals(6,series.count());
        Set<String> unique=new HashSet<>();
        for(int i=0;i<6;i++){
            assertEquals(i+1,gestures());
            ShadowAccessibilityService.GestureDispatch g=shadow.getGesturesDispatched().get(i);
            assertEquals(1,g.description().getStrokeCount());
            assertEquals(36L,g.description().getStroke(0).getDuration());
            unique.add(series.targets[i].x+","+series.targets[i].y);
            waitMs(36);assertEquals(i+1,gestures());
            expect(i+1,1);
            if(i<5){
                int quiet=i==2?108:44;
                waitMs(quiet-1);assertEquals(i+1,gestures());
                assertEquals("index="+i+" "+((FloatPanel)field("panel")).label.getText(),"SERIES",field("phase").toString());waitMs(1);
            }
        }
        assertEquals(6,unique.size());assertEquals("VERIFY",field("phase").toString());
        assertEquals(0,field("steps"));
        send(6,true);
        assertEquals(6,field("steps"));assertEquals(7,gestures());
        System.out.println("Two sets: six independent taps before one result frame, six credited.");
    }
    @Test public void stopCancelsUnsent()throws Exception{
        setup(0,0);send(0);send(0);expect(1,1);
        service.stop("停止");waitMs(600);assertEquals(1,gestures());assertEquals("IDLE",field("phase").toString());
    }
    @Test public void changedFocusDuringSequence()throws Exception{
        setup(0,0);send(0);send(0);expect(1,1);
        setWindow("example.other");waitMs(150);assertEquals(1,gestures());
        assertEquals("IDLE",field("phase").toString());
    }
    @Test public void cancelDuringSeries()throws Exception{
        setup(0,0);send(0);send(0);expect(1,1);waitMs(48);
        ShadowAccessibilityService.GestureDispatch second=shadow.getGesturesDispatched().get(1);
        second.callback().onCancelled(second.description());
        second.callback().onCompleted(second.description());
        waitMs(170);assertEquals(2,gestures());
        assertEquals("VERIFY",field("phase").toString());
        send(1);assertEquals(2,gestures());
        send(1);assertEquals(1,field("steps"));assertEquals(3,gestures());
    }
    @Test public void noDispatchWhenUnsupported()throws Exception{
        setup(0,0);shadow.setCanDispatchGestures(false);send(0);send(0);
        assertEquals(0,gestures());assertEquals("VERIFY",field("phase").toString());
    }
    @Test public void callbackTooSlow()throws Exception{
        setup(0,0);send(0);send(0);waitMs(310);expect(1,1);
        waitMs(180);assertEquals(1,gestures());assertEquals("VERIFY",field("phase").toString());
    }
    @Test public void lastGestureDelayedAfterStop()throws Exception{
        setup(0,0);send(0);send(0);
        service.stop("停止");expect(1,1);waitMs(200);
        assertEquals("IDLE",field("phase").toString());assertEquals(1,gestures());
    }
    @Test public void balancedOnlyOneSet()throws Exception{
        setup(0,1);send(0);send(0);
        MultiTap route=(MultiTap)field("batch");assertEquals(1,route.sets);assertEquals(3,route.count());
        expect(1,1);waitMs(85);expect(2,1);waitMs(85);expect(3,1);
        send(3);assertEquals(3,gestures());send(3);assertEquals(4,gestures());
    }
    @Test public void twoAndFull()throws Exception{
        setup(true,1);send(1);send(1);expect(1,2);send(3);
        assertEquals(1,shadow.getGesturesDispatched().size());
        send(3);expect(2,3);assertEquals(2,field("steps"));
    }
    @Test public void stoppedByWindowChange()throws Exception{
        setup(true,0);send(0);setWindow("example.other");send(0);
        assertTrue(shadow.getGesturesDispatched().isEmpty());
        assertEquals("IDLE",field("phase").toString());
    }
    @Test public void disabled()throws Exception{setup(false,0);send(0);send(0);expect(1,1);}
    @Test public void steady()throws Exception{setup(true,2);send(0);send(0);expect(1,1);}
    @Test public void cancellation()throws Exception{
        setup(true,0);send(0);send(0);
        ShadowAccessibilityService.GestureDispatch c=shadow.getGesturesDispatched().get(0);
        c.callback().onCancelled(c.description());send(0);send(0);send(0);
        assertEquals(1,shadow.getGesturesDispatched().size());send(0);expect(2,1);
        assertEquals(0,field("steps"));
    }
}
