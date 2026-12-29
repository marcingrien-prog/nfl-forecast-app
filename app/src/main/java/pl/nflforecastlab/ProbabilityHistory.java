package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;

/** Dated BASE probabilities only. Separate from SPLOT, roster corrections and manual picks. */
final class ProbabilityHistory {
    static final String PREFIX = "trend/";
    static final int LIMIT = 48;
    final TreeMap<Instant,Double> values = new TreeMap<>();
    final Instant start, now;
    private Instant observedStart, observedEnd;
    private double firstAdjusted, lastAdjusted;
    private boolean includesCorrection;

    ProbabilityHistory(JSONObject game, Instant now) {
        this.now = now;
        this.start = RosterStatus.parse(game.optString("kickoff_utc"));
    }

    private boolean valid(Instant t, double p) {
        return t != null && start != null && t.isBefore(start) && !t.isAfter(now)
                && RoundInsights.valid(p);
    }

    void saved(String raw) { saved(raw,now); }

    void saved(String raw,Instant cutoff) {
        try {
            JSONObject r = new JSONObject(raw);
            Instant t = RosterStatus.parse(r.optString("snapshot"));
            Instant seen = RosterStatus.parse(r.optString("observed"));
            double p = r.optDouble("prob_home",Double.NaN);
            if (valid(t,p) && cutoff!=null && !t.isAfter(cutoff) && start.equals(RosterStatus.parse(r.optString("kickoff")))
                    && seen != null && !seen.isBefore(t) && !seen.isAfter(now) && seen.isBefore(start)) {
                values.put(t,p);
                double adjusted=r.optDouble("adjusted_home",Double.NaN);
                if (RoundInsights.valid(adjusted)) {
                    if (observedStart==null || seen.isBefore(observedStart)) {
                        observedStart=seen;
                        firstAdjusted=adjusted;
                    }
                    if (observedEnd==null || seen.isAfter(observedEnd)) {
                        observedEnd=seen;
                        lastAdjusted=adjusted;
                    }
                    if (tenths(adjusted)!=tenths(p)) includesCorrection=true;
                }
            }
        } catch (Exception ignored) { /* Older or damaged record. */ }
    }

    void restore(String raw) {
        try {
            JSONObject trail = new JSONObject(raw);
            if (start == null || !start.equals(RosterStatus.parse(trail.optString("kickoff")))) return;
            JSONArray items = trail.getJSONArray("samples");
            for (int i=0; i<items.length(); i++) {
                JSONObject row = items.optJSONObject(i);
                if (row == null) continue;
                Instant t = RosterStatus.parse(row.optString("time"));
                double p = row.optDouble("p",Double.NaN);
                if (valid(t,p)) values.put(t,p);
            }
        } catch (Exception ignored) { /* No previous local series. */ }
    }

    void feed(JSONObject game, String snapshot) {
        Instant current = RosterStatus.parse(snapshot);
        double p = game.optDouble("prob_home",Double.NaN);
        if (!valid(current,p)) { values.clear(); return; }
        // Never leak samples after the version currently on screen.
        values.tailMap(current, false).clear();
        JSONArray archive = game.optJSONArray("intel_history");
        for (int i=0; archive != null && i<archive.length(); i++) {
            JSONObject row = archive.optJSONObject(i);
            if (row == null || !start.equals(RosterStatus.parse(row.optString("kickoff_utc")))) continue;
            Instant t = RosterStatus.parse(row.optString("recorded_utc"));
            double v = row.optDouble("prob_home",Double.NaN);
            // The archive is written just after the source download.
            if (valid(t,v) && t.isBefore(current)) values.put(t,v);
        }
        values.put(current,p);
        trim();
    }

    void trim() {
        while (values.size()>LIMIT) values.remove(values.higherKey(values.firstKey()));
    }

    String serialize() throws Exception {
        trim();
        JSONArray rows = new JSONArray();
        for (Map.Entry<Instant,Double> e : values.entrySet())
            rows.put(new JSONObject().put("time", e.getKey().toString()).put("p",e.getValue()));
        return new JSONObject().put("kickoff",start.toString()).put("samples",rows).toString();
    }

    private static long tenths(double value) { return Math.round(value*1000); }

    String deviceChange(String team) {
        if (!includesCorrection || observedStart==null || !observedStart.isBefore(observedEnd)) return "";
        return String.format(java.util.Locale.forLanguageTag("pl-PL"),
                "%s po korektach na tym telefonie od pierwszej do ostatniej synchronizacji   %.1f%% → %.1f%%",
                team,firstAdjusted*100,lastAdjusted*100);
    }

    // Only show changes at the precision displayed by the app. A tiny floating-point
    // difference between archive and feed must not be presented as a change of odds.
    ArrayList<Map.Entry<Instant,Double>> changes() {
        ArrayList<Map.Entry<Instant,Double>> out = new ArrayList<>();
        for (Map.Entry<Instant,Double> e : values.entrySet())
            if (out.isEmpty() || tenths(e.getValue())!=tenths(out.get(out.size()-1).getValue())) out.add(e);
        return out;
    }
}
