package pl.nflforecastlab;
import org.json.*;
import java.time.*;
import java.nio.file.*;

public class RosterOddsTest {
    static Instant now=Instant.parse("2026-12-20T10:00:00Z");
    static void check(boolean b){if(!b)throw new AssertionError();}
    static double prob(JSONObject g){return new RosterOdds(g,now).home;}
    public static void main(String[] args)throws Exception{
        JSONArray list=new JSONObject(Files.readString(Paths.get(args[0]))).getJSONArray("games");
        JSONObject g=null;
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i);
            RosterOdds o=new RosterOdds(row,now);
            if(o.home!=o.base)System.out.println(o.badge+" "+o.details);
            if(row.getString("game_id").equals("2026_15_JAX_HOU"))g=row;
        }
        JSONObject r=g.getJSONObject("availability_v1"), teams=r.getJSONObject("teams");
        JSONObject a=teams.getJSONObject("JAX"),h=teams.getJSONObject("HOU");
        g.put("prob_home",.5);
        check(prob(g)==.55 && prob(g)==.55 && g.getDouble("prob_home")==.5);
        a.put("line",new JSONArray().put("A").put("B"));
        check(prob(g)==.55);
        h.put("line",a.get("line"));check(prob(g)==.5);
        h.put("line",new JSONArray().put("A").put("A"));check(prob(g)==.55);
        a.put("coverage",false);check(prob(g)==.5);a.put("coverage",true);
        a.put("line",new JSONArray()).put("qb",new JSONArray().put("X (QB z listy) poza grą"));
        check(prob(g)==.5);
        a.put("defense",new JSONArray().put("X").put("Y"));
        check(Math.abs(prob(g)-.534288)<1e-8);
        r.put("checked",now.minusSeconds(86401).toString());check(prob(g)==.5);
        r.put("checked",now.plusSeconds(5).toString());check(prob(g)==.5);
        r.put("checked",now.toString()).put("game_id","other");check(prob(g)==.5);
        System.out.println("Roster odds OK");
    }
}
