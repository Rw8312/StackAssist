package cn.local.stackassist;

import cn.local.stackassist4.R;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
import android.widget.TextView;
import android.widget.Toast;
import static cn.local.stackassist.Ui.*;

public final class MainActivity extends Activity {
    private static final int PICK=41;
    private Ui ui;
    private TextView status, launch, trial;
    private boolean resumed;
    private Boolean lastConnection;
    private final Runnable sync=this::refresh;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui=new Ui(this);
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
        ui.add(brand,ui.text("叠牌助手 4.1",20,INK,true),0);
        ui.add(brand,ui.text("微信 / 抖音小游戏 · 羊了个羊",12,MUTED,false),3);
        ui.flex(head,brand,12);
        status=ui.text("",12,GREEN,true);status.setGravity(Gravity.CENTER);
        status.setPadding(ui.dp(9),ui.dp(6),ui.dp(9),ui.dp(6));
        status.setOnClickListener(v->openSettings());head.addView(status);
        ui.add(page,head,0);
        LinearLayout hero=panel(DARK);
        ui.add(hero,ui.text("智能极速",24,WHITE,true),0);
        ui.add(hero,ui.text("最多推演 12 组。稳定时连续出牌，遇到遮挡、漏点或卡槽紧张时自动调整。",14,0xffd6ece6,false),8);
        launch=ui.button("开启无障碍服务",0xffc6f2cd,DARK,16,50,v->startAssistant(null,true));
        ui.add(hero,launch,18);
        ui.add(hero,ui.button("开启自动并打开微信",MINT,DARK,14,42,v->startAssistant(AssistService.WECHAT,false)),8);
        ui.add(hero,ui.button("开启自动并打开抖音",MINT,DARK,14,42,v->startAssistant(AssistService.DOUYIN,false)),7);
        ui.add(hero,ui.text("已在对局？先用上方「返回已有对局并自动」，不会另开平台首页。",12,0xffd6ece6,false),8);
        ui.add(page,hero,18);
        LinearLayout info=panel(WHITE);
        ui.add(info,ui.text("中断后自动继续",17,INK,true),0);
        ui.add(info,ui.text("来消息或调音量时暂停。45 秒内遮挡消失并回到同一游戏窗口，助手会重新识别牌面。",14,MUTED,false),8);
        ui.add(info,ui.text("移出、撤回、洗牌用完也能继续。检测到道具状态变化后，会重新确认牌面。锁屏或切换应用会停止。",14,MUTED,false),7);
        ui.add(page,info,14);
        LinearLayout trialBox=panel(WHITE);
        LinearLayout links=ui.row(false);
        ui.flex(links,ui.text("截图看推演",17,INK,true),0);
        trial=ui.button("选择截图",MINT,GREEN,14,42,v->pick());
        links.addView(trial); ui.add(trialBox,links,0);
        ui.add(trialBox,ui.text("选择完整竖屏截图，查看道具状态、明牌顺序和预计组数。无需开启无障碍。",13,MUTED,false),8);
        ui.add(page,trialBox,14);
        ui.add(page,ui.text("使用提示",15,INK,true),21);
        ui.add(page,ui.text("请先关闭其他旧版的无障碍服务。先开游戏时用「返回已有对局并自动」。微信和抖音均需完整竖屏牌面与道具栏验证。若窗口身份不明确，请回到已打开对局，点浮窗「自动」。点「停止」或 × 退出。",13,MUTED,false),8);
        ui.add(page,ui.text("识别时读取前台窗口和屏幕，可代你点击。仅在本机处理，无联网权限，不保存截图。自动操作可能违反游戏规则，请自行确认。",13,MUTED,false),9);
        ui.add(page,ui.button("管理无障碍服务",0xffe6ece7,GREEN,14,44,v->openSettings()),14);
        setContentView(scroll);
    }
    private LinearLayout panel(int color) {
        LinearLayout p=ui.row(true);p.setBackground(ui.bg(color,21));
        int d=ui.dp(17);p.setPadding(d,d,d,d);return p;
    }
    @Override protected void onResume() {
        super.onResume();
        resumed=true;lastConnection=null;refresh();
    }
    @Override protected void onPause() {
        resumed=false;status.removeCallbacks(sync);super.onPause();
    }
    private void refresh() {
        boolean connected=AssistService.active!=null;
        if(lastConnection==null || lastConnection!=connected){
            lastConnection=connected;
            status.setText(connected?"已连接":"未开启");status.setTextColor(connected?GREEN:0xff805020);
            status.setBackground(ui.bg(connected?MINT:0xffffe9c9,24));
            launch.setText(connected?"返回已有对局并自动":"开启无障碍服务");
        }
        if(resumed){status.removeCallbacks(sync);status.postDelayed(sync,800);}
    }
    private void openSettings() {
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(RuntimeException ignored){ say("请在系统设置的无障碍服务中查找叠牌助手 4.1"); }
    }
    private void startAssistant(String host,boolean existing) {
        AssistService service=AssistService.active;
        if(service==null) {
            new AlertDialog.Builder(this).setTitle("允许读取画面和模拟点击")
                .setMessage("无障碍服务具有读取屏幕和操作手机的能力。叠牌助手 4.1 仅在微信或抖音平台窗口核对完整游戏牌面后才尝试点击。若选择「返回已有对局并自动」，将返回上一任务；系统不提供小游戏窗口名时，会短暂核对游戏画面，不识别聊天内容。推演连点一次最多连续点六张，期间不重新截图。通知或音量条消失后，同一对局会重新识别并继续。选择本机截图只显示推演，不会点击。请勿在聊天、付款或其他敏感页面使用。\n\n如信任本应用，请在系统设置中找到「叠牌助手 4.1」并开启。用完可随时关闭服务。")
                .setPositiveButton("前往设置",(d,w)->openSettings()).setNegativeButton("取消",null).show();
            return;
        }
        if(!service.showPanel(true,host,existing)) {say("浮窗创建失败，请检查无障碍服务");return;}
        if(existing){
            // Do not relaunch the host's home activity when a mini-game is
            // already open. Android returns to the preceding task when possible.
            try{if(!moveTaskToBack(true))finish();}catch(RuntimeException ignored){finish();}
            return;
        }
        try {
            Intent platform=getPackageManager().getLaunchIntentForPackage(host);
            if(platform!=null){startActivity(platform);return;}
        } catch(RuntimeException ignored) { }
        say("请打开对应平台并进入游戏");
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
        new Thread(()->{
            try{
                Bitmap source=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                    int width=info.getSize().getWidth(),height=info.getSize().getHeight();
                    if(width<220 || height<1.41*width || height>2.77*width) throw new IllegalArgumentException();
                    decoder.setTargetSize(Vision.W,Math.round(height*(float)Vision.W/width));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                Bitmap image;
                try{image=Screens.normalize(source);}finally{source.recycle();}
                Vision.Scan scan=Screens.read(image);
                DeepPlan plan=DeepPlan.solve(scan);
                if(scan.good()){
                    Canvas canvas=new Canvas(image);
                    Screens.mark(canvas,scan,plan.visible.isEmpty()?plan.first.tile:null,true);
                    Screens.order(canvas,plan);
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
                        .setMessage(!scan.good()?scan.error:scan.toolStatus()+"\n"+plan.label()+"。"+(plan.visible.isEmpty()?
                            plan.first.reason+(plan.first.tile==null?"":"。橙圈为建议首点。"):
                            "橙色数字为当前明牌顺序。预计组合需翻开后再确认。"))
                        .setView(v).setPositiveButton("完成",null).create();
                    dialog.setOnDismissListener(d->{v.setImageDrawable(null);image.recycle();});
                    dialog.show();
                });
            } catch(Exception|OutOfMemoryError e) {
                runOnUiThread(()->{if(!isDestroyed()){resetTrial();say("请使用竖屏完整截图");}});
            }
        },"LocalPreview").start();
    }
    private void resetTrial(){trial.setEnabled(true);trial.setText("选择截图");}
}
