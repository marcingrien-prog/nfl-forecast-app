package pl.nflforecastlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

final class MatchSchedule {
    private static final int AMBER = 0xFFFFD28B;
    private static final String[] FILTERS = {
            "Wszystkie", "Wyróżnione", "Wyrównane", "Różne typy modeli", "Zmiany w składzie"
    };
    private boolean ranking;
    private int filter;

    interface OpenGame {
        void open(JSONObject game, int rank, int total);
    }

    void render(Activity a, LinearLayout content, JSONObject forecast, List<JSONObject> upcoming,
                OpenGame openGame, Runnable redraw) {
        String playoff = upcoming.isEmpty() ? "" : MainActivity.playoffLabel(upcoming.get(0).optString("game_type"));
        String title = playoff.isEmpty() ? forecast.optInt("week") + ". kolejka" : playoff;
        content.addView(MatchDesign.heading(a, title + "  ·  " + forecast.optInt("season"), 23));
        Ui.gap(content, a, 8);
        if (upcoming.isEmpty()) {
            content.addView(Ui.text(a, "Brak nadchodzących spotkań w tej prognozie.", 15, Ui.MUTED, false));
            return;
        }

        LinearLayout modes = Ui.row(a);
        modes.setBackground(Ui.outline(Ui.BG, Ui.SURFACE_ALT, a));
        for (boolean value : new boolean[]{false, true}) {
            boolean active = ranking == value;
            TextView control = Ui.text(a, value ? "Ranking" : "Terminarz", 15,
                    active ? Ui.BG : Ui.WHITE, active);
            control.setGravity(Gravity.CENTER);
            control.setMinHeight(Ui.dp(a, 48));
            control.setSelected(active);
            control.setFocusable(true);
            if (active) control.setBackground(Ui.background(Ui.MINT, 18, a));
            control.setOnClickListener(v -> {
                if (ranking == value) return;
                ranking = value;
                redraw.run();
            });
            modes.addView(control, new LinearLayout.LayoutParams(0, -2, 1));
        }
        content.addView(modes);

        List<JSONObject> shown = new ArrayList<>();
        int total = 0;
        String warning = "";
        boolean stale = false;
        for (JSONObject game : upcoming) {
            Reliability r = Reliability.of(game);
            if (r.available) total++;
            if (r.lastWeek) warning = r.warning;
            if (filter == 0 || (filter == 1 && r.featured) || (filter == 2 && r.tier == 1)
                    || (filter == 3 && disagree(game)) || (filter == 4 && RosterStatus.of(game).attention())) shown.add(game);
        }
        if (ranking) shown.sort(Reliability.RANKING);
        for (JSONObject game : shown) {
            if (RosterStatus.of(game).stale) { stale = true; break; }
        }
        LinearLayout tools = Ui.row(a);
        TextView choice = Ui.text(a, "Filtr  ·  " + FILTERS[filter] + "  ▾", 15, Ui.CYAN, true);
        choice.setGravity(Gravity.CENTER_VERTICAL);
        choice.setMinHeight(Ui.dp(a, 48));
        choice.setFocusable(true);
        choice.setContentDescription("Filtr spotkań. " + FILTERS[filter]);
        choice.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("Pokaż mecze")
                .setSingleChoiceItems(FILTERS, filter, (dialog, index) -> {
                    filter = index;
                    dialog.dismiss();
                    redraw.run();
                }).show());
        tools.addView(choice, new LinearLayout.LayoutParams(0, -2, 1));
        tools.addView(Ui.text(a, shown.size() + " z " + upcoming.size(), 13, Ui.MUTED, false));
        content.addView(tools);
        if (ranking) {
            content.addView(Ui.text(a, "Według szans faworyta w całej kolejce.", 13, Ui.MUTED, false));
            Ui.gap(content, a, 10);
        }
        if (stale) {
            content.addView(Ui.text(a, "Niektóre składy wymagają odświeżenia.", 13, Ui.MUTED, false));
            Ui.gap(content, a, 8);
        }
        if (!warning.isEmpty()) {
            content.addView(Ui.text(a, warning, 14, AMBER, true));
            Ui.gap(content, a, 10);
        }
        if (shown.isEmpty()) {
            String message = filter == 1
                    ? "Brak wyróżnień. Wymagane jest co najmniej 80% szans przed ostatnią kolejką sezonu zasadniczego."
                    : "Żaden mecz nie spełnia tego warunku.";
            content.addView(Ui.text(a, message, 15, Ui.MUTED, false));
        }
        for (JSONObject game : shown) {
            int rank = Reliability.rank(game, upcoming);
            content.addView(card(a, game, rank, total, openGame));
            Ui.gap(content, a, 8);
        }
    }

    private static boolean disagree(JSONObject g) {
        double elo = g.optDouble("prob_home_elo");
        double situational = g.optDouble("prob_home_situational");
        return elo >= 0 && elo <= 1 && situational >= 0 && situational <= 1
                && (elo - .5) * (situational - .5) < 0;
    }

    private LinearLayout card(Activity a, JSONObject game, int rank, int total, OpenGame openGame) {
        Reliability r = Reliability.of(game);
        SevenPick pick = SevenPick.of(game);
        String away = game.optString("away_team"), home = game.optString("home_team");
        double p = RosterOdds.probability(game);
        LinearLayout box = Ui.column(a);
        int pad = Ui.dp(a, 14);
        box.setPadding(pad, Ui.dp(a, 9), pad, Ui.dp(a, 10));
        box.setBackground(Ui.background(Ui.SURFACE, 16, a));
        LinearLayout top = Ui.row(a);
        if (ranking && rank > 0) {
            TextView place = Ui.text(a, "#" + rank, 14, Ui.CYAN, true);
            place.setPadding(0, 0, Ui.dp(a, 10), 0);
            top.addView(place);
        }
        top.addView(Ui.text(a, MatchDesign.dateLine(game), 13, Ui.MUTED, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (r.featured) {
            TextView star = Ui.text(a, "★   ", 16, Ui.MINT, true);
            star.setContentDescription("Wyróżniony mecz");
            top.addView(star);
        }
        TextView arrow = Ui.text(a, "›", 21, Ui.MUTED, false);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        top.addView(arrow);
        box.addView(top);
        // Keep the pick on the selected team's row, even when SPLOT prefers the underdog.
        team(a, box, away, r.available ? 1 - p : Double.NaN, pick.winner);
        team(a, box, home, r.available ? p : Double.NaN, pick.winner);

        String note = "";
        if (!r.available) note = "Brak prognozy";
        else if (pick.winner.isEmpty()) note = "Brak faworyta";
        else if (pick.changed) note = "SPLOT wybiera drużynę z niższą szansą";
        else if (pick.missing) note = "Typ modelu bez głosowania SPLOT";
        RosterStatus status = RosterStatus.of(game);
        RosterOdds odds = new RosterOdds(game, java.time.Instant.now());
        if (r.available && odds.home != odds.base) {
            note = append(note, odds.badge);
        } else if (filter == 4 && status.attention()) {
            note = append(note, status.stale ? "Odśwież skład" : "Skład bez korekty szans");
        } else if (filter == 3 && disagree(game)) {
            String elo = game.optDouble("prob_home_elo") > .5 ? home : away;
            String situation = game.optDouble("prob_home_situational") > .5 ? home : away;
            note = append(note, "Elo " + elo + "  ·  Model sytuacyjny " + situation);
        }
        if (!note.isEmpty()) {
            Ui.gap(box, a, 4);
            box.addView(Ui.text(a, note, 13, Ui.MUTED, false));
        }
        box.setFocusable(true);
        box.setOnClickListener(v -> openGame.open(game, rank, total));
        return box;
    }

    private static String append(String text, String note) {
        return text.isEmpty() ? note : text + "\n" + note;
    }

    private static void team(Activity a, LinearLayout box, String code, double probability, String winner) {
        LinearLayout row = Ui.row(a);
        row.setMinimumHeight(Ui.dp(a, 39));
        boolean picked = !winner.isEmpty() && winner.equals(code);
        android.content.res.Configuration config = a.getResources().getConfiguration();
        boolean compact = config.screenWidthDp / config.fontScale < 345;
        boolean large = config.screenWidthDp / config.fontScale < 235;
        int logoDp = compact ? 26 : 31;
        View logo = MatchDesign.logo(a, code, logoDp);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        int size = Ui.dp(a, logoDp);
        row.addView(logo, new LinearLayout.LayoutParams(size, size));
        TextView name = Ui.text(a, compact ? code : MatchDesign.teamName(code), 16, Ui.WHITE, picked);
        if (compact) name.setContentDescription(MatchDesign.teamName(code));
        name.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 3), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (picked) {
            TextView tag = Ui.text(a, "TYP", 11, Ui.BG, true);
            tag.setContentDescription("Typ aplikacji");
            tag.setBackground(Ui.background(Ui.MINT, 6, a));
            tag.setPadding(Ui.dp(a, 6), Ui.dp(a, 2), Ui.dp(a, 6), Ui.dp(a, 2));
            row.addView(tag);
        }
        String chance = Double.isFinite(probability)
                ? String.format(MatchDesign.PL, "%.1f%%", probability * 100) : "—";
        TextView value = Ui.text(a, chance, 18, Ui.WHITE, true);
        value.setGravity(Gravity.END);
        value.setMinWidth((int) Math.ceil(value.getPaint().measureText("100,0%")) + Ui.dp(a, 6));
        if (large) {
            box.addView(row);
            box.addView(value, new LinearLayout.LayoutParams(-1, -2));
        } else {
            row.addView(value);
            box.addView(row);
        }
    }
}
