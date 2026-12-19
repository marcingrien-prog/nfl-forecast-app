package pl.nflforecastlab;

import java.nio.file.*;
import org.json.*;

public final class PickTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    public static void main(String[] args) throws Exception {
        int count=0, flips=0;
        for (String line:Files.readAllLines(Paths.get(args[0]))) {
            JSONObject g=new JSONObject(line);
            SevenPick p=SevenPick.of(g);
            if(!p.winner.equals(g.getString("expected"))) throw new AssertionError(g.toString());
            check(!p.missing);
            if(p.changed) flips++;
            count++;
        }
        check(count==2836);
        System.out.println(count+" history OK, changes: "+flips);
        JSONArray games=new JSONObject(Files.readString(Paths.get(args[1]))).getJSONArray("games");
        int votes=0, featured=0;
        for(int i=0;i<games.length();i++) {
            JSONObject g=games.getJSONObject(i);
            SevenPick p=SevenPick.of(g);
            check(!p.missing && !p.winner.isEmpty());
            if(p.voted) votes++;
            if(Reliability.of(g).featured) featured++;
            System.out.println(g.getString("game_id")+" "+p.label+" "+p.changed);
        }
        System.out.println("voted "+votes+" featured "+featured);
        JSONObject g=games.getJSONObject(0);
        for(double d:new double[]{.65,.35,.80,.20,.5,.649999,.350001}) {
            g.put("prob_home",d);
            check(SevenPick.of(g).voted==(Math.max(d,1-d)<.65));
            check(Reliability.of(g).featured==(Math.max(d,1-d)>=.80));
        }
        g.put("prob_home",.8).put("week",18);
        check(!Reliability.of(g).featured && Reliability.of(g).lastWeek);
        g.put("week",15).put("prob_home",.51).put("game_type","WC");
        check(!SevenPick.of(g).voted && Reliability.of(g).total==0);
        g.put("game_type","REG");
        JSONObject set=g.getJSONObject("splot_seven_v1");
        set.put("v5","XYZ");
        check(SevenPick.of(g).missing && SevenPick.of(g).winner.equals(g.getString("home_team")));
        set.remove("v5");
        check(SevenPick.of(g).missing);
        g.remove("prob_home");
        check(SevenPick.of(g).winner.isEmpty() && !Reliability.of(g).available);
        System.out.println("boundaries OK");
    }
}
