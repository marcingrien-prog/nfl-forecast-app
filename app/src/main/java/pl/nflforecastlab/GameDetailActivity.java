package pl.nflforecastlab;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URISyntaxException;

public class GameDetailActivity extends Activity {
    private LinearLayout content;
    private LinearLayout statistics;
    private JSONObject game;
    private String snapshot;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try { game = new JSONObject(getIntent().getStringExtra("game")); }
        catch (Exception e) { finish(); return; }
        snapshot = getIntent().getStringExtra("snapshot");
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        MatchDesign.screenPadding(this, root, 14, 8, 8);
        LinearLayout toolbar = Ui.row(this);
        TextView back = Ui.text(this, "‹", 36, Ui.MINT, false);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setContentDescription("Wróć do meczów");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        TextView title = MatchDesign.heading(this, "Szczegóły meczu", 21);
        toolbar.addView(title);
        root.addView(toolbar);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 30));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tabs = Ui.row(this);
        MatchDesign.fillTabs(this, tabs, 0, tab -> {
            setResult(RESULT_OK, new Intent().putExtra(MainActivity.SELECT_TAB, tab));
            finish();
        });
        root.addView(tabs);
        setContentView(root);
        root.requestApplyInsets();
        render();
    }

    private void render() {
        String away = game.optString("away_team");
        String home = game.optString("home_team");
        double pHome = RosterOdds.probability(game);
        double awayPoints = game.optDouble("away_points");
        double homePoints = game.optDouble("home_points");
        String playoffRound = MainActivity.playoffLabel(game.optString("game_type"));

        content.addView(MatchDesign.heading(this,
                MatchDesign.teamName(away) + " – " + MatchDesign.teamName(home), 22));
        Ui.gap(content, this, 5);
        content.addView(Ui.text(this, MatchDesign.dateLine(game), 13, Ui.MUTED, true));
        Ui.gap(content, this, 10);
        LinearLayout banner = MatchDesign.teamBanner(this, away, home, 68, 49);
        banner.setContentDescription("Logotypy drużyn " + MatchDesign.teamName(away) + " i " + MatchDesign.teamName(home));
        content.addView(banner);

        Reliability rating = Reliability.of(game);
        SevenPick pick = SevenPick.of(game);
        if (rating.available) {
            renderConclusion(pHome, away, home, rating, pick);
        } else {
            content.addView(MatchDesign.heading(this, "Brak prognozy", 22));
        }

        LinearLayout roster = Ui.column(this);
        RosterStatus status = RosterStatus.of(game);
        RosterOdds odds = new RosterOdds(game, java.time.Instant.now());
        rosterPanel(roster, status);
        renderUpdates(roster, away, home);
        String rosterSummary = status.attention() && rating.available ? odds.badge : "Składy i zmiany";
        if (status.stale) rosterSummary += " · odśwież dane";
        if (roster.getChildCount() > 0) disclosure(rosterSummary, roster, null,
                status.stale ? 0xFFFFD28B : pHome != odds.base && rating.available ? Ui.MINT : Ui.WHITE);

        LinearLayout reasons = Ui.column(this);
        if (rating.available) renderReasons(reasons, pHome, away, home, rating, pick, game.optJSONObject("analysis"));
        renderPregameAnalysis(reasons, game.optJSONObject("analysis"));
        if (reasons.getChildCount() > 0) disclosure("Uzasadnienie i ryzyko", reasons, null, Ui.WHITE);

        if (rating.available) {
            statistics = Ui.column(this);
            disclosure("Punkty i modele", statistics,
                    () -> renderStatistics(away, home, awayPoints, homePoints, playoffRound), Ui.WHITE);
        }
        LinearLayout signals = Ui.column(this);
        SignalPanel.details(this, signals, game);
        if (signals.getChildCount() > 0) disclosure("Dodatkowe sygnały SPLOT", signals, null, Ui.WHITE);
        if (snapshot != null && !snapshot.isEmpty()) {
            Ui.gap(content, this, 16);
            content.addView(Ui.text(this, "Dane z " + MainActivity.snapshotDate(snapshot)
                    + "  ·  czas polski", 13, Ui.MUTED, false));
        }
    }

    private void disclosure(String label, LinearLayout body, Runnable populate, int color) {
        Ui.gap(content, this, 9);
        LinearLayout header = Ui.row(this);
        header.setBackground(Ui.background(Ui.SURFACE, 12, this));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(Ui.dp(this, 52));
        int pad = Ui.dp(this, 14);
        header.setPadding(pad, pad / 2, pad, pad / 2);
        header.addView(Ui.text(this, label, 16, color, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = Ui.text(this, "+", 20, Ui.MINT, false);
        header.addView(arrow);
        header.setFocusable(true);
        header.setContentDescription("Rozwiń " + label);
        body.setVisibility(View.GONE);
        header.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            if (open && populate != null && body.getChildCount() == 0) populate.run();
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            arrow.setText(open ? "−" : "+");
            header.setContentDescription((open ? "Zwiń " : "Rozwiń ") + label);
        });
        content.addView(header);
        content.addView(body);
    }

    private void renderConclusion(double pHome, String away, String home, Reliability rating, SevenPick pick) {
        Ui.gap(content, this, 12);
        TextView caption = Ui.text(this, pHome!=game.optDouble("prob_home")?"SZANSE PO KOREKCIE SKŁADU":"SZANSE WEDŁUG MODELU", 13, Ui.MUTED, true);
        caption.setGravity(Gravity.CENTER);
        content.addView(caption);
        Ui.gap(content, this, 4);
        LinearLayout odds = Ui.row(this);
        addChance(odds, away, 1 - pHome);
        addChance(odds, home, pHome);
        content.addView(odds);
        Ui.gap(content, this, 9);
        if (pHome > 0 && pHome < 1) {
            LinearLayout bar = Ui.row(this);
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            for (double chance : new double[]{1 - pHome, pHome}) {
                View segment = new View(this);
                segment.setBackgroundColor(chance > .5 ? Ui.CYAN : Ui.SURFACE_ALT);
                bar.addView(segment, new LinearLayout.LayoutParams(0, Ui.dp(this, 5), (float) chance));
            }
            content.addView(bar);
        }

        Ui.gap(content, this, 14);
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 15);
        int amber = 0xFFFFD28B;
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.SURFACE, rating.lastWeek ? amber :
                rating.featured ? Ui.MINT : Ui.SURFACE_ALT, this));
        content.addView(box);
        if (rating.featured) {
            box.addView(Ui.text(this, "★  WYRÓŻNIENIE", 13, Ui.MINT, true));
            Ui.gap(box, this, 4);
        }
        TextView selection = MatchDesign.heading(this, pick.label, 22);
        if (pick.voted) selection.setTextColor(Ui.CYAN);
        box.addView(selection);
        Ui.gap(box, this, 4);
        String favorite = pHome > .5 ? home : away;
        String note = rating.label;
        if (pick.changed) note = "Procenty wskazują " + favorite + ". Typ wynika z głosowania.";
        else if (pick.missing) note = "Brak pełnego głosowania SPLOT.";
        box.addView(Ui.text(this, note, 14, pick.changed || pick.missing || rating.lastWeek ? amber : Ui.MUTED, false));
    }

    private void renderReasons(LinearLayout box, double pHome, String away, String home,
                               Reliability rating, SevenPick pick, JSONObject analysis) {
        int amber = 0xFFFFD28B;
        Ui.gap(box, this, 10);
        if (pick.changed || pick.missing) box.addView(Ui.text(this, rating.label, 15, Ui.WHITE, true));
        if (!rating.warning.isEmpty()) box.addView(Ui.text(this, rating.warning, 14, amber, false));
        if (!pick.explanation.isEmpty()) {
            Ui.gap(box, this, 5);
            box.addView(Ui.text(this, pick.explanation, 14, pick.missing || pick.changed ? amber : Ui.WHITE, false));
        }
        Ui.gap(box, this, 12);

        String favorite = pHome > .5 ? home : away;
        String subject = pHome == .5 ? "MODEL" : "MODEL  ·  " + favorite;
        int rank = getIntent().getIntExtra("rank", 0);
        int total = getIntent().getIntExtra("rankTotal", 0);
        if (rank > 0 && rank <= total) subject += "   /   RANKING  " + rank + " z " + total;
        box.addView(Ui.text(this, subject, 13, Ui.MUTED, true));
        if (pHome != .5) {
            Ui.gap(box, this, 6);
            box.addView(Ui.text(this, String.format(MatchDesign.PL,
                    "Ryzyko porażki %s według modelu  ·  %.1f%%",
                    favorite, 100 * (1 - rating.chance)), 14, Ui.WHITE, false));
        }
        if (!rating.history.isEmpty()) {
            Ui.gap(box, this, 12);
            box.addView(Ui.text(this, "HISTORYCZNA TRAFNOŚĆ MODELU", 13, Ui.MUTED, true));
            Ui.gap(box, this, 4);
            box.addView(Ui.text(this, rating.history, 14, Ui.WHITE, false));
        }
        String reason = analysis == null ? "" : optionalText(analysis, "model_reason");
        if (!reason.isEmpty()) {
            Ui.gap(box, this, 14);
            TextView reasonView = Ui.text(this, (pHome!=game.optDouble("prob_home")?"Przed korektą składu • ":"")+reason, 15, Ui.WHITE, false);
            reasonView.setLineSpacing(Ui.dp(this, 2), 1f);
            box.addView(reasonView);
        }
    }

    private void addChance(LinearLayout row, String team, double chance) {
        LinearLayout column = Ui.column(this);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.addView(Ui.text(this, team, 14, Ui.WHITE, true));
        String value = String.format(MatchDesign.PL, "%.1f%%", 100 * chance);
        column.addView(Ui.text(this, value, 23, chance > .5 ? Ui.CYAN : Ui.WHITE, true));
        column.setContentDescription(MatchDesign.teamName(team) + ", szansa wygranej " + value);
        row.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private boolean hasProbability(String key) {
        double value = game.optDouble(key);
        return value >= 0 && value <= 1;
    }

    private void renderStatistics(String away, String home, double awayPoints, double homePoints, String playoffRound) {
        if (Double.isFinite(awayPoints) && Double.isFinite(homePoints)) {
            Ui.gap(statistics, this, 16);
            section(statistics, "Prognozowane średnie punkty");
            statistics.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f  –  %.1f %s",
                    away, awayPoints, homePoints, home), 24, Ui.WHITE, true));
            Ui.gap(statistics, this, 26);
            section(statistics, "Analiza punktowa");
            double gap = Math.abs(awayPoints - homePoints);
            String leader = awayPoints >= homePoints ? away : home;
            metric("Przewaga w średniej punktów", String.format(MatchDesign.PL, "%s  +%.1f pkt", leader, gap));
            metric("Suma średnich punktów", String.format(MatchDesign.PL, "%.1f pkt", awayPoints + homePoints));
            statistics.addView(Ui.text(this, "To różnica i suma prognozowanych średnich. Nie oznaczają szansy na dokładny wynik ani osobnej prognozy sumy punktów.", 12, Ui.MUTED, false));
        }
        if (Double.isFinite(game.optDouble("away_points_80_low"))
                && Double.isFinite(game.optDouble("away_points_80_high"))
                && Double.isFinite(game.optDouble("home_points_80_low"))
                && Double.isFinite(game.optDouble("home_points_80_high"))) {
            Ui.gap(statistics, this, 26);
            section(statistics, "Zakres punktów 80%");
            range(away, game.optDouble("away_points_80_low"), game.optDouble("away_points_80_high"), Ui.MINT);
            range(home, game.optDouble("home_points_80_low"), game.optDouble("home_points_80_high"), Ui.CYAN);
            statistics.addView(Ui.text(this, "Każdy zakres dotyczy punktów jednej drużyny osobno. Model nie podaje szansy na dokładny wynik meczu.", 12, Ui.MUTED, false));
        }

        if (hasProbability("prob_home_elo")) {
            Ui.gap(statistics, this, 26);
            section(statistics, hasProbability("prob_home_situational") ? "Składowe prognozy" : "Punkt odniesienia: Elo");
            double eloHome = game.optDouble("prob_home_elo");
            probabilitySource("Elo", eloHome, away, home);
            if (hasProbability("prob_home_situational")) {
                double situationalHome = game.optDouble("prob_home_situational");
                Ui.gap(statistics, this, 14);
                probabilitySource("Model sytuacyjny", situationalHome, away, home);
                if (hasProbability("blend_weight_situational")) {
                    double weight = game.optDouble("blend_weight_situational");
                    Ui.gap(statistics, this, 14);
                    statistics.addView(Ui.text(this, String.format(MatchDesign.PL,
                            "Wagi modelu  ·  %.0f%% Elo + %.0f%% model sytuacyjny.",
                            100 * (1 - weight), 100 * weight), 13, Ui.WHITE, false));
                }
                Ui.gap(statistics, this, 9);
                statistics.addView(Ui.text(this, "Wagi dobrano na wcześniejszych prognozach historycznych. Różnica między modelami nie określa pewności wyniku.", 12, Ui.MUTED, false));
            } else {
                statistics.addView(Ui.text(this, "Elo to prostszy model porównawczy. Różnica między modelami nie jest miarą pewności prognozy.", 12, Ui.MUTED, false));
            }
        }

        if (game.has("preweek_context")) renderProfiles(away, home);

        Ui.gap(statistics, this, 26);
        section(statistics, "Jak powstaje prognoza?");
        String method = playoffRound.isEmpty()
                ? "Model zwycięzcy łączy ocenę Elo z profilami zagrywek ofensywy i defensywy z wcześniejszych tygodni. Punkty szacuje osobny model statystyczny. Wyniki pokazują prawdopodobieństwa i średnie, nie gwarancję przebiegu meczu."
                : "W play-offach model punktów korzysta z danych zakończonego sezonu regularnego. Szansa zwycięstwa wynika z rozkładów prognozowanych punktów obu drużyn. Elo służy jako porównanie. Wyniki nie gwarantują przebiegu meczu.";
        statistics.addView(Ui.text(this, method, 14, Ui.WHITE, false));
        Ui.gap(statistics, this, 17);
        statistics.addView(Ui.text(this, "Źródło: nflverse (CC BY 4.0)  •  Dane: " + MainActivity.snapshotDate(snapshot == null ? "" : snapshot), 11, Ui.MUTED, false));
    }

    private void rosterPanel(LinearLayout parent, RosterStatus status) {
        if (!"REG".equals(game.optString("game_type","REG"))) return;
        int amber = 0xFFFFD28B;
        Ui.gap(parent,this,10);
        LinearLayout panel = Ui.column(this);
        int pad=Ui.dp(this,12);
        panel.setPadding(pad,pad,pad,pad);
        panel.setBackground(Ui.background(Ui.SURFACE,12,this));
        RosterOdds odds=new RosterOdds(game,java.time.Instant.now());
        panel.addView(Ui.text(this,status.label,16,status.attention()?amber:Ui.CYAN,true));
        if(status.attention() && Double.isFinite(odds.home))panel.addView(Ui.text(this,odds.details,15,Ui.WHITE,true));
        for(String reason:status.warnings){
            Ui.gap(panel,this,5);
            panel.addView(Ui.text(this,reason,15,Ui.WHITE,false));
        }
        for(String reason:status.info){
            Ui.gap(panel,this,5);
            panel.addView(Ui.text(this,reason,14,Ui.WHITE,false));
        }
        for(String url:status.links){
            Uri uri=httpsSource(url);
            if(uri==null)continue;
            TextView link=Ui.text(this,"Komunikat klubu  ↗  "+uri.getHost(),13,Ui.MINT,true);
            link.setMinHeight(Ui.dp(this,48));
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setOnClickListener(v -> openSource(uri));
            panel.addView(link);
        }
        if(status.checked!=null)panel.addView(Ui.text(this,
                "Odczyt raportów  ·  "+MainActivity.snapshotDate(status.checked.toString())+"  PL",12,Ui.MUTED,false));
        if(status.officialTime!=null)panel.addView(Ui.text(this,
                "Lista NFL  ·  "+MainActivity.snapshotDate(status.officialTime.toString())+"  PL",12,Ui.MUTED,false));
        else if(status.chartTime!=null)panel.addView(Ui.text(this,
                "Hierarchia QB  ·  "+MainActivity.snapshotDate(status.chartTime.toString())+"  PL",12,Ui.MUTED,false));
        if(status.stale || status.partial || status.officialTime==null){
            String hint=status.stale?"Dane mogą być nieaktualne. Odśwież przed meczem.":
                    status.partial?"Niepełne dane o składzie.":"Brak potwierdzonej listy nieaktywnych NFL.";
            panel.addView(Ui.text(this,hint,13,status.stale?amber:Ui.MUTED,false));
        }

        parent.addView(panel);
    }

    private void renderUpdates(LinearLayout content, String away, String home) {
        JSONArray updates = game.optJSONArray("intel_history");
        if (updates == null || updates.length() == 0) return;
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 15);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, this));
        box.addView(MatchDesign.heading(this, "Historia prognozy bazowej", 18));
        int shown = 0;
        for (int i = updates.length() - 1; i >= 0 && shown < 3; i--) {
            JSONObject r = updates.optJSONObject(i);
            if (r == null) continue;
            String key = r.optString("stage");
            String title;
            Uri link = null;
            if ("opening".equals(key)) title = "Pierwsza prognoza";
            else if ("day".equals(key)) title = "Dzień przed meczem";
            else if ("official".equals(key) && r.optJSONObject("official") != null) {
                link = httpsSource(r.optJSONObject("official").optString("url"));
                if (link == null || !"www.nfl.com".equals(link.getHost())) continue;
                title = "Listy nieaktywnych NFL";
            } else continue;
            double p = r.optDouble("prob_home");
            if (!Double.isFinite(p) || p < 0 || p > 1) continue;
            shown++;
            Ui.gap(box, this, 12);
            Ui.divider(box, this);
            Ui.gap(box, this, 9);
            box.addView(Ui.text(this, title, 15, Ui.MINT, true));
            box.addView(Ui.text(this, MainActivity.snapshotDate(r.optString("recorded_utc")) + "  •  czas polski", 12, Ui.MUTED, false));
            Ui.gap(box, this, 5);
            box.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f%%   ·   %s %.1f%%",
                    away, 100*(1-p), home, 100*p), 15, Ui.WHITE, true));
            JSONObject qb = r.optJSONObject("qb");
            if (qb != null && qb.length() > 0) {
                for (String side : new String[]{"away", "home"}) {
                    String name = qb.optString(side);
                    if (!name.isEmpty()) box.addView(Ui.text(this, ("home".equals(side) ? home : away)
                            + "  ·  QB na liście składu  " + name, 13, Ui.MUTED, false));
                }
            }
            for (String field : new String[]{"changes", "inactive_roles"}) {
                JSONArray entries = r.optJSONArray(field);
                if (entries == null) continue;
                for (int j = 0; j < entries.length() && j < 12; j++) {
                    JSONObject item = entries.optJSONObject(j);
                    if (item == null) continue;
                    String team = "home".equals(item.optString("side")) ? home : away;
                    String text = "changes".equals(field) ? item.optString("before") + " → " + item.optString("after")
                            : item.optString("name") + " na liście nieaktywnych";
                    box.addView(Ui.text(this, team + "  ·  " + item.optString("role") + "  " + text, 14, Ui.WHITE, false));
                }
            }
            double test = r.optDouble("scenario_home");
            if (Double.isFinite(test) && test >= 0 && test <= 1) {
                box.addView(Ui.text(this, String.format(MatchDesign.PL,
                        "Test wpływu QB  ·  %s %.1f%%  /  %s %.1f%%", away, 100*(1-test), home, 100*test),
                        13, Ui.CYAN, false));
            }
            if (link != null) {
                final Uri source = link;
                TextView action = Ui.text(this, "Zobacz listy na NFL.com  ↗", 14, Ui.MINT, true);
                action.setMinHeight(Ui.dp(this, 48));
                action.setGravity(Gravity.CENTER_VERTICAL);
                action.setOnClickListener(v -> openSource(source));
                box.addView(action);
            }
        }
        if (shown == 0) return;
        Ui.gap(box, this, 10);
        box.addView(Ui.text(this, "Kolejność na liście składu nie potwierdza występu. Test wpływu QB jest eksperymentalny i nie zmienia głównej prognozy.", 12, Ui.MUTED, false));
        Ui.gap(content, this, 14);
        content.addView(box);
    }

    private void renderPregameAnalysis(LinearLayout content, JSONObject analysis) {
        if (analysis == null) return;
        JSONArray sources = analysis.optJSONArray("context");
        boolean hasContext = false;
        if (sources != null) {
            for (int i = 0; i < sources.length(); i++) {
                JSONObject entry = sources.optJSONObject(i);
                if (entry == null) continue;
                String summary = optionalText(entry, "text");
                String label = optionalText(entry, "source_label");
                Uri source = httpsSource(optionalText(entry, "source_url"));
                if (summary.isEmpty() || label.isEmpty() || source == null) continue;
                if (!hasContext) {
                    Ui.gap(content, this, 20);
                    Ui.divider(content, this);
                    Ui.gap(content, this, 13);
                    section(content, "Co może zmienić obraz meczu");
                    hasContext = true;
                } else {
                    Ui.gap(content, this, 12);
                    Ui.divider(content, this);
                    Ui.gap(content, this, 12);
                }
                content.addView(Ui.text(this, summary, 14, Ui.WHITE, false));
                String time = optionalText(entry, "published_utc");
                String sourceText = label;
                if (!time.isEmpty()) sourceText += "  •  " + MainActivity.snapshotDate(time);
                TextView link = Ui.text(this, sourceText + "  ↗", 13, Ui.MINT, true);
                link.setGravity(Gravity.CENTER_VERTICAL);
                link.setMinHeight(Ui.dp(this, 48));
                link.setFocusable(true);
                link.setContentDescription("Otwórz źródło: " + sourceText);
                link.setOnClickListener(v -> openSource(source));
                content.addView(link);
            }
        }

        String watch = optionalText(analysis, "watch");
        if (!watch.isEmpty()) {
            Ui.gap(content, this, 20);
            Ui.divider(content, this);
            Ui.gap(content, this, 13);
            section(content, "Na co patrzeć");
            content.addView(Ui.text(this, watch, 14, Ui.WHITE, false));
        }
    }

    private static String optionalText(JSONObject object, String key) {
        Object value = object.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static Uri httpsSource(String value) {
        try {
            URI parsed = new URI(value);
            if ("https".equalsIgnoreCase(parsed.getScheme())
                    && parsed.getHost() != null && parsed.getRawUserInfo() == null) {
                return Uri.parse(parsed.normalize().toASCIIString()).normalizeScheme();
            }
        } catch (URISyntaxException ignored) {
        }
        return null;
    }

    private void openSource(Uri source) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, source);
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Brak aplikacji do otwarcia źródła.", Toast.LENGTH_SHORT).show();
        }
    }

    private void section(LinearLayout container, String title) {
        container.addView(MatchDesign.heading(this, title, 21));
        Ui.gap(container, this, 8);
    }

    private void metric(String label, String value) {
        LinearLayout row = Ui.row(this);
        TextView left = Ui.text(this, label, 13, Ui.MUTED, false);
        TextView right = Ui.text(this, value, 14, Ui.WHITE, true);
        right.setGravity(Gravity.END);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        statistics.addView(row);
        Ui.gap(statistics, this, 10);
        Ui.divider(statistics, this);
        Ui.gap(statistics, this, 10);
    }

    private void probabilitySource(String label, double homeChance, String away, String home) {
        statistics.addView(Ui.text(this, label.toUpperCase(MatchDesign.PL), 11, Ui.MINT, true));
        Ui.gap(statistics, this, 4);
        statistics.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f%%   •   %s %.1f%%",
                away, (1 - homeChance) * 100, home, homeChance * 100), 16, Ui.WHITE, true));
    }

    private void range(String club, double low, double high, int color) {
        LinearLayout row = Ui.row(this);
        TextView name = Ui.text(this, club, 17, color, true);
        TextView values = Ui.text(this, String.format(MatchDesign.PL, "%.0f–%.0f punktów", low, high), 17, Ui.WHITE, true);
        values.setGravity(Gravity.END);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(values, new LinearLayout.LayoutParams(0, -2, 1));
        statistics.addView(row);
        Ui.gap(statistics, this, 12);
    }

    private void renderProfiles(String away, String home) {
        JSONObject data = game.optJSONObject("preweek_context");
        if (data == null) return;
        Ui.gap(statistics, this, 26);
        section(statistics, "Profile z wcześniejszych tygodni");
        profile(away, data.optJSONObject("away"));
        profile(home, data.optJSONObject("home"));
        String period = MainActivity.playoffLabel(game.optString("game_type")).isEmpty()
                ? "w bieżącym sezonie przed tą kolejką"
                : "w zakończonym sezonie regularnym";
        statistics.addView(Ui.text(this, "Wskaźniki opisują zagrywki " + period + ". Udane zagranie oznacza zdobycie co najmniej 40% potrzebnych jardów na 1. próbie, 60% na 2. lub 100% na 3. i 4. To opis stylu drużyn, a nie bezpośrednie wyjaśnienie decyzji modelu.", 12, Ui.MUTED, false));
    }

    private void profile(String club, JSONObject side) {
        if (side == null) return;
        JSONObject offense = side.optJSONObject("offense");
        JSONObject defense = side.optJSONObject("defense");
        JSONObject allOff = offense == null ? null : offense.optJSONObject("all");
        JSONObject allDef = defense == null ? null : defense.optJSONObject("all");
        statistics.addView(Ui.text(this, club, 17, Ui.MINT, true));
        Ui.gap(statistics, this, 8);
        if (allOff != null && allOff.optInt("plays") >= 30) {
            int plays = allOff.optInt("plays");
            int success = allOff.optInt("successful_plays");
            int passes = allOff.optInt("pass_plays");
            metric("Udane zagrywki w ataku", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
            metric("Udział podań", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * passes / plays, plays));
        } else {
            statistics.addView(Ui.text(this, "Za mało zagrań ofensywnych z wcześniejszych tygodni.", 13, Ui.MUTED, false));
        }
        if (allDef != null && allDef.optInt("plays_faced") >= 30) {
            int plays = allDef.optInt("plays_faced");
            int success = allDef.optInt("successful_plays_allowed");
            metric("Udane zagrywki rywali", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
        }
        Ui.gap(statistics, this, 10);
    }
}


