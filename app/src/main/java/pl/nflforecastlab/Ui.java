package pl.nflforecastlab;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF04071A;
    static final int SURFACE = 0xff111633;
    static final int PANEL = 0xff0d122c;
    static final int SURFACE_ALT = 0xff1a2146;
    static final int WHITE = Color.rgb(246, 249, 253);
    static final int MUTED = 0xffb3bcda;
    static final int MINT = 0xffffd01b;
    static final int CYAN = 0xffd0b4ff;

    private Ui() { }

    static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    static TextView text(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Blitz.face(context,"barlow"));
        view.getPaint().setFakeBoldText(bold);
        return view;
    }

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static GradientDrawable background(int color, int radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable outline(int color, int stroke, Context context) {
        GradientDrawable drawable = background(color, 18, context);
        drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static void gap(LinearLayout parent, Context context, int heightDp) {
        View space = new View(context);
        parent.addView(space, new LinearLayout.LayoutParams(1, dp(context, heightDp)));
    }

    static void divider(LinearLayout parent, Context context) {
        View line = new View(context);
        line.setBackgroundColor(0xff252c50);
        parent.addView(line, new LinearLayout.LayoutParams(-1, dp(context, 1)));
    }
}
