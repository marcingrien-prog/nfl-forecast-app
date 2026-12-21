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
    private LinearLayout header;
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
                g.put(PointCheck.ENABLED,getPreferences(MODE_PRIVATE).getBoolean(PointCheck.ENABLED,false));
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
    private final java.util.Set<String> expandedTopics = new java.util.HashSet<>();
    private String syncNote = "";
    private boolean loading = false;
    private long lastAttempt;
    private final android.os.Handler syncHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable checkSync = new Runnable() {
        @Override public void run() {
            if (android.os.SystemClock.elapsedRealtime() - lastAttempt >= 30 * 60_000L
                    && !syncNote.equals("Z pliku · ")) refreshOnline();
            syncHandler.postDelayed(this, 60_000L);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        syncHandler.post(checkSync);
    }

    @Override protected void onPause() {
        syncHandler.removeCallbacks(checkSync);
        super.onPause();
    }

    private String updateTimes() {
        if (forecast == null) return "Brak prognoz";
        String source = forecast.optString("source_retrieved_utc");
        Instant calculated = RosterStatus.parse(source);
        Instant latest = null;
        JSONArray games = forecast.optJSONArray("games");
        for (int i = 0; games != null && i < games.length(); i++) {
            JSONObject game = games.optJSONObject(i);
            JSONObject report = game == null ? null : game.optJSONObject("availability_v1");
            if (report == null) continue;
            Instant checked = RosterStatus.parse(report.optString("checked"));
            if (checked != null && (latest == null || checked.isAfter(latest))) latest = checked;
        }
        boolean stale = calculated == null || calculated.isBefore(Instant.now().minusSeconds(36 * 3600));
        return "Prognozy · " + (calculated == null ? "brak daty" : snapshotDate(source))
                + (stale ? " · nieaktualne" : "")
                + "\nOstatnia kontrola składów · " + (latest == null ? "brak danych" : snapshotDate(latest.toString()));
    }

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
        if (state != null) {
            selectedTab = state.getInt(SELECT_TAB, 0);
            ArrayList<String> topics = state.getStringArrayList("topics");
            if (topics != null) expandedTopics.addAll(topics);
        }
        buildShell();
        render();
        refreshOnline();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(SELECT_TAB, selectedTab);
        out.putStringArrayList("topics", new ArrayList<>(expandedTopics));
        super.onSaveInstanceState(out);
    }

    private void buildShell() {
        LinearLayout root = Ui.column(this);
        Arena.backdrop(root);
        MatchDesign.screenPadding(this, root, 7, 0, 3);
        header=Ui.row(this);
        status = Ui.text(this, "", 12, Ui.MUTED, false);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(Ui.dp(this,6),0,0,0);
        header.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        TextView refresh = Ui.text(this, "↻", 30, Ui.MINT, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Odśwież prognozy i wyniki");
        refresh.setFocusable(true);
        refresh.setOnClickListener(v -> refreshOnline());
        header.addView(refresh, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));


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
        if(selectedTab==0)Arena.banner(this,content);
        else content.addView(header);
        if (selectedTab == 0) renderForecasts();
        else if (selectedTab == 1) renderResults();
        else if (selectedTab == PERFORMANCE_TAB) performancePanel.render(this, content, RecentSettlement.merge(performance, recentGames, Instant.now()), this::render);
        else renderInformation();
        if (!loading) {
            status.setText(syncNote + updateTimes());
        }
    }

    private void renderNavigation() {
        MatchDesign.fillTabs(this, navigation, selectedTab, tab -> {
            if (tab == selectedTab) scroll.smoothScrollTo(0, 0);
            else selectTab(tab);
        });
    }

    private void selectTab(int tab) {
        if (tab < 0 || tab > 3 || tab == selectedTab) return;
        selectedTab = tab;
        render();
        scroll.scrollTo(0, 0);
    }

    private void renderForecasts() {
        if (forecast == null) {
            content.addView(header);
            content.addView(Ui.text(this, "Odśwież prognozy lub wczytaj plik w zakładce Info.", 17, Ui.WHITE, true));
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
        matchSchedule.render(this, content, forecast, upcoming, this::openGame, this::render,header);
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
        String previousDay = null;
        LinearLayout item = null;
        for (int i = 0; i < Math.min(12, recentGames.length()); i++) {
            JSONObject row = recentGames.optJSONObject(i);
            if (row == null) continue;
            String day = row.optString("gameday");
            if (!day.equals(previousDay)) {
                previousDay = day;
                content.addView(Ui.text(this, gameDate(day), 14, Ui.MUTED, true));
                Ui.gap(content, this, 7);
                item = Ui.column(this);
                item.setBackground(Ui.background(Ui.PANEL, 16, this));
                int inset = Ui.dp(this, 14);
                item.setPadding(inset, 0, inset, 0);
                content.addView(item);
                Ui.gap(content, this, 16);
            } else Ui.divider(item, this);
            LinearLayout line = Ui.row(this);
            line.setMinimumHeight(Ui.dp(this, 52));
            TextView away = Ui.text(this, row.optString("away_team"), 16, Ui.WHITE, true);
            TextView home = Ui.text(this, row.optString("home_team"), 16, Ui.WHITE, true);
            home.setGravity(Gravity.END);
            line.addView(away, new LinearLayout.LayoutParams(0, -2, 1));
            String score = row.optString("away_score") + " – " + row.optString("home_score");
            line.addView(Ui.text(this, score, 18, Ui.MINT, true));
            line.addView(home, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(line);
        }
    }

    private void renderInformation() {
        content.addView(MatchDesign.heading(this, "Informacje", 26));
        Ui.gap(content, this, 8);
        content.addView(Ui.text(this, "Prywatna aplikacja przygotowana z pomocą ChatGPT. Bez kont, kursów i zakładów.", 14, Ui.MUTED, false));
        Ui.gap(content, this, 18);
        boolean comparison=getPreferences(MODE_PRIVATE).getBoolean(PointCheck.ENABLED,false);
        TextView mode=dataAction("Korekta punktowa  ·  "+(comparison?"Włączona":"Wyłączona"));
        mode.setTextColor(comparison ? Ui.CYAN : Ui.MINT);
        mode.setOnClickListener(v -> {
            String message="Tryb testowy dla meczów poniżej 65% z pełnym głosowaniem SPLOT. "+
                    "Porównuje naszą prognozę punktów z rynkową linią punktową w terminarzu nflverse. "+
                    "Może zmienić procenty i typ. Przy braku danych pozostaje dotychczasowa prognoza.\n\n"+
                    "W rekonstrukcji 2021–2026 uzyskał 21 dodatkowych trafień na 1562 mecze. "+
                    "W dodatkowym teście 2020 stracił 3 na 179. "+
                    "Obie wersje mierzymy na telefonie niezależnie od ustawienia.";
            new android.app.AlertDialog.Builder(this).setTitle("Korekta punktowa").setMessage(message)
                .setNegativeButton("Anuluj",null)
                .setPositiveButton(comparison?"Wyłącz":"Włącz test",(dialog,which)->{
                    getPreferences(MODE_PRIVATE).edit().putBoolean(PointCheck.ENABLED,!comparison).apply();
                    prepareRound();
                    render();
                    if(!loading && DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url",DEFAULT_FEED))
                            && !syncNote.equals("Z pliku · "))refreshOnline();
                }).show();
        });
        content.addView(mode);
        Ui.gap(content,this,8);
        infoLine("Jak czytać typ i procenty?",
                "Typ wskazuje drużynę wybraną przez aplikację. Procenty pokazują szanse według Elo i modelu sytuacyjnego po ewentualnej korekcie składu.\n\n"
                + "Jeśli faworyt ma mniej niż 65% w sezonie zasadniczym, o typie decyduje większość z siedmiu głosów SPLOT, o ile dostępne są wszystkie. Typ może wtedy wskazać drużynę z niższym procentem. Głosy nie zmieniają szans. Punkty prognozuje model Ridge.\n\nW opcjonalnym teście linia rynkowa z terminarza może przesunąć szanse do 10 pkt proc., maksymalnie do 64,9%. Typ zmienia się tylko wtedy, gdy szanse po korekcie, prognoza punktowa i linia wskazują tę samą stronę, a linia wskazuje większą przewagę od naszej prognozy punktów.");
        infoLine("Kiedy skład zmienia szanse?",
                "Od 5. kolejki sezonu zasadniczego raporty obu stron mogą przesunąć szanse do 5 pkt proc. Raport wygasa po 24 godzinach.\n\n"
                + "Liczy się potwierdzony brak rozgrywającego z największą liczbą akcji w poprzednim meczu, co najmniej dwóch regularnych graczy linii ofensywnej lub dwóch regularnych obrońców. Po każdej stronie uwzględniamy największy wpływ. Regularny gracz ma medianę udziału co najmniej 60% w ostatnich czterech meczach.\n\n"
                + "Sama zmiana na liście rozgrywających (QB) nie wystarcza do korekty. Brak alertu nie potwierdza pełnego składu.");
        infoLine("Jak liczymy skuteczność?",
                "Baza pokazuje prognozę sprzed kolejki. Pierwszy i ostatni typ pochodzą z synchronizacji telefonu przed meczem. W sekcji błędów można porównać obie reguły na tych samych meczach z kompletem danych. Remisy pomijamy w trafności.");
        infoLine("Skąd pochodzą dane?",
                "Dane meczowe pochodzą z nflverse (CC BY 4.0). Składy sprawdzamy w nflverse, NFL i wybranych komunikatach klubów. Kaski to ilustracje w barwach klubów dostępne offline.");
        infoLine("Co zostaje na telefonie?",
                "Ostatnio pobrany plik prognoz i zapisane logotypy są dostępne offline. Pierwszą i ostatnią prognozę z domyślnego źródła oraz porównanie trybu testowego zapisujemy tylko na tym urządzeniu. W ostatniej kolejce 2026 sprawdzamy osobno korektę ryzyka bez wpływu na widoczne szanse.");
        Ui.gap(content, this, 14);
        content.addView(MatchDesign.heading(this, "Źródło prognoz", 19));
        Ui.gap(content, this, 6);
        TextView importButton = dataAction("Wczytaj plik JSON");
        importButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, PICK_FILE);
        });
        content.addView(importButton);
        Ui.divider(content, this);
        TextView endpointButton = dataAction("Zmień adres źródła");
        endpointButton.setOnClickListener(v -> editEndpoint());
        content.addView(endpointButton);
    }

    private TextView dataAction(String text) {
        TextView button = Ui.text(this, text, 15, Ui.MINT, true);
        button.setMinHeight(Ui.dp(this, 48));
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setFocusable(true);
        return button;
    }

    private void infoLine(String title, String value) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.background(Ui.PANEL, 14, this));
        int pad = Ui.dp(this, 14);
        card.setPadding(pad, 0, pad, 0);
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(Ui.dp(this, 54));
        row.setFocusable(true);
        TextView label = Ui.text(this, title, 16, Ui.WHITE, true);
        label.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView indicator = Ui.text(this, "", 22, Ui.MINT, false);
        indicator.setGravity(Gravity.END);
        row.addView(indicator, new LinearLayout.LayoutParams(Ui.dp(this, 32), -2));
        card.addView(row);
        TextView answer = Ui.text(this, value, 15, Ui.WHITE, false);
        answer.setLineSpacing(0, 1.12f);
        answer.setPadding(0, 0, 0, pad);
        card.addView(answer);
        Runnable update = () -> {
            boolean open = expandedTopics.contains(title);
            indicator.setText(open ? "−" : "+");
            answer.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
            row.setContentDescription(title + (open ? " Zwiń" : " Rozwiń"));
        };
        row.setOnClickListener(v -> {
            if (!expandedTopics.add(title)) expandedTopics.remove(title);
            update.run();
        });
        update.run();
        content.addView(card);
        Ui.gap(content, this, 8);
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
        lastAttempt = android.os.SystemClock.elapsedRealtime();
        loading = true;
        status.setText("Odświeżanie…");
        final String endpoint = getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED);
        new Thread(() -> {
            boolean forecastOk = false;
            boolean resultsOk = false;
            boolean reportsOk = true;
            Map<String,JSONObject> lines=new HashMap<>();
            try {
                String csv = download("https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv");
                JSONArray nextResults = parseResults(csv,lines);
                resultsOk = true;
                getPreferences(MODE_PRIVATE).edit().putString("recent_games", nextResults.toString()).apply();
                runOnUiThread(() -> { recentGames = nextResults; render(); });
            } catch (Exception ignored) { }
            try {
                if (!endpoint.startsWith("https://")) throw new Exception("Adres prognoz musi używać HTTPS");
                String json = download(endpoint);
                JSONObject next = new JSONObject(json);
                if (next.optInt("schema_version", 0) < 1 || next.optInt("schema_version", 0) > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy plik prognoz");
                PointCheck.clear(next);
                JSONObject reports=null;
                if(DEFAULT_FEED.equals(endpoint)){
                    try {
                        reports=new JSONObject(download(AVAILABILITY));
                        getPreferences(MODE_PRIVATE).edit().putString("last_reports",reports.toString()).apply();
                    } catch(Exception unavailable){
                        reportsOk = false;
                        try { reports=new JSONObject(getPreferences(MODE_PRIVATE).getString("last_reports","{}")); }
                        catch(Exception ignored){}
                    }
                    mergeReports(next,reports);
                    if(resultsOk)PointCheck.attach(next,lines,Instant.now());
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
            final boolean allOk = forecastOk && resultsOk && reportsOk;
            final boolean anyOk = forecastOk || resultsOk;
            runOnUiThread(() -> {
                loading = false;
                syncNote = allOk ? "" : anyOk ? "Część danych z pamięci\n" : "Offline\n";
                render();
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
        conn.setUseCaches(false);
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

    private JSONArray parseResults(String csv,Map<String,JSONObject> upcoming) throws Exception {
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
            if (row.get(index.get("home_score")).isEmpty() || row.get(index.get("away_score")).isEmpty()) {
                if ("REG".equals(type) && index.containsKey("spread_line") && index.containsKey("gametime")) {
                    JSONObject entry=new JSONObject();
                    for(String column:columns) entry.put(column,row.get(index.get(column)));
                    entry.put("spread_line",row.get(index.get("spread_line")));
                    entry.put("gametime",row.get(index.get("gametime")));
                    String gameId=entry.optString("game_id");
                    upcoming.put(gameId,upcoming.containsKey(gameId)?null:entry);
                }
                continue;
            }
            int season = Integer.parseInt(row.get(index.get("season")));
            if (season > latestSeason) { latestSeason = season; rows.clear(); }
            if (season != latestSeason) continue;
            JSONObject item = new JSONObject();
            for (String column : columns) item.put(column, row.get(index.get(column)));
            if (index.containsKey("gametime")) {
                try {
                    java.time.LocalDateTime eastern=java.time.LocalDateTime.parse(item.getString("gameday")+"T"+row.get(index.get("gametime")));
                    item.put("kickoff_utc",eastern.atZone(ZoneId.of("America/New_York")).toInstant().toString());
                } catch (Exception unknownTime) { /* Keep the score, skip automatic pairing. */ }
            }
            rows.add(item);
        }
        Collections.sort(rows, (a, b) -> b.optString("gameday").compareTo(a.optString("gameday")));
        JSONArray recent = new JSONArray();
        for (int i = 0; i < Math.min(32, rows.size()); i++) recent.put(rows.get(i));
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
            PointCheck.clear(next);
            forecast = next;
            rememberBallots(next);
            getPreferences(MODE_PRIVATE).edit().putString("ballots_v1", new JSONObject(ballots).toString()).apply();
            prepareRound();
            getPreferences(MODE_PRIVATE).edit().putString("forecast_json", next.toString()).apply();
            selectedTab = 0;
            syncNote = "Z pliku · ";
            render();
            scroll.scrollTo(0, 0);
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
