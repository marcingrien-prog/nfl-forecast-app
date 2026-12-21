package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Supplement only pending records, never overwrite a settled score or a stored prediction. */
final class RecentSettlement {
    static JSONObject merge(JSONObject report, JSONArray recent, Instant now) {
        if (report==null || recent==null || recent.length()==0) return report;
        Map<String,JSONObject> byId = new HashMap<>();
        for (int i=0;i<recent.length();i++) {
            JSONObject r = recent.optJSONObject(i);
            if (r==null) continue;
            String id=r.optString("game_id");
            byId.put(id,byId.containsKey(id)?null:r);
        }
        try {
            JSONArray games=report.getJSONArray("games");
            JSONArray updated=new JSONArray();
            JSONObject seasons=new JSONObject(report.getJSONObject("seasons").toString());
            JSONObject total=new JSONObject(report.getJSONObject("summary").toString());
            boolean changed=false, supplemented=false;
            for (int i=0;i<games.length();i++) {
                JSONObject g=games.getJSONObject(i);
                JSONObject result=byId.get(g.optString("game_id"));
                if (result==null || !matches(g,result,now)) {
                    updated.put(g);
                    continue;
                }
                JSONObject copy=new JSONObject(g.toString());
                copy.put("kickoff_utc",result.getString("kickoff_utc"));
                changed=true;
                if ("pending".equals(g.optString("status")) && !g.has("home_score") && !g.has("away_score")) {
                    int h=result.getInt("home_score"), a=result.getInt("away_score");
                    copy.put("home_score",h).put("away_score",a);
                    settle(copy,h,a);
                    JSONObject components=copy.optJSONObject("components");
                    if (components!=null) {
                        for (String key:new String[]{"elo","situational"}) {
                            JSONObject part=components.optJSONObject(key);
                            if(part!=null) settle(part,h,a);
                        }
                    }
                    add(total,copy,h,a);
                    add(seasons.getJSONObject(Integer.toString(g.getInt("season"))),copy,h,a);
                    supplemented=true;
                }
                updated.put(copy);
            }
            if (!changed) return report;
            return new JSONObject().put("checked_utc",report.optString("checked_utc"))
                    .put("seasons",seasons).put("summary",total).put("games",updated)
                    .put("supplemented",supplemented || report.optBoolean("supplemented"));
        } catch (Exception inconsistent) { return report; }
    }

    private static boolean matches(JSONObject old,JSONObject result,Instant now) {
        try {
            String id=String.format(Locale.ROOT,"%d_%02d_%s_%s",old.getInt("season"),old.getInt("week"),
                    old.getString("away_team"),old.getString("home_team"));
            if(!id.equals(old.getString("game_id")) || result.getInt("season")!=old.getInt("season")
                    || !old.getString("home_team").equals(result.getString("home_team"))
                    || !old.getString("away_team").equals(result.getString("away_team"))
                    || !old.getString("game_date").equals(result.getString("gameday"))
                    || !result.getString("away_score").matches("[0-9]{1,3}")
                    || !result.getString("home_score").matches("[0-9]{1,3}"))return false;
            Instant start=Instant.parse(result.getString("kickoff_utc"));
            return start.isBefore(now) && Instant.parse(old.getString("recorded_utc")).isBefore(start)
                    && (!old.has("kickoff_utc") || start.equals(Instant.parse(old.getString("kickoff_utc"))))
                    && start.atZone(ZoneId.of("America/New_York")).toLocalDate().toString().equals(old.getString("game_date"));
        } catch (Exception invalid) { return false; }
    }

    private static void settle(JSONObject row,int h,int a)throws Exception {
        double p=row.getDouble("prob_home");
        if (!(p>=0 && p<=1)) throw new IllegalArgumentException();
        row.put("status",h==a?"tie":p==.5?"no_pick":(p>.5)==(h>a)?"hit":"miss");
    }

    private static void inc(JSONObject obj,String key)throws Exception {
        obj.put(key,obj.optInt(key)+1);
    }

    private static void add(JSONObject stats,JSONObject game,int h,int a)throws Exception {
        int n=stats.getInt("completed"), pending=stats.getInt("pending");
        if(pending<=0) throw new IllegalArgumentException();
        stats.put("pending",pending-1).put("completed",n+1);
        inc(stats,game.getString("status"));
        int hits=stats.optInt("hit"), rated=hits+stats.optInt("miss");
        if (rated>0) stats.put("accuracy",(double)hits/rated);
        double error=game.getDouble("prob_home")-(h==a?.5:h>a?1:0);
        double points=(Math.abs(game.getDouble("home_points")-h)+Math.abs(game.getDouble("away_points")-a))/2;
        stats.put("brier",((n>0?stats.getDouble("brier")*n:0)+error*error)/(n+1));
        stats.put("point_mae",((n>0?stats.getDouble("point_mae")*n:0)+points)/(n+1));
        JSONObject parts=game.optJSONObject("components"), score=stats.optJSONObject("component_comparison");
        if(parts==null || score==null || h==a)return;
        JSONObject elo=parts.optJSONObject("elo"), situ=parts.optJSONObject("situational");
        if(elo==null || situ==null || elo.optDouble("prob_home")==.5 || situ.optDouble("prob_home")==.5)return;
        boolean e="hit".equals(elo.getString("status")), s="hit".equals(situ.getString("status"));
        inc(score,"comparable");
        if(e)inc(score,"elo_hits");
        if(s)inc(score,"situational_hits");
        if(e!=s) {
            inc(score,"disagreements");
            inc(score,e?"elo_disagreement_hits":"situational_disagreement_hits");
        }
    }
}
