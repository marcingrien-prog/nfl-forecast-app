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
            "Wszystkie", "Wyróżnione", "Wyrównane", "Różne typy modeli", "Zmiany w składzie", "Brak głosów SPLOT", "Niepełne raporty"
    };
    private boolean ranking;
    private static final String COMPACT = "compact_schedule_v1";

    static boolean compact(Activity a) {
        return a.getPreferences(Activity.MODE_PRIVATE).getBoolean(COMPACT,true);
    }
    private int filter;

    interface OpenGame {
        void open(JSONObject game, int rank, int total);
    }

    void render(Activity a, LinearLayout content, JSONObject forecast, List<JSONObject> upcoming,
                List<JSONObject> waiting, OpenGame openGame, Runnable redraw, LinearLayout header) {
        String playoff = MainActivity.playoffLabel(upcoming.get(0).optString("game_type"));
        String title = playoff.isEmpty() ? forecast.optInt("week") + ". kolejka" : playoff;
        LinearLayout modes = Ui.row(a);

        for (boolean value : new boolean[]{false, true}) {
            boolean active = ranking == value;
            TextView control = Ui.text(a, value ? "Ranking" : "Terminarz", 15,
                    active ? Blitz.GOLD : Ui.WHITE, active);
            control.setGravity(Gravity.CENTER);
            control.setMinHeight(Ui.dp(a, 48));
            control.setSelected(active);
            control.setFocusable(true);
            if(active)control.setBackground(Arena.underline(a));
            control.setOnClickListener(v -> {
                if (ranking == value) return;
                ranking = value;
                redraw.run();
            });
            modes.addView(control, new LinearLayout.LayoutParams(0, -2, 1));
        }


        java.time.Instant now = java.time.Instant.now();
        RoundHealth health = new RoundHealth(upcoming, now);
        List<JSONObject> shown = new ArrayList<>();
        int total = 0;
        String warning = "";
        boolean stale = false;
        for (JSONObject game : upcoming) {
            Reliability r = Reliability.of(game);
            if (r.available) total++;
            if (r.lastWeek) warning = r.warning;
            if (filter == 0 || (filter == 1 && r.featured) || (filter == 2 && r.tier == 1)
                    || (filter == 3 && disagree(game)) || (filter == 4 && RosterStatus.of(game).attention())
                    || (filter == 5 && SevenPick.of(game).missing)
                    || (filter == 6 && "REG".equals(game.optString("game_type","REG"))
                        && !RoundHealth.complete(game, now))) shown.add(game);
        }
        if (ranking) shown.sort(Reliability.RANKING);
        for (JSONObject game : shown) {
            if (RosterStatus.of(game).stale) { stale = true; break; }
        }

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
        choice.setGravity(Gravity.CENTER);
        choice.setText(filter==0 ? "Filtr  ▾" : "Filtr •  ▾");
        modes.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(modes);
        LinearLayout overview=Ui.row(a);
        TextView week=Blitz.title(a,title,20,Ui.WHITE);
        overview.addView(Blitz.fit(week,11,21,0),new LinearLayout.LayoutParams(0,Ui.dp(a,38),1));
        TextView viewMode=Ui.text(a,compact(a) ? "Widok listy  ▾" : "Widok kart  ▾",15,Ui.CYAN,true);
        viewMode.setMinHeight(Ui.dp(a,48));
        viewMode.setGravity(Gravity.CENTER);
        viewMode.setFocusable(true);
        viewMode.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("Widok spotkań")
                .setSingleChoiceItems(new String[]{"Lista kompaktowa","Karty z kaskami"},compact(a)?0:1,(d,i)->{
                    a.getPreferences(Activity.MODE_PRIVATE).edit().putBoolean(COMPACT,i==0).apply();
                    d.dismiss();
                    redraw.run();
                }).show());
        overview.addView(viewMode);
        content.addView(overview);
        LinearLayout summary=Ui.column(a);
        summary.setBackground(Ui.background(0xF3112539,12,a));
        int pad=Ui.dp(a,11);
        summary.setPadding(pad,pad,pad,pad);
        String count = "Sezon "+forecast.optInt("season")+"   ·   Prognozy  "+upcoming.size()+"/"+(upcoming.size()+waiting.size());
        summary.addView(Ui.text(a,count,15,Ui.WHITE,true));
        if (health.regular>0) {
            TextView label=Ui.text(a,health.label(),14,Ui.MUTED,false);
            label.setContentDescription(health.reports+" z "+health.regular+" meczów z kompletem raportów. "
                    +health.voted+" z "+health.eligible+" głosowań SPLOT dla meczów poniżej 65 procent.");
            summary.addView(label);
        }
        if (forecast.optJSONObject("provisional") != null) {
            summary.addView(Ui.text(a,"Prognozy wstępne · czekamy na wyniki lub zapis akcji poprzednich meczów.",14,AMBER,true));
        }
        if (filter!=0) {
            TextView remove=Ui.text(a,FILTERS[filter]+"  ·  "+shown.size()+"    ×  Wyczyść",14,Ui.CYAN,true);
            remove.setMinHeight(Ui.dp(a,48));
            remove.setGravity(Gravity.CENTER_VERTICAL);
            remove.setFocusable(true);
            remove.setOnClickListener(v->{ filter=0; redraw.run(); });
            summary.addView(remove);
        }
        content.addView(summary);
        content.addView(header);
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
        String last="";
        for (JSONObject game : shown) {
            String date=MatchDesign.day(game)==null?"Termin do potwierdzenia":MatchDesign.day(game).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM",MatchDesign.PL));
            if(!ranking&&!last.equals(date)){
                TextView day=Ui.text(a,date.toUpperCase(MatchDesign.PL),16,Blitz.GOLD,true);
                day.setGravity(Gravity.CENTER);
                content.addView(day,new LinearLayout.LayoutParams(-1,Ui.dp(a,32)));
                last=date;
            }
            int rank = Reliability.rank(game, upcoming);
            content.addView(card(a, game, rank, total, openGame));
            Ui.gap(content, a, 8);
        }
        if (filter == 0 && !waiting.isEmpty()) {
            content.addView(Ui.text(a, "Pozostałe mecze · czekamy na prognozy", 15, Ui.MINT, true));
            waitingCards(a, content, waiting);
        }
    }

    void renderCalendar(Activity a, LinearLayout content, List<JSONObject> games, LinearLayout header) {
        JSONObject first = games.get(0);
        String playoff = MainActivity.playoffLabel(first.optString("game_type"));
        String title = playoff.isEmpty() ? first.optInt("week") + ". kolejka" : playoff;
        LinearLayout overview = Ui.row(a);
        overview.addView(Blitz.fit(Blitz.title(a, title, 20, Ui.WHITE), 11, 21, 0),
                new LinearLayout.LayoutParams(0, Ui.dp(a, 38), 1));
        overview.addView(Ui.text(a, first.optInt("season") + "   ·   " + games.size() + (games.size() == 1 ? " mecz" : games.size() >= 2 && games.size() <= 4 ? " mecze" : " meczów") + "  ", 15, Blitz.GOLD, true));
        content.addView(overview);
        content.addView(header);
        waitingCards(a, content, games);
    }

    private void waitingCards(Activity a, LinearLayout content, List<JSONObject> games) {
        String last = "";
        for (JSONObject game : games) {
            String date = MatchDesign.day(game)==null ? "Termin do potwierdzenia" : MatchDesign.day(game).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", MatchDesign.PL));
            if (!last.equals(date)) {
                TextView day = Ui.text(a, date.toUpperCase(MatchDesign.PL), 16, Blitz.GOLD, true);
                day.setGravity(Gravity.CENTER);
                content.addView(day, new LinearLayout.LayoutParams(-1, Ui.dp(a, 32)));
                last = date;
            }
            LinearLayout box = Ui.column(a);
            box.setBackground(Ui.outline(0xA304101A, 0xffb69345, a));
            box.setClipToOutline(true);
            int pad = Ui.dp(a, 1);
            box.setPadding(pad, pad, pad, pad);
            if (compact(a)) {
                compactRows(a,box,game,null);
                foot(a,box,"Czekamy na aktualną prognozę",AMBER);
            } else box.addView(matchup(a, game, false, true));
            content.addView(box);
            Ui.gap(content, a, 8);
        }
    }

    private LinearLayout matchup(Activity a, JSONObject game, boolean featured, boolean waiting) {
        String away = game.optString("away_team"), home = game.optString("home_team");
        LinearLayout panel=Ui.row(a);
        String time=MatchDesign.time(game);
        TextView start=Blitz.title(a,time.isEmpty()?"–":time,15,Ui.WHITE);
        LinearLayout clock=Ui.column(a);
        clock.setGravity(Gravity.CENTER);
        if(featured&&!ranking)Blitz.center(a,clock,"★",Blitz.GOLD);
        clock.addView(Blitz.fit(start,9,19,0),new LinearLayout.LayoutParams(-1,Ui.dp(a,42)));
        panel.addView(clock,new LinearLayout.LayoutParams(Ui.dp(a,60),-2));
        View divider=new View(a);divider.setBackgroundColor(Blitz.GOLD);
        panel.addView(divider,new LinearLayout.LayoutParams(Ui.dp(a,1),-1));
        LinearLayout sides=Ui.column(a);
        sides.setBackground(Arena.rivalry(a,away,home));
        if (waiting) sides.addView(Blitz.helmets(a, away, home, null, false));
        else Blitz.teams(a,sides,game,false);
        panel.addView(sides,new LinearLayout.LayoutParams(0,-2,1));
        return panel;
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
        boolean list = compact(a);
        box.setBackground(Ui.outline(list?0xF309192A:0xA304101A,r.featured?Blitz.GOLD:list?0xFF2A435F:0xffb69345,a));
        box.setClipToOutline(true);
        int pad=Ui.dp(a,1);
        box.setPadding(pad,pad,pad,pad);
        String date=MatchDesign.day(game)==null?"Termin do potwierdzenia":MatchDesign.day(game).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMMM",MatchDesign.PL));
        String place=ranking&&rank>0?"#"+rank+"   ":"";
        LinearLayout top=Ui.row(a);
        top.addView(Ui.text(a,place+date,14,Ui.MUTED,true),new LinearLayout.LayoutParams(0,-2,1));
        top.addView(Ui.text(a,r.featured?"★   ›":"›",18,Blitz.GOLD,true));
        if(ranking)box.addView(top);
        if (list) compactRows(a,box,game,pick);
        else box.addView(matchup(a, game, r.featured, false));
        String note = "";
        if (!r.available) note = "Brak prognozy";
        else if (pick.winner.isEmpty()) note = "Brak faworyta";
        else if (pick.switched) note = "Typ po korekcie punktowej";
        else if (pick.changed) note = "SPLOT wybiera drużynę z niższą szansą";
        else if (pick.missing) note = "Typ modelu · brak głosów SPLOT";
        if (list && pick.voted && !pick.switched)
            note = pick.label + (pick.changed ? " · inny niż faworyt" : "");
        if (list && pick.voted && game.optBoolean("private_seven"))
            note += " · z pliku";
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
        if (list && !note.isEmpty()) {
            foot(a,box,note,pick.changed || pick.switched ? AMBER : Ui.MUTED);
        } else if (!note.isEmpty()) {
            Ui.gap(box, a, 4);
            Blitz.center(a,box,note,Ui.WHITE);Ui.gap(box,a,5);
        }
        box.setFocusable(true);
        box.setOnClickListener(v -> openGame.open(game, rank, total));
        return box;
    }

    private static void foot(Activity a, LinearLayout box, String text, int color) {
        TextView note=Ui.text(a,text,14,color,false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(Ui.dp(a,9),0,Ui.dp(a,9),Ui.dp(a,9));
        box.addView(note);
    }

    private static void compactRows(Activity a, LinearLayout box, JSONObject game, SevenPick pick) {
        LinearLayout row=Ui.row(a);
        int px=Ui.dp(a,12), py=Ui.dp(a,9);
        row.setPadding(px,py,px,py);
        String time=MatchDesign.time(game);
        TextView at=Ui.text(a,time.isEmpty()?"—":time,16,Ui.WHITE,true);
        at.setGravity(Gravity.CENTER);
        row.addView(at);
        LinearLayout teams=Ui.column(a);
        teams.setPadding(px,0,0,0);
        double home=pick==null ? Double.NaN : RosterOdds.probability(game);
        for (boolean visitor : new boolean[]{true,false}) {
            String code=game.optString(visitor?"away_team":"home_team");
            boolean chosen=pick!=null && code.equals(pick.winner);
            LinearLayout unit=Ui.row(a);
            unit.setMinimumHeight(Ui.dp(a,32));
            View stripe=new View(a);
            stripe.setBackground(Ui.background(Arena.accent(code),2,a));
            unit.addView(stripe,new LinearLayout.LayoutParams(Ui.dp(a,4),Ui.dp(a,19)));
            boolean large = a.getResources().getConfiguration().fontScale > 1.25f;
            TextView name=Ui.text(a,large ? code : MatchDesign.teamName(code),16,Ui.WHITE,chosen);
            name.setContentDescription(MatchDesign.teamName(code));
            name.setPadding(Ui.dp(a,8),0,Ui.dp(a,5),0);
            unit.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            if (chosen) {
                TextView tag=Ui.text(a,"TYP",12,Blitz.DARK,true);
                tag.setBackground(Ui.background(Blitz.GOLD,5,a));
                tag.setPadding(Ui.dp(a,5),Ui.dp(a,2),Ui.dp(a,5),Ui.dp(a,2));
                unit.addView(tag);
                unit.addView(new View(a),new LinearLayout.LayoutParams(Ui.dp(a,8),1));
            }
            if (pick!=null) {
                TextView chance=Ui.text(a,Blitz.pct(visitor?1-home:home),16,Ui.WHITE,true);
                unit.addView(chance);
            }
            teams.addView(unit);
        }
        row.addView(teams,new LinearLayout.LayoutParams(0,-2,1));
        box.addView(row);
    }

    private static String append(String text, String note) {
        return text.isEmpty() ? note : text + "\n" + note;
    }

}
