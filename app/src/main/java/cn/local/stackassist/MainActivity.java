package cn.local.stackassist;

import cn.local.stackassist3.R;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import static cn.local.stackassist.Ui.*;

public final class MainActivity extends Activity {
    private static final int PICK=41;
    private Ui ui;
    private TextView status, launch, trial;
    private SharedPreferences prefs;
    private final Runnable sync=this::refresh;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui=new Ui(this); prefs=getSharedPreferences("local",MODE_PRIVATE);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        scroll.setBackgroundColor(PAPER);
        LinearLayout page=ui.row(true);
        page.setPadding(ui.dp(19),ui.dp(22),ui.dp(19),ui.dp(28));
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            Insets p=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(p.left,p.top,p.right,p.bottom); return WindowInsets.CONSUMED;
        });
        LinearLayout head=ui.row(false);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_stack);
        head.addView(logo,ui.dp(46),ui.dp(46));
        LinearLayout brand=ui.row(true);
        ui.add(brand,ui.text("叠牌助手 3",23,INK,true),0);
        ui.add(brand,ui.text("羊了个羊  ·  3.2 连点版",12,MUTED,false),3);
        ui.flex(head,brand,12);
        status=ui.text("",12,GREEN,true);status.setGravity(Gravity.CENTER);
        status.setPadding(ui.dp(9),ui.dp(6),ui.dp(9),ui.dp(6));
        status.setOnClickListener(v->openSettings());head.addView(status);
        ui.add(page,head,0);
        LinearLayout hero=panel(DARK);
        ui.add(hero,ui.text("自动选牌",22,WHITE,true),0);
        ui.add(hero,ui.text("进入竖屏对局后自动开始。先推演可消的亮牌，连点结束后再核对。",14,0xffd6ece6,false),8);
        launch=ui.button("开启无障碍服务",0xffc6f2cd,DARK,16,50,v->startAssistant());
        ui.add(hero,launch,18);
        ui.add(hero,ui.button("仅开启预览浮窗",0xff255b50,WHITE,14,42,v->{
            if(AssistService.active==null) {startAssistant();return;}
            if(!AssistService.active.showPanel(false))say("浮窗创建失败");
            else say("请打开游戏后点浮窗上的预览");
        }),10);
        ui.add(page,hero,18);
        addSpeedControl(page);
        LinearLayout trialBox=panel(WHITE);
        LinearLayout links=ui.row(false);
        ui.flex(links,ui.text("截图试识别",17,INK,true),0);
        trial=ui.button("选择截图",MINT,GREEN,14,42,v->pick());
        links.addView(trial); ui.add(trialBox,links,0);
        ui.add(trialBox,ui.text("无需开启权限。选择一张包含底部七格槽的完整对局截图，只预览，不点击。",13,MUTED,false),8);
        ui.add(page,trialBox,14);
        LinearLayout strategy=panel(WHITE);
        LinearLayout row=ui.row(false);
        ui.flex(row,ui.text("仅消明牌",16,INK,true),0);
        Switch mode=new Switch(this); mode.setContentDescription("仅消明牌");
        mode.setChecked(prefs.getBoolean("safe",false));
        row.addView(mode); ui.add(strategy,row,0);
        TextView detail=ui.text(modeDescription(mode.isChecked()),13,MUTED,false);
        ui.add(strategy,detail,7);
        mode.setOnCheckedChangeListener((v,on)->{
            prefs.edit().putBoolean("safe",on).apply(); detail.setText(modeDescription(on));
        });
        ui.add(page,strategy,14);
        ui.add(page,ui.text("使用提示",15,INK,true),21);
        ui.add(page,ui.text("浮窗显示推演张数和已确认的平均用时。点「停止」暂停，点 × 退出。若进入对局后仍在等待，可点浮窗「自动」。",13,MUTED,false),8);
        ui.add(page,ui.text("识别时读取前台窗口和屏幕，可代你点击。仅在本机处理，无联网权限，不保存截图。自动操作可能违反游戏规则，请自行确认。",13,MUTED,false),9);
        ui.add(page,ui.button("管理无障碍服务",0xffe6ece7,GREEN,14,44,v->openSettings()),14);
        setContentView(scroll);
    }
    private void addSpeedControl(LinearLayout page){
        LinearLayout card=panel(WHITE);
        ui.add(card,ui.text("自动速度",16,INK,true),0);
        LinearLayout track=ui.row(false);
        track.setBackground(ui.bg(0xffedf2ee,15));
        int d=ui.dp(4);
        track.setPadding(d,d,d,d);
        ui.add(card,track,12);
        TextView detail=ui.text("",13,MUTED,false);
        ui.add(card,detail,10);
        TextView[] options=new TextView[3];
        Tempo.Mode[] speeds=Tempo.Mode.values();
        for(int i=0;i<speeds.length;i++) {
            final int idx=i;
            TextView b=ui.button(speeds[i].label,0,GREEN,15,42,v->{
                prefs.edit().putInt("speed",idx).apply();
                setSpeed(options,detail,idx);
            });
            b.setPadding(0,0,0,0);
            b.setSingleLine(true);
            ui.flex(track,b,0);options[i]=b;
        }
        setSpeed(options,detail,prefs.getInt("speed",0));
        ui.add(card,ui.text("出牌方式",16,INK,true),16);
        LinearLayout inputs=ui.row(false);
        inputs.setBackground(ui.bg(0xffedf2ee,15));inputs.setPadding(d,d,d,d);
        ui.add(card,inputs,10);
        TextView hint=ui.text("",13,MUTED,false);
        ui.add(card,hint,8);
        TextView[] styles=new TextView[3];
        String[] labels={"推演连点","多指同点","逐张点击"};
        for(int i=0;i<styles.length;i++){
            final int idx=i;
            TextView b=ui.button(labels[i],0,GREEN,14,42,v->{
                prefs.edit().putInt("input32",idx).apply();
                setInput(styles,hint,idx);
            });
            b.setPadding(0,0,0,0);b.setSingleLine(true);
            styles[idx]=b;ui.flex(inputs,b,0);
        }
        setInput(styles,hint,prefs.getInt("input32",0));
        ui.add(page,card,14);
    }
    private void setInput(TextView[] buttons,TextView detail,int index){
        if(index<0 || index>=buttons.length)index=0;
        markChoice(buttons,index);
        detail.setText(new String[]{
            "每次只按一处，组内不等截图。极速最多连点两组，均衡最多一组。漏点后自动放慢。",
            "尝试同时点两张或三张。若只收到部分触点，本轮改用推演连点。",
            "每点一张都读取一次新画面，适合动画慢或容易漏点的设备。"
        }[index]);
    }
    private void markChoice(TextView[] buttons,int index) {
        for(int i=0;i<buttons.length;i++){
            TextView item=buttons[i];
            boolean selected=i==index;
            item.setSelected(selected);
            item.setTextColor(selected?WHITE:MUTED);
            item.setBackground(ui.bg(selected?GREEN:0,12));
            item.setContentDescription(item.getText()+(selected?"，已选":""));
        }
    }
    private void setSpeed(TextView[] buttons,TextView detail,int which) {
        int index=Tempo.Mode.of(which).ordinal();
        markChoice(buttons,index);
        detail.setText(new String[]{
            "结果符合推演就继续。换肤、槽位紧张或画面不稳时增加复核。",
            "平时快速点击，三消后多看一帧，适合消除动画较慢的手机。",
            "稳妥档始终逐张点击，等两帧稳定后再继续。"
        }[index]);
    }
    private String modeDescription(boolean safe) {
        return safe?"只在亮牌和槽内已有三张同图案时行动。没有确定的组合就暂停。":
                "默认会从暗牌露出的部分推测图案，算好空位后先移开遮挡。最后一格只用于立即三消。";
    }
    private LinearLayout panel(int color) {
        LinearLayout p=ui.row(true);p.setBackground(ui.bg(color,21));
        int d=ui.dp(17);p.setPadding(d,d,d,d);return p;
    }
    @Override protected void onResume() {
        super.onResume();
        refresh(); status.postDelayed(sync,800);
    }
    @Override protected void onPause() {
        status.removeCallbacks(sync); super.onPause();
    }
    private void refresh() {
        boolean connected=AssistService.active!=null;
        status.setText(connected?"已连接":"未开启");status.setTextColor(connected?GREEN:0xff805020);
        status.setBackground(ui.bg(connected?MINT:0xffffe9c9,24));
        launch.setText(connected?"开启自动并打开微信":"开启无障碍服务");
    }
    private void openSettings() {
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(RuntimeException ignored){ say("请在系统设置的无障碍服务中查找叠牌助手 3"); }
    }
    private void startAssistant() {
        AssistService service=AssistService.active;
        if(service==null) {
            new AlertDialog.Builder(this).setTitle("允许读取画面和模拟点击")
                .setMessage("无障碍服务具有读取屏幕和操作手机的能力。叠牌助手 3 用前台窗口信息核对微信，点「开启自动并打开微信」后等待小游戏窗口并自动分析和点击亮牌。推演连点一次最多连续点六张，期间不重新截图。预览模式需另选单步或自动才会点击。请勿在聊天、付款或其他敏感页面使用。\n\n如信任本应用，请在系统设置中找到「叠牌助手 3」并开启。用完可随时关闭服务。")
                .setPositiveButton("前往设置",(d,w)->openSettings()).setNegativeButton("取消",null).show();
            return;
        }
        if(!service.showPanel(true)) {say("浮窗创建失败，请检查无障碍服务");return;}
        try {
            Intent wechat=getPackageManager().getLaunchIntentForPackage(AssistService.WECHAT);
            if(wechat!=null){startActivity(wechat);return;}
        } catch(RuntimeException ignored) { }
        say("请打开微信并进入游戏");
    }
    private void pick() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{ startActivityForResult(i,PICK); }
        catch(RuntimeException e){ say("无法打开系统图片选择器"); }
    }
    private void say(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK || result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())) {say("请选择本机图片");return;}
        trial.setEnabled(false);trial.setText("分析中");
        boolean safe=prefs.getBoolean("safe",false);
        final int style=prefs.getInt("input32",0);
        final Tempo tempo=new Tempo(Tempo.Mode.of(prefs.getInt("speed",0)));
        new Thread(()->{
            try{
                Bitmap source=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                    int width=info.getSize().getWidth(),height=info.getSize().getHeight();
                    if(width<220 || height<1.41*width || height>2.77*width) throw new IllegalArgumentException();
                    decoder.setTargetSize(Vision.W,Math.round(height*(float)Vision.W/width));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                Bitmap image=Screens.normalize(source); source.recycle();
                Vision.Scan scan=Screens.read(image);
                Planner.Move move=Planner.plan(scan,safe);
                // Static preview only. The service requires a distinct prior camera frame.
                MultiTap route=style==0?LookAhead.plan(scan,move,scan,tempo.groupLimit()):null;
                if(scan.good()){
                    Canvas canvas=new Canvas(image);
                    Screens.mark(canvas,scan,route==null?move.tile:null,true);
                    if(route!=null)Screens.order(canvas,route);
                }
                runOnUiThread(()->{
                    if(isDestroyed() || isFinishing()){image.recycle();return;}
                    resetTrial();
                    String title=scan.good()?"亮牌 "+scan.board.size()+" 张  ·  槽内 "+scan.rack.size()+"/7":"暂时无法识别";
                    ImageView v=new ImageView(this);v.setImageBitmap(image);v.setAdjustViewBounds(true);
                    v.setMaxHeight((int)(getResources().getDisplayMetrics().heightPixels*.55));
                    v.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    int pad=ui.dp(10);v.setPadding(pad,pad,pad,0);
                    AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title)
                        .setMessage(route==null?move.reason+(move.tile==null?"":"。橙圈是建议首点，同号表示同图案。"):
                            route.description()+"，预计槽内剩 "+route.after.size()+" 张。橙色数字是连点顺序，绿色编号表示图案。")
                        .setView(v).setPositiveButton("完成",null).create();
                    dialog.setOnDismissListener(d->v.setImageDrawable(null));
                    dialog.show();
                });
            } catch(Exception|OutOfMemoryError e) {
                runOnUiThread(()->{if(!isDestroyed()){resetTrial();say("请使用竖屏完整截图");}});
            }
        },"LocalPreview").start();
    }
    private void resetTrial(){trial.setEnabled(true);trial.setText("选择截图");}
}
