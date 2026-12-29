package pl.nflforecastlab;

import org.json.JSONObject;
import java.util.Locale;

final class SevenPick {
    private static final String[] KEYS = {"v1", "v4", "v5", "v6", "v7", "v8", "v12"};
    final String winner, label, explanation;
    final int homeVotes, awayVotes;
    final boolean voted, changed, missing, switched;
    final String original, alternative;
    final PointCheck comparison;

    static SevenPick of(JSONObject game) { return new SevenPick(game); }

    private SevenPick(JSONObject game) {
        Reliability r = Reliability.of(game);
        String home = game == null ? "" : game.optString("home_team");
        String away = game == null ? "" : game.optString("away_team");
        boolean valid = r.available && home.matches("[A-Z]{2,3}") && away.matches("[A-Z]{2,3}") && !home.equals(away);
        String favorite = !valid || r.chance == .5 ? "" : RosterOdds.probability(game) > .5 ? home : away;
        int week = valid ? game.optInt("week") : 0;
        int season = valid ? game.optInt("season") : 0;
        boolean eligible = valid && r.chance < .65 && season >= 2005 && week > 0
                && week <= (season < 2021 ? 17 : 18) && "REG".equals(game.optString("game_type", "REG"));
        JSONObject votes = eligible ? game.optJSONObject("splot_seven_v1") : null;
        String id = String.format(Locale.ROOT, "%d_%02d_%s_%s", season, week, away, home);
        int h = 0, a = 0;
        if (votes != null && id.equals(game.optString("game_id")) && id.equals(votes.optString("game_id"))) {
            for (String key : KEYS) {
                String choice = votes.optString(key);
                if (home.equals(choice)) h++;
                if (away.equals(choice)) a++;
            }
        }
        voted = h + a == 7;
        homeVotes = voted ? h : 0;
        awayVotes = voted ? a : 0;
        missing = eligible && !voted;
        java.time.Instant now=java.time.Instant.now();
        double before = RosterOdds.rosterOnly(game,now);
        comparison = eligible ? PointCheck.of(game,before,now) : null;
        original = voted ? (h > a ? home : away)
                : comparison != null ? (before > .5 ? home : away) : favorite;
        alternative = comparison==null || comparison.side==0 ? original : comparison.side>0 ? home : away;
        winner = comparison!=null && comparison.enabled ? alternative : original;
        switched = !winner.equals(original);
        changed = voted && !favorite.isEmpty() && !favorite.equals(winner);
        label = !valid ? "" : switched ? "Typ po korekcie · "+winner : voted ? "Typ SPLOT · " + winner + "  " + Math.max(h,a) + "–" + Math.min(h,a)
                : winner.isEmpty() ? "Brak faworyta" : "Typ modelu · " + winner;
        explanation = switched ? "Korekta punktowa zmieniła typ "+(voted ? "SPLOT" : "modelu")+" z "+original+" na "+winner+"."
                : voted ? (changed ? "Model wskazuje " + favorite + ". " : "")
                + "Poniżej 65% decyduje siedem głosów SPLOT. Procenty dotyczą modelu."
                : missing && comparison!=null && comparison.enabled
                    ? "Bez głosowania SPLOT. Typ modelu pozostaje bez zmian."
                : missing ? "Brakuje pełnego głosowania SPLOT. Pokazujemy wynik modelu." : "";
    }
}

