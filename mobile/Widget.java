package app.duemate.local;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.util.*;

public class Widget extends AppWidgetProvider {
    static final long[] MINUTES={1440,360,60,15,0};
    @Override public void onReceive(Context c,Intent intent) { Store.upgrade(c); Store.schedule(c); refresh(c); }

    static void refresh(Context c) {
        try { update(c); }
        catch(RuntimeException e){ android.util.Log.w("DueMate","Widget refresh failed",e); }
    }

    private static synchronized void update(Context c) {
        long now=System.currentTimeMillis(), next=Long.MAX_VALUE;
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("deadlines","Deadline reminders",NotificationManager.IMPORTANCE_DEFAULT));
        int upcoming=0;
        Set<String> active=new HashSet<>();
        SharedPreferences prefs=Store.prefs(c);
        SharedPreferences.Editor edit=prefs.edit();
        for(Store.Item item:Store.items(c)){
            if(item.done) continue;
            active.add(item.id);
            if(item.at>now)upcoming++;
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
        for(int id:manager.getAppWidgetIds(new ComponentName(c,Widget.class))){
            RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget);
            android.os.Bundle options=manager.getAppWidgetOptions(id);
            boolean landscape=c.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            int width=options.getInt(landscape?AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH:
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,280);
            boolean compact=width<225;
            views.setViewVisibility(R.id.mark,compact?8:0);
            views.setTextViewText(R.id.kicker,compact?String.valueOf(upcoming):upcoming+" upcoming");
            views.setContentDescription(R.id.header,"DueMate, "+upcoming+" upcoming assignments");
            views.setTextViewText(R.id.empty,prefs.contains("data")?"No upcoming assignments":"Open DueMate to sync");
            views.setOnClickPendingIntent(R.id.header,open);
            views.setOnClickPendingIntent(R.id.empty,open);
            Intent service=new Intent(c,Agenda.class);
            service.setData(android.net.Uri.parse("duemate://agenda/"+id+"/"+compact));
            service.putExtra("compact",compact);
            views.setRemoteAdapter(R.id.agenda,service);
            views.setEmptyView(R.id.agenda,R.id.empty);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(android.os.Build.VERSION.SDK_INT>=31) flags|=PendingIntent.FLAG_MUTABLE;
            views.setPendingIntentTemplate(R.id.agenda,PendingIntent.getActivity(c,3,new Intent(c,Home.class),flags));
            manager.updateAppWidget(id,views);
            manager.notifyAppWidgetViewDataChanged(id,R.id.agenda);
        }
    }
}
