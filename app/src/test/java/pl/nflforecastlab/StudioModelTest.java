package pl.nflforecastlab;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class StudioModelTest {
    private JSONObject game(double p)throws Exception{
        return new JSONObject().put("game_id","2026_17_BAL_CIN").put("away_team","BAL").put("home_team","CIN")
            .put("season",2026).put("week",17).put("prob_home",p).put("away_points",20).put("home_points",28);
    }
    private JSONObject archive()throws Exception{
        JSONArray list=new JSONArray();
        for(String row:new String[]{"2026_16_NYG_DET","2019_01_OAK_KC","2026_17_SF_LA","2026_18_BUF_LV"})
            list.put(new JSONArray().put(row).put(17).put(row.contains("OAK")?10:21).put(0).put(7100).put(450).put(50).put(3));
        return new JSONObject().put("past",list).put("live",new JSONObject().put("2026_17_BAL_CIN",
            new JSONObject().put("form",-1.2).put("rest",-3)));
    }
    @Test public void simulationsExcludeSameWeekAndFutureAndRepeatWithSameSeed()throws Exception{
        StudioModel m=new StudioModel(game(.74),archive(),true);
        assertEquals(2,m.history().size());
        StudioModel.Simulation s=new StudioModel.Simulation(m.history(),99,m.p);
        assertEquals(10000,s.close);
        assertEquals(s.host,new StudioModel.Simulation(m.history(),99,m.p).host);
        assertTrue(s.host>7100&&s.host<7700);
        assertEquals(2,s.counts.size());
    }
    @Test public void flagsUseRosterAdjustedFavoriteAndRespectOrigin()throws Exception{
        JSONObject g=game(.74),data=archive();String original=g.toString();
        StudioModel s=new StudioModel(g,data,true);
        assertEquals(2,s.warnings.size());
        assertEquals(0,new StudioModel(g,data,false).warnings.size());
        assertEquals(0,new StudioModel(game(.23),data,true).warnings.size());
        assertEquals(0,new StudioModel(game(.50),data,true).warnings.size());
        assertEquals(original,g.toString());
    }
    @Test public void absenceOnlyAppliesOnceAndHasCorrectDirection()throws Exception{
        StudioModel s=new StudioModel(game(.51),archive(),true);
        assertTrue(s.scenario(0,1)<.5);
        assertTrue(s.scenario(1,0)>.51);
        assertEquals(.51,s.scenario(1,2),1e-8);
        s.absences[1]=.05;
        assertEquals(.51,s.scenario(0,1),1e-8);
        assertEquals(.51,s.scenario(0,3),1e-8);
        assertEquals("CIN",s.pick.winner);
    }
    @Test public void invalidDenominatorsNotShownAsZero()throws Exception{
        assertTrue(Double.isNaN(new StudioModel.Rate(new JSONObject(),false).value()));
        assertTrue(Double.isNaN(new StudioModel.Rate(new JSONObject().put("plays",10).put("successful_plays",23),false).value()));
        assertEquals(.4,new StudioModel.Rate(new JSONObject().put("plays_faced",30).put("successful_plays_allowed",12),true).value(),1e-8);
    }

    @Test public void weatherRequiresOpenAirFreshForecastAndSameKickoff()throws Exception{
        java.time.Instant now=java.time.Instant.parse("2026-12-29T11:00:00Z");
        String kick="2027-01-01T01:15:00Z";
        StudioModel m=new StudioModel(game(.74).put("kickoff_utc",kick),archive(),true);
        JSONObject w=new JSONObject().put("at",now.toString()).put("kick",kick).put("code",3)
            .put("temp",12).put("wind",10).put("rain",33);
        m.profile.put("roof","outdoors").put("weather",w);
        assertTrue(StudioContext.weather(m,now)!=null);
        assertTrue(StudioContext.weather(m,now.plusSeconds(86401))==null);
        assertTrue(StudioContext.weather(m,now.minusSeconds(1))==null);
        m.profile.put("roof","dome");
        assertTrue(StudioContext.weather(m,now)==null);
        m.profile.put("roof","outdoors");w.put("kick","2027-01-01T00:15:00Z");
        assertTrue(StudioContext.weather(m,now)==null);
    }
    @Test public void voteAgreementExcludesCurrentAndLaterBallots()throws Exception{
        JSONArray pairs=new JSONArray();
        for(int i=0;i<21;i++)pairs.put(14);
        JSONObject summary=new JSONObject().put("pairs",pairs).put("n",16).put("unanimous",11);
        JSONObject d=archive().put("agreement",new JSONObject().put("2026_17",summary).put("2026_18",summary));
        StudioModel m=new StudioModel(game(.74),d,true);
        assertEquals("",StudioContext.agreement(m));
        d.getJSONObject("agreement").put("2026_16",summary);
        assertTrue(StudioContext.agreement(m).contains("11 z 16"));
    }
}
