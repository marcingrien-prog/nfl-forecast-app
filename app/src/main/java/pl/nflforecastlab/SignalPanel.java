package pl.nflforecastlab;

import android.app.Activity;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

final class SignalPanel {
    private static final String[] NAMES = {
        "Bilans punktów", "Wszystkie akcje", "Gra podaniowa", "Serie i reakcja rywala"
    };

    private static SignalSplit parse(JSONObject game) {
        JSONObject s = game.optJSONObject("splot_signals_v1");
        if (s == null || !"REG".equals(game.optString("game_type", "REG"))) return null;
        return SignalSplit.read(game.optString("away_team"), game.optString("home_team"),
                s.optString("points"), s.optString("allplays"), s.optString("passes"), s.optString("series"));
    }

    private static int accent(SignalSplit split) {
        return split.majority == 4 ? Ui.MINT : split.majority == 3 ? Ui.CYAN : 0xFFFFC875;
    }

    static String summary(Activity a, LinearLayout parent, JSONObject game) {
        SignalSplit split = parse(game);
        if (split == null) return "";
        String label =  "4 sygnały SPLOT  ·  " + split.label;
        TextView text = Ui.text(a, label, 13, accent(split), true);
        text.setGravity(Gravity.CENTER);
        Ui.gap(parent, a, 3);
        parent.addView(text);
        return label;
    }

    static void details(Activity a, LinearLayout parent, JSONObject game) {
        SignalSplit split = parse(game);
        if (split == null) return;
        Ui.gap(parent, a, 14);
        LinearLayout box = Ui.column(a);
        int pad = Ui.dp(a, 15);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.SURFACE, Ui.SURFACE_ALT, a));
        box.addView(Ui.text(a, "4 SYGNAŁY SPLOT  /  INFORMACYJNIE", 12, Ui.MUTED, true));
        Ui.gap(box, a, 4);
        box.addView(Ui.text(a, split.label, 21, accent(split), true));
        Ui.gap(box, a, 10);
        for (int i = 0; i < NAMES.length; i++) {
            Ui.divider(box, a);
            LinearLayout row = Ui.row(a);
            row.setMinimumHeight(Ui.dp(a, 38));
            row.addView(Ui.text(a, NAMES[i], 14, Ui.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1));
            String pick = split.picks[i];
            TextView club = Ui.text(a, pick, 14, Ui.WHITE, true);
            club.setContentDescription(MatchDesign.teamName(pick));
            row.addView(club);
            box.addView(row);
        }
        Ui.gap(box, a, 6);
        box.addView(Ui.text(a,  "Te cztery sygnały są osobne od głosowania siedmiu wersji SPLOT. "
                + "Sygnały korzystają częściowo z tych samych akcji. Ich zgodność nie zmienia procentowych szans w prognozie aplikacji.",
                13, Ui.MUTED, false));
        parent.addView(box);
    }
}
