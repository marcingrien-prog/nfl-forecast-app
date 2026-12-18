package pl.nflforecastlab;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class MatchSchedule {
    private static final int PREVIEW_COUNT = 3;
    private static final double BALANCED_LIMIT = 0.55;
    private boolean balanced;
    private boolean expanded;

    void render(Activity activity, LinearLayout content, JSONObject forecast, List<JSONObject> upcoming,
                Consumer<JSONObject> openGame, Runnable redraw) {
        String playoff = upcoming.isEmpty() ? "" : MainActivity.playoffLabel(upcoming.get(0).optString("game_type"));
        String title = playoff.isEmpty() ? forecast.optInt("week") + ". kolejka" : playoff;
        content.addView(MatchDesign.heading(activity, title, 36));
        content.addView(Ui.text(activity, "Sezon " + forecast.optInt("season"), 14, Ui.MUTED, true));
        Ui.gap(content, activity, 13);
        if (upcoming.isEmpty()) {
            content.addView(Ui.text(activity, "Kolejne prognozy pojawią się po publikacji terminarza.", 15, Ui.MUTED, false));
            return;
        }
        content.addView(filters(activity, redraw));
        Ui.gap(content, activity, 14);

        ArrayList<JSONObject> shown = new ArrayList<>();
        for (JSONObject game : upcoming) {
            double home = game.optDouble("prob_home");
            if (!balanced || (Double.isFinite(home) && Math.max(home, 1 - home) <= BALANCED_LIMIT + 1e-10)) {
                shown.add(game);
            }
        }
        if (shown.isEmpty()) {
            content.addView(Ui.text(activity, "Brak spotkań, w których faworyt ma najwyżej 55% szans.",
                    14, Ui.MUTED, false));
        } else {
            int count = expanded ? shown.size() : Math.min(PREVIEW_COUNT, shown.size());
            for (int i = 0; i < count; i++) {
                JSONObject game = shown.get(i);
                content.addView(timelineRow(activity, game, i == 0, i == count - 1, openGame));
            }
            if (count < shown.size()) {
                TextView all = Ui.text(activity, "Pokaż kolejne " + (shown.size() - count) + " spotkań", 14, Ui.MINT, true);
                all.setGravity(Gravity.CENTER_VERTICAL);
                all.setMinHeight(Ui.dp(activity, 48));
                all.setFocusable(true);
                all.setOnClickListener(v -> {
                    expanded = true;
                    redraw.run();
                });
                content.addView(all);
            }
        }

        ArrayList<JSONObject> differing = new ArrayList<>();
        for (JSONObject game : shown) {
            double elo = game.optDouble("prob_home_elo");
            double situational = game.optDouble("prob_home_situational");
            if ((elo - 0.5) * (situational - 0.5) < 0) differing.add(game);
        }
        if (differing.isEmpty()) return;
        Ui.gap(content, activity, 10);
        Ui.divider(content, activity);
        Ui.gap(content, activity, 13);
        content.addView(MatchDesign.heading(activity, "Gdzie modele się różnią", 22));
        content.addView(Ui.text(activity, "Elo i model sytuacyjny wskazują różnych faworytów.", 13, Ui.MUTED, false));
        Ui.gap(content, activity, 10);
        for (JSONObject game : differing) {
            content.addView(compact(activity, game, true, openGame));
            Ui.gap(content, activity, 8);
        }
    }

    private LinearLayout filters(Activity activity, Runnable redraw) {
        LinearLayout row = Ui.row(activity);
        row.setBackground(Ui.outline(Ui.BG, Ui.SURFACE_ALT, activity));
        for (boolean value : new boolean[]{false, true}) {
            TextView control = Ui.text(activity, value ? "Wyrównane" : "Wszystkie", 15,
                    balanced == value ? Ui.BG : Ui.WHITE, balanced == value);
            control.setGravity(Gravity.CENTER);
            control.setSelected(balanced == value);
            control.setFocusable(true);
            if (value) control.setContentDescription("Wyrównane, faworyt ma co najwyżej 55 procent szans");
            if (balanced == value) control.setBackground(Ui.background(Ui.MINT, 18, activity));
            control.setOnClickListener(v -> {
                if (balanced == value) return;
                balanced = value;
                expanded = false;
                redraw.run();
            });
            row.addView(control, new LinearLayout.LayoutParams(0, Ui.dp(activity, 48), 1));
        }
        return row;
    }

    private static LinearLayout timelineRow(Activity activity, JSONObject game, boolean featured, boolean last,
                                            Consumer<JSONObject> openGame) {
        LinearLayout row = Ui.row(activity);
        row.setGravity(Gravity.TOP);
        row.addView(new TimelineRail(activity, featured, last), new LinearLayout.LayoutParams(Ui.dp(activity, 16), -1));
        LinearLayout time = Ui.column(activity);
        time.setPadding(Ui.dp(activity, 3), Ui.dp(activity, 12), Ui.dp(activity, 4), 0);
        LocalDate day = MatchDesign.day(game);
        time.addView(Ui.text(activity, MatchDesign.dayLabel(day), 12, Ui.WHITE, false));
        if (day != null) {
            String date = day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", MatchDesign.PL));
            time.addView(Ui.text(activity, date, 12, Ui.WHITE, false));
        }
        String hour = MatchDesign.time(game);
        if (!hour.isEmpty()) time.addView(Ui.text(activity, hour, 13, featured ? Ui.MINT : Ui.MUTED, true));
        else time.addView(Ui.text(activity, "Godz. —", 11, Ui.MUTED, false));
        row.addView(time, new LinearLayout.LayoutParams(Ui.dp(activity, 59), -2));
        LinearLayout.LayoutParams tile = new LinearLayout.LayoutParams(0, -2, 1);
        tile.bottomMargin = Ui.dp(activity, 9);
        row.addView(featured ? feature(activity, game, openGame) : compact(activity, game, false, openGame), tile);
        return row;
    }

    private static LinearLayout feature(Activity activity, JSONObject game, Consumer<JSONObject> openGame) {
        String away = game.optString("away_team"), home = game.optString("home_team");
        LinearLayout card = Ui.column(activity);
        card.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, activity));
        card.setClipToOutline(true);
        card.addView(MatchDesign.teamBanner(activity, away, home, 72, 53), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout info = Ui.column(activity);
        int inset = Ui.dp(activity, 10);
        info.setPadding(inset, Ui.dp(activity, 9), inset, inset);
        TextView title = MatchDesign.heading(activity, MatchDesign.teamName(away) + " – " + MatchDesign.teamName(home), 20);
        title.setGravity(Gravity.CENTER);
        info.addView(title);
        double p = game.optDouble("prob_home");
        if (Double.isFinite(p)) {
            TextView chances = Ui.text(activity, String.format(MatchDesign.PL, "%s %.1f%%  •  %s %.1f%%",
                    away, 100 * (1 - p), home, 100 * p), 14, Ui.WHITE, true);
            chances.setGravity(Gravity.CENTER);
            info.addView(chances);
        }
        SignalPanel.summary(activity, info, game);
        Ui.gap(info, activity, 7);
        TextView action = Ui.text(activity, "Otwórz analizę", 15, Ui.BG, true);
        action.setGravity(Gravity.CENTER);
        action.setMinHeight(Ui.dp(activity, 48));
        action.setBackground(Ui.background(Ui.MINT, 11, activity));
        action.setFocusable(true);
        action.setOnClickListener(v -> openGame.accept(game));
        info.addView(action);
        card.addView(info);
        return card;
    }

    private static LinearLayout compact(Activity activity, JSONObject game, boolean showPicks,
                                        Consumer<JSONObject> openGame) {
        String away = game.optString("away_team"), home = game.optString("home_team");
        LinearLayout row = Ui.row(activity);
        int inset = Ui.dp(activity, 7);
        row.setPadding(inset, inset, inset, inset);
        row.setMinimumHeight(Ui.dp(activity, 62));
        row.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, activity));
        int size = Ui.dp(activity, 33);
        row.addView(MatchDesign.logo(activity, away, 33), new LinearLayout.LayoutParams(size, size));
        LinearLayout caption = Ui.column(activity);
        caption.setGravity(Gravity.CENTER);
        TextView name = MatchDesign.heading(activity, showPicks ? away + " – " + home
                : MatchDesign.teamName(away) + " – " + MatchDesign.teamName(home), 15);
        name.setGravity(Gravity.CENTER);
        caption.addView(name);
        if (showPicks) {
            String elo = game.optDouble("prob_home_elo") > .5 ? home : away;
            String situation = game.optDouble("prob_home_situational") > .5 ? home : away;
            TextView comparison = Ui.text(activity, "Elo " + elo + "  •  Sytuacyjny " + situation, 11, Ui.MUTED, false);
            comparison.setGravity(Gravity.CENTER);
            caption.addView(comparison);
        }
        String signals = showPicks ? "" : SignalPanel.summary(activity, caption, game);
        row.addView(caption, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(MatchDesign.logo(activity, home, 33), new LinearLayout.LayoutParams(size, size));
        row.setContentDescription("Otwórz analizę: " + MatchDesign.teamName(away) + " – " + MatchDesign.teamName(home) + " " + signals);
        row.setFocusable(true);
        row.setOnClickListener(v -> openGame.accept(game));
        return row;
    }

    private static final class TimelineRail extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean first;
        private final boolean last;

        TimelineRail(Activity activity, boolean first, boolean last) {
            super(activity);
            this.first = first;
            this.last = last;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth() / 2f, y = Ui.dp(getContext(), 23);
            float radius = Ui.dp(getContext(), first ? 6 : 4);
            stroke.setColor(Ui.MINT);
            stroke.setStrokeWidth(Ui.dp(getContext(), 2));
            stroke.setStyle(Paint.Style.FILL);
            if (!first) canvas.drawLine(x, 0, x, y - radius, stroke);
            if (!last) canvas.drawLine(x, y + radius, x, getHeight(), stroke);
            stroke.setStyle(first ? Paint.Style.FILL : Paint.Style.STROKE);
            canvas.drawCircle(x, y, radius, stroke);
        }
    }
}

