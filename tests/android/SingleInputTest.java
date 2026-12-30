package cn.local.stackassist;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.os.SystemClock;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAccessibilityService;
import java.util.*;
import java.util.concurrent.Executor;
import static org.junit.Assert.*;

/** Run both application builds against exactly the same virtual single-input host.
 * The framework clock drives the actual service. At each requested screenshot
 * the already classified synthetic board is fed back synchronously. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="zh-rCN-port",shadows={SingleInputTest.Host.class})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SingleInputTest {
    @Implements(AccessibilityService.class)
    public static class Host extends ShadowAccessibilityService {
        static Runnable capture;
        @Implementation protected void takeScreenshot(int display, Executor exec, AccessibilityService.TakeScreenshotCallback cb) {
            capture.run();
        }
    }
    @Test public void singleInputOnly()throws Exception{
        ServiceTest harness=new ServiceTest();
        final int[] accepted={0},frames={0};
        try{
            harness.setup(0,0);
            Host.capture=()->{
                try {
                    frames[0]++;
                    harness.send(accepted[0],true);
                }catch(Exception ex){throw new AssertionError(ex);}
            };
            // Both start from the same two stable opening frames.
            harness.send(0,true);
            for(int i=0;i<1250 && harness.gestures()==0;i++)harness.waitMs(1);
            assertEquals(1,harness.gestures());
            frames[0]=0;
            long start=SystemClock.uptimeMillis();
            Set<String> positions=new HashSet<>();
            while((int)harness.field("steps")<6 && SystemClock.uptimeMillis()-start<6500){
                if(accepted[0]>=harness.gestures() || accepted[0]==6){harness.waitMs(1);continue;}
                ShadowAccessibilityService.GestureDispatch call=harness.shadow.getGesturesDispatched().get(accepted[0]);
                GestureDescription gesture=call.description();
                // Only the first contact is accepted, even if multiple pointers were submitted.
                GestureDescription.GestureStep first=GestureDescription.MotionEventGenerator
                    .getGestureStepsFromGestureDescription(gesture,8).get(0);
                int k=accepted[0];
                int x=300+(new int[]{0,-1,1})[k%3]*105,y=350+(k/3)*140;
                assertEquals(Math.round(x*1.8f),first.touchPoints[0].mX,1);
                assertEquals(Math.round(y*1.8f),first.touchPoints[0].mY,1);
                assertTrue(positions.add(x+","+y));
                harness.waitMs((int)gesture.getStroke(0).getDuration());
                accepted[0]++;
                call.callback().onCompleted(gesture);
            }
            assertEquals(6,accepted[0]);assertEquals(6,harness.field("steps"));
            System.out.println("Single-contact host: 6 confirmed, result frames="+frames[0]+
                ", simulated elapsed="+(SystemClock.uptimeMillis()-start)+" ms");
        }finally{Host.capture=null;harness.clean();}
    }
}
