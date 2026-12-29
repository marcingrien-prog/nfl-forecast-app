package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ReleaseTest {
    private static final String HEADER="game_id,season,game_type,week,gameday,gametime,away_team,away_score,home_team,home_score\n";
    private static final String ROW="2026_17_WAS_JAX,2026,REG,17,2027-01-02,16:30,WAS,,JAX,\n";
    private static final Instant NOW=Instant.parse("2026-12-29T08:00:00Z");
    private static final Instant START=Instant.parse("2027-01-02T21:30:00Z");

    private JSONObject game(String away,String home) throws Exception {
        return new JSONObject().put("game_id","2026_17_"+away+"_"+home).put("season",2026).put("week",17)
                .put("away_team",away).put("home_team",home).put("prob_home",.59)
                .put("kickoff_utc",START.toString()).put("gameday","2027-01-02");
    }
    private JSONObject feed(JSONObject... games) throws Exception {
        JSONArray rows=new JSONArray();
        for(JSONObject g:games)rows.put(g);
        return new JSONObject().put("season",2026).put("week",17).put("games",rows)
                .put("source_retrieved_utc",NOW.toString());
    }
    private JSONObject packet(JSONObject... games) throws Exception {
        JSONObject entries=new JSONObject();
        for(JSONObject g:games){
            String id=g.getString("game_id");
            JSONObject votes=new JSONObject().put("game_id",id);
            for(String key:PointCheck.KEYS)votes.put(key,g.getString("away_team"));
            entries.put(id,new JSONObject().put("kickoff_utc",g.getString("kickoff_utc")).put("votes",votes));
        }
        return new JSONObject().put("kind",PrivateVotes.KIND).put("season",2026).put("week",17)
                .put("recorded_utc",NOW.toString()).put("entries",entries);
    }
    @Test public void revisedFixtureShowsWaitingThenExpiresWithDelayedResult() throws Exception {
        JSONObject old=game("WAS","JAX").put("kickoff_utc","2027-01-03T18:00:00Z");
        GameCalendar c=GameCalendar.parse(HEADER+ROW,NOW.plusSeconds(5));
        GameCalendar.Round r=GameCalendar.select(feed(old),c.snapshot(),c.results,NOW.plusSeconds(10));
        assertEquals(0,r.ready.size());
        assertEquals(1,r.waiting.size());
        assertEquals(START,r.nextChange);
        assertFalse(r.waiting.get(0).has("prob_home"));
        GameCalendar newCalendar=GameCalendar.parse(HEADER+ROW,START.plusSeconds(30));
        for(JSONArray rows:new JSONArray[]{c.snapshot(),newCalendar.snapshot()}) {
            r=GameCalendar.select(feed(old),rows,c.results,START.plusSeconds(60));
            assertTrue(r.ready.isEmpty());
            assertTrue(r.waiting.isEmpty());
        }
    }
    @Test public void newerForecastWinsOverOldCacheAndDoesNotReviveAfterStart() throws Exception {
        GameCalendar c=GameCalendar.parse(HEADER+ROW.replace("16:30","19:30"),NOW.minusSeconds(1));
        JSONObject fresh=feed(game("WAS","JAX"));
        assertEquals(1,GameCalendar.select(fresh,c.snapshot(),c.results,NOW).ready.size());
        GameCalendar.Round r=GameCalendar.select(fresh,c.snapshot(),c.results,START);
        assertTrue(r.ready.isEmpty());
        assertTrue(r.waiting.isEmpty());
    }
    @Test public void validPrivateOverlayRespectsProbabilityAndExpires() throws Exception {
        JSONObject g=game("WAS","JAX");
        JSONObject f=feed(g),p=packet(g);
        assertEquals(1,PrivateVotes.apply(f,p,NOW));
        assertEquals(.59,g.getDouble("prob_home"),1e-8);
        assertEquals("WAS",SevenPick.of(g).winner);
        assertTrue(g.optBoolean("private_seven"));
        PrivateVotes.clear(f);
        assertFalse(g.has("splot_seven_v1"));
        assertEquals(0,PrivateVotes.apply(f,p,START));
    }
    @Test public void partialOrForeignVotesAreAtomic() throws Exception {
        JSONObject a=game("WAS","JAX"), b=game("KC","LAC"), f=feed(a,b);
        for (int i=0;i<4;i++) {
            JSONObject p=packet(a,b);
            JSONObject entry=p.getJSONObject("entries").getJSONObject(b.getString("game_id"));
            if(i==0)entry.getJSONObject("votes").remove("v5");
            if(i==1)entry.put("kickoff_utc",START.plusSeconds(1).toString());
            if(i==2)p.put("recorded_utc",NOW.plusSeconds(1).toString());
            if(i==3)p.put("week",18);
            boolean failed=false;
            try {PrivateVotes.apply(f,p,NOW);} catch(Exception e){failed=true;}
            assertTrue(failed);
            assertFalse(a.has(PrivateVotes.FIELD));
            assertFalse(b.has(PrivateVotes.FIELD));
        }
    }
    @Test public void fullFileImportKeepsOnlyDatedFutureVotes() throws Exception {
        JSONObject g=game("WAS","JAX");
        JSONObject f=feed(g), p=packet(g);
        PrivateVotes.apply(f,p,NOW);
        JSONObject exported=PrivateVotes.fromImport(f,NOW);
        assertNotNull(exported);
        JSONObject fresh=game("WAS","JAX");
        assertEquals(1,PrivateVotes.apply(feed(fresh),exported,NOW));
        assertEquals("WAS",SevenPick.of(fresh).winner);
        assertNull(PrivateVotes.fromImport(f,START));
    }
    @Test public void publicBallotsHavePriority() throws Exception {
        JSONObject g=game("WAS","JAX"), p=packet(g);
        JSONObject original=new JSONObject().put("game_id",g.getString("game_id"));
        for(String key:PointCheck.KEYS)original.put(key,"JAX");
        g.put(PrivateVotes.FIELD,original);
        assertEquals(0,PrivateVotes.apply(feed(g),p,NOW));
        assertSame(original,g.getJSONObject(PrivateVotes.FIELD));
    }
    @Test public void reportsRequireBothSidesAndRecentCheck() throws Exception {
        JSONObject g=game("WAS","JAX"), teams=new JSONObject();
        for(String name:new String[]{"WAS","JAX"})
            teams.put(name,new JSONObject().put("coverage",true).put("qb",new JSONArray())
                    .put("line",new JSONArray()).put("defense",new JSONArray()));
        JSONObject report=new JSONObject().put("game_id",g.getString("game_id")).put("teams",teams)
                .put("checked",NOW.toString()).put("kickoff_utc",START.toString());
        g.put("availability_v1",report);
        assertTrue(RoundHealth.complete(g,NOW));
        assertFalse(RoundHealth.complete(g,NOW.plusSeconds(86401)));
        teams.getJSONObject("WAS").put("coverage",false);
        assertFalse(RoundHealth.complete(g,NOW));
        RoundHealth health=new RoundHealth(Arrays.asList(g,game("KC","LAC").put("prob_home",.8)),NOW);
        assertEquals(0,health.reports);
        assertEquals(1,health.eligible);
        assertEquals(0,health.voted);
    }
}
