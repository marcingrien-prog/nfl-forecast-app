package pl.nflforecastlab;
import org.json.*;
import java.time.Instant;
import java.nio.file.*;

public class RosterTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        JSONArray games=new JSONObject(Files.readString(Paths.get(args[0]))).getJSONArray("games");
        Instant at=Instant.parse("2026-12-20T10:00:00Z");
        int seen=0,alerts=0;
        JSONObject test=null;
        for(int i=0;i<games.length();i++){
            JSONObject g=games.getJSONObject(i);
            String orig=g.toString();
            RosterStatus r=new RosterStatus(g,at);
            if(r.checked!=null)seen++;
            if(r.attention()){alerts++;System.out.println(g.getString("game_id")+" "+r.label);}
            ok(orig.equals(g.toString()));
            if("2026_15_JAX_HOU".equals(g.getString("game_id"))){
                ok(r.warnings.size()==1 && r.warnings.toString().contains("Ewers"));
                test=g;
            }
        }
        ok(seen==13 && alerts==5);
        JSONObject g=test;
        JSONObject a=g.getJSONObject("availability_v1");
        a.put("game_id","invalid");
        ok(!new RosterStatus(g,at).attention());
        a.put("game_id",g.getString("game_id")).put("checked","2026-12-20T11:00:00Z");
        ok(!new RosterStatus(g,at).attention());
        a.put("checked","2026-12-19T09:00:00Z");
        ok(new RosterStatus(g,at).stale);
        g.remove("availability_v1");
        g.remove("intel_history");
        ok(!new RosterStatus(g,at).attention());
        Instant kick=Instant.parse(g.getString("kickoff_utc"));
        JSONObject r=new JSONObject().put("stage","official").put("recorded_utc",kick.minusSeconds(3200).toString())
            .put("kickoff_utc",kick.toString()).put("official",new JSONObject().put("url","https://www.nfl.com/news/example")
            .put("published_utc",kick.minusSeconds(3500).toString()));
        JSONArray lines=new JSONArray();
        for(String role:new String[]{"LT","RT"})lines.put(new JSONObject().put("role",role).put("name","Test "+role).put("side","home"));
        r.put("inactive_roles",lines);
        g.put("intel_history",new JSONArray().put(r));
        ok(new RosterStatus(g,kick.minusSeconds(1800)).attention());
        ok(!new RosterStatus(g,kick.minusSeconds(4200)).attention());
        ok(!new RosterStatus(g,kick).attention());
        g.put("game_type","WC");
        ok(!new RosterStatus(g,kick.minusSeconds(1800)).attention());
        System.out.println("Roster checks passed");
    }
}
