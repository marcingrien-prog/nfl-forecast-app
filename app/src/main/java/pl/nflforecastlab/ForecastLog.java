package pl.nflforecastlab;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.util.ArrayList;

/** Keeps the first observed pre-kickoff snapshot on this device only. */
final class ForecastLog {
    static void capture(Context context, JSONObject feed) {
        if (feed == null) return;
        JSONArray list = feed.optJSONArray("games");
        if (list == null) return;
        SharedPreferences store = context.getSharedPreferences("private_predictions_v1", Context.MODE_PRIVATE);
        ArrayList<JSONObject> games = new ArrayList<>();
        for (int i=0; i<list.length(); i++) {
            JSONObject g=list.optJSONObject(i);
            if (g!=null) games.add(g);
        }
        Instant now = Instant.now();
        SharedPreferences.Editor records = store.edit();
        for (JSONObject g : games) {
            String id=g.optString("game_id");
            if (!id.matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}") || store.contains(id)) continue;
            try {
                Instant start=Instant.parse(g.getString("kickoff_utc"));
                if (!now.isBefore(start)) continue;
                Reliability r=Reliability.of(g);
                if (!r.available) continue;
                SevenPick pick=SevenPick.of(g);
                JSONObject row=new JSONObject().put("observed",now.toString()).put("kickoff",start.toString())
                        .put("prob_home",g.getDouble("prob_home")).put("adjusted_home",RosterOdds.probability(g)).put("rank",Reliability.rank(g,games))
                        .put("featured",r.featured).put("pick",pick.winner).put("voted",pick.voted)
                        .put("snapshot",feed.optString("source_retrieved_utc"));
                // Frozen 2026 coefficient fitted on 2016–25, v52. Never exposed as live odds.
                if (r.lastWeek && g.optInt("season")==2026 && r.chance>=.65) {
                    double shadow=1/(1+(1-r.chance)/r.chance*Math.exp(.28081370907160585));
                    row.put("shadow_favorite",Math.min(.99,Math.max(r.chance-.10,shadow)));
                }
                records.putString(id,row.toString());
            } catch (Exception malformed) { /* No dated forecast, no retrospective entry. */ }
        }
        records.apply();
    }
}
