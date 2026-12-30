package cn.local.stackassist;
import static org.junit.Assert.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="zh-rCN-port")
public class StartTest {
    static TextView find(View view,String label) {
        if(view instanceof TextView && label.contentEquals(((TextView)view).getText()))return (TextView)view;
        if(view instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)view;
            for(int i=0;i<g.getChildCount();i++){
                TextView item=find(g.getChildAt(i),label);
                if(item!=null)return item;
            }
        }
        return null;
    }
    @Test public void startAndCheckModes() throws Exception {
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity m=controller.get();
        PackageManager pm=m.getPackageManager();
        assertEquals("cn.local.stackassist3", m.getPackageName());
        assertEquals("叠牌助手 3", m.getApplicationInfo().loadLabel(pm).toString());
        Intent launcher=pm.getLaunchIntentForPackage("cn.local.stackassist3");
        assertNotNull(launcher);
        assertEquals("cn.local.stackassist.MainActivity",launcher.getComponent().getClassName());
        System.out.println("Launcher "+launcher.getComponent());
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE",
            pm.getServiceInfo(new ComponentName(m,AssistService.class),0).permission);
        assertEquals(PackageManager.PERMISSION_DENIED,pm.checkPermission("android.permission.INTERNET",m.getPackageName()));
        View root=m.findViewById(android.R.id.content);
        assertNotNull(find(root,"叠牌助手 3"));
        assertTrue(find(root,"极速").isSelected());
        assertFalse(find(root,"稳妥").isSelected());
        for(String option:new String[]{"均衡","稳妥","极速","均衡"}){
            assertTrue(find(root,option).performClick());
            assertTrue(find(root,option).isSelected());
            System.out.println("selected "+option);
        }
        controller.recreate();m=controller.get();
        root=m.findViewById(android.R.id.content);
        assertTrue(find(root,"均衡").isSelected());
        assertFalse(find(root,"极速").isSelected());
        assertEquals(1,m.getSharedPreferences("local",0).getInt("speed",-1));
        assertTrue(find(root,"开启无障碍服务").performClick());
        assertNotNull(ShadowAlertDialog.getLatestAlertDialog());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        ShadowAlertDialog.getLatestAlertDialog().dismiss();
        controller.pause().stop().destroy();
    }
    @Test public void serviceOverlayAndStop() throws Exception {
        org.robolectric.android.controller.ServiceController<AssistService> sc=Robolectric.buildService(AssistService.class).create();
        AssistService service=sc.get();
        service.onServiceConnected();
        assertSame(service,AssistService.active);
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity m=controller.get();
        View root=m.findViewById(android.R.id.content);
        assertNotNull(find(root,"已连接"));
        assertTrue(find(root,"开启自动并打开微信").performClick());
        java.lang.reflect.Field f=AssistService.class.getDeclaredField("panel");
        f.setAccessible(true);
        FloatPanel p=(FloatPanel)f.get(service);
        assertNotNull(p.bar);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(80L,java.util.concurrent.TimeUnit.MILLISECONDS);
        assertTrue(p.bar.isAttachedToWindow());
        assertNotNull(find(p.bar,"等待小游戏"));
        assertTrue(find(p.bar,"停止").performClick());
        assertNotNull(find(p.bar,"已停止"));
        assertNull(find(p.bar,"停止"));
        assertTrue(find(p.bar,"×").performClick());
        assertNull(p.bar);
        assertTrue(find(root,"仅开启预览浮窗").performClick());
        assertNotNull(find(p.bar,"进入对局后预览"));
        service.onInterrupt();
        assertNull(p.bar);
        System.out.println("Overlay - auto, stop, close, preview, interrupt OK");
        controller.pause().stop().destroy(); sc.destroy();
        assertNull(AssistService.active);
    }
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    public void simultaneousGestures(){
        Vision.Scan s=new Vision.Scan();s.inset=24;
        for(int count=1;count<=3;count++){
            Vision.Tile[] t=new Vision.Tile[count];
            for(int i=0;i<count;i++)t[i]=new Vision.Tile(112+120*i,320+140*i,72,.93,new int[]{0});
            android.accessibilityservice.GestureDescription g=Touches.build(s,t,1248,48);
            assertEquals(count,g.getStrokeCount());
            for(int i=0;i<count;i++){
                assertEquals(0,g.getStroke(i).getStartTime());
                assertEquals(48,g.getStroke(i).getDuration());
            }
            java.util.List<android.accessibilityservice.GestureDescription.GestureStep> samples=
                android.accessibilityservice.GestureDescription.MotionEventGenerator.getGestureStepsFromGestureDescription(g,8);
            assertEquals(0,samples.get(0).timeSinceGestureStart);
            assertEquals(48,samples.get(samples.size()-1).timeSinceGestureStart);
            for(android.accessibilityservice.GestureDescription.GestureStep step:samples){
                assertEquals(count,step.numTouchPoints);
                for(int i=0;i<count;i++){
                    android.accessibilityservice.GestureDescription.TouchPoint q=step.touchPoints[i];
                    assertEquals(t[i].x*2+24,q.mX,.01);
                    assertEquals(t[i].y*2,q.mY,.01);
                    assertEquals(step.timeSinceGestureStart==0,q.mIsStartOfPath);
                    assertEquals(step.timeSinceGestureStart==48,q.mIsEndOfPath);
                }
            }
            System.out.println("OS generation "+count+" simultaneous pointers, "+samples.size()+" frames, 0..48ms");
        }
    }
    private android.widget.Switch findSwitch(View v) {
        if(v instanceof android.widget.Switch && "多指同点".contentEquals(v.getContentDescription()))return (android.widget.Switch)v;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) {
           android.widget.Switch child=findSwitch(((ViewGroup)v).getChildAt(i));if(child!=null)return child;
        }
        return null;
    }
    @Test public void togglePreference() throws Exception {
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity m=controller.get();
        android.widget.Switch multi=findSwitch(m.findViewById(android.R.id.content));
        assertTrue(multi.isChecked());multi.performClick();
        assertFalse(m.getSharedPreferences("local",0).getBoolean("multi",true));
        controller.recreate();
        assertFalse(findSwitch(controller.get().findViewById(android.R.id.content)).isChecked());
        controller.pause().stop().destroy();
    }
}
