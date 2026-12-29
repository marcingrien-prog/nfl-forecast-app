package pl.nflforecastlab;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.util.List;

/** Keeps first/last picks plus a bounded pre-kickoff probability history on this device only. */
final class ForecastLog {
    static void capture(Context context, JSONObject feed, JSONArray fixtures, JSONArray results) {
        if (feed == null) return;
        JSONArray list = feed.optJSONArray("games");
        if (list == null) return;
        SharedPreferences store = context.getSharedPreferences("private_predictions_v1", Context.MODE_PRIVATE);
        Instant now = Instant.now();
        List<JSONObject> games = GameCalendar.select(feed, fixtures, results, now).ready;
        SharedPreferences.Editor records = store.edit();
        for (JSONObject g : games) {
            String id=g.optString("game_id");
            if (!id.matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}")) continue;
            try {
                Instant start=Instant.parse(g.getString("kickoff_utc"));
                if (!now.isBefore(start)) continue;
                Instant snapshot = Instant.parse(feed.getString("source_retrieved_utc"));
                if (snapshot.isAfter(now)) continue;
                Reliability r=Reliability.of(g);
                if (!r.available) continue;
                SevenPick pick=SevenPick.of(g);
                JSONObject row=new JSONObject().put("observed",now.toString()).put("kickoff",start.toString())
                        .put("prob_home",g.getDouble("prob_home")).put("adjusted_home",RosterOdds.probability(g)).put("rank",Reliability.rank(g,games))
                        .put("featured",r.featured).put("pick",pick.winner).put("voted",pick.voted)
                        .put("snapshot",feed.optString("source_retrieved_utc"));
                row.put("warning_v1",new StudioModel(g,StudioData.read(context),true).key());
                if (Double.isFinite(g.optDouble("away_points"))&&Double.isFinite(g.optDouble("home_points")))
                    row.put("away_points",g.optDouble("away_points")).put("home_points",g.optDouble("home_points"));
                // Frozen 2026 coefficient fitted on 2016–25, v52. Never exposed as live odds.
                if (r.lastWeek && g.optInt("season")==2026 && r.chance>=.65) {
                    double shadow=1/(1+(1-r.chance)/r.chance*Math.exp(.28081370907160585));
                    row.put("shadow_favorite",Math.min(.99,Math.max(r.chance-.10,shadow)));
                }
                if (pick.winner.isEmpty()) continue;
                if(pick.comparison!=null) {
                    row.put("classic96",pick.original).put("alternative96",pick.alternative)
                            .put("before96",pick.comparison.before).put("after96",pick.comparison.after)
                            .put("active96",pick.comparison.enabled);
                }
                double trial=ScoreTrial.estimate(g);
                if (Double.isFinite(trial)) row.put("trial95",trial);
                JSONObject roster=g.optJSONObject("availability_v1");
                if (roster!=null) row.put("roster_checked",roster.optString("checked"));
                if (pick.voted) row.put("ballot",g.optJSONObject("splot_seven_v1"))
                        .put("vote_source",g.optBoolean("private_seven") ? "private_import" : "feed");
                if (!store.contains(id)) records.putString(id,row.toString());
                String key=DeviceReport.LAST+id;
                if (store.contains(key)) {
                    JSONObject last=new JSONObject(store.getString(key,"{}"));
                    if (!now.isAfter(Instant.parse(last.getString("observed")))
                            || snapshot.isBefore(Instant.parse(last.getString("snapshot")))) continue;
                }
                records.putString(key,row.toString());
                ProbabilityHistory trail = new ProbabilityHistory(g, now);
                String historyKey = ProbabilityHistory.PREFIX + id;
                trail.restore(store.getString(historyKey, "{}"));
                trail.saved(store.getString(id, "{}"));
                trail.saved(store.getString(key, "{}"));
                trail.saved(row.toString());
                records.putString(historyKey, trail.serialize());
            } catch (Exception malformed) { /* No dated forecast, no retrospective entry. */ }
        }
        records.apply();
    }
}
