package pl.nflforecastlab;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private static final String DEFAULT_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/forecast.json";
    private static final String PERFORMANCE_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/performance.json";
    private static final int PERFORMANCE_TAB = 2;
    private LinearLayout content;
    private TextView status;
    private LinearLayout navigation;
    private JSONObject forecast;
    private JSONObject performance;
    private final PerformancePanel performancePanel = new PerformancePanel();
    private boolean loadingPerformance;
    private JSONArray recentGames = new JSONArray();
    private int selectedTab = 0;
    private boolean loading = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 35) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().setStatusBarColor(Ui.BG);
            getWindow().setNavigationBarColor(Ui.BG);
        }
        try {
            String saved = getPreferences(MODE_PRIVATE).getString("forecast_json", null);
            if (saved == null) saved = read(getAssets().open("initial_forecasts.json"));
            forecast = new JSONObject(saved);
            recentGames = new JSONArray(getPreferences(MODE_PRIVATE).getString("recent_games", "[]"));
        } catch (Exception ignored) { forecast = null; }
        try {
            performance = parsePerformance(getPreferences(MODE_PRIVATE).getString("performance_json", "{}"));
        } catch (Exception ignored) { performance = null; }
        buildShell();
        render();
        refreshOnline();
    }

    private void buildShell() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        int sidePadding = Ui.dp(this, 14);
        int topPadding = Ui.dp(this, 10);
        int bottomGap = Ui.dp(this, 8);
        root.setPadding(sidePadding, topPadding, sidePadding, bottomGap);
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
                Insets safe = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(sidePadding + safe.left, topPadding + safe.top,
                        sidePadding + safe.right, bottomGap + safe.bottom);
                return windowInsets;
            });
        }
        LinearLayout header = Ui.row(this);
        TextView brand = Ui.text(this, "NFL  /  PROGNOZY", 18, Ui.WHITE, true);
        brand.setLetterSpacing(0.08f);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView refresh = Ui.text(this, "↻", 30, Ui.MINT, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Odśwież prognozy i wyniki");
        refresh.setOnClickListener(v -> refreshOnline());
        header.addView(refresh, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        root.addView(header);

        status = Ui.text(this, "", 12, Ui.MUTED, false);
        status.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 10));
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        navigation = Ui.row(this);
        navigation.setBackground(Ui.background(Ui.SURFACE, 20, this));
        int barPadding = Ui.dp(this, 4);
        navigation.setPadding(barPadding, barPadding, barPadding, barPadding);
        root.addView(navigation);
        setContentView(root);
        root.requestApplyInsets();
    }

    private void render() {
        content.removeAllViews();
        renderNavigation();
        if (selectedTab == 0) renderForecasts();
        else if (selectedTab == 1) renderResults();
        else if (selectedTab == PERFORMANCE_TAB) performancePanel.render(this, content, performance, this::render);
        else renderInformation();
        if (!loading) {
            status.setText(forecast == null ? "Brak prognoz • połącz z internetem lub wczytaj plik" : "Prognozy z " + snapshotDate(forecast.optString("source_retrieved_utc")) + "  •  dostępne offline");
        }
    }

    private void renderNavigation() {
        navigation.removeAllViews();
        String[] labels = {"Mecze", "Wyniki", "Skuteczność", "Informacje"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            boolean active = i == selectedTab;
            int color = active ? Ui.MINT : Ui.MUTED;
            LinearLayout holder = Ui.column(this);
            holder.setGravity(Gravity.CENTER);
            holder.setSelected(active);
            holder.setFocusable(true);
            if (active) holder.setBackground(Ui.background(Ui.SURFACE_ALT, 15, this));
            int iconSize = Ui.dp(this, 23);
            holder.addView(new NavigationIcon(this, i, color), new LinearLayout.LayoutParams(iconSize, iconSize));
            Ui.gap(holder, this, 4);
            TextView label = Ui.text(this, labels[i], 14, color, active);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            label.setSingleLine(true);
            label.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, TypedValue.COMPLEX_UNIT_SP);
            label.setGravity(Gravity.CENTER);
            holder.addView(label, new LinearLayout.LayoutParams(-1, Ui.dp(this, 22)));
            holder.setContentDescription(labels[i]);
            holder.setOnClickListener(v -> { selectedTab = tab; render(); });
            navigation.addView(holder, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1));
        }
    }

    private void renderForecasts() {
        if (forecast == null) {
            content.addView(Ui.text(this, "Nie ma jeszcze prognoz do wyświetlenia.", 17, Ui.WHITE, true));
            return;
        }
        int season = forecast.optInt("season");
        int week = forecast.optInt("week");
        JSONArray listedGames = forecast.optJSONArray("games");
        JSONObject firstGame = listedGames == null ? null : listedGames.optJSONObject(0);
        String round = firstGame == null ? "" : firstGame.optString("game_type");
        String phase = playoffLabel(round);
        TextView eyebrow = Ui.text(this, "SEZON " + season + "  /  " + (phase.isEmpty() ? "TYDZIEŃ " + week : phase.toUpperCase(new Locale("pl", "PL"))), 12, Ui.MINT, true);
        eyebrow.setLetterSpacing(0.12f);
        content.addView(eyebrow);
        Ui.gap(content, this, 8);
        content.addView(Ui.text(this, "Nadchodzące mecze", 28, Ui.WHITE, true));
        Ui.gap(content, this, 18);
        JSONArray games = listedGames;
        if (games == null || games.length() == 0) {
            content.addView(Ui.text(this, "Brak zaplanowanych spotkań w aktualnym pliku.", 15, Ui.MUTED, false));
            return;
        }
        ArrayList<JSONObject> upcoming = new ArrayList<>();
        for (int i = 0; i < games.length(); i++) {
            JSONObject game = games.optJSONObject(i);
            if (game != null && isStillUpcoming(game)) upcoming.add(game);
        }
        upcoming.sort(Comparator.comparing(g -> g.optString("gameday")));
        if (upcoming.isEmpty()) {
            content.addView(Ui.text(this, "W tym pliku nie ma już nadchodzących spotkań. Nowe prognozy pojawią się po publikacji kolejnej kolejki.", 15, Ui.MUTED, false));
            return;
        }
        addGameCard(upcoming.get(0), true);
        if (upcoming.size() > 1) {
            Ui.gap(content, this, 24);
            content.addView(Ui.text(this, "Kolejne spotkania", 19, Ui.WHITE, true));
            Ui.gap(content, this, 10);
            for (int i = 1; i < upcoming.size(); i++) addGameCard(upcoming.get(i), false);
        }
    }

    private boolean isStillUpcoming(JSONObject game) {
        for (int i = 0; i < recentGames.length(); i++) {
            JSONObject result = recentGames.optJSONObject(i);
            if (result != null && game.optString("game_id").equals(result.optString("game_id"))) return false;
        }
        try {
            LocalDate day = LocalDate.parse(game.optString("gameday"));
            return !day.isBefore(LocalDate.now(ZoneId.of("Europe/Warsaw")).minusDays(1));
        } catch (Exception ignored) { return true; }
    }

    public static String playoffLabel(String type) {
        if ("WC".equals(type)) return "Dzika karta";
        if ("DIV".equals(type)) return "Runda dywizyjna";
        if ("CON".equals(type)) return "Finał konferencji";
        if ("SB".equals(type)) return "Super Bowl";
        return "";
    }

    private void addGameCard(JSONObject game, boolean featured) {
        String away = game.optString("away_team");
        String home = game.optString("home_team");
        double pHome = game.optDouble("prob_home", 0.5);
        double pAway = 1 - pHome;
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, featured ? 18 : 14), Ui.dp(this, 16), Ui.dp(this, featured ? 18 : 14));
        card.setBackground(Ui.outline(featured ? Ui.SURFACE : Ui.BG, featured ? Ui.MINT : Ui.SURFACE_ALT, this));
        TextView date = Ui.text(this, (featured ? "NASTĘPNY MECZ  •  " : "") + gameDate(game.optString("gameday")), 12, featured ? Ui.MINT : Ui.MUTED, true);
        date.setLetterSpacing(0.05f);
        card.addView(date);
        Ui.gap(card, this, featured ? 18 : 12);

        LinearLayout teams = Ui.row(this);
        teams.addView(teamBlock(away, true, featured), new LinearLayout.LayoutParams(0, -2, 1));
        TextView at = Ui.text(this, "@", 16, Ui.MUTED, false);
        at.setGravity(Gravity.CENTER);
        teams.addView(at, new LinearLayout.LayoutParams(Ui.dp(this, 28), -2));
        teams.addView(teamBlock(home, false, featured), new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(teams);
        Ui.gap(card, this, featured ? 18 : 12);

        TextView scoreLabel = Ui.text(this, "PROGNOZA PUNKTÓW", 11, Ui.MUTED, true);
        scoreLabel.setGravity(Gravity.CENTER);
        card.addView(scoreLabel);
        TextView score = Ui.text(this, String.format(Locale.US, "%.1f  –  %.1f", game.optDouble("away_points"), game.optDouble("home_points")), featured ? 32 : 24, Ui.WHITE, true);
        score.setGravity(Gravity.CENTER);
        card.addView(score);
        Ui.gap(card, this, 12);
        addProbabilityBar(card, pAway, pHome, away, home);
        Ui.gap(card, this, featured ? 14 : 9);
        TextView action = Ui.text(this, "Zobacz analizę meczu  ›", 13, Ui.MINT, true);
        action.setGravity(Gravity.END);
        card.addView(action);
        card.setOnClickListener(v -> openGame(game));
        card.setContentDescription("Analiza meczu " + away + " kontra " + home);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, Ui.dp(this, 11));
        content.addView(card, params);
    }

    private LinearLayout teamBlock(String code, boolean left, boolean featured) {
        LinearLayout block = Ui.column(this);
        block.setGravity(left ? Gravity.START : Gravity.END);
        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView fallback = Ui.text(this, code, featured ? 25 : 20, Ui.WHITE, true);
        fallback.setGravity(Gravity.CENTER);
        int side = Ui.dp(this, featured ? 58 : 40);
        block.addView(logo, new LinearLayout.LayoutParams(side, side));
        block.addView(fallback, new LinearLayout.LayoutParams(side, side));
        TeamLogos.bind(this, logo, fallback, code);
        TextView name = Ui.text(this, code, featured ? 23 : 19, Ui.WHITE, true);
        block.addView(name);
        return block;
    }

    private void addProbabilityBar(LinearLayout card, double pAway, double pHome, String away, String home) {
        LinearLayout labels = Ui.row(this);
        TextView left = Ui.text(this, String.format(Locale.US, "%s  %.1f%%", away, 100 * pAway), 13, Ui.MINT, true);
        TextView right = Ui.text(this, String.format(Locale.US, "%.1f%%  %s", 100 * pHome, home), 13, Ui.CYAN, true);
        right.setGravity(Gravity.END);
        labels.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        labels.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(labels);
        Ui.gap(card, this, 6);
        LinearLayout bar = Ui.row(this);
        View awaySide = new View(this);
        awaySide.setBackground(Ui.background(Ui.MINT, 4, this));
        View homeSide = new View(this);
        homeSide.setBackground(Ui.background(Ui.CYAN, 4, this));
        bar.addView(awaySide, new LinearLayout.LayoutParams(0, Ui.dp(this, 7), (float) Math.max(0.01, pAway)));
        bar.addView(homeSide, new LinearLayout.LayoutParams(0, Ui.dp(this, 7), (float) Math.max(0.01, pHome)));
        card.addView(bar);
        Ui.gap(card, this, 5);
        card.addView(Ui.text(this, "Prawdopodobieństwo zwycięstwa według modelu", 11, Ui.MUTED, false));
    }

    private void openGame(JSONObject game) {
        Intent intent = new Intent(this, GameDetailActivity.class);
        JSONObject detail;
        try {
            detail = new JSONObject(game.toString());
            if (!detail.has("season")) detail.put("season", forecast.optInt("season"));
            if (!detail.has("week")) detail.put("week", forecast.optInt("week"));
        } catch (Exception ignored) { detail = game; }
        intent.putExtra("game", detail.toString());
        intent.putExtra("snapshot", forecast.optString("source_retrieved_utc"));
        startActivity(intent);
    }

    private void renderResults() {
        content.addView(Ui.text(this, "Ostatnie wyniki", 28, Ui.WHITE, true));
        Ui.gap(content, this, 6);
        content.addView(Ui.text(this, "Zakończone mecze sezonu zasadniczego", 13, Ui.MUTED, false));
        Ui.gap(content, this, 18);
        if (recentGames.length() == 0) {
            content.addView(Ui.text(this, "Wyniki pojawią się po synchronizacji.", 15, Ui.MUTED, false));
            return;
        }
        for (int i = 0; i < recentGames.length(); i++) {
            JSONObject row = recentGames.optJSONObject(i);
            if (row == null) continue;
            LinearLayout item = Ui.column(this);
            item.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            item.setBackground(Ui.background(Ui.SURFACE, 16, this));
            item.addView(Ui.text(this, gameDate(row.optString("gameday")), 12, Ui.MUTED, false));
            Ui.gap(item, this, 7);
            String line = row.optString("away_team") + " " + row.optString("away_score") + "  –  " + row.optString("home_score") + " " + row.optString("home_team");
            item.addView(Ui.text(this, line, 20, Ui.WHITE, true));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.setMargins(0, 0, 0, Ui.dp(this, 10));
            content.addView(item, params);
        }
    }

    private void renderInformation() {
        content.addView(Ui.text(this, "O aplikacji", 28, Ui.WHITE, true));
        Ui.gap(content, this, 15);
        content.addView(Ui.text(this, "Statystyczne prognozy spotkań NFL. Bez kursów, zakładów i kont użytkowników.", 16, Ui.WHITE, false));
        Ui.gap(content, this, 20);
        infoLine("Ostatnia migawka", forecast == null ? "Brak" : snapshotDate(forecast.optString("source_retrieved_utc")));
        infoLine("Źródło danych", "nflverse, licencja CC BY 4.0");
        infoLine("Logotypy drużyn", "Pobierane z ESPN CDN i zapisywane lokalnie po pierwszym otwarciu");
        infoLine("Modele", "Prognoza zwycięzcy łączy Elo z modelem sytuacyjnym; model punktów Ridge");
        infoLine("Tryb offline", "Ostatnio pobrany plik prognoz i logotypy zapisane na urządzeniu");
        Ui.gap(content, this, 16);
        TextView importButton = Ui.text(this, "Wczytaj plik prognoz JSON", 15, Ui.MINT, true);
        importButton.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        importButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, PICK_FILE);
        });
        content.addView(importButton);
        TextView endpointButton = Ui.text(this, "Zmień adres feedu", 15, Ui.MUTED, false);
        endpointButton.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        endpointButton.setOnClickListener(v -> editEndpoint());
        content.addView(endpointButton);
    }

    private void infoLine(String title, String value) {
        content.addView(Ui.text(this, title.toUpperCase(Locale.ROOT), 11, Ui.MINT, true));
        Ui.gap(content, this, 4);
        content.addView(Ui.text(this, value, 15, Ui.WHITE, false));
        Ui.gap(content, this, 16);
        Ui.divider(content, this);
        Ui.gap(content, this, 16);
    }

    private void editEndpoint() {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED));
        new android.app.AlertDialog.Builder(this).setTitle("Adres prognoz HTTPS")
                .setView(field).setNegativeButton("Anuluj", null)
                .setPositiveButton("Zapisz", (dialog, which) -> {
                    String value = field.getText().toString().trim();
                    if (!value.startsWith("https://")) { status.setText("Adres musi zaczynać się od HTTPS"); return; }
                    getPreferences(MODE_PRIVATE).edit().putString("forecast_url", value).apply();
                    refreshOnline();
                }).show();
    }

    private void refreshOnline() {
        refreshPerformance();
        if (loading) return;
        loading = true;
        status.setText("Synchronizacja prognoz i wyników…");
        final String endpoint = getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED);
        new Thread(() -> {
            boolean forecastOk = false;
            boolean resultsOk = false;
            try {
                if (!endpoint.startsWith("https://")) throw new Exception("Adres prognoz musi używać HTTPS");
                String json = download(endpoint);
                JSONObject next = new JSONObject(json);
                if (next.optInt("schema_version", 0) < 1 || next.optInt("schema_version", 0) > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy plik prognoz");
                forecastOk = true;
                getPreferences(MODE_PRIVATE).edit().putString("forecast_json", json).apply();
                runOnUiThread(() -> { forecast = next; render(); });
            } catch (Exception ignored) { }
            try {
                String csv = download("https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv");
                JSONArray nextResults = parseResults(csv);
                resultsOk = true;
                getPreferences(MODE_PRIVATE).edit().putString("recent_games", nextResults.toString()).apply();
                runOnUiThread(() -> { recentGames = nextResults; render(); });
            } catch (Exception ignored) { }
            final boolean allOk = forecastOk && resultsOk;
            final boolean anyOk = forecastOk || resultsOk;
            runOnUiThread(() -> {
                loading = false;
                render();
                if (!allOk) status.setText(anyOk ? "Część danych zaktualizowana • pozostałe z pamięci" : "Offline • wyświetlam ostatnie zapisane dane");
            });
        }).start();
    }

    private static JSONObject parsePerformance(String json) throws Exception {
        JSONObject report = new JSONObject(json);
        if (report.optInt("schema_version") != 1 || report.optJSONArray("games") == null
                || report.optJSONObject("summary") == null || report.optJSONObject("seasons") == null) {
            throw new Exception("Nieprawidłowy raport skuteczności");
        }
        return report;
    }

    private void refreshPerformance() {
        if (loadingPerformance) return;
        loadingPerformance = true;
        new Thread(() -> {
            JSONObject fresh;
            try {
                String json = download(PERFORMANCE_FEED);
                fresh = parsePerformance(json);
                getPreferences(MODE_PRIVATE).edit().putString("performance_json", json).apply();
            } catch (Exception ignored) {
                fresh = null;
            }
            JSONObject report = fresh;
            runOnUiThread(() -> {
                loadingPerformance = false;
                if (report != null) {
                    performance = report;
                    if (selectedTab == PERFORMANCE_TAB && !isFinishing() && !isDestroyed()) render();
                }
            });
        }).start();
    }

    private String download(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "NFLForecastLab/0.2");
        try {
            if (conn.getResponseCode() != 200) throw new Exception("HTTP " + conn.getResponseCode());
            return read(conn.getInputStream());
        } finally { conn.disconnect(); }
    }

    private String read(InputStream input) throws Exception {
        try (InputStream stream = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private ArrayList<String> csvFields(String line) {
        ArrayList<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') { field.append('"'); i++; }
                else quoted = !quoted;
            } else if (c == ',' && !quoted) { fields.add(field.toString()); field.setLength(0); }
            else field.append(c);
        }
        fields.add(field.toString());
        return fields;
    }

    private JSONArray parseResults(String csv) throws Exception {
        String[] lines = csv.replace("\uFEFF", "").split("\r?\n");
        ArrayList<String> header = csvFields(lines[0]);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < header.size(); i++) index.put(header.get(i), i);
        String[] columns = {"game_id", "season", "game_type", "gameday", "home_team", "away_team", "home_score", "away_score"};
        for (String column : columns) if (!index.containsKey(column)) throw new Exception("Brak kolumny " + column);
        ArrayList<JSONObject> rows = new ArrayList<>();
        int latestSeason = 0;
        for (int i = 1; i < lines.length; i++) {
            ArrayList<String> row = csvFields(lines[i]);
            if (row.size() < header.size()) continue;
            String type = row.get(index.get("game_type"));
            if (!"REG".equals(type) && !"WC".equals(type) && !"DIV".equals(type) && !"CON".equals(type) && !"SB".equals(type)) continue;
            if (row.get(index.get("home_score")).isEmpty() || row.get(index.get("away_score")).isEmpty()) continue;
            int season = Integer.parseInt(row.get(index.get("season")));
            if (season > latestSeason) { latestSeason = season; rows.clear(); }
            if (season != latestSeason) continue;
            JSONObject item = new JSONObject();
            for (String column : columns) item.put(column, row.get(index.get(column)));
            rows.add(item);
        }
        Collections.sort(rows, (a, b) -> b.optString("gameday").compareTo(a.optString("gameday")));
        JSONArray recent = new JSONArray();
        for (int i = 0; i < Math.min(12, rows.size()); i++) recent.put(rows.get(i));
        return recent;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FILE || resultCode != RESULT_OK || data == null) return;
        try {
            Uri uri = data.getData();
            JSONObject next = new JSONObject(read(getContentResolver().openInputStream(uri)));
            if (next.optInt("schema_version") < 1 || next.optInt("schema_version") > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy format");
            forecast = next;
            getPreferences(MODE_PRIVATE).edit().putString("forecast_json", next.toString()).apply();
            selectedTab = 0;
            render();
        } catch (Exception e) { status.setText("Błąd importu: " + e.getMessage()); }
    }

    static String gameDate(String iso) {
        try {
            LocalDate date = LocalDate.parse(iso);
            return date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", new Locale("pl", "PL")));
        } catch (Exception ignored) { return iso; }
    }

    static String snapshotDate(String iso) {
        try {
            Instant instant = Instant.parse(iso);
            return DateTimeFormatter.ofPattern("d MMM, HH:mm", new Locale("pl", "PL")).withZone(ZoneId.of("Europe/Warsaw")).format(instant);
        } catch (Exception ignored) { return "nieznanej daty"; }
    }
}

