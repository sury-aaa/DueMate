package app.duemate.local;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.util.*;

public class Widget extends AppWidgetProvider {
    static final long[] MINUTES={1440,360,60,15,0};
    @Override public void onReceive(Context c,Intent intent) { refresh(c); }

    static synchronized void refresh(Context c) {
        long now=System.currentTimeMillis(), next=Long.MAX_VALUE;
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("deadlines","Deadline reminders",NotificationManager.IMPORTANCE_DEFAULT));
        List<Store.Item> future=new ArrayList<>(), late=new ArrayList<>();
        Set<String> active=new HashSet<>();
        SharedPreferences prefs=Store.prefs(c);
        SharedPreferences.Editor edit=prefs.edit();
        for(Store.Item item:Store.items(c)){
            if(item.done) continue;
            active.add(item.id);
            (item.at<=now?late:future).add(item);
            long recent=0;
            for(long minutes:MINUTES){
                long target=item.at-minutes*60000;
                if(target>now) next=Math.min(next,target);
                else recent=target;
            }
            String key="alert."+item.id;
            if(recent>prefs.getLong(key,0) && now-recent<3600000 && nm.areNotificationsEnabled()){
                Notification n=new Notification.Builder(c,"deadlines")
                    .setSmallIcon(R.drawable.icon).setContentTitle(item.title)
                    .setContentText(item.relative(now)+" · "+item.date()).setContentIntent(open)
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build();
                try { nm.notify(item.id,1,n); edit.putLong(key,recent); }
                catch(SecurityException ignored) {}
            }
        }
        for(String key:prefs.getAll().keySet()){
            if(key.startsWith("alert.") && !active.contains(key.substring(6))){
                nm.cancel(key.substring(6),1);
                edit.remove(key);
            }
        }
        edit.apply();
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent alarm=PendingIntent.getBroadcast(c,2,new Intent(c,Widget.class),PendingIntent.FLAG_IMMUTABLE);
        if(next==Long.MAX_VALUE) alarms.cancel(alarm);
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,alarm);
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        boolean overdue=future.isEmpty() && !late.isEmpty();
        Store.Item focus=overdue ? late.get(late.size()-1) :
            (future.isEmpty() ? null : future.get(0));
        boolean stale=now-prefs.getLong("synced",0)>86400000L;
        for(int id:manager.getAppWidgetIds(new ComponentName(c,Widget.class))){
            android.os.Bundle options=manager.getAppWidgetOptions(id);
            boolean portrait=c.getResources().getConfiguration().orientation!=
                android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            int width=options.getInt(portrait?AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH:
                AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,280);
            int height=options.getInt(portrait?AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT:
                AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,130);
            boolean small=height<102;
            boolean dial=!small && width>=238;
            RemoteViews v=new RemoteViews(c.getPackageName(),small?R.layout.widget_small:R.layout.widget);
            v.setOnClickPendingIntent(R.id.panel,open);
            long at=focus==null?now:focus.at;
            long left=at-now;
            String month=new java.text.SimpleDateFormat("MMM",Locale.ENGLISH).format(new Date(at));
            v.setTextViewText(R.id.month,month.toUpperCase(Locale.ENGLISH));
            v.setTextViewText(R.id.day,android.text.format.DateFormat.format("d",at));
            boolean urgent=focus!=null && left<=3600000;
            int accent=overdue?0xffff938e:urgent?0xffffcc70:0xff75f3d1;
            v.setTextColor(R.id.month,accent);
            boolean ready=prefs.contains("data");
            if(small){
                v.setInt(R.id.stripe,"setBackgroundColor",accent);
            }else{
                v.setViewVisibility(R.id.calendar,dial?0:8);
                if(dial)v.setImageViewBitmap(R.id.ring,Dial.draw(left,accent,focus!=null));
                String heading=focus==null?"DUEMATE":overdue?"OVERDUE":urgent?"DUE SOON":
                    width<200?"NEXT DUE":"NEXT DEADLINE";
                v.setTextViewText(R.id.kicker,"\u25cf  "+heading);
                v.setTextColor(R.id.kicker,accent);
                boolean live=focus!=null && left>0 && left<86400000L;
                v.setViewVisibility(R.id.timer,live?0:8);
                v.setViewVisibility(R.id.remaining,live?8:0);
                v.setTextColor(R.id.timer,accent);
                v.setTextColor(R.id.remaining,accent);
                v.setChronometerCountDown(R.id.timer,true);
                v.setChronometer(R.id.timer,android.os.SystemClock.elapsedRealtime()+left,null,live);
                String duration=focus==null?(ready?"All clear":"Welcome"):
                    focus.relative(now).replace("In ","").replace(" late","");
                v.setTextViewText(R.id.remaining,duration);
            }
            if(focus!=null){
                String time=android.text.format.DateFormat.getTimeFormat(c).format(new Date(at));
                java.time.LocalDate today=java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
                java.time.LocalDate date=java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
                String day=date.equals(today)?"Today":date.equals(today.plusDays(1))?"Tomorrow":
                    android.text.format.DateFormat.format(dial?"EEEE":"MMM d",at).toString();
                String detail=small?(width>=186?time+"  \u00b7  "+focus.relative(now):time):
                    day+"  \u00b7  "+time;
                v.setTextViewText(R.id.title,(small && overdue?"Late \u00b7 ":"")+focus.title);
                v.setTextViewText(R.id.stamp,detail+(stale?" *":""));
                v.setContentDescription(R.id.panel,focus.title+" "+focus.relative(now)
                    +" "+focus.date()+" "+Store.stamp(c));
            }else{
                String title=ready?(small?"All clear":"No open tasks"):"DueMate";
                String detail=ready?(stale?"Check sync":"Up to date"):"Tap to pair";
                v.setTextViewText(R.id.title,title);
                v.setTextViewText(R.id.stamp,detail);
                v.setContentDescription(R.id.panel,title+" "+detail+" "+Store.stamp(c));
            }
            manager.updateAppWidget(id,v);
        }
    }
}
