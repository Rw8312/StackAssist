package cn.local.stackassist;

import android.accessibilityservice.GestureDescription;
import android.graphics.Path;

/** All fingers go down in the same gesture at t=0. No delayed coordinates. */
final class Touches {
    private Touches(){}
    static GestureDescription build(Vision.Scan scan,Vision.Tile[] targets,int width,int duration){
        if(targets.length<1 || targets.length>3 || targets.length>GestureDescription.getMaxStrokeCount())
            throw new IllegalArgumentException("Unsupported touches");
        float scale=(width-2*scan.inset)/(float)Vision.W;
        GestureDescription.Builder gesture=new GestureDescription.Builder();
        for(Vision.Tile t:targets){
            Path path=new Path();
            path.moveTo(scan.inset+t.x*scale,t.y*scale);
            gesture.addStroke(new GestureDescription.StrokeDescription(path,0,duration));
        }
        return gesture.build();
    }
}
