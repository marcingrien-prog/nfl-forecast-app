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
        LinearLayout box=Ui.column(a);
        box.setBackground(Ui.outline(Blitz.DARK,r.featured?Blitz.GOLD:0xff506070,a));
        box.setClipToOutline(true);
        int pad=Ui.dp(a,8);
        box.setPadding(pad,pad,pad,pad);
        String date=MatchDesign.day(game)==null?"Termin do potwierdzenia":MatchDesign.day(game).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMMM",MatchDesign.PL));
        String place=ranking&&rank>0?"#"+rank+"   ":"";
        LinearLayout top=Ui.row(a);
        top.addView(Ui.text(a,place+date,14,Ui.MUTED,true),new LinearLayout.LayoutParams(0,-2,1));
        top.addView(Ui.text(a,r.featured?"★   ›":"›",18,Blitz.GOLD,true));
        box.addView(top);
        LinearLayout panel=Ui.row(a);
        String time=MatchDesign.time(game);
        TextView start=Blitz.title(a,time.isEmpty()?"–":time,15,Ui.WHITE);
        panel.addView(Blitz.fit(start,9,16,0),new LinearLayout.LayoutParams(Ui.dp(a,57),Ui.dp(a,42)));
        View divider=new View(a);divider.setBackgroundColor(Blitz.GOLD);
        panel.addView(divider,new LinearLayout.LayoutParams(Ui.dp(a,1),-1));
        LinearLayout sides=Ui.column(a);
        sides.setBackground(new MatchDesign.RivalryBackground(a,away,home));
        Blitz.teams(a,sides,game,false);
        panel.addView(sides,new LinearLayout.LayoutParams(0,-2,1));
        box.addView(panel);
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

}
