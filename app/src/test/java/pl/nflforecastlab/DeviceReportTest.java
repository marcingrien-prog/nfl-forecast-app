package pl.nflforecastlab;

import org.junit.Test;
import static org.junit.Assert.*;
import org.json.JSONObject;
import org.json.JSONArray;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class DeviceReportTest {
    private static final String ID = "2026_15_NE_KC";
    private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");
    private JSONObject row() throws Exception {
        return new JSONObject().put("game_id",ID).put("season",2026).put("week",15)
            .put("game_date","2026-12-21").put("away_team","NE").put("home_team","KC")
            .put("away_score",21).put("home_score",17).put("status","miss");
    }
    private JSONObject log() throws Exception {
        return new JSONObject().put("observed","2026-12-22T01:14:59Z")
            .put("kickoff","2026-12-22T01:15:00Z").put("snapshot","2026-12-21T02:01:00+00:00")
            .put("prob_home",.60).put("adjusted_home",.55).put("pick","NE").put("voted",true);
    }
    private JSONObject report(JSONObject game,JSONObject saved) throws Exception {
        Map<String,String> m = new HashMap<>();
        m.put(ID,saved.toString());
        JSONObject f=new JSONObject().put("games",new JSONArray().put(game).put(game));
        return DeviceReport.build(f,m,"",NOW);
    }
    @Test public void actualVoteNotLargestProbability() throws Exception {
        JSONObject source=row();
        JSONObject out=report(source,log().put("trial95",.59));
        JSONObject s=out.getJSONObject("summary");
        assertEquals(1,s.getInt("hit"));
        assertEquals(1,s.getInt("games"));
        assertEquals(1,s.getInt("fixed"));
        assertEquals(.3025,s.getDouble("brier"),1e-10);
        assertEquals(.3481,s.getDouble("loss_trial"),1e-10);
        assertEquals(1,out.getJSONObject("seasons").getJSONObject("2026").getInt("hit"));
        assertEquals("miss",source.getString("status"));
    }
    @Test public void firstAndLastSeparated() throws Exception {
        JSONObject f=new JSONObject().put("games",new JSONArray().put(row()));
        Map<String,String> m=new HashMap<>();
        m.put(ID,log().toString());
        assertNull(DeviceReport.build(f,m,DeviceReport.LAST,NOW));
        m.put(DeviceReport.LAST+ID,log().put("prob_home",.49).put("pick","KC").toString());
        assertEquals(1,DeviceReport.build(f,m,DeviceReport.LAST,NOW).getJSONObject("summary").getInt("lost"));
        assertEquals(1,DeviceReport.build(f,m,"",NOW).getJSONObject("summary").getInt("hit"));
    }
    @Test public void tiesPendingAndStrong() throws Exception {
        JSONObject tie=report(row().put("home_score",21),log()).getJSONObject("summary");
        assertEquals(1,tie.getInt("tie")); assertFalse(tie.has("accuracy"));
        JSONObject pending=row().put("status","pending");
        pending.remove("away_score");pending.remove("home_score");
        JSONObject s=report(pending,log()).getJSONObject("summary");
        assertEquals(1,s.getInt("pending"));assertFalse(s.has("brier"));
        JSONObject strong=log().put("prob_home",.65).put("adjusted_home",.65)
            .put("pick","KC").put("voted",false);
        assertEquals(1,report(row(),strong).getJSONObject("summary").getInt("strong_miss"));
    }
    @Test public void rejectsLateOrUnmatched() throws Exception {
        assertNull(report(row(),log().put("observed","2026-12-22T01:15:00Z")));
        assertNull(report(row(),log().put("snapshot","2026-12-22T01:18:00Z")));
        assertNull(report(row(),log().put("pick","DET")));
        assertNull(report(row().put("game_date","2026-12-22"),log()));
        assertNull(report(row().put("kickoff_utc","2026-12-22T01:00:00Z"),log()));
        assertNull(report(row().put("home_team","DET"),log()));
        assertNull(report(row(),log().put("prob_home",1.01)));
        assertNull(report(row(),log().put("voted",false)));
    }
    @Test public void trialPreservesThresholdAndLiveProbability() throws Exception {
        JSONObject g = row().put("home_points",22).put("away_points",25).put("prob_home",.65);
        assertEquals(.65,ScoreTrial.estimate(g),0);
        g.put("prob_home",.35);assertEquals(.35,ScoreTrial.estimate(g),0);
        g.put("prob_home",.53);
        assertTrue(ScoreTrial.estimate(g)<.53);
        assertEquals(.53,g.getDouble("prob_home"),0);
        assertTrue(Double.isNaN(ScoreTrial.estimate(g.put("season",2027))));
        assertTrue(Double.isNaN(ScoreTrial.estimate(g.put("season",2026).put("game_type","WC"))));
    }

    private JSONObject waiting() throws Exception {
        JSONObject g = row().put("status","pending").put("prob_home",.6).put("home_points",22).put("away_points",18)
            .put("recorded_utc","2026-12-19T10:00:00Z");
        g.remove("away_score");g.remove("home_score");
        g.put("components",new JSONObject().put("elo",new JSONObject().put("prob_home",.4))
            .put("situational",new JSONObject().put("prob_home",.6)));
        JSONObject s = new JSONObject().put("games",1).put("completed",0).put("pending",1)
            .put("component_comparison",new JSONObject());
        return new JSONObject().put("games",new JSONArray().put(g)).put("summary",s)
            .put("seasons",new JSONObject().put("2026",new JSONObject(s.toString())));
    }
    private JSONObject result() throws Exception {
        return row().put("home_score","17").put("away_score","21").put("gameday","2026-12-21")
            .put("kickoff_utc","2026-12-22T01:15:00Z");
    }
    @Test public void supplementsPendingOnce() throws Exception {
        JSONObject f=waiting();
        JSONArray results=new JSONArray().put(result());
        JSONObject combined=RecentSettlement.merge(f,results,NOW);
        assertEquals(1,f.getJSONObject("summary").getInt("pending"));
        assertTrue(combined.getBoolean("supplemented"));
        JSONObject stats=combined.getJSONObject("summary");
        assertEquals(1,stats.getInt("miss"));
        assertEquals(0,stats.getInt("pending"));
        assertEquals(.36,stats.getDouble("brier"),1e-10);
        assertEquals(4,stats.getDouble("point_mae"),0);
        assertEquals(1,stats.getJSONObject("component_comparison").getInt("elo_disagreement_hits"));
        JSONObject second=RecentSettlement.merge(combined,results,NOW);
        assertEquals(1,second.getJSONObject("summary").getInt("completed"));
        assertEquals(1,second.getJSONObject("seasons").getJSONObject("2026").getInt("miss"));
        assertEquals(1,report(combined.getJSONArray("games").getJSONObject(0),log()).getJSONObject("summary").getInt("hit"));
    }
    @Test public void ignoresUnreliableDataAndAccountsForTies() throws Exception {
        JSONObject f=waiting();
        assertSame(f,RecentSettlement.merge(f,new JSONArray().put(result().put("home_team","CLE")),NOW));
        assertSame(f,RecentSettlement.merge(f,new JSONArray().put(result().put("gameday","2026-12-20")),NOW));
        assertSame(f,RecentSettlement.merge(f,new JSONArray().put(result()).put(result()),NOW));
        assertSame(f,RecentSettlement.merge(f,new JSONArray().put(result()),NOW.minusSeconds(36000)));
        assertSame(f,RecentSettlement.merge(f,new JSONArray().put(result().put("home_score","")),NOW));
        JSONObject stats=RecentSettlement.merge(f,new JSONArray().put(result().put("home_score","21")),NOW)
                .getJSONObject("summary");
        assertEquals(1,stats.getInt("tie"));assertFalse(stats.has("accuracy"));
        assertEquals(.01,stats.getDouble("brier"),1e-10);
    }

    private JSONObject comparison() throws Exception {
        JSONObject g=row();
        g.remove("home_score");g.remove("away_score");
        g.put("prob_home",.51).put("home_points",22).put("away_points",23)
            .put("kickoff_utc","2026-12-22T01:15:00Z");
        JSONObject ballot=new JSONObject().put("game_id",ID);
        for(String k:PointCheck.KEYS)ballot.put(k,"KC");
        g.put("splot_seven_v1",ballot);
        JSONObject schedule=new JSONObject(g.toString()).put("home_score","").put("away_score","")
                .put("gameday","2026-12-21").put("gametime","20:15").put("game_type","REG").put("spread_line","-6");
        PointCheck.attach(new JSONObject().put("games",new JSONArray().put(g)),
                java.util.Collections.singletonMap(ID,schedule),NOW.minusSeconds(36000));
        return g;
    }
    @Test public void correctDirectionOnlyWithThreeSignals() throws Exception {
        JSONObject g=comparison();
        Instant before=NOW.minusSeconds(35000);
        PointCheck x=PointCheck.of(g,.51,before);
        assertNotNull(x);assertFalse(x.enabled);
        assertEquals(-1,x.side);assertEquals(.447525,x.after,1e-8);
        g.put(PointCheck.ENABLED,true);
        assertTrue(PointCheck.of(g,.51,before).enabled);
        g.put("home_points",24);
        assertEquals(0,PointCheck.of(g,.51,before).side);
    }
    @Test public void protectsFavoritesAndRejectsLateOrIncompleteData() throws Exception {
        JSONObject g=comparison();
        Instant before=NOW.minusSeconds(35000);
        assertNull(PointCheck.of(g,.65,before));assertNull(PointCheck.of(g,.35,before));
        assertNull(PointCheck.of(g,.51,NOW));
        assertNull(PointCheck.of(g,.51,before.minusSeconds(86400)));
        assertNull(PointCheck.of(g.put("game_type","WC"),.51,before));
        g.put("game_type","REG").getJSONObject("splot_seven_v1").remove("v12");
        assertNull(PointCheck.of(g,.51,before));
        PointCheck.clear(new JSONObject().put("games",new JSONArray().put(g)));
        assertFalse(g.has(PointCheck.DATA));
    }
    @Test public void limitsChangesToTenAndNeverCreatesStrongFavorite() throws Exception {
        JSONObject g=comparison();
        Instant before=NOW.minusSeconds(35000);
        g.getJSONObject(PointCheck.DATA).put("line",30);
        assertEquals(.649,PointCheck.of(g,.64,before).after,1e-10);
        assertEquals(.60,PointCheck.of(g,.50,before).after,1e-10);
        g.put("kickoff_utc","2026-12-22T01:30:00Z");
        assertNull(PointCheck.of(g,.5,before));
    }
    @Test public void comparesIdenticalRecordsInBothModes() throws Exception {
        JSONObject l=log().put("classic96","KC").put("alternative96","NE")
            .put("before96",.55).put("after96",.47).put("pick","KC").put("active96",false);
        JSONObject s=report(row(),l).getJSONObject("summary");
        assertEquals(1,s.getInt("fixed96"));assertEquals(1,s.getInt("miss"));
        l.put("pick","NE").put("adjusted_home",.47).put("active96",true);
        s=report(row(),l).getJSONObject("summary");
        assertEquals(1,s.getInt("fixed96"));assertEquals(1,s.getInt("hit"));
        assertEquals(.2209,s.getDouble("b1"),1e-10);
    }

    @Test public void correctionWithoutBallotUsesOriginalFavouriteInBothModes() throws Exception {
        JSONObject g = comparison();
        g.remove("splot_seven_v1");
        // Use relative times for the production path, which reads the device clock.
        Instant now = Instant.now();
        String kick = now.plusSeconds(600).toString();
        g.put("kickoff_utc",kick);
        g.getJSONObject(PointCheck.DATA).put("kick",kick).put("observed",now.minusSeconds(30).toString());
        SevenPick off = SevenPick.of(g);
        assertFalse(off.voted);
        assertEquals("KC",off.original);
        assertEquals("KC",off.winner);
        assertEquals("NE",off.alternative);
        assertEquals(.51,RosterOdds.probability(g),1e-10);
        SevenPick on = SevenPick.of(g.put(PointCheck.ENABLED,true));
        assertTrue(on.switched);
        assertFalse(on.voted);
        assertEquals("KC",on.original);
        assertEquals("NE",on.winner);
        assertEquals(.447525,RosterOdds.probability(g),1e-8);
        assertFalse(on.explanation.contains("typ SPLOT"));
        g.put("home_points",24);
        assertEquals(.51,RosterOdds.probability(g),1e-10);
        assertEquals("KC",SevenPick.of(g).winner);
        g.put("prob_home",.65);
        assertNull(SevenPick.of(g).comparison);
        assertEquals(.65,RosterOdds.probability(g),1e-10);
    }

    @Test public void noVotesRequiresRealDataAndAClearFavourite() throws Exception {
        JSONObject g=comparison();
        Instant before=NOW.minusSeconds(35000);
        g.remove("splot_seven_v1");
        assertNull(PointCheck.of(g,.50,before));
        assertNull(PointCheck.of(g,.51,NOW));
        g.put("splot_seven_v1","invalid");
        assertNull(PointCheck.of(g,.51,before));
        g.remove("splot_seven_v1");
        g.getJSONObject(PointCheck.DATA).remove("line");
        assertNull(PointCheck.of(g,.51,before));
    }

    @Test public void countsModelOnlyRepairsWithoutMixingVotes() throws Exception {
        JSONObject l=log().put("classic96","KC").put("alternative96","NE")
            .put("before96",.55).put("after96",.47).put("pick","KC").put("voted",false).put("active96",false);
        JSONObject s=report(row(),l).getJSONObject("summary");
        assertEquals(1,s.getInt("without_votes"));
        assertEquals(1,s.getInt("fixed_without_votes"));
        assertEquals(1,s.getInt("miss"));
        l.put("pick","NE").put("adjusted_home",.47).put("active96",true);
        s=report(row(),l).getJSONObject("summary");
        assertEquals(1,s.getInt("hit"));
        assertEquals(1,s.getInt("fixed96"));
        s=report(row().put("home_score",24),l).getJSONObject("summary");
        assertEquals(1,s.getInt("lost_without_votes"));
        assertEquals(1,s.getInt("lost96"));
        l.put("classic96","NE");
        assertEquals(0,report(row(),l).getJSONObject("summary").optInt("pairs96"));
    }
}
