package app.duemate.local;

import android.content.*;
import android.app.job.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

final class Store {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("private",0); }
    static final class Item {
        final String title, subject, id;
        final boolean done;
        final long at;
        Item(JSONObject obj) throws JSONException {
            title=obj.getString("title"); subject=obj.getString("subject"); id=obj.getString("id");
            at=obj.getLong("at"); done=obj.getBoolean("done");
        }
        String date() {
            return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM d · HH:mm"));
        }
        String relative(long now) {
            long m=Math.max(1,(long)Math.ceil(Math.abs(at-now)/60000.0));
            String span=m>=1440 ? m/1440+"d "+m%1440/60+"h" : m>=60 ? m/60+"h "+m%60+"m" : m+"m";
            return at<=now ? span+" late" : "In "+span;
        }
    }
    static List<Item> parse(String data) throws JSONException {
        JSONObject obj=new JSONObject(data);
        if(obj.getInt("version")!=1 || obj.getLong("synced")<=0) throw new JSONException("version");
        JSONArray array=obj.getJSONArray("items");
        List<Item> items=new ArrayList<>();
        for(int i=0;i<array.length();i++) items.add(new Item(array.getJSONObject(i)));
        items.sort(Comparator.comparingLong(x -> x.at));
        return items;
    }
    static List<Item> items(Context c) {
        try { return parse(prefs(c).getString("data","")); }
        catch(JSONException e) { return new ArrayList<>(); }
    }
    static String stamp(Context c) {
        long t=prefs(c).getLong("synced",0);
        if(t==0) return "Waiting for first sync";
        String prefix=System.currentTimeMillis()-t>86400000L ? "Stale · " : "Synced · ";
        return prefix+Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"));
    }
    static String read(InputStream in,int max) throws IOException {
        return new String(bytes(in,max),"UTF-8");
    }
    static byte[] bytes(InputStream in,int max) throws IOException {
        try(InputStream stream=in; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=stream.read(buf))!=-1;){
                if(out.size()+n>max) throw new IOException();
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    static boolean wifi(Context c) {
        try { return new JSONObject(prefs(c).getString("pair","")).optBoolean("wifi",false); }
        catch(JSONException e){ return false; }
    }
    static void schedule(Context c) {
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(!wifi(c)){
            scheduler.cancel(42);
            return;
        }
        if(scheduler.getPendingJob(42)==null)
            scheduler.schedule(new JobInfo.Builder(42,new ComponentName(c,Poll.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPersisted(true).setPeriodic(900000L).build());
    }
    static synchronized void pair(Context c,String data) throws Exception {
        JSONObject config=new JSONObject(data);
        if(Base64.getDecoder().decode(config.getString("key")).length!=32 ||
           !config.getString("host").matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}") ||
           !InetAddress.getByName(config.getString("host")).isSiteLocalAddress()) throw new IOException();
        if(!prefs(c).edit().putString("pair",config.toString()).commit())throw new IOException();
        schedule(c);
    }

    static synchronized void sync(Context c,String pairing) throws Exception {
        SharedPreferences p=prefs(c);
        JSONObject config=new JSONObject(pairing==null?p.getString("pair",""):pairing);
        if(!config.optBoolean("wifi",false))throw new IOException();
        String host=config.getString("host");
        if(!host.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}") || !InetAddress.getByName(host).isSiteLocalAddress())
            throw new IOException();
        byte[] key=Base64.getDecoder().decode(config.getString("key"));
        if(key.length!=32) throw new IOException();
        HttpURLConnection conn=(HttpURLConnection)new URL("http",host,43821,"/v1").openConnection(Proxy.NO_PROXY);
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(5000); conn.setReadTimeout(5000); conn.setUseCaches(false);
        byte[] msg;
        try {
            if(conn.getResponseCode()!=200) throw new IOException();
            msg=bytes(conn.getInputStream(),2097152);
        } finally { conn.disconnect(); }
        accept(c,msg);
    }
    static synchronized void accept(Context c,byte[] msg) throws Exception {
        SharedPreferences p=prefs(c);
        JSONObject config=new JSONObject(p.getString("pair",""));
        byte[] key=Base64.getDecoder().decode(config.getString("key"));
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,msg,0,12));
        String data=Crypto.open(cipher,msg);
        parse(data);
        long t=new JSONObject(data).getLong("synced");
        if(t<p.getLong("synced",0)) throw new IOException();
        if(!p.edit().putString("pair",config.toString()).putString("data",data).putLong("synced",t).commit())
            throw new IOException();
        schedule(c);
        Widget.refresh(c);
    }
}
