package pl.nflforecastlab;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads club marks on demand and keeps a private offline copy after the first download. */
final class TeamLogos {
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Map<String, String> SLUGS = new HashMap<>();
    static {
        String[] standard = {"ARI", "ATL", "BAL", "BUF", "CAR", "CHI", "CIN", "CLE", "DAL", "DEN", "DET", "GB", "HOU", "IND", "JAX", "KC", "LAC", "LV", "MIA", "MIN", "NE", "NO", "NYG", "NYJ", "PHI", "PIT", "SEA", "SF", "TB", "TEN"};
        for (String code : standard) SLUGS.put(code, code.toLowerCase(Locale.US));
        SLUGS.put("LA", "lar");
        SLUGS.put("LAR", "lar");
        SLUGS.put("WAS", "wsh");
        SLUGS.put("WSH", "wsh");
    }

    private TeamLogos() { }

    static void bind(Activity activity, ImageView image, TextView fallback, String club) {
        final String code = club.toUpperCase(Locale.US);
        final String slug = SLUGS.get(code);
        image.setTag(code);
        fallback.setText(code);
        fallback.setVisibility(View.VISIBLE);
        image.setVisibility(View.GONE);
        if (slug == null) return;
        IO.execute(() -> {
            Bitmap bitmap = load(activity, slug);
            if (bitmap == null) return;
            activity.runOnUiThread(() -> {
                if (!code.equals(image.getTag())) return;
                image.setImageBitmap(bitmap);
                image.setContentDescription("Logo " + code);
                image.setVisibility(View.VISIBLE);
                fallback.setVisibility(View.GONE);
            });
        });
    }

    private static Bitmap load(Activity activity, String slug) {
        File directory = new File(activity.getFilesDir(), "team_logos");
        File target = new File(directory, slug + ".png");
        if (target.isFile()) {
            Bitmap cached = BitmapFactory.decodeFile(target.getAbsolutePath());
            if (cached != null) return cached;
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL("https://a.espncdn.com/i/teamlogos/nfl/500/" + slug + ".png").openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "NFLForecastLab/0.2");
            if (conn.getResponseCode() != 200) return null;
            byte[] bytes;
            try (InputStream input = conn.getInputStream(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (out.size() + count > 1_000_000) return null;
                    out.write(buffer, 0, count);
                }
                bytes = out.toByteArray();
            }
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) return null;
            if (directory.exists() || directory.mkdirs()) {
                try (FileOutputStream output = new FileOutputStream(target)) { output.write(bytes); }
            }
            return bitmap;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}

