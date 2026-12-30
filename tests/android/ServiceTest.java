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
    void setup(boolean enabled,int speed)throws Exception{
        sc=Robolectric.buildService(AssistService.class).create();
        service=sc.get(); service.onServiceConnected();
        service.getSharedPreferences("local",0).edit().putBoolean("multi",enabled).putInt("speed",speed).commit();
        service.getResources().getConfiguration().windowConfiguration.setMaxBounds(new Rect(0,0,1080,2220));
        service.getResources().getConfiguration().windowConfiguration.setBounds(new Rect(0,0,1080,2220));
        shadow=shadowOf(service);
        shadow.setCanDispatchGestures(true);
        setWindow(AssistService.WECHAT);
        assertTrue(service.showPanel(true));
        shadowOf(android.os.Looper.getMainLooper()).idleFor(80,java.util.concurrent.TimeUnit.MILLISECONDS);
        service.direct();
        handle=service.getClass().getDeclaredMethod("handle",Vision.Scan.class,int.class);
        handle.setAccessible(true);
        assertEquals("WATCH",field("phase").toString());
    }
    Object field(String name)throws Exception{
        Field f=AssistService.class.getDeclaredField(name);f.setAccessible(true);return f.get(service);
    }
    void send(int count)throws Exception{
        Vision.Scan s=new Vision.Scan();s.rail=900;s.controls=true;s.groups=2;s.h=1200;
        for(int i=0;i<6;i++){
            int id=i<3?1:2;
            Vision.Tile a=new Vision.Tile(300+(new int[]{0,-1,1})[i%3]*105,350+140*(i/3),72,.98,new int[]{id*68});
            a.group=id;
            if(i>=count)s.board.add(a);
            else if(i>=count-count%3)s.rack.add(a);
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
    @Test public void threeAndPartial()throws Exception{
        setup(true,0);
        send(0);assertTrue(shadow.getGesturesDispatched().isEmpty());
        send(0);expect(1,3);
        send(1);send(1);assertEquals(1,shadow.getGesturesDispatched().size());
        send(1);expect(2,1);
        assertEquals(1,field("steps"));assertEquals(true,field("singleFallback"));
        send(2);expect(3,1);send(3);expect(4,1);
        assertEquals(3,field("steps"));
        System.out.println("Service full three-finger dispatch, one accepted, then singles passed");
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
