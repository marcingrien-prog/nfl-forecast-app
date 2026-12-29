package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class RoundCenterTest {
    private static final String FIELD = "2026 16 240 BUF PIT IND KC CLE NE LAC LA DET PHI ATL GB SF DAL";
    private static final Instant NOW = Instant.parse("2026-12-29T11:00:00Z");
    private static final String START = "2027-01-03T18:00:00Z";

    private JSONObject game(double p) throws Exception {
        return new JSONObject().put("game_id","2026_17_NYG_DAL").put("season",2026).put("week",17)
                .put("away_team","NYG").put("home_team","DAL").put("kickoff_utc",START).put("prob_home",p);
    }

    @Test public void spotlightAndRadarAreIndependentOfTheVoteAndDoNotChangeProbabilities() throws Exception {
        JSONObject tight=game(.491);
        JSONObject votes=new JSONObject().put("game_id","2026_17_NYG_DAL");
        for(String k:new String[]{"v1","v4","v5","v6","v7","v8","v12"})votes.put(k,"DAL");
        tight.put("splot_seven_v1",votes);
        JSONObject split=game(.68).put("prob_home_elo",.46).put("prob_home_situational",.8);
        RoundInsights r=new RoundInsights(Arrays.asList(split,game(.72),game(.54),tight));
        assertSame(tight,r.spotlight.game);
        assertEquals(3,r.radar.size());
        assertEquals(7,r.radar.get(0).pick.homeVotes);
        assertEquals("DAL",r.spotlight.pick.winner);
        assertTrue(r.radar.get(0).warning.contains("NYG"));
        assertSame(split,r.radar.get(1).game);
        assertEquals(.491,RosterOdds.probability(tight),.000001);
    }

    @Test public void emptyRadarAndIncompleteBallotsDoNotInventRisk() throws Exception {
        assertNull(new RoundInsights(Arrays.asList(game(1.7))).spotlight);
        JSONObject g=game(.62).put("splot_seven_v1",new JSONObject().put("v1","NYG"));
        RoundInsights r=new RoundInsights(Arrays.asList(g));
        assertTrue(r.radar.isEmpty());
        assertEquals(0,r.spotlight.pick.awayVotes);
        assertTrue(r.spotlight.pick.missing);
    }

    @Test public void singleSnapshotDoesNotInventChange() throws Exception {
        JSONObject g=game(.56);
        ProbabilityHistory h=new ProbabilityHistory(g,NOW);
        h.feed(g,NOW.minusSeconds(300).toString());
        h.feed(g,NOW.minusSeconds(100).toString());
        h.feed(g,NOW.minusSeconds(100).toString());
        assertEquals(1,h.changes().size());
        assertEquals(2,h.values.size());
    }

    @Test public void malformedCurrentDateCannotExposeAnEarlierLocalSeries() throws Exception {
        JSONObject g=game(.51);
        ProbabilityHistory h=new ProbabilityHistory(g,NOW);
        h.feed(g,NOW.minusSeconds(240).toString());
        assertEquals(1,h.values.size());
        h.feed(g,"");
        assertTrue(h.values.isEmpty());
        h.feed(g,NOW.plusSeconds(5).toString());
        assertTrue(h.values.isEmpty());
    }

    @Test public void correctionsAreSeparateAndRoundingNoiseIsNotATrend() throws Exception {
        ProbabilityHistory h=new ProbabilityHistory(game(.51),NOW);
        JSONObject row=new JSONObject().put("observed",NOW.minusSeconds(500).toString())
                .put("snapshot",NOW.minusSeconds(600).toString()).put("kickoff",START)
                .put("prob_home",.510000001).put("adjusted_home",.51);
        h.saved(row.toString());
        h.saved(row.put("observed",NOW.toString()).put("snapshot",NOW.minusSeconds(10).toString())
                .put("prob_home",.51).put("adjusted_home",.46).toString());
        assertEquals(1,h.changes().size());
        assertTrue(h.deviceChange("DAL").contains("51,0% → 46,0%"));
        assertEquals(.51,h.values.lastEntry().getValue(),.00001);
        ProbabilityHistory earlier=new ProbabilityHistory(game(.51),NOW);
        earlier.saved(row.toString(),NOW.minusSeconds(30));
        assertTrue(earlier.values.isEmpty());
    }

    @Test public void pregameTimesAndSameSlotAreRequired() throws Exception {
        JSONObject g=game(.52);
        JSONObject first=new JSONObject().put("recorded_utc",NOW.minusSeconds(600).toString())
                .put("prob_home",.42).put("kickoff_utc",START);
        JSONArray archive=new JSONArray().put(first)
                .put(new JSONObject(first.toString()).put("kickoff_utc","2027-01-03T21:00:00Z").put("prob_home",.41))
                .put(new JSONObject(first.toString()).put("recorded_utc",NOW.plusSeconds(5).toString()))
                .put(new JSONObject(first.toString()).put("recorded_utc",NOW.minusSeconds(5).toString()).put("prob_home",-2));
        g.put("intel_history",archive);
        ProbabilityHistory h=new ProbabilityHistory(g,NOW);
        h.feed(g,NOW.toString());
        assertEquals(2,h.changes().size());
        assertEquals(.42,h.values.firstEntry().getValue(),.00001);
        ProbabilityHistory newSlot=new ProbabilityHistory(game(.53).put("kickoff_utc","2027-01-03T22:00:00Z"),NOW);
        newSlot.restore(h.serialize());
        assertTrue(newSlot.values.isEmpty());
    }

    @Test public void savedObservationOrderLimitAndOpeningArePreserved() throws Exception {
        JSONObject g=game(.54);
        ProbabilityHistory h=new ProbabilityHistory(g,NOW);
        Instant start=NOW.minusSeconds(86400);
        for(int i=0;i<60;i++) h.saved(new JSONObject().put("observed",NOW.toString())
                .put("snapshot",start.plusSeconds(i).toString()).put("kickoff",START).put("prob_home",.31+i*.001).toString());
        ProbabilityHistory restored=new ProbabilityHistory(g,NOW);
        restored.restore(h.serialize());
        assertEquals(48,restored.values.size());
        assertEquals(start,restored.values.firstKey());
        assertEquals(start.plusSeconds(59),restored.values.lastKey());
        restored.feed(g,start.plusSeconds(44).toString());
        assertEquals(start.plusSeconds(44),restored.values.lastKey());
    }

    @Test public void allThirteenPicksAndCorrectReseedingSurviveReload() {
        Playoff pool=new Playoff(FIELD,"");
        for(int i=0;i<13;i++) {
            Playoff.Pair next=null;
            for(Playoff.Pair p:pool.games)if(p.winner.isEmpty() && p.stage==pool.completed()){next=p;break;}
            assertNotNull(next);
            pool=new Playoff(FIELD,pool.chosen(next,next.b));
        }
        assertEquals(4,pool.completed());
        assertEquals(13,pool.picks.size());
        assertEquals("LAC",pool.games.get(3).b);
        assertEquals("BUF",pool.games.get(3).a);
        assertEquals("DAL",pool.games.get(12).winner);
        Playoff.Pair wc=pool.games.get(0);
        Playoff changed=new Playoff(FIELD,pool.chosen(wc,wc.a));
        assertEquals(1,changed.completed());
        assertEquals("NE",changed.games.get(3).b);
        assertFalse(changed.picks.containsKey(pool.games.get(12).key));
        assertTrue(changed.picks.containsKey(pool.games.get(11).key));
        assertEquals(9,changed.picks.size());
    }

    @Test public void clearingTeamDropsDependentGamesAndIgnoresInvalidSavedPicks() {
        Playoff p=new Playoff(FIELD,"0/0/PIT/LAC=NYG 3/2/BUF/LA=BUF");
        assertTrue(p.picks.isEmpty());
        Playoff.Pair game=p.games.get(0);
        Playoff once=new Playoff(FIELD,p.chosen(game,game.a));
        assertEquals(1,once.picks.size());
        Playoff cleared=new Playoff(FIELD,once.chosen(once.games.get(0),game.a));
        assertTrue(cleared.picks.isEmpty());
    }

    @Test public void projectionUsesSeasonResultsBeforeRecentScoresAreTrimmed() throws Exception {
        List<JSONObject> results=new ArrayList<>();
        for(String[] conference:Playoff.DIVISIONS) for(String division:conference) {
            String[] teams=division.split(" ");
            for(int i=0;i<4;i++) for(int j=i+1;j<4;j++) {
                results.add(new JSONObject().put("season",2026).put("week",5).put("game_type","REG")
                        .put("game_id",teams[i]+teams[j]).put("home_team",teams[i]).put("away_team",teams[j])
                        .put("home_score",21).put("away_score",i==1?21:10));
            }
        }
        String field=Playoff.projection(results,2026);
        Playoff p=new Playoff(field,"");
        assertEquals(48,p.count);
        assertEquals(Arrays.asList("BAL","BUF","DEN","HOU"),p.seeds.subList(0,4));
        assertEquals(Arrays.asList("ARI","ATL","CHI","DAL"),p.seeds.subList(7,11));
        assertEquals("",Playoff.projection(results,2027));
        results.add(results.get(1));
        assertEquals("",Playoff.projection(results,2026));
    }

    @Test public void stadiumAndNeutralFlagSurviveOfflineCache() throws Exception {
        GameCalendar c=GameCalendar.parse("game_id,season,game_type,week,gameday,gametime,away_team,away_score,home_team,home_score,stadium,location\n"
                +"2026_17_NYG_DAL,2026,REG,17,2027-01-03,13:00,NYG,,DAL,,\"Sample, Arena\",Neutral\n",NOW);
        assertEquals("Sample, Arena",c.snapshot().getJSONObject(0).getString("stadium"));
        assertEquals("Neutral",c.fixtures.getJSONObject(0).getString("location"));
    }
}
