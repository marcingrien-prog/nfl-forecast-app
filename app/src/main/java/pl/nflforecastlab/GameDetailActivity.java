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
        toolbar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 48)));
        TextView title = MatchDesign.heading(this, "NFL Prognozy", 22);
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
        double pHome = game.optDouble("prob_home", 0.5);
        double pAway = 1 - pHome;
        double awayPoints = game.optDouble("away_points");
        double homePoints = game.optDouble("home_points");
        String playoffRound = MainActivity.playoffLabel(game.optString("game_type"));

        content.addView(MatchDesign.heading(this,
                MatchDesign.teamName(away) + " – " + MatchDesign.teamName(home), 29));
        Ui.gap(content, this, 5);
        content.addView(Ui.text(this, MatchDesign.dateLine(game), 13, Ui.MUTED, true));
        Ui.gap(content, this, 10);
        LinearLayout banner = MatchDesign.teamBanner(this, away, home, 92, 63);
        banner.setContentDescription("Logotypy drużyn " + MatchDesign.teamName(away) + " i " + MatchDesign.teamName(home));
        content.addView(banner);

        renderConclusion(pHome, away, home, game.optJSONObject("analysis"));
        SignalPanel.details(this, content, game);
        renderUpdates(away, home);
        renderPregameAnalysis(game.optJSONObject("analysis"));

        Ui.gap(content, this, 16);
        LinearLayout disclosure = Ui.column(this);
        disclosure.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, this));
        disclosure.setMinimumHeight(Ui.dp(this, 64));
        disclosure.setGravity(Gravity.CENTER_VERTICAL);
        disclosure.setPadding(Ui.dp(this, 13), Ui.dp(this, 7), Ui.dp(this, 13), Ui.dp(this, 7));
        TextView title = MatchDesign.heading(this, "Liczby i modele  ▾", 19);
        disclosure.addView(title);
        disclosure.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f%%  •  %s %.1f%%",
                away, 100 * pAway, home, 100 * pHome), 14, Ui.MUTED, false));
        disclosure.setFocusable(true);
        disclosure.setContentDescription("Rozwiń liczby i modele");
        content.addView(disclosure);

        statistics = Ui.column(this);
        statistics.setVisibility(View.GONE);
        content.addView(statistics);
        disclosure.setOnClickListener(v -> {
            boolean open = statistics.getVisibility() != View.VISIBLE;
            if (open && statistics.getChildCount() == 0) renderStatistics(away, home, awayPoints, homePoints, playoffRound);
            statistics.setVisibility(open ? View.VISIBLE : View.GONE);
            title.setText(open ? "Liczby i modele  ▴" : "Liczby i modele  ▾");
            disclosure.setContentDescription(open ? "Zwiń liczby i modele" : "Rozwiń liczby i modele");
        });
        Ui.gap(content, this, 14);
    }

    private void renderConclusion(double pHome, String away, String home, JSONObject analysis) {
        double favoriteChance = Math.max(pHome, 1 - pHome);
        String favorite = MatchDesign.teamName(pHome > .5 ? home : away);
        String headline = favoriteChance <= .55 ? "Model przewiduje wyrównany mecz"
                : favoriteChance >= .70 ? "Wyraźna przewaga " + favorite : favorite + " z przewagą w prognozie";
        Ui.gap(content, this, 16);
        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.TOP);
        View marker = new View(this);
        marker.setBackgroundColor(Ui.MINT);
        row.addView(marker, new LinearLayout.LayoutParams(Ui.dp(this, 4), -1));
        LinearLayout text = Ui.column(this);
        text.setPadding(Ui.dp(this, 12), 0, 0, 0);
        text.addView(MatchDesign.heading(this, headline, 28));
        String reason = analysis == null ? "" : optionalText(analysis, "model_reason");
        if (!reason.isEmpty()) {
            Ui.gap(text, this, 6);
            TextView reasonView = Ui.text(this, reason, 15, Ui.WHITE, false);
            reasonView.setLineSpacing(Ui.dp(this, 2), 1f);
            text.addView(reasonView);
        }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(row);
    }

    private void renderStatistics(String away, String home, double awayPoints, double homePoints, String playoffRound) {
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

        Ui.gap(statistics, this, 26);
        section(statistics, "Zakres punktów 80%");
        range(away, game.optDouble("away_points_80_low"), game.optDouble("away_points_80_high"), Ui.MINT);
        range(home, game.optDouble("home_points_80_low"), game.optDouble("home_points_80_high"), Ui.CYAN);
        statistics.addView(Ui.text(this, "Każdy zakres dotyczy punktów jednej drużyny osobno. Historyczne pokrycie takich zakresów wyniosło około 81%; nie jest to 80% szans na podany wynik meczu.", 12, Ui.MUTED, false));

        if (game.has("prob_home_elo")) {
            Ui.gap(statistics, this, 26);
            section(statistics, game.has("prob_home_situational") ? "Składowe prognozy" : "Punkt odniesienia: Elo");
            double eloHome = game.optDouble("prob_home_elo", 0.5);
            probabilitySource("Elo", eloHome, away, home);
            if (game.has("prob_home_situational")) {
                double situationalHome = game.optDouble("prob_home_situational", 0.5);
                Ui.gap(statistics, this, 14);
                probabilitySource("Model sytuacyjny", situationalHome, away, home);
                if (game.has("blend_weight_situational")) {
                    double weight = game.optDouble("blend_weight_situational", 0.5);
                    Ui.gap(statistics, this, 14);
                    statistics.addView(Ui.text(this, String.format(MatchDesign.PL,
                            "Wynik końcowy: %.0f%% Elo + %.0f%% model sytuacyjny.",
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

    private void renderUpdates(String away, String home) {
        JSONArray updates = game.optJSONArray("intel_history");
        if (updates == null || updates.length() == 0) return;
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 15);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, this));
        box.addView(MatchDesign.heading(this, "Przed meczem", 20));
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

    private void renderPregameAnalysis(JSONObject analysis) {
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


