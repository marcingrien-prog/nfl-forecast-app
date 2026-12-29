package pl.nflforecastlab;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Base64InputStream;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

final class MatchDesign {
    static final Locale PL = Locale.forLanguageTag("pl-PL");
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final String[] TABS = {"Mecze", "Wyniki", "Skuteczność", "Informacje"};
    private static final Map<String, String> LABELS = new HashMap<>();
    private static final Map<String, Integer> COLORS = new HashMap<>();
    private static Bitmap texture;
    private static boolean textureLoaded;

    static {
        String[] teams = {
                "ARI|Cardinals|97233F", "ATL|Falcons|A71930", "BAL|Ravens|3B2375", "BUF|Bills|164DAA",
                "CAR|Panthers|0073A7", "CHI|Bears|943E1A", "CIN|Bengals|AF4A19", "CLE|Browns|8D461D",
                "DAL|Cowboys|173B65", "DEN|Broncos|A44417", "DET|Lions|166EAD", "GB|Packers|235646",
                "HOU|Texans|9B182C", "IND|Colts|13599C", "JAX|Jaguars|07646D", "KC|Chiefs|AB1635",
                "LA|Rams|194DA5", "LAR|Rams|194DA5", "LAC|Chargers|0678B0", "LV|Raiders|525962",
                "MIA|Dolphins|007B82", "MIN|Vikings|533080", "NE|Patriots|253A72", "NO|Saints|77674C",
                "NYG|Giants|204788", "NYJ|Jets|09704E", "PHI|Eagles|175C57", "PIT|Steelers|856E30",
                "SEA|Seahawks|235354", "SF|49ers|9D1A2E", "TB|Buccaneers|A51D2D", "TEN|Titans|216B98",
                "WAS|Commanders|762D46", "WSH|Commanders|762D46"};
        for (String line : teams) {
            String[] parts = line.split("\\|");
            LABELS.put(parts[0], parts[1]);
            COLORS.put(parts[0], Color.parseColor("#" + parts[2]));
        }
    }

    private MatchDesign() {}

    static String teamName(String code) {
        return LABELS.getOrDefault(code, code);
    }

    static int teamColor(String team){return COLORS.getOrDefault(team,Ui.SURFACE_ALT);}
    static TextView heading(Context context,String value,int size){
        TextView t=Blitz.title(context,value,Math.max(14,size-3),Ui.WHITE);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        return t;
    }

    static ZonedDateTime kickoff(JSONObject game) {
        try {
            return Instant.parse(game.optString("kickoff_utc")).atZone(WARSAW);
        } catch (Exception ignored) {
            return null;
        }
    }

    static LocalDate day(JSONObject game) {
        ZonedDateTime kickoff = kickoff(game);
        if (kickoff != null) return kickoff.toLocalDate();
        try {
            return LocalDate.parse(game.optString("gameday"));
        } catch (Exception ignored) {
            return null;
        }
    }

    static String time(JSONObject game) {
        ZonedDateTime kickoff = kickoff(game);
        return kickoff == null ? "" : kickoff.format(DateTimeFormatter.ofPattern("HH:mm", PL));
    }

    static String dateLine(JSONObject game) {
        LocalDate day = day(game);
        if (day == null) return "Termin do potwierdzenia";
        String date = day.format(DateTimeFormatter.ofPattern("EEE, d MMMM", PL));
        String time = time(game);
        return time.isEmpty() ? date : date + " • " + time;
    }

    static String dayLabel(LocalDate day) {
        if (day == null) return "Termin";
        String weekday = day.getDayOfWeek().getDisplayName(TextStyle.SHORT, PL);
        return weekday.substring(0, 1).toUpperCase(PL) + weekday.substring(1);
    }

    static FrameLayout logo(Activity activity, String code, int size) {
        FrameLayout frame = new FrameLayout(activity);
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        TextView placeholder = Ui.text(activity, code, size > 45 ? 19 : 12, Ui.WHITE, true);
        placeholder.setGravity(Gravity.CENTER);
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(placeholder, new FrameLayout.LayoutParams(-1, -1));
        TeamLogos.bind(activity, image, placeholder, code);
        return frame;
    }

