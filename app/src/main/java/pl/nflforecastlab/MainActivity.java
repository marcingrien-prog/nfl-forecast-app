package pl.nflforecastlab;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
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
    private static final int GAME_DETAIL = 2;
    static final String SELECT_TAB = "select_tab";
    private static final String DEFAULT_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/forecast.json";
    private static final String PERFORMANCE_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/performance.json";
    private static final int PERFORMANCE_TAB = 2;
    private LinearLayout content;
    private TextView status;
    private LinearLayout navigation;
    private ScrollView scroll;
    private final MatchSchedule matchSchedule = new MatchSchedule();
    private JSONObject forecast;
    private final java.util.Map<String, JSONObject> ballots = new java.util.HashMap<>();

    private void rememberBallots(JSONObject source) {
        JSONArray rows = source.optJSONArray("games");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject g = rows.optJSONObject(i);
            if (g == null) continue;
            JSONObject set = g.optJSONObject("splot_seven_v1");
            if (set != null && g.optString("game_id").equals(set.optString("game_id")))
                ballots.put(g.optString("game_id"), set);
        }
    }

    private static final String AVAILABILITY = DEFAULT_FEED.replace("forecast.json","availability.json");

    private void mergeReports(JSONObject target, JSONObject reports) {
        JSONArray rows=target.optJSONArray("games");
        if(rows==null || reports==null)return;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            JSONObject extra=reports.optJSONObject(row.optString("game_id"));
            if(extra==null || !row.optString("game_id").equals(extra.optString("game_id")))continue;
            java.time.Instant kickoff=RosterStatus.parse(row.optString("kickoff_utc"));
            if(kickoff==null || !kickoff.equals(RosterStatus.parse(extra.optString("kickoff_utc"))))continue;
            try {row.put("availability_v1",extra);} catch(org.json.JSONException ignored){}
        }
    }

    private void prepareRound() {
        if (forecast == null) return;
        JSONArray rows = forecast.optJSONArray("games");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject g = rows.optJSONObject(i);
            if (g == null) continue;
            try {
                if (g.isNull("season")) g.put("season", forecast.optInt("season"));
                if (g.isNull("week")) g.put("week", forecast.optInt("week"));
                JSONObject set = ballots.get(g.optString("game_id"));
                if (set != null && !g.has("splot_seven_v1")) g.put("splot_seven_v1", set);
            } catch (org.json.JSONException ignored) { }
        }
    }
    private JSONObject performance;
    private final PerformancePanel performancePanel = new PerformancePanel();
    private boolean loadingPerformance;
    private JSONArray recentGames = new JSONArray();
    private int selectedTab = 0;
    private boolean loading = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            String saved = getPreferences(MODE_PRIVATE).getString("forecast_json", null);
            String initial = read(getAssets().open("initial_forecasts.json"));
            rememberBallots(new JSONObject(initial));
            try {
                JSONObject cached = new JSONObject(getPreferences(MODE_PRIVATE).getString("ballots_v1", "{}"));
                java.util.Iterator<String> keys = cached.keys();
                while (keys.hasNext()) {
                    String id = keys.next();
                    JSONObject set = cached.optJSONObject(id);
                    if (set != null && id.equals(set.optString("game_id"))) ballots.put(id, set);
                }
            } catch (org.json.JSONException invalidCache) { /* Optional data. */ }
            if (saved == null) saved = initial;
            forecast = new JSONObject(saved);
            rememberBallots(forecast);
            prepareRound();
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
        MatchDesign.screenPadding(this, root, 14, 10, 8);
        LinearLayout header = Ui.row(this);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.nfl_gpt_header);
        LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32));
        markSize.rightMargin = Ui.dp(this, 8);
        header.addView(mark, markSize);
        TextView brand = MatchDesign.heading(this, "NFL Prognozy", 22);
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

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        navigation = Ui.row(this);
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
        MatchDesign.fillTabs(this, navigation, selectedTab, this::selectTab);
    }

    private void selectTab(int tab) {
        if (tab < 0 || tab > 3 || tab == selectedTab) return;
        selectedTab = tab;
        render();
        scroll.scrollTo(0, 0);
    }

    private void renderForecasts() {
        if (forecast == null) {
            content.addView(Ui.text(this, "Nie ma jeszcze prognoz do wyświetlenia.", 17, Ui.WHITE, true));
            return;
        }
        JSONArray games = forecast.optJSONArray("games");
        ArrayList<JSONObject> upcoming = new ArrayList<>();
        if (games != null) {
            for (int i = 0; i < games.length(); i++) {
                JSONObject game = games.optJSONObject(i);
                if (game == null || !isStillUpcoming(game)) continue;
                upcoming.add(game);
            }
        }
        upcoming.sort(Comparator.comparing((JSONObject game) -> MatchDesign.day(game),
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(
                        game -> MatchDesign.kickoff(game) == null ? "99:99" : MatchDesign.time(game)));
        matchSchedule.render(this, content, forecast, upcoming, this::openGame, this::render);
    }

    private boolean isStillUpcoming(JSONObject game) {
        for (int i = 0; i < recentGames.length(); i++) {
            JSONObject result = recentGames.optJSONObject(i);
            if (result != null && game.optString("game_id").equals(result.optString("game_id"))) return false;
        }
        java.time.ZonedDateTime kickoff = MatchDesign.kickoff(game);
        if (kickoff != null) return kickoff.toInstant().isAfter(Instant.now());
        LocalDate day = MatchDesign.day(game);
        return day == null || !day.isBefore(LocalDate.now(ZoneId.of("Europe/Warsaw")).minusDays(1));
    }

    public static String playoffLabel(String type) {
        if ("WC".equals(type)) return "Dzika karta";
        if ("DIV".equals(type)) return "Runda dywizyjna";
        if ("CON".equals(type)) return "Finał konferencji";
        if ("SB".equals(type)) return "Super Bowl";
        return "";
    }

    private void openGame(JSONObject game, int rank, int total) {
        Intent intent = new Intent(this, GameDetailActivity.class);
        JSONObject detail;
        try {
            detail = new JSONObject(game.toString());
            if (!detail.has("season")) detail.put("season", forecast.optInt("season"));
            if (!detail.has("week")) detail.put("week", forecast.optInt("week"));
        } catch (Exception ignored) { detail = game; }
        intent.putExtra("game", detail.toString());
        if (rank > 0) {
            intent.putExtra("rank", rank);
            intent.putExtra("rankTotal", total);
        }
        intent.putExtra("snapshot", forecast.optString("source_retrieved_utc"));
        startActivityForResult(intent, GAME_DETAIL);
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
        infoLine("NFL Prognozy", "Prywatna aplikacja przygotowana z pomocą ChatGPT.");
        infoLine("Wpływ składu", "Od 5. kolejki REG aktualny raport obu stron może przesunąć szanse do 5 pkt proc. Liczy się brak rozgrywającego z największą liczbą akcji w poprzednim meczu, dwóch regularnych graczy linii ofensywnej lub dwóch obrońców. Po każdej stronie uwzględniamy największy wpływ. Sama zmiana na liście QB nie wystarcza. Raport wygasa po 24 godzinach.");
        infoLine("Szanse i typy", "Procenty uwzględniają Elo, model sytuacyjny i dostępną korektę składu. Poniżej 65% o typie w sezonie zasadniczym decyduje większość z siedmiu głosów SPLOT, jeśli dostępny jest pełny zestaw. Głosowanie nie zmienia procentów. Punkty prognozuje model Ridge.");
        infoLine("Skuteczność", "Zakładka Skuteczność rozlicza prognozy zapisane przez oficjalne źródło przed meczem. Dane historyczne w analizie meczu pochodzą z symulacji i są liczone osobno.");
        infoLine("Alerty składu", "Sprawdzamy zmianę QB, zapowiedzi klubów oraz brak co najmniej dwóch regularnych zawodników obrony lub linii ofensywnej. Regularny gracz ma medianę udziału co najmniej 60% w ostatnich czterech meczach. Źródła to nflverse, NFL i wybrane komunikaty klubów. Brak alertu nie potwierdza pełnego składu.");
        infoLine("Historia prywatna", "Pierwszą prognozę pobraną z oficjalnego źródła przed rozpoczęciem meczu zapisujemy tylko na tym urządzeniu. W ostatniej kolejce 2026 równolegle sprawdzamy korektę ryzyka bez zmiany widocznych szans.");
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
                JSONObject reports=null;
                if(DEFAULT_FEED.equals(endpoint)){
                    try {
                        reports=new JSONObject(download(AVAILABILITY));
                        getPreferences(MODE_PRIVATE).edit().putString("last_reports",reports.toString()).apply();
                    } catch(Exception unavailable){
                        try { reports=new JSONObject(getPreferences(MODE_PRIVATE).getString("last_reports","{}")); }
                        catch(Exception ignored){}
                    }
                    mergeReports(next,reports);
                    json=next.toString();
                }
                forecastOk = true;
                getPreferences(MODE_PRIVATE).edit().putString("forecast_json", json).apply();
                runOnUiThread(() -> {
                    forecast = next;
                    prepareRound();
                    if (DEFAULT_FEED.equals(endpoint)) ForecastLog.capture(this, forecast);
                    render();
                });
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
        conn.setRequestProperty("User-Agent", "NFLForecastLab/0.5");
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
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == GAME_DETAIL) {
            selectTab(data.getIntExtra(SELECT_TAB, -1));
            return;
        }
        if (requestCode != PICK_FILE) return;
        try {
            Uri uri = data.getData();
            JSONObject next = new JSONObject(read(getContentResolver().openInputStream(uri)));
            if (next.optInt("schema_version") < 1 || next.optInt("schema_version") > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy format");
            forecast = next;
            rememberBallots(next);
            getPreferences(MODE_PRIVATE).edit().putString("ballots_v1", new JSONObject(ballots).toString()).apply();
            prepareRound();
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
