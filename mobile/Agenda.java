package app.duemate.local;

import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.util.*;

public class Agenda extends RemoteViewsService {
    static String timeLeft(long millis){
        if(millis<=0)return "Due now";
        long hours=millis/3600000L;
        if(hours==0)return "<1h left";
        return (hours>=24?hours/24+"d ":"")+hours%24+"h left";
    }

    static String displayTitle(String title){
        String text=title.replace('_',' ').trim().replaceAll("\\s+"," ");
        if(text.matches("[A-Z0-9 .-]+") && text.contains(" ")){
            StringBuilder out=new StringBuilder();
            for(String word:text.split(" ")){
                if(out.length()>0)out.append(' ');
                out.append(word.length()<=3?word:word.substring(0,1)+word.substring(1).toLowerCase(Locale.ENGLISH));
            }
            text=out.toString();
        }
        text=text.replaceFirst("(?i)^lab\\s*(?=\\d)","Lab ").replaceFirst("^LAB ","Lab ");
        return text.replaceFirst("(?i)^(lab(?: exercise)?\\s*\\d+)\\s*[-:]?\\s*(?:\\d{2}\\.\\d{2}\\.\\d{4}\\s+)?(?=[a-zA-Z])","$1 \u00b7 ");
    }

    public RemoteViewsFactory onGetViewFactory(Intent intent){
        final boolean compact=intent!=null && intent.getBooleanExtra("compact",false);
        return new RemoteViewsFactory(){
            private volatile List<Store.Item> rows=Collections.emptyList();
            public void onCreate(){onDataSetChanged();}
            public void onDataSetChanged(){
                long now=System.currentTimeMillis();
                List<Store.Item> next=new ArrayList<>();
                for(Store.Item item:Store.items(Agenda.this))
                    if(!item.done && item.at>now)next.add(item);
                rows=next;
            }
            public int getCount(){return rows.size();}
            public RemoteViews getViewAt(int position){
                List<Store.Item> items=rows;
                if(position<0 || position>=items.size())return null;
                Store.Item item=items.get(position);
                RemoteViews row=new RemoteViews(getPackageName(),R.layout.agenda_row);
                long left=item.at-System.currentTimeMillis();
                boolean urgent=left<=3600000L;
                Date due=new Date(item.at);
                String month=new java.text.SimpleDateFormat("MMM",Locale.ENGLISH).format(due).toUpperCase(Locale.ENGLISH);
                String time=android.text.format.DateFormat.getTimeFormat(Agenda.this).format(due);
                String weekday=new java.text.SimpleDateFormat("EEE",Locale.getDefault()).format(due);
                row.setViewVisibility(R.id.tile,compact?8:0);
                row.setInt(R.id.tile,"setBackgroundResource",urgent?R.drawable.date_urgent:R.drawable.date_tile);
                row.setTextViewText(R.id.month,month);
                row.setTextViewText(R.id.day,android.text.format.DateFormat.format("d",due));
                row.setTextViewText(R.id.title,displayTitle(item.title));
                String date=compact?android.text.format.DateFormat.format("MMM d",due).toString():weekday;
                String prefix=urgent && !compact?"Due soon":date;
                row.setTextViewText(R.id.stamp,prefix+"  \u00b7  "+time);
                row.setTextColor(R.id.stamp,urgent?0xffffcb85:0xffb2d5d1);
                row.setTextViewText(R.id.time_left,timeLeft(left));
                row.setTextColor(R.id.time_left,urgent?0xffffcb85:0xff91f2d1);
                row.setContentDescription(R.id.entry,item.title+" "+item.subject+" "+item.date()+" "+timeLeft(left));
                row.setOnClickFillInIntent(R.id.entry,new Intent());
                return row;
            }
            public RemoteViews getLoadingView(){return null;}
            public int getViewTypeCount(){return 1;}
            public long getItemId(int position){return position;}
            public boolean hasStableIds(){return false;}
            public void onDestroy(){rows=Collections.emptyList();}
        };
    }
}
