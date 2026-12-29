package pl.nflforecastlab;

import android.content.Context;
import org.json.JSONObject;
import java.io.*;

final class StudioData {
    static final String URL="https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/";
    private static volatile JSONObject current;
    static JSONObject read(Context c){
        if(current!=null)return current;
        String saved=c.getSharedPreferences("studio",0).getString("archive",null);
        if(saved!=null)try{return install(saved);}catch(Exception ignored){}
        try(InputStream f=c.getAssets().open("studio.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=f.read(buf))!=-1)out.write(buf,0,n);
            return install(out.toString("UTF-8"));
        }catch(Exception e){return new JSONObject();}
    }
    static synchronized JSONObject install(String raw)throws Exception{
        if(raw.length()>1200000)throw new IOException();
        JSONObject candidate=new JSONObject(raw);
        if(candidate.optInt("schema")!=1||candidate.getJSONArray("past").length()<3000||
            candidate.optJSONObject("live")==null||candidate.optJSONObject("events")==null)throw new IOException();
        current=candidate;
        return candidate;
    }
    static void update(Context c,String raw)throws Exception{
        install(raw);
        c.getSharedPreferences("studio",0).edit().putString("archive",raw).apply();
    }
}
