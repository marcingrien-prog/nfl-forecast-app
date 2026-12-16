package pl.nflforecastlab;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Typeface;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private LinearLayout list;
    private TextView heading;
    private TextView results;
    private EditText forecastUrl;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 16);
        root.setBackgroundColor(Color.rgb(248, 249, 251));
        heading = new TextView(this);
        heading.setTextSize(23);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setTextColor(Color.rgb(20, 33, 54));
        root.addView(heading);
        TextView note = new TextView(this);
        note.setText("Lokalne prognozy statystyczne • bez kursów i zakładów");
        note.setTextSize(13);
        note.setPadding(0, 4, 0, 12);
        root.addView(note);
        Button importButton = new Button(this);
        importButton.setText("Wczytaj nowsze prognozy");
        importButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, PICK_FILE);
        });
        root.addView(importButton);
        forecastUrl = new EditText(this);
        forecastUrl.setSingleLine(true);
        forecastUrl.setHint("Adres HTTPS prognoz JSON (opcjonalny)");
        forecastUrl.setText(getPreferences(MODE_PRIVATE).getString("forecast_url", "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/forecast.json"));
        root.addView(forecastUrl);
        Button refreshButton = new Button(this);
        refreshButton.setText("Odśwież wyniki i prognozy");
        refreshButton.setOnClickListener(v -> refreshOnline());
        root.addView(refreshButton);
        results = new TextView(this);
        results.setTextSize(12);
        results.setPadding(0, 4, 0, 8);
        root.addView(results);
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        results.setText(getPreferences(MODE_PRIVATE).getString("recent_results", "Wyniki: użyj odświeżania, gdy masz internet."));
        try {
            String saved = getPreferences(MODE_PRIVATE).getString("forecast_json", null);
            if (saved == null) {
                saved = read(getAssets().open("initial_forecasts.json"));
            }
            show(new JSONObject(saved));
        } catch (Exception e) {
            heading.setText("Brak prognoz");
            addText(list, "Wczytaj plik JSON wyeksportowany z projektu.", 16, false);
        }
        refreshOnline();
    }

    private void refreshOnline() {
        final String endpoint = forecastUrl.getText().toString().trim();
        getPreferences(MODE_PRIVATE).edit().putString("forecast_url", endpoint).apply();
        results.setText("Pobieranie publicznych wyników…");
        new Thread(() -> {
            try {
                String csv = download("https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv");
                String recent = recentResults(csv);
                runOnUiThread(() -> {
                    results.setText(recent);
                    getPreferences(MODE_PRIVATE).edit().putString("recent_results", recent).apply();
                });
                if (!endpoint.isEmpty()) {
                    if (!endpoint.startsWith("https://")) throw new Exception("Adres prognoz musi używać HTTPS");
                    String json = download(endpoint);
                    JSONObject payload = new JSONObject(json);
                    if (payload.getInt("schema_version") != 1 || payload.getJSONArray("games").length() == 0) throw new Exception("Nieprawidłowy plik prognoz");
                    runOnUiThread(() -> {
                        try {
                            show(payload);
                            getPreferences(MODE_PRIVATE).edit().putString("forecast_json", json).apply();
                        } catch (Exception e) { results.setText("Błąd prezentacji prognoz: " + e.getMessage()); }
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> results.setText("Odświeżanie nie powiodło się: " + e.getMessage()));
            }
        }).start();
    }

    private String download(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "NFLForecastLab/0.1");
        try {
            if (conn.getResponseCode() != 200) throw new Exception("HTTP " + conn.getResponseCode());
            return read(conn.getInputStream());
        } finally { conn.disconnect(); }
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

    private String recentResults(String csv) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(new java.io.ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
        ArrayList<String> header = csvFields(reader.readLine().replace("\uFEFF", ""));
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < header.size(); i++) index.put(header.get(i), i);
        String[] required = {"season", "game_type", "week", "gameday", "home_team", "away_team", "home_score", "away_score"};
        for (String key : required) if (!index.containsKey(key)) throw new Exception("Brak kolumny " + key);
        int newestSeason = 0;
        ArrayList<ArrayList<String>> completed = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            ArrayList<String> row = csvFields(line);
            if (row.size() <= index.get("away_score") || !"REG".equals(row.get(index.get("game_type")))) continue;
            int season = Integer.parseInt(row.get(index.get("season")));
            if (row.get(index.get("home_score")).isEmpty() || row.get(index.get("away_score")).isEmpty()) continue;
            if (season > newestSeason) { newestSeason = season; completed.clear(); }
            if (season == newestSeason) completed.add(row);
        }
        completed.sort((a, b) -> b.get(index.get("gameday")).compareTo(a.get(index.get("gameday"))));
        StringBuilder out = new StringBuilder("Ostatnie wyniki sezonu " + newestSeason + ": ");
        for (int i = 0; i < Math.min(3, completed.size()); i++) {
            ArrayList<String> row = completed.get(i);
            if (i > 0) out.append("  |  ");
            out.append(row.get(index.get("away_team"))).append(" ").append(row.get(index.get("away_score"))).append(":").append(row.get(index.get("home_score"))).append(" ").append(row.get(index.get("home_team")));
        }
        return out.toString();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FILE || resultCode != RESULT_OK || data == null) return;
        try {
            Uri uri = data.getData();
            String json = read(getContentResolver().openInputStream(uri));
            JSONObject payload = new JSONObject(json);
            if (payload.getInt("schema_version") != 1 || payload.getJSONArray("games").length() == 0) throw new Exception("Nieprawidłowy format");
            show(payload);
            getPreferences(MODE_PRIVATE).edit().putString("forecast_json", json).apply();
        } catch (Exception e) {
            heading.setText("Błąd importu: " + e.getMessage());
        }
    }

    private String read(InputStream input) throws Exception {
        try (InputStream stream = input; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    private TextView addText(LinearLayout parent, String text, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Color.rgb(20, 33, 54));
        view.setPadding(0, 3, 0, 3);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        parent.addView(view);
        return view;
    }

    private void show(JSONObject payload) throws Exception {
        int season = payload.getInt("season");
        int week = payload.getInt("week");
        JSONArray games = payload.getJSONArray("games");
        heading.setText("NFL • sezon " + season + " • tydzień " + week);
        list.removeAllViews();
        addText(list, "Migawka: " + payload.optString("source_retrieved_utc"), 12, false);
        addText(list, "Dane: nflverse, https://github.com/nflverse/nflverse-data (CC BY 4.0). Prognozy i wskaźniki wyliczone lokalnie.", 12, false);
        for (int i = 0; i < games.length(); i++) {
            JSONObject game = games.getJSONObject(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(16, 14, 16, 14);
            card.setBackgroundColor(Color.WHITE);
            LinearLayout.LayoutParams margin = new LinearLayout.LayoutParams(-1, -2);
            margin.setMargins(0, 10, 0, 2);
            list.addView(card, margin);
            addText(card, game.getString("away_team") + " @ " + game.getString("home_team") + "  •  " + game.getString("gameday"), 17, true);
            addText(card, String.format(Locale.US, "Wygrana gospodarzy: %.1f%%", 100 * game.getDouble("prob_home")), 16, false);
            addText(card, String.format(Locale.US, "Punkty: %s %.1f  —  %s %.1f", game.getString("away_team"), game.getDouble("away_points"), game.getString("home_team"), game.getDouble("home_points")), 14, false);
            addText(card, String.format(Locale.US, "Zakres 80%%: goście %.0f–%.0f, gospodarze %.0f–%.0f", game.getDouble("away_points_80_low"), game.getDouble("away_points_80_high"), game.getDouble("home_points_80_low"), game.getDouble("home_points_80_high")), 12, false);
        }
    }
}
