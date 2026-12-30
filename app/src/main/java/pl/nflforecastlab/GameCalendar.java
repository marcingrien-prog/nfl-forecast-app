package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Schedule rows never enter the prediction feed, history, or performance calculations. */
final class GameCalendar {
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");
    private static final String CLUBS = " ARI ATL BAL BUF CAR CHI CIN CLE DAL DEN DET GB HOU IND JAX KC"
            + " LA LAR LAC LV MIA MIN NE NO NYG NYJ PHI PIT SEA SF TB TEN WAS WSH ";
    String playoffField = "";
    final JSONArray results = new JSONArray();
    final JSONArray fixtures = new JSONArray();
    // Retain unscored starts for conflict checks even when they are no longer upcoming.
    private final List<JSONObject> started = new ArrayList<>();
    final Map<String,JSONObject> lines = new HashMap<>();

    private static ArrayList<String> csvFields(String line) {
        ArrayList<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') { field.append('"'); i++; }
                else quoted = !quoted;
            } else if (c == ',' && !quoted) { fields.add(field.toString()); field.setLength(0); }
            else field.append(c);
        }
        fields.add(field.toString());
        return fields;
    }

    private static boolean named(JSONObject game) {
        String home = game.optString("home_team"), away = game.optString("away_team");
        return !home.equals(away) && CLUBS.contains(" " + home + " ") && CLUBS.contains(" " + away + " ");
    }

    static GameCalendar parse(String csv, Instant now) throws Exception {
        GameCalendar calendar = new GameCalendar();
        String[] records = csv.replace("\uFEFF", "").split("\r?\n");
        ArrayList<String> header = csvFields(records[0]);
        Map<String,Integer> index = new HashMap<>();
        for (int i = 0; i < header.size(); i++) index.put(header.get(i), i);
        String[] columns = {"game_id", "season", "game_type", "week", "gameday", "home_team", "away_team", "home_score", "away_score"};
        for (String column : columns) if (!index.containsKey(column)) throw new Exception("Brak kolumny " + column);
        List<JSONObject> scores = new ArrayList<>();
        int latest = 0;
        for (int i = 1; i < records.length; i++) {
            ArrayList<String> row = csvFields(records[i]);
            if (row.size() < header.size()) continue;
            String type = row.get(index.get("game_type"));
            if (!"REG".equals(type) && !"WC".equals(type) && !"DIV".equals(type) && !"CON".equals(type) && !"SB".equals(type)) continue;
            boolean home = !row.get(index.get("home_score")).isEmpty();
            boolean away = !row.get(index.get("away_score")).isEmpty();
            if (home != away) continue;
            int season = Integer.parseInt(row.get(index.get("season")));
            if (home && season < latest) continue;
            JSONObject item = new JSONObject();
            for (String column : columns) item.put(column, row.get(index.get(column)));
            for (String info : new String[]{"stadium","location"})
                if (index.containsKey(info)) item.put(info,row.get(index.get(info)));
            if (index.containsKey("gametime")) {
                String time = row.get(index.get("gametime"));
                try {
                    LocalDateTime start = LocalDateTime.parse(item.getString("gameday") + "T" + time);
                    item.put("kickoff_utc", start.atZone(EASTERN).toInstant().toString());
                } catch (java.time.DateTimeException unknown) { /* Date only. */ }
            }
            if (home) {
                if (season > latest) { latest = season; scores.clear(); }
                scores.add(item);
            } else if (named(item) && item.optInt("week") > 0) {
                String id = item.optString("game_id");
                if (id.isEmpty()) continue;
                item.put("schedule_checked_utc", now.toString());
                if (!upcoming(item, now)) {
                    Instant known = expiry(item);
                    if (item.has("kickoff_utc") && known != null && known.isAfter(now.minusSeconds(7 * 86400L)))
                        calendar.started.add(item);
                    continue;
                }
                if (index.containsKey("gametime")) item.put("gametime", row.get(index.get("gametime")));
                if (index.containsKey("spread_line")) item.put("spread_line", row.get(index.get("spread_line")));
                calendar.lines.put(id, calendar.lines.containsKey(id) ? null : item);
            }
        }
        for (JSONObject entry : calendar.lines.values()) {
            if (entry == null) continue;
            JSONObject fixture = new JSONObject();
            for (String key : new String[]{"game_id","season","week","game_type","home_team","away_team","gameday","kickoff_utc","schedule_checked_utc","stadium","location"}) {
                if (entry.has(key)) fixture.put(key, entry.get(key));
            }
            calendar.fixtures.put(fixture);
        }
        calendar.playoffField = Playoff.projection(scores,latest);
        scores.sort(Comparator.comparing(GameCalendar::expiry,
                Comparator.nullsLast(Comparator.reverseOrder())));
        for (int i = 0; i < Math.min(32, scores.size()); i++) calendar.results.put(scores.get(i));
        return calendar;
    }

    JSONArray snapshot() {
        JSONArray rows = new JSONArray();
        for (int i=0; i<fixtures.length(); i++) rows.put(fixtures.optJSONObject(i));
        for (JSONObject g : started) rows.put(g);
        return rows;
    }

    static boolean sameSlot(JSONObject game, JSONObject fixture) {
        if (!game.optString("home_team").equals(fixture.optString("home_team")) ||
                !game.optString("away_team").equals(fixture.optString("away_team"))) return false;
        Instant feedTime = RosterStatus.parse(game.optString("kickoff_utc"));
        Instant scheduled = RosterStatus.parse(fixture.optString("kickoff_utc"));
        if (scheduled == null && feedTime == null)
            return game.optString("gameday").equals(fixture.optString("gameday"));
        return scheduled != null && scheduled.equals(feedTime);
    }

    static Instant expiry(JSONObject game) {
        try {
            return Instant.parse(game.optString("kickoff_utc"));
        } catch (java.time.DateTimeException missing) {
            try {
                return LocalDate.parse(game.optString("gameday")).plusDays(1).atStartOfDay(EASTERN).toInstant();
            } catch (java.time.DateTimeException unknown) { return null; }
        }
    }

    private static boolean upcoming(JSONObject game, Instant now) {
        Instant expiry = expiry(game);
        return expiry != null && expiry.isAfter(now);
    }

    static final class Round {
        final List<JSONObject> ready = new ArrayList<>();
        final List<JSONObject> waiting = new ArrayList<>();
        // Unforecast fixtures across all rounds. Keep the existing single-round lists
        // for history, alerts, coverage and prediction calculations.
        final List<JSONObject> scheduled = new ArrayList<>();
        Instant nextChange;
    }

    static Round select(JSONObject feed, JSONArray fixtures, JSONArray results, Instant now) {
        Round round = new Round();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < results.length(); i++) {
            JSONObject result = results.optJSONObject(i);
            if (result != null) seen.add(result.optString("game_id"));
        }
        Map<String,JSONObject> slots = new HashMap<>();
        for (int i=0; i<fixtures.length(); i++) {
            JSONObject slot = fixtures.optJSONObject(i);
            if (slot != null) slots.put(slot.optString("game_id"), slot);
        }
        Instant calculated = feed == null ? null : RosterStatus.parse(feed.optString("source_retrieved_utc"));
        JSONArray games = feed == null ? null : feed.optJSONArray("games");
        for (int i = 0; games != null && i < games.length(); i++) {
            JSONObject game = games.optJSONObject(i);
            if (game == null) continue;
            String id = game.optString("game_id");
            JSONObject fixture = slots.get(id);
            if (fixture != null && !sameSlot(game, fixture)) {
                Instant checked = RosterStatus.parse(fixture.optString("schedule_checked_utc"));
                // A revised fixture suspends a stale pick. Never transplant its probability.
                if (checked == null || calculated == null || calculated.isAfter(now) ||
                        !calculated.isAfter(checked)) continue;
                if (!upcoming(game, now)) seen.add(id);
            }
            if (!upcoming(game, now)) continue;
            double p = game.optDouble("prob_home");
            if (p >= 0 && p <= 1 && seen.add(game.optString("game_id"))) round.ready.add(game);
        }
        Comparator<JSONObject> order = Comparator.comparing(GameCalendar::expiry)
                .thenComparing(game -> game.optString("game_id"));
        round.ready.sort(order);
        List<JSONObject> candidates = round.scheduled;
        for (int i = 0; i < fixtures.length(); i++) {
            JSONObject game = fixtures.optJSONObject(i);
            if (game != null && named(game) && upcoming(game, now)
                    && seen.add(game.optString("game_id"))) candidates.add(game);
        }
        candidates.sort(order);
        if (!candidates.isEmpty()) {
            JSONObject first = round.ready.isEmpty() ? candidates.get(0) : round.ready.get(0);
            for (JSONObject game : candidates) {
                if (first.optInt("season") == game.optInt("season") && first.optInt("week") == game.optInt("week"))
                    round.waiting.add(game);
            }
        }
        if (!round.ready.isEmpty()) round.nextChange = expiry(round.ready.get(0));
        if (!round.waiting.isEmpty()) {
            Instant first = expiry(round.waiting.get(0));
            if (round.nextChange == null || first.isBefore(round.nextChange)) round.nextChange = first;
        }
        return round;
    }
}
