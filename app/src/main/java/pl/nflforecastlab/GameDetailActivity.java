package pl.nflforecastlab;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

public class GameDetailActivity extends Activity {
    private LinearLayout content;
    private JSONObject game;
    private String snapshot;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        try { game = new JSONObject(getIntent().getStringExtra("game")); }
        catch (Exception e) { finish(); return; }
        snapshot = getIntent().getStringExtra("snapshot");
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), 0);
        LinearLayout toolbar = Ui.row(this);
        TextView back = Ui.text(this, "‹", 36, Ui.MINT, false);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setContentDescription("Wróć do meczów");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 48)));
        TextView title = Ui.text(this, "ANALIZA MECZU", 16, Ui.WHITE, true);
        title.setLetterSpacing(0.08f);
        toolbar.addView(title);
        root.addView(toolbar);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 30));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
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

        TextView date = Ui.text(this, MainActivity.gameDate(game.optString("gameday")).toUpperCase(new Locale("pl", "PL")), 12, Ui.MINT, true);
        date.setLetterSpacing(0.1f);
        content.addView(date);
        Ui.gap(content, this, 7);
        content.addView(Ui.text(this, (playoffRound.isEmpty() ? "Tydzień " + game.optInt("week") : playoffRound) + "  •  sezon " + game.optInt("season"), 13, Ui.MUTED, false));
        Ui.gap(content, this, 20);

        LinearLayout hero = Ui.column(this);
        hero.setPadding(Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18));
        hero.setBackground(Ui.outline(Ui.SURFACE, Ui.MINT, this));
        LinearLayout teams = Ui.row(this);
        teams.addView(team(away), new LinearLayout.LayoutParams(0, -2, 1));
        TextView versus = Ui.text(this, "@", 18, Ui.MUTED, false);
        versus.setGravity(Gravity.CENTER);
        teams.addView(versus, new LinearLayout.LayoutParams(Ui.dp(this, 28), -2));
        teams.addView(team(home), new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(teams);
        Ui.gap(hero, this, 22);
        TextView scoreLabel = Ui.text(this, "PROGNOZOWANE ŚREDNIE PUNKTY", 11, Ui.MUTED, true);
        scoreLabel.setGravity(Gravity.CENTER);
        hero.addView(scoreLabel);
        TextView score = Ui.text(this, String.format(Locale.US, "%.1f  –  %.1f", awayPoints, homePoints), 34, Ui.WHITE, true);
        score.setGravity(Gravity.CENTER);
        hero.addView(score);
        Ui.gap(hero, this, 18);
        hero.addView(Ui.text(this, "Prawdopodobieństwo zwycięstwa", 14, Ui.WHITE, true));
        Ui.gap(hero, this, 8);
        LinearLayout probs = Ui.row(this);
        TextView left = Ui.text(this, String.format(Locale.US, "%s  %.1f%%", away, 100 * pAway), 15, Ui.MINT, true);
        TextView right = Ui.text(this, String.format(Locale.US, "%.1f%%  %s", 100 * pHome, home), 15, Ui.CYAN, true);
        right.setGravity(Gravity.END);
        probs.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        probs.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        hero.addView(probs);
        Ui.gap(hero, this, 9);
        LinearLayout bar = Ui.row(this);
        View awayBar = new View(this);
        awayBar.setBackground(Ui.background(Ui.MINT, 4, this));
        View homeBar = new View(this);
        homeBar.setBackground(Ui.background(Ui.CYAN, 4, this));
        bar.addView(awayBar, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), (float) Math.max(0.01, pAway)));
        bar.addView(homeBar, new LinearLayout.LayoutParams(0, Ui.dp(this, 8), (float) Math.max(0.01, pHome)));
        hero.addView(bar);
        content.addView(hero);

        renderPregameAnalysis(game.optJSONObject("analysis"));

        Ui.gap(content, this, 26);
        section("Analiza punktowa");
        double gap = Math.abs(awayPoints - homePoints);
        String leader = awayPoints >= homePoints ? away : home;
        metric("Przewaga w średniej punktów", String.format(Locale.US, "%s  +%.1f pkt", leader, gap));
        metric("Suma średnich punktów", String.format(Locale.US, "%.1f pkt", awayPoints + homePoints));
        content.addView(Ui.text(this, "To różnica i suma prognozowanych średnich. Nie oznaczają szansy na dokładny wynik ani osobnej prognozy sumy punktów.", 12, Ui.MUTED, false));

        Ui.gap(content, this, 26);
        section("Zakres punktów 80%");
        range(away, game.optDouble("away_points_80_low"), game.optDouble("away_points_80_high"), Ui.MINT);
        range(home, game.optDouble("home_points_80_low"), game.optDouble("home_points_80_high"), Ui.CYAN);
        content.addView(Ui.text(this, "Każdy zakres dotyczy punktów jednej drużyny osobno. Historyczne pokrycie takich zakresów wyniosło około 81%; nie jest to 80% szans na podany wynik meczu.", 12, Ui.MUTED, false));

        if (game.has("prob_home_elo")) {
            Ui.gap(content, this, 26);
            section(game.has("prob_home_situational") ? "Składowe prognozy" : "Punkt odniesienia: Elo");
            double eloHome = game.optDouble("prob_home_elo", 0.5);
            probabilitySource("Elo", eloHome, away, home);
            if (game.has("prob_home_situational")) {
                double situationalHome = game.optDouble("prob_home_situational", 0.5);
                Ui.gap(content, this, 14);
                probabilitySource("Model sytuacyjny", situationalHome, away, home);
                if (game.has("blend_weight_situational")) {
                    double weight = game.optDouble("blend_weight_situational", 0.5);
                    Ui.gap(content, this, 14);
                    content.addView(Ui.text(this, String.format(Locale.US,
                            "Wynik końcowy: %.0f%% Elo + %.0f%% model sytuacyjny.",
                            100 * (1 - weight), 100 * weight), 13, Ui.WHITE, false));
                }
                Ui.gap(content, this, 9);
                content.addView(Ui.text(this, "Wagi dobrano na wcześniejszych prognozach historycznych. Różnica między modelami nie określa pewności wyniku.", 12, Ui.MUTED, false));
            } else {
                content.addView(Ui.text(this, "Elo to prostszy model porównawczy. Różnica między modelami nie jest miarą pewności prognozy.", 12, Ui.MUTED, false));
            }
        }

        if (game.has("preweek_context")) renderProfiles(away, home);

        Ui.gap(content, this, 26);
        section("Jak powstaje prognoza?");
        String method = playoffRound.isEmpty()
                ? "Model zwycięzcy łączy ocenę Elo z profilami zagrywek ofensywy i defensywy z wcześniejszych tygodni. Punkty szacuje osobny model statystyczny. Wyniki pokazują prawdopodobieństwa i średnie, nie gwarancję przebiegu meczu."
                : "W play-offach model punktów korzysta z danych zakończonego sezonu regularnego. Szansa zwycięstwa wynika z rozkładów prognozowanych punktów obu drużyn. Elo służy jako porównanie. Wyniki nie gwarantują przebiegu meczu.";
        content.addView(Ui.text(this, method, 14, Ui.WHITE, false));
        Ui.gap(content, this, 17);
        content.addView(Ui.text(this, "Źródło: nflverse (CC BY 4.0)  •  Dane: " + MainActivity.snapshotDate(snapshot == null ? "" : snapshot), 11, Ui.MUTED, false));
    }

    private void renderPregameAnalysis(JSONObject analysis) {
        if (analysis == null) return;
        String reason = optionalText(analysis, "model_reason");
        if (reason.isEmpty()) return;

        Ui.gap(content, this, 26);
        section("Skąd ta prognoza?");
        content.addView(Ui.text(this, reason, 15, Ui.WHITE, false));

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
                    section("Co może zmienić obraz meczu?");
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
            section("Na co patrzeć?");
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

    private LinearLayout team(String code) {
        LinearLayout block = Ui.column(this);
        block.setGravity(Gravity.CENTER);
        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView fallback = Ui.text(this, code, 28, Ui.WHITE, true);
        fallback.setGravity(Gravity.CENTER);
        int side = Ui.dp(this, 78);
        block.addView(logo, new LinearLayout.LayoutParams(side, side));
        block.addView(fallback, new LinearLayout.LayoutParams(side, side));
        TeamLogos.bind(this, logo, fallback, code);
        Ui.gap(block, this, 6);
        TextView name = Ui.text(this, code, 24, Ui.WHITE, true);
        name.setGravity(Gravity.CENTER);
        block.addView(name);
        return block;
    }

    private void section(String title) {
        content.addView(Ui.text(this, title, 21, Ui.WHITE, true));
        Ui.gap(content, this, 13);
    }

    private void metric(String label, String value) {
        LinearLayout row = Ui.row(this);
        TextView left = Ui.text(this, label, 13, Ui.MUTED, false);
        TextView right = Ui.text(this, value, 14, Ui.WHITE, true);
        right.setGravity(Gravity.END);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(row);
        Ui.gap(content, this, 10);
        Ui.divider(content, this);
        Ui.gap(content, this, 10);
    }

    private void probabilitySource(String label, double homeChance, String away, String home) {
        content.addView(Ui.text(this, label.toUpperCase(new Locale("pl", "PL")), 11, Ui.MINT, true));
        Ui.gap(content, this, 4);
        content.addView(Ui.text(this, String.format(Locale.US, "%s %.1f%%   •   %s %.1f%%",
                away, (1 - homeChance) * 100, home, homeChance * 100), 16, Ui.WHITE, true));
    }

    private void range(String club, double low, double high, int color) {
        LinearLayout row = Ui.row(this);
        TextView name = Ui.text(this, club, 17, color, true);
        TextView values = Ui.text(this, String.format(Locale.US, "%.0f–%.0f punktów", low, high), 17, Ui.WHITE, true);
        values.setGravity(Gravity.END);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(values, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(row);
        Ui.gap(content, this, 12);
    }

    private void renderProfiles(String away, String home) {
        JSONObject data = game.optJSONObject("preweek_context");
        if (data == null) return;
        Ui.gap(content, this, 26);
        section("Profile z wcześniejszych tygodni");
        profile(away, data.optJSONObject("away"));
        profile(home, data.optJSONObject("home"));
        String period = MainActivity.playoffLabel(game.optString("game_type")).isEmpty()
                ? "w bieżącym sezonie przed tą kolejką"
                : "w zakończonym sezonie regularnym";
        content.addView(Ui.text(this, "Wskaźniki opisują zagrywki " + period + ". Udane zagranie oznacza zdobycie co najmniej 40% potrzebnych jardów na 1. próbie, 60% na 2. lub 100% na 3. i 4. To opis stylu drużyn, a nie bezpośrednie wyjaśnienie decyzji modelu.", 12, Ui.MUTED, false));
    }

    private void profile(String club, JSONObject side) {
        if (side == null) return;
        JSONObject offense = side.optJSONObject("offense");
        JSONObject defense = side.optJSONObject("defense");
        JSONObject allOff = offense == null ? null : offense.optJSONObject("all");
        JSONObject allDef = defense == null ? null : defense.optJSONObject("all");
        content.addView(Ui.text(this, club, 17, Ui.MINT, true));
        Ui.gap(content, this, 8);
        if (allOff != null && allOff.optInt("plays") >= 30) {
            int plays = allOff.optInt("plays");
            int success = allOff.optInt("successful_plays");
            int passes = allOff.optInt("pass_plays");
            metric("Udane zagrywki w ataku", String.format(Locale.US, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
            metric("Udział podań", String.format(Locale.US, "%.1f%%  (n=%d)", 100.0 * passes / plays, plays));
        } else {
            content.addView(Ui.text(this, "Za mało zagrań ofensywnych z wcześniejszych tygodni.", 13, Ui.MUTED, false));
        }
        if (allDef != null && allDef.optInt("plays_faced") >= 30) {
            int plays = allDef.optInt("plays_faced");
            int success = allDef.optInt("successful_plays_allowed");
            metric("Udane zagrywki rywali", String.format(Locale.US, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
        }
        Ui.gap(content, this, 10);
    }
}

