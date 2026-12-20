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
            "Wszystkie", "Wyróżnione", "Wyrównane", "Różne typy Elo i modelu sytuacyjnego", "Alerty składu"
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
        content.addView(MatchDesign.heading(a, title + "  ·  " + forecast.optInt("season"), 28));
        Ui.gap(content, a, 12);
        if (upcoming.isEmpty()) {
            content.addView(Ui.text(a, "Brak nadchodzących spotkań w tej prognozie.", 15, Ui.MUTED, false));
            return;
        }

        LinearLayout modes = Ui.row(a);
        modes.setBackground(Ui.outline(Ui.BG, Ui.SURFACE_ALT, a));
        for (boolean value : new boolean[]{false, true}) {
            boolean active = ranking == value;
            TextView control = Ui.text(a, value ? "Ranking szans" : "Terminarz", 15,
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
        for (JSONObject game : upcoming) {
            Reliability r = Reliability.of(game);
            if (r.available) total++;
            if (r.lastWeek) warning = r.warning;
            if (filter == 0 || (filter == 1 && r.featured) || (filter == 2 && r.tier == 1)
                    || (filter == 3 && disagree(game)) || (filter == 4 && RosterStatus.of(game).attention())) shown.add(game);
        }
        if (ranking) shown.sort(Reliability.RANKING);
        LinearLayout tools = Ui.row(a);
        TextView choice = Ui.text(a, FILTERS[filter] + "  ▾", 15, Ui.CYAN, true);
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
            content.addView(Ui.text(a, "Kolejność według szans faworyta po uwzględnieniu składu. Miejsca obejmują wszystkie nadchodzące mecze z prognozą.", 13, Ui.MUTED, false));
            Ui.gap(content, a, 10);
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
            Ui.gap(content, a, 12);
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
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.SURFACE, r.lastWeek ? AMBER : r.featured ? Ui.MINT : Ui.SURFACE_ALT, a));
        LinearLayout top = Ui.row(a);
        if (ranking && rank > 0) {
            TextView place = Ui.text(a, "#" + rank, 16, Ui.CYAN, true);
            place.setPadding(0, 0, Ui.dp(a, 10), 0);
            top.addView(place);
        }
        top.addView(Ui.text(a, MatchDesign.dateLine(game), 13, Ui.MUTED, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.text(a, "›", 20, Ui.MUTED, false));
        box.addView(top);
        int accent = r.lastWeek ? AMBER : r.featured ? Ui.MINT : Ui.WHITE;
        box.addView(Ui.text(a, r.featured ? "★  Wyróżnienie  ·  " + r.label : r.label, 14, accent, true));
        Ui.gap(box, a, 8);
        RosterStatus status=RosterStatus.of(game);
        if(status.attention() || status.stale){
            TextView badge=Ui.text(a,status.attention()?new RosterOdds(game,java.time.Instant.now()).badge:"Odśwież dane o składzie",14,AMBER,true);
            badge.setBackground(Ui.background(0xFF3B3025,10,a));
            badge.setPadding(Ui.dp(a,10),Ui.dp(a,6),Ui.dp(a,10),Ui.dp(a,6));
            box.addView(badge);
            Ui.gap(box,a,6);
        }
        if (pick.voted) box.addView(Ui.text(a, "Szanse zwycięstwa", 13, Ui.MUTED, false));
        team(a, box, away, r.available ? 1 - p : Double.NaN);
        team(a, box, home, r.available ? p : Double.NaN);
        if (r.available && r.chance > .5) {
            String favorite = p > .5 ? home : away;
            box.addView(Ui.text(a, String.format(MatchDesign.PL, "Ryzyko porażki %s  ·  %.1f%%",
                    favorite, 100 * (1 - r.chance)), 14, Ui.MUTED, false));
        }
        if (!pick.label.isEmpty() || disagree(game) || pick.missing) {
            Ui.gap(box, a, 9);
            Ui.divider(box, a);
            Ui.gap(box, a, 8);
        }
        if (!pick.label.isEmpty()) box.addView(Ui.text(a, pick.label, 16,
                pick.changed ? AMBER : pick.voted ? Ui.CYAN : Ui.WHITE, true));
        if (pick.missing) box.addView(Ui.text(a, "Brak kompletu siedmiu głosów SPLOT", 13, Ui.MUTED, false));
        if (disagree(game)) {
            String elo = game.optDouble("prob_home_elo") > .5 ? home : away;
            String situation = game.optDouble("prob_home_situational") > .5 ? home : away;
            box.addView(Ui.text(a, "Elo " + elo + "  ·  Model sytuacyjny " + situation, 13, AMBER, false));
        }
        SignalPanel.summary(a, box, game);
        box.setFocusable(true);
        box.setOnClickListener(v -> openGame.open(game, rank, total));
        return box;
    }

    private static void team(Activity a, LinearLayout box, String code, double probability) {
        LinearLayout row = Ui.row(a);
        row.setMinimumHeight(Ui.dp(a, 39));
        int size = Ui.dp(a, 32);
        View logo = MatchDesign.logo(a, code, 32);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(logo, new LinearLayout.LayoutParams(size, size));
        boolean compact = a.getResources().getConfiguration().fontScale > 1.3f;
        TextView name = MatchDesign.heading(a, compact ? code : MatchDesign.teamName(code), 18);
        if (compact) name.setContentDescription(MatchDesign.teamName(code));
        name.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 4), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        String chance = Double.isFinite(probability)
                ? String.format(MatchDesign.PL, "%.1f%%", probability * 100) : "—";
        row.addView(Ui.text(a, chance, 18, probability >= .5 ? Ui.WHITE : Ui.MUTED, true));
        box.addView(row);
    }
}
