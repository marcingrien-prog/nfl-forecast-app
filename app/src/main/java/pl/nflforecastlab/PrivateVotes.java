package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/** Private overlays never supply forecast probabilities, line data or settled picks. */
final class PrivateVotes {
    static final String KIND = "splot_private_v1";
    static final String FIELD = "splot_seven_v1";
    static final String CACHE = "private_ballots_v2";

    static boolean valid(JSONObject set, String id, String home, String away) {
        if (set == null || set.length() != 8 || !id.equals(set.optString("game_id"))) return false;
        for (String key : PointCheck.KEYS)
            if (!home.equals(set.optString(key)) && !away.equals(set.optString(key))) return false;
        return true;
    }

    private static String key(JSONObject g) {
        String home = g.optString("home_team"), away = g.optString("away_team");
        if (!"REG".equals(g.optString("game_type","REG")) || home.equals(away)
                || !home.matches("[A-Z]{2,3}") || !away.matches("[A-Z]{2,3}")) return "";
        String id = String.format(Locale.ROOT,"%d_%02d_%s_%s",g.optInt("season"),g.optInt("week"),away,home);
        return id.equals(g.optString("game_id")) ? id : "";
    }

    static int apply(JSONObject feed, JSONObject packet, Instant now) throws Exception {
        if (feed == null || !KIND.equals(packet.optString("kind")) ||
                feed.getInt("season") != packet.getInt("season") ||
                feed.getInt("week") != packet.getInt("week") || packet.getInt("week") < 1 ||
                packet.getInt("week") > 18) throw new Exception("Inna kolejka SPLOT");
        Instant saved = Instant.parse(packet.getString("recorded_utc"));
        if (saved.isAfter(now)) throw new Exception("Przyszła data SPLOT");
        JSONObject entries = packet.getJSONObject("entries");
        if (entries.length() == 0 || entries.length() > 16) throw new Exception("Niepełny pakiet SPLOT");
        Map<String,JSONObject> byId = new HashMap<>();
        JSONArray games = feed.getJSONArray("games");
        for (int i=0; i<games.length(); i++) {
            JSONObject g = games.getJSONObject(i);
            String id = key(g);
            if (!id.isEmpty() && byId.put(id,g)!=null) throw new Exception("Powtórzony mecz");
        }
        Map<String,JSONObject> accepted = new HashMap<>();
        Iterator<String> keys = entries.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONObject entry = entries.getJSONObject(id), set = entry.getJSONObject("votes");
            Instant start = Instant.parse(entry.getString("kickoff_utc"));
            if (!saved.isBefore(start)) throw new Exception("Głosy po rozpoczęciu meczu");
            if (!now.isBefore(start)) continue;
            JSONObject g = byId.get(id);
            if (g == null || !start.equals(RosterStatus.parse(g.optString("kickoff_utc"))) ||
                    !valid(set, id, g.optString("home_team"), g.optString("away_team")))
                throw new Exception("SPLOT nie pasuje do meczu " + id);
            if (!g.has(FIELD) || g.optBoolean("private_seven")) accepted.put(id,set);
        }
        for (String id : accepted.keySet())
            byId.get(id).put(FIELD,accepted.get(id)).put("private_seven",true);
        return accepted.size();
    }

    /** Preserve explicit, dated full-file imports across a subsequent online refresh. */
    static JSONObject fromImport(JSONObject source, Instant now) throws Exception {
        JSONArray rows=source.getJSONArray("games");
        JSONObject entries=new JSONObject();
        for (int i=0;i<rows.length();i++) {
            JSONObject g=rows.optJSONObject(i);
            if (g==null || !g.has(FIELD)) continue;
            Instant start=RosterStatus.parse(g.optString("kickoff_utc"));
            String id=key(g);
            if (start==null || !now.isBefore(start) || id.isEmpty()) continue;
            if (entries.has(id) || !valid(g.optJSONObject(FIELD),id,g.optString("home_team"),g.optString("away_team")))
                return null;
            entries.put(id,new JSONObject().put("kickoff_utc",start.toString()).put("votes",g.getJSONObject(FIELD)));
        }
        if (entries.length()==0) return null;
        return new JSONObject().put("kind",KIND).put("season",source.optInt("season")).put("week",source.optInt("week"))
                .put("recorded_utc",now.toString()).put("entries",entries);
    }

    static void clear(JSONObject feed) {
        JSONArray rows = feed == null ? null : feed.optJSONArray("games");
        for (int i=0; rows!=null && i<rows.length(); i++) {
            JSONObject g=rows.optJSONObject(i);
            if (g!=null && g.optBoolean("private_seven")) { g.remove(FIELD); g.remove("private_seven"); }
        }
    }
}
