package cn.local.stackassist;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int GREEN=0xff086e5d, DARK=0xff103f38, INK=0xff173933, MUTED=0xff526b62,
            WHITE=0xffffffff, PAPER=0xfff4f6f3, MINT=0xffdff3e9, ORANGE=0xffffb35f;
    final Context context;
    Ui(Context context) { this.context=context; }
    int dp(float d){return Math.round(context.getResources().getDisplayMetrics().density*d);}
    GradientDrawable bg(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setCornerRadius(dp(radius));g.setColor(color);
        return g;
    }
    LinearLayout row(boolean vertical){
        LinearLayout x=new LinearLayout(context);
        x.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        x.setGravity(vertical?Gravity.START:Gravity.CENTER_VERTICAL);
        return x;
    }
    TextView text(String message,int sp,int color,boolean bold) {
        TextView t=new TextView(context);t.setText(message);t.setTextSize(sp);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); t.setLineSpacing(dp(2),1f);
        if(bold) t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        t.setIncludeFontPadding(false);
        return t;
    }
    TextView button(String message,int color,int fg,int size,int height, View.OnClickListener listener){
        TextView t=text(message,size,fg,true); t.setGravity(Gravity.CENTER);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28969696),bg(color,14),null));
        t.setMinHeight(dp(height));t.setPadding(dp(12),dp(4),dp(12),dp(4));
        t.setOnClickListener(listener);t.setFocusable(true);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v,
                         android.view.accessibility.AccessibilityNodeInfo n) {
                super.onInitializeAccessibilityNodeInfo(v,n);n.setClassName("android.widget.Button");
            }
        });
        return t;
    }
    void add(LinearLayout p,View child,int margin){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(margin);p.addView(child,params);
    }
    void flex(LinearLayout row,View child,int margin){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.leftMargin=dp(margin);row.addView(child,params);
    }
}
