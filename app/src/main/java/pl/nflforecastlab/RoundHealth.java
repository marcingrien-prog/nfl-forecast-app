package pl.nflforecastlab;

import org.json.JSONObject;
import java.time.Instant;
import java.time.Duration;
import java.util.List;

/** Count usable two-team reports, not the last successful HTTP response. */
final class RoundHealth {
    int regular, eligible, voted, reports;

    RoundHealth(List<JSONObject> games, Instant now) {
        for (JSONObject game : games) {
            if (!"REG".equals(game.optString("game_type","REG"))) continue;
            regular++;
            SevenPick pick = SevenPick.of(game);
            if (pick.voted || pick.missing) eligible++;
            if (pick.voted) voted++;
            if (complete(game, now)) reports++;
        }
    }

    static boolean complete(JSONObject game, Instant now) {
        RosterStatus status = new RosterStatus(game, now);
        if (status.checked == null || status.partial || status.checked.isBefore(now.minus(Duration.ofHours(24)))) return false;
        JSONObject teams = game.optJSONObject("availability_v1").optJSONObject("teams");
        return Double.isFinite(RosterOdds.impact(teams.optJSONObject(game.optString("home_team"))))
                && Double.isFinite(RosterOdds.impact(teams.optJSONObject(game.optString("away_team"))));
    }

    String label() {
        return "Raporty obu drużyn  " + reports + "/" + regular
                + (eligible == 0 ? "" : "     ·     SPLOT  " + voted + "/" + eligible);
    }
}
