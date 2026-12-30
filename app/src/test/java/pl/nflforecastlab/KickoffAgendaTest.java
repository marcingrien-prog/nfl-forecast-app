package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import java.time.LocalDate;
import static org.junit.Assert.*;

public class KickoffAgendaTest {
    private static final Instant NOW=Instant.parse("2026-12-30T06:00:00Z");
    private JSONObject row(String id,int week,String start)throws Exception{
        return new JSONObject().put("game_id",id).put("week",week).put("season",2026)
            .put("home_team","LAC").put("away_team","KC").put("game_type","REG").put("kickoff_utc",start);
    }
    private KickoffAgenda index(JSONObject feed,JSONArray fixtures,Instant now){
        return new KickoffAgenda(GameCalendar.select(feed,fixtures,new JSONArray(),now),feed);
    }
    @Test public void groupAfterConvertingToPolandAndMergeForecastsChronologically()throws Exception{
        JSONObject night=row("late",17,"2026-12-31T23:15:00Z").put("gameday","2026-12-31");
        JSONObject early=row("early",17,"2026-12-31T22:59:00Z");
        JSONObject noon=row("noon",17,"2027-01-01T11:00:00Z").put("prob_home",.55);
        JSONObject feed=new JSONObject().put("games",new JSONArray().put(noon));
        JSONArray fixtures=new JSONArray().put(night).put(early).put(noon).put(night);
        KickoffAgenda agenda=index(feed,fixtures,NOW);
        KickoffAgenda.Week week=agenda.select("","");
        assertEquals(1,agenda.weeks.size());
        assertEquals(3,week.all.size());
        assertEquals(1,week.ready.size());
        assertEquals(2,week.waiting.size());
        assertEquals(2,week.dates.size());
        LocalDate friday=week.validDay("2027-01-01");
        assertEquals(LocalDate.of(2027,1,1),friday);
        assertEquals(2,week.gamesOn(friday).size());
        assertEquals("late",week.gamesOn(friday).get(0).optString("game_id"));
        assertTrue(week.range().contains("2026")&&week.range().contains("2027"));
        assertEquals(Instant.parse("2026-12-31T22:59:00Z"),agenda.nextChange);
    }
    @Test public void nextWeekCanBeVisitedBeforePublicationAndStartsReplaceOldFilters()throws Exception{
        JSONObject game=row("a",17,"2027-01-02T21:30:00Z").put("prob_home",.52);
        JSONObject feed=new JSONObject().put("games",new JSONArray().put(game));
        JSONObject waiting=row("b",18,"2027-01-10T18:00:00Z");
        JSONArray fixtures=new JSONArray().put(waiting);
        KickoffAgenda agenda=index(feed,fixtures,NOW);
        assertEquals(2,agenda.weeks.size());
        assertEquals(17,agenda.select("","").number);
        assertEquals(18,agenda.select("2026/18","").number);
        assertEquals(17,agenda.select("2026/18","a").number);
        assertTrue(agenda.weeks.get(1).ready.isEmpty());
        assertFalse(waiting.has("prob_home"));
        KickoffAgenda after=index(feed,fixtures,GameCalendar.expiry(game));
        assertEquals(1,after.weeks.size());
        assertNull(after.select("2026/17","a").validDay("2027-01-02"));
        assertNull(index(feed,fixtures,GameCalendar.expiry(waiting)).select("",""));
    }
    @Test public void revisedGamesHaveNoStalePicksAndDateOnlyStaysDateOnly()throws Exception{
        JSONObject prediction=row("w",17,"2026-12-31T23:10:00Z").put("prob_home",.76);
        JSONObject revised=row("w",17,"2027-01-03T19:00:00Z");
        JSONObject tbd=row("t",17,"").put("gameday","2027-01-04");
        JSONObject feed=new JSONObject().put("games",new JSONArray().put(prediction));
        KickoffAgenda.Week week=index(feed,new JSONArray().put(tbd).put(revised),NOW).weeks.get(0);
        assertEquals(0,week.ready.size());
        assertEquals(2,week.all.size());
        assertEquals("2027-01-03",KickoffAgenda.date(week.all.get(0)).toString());
        assertNull(KickoffAgenda.start(tbd));
        assertEquals(1,week.gamesOn(LocalDate.parse("2027-01-04")).size());
    }
    @Test public void polishCountLabels(){
        assertEquals("mecz",KickoffAgenda.games(1));
        assertEquals("mecze",KickoffAgenda.games(3));
        assertEquals("meczów",KickoffAgenda.games(12));
        assertEquals("meczów",KickoffAgenda.games(16));
    }
}
