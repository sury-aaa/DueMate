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
    boolean busy, checking, settings;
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
        Button b=new Button(this); b.setAllCaps(false); b.setText(text); b.setTextSize(13); b.setPadding(dp(3),0,dp(3),0); b.setMinWidth(0);
        b.setTextColor(primary?Color.WHITE:INK); b.setBackground(shape(primary?GREEN:0xffdeede8));
        b.setMinimumHeight(dp(48)); b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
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
    final Handler timer=new Handler(Looper.getMainLooper());
    final Runnable check=new Runnable(){
        public void run(){
            if(Store.wifi(Home.this) && !busy && !checking && Store.remaining(Home.this)==0){
                checking=true;
                render();
                IO.execute(()->{
                    boolean success;
                    try { Store.automatic(Home.this); success=true; }
                    catch(Exception e){ success=false; }
                    boolean ok=success;
                    runOnUiThread(()->{
                        checking=false;
                        if(isDestroyed() || busy)return;
                        status=ok?"":"Could not reach the relay or laptop. Try Sync now or wait for the hourly check.";
                        render();
                    });
                });
            }
            timer.postDelayed(this,Math.max(60000L,Store.remaining(Home.this)));
        }
    };
    protected void onPause(){
        timer.removeCallbacks(check);
        super.onPause();
    }
    protected void onResume(){
        super.onResume();
        Store.upgrade(this);
        render();
        timer.post(check);
        Context app=getApplicationContext();
        IO.execute(()->{
            Store.schedule(app);
            if(Store.prefs(app).contains("pair"))Widget.refresh(app);
        });
    }
    LinearLayout panel(int color){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(shape(color));
        box.setPadding(dp(18),dp(13),dp(18),dp(13));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(12),0,dp(4));
        body.addView(box,lp);
        return box;
    }
    void choose(int code){
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),code);
        } catch(ActivityNotFoundException e){status="Open Android Files to enable file selection.";render();}
    }
    public void onBackPressed(){
        if(settings){settings=false;render();}
        else super.onBackPressed();
    }
    void render(){
        body.removeAllViews();
        SharedPreferences prefs=Store.prefs(this);
        boolean paired=prefs.contains("pair");
        LinearLayout header=row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label(header,"DueMate",28,INK,true);
        brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        if(paired){
            TextView link=label(header,settings?"Close":"Settings",15,GREEN,true);
            link.setGravity(Gravity.CENTER);
            link.setMinimumHeight(dp(48));
            link.setOnClickListener(v->{settings=!settings;render();scroll.scrollTo(0,0);});
        }
        if(!status.isEmpty())label(body,status,14,MUTED,false);
        if(!paired){
            LinearLayout intro=panel(INK);
            label(intro,"GET STARTED",12,0xff80eed0,true);
            label(intro,"Connect your laptop",23,Color.WHITE,true);
            label(intro,"Choose DueMate-pair.json once to sync your deadlines. Keep this file private.",16,0xffcee5e4,false);
            button(row(),"Choose pairing file",true,()->choose(7));
            return;
        }
        if(settings){
            label(body,"Sync & reminders",22,INK,true);
            label(body,Store.stamp(this),14,MUTED,false);
            button(row(),"Pair again",false,()->choose(7));
            button(row(),"Import encrypted backup",false,()->choose(8));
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
            label(body,"DueMate 1.8.3  \u00b7  Hourly sync",13,MUTED,false);
            return;
        }
        long now=System.currentTimeMillis();
        List<Store.Item> all=Store.items(this);
        int[] counts=new int[3];
        Store.Item next=null;
        for(Store.Item item:all){
            int kind=item.done?2:item.at<=now?1:0;
            counts[kind]++;
            if(kind==0 && next==null)next=item;
        }
        boolean ready=prefs.contains("data");
        LinearLayout summary=panel(INK);
        label(summary,next==null?"OVERVIEW":"NEXT DEADLINE",12,0xff80eed0,true).setLetterSpacing(0.12f);
        label(summary,next!=null?next.relative(now):!ready?"Waiting for sync":counts[1]>0?counts[1]+" overdue":"All caught up",29,Color.WHITE,true);
        label(summary,next!=null?next.date():!ready?"Your assignments will appear here.":"No upcoming deadlines",15,0xffcee5e4,false);
        LinearLayout info=row();
        info.setGravity(Gravity.CENTER_VERTICAL);
        TextView stamp=label(info,Store.stamp(this),13,MUTED,false);
        stamp.setLayoutParams(new LinearLayout.LayoutParams(0,-2,2));
        if(Store.wifi(this))button(info,busy||checking?"Syncing...":"Sync now",false,()->{
            if(!checking && !busy)sync(null);
            else {status="Checking for updates...";render();}
        });
        if(prefs.getBoolean("jobError",false))
            label(body,"Background sync paused. Open DueMate to refresh.",14,RED,false);
        LinearLayout filters=row();
        String[] names={"Upcoming","Late","Done"};
        for(int i=0;i<3;i++){
            final int index=i;
            button(filters,names[i]+"  "+counts[i],tab==i,()->{tab=index;render();});
        }
        if(tab!=0)Collections.reverse(all);
        for(Store.Item item:all){
            if((item.done?2:item.at<=now?1:0)!=tab)continue;
            LinearLayout card=panel(Color.WHITE);
            label(card,(item.done?"Submitted":tab==1?"Overdue":"Due")+"  \u00b7  "+item.date(),13,tab==1?RED:GREEN,true);
            label(card,item.title,18,INK,true).setLineSpacing(dp(2),1f);
            if(!item.subject.isEmpty())label(card,item.subject,13,MUTED,false);
        }
        if(ready && counts[tab]==0)
            label(panel(Color.WHITE),new String[]{"No upcoming assignments","No overdue assignments","No submissions yet"}[tab],16,MUTED,false);
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if((code==7 || code==8) && result==RESULT_OK && data!=null && data.getData()!=null)
            load(data.getData(),code==8);
    }
    void sync(Uri uri){load(uri,false);}
    void load(Uri uri,boolean usb){
        if(busy)return;
        busy=true;status="Checking for updates…";render();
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
                message=paired?"Paired. Remove the pairing file from Downloads. Check Wi-Fi or import a backup.":
                    "Check your connection or pairing file.";
            }
            String result=message;
            runOnUiThread(()->{busy=false;status=result;if(!isDestroyed())render();});
        });
    }
}
