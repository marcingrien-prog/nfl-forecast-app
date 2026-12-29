package pl.nflforecastlab;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import android.widget.Toast;
import org.json.*;
import java.net.*;
import java.io.*;
import java.time.*;
import java.util.*;

/** One opt-in job for all watched games. Reports and preferences stay on device. */
public final class MatchAlerts extends JobService {
    static final int REQUEST=583, JOB=8651;
    static final String CHANNEL="match_reports_v1";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("watched_games_v1",0);}
    static boolean enabled(Context a,String id){return prefs(a).contains(id);}
    static NotificationManager manager(Context c){return (NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);}
    static JobScheduler jobs(Context c){return (JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);}
    static boolean restore(Context context){
        SharedPreferences store=prefs(context);
        for(String id:store.getAll().keySet())try{
            JSONObject row=new JSONObject(store.getString(id,"{}"));
            if(!Instant.parse(row.getString("kickoff_utc")).isAfter(Instant.now()))store.edit().remove(id).apply();
        }catch(Exception e){store.edit().remove(id).apply();}
        if(store.getAll().isEmpty())return true;
        JobScheduler scheduler=jobs(context);
        return scheduler.getPendingJob(JOB)!=null||scheduler.schedule(new JobInfo.Builder(JOB,new ComponentName(context,MatchAlerts.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L).build())==JobScheduler.RESULT_SUCCESS;
    }
    static void toggle(Activity a,JSONObject game){
        String id=game.optString("game_id");
        if(enabled(a,id)){
            prefs(a).edit().remove(id).apply();
            if(prefs(a).getAll().isEmpty())jobs(a).cancel(JOB);
            return;
        }
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},REQUEST);return;
        }
        try{
            NotificationManager m=manager(a);
            m.createNotificationChannel(new NotificationChannel(CHANNEL,"Zmiany składów NFL",NotificationManager.IMPORTANCE_DEFAULT));
            if(!m.areNotificationsEnabled()||m.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)
                throw new IllegalStateException();
            Instant kick=Instant.parse(game.getString("kickoff_utc"));
            if(!kick.isAfter(Instant.now()))return;
            JSONObject stub=new JSONObject();
            for(String key:new String[]{"game_id","kickoff_utc","away_team","home_team"})stub.put(key,game.getString(key));
            stub.put("availability_v1",game.optJSONObject("availability_v1"));
            stub.put("last",fingerprint(stub));
            stub.remove("availability_v1");
            prefs(a).edit().putString(id,stub.toString()).apply();
            if(!restore(a))throw new IllegalStateException();
            Toast.makeText(a,"Obserwujesz zmiany w składach.",Toast.LENGTH_SHORT).show();
        }catch(Exception e){
            prefs(a).edit().remove(id).apply();
            Toast.makeText(a,"Brak powiadomień. Sprawdź uprawnienia aplikacji.",Toast.LENGTH_LONG).show();
        }
    }
    static String fingerprint(JSONObject g){
        RosterStatus status=RosterStatus.of(g);
        Set<String> details=new TreeSet<>(status.warnings);
        details.addAll(status.info);
        JSONObject sides=StudioModel.child(StudioModel.child(g,"availability_v1"),"teams");
        for(String team:new String[]{g.optString("away_team"),g.optString("home_team")}){
            JSONObject data=StudioModel.child(sides,team);
            if(!data.optBoolean("coverage"))continue;
            for(String k:new String[]{"line","defense","qb"})
                for(String s:RosterStatus.names(data.optJSONArray(k)))details.add(team+" "+k+" "+s);
        }
        return String.join("\n",details);
    }
    private volatile Thread worker;
    @Override public boolean onStartJob(JobParameters args){
        worker=new Thread(()->{
            try{check();}catch(Exception ignored){/* Keep last report until a verified update. */}
            if(Thread.currentThread()==worker){
                jobFinished(args,false);
                if(prefs(this).getAll().isEmpty())jobs(this).cancel(JOB);
            }
        });
        worker.start();return true;
    }
    @Override public boolean onStopJob(JobParameters args){
        Thread t=worker;worker=null;if(t!=null)t.interrupt();return true;
    }
    private void check()throws Exception{
        List<JSONObject> watching=new ArrayList<>();
        Instant now=Instant.now();
        for(String key:prefs(this).getAll().keySet()){
            JSONObject watch=new JSONObject(prefs(this).getString(key,"{}"));
            Instant k=RosterStatus.parse(watch.optString("kickoff_utc"));
            if(k==null||!k.isAfter(now)){prefs(this).edit().remove(key).apply();continue;}
            if(k.isBefore(now.plusSeconds(48*3600)))watching.add(watch);
        }
        if(watching.isEmpty())return;
        HttpURLConnection conn=(HttpURLConnection)new URL(StudioData.URL+"availability.json").openConnection();
        conn.setConnectTimeout(12000);conn.setReadTimeout(15000);
        JSONObject reports;
        try(InputStream input=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;
            while((n=input.read(buf))!=-1){if(out.size()+n>1000000)return;out.write(buf,0,n);}
            reports=new JSONObject(out.toString("UTF-8"));
        }finally{conn.disconnect();}
        for(JSONObject watch:watching){
            String key=watch.getString("game_id");
            JSONObject update=reports.optJSONObject(key);
            if(update==null||!key.equals(update.optString("game_id")))continue;
            watch.put("availability_v1",update);
            RosterStatus status=RosterStatus.of(watch);
            if(status.checked==null||status.partial||status.checked.isBefore(now.minusSeconds(86400)))continue;
            String next=fingerprint(watch);
            if(next.equals(watch.optString("last"))||Thread.currentThread()!=worker||!enabled(this,key))continue;
            watch.remove("availability_v1");watch.put("last",next);
            Intent intent=new Intent(this,MainActivity.class).putExtra("show_game",key).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent tap=PendingIntent.getActivity(this,key.hashCode(),intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            String body=status.warnings.isEmpty()?"Zmieniono raport. Otwórz składy przed meczem.":status.warnings.iterator().next();
            Notification msg=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(watch.optString("away_team")+" – "+watch.optString("home_team")+"  •  Zmiana składu")
                .setContentText(body).setContentIntent(tap).setAutoCancel(true).build();
            if(manager(this).areNotificationsEnabled()){
                manager(this).notify(key.hashCode(),msg);
                prefs(this).edit().putString(key,watch.toString()).apply();
            }
        }
    }
}
