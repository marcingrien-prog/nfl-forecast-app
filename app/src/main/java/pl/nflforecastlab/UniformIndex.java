package pl.nflforecastlab;

import java.util.Arrays;
import java.util.List;

/** Four pairs per plate in reading order. Even cells face right in a road kit. */
final class UniformIndex {
    private static final List<String> ORDER = Arrays.asList((
            "BAL CIN PIT CLE  BUF MIA NE NYJ  JAX HOU TEN IND  KC LAC LV DEN  " +
            "WAS DAL NYG PHI  CHI DET GB MIN  ATL CAR NO TB  ARI LA SF SEA").split(" +"));
    private static final List<String> UPDATED = Arrays.asList("TEN","ATL","WAS","NYG");

    static int cell(String code, boolean visitor) {
        if (code == null) return -1;
        switch (code) {
            case "OAK": code="LV"; break;
            case "SD": code="LAC"; break;
            case "STL": code="LA"; break;
            default: code=Playoff.canonical(code);
        }
        int update=UPDATED.indexOf(code);
        int pair=update<0 ? ORDER.indexOf(code) : ORDER.size()+update;
        return pair<0 ? -1 : pair*2+(visitor?0:1);
    }
}
