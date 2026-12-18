package pl.nflforecastlab;

final class SignalSplit {
    final String[] picks;
    final int majority;
    final String label;

    private SignalSplit(String[] picks, int count, String winner) {
        this.picks = picks.clone();
        majority = count;
        label = count == 2 ? "2–2 · bez przewagi" : count + "–" + (4 - count) + " dla " + winner;
    }

    static SignalSplit read(String away, String home, String... picks) {
        if (away == null || home == null || !away.matches("[A-Z]{2,3}") ||
                !home.matches("[A-Z]{2,3}") || away.equals(home) || picks == null || picks.length != 4) return null;
        int n = 0;
        for (String pick : picks) {
            if (home.equals(pick)) n++;
            else if (!away.equals(pick)) return null;
        }
        return new SignalSplit(picks, Math.max(n, 4 - n), n > 2 ? home : away);
    }
}