    static LinearLayout teamBanner(Activity activity, String away, String home, int height, int logoSize) {
        LinearLayout banner = Ui.row(activity);
        banner.setBackground(new RivalryBackground(activity, away, home));
        banner.setMinimumHeight(Ui.dp(activity, height));
        for (String team : new String[]{away, home}) {
            LinearLayout holder = Ui.row(activity);
            holder.setGravity(Gravity.CENTER);
            holder.addView(logo(activity, team, logoSize), new LinearLayout.LayoutParams(
                    Ui.dp(activity, logoSize), Ui.dp(activity, logoSize)));
            banner.addView(holder, new LinearLayout.LayoutParams(0, Ui.dp(activity, height), 1));
        }
        return banner;
    }

    static void screenPadding(Activity activity, LinearLayout root, int side, int top, int bottom) {
        int x = Ui.dp(activity, side), y = Ui.dp(activity, top), z = Ui.dp(activity, bottom);
        root.setPadding(x, y, x, z);
        if (Build.VERSION.SDK_INT >= 35) {
            activity.getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(x + safe.left, y + safe.top, x + safe.right, z + safe.bottom);
                return insets;
            });
        } else {
            activity.getWindow().setStatusBarColor(Ui.BG);
            activity.getWindow().setNavigationBarColor(Ui.BG);
        }
    }

    static void fillTabs(Activity activity, LinearLayout bar, int selected, IntConsumer onSelect) {
        bar.removeAllViews();
        int padding = Ui.dp(activity, 4);
        bar.setPadding(padding, padding, padding, padding);
        bar.setBackgroundColor(0xBC030D17);
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            boolean active = i == selected;
            int color = active ? Blitz.GOLD : Ui.WHITE;
            LinearLayout tab = Ui.column(activity);
            tab.setGravity(Gravity.CENTER);
            tab.setSelected(active);
            tab.setFocusable(true);
            tab.setContentDescription(TABS[i]);
            if (active) tab.setBackground(Arena.underline(activity));
            int icon = Ui.dp(activity, 23);
            tab.addView(new NavigationIcon(activity, i, color), new LinearLayout.LayoutParams(icon, icon));
            Ui.gap(tab, activity, 4);
            String[] shortLabels={"Mecze","Wyniki","Trafność","Info"};
            TextView label = Ui.text(activity, shortLabels[i], 14, color, active);
            label.setText(shortLabels[i].toUpperCase(PL));
            label.getPaint().setTextSkewX(-.15f);
            label.getPaint().setFakeBoldText(true);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            label.setSingleLine(true);
            label.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, TypedValue.COMPLEX_UNIT_SP);
            label.setGravity(Gravity.CENTER);
            tab.addView(label, new LinearLayout.LayoutParams(-1, Ui.dp(activity, 24)));
            tab.setOnClickListener(v -> onSelect.accept(index));
            bar.addView(tab, new LinearLayout.LayoutParams(0, Ui.dp(activity, 64), 1));
        }
    }

    private static Bitmap texture(Context context) {
        if (textureLoaded) return texture;
        textureLoaded = true;
        try (Base64InputStream input = new Base64InputStream(
                context.getAssets().open("rivalry_texture.b64"), Base64.DEFAULT)) {
            texture = BitmapFactory.decodeStream(input);
        } catch (IOException ignored) {
        }
        return texture;
    }

    static final class RivalryBackground extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path diagonal = new Path();
        private final Bitmap fabric;
        private final int left;
        private final int right;

        RivalryBackground(Context context, String away, String home) {
            fabric = texture(context);
            left = COLORS.getOrDefault(away, Ui.SURFACE_ALT);
            right = COLORS.getOrDefault(home, Ui.SURFACE);
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float center = bounds.exactCenterX(), shift = bounds.width() * 0.065f;
            paint.setColor(right);
            canvas.drawRect(bounds, paint);
            diagonal.reset();
            diagonal.moveTo(bounds.left, bounds.top);
            diagonal.lineTo(center + shift, bounds.top);
            diagonal.lineTo(center - shift, bounds.bottom);
            diagonal.lineTo(bounds.left, bounds.bottom);
            diagonal.close();
            paint.setColor(left);
            canvas.drawPath(diagonal, paint);
            if (fabric != null) {
                paint.setAlpha(70);
                canvas.drawBitmap(fabric, null, bounds, paint);
            }
            paint.setColor(Color.argb(150, 244, 249, 253));
            paint.setStrokeWidth(1.5f);
            canvas.drawLine(center + shift, bounds.top, center - shift, bounds.bottom, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
