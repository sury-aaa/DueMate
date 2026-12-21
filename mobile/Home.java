package app.duemate.local;

import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class Home extends Activity {
    static final int INK=0xff102f38, GREEN=0xff096954, MUTED=0xff50686c, RED=0xffa53620;
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    LinearLayout body;
    ScrollView scroll;
    String status="";
    boolean busy;
    int tab;
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color){
        GradientDrawable bg=new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(16)); return bg;
    }
    TextView label(LinearLayout parent,String text,int size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0,dp(4),0,dp(4)); parent.addView(v); return v;
    }
    void button(LinearLayout parent,String text,boolean primary,Runnable action){
        Button b=new Button(this); b.setAllCaps(false); b.setText(text); b.setTextSize(14);
        b.setTextColor(primary?Color.WHITE:INK); b.setBackground(shape(primary?GREEN:0xffdeede8));
        b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
        lp.setMargins(dp(2),dp(4),dp(2),dp(4)); parent.addView(b,lp);
    }
    LinearLayout row(){
        LinearLayout r=new LinearLayout(this); body.addView(r); return r;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        scroll=new ScrollView(this); scroll.setBackgroundColor(0xfff3f7f5);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;
        });
        body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(18),dp(18),dp(32)); scroll.addView(body); setContentView(scroll);
    }
    protected void onResume(){
        super.onResume();
        if(Store.prefs(this).contains("pair"))Widget.refresh(this);
        render();
    }
    void render(){
        body.removeAllViews();
        boolean paired=Store.prefs(this).contains("pair");
        label(body,"DueMate",34,INK,true);
        label(body,Store.stamp(this),14,MUTED,false);
        if(!paired) label(body,"Copy DueMate-pair.json and DueMate-update.bin from your laptop by USB. Choose the pairing file first, then import the update.",16,INK,false);
        LinearLayout actions=row();
        if(paired && Store.wifi(this))button(actions,"Sync now",true,()->sync(null));
        button(actions,paired?"Pair again":"Choose pairing file",!paired,()->{
            if(!busy)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),7);
        });
        if(paired)button(row(),"Import USB update",false,()->{
            if(!busy)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),8);
        });
        if(!status.isEmpty())label(body,status,14,MUTED,false);
        if(!paired)return;
        LinearLayout tools=row();
        if(!getSystemService(NotificationManager.class).areNotificationsEnabled())
            button(tools,"Enable reminders",false,()->{
                if(Build.VERSION.SDK_INT>=33 && !Store.prefs(this).contains("asked")){
                    Store.prefs(this).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},12);
                }else startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                    .putExtra("android.provider.extra.APP_PACKAGE",getPackageName()));
            });
        AppWidgetManager wm=AppWidgetManager.getInstance(this);
        if(wm.isRequestPinAppWidgetSupported())
            button(tools,"Add widget",false,()->wm.requestPinAppWidget(new ComponentName(this,Widget.class),null,null));
        long now=System.currentTimeMillis();
        List<Store.Item> all=Store.items(this);
        LinearLayout filters=row();
        String[] names={"Upcoming","Late","Done"};
        for(int i=0;i<3;i++){
            final int index=i;
            button(filters,names[i],tab==i,()->{tab=index;render();});
        }
        if(tab!=0)Collections.reverse(all);
        int count=0;
        for(Store.Item item:all){
            if((item.done?2:item.at<=now?1:0)!=tab)continue;
            count++;
            LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(shape(Color.WHITE));card.setPadding(dp(16),dp(10),dp(16),dp(10));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(10);body.addView(card,lp);
            label(card,item.done?"Submitted":item.relative(now),14,tab==1?RED:GREEN,true);
            label(card,item.title,19,INK,true);
            if(!item.subject.isEmpty())label(card,item.subject,14,MUTED,false);
            label(card,item.date(),14,MUTED,false);
        }
        if(count==0)label(body,"No assignments in this list.",16,MUTED,false);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if((code==7 || code==8) && result==RESULT_OK && data!=null && data.getData()!=null)
            load(data.getData(),code==8);
    }
    void sync(Uri uri){load(uri,false);}
    void load(Uri uri,boolean usb){
        if(busy)return;
        busy=true;status="Connecting to laptop…";render();
        IO.execute(()->{
            String message;
            boolean paired=false;
            try{
                if(usb){
                    Store.accept(this,Store.bytes(getContentResolver().openInputStream(uri),2097152));
                    message="USB update loaded.";
                }else{
                    if(uri!=null){
                        Store.pair(this,Store.read(getContentResolver().openInputStream(uri),4096));
                        paired=true;
                    }
                    Store.sync(this,null);
                    message=paired?"Paired. Remove the pairing file from Downloads.":"Latest available snapshot loaded.";
                }
            }catch(Exception e){
                message=paired?"Paired. Import DueMate-update.bin and remove the pairing file from Downloads.":
                    "Sync unavailable. Check your file, Wi-Fi and laptop sharing window.";
            }
            String result=message;
            runOnUiThread(()->{busy=false;status=result;if(!isDestroyed())render();});
        });
    }
}
