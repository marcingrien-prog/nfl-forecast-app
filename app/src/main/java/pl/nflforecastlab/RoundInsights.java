package pl.nflforecastlab;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** An editorial order on existing forecasts. Does not change the winner or probabilities. */
final class RoundInsights {
    final List<Entry> radar = new ArrayList<>();
    Entry spotlight;

    static final class Entry {
        final JSONObject game;
        final double home;
        final SevenPick pick;
        final String warning;
        final int priority;

        Entry(JSONObject g) {
            game = g;
            home = RosterOdds.probability(g);
            pick = SevenPick.of(g);
            String host = g.optString("home_team"), guest = g.optString("away_team");
            String fav = home > .5 ? host : guest;
            double elo = g.optDouble("prob_home_elo", Double.NaN);
            double situ = g.optDouble("prob_home_situational", Double.NaN);
            if (pick.voted && home != .5 && !pick.original.equals(fav)) {
                priority = 0;
                warning = "Model wybiera " + fav + "  ·  SPLOT wybiera " + pick.original;
            } else if (pick.switched) {
                priority = 1;
                warning = "Korekta zmienia typ z " + pick.original + " na " + pick.winner;
            } else if (valid(elo) && valid(situ) && (elo-.5)*(situ-.5) < 0) {
                priority = 2;
                warning = "Elo wybiera " + (elo > .5 ? host : guest)
                        + "  ·  model sytuacyjny " + (situ > .5 ? host : guest);
            } else if (Math.abs(home-.5) <= .05000001) {
                priority = 3;
                warning = home == .5 ? "Oba zespoły mają równe szanse"
                        : "Szanse faworyta nie przekraczają 55%";
            } else {
                priority = 4;
                warning = "";
            }
        }

        double gap() { return Math.abs(home-.5); }
    }

    static boolean valid(double p) { return p >= 0 && p <= 1; }

    RoundInsights(List<JSONObject> schedule) {
        for (JSONObject g : schedule) {
            if (g == null || !Reliability.of(g).available) continue;
            Entry e = new Entry(g);
            if (!valid(e.home)) continue;
            // Schedule order is chronological. Resolve an exact tie with the earlier kickoff.
            if (spotlight == null || e.gap() < spotlight.gap()) spotlight = e;
            if (!e.warning.isEmpty()) radar.add(e);
        }
        radar.sort((x, y) -> x.priority == y.priority
                ? Double.compare(x.gap(), y.gap()) : Integer.compare(x.priority, y.priority));
    }
}
