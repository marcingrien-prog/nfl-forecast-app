package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

/** A read-only join of dated phone picks with the official settlement. No backfill. */
final class DeviceReport {
    static final String LAST = "last/";
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");

    static JSONObject build(JSONObject feed, Map<String, ?> log, String prefix, Instant now) {
        JSONArray rows = feed.optJSONArray("games");
        if (rows == null || log.isEmpty()) return null;
        JSONObject seasons = new JSONObject(), total = new JSONObject();
        JSONArray games = new JSONArray();
        HashSet<String> seen = new HashSet<>();
        for (int i=0; i<rows.length(); i++) {
            JSONObject source = rows.optJSONObject(i);
            if (source == null) continue;
            String id = source.optString("game_id");
            Object raw = log.get(prefix + id);
            if (!(raw instanceof String) || seen.contains(id)) continue;
            try {
                JSONObject saved = new JSONObject((String)raw);
                String home = source.getString("home_team"), away = source.getString("away_team");
                int year = source.getInt("season"), week = source.getInt("week");
                if (!id.matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}") || home.equals(away)
                        || !id.equals(String.format(Locale.ROOT,"%d_%02d_%s_%s",year,week,away,home))) continue;
                Instant observed = Instant.parse(saved.getString("observed"));
                Instant start = Instant.parse(saved.getString("kickoff"));
                Instant snapshot = Instant.parse(saved.getString("snapshot"));
                if (!observed.isBefore(start) || observed.isAfter(now) || snapshot.isAfter(observed)
                        || !start.atZone(EASTERN).toLocalDate().toString().equals(source.getString("game_date"))) continue;
                if (source.has("kickoff_utc") && !start.equals(Instant.parse(source.getString("kickoff_utc")))) continue;
                double base = saved.getDouble("prob_home"), adjusted = saved.getDouble("adjusted_home");
                if (!(base >= 0 && base <= 1 && adjusted >= 0 && adjusted <= 1)) continue;
                String pick = saved.getString("pick");
                boolean voted = saved.getBoolean("voted");
                if (!pick.equals(home) && !pick.equals(away)) continue;
                if (!voted && (adjusted == .5 || !pick.equals(adjusted > .5 ? home : away))) continue;
                JSONObject game = new JSONObject().put("game_id",id).put("season",year).put("week",week)
                        .put("home_team",home).put("away_team",away).put("prob_home",adjusted)
                        .put("base",base).put("phone",pick).put("voted",voted).put("observed",observed.toString());
                double trial = saved.optDouble("trial95",Double.NaN);
                if (year==2026 && trial>.35 && trial<.65 && base>.35 && base<.65)
                    game.put("trial95",trial);
                String status = "pending";
                if (source.has("home_score") || source.has("away_score")) {
                    int h = source.getInt("home_score"), a = source.getInt("away_score");
                    if (h < 0 || a < 0 || now.isBefore(start)) continue;
                    game.put("home_score",h).put("away_score",a);
                    status = h == a ? "tie" : pick.equals(h>a ? home : away) ? "hit" : "miss";
                } else if (!"pending".equals(source.optString("status"))) continue;
                game.put("status",status);
                String season = Integer.toString(year);
                if (!seasons.has(season)) seasons.put(season,new JSONObject());
                count(seasons.getJSONObject(season),game);
                count(total,game);
                games.put(game);
                seen.add(id);
            } catch (Exception invalid) { /* Skip a single malformed or incomplete record. */ }
        }
        if (games.length() == 0) return null;
        try {
            return new JSONObject().put("games",games).put("summary",total).put("seasons",seasons)
                    .put("checked_utc",feed.optString("checked_utc")).put("supplemented",feed.optBoolean("supplemented"));
        } catch (Exception invalid) { return null; }
    }

    private static void add(JSONObject obj, String key) throws Exception {
        obj.put(key,obj.optInt(key)+1);
    }

    private static void count(JSONObject stats, JSONObject game) throws Exception {
        String status = game.getString("status");
        add(stats,"games");
        add(stats,status);
        if ("pending".equals(status)) return;
        add(stats,"completed");
        if ("tie".equals(status)) return;
        boolean hit = "hit".equals(status);
        int n = stats.optInt("hit") + stats.optInt("miss");
        stats.put("accuracy",(double)stats.optInt("hit")/n);
        boolean homeWon = game.getInt("home_score") > game.getInt("away_score");
        double base = game.getDouble("base"), adjusted = game.getDouble("prob_home");
        double residual = adjusted - (homeWon ? 1 : 0);
        stats.put("brier",(stats.optDouble("brier",0)*(n-1)+residual*residual)/n);
        if (Math.max(adjusted,1-adjusted)>=.65) {
            add(stats,"strong");
            if (!hit) add(stats,"strong_miss");
        }
        if (game.has("trial95")) {
            double trial = game.getDouble("trial95"), target = homeWon ? 1 : 0;
            add(stats,"tested");
            stats.put("loss_base",stats.optDouble("loss_base",0)+(base-target)*(base-target));
            stats.put("loss_trial",stats.optDouble("loss_trial",0)+(trial-target)*(trial-target));
        }
        if (base != .5) {
            add(stats,"paired");
            boolean before = (base > .5) == homeWon;
            if (before) add(stats,"base_hits");
            if (hit != before) add(stats,hit ? "fixed" : "lost");
        }
    }
}
