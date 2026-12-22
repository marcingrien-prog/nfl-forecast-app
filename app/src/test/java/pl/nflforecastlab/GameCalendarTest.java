package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import java.time.ZoneId;
import static org.junit.Assert.*;

public class GameCalendarTest {
    private static final String HEADER = "game_id,season,game_type,week,gameday,gametime,away_team,away_score,home_team,home_score\n";
    private static final String OLD = "2026_15_NE_KC,2026,REG,15,2026-12-21,20:15,NE,,KC,\n";
    private static final String FIRST = "2026_16_HOU_PHI,2026,REG,16,2026-12-24,20:15,HOU,,PHI,\n";
    private static final String SECOND = "2026_16_GB_CHI,2026,REG,16,2026-12-25,13:00,GB,,CHI,\n";
    private static final String LATER = "2026_17_SF_LA,2026,REG,17,2027-01-03,13:00,SF,,LA,\n";
    private static final Instant KICK = Instant.parse("2026-12-22T01:15:00Z");
    private static final Instant FIRST_KICK = Instant.parse("2026-12-25T01:15:00Z");

    private JSONObject feed(JSONObject game) throws Exception {
        return new JSONObject().put("games", new JSONArray().put(new JSONObject(game.toString()).put("prob_home", .58)));
    }

    @Test public void delayedScoreAndOfflineTransition() throws Exception {
        GameCalendar c = GameCalendar.parse(HEADER + LATER + SECOND + OLD + FIRST, KICK.minusSeconds(1));
        JSONArray cached = new JSONArray(c.fixtures.toString());
        JSONObject old = feed(c.lines.get("2026_15_NE_KC"));
        GameCalendar.Round before = GameCalendar.select(old, cached, c.results, KICK.minusSeconds(1));
        assertEquals(1, before.ready.size());
        assertTrue(before.waiting.isEmpty());
        assertEquals(KICK, before.nextChange);
        GameCalendar.Round after = GameCalendar.select(old, cached, c.results, KICK);
        assertTrue(after.ready.isEmpty());
        assertEquals(2, after.waiting.size());
        assertEquals("2026_16_HOU_PHI", after.waiting.get(0).getString("game_id"));
        assertEquals(FIRST_KICK, after.nextChange);
        assertEquals("2026-12-25T02:15", after.nextChange.atZone(ZoneId.of("Europe/Warsaw")).toLocalDateTime().toString());
        assertFalse(after.waiting.get(0).has("prob_home"));
        assertEquals(1, old.getJSONArray("games").length());
        GameCalendar.Round later = GameCalendar.select(null, cached, c.results, Instant.parse("2026-12-29T02:00:00Z"));
        assertEquals(17, later.waiting.get(0).getInt("week"));
    }

    @Test public void partialForecastAndRefreshNeverDuplicate() throws Exception {
        GameCalendar c = GameCalendar.parse(HEADER + SECOND + FIRST + LATER, KICK);
        JSONObject ready = feed(c.lines.get("2026_16_HOU_PHI"));
        GameCalendar.Round partial = GameCalendar.select(ready, c.fixtures, c.results, KICK);
        assertEquals(1, partial.ready.size());
        assertEquals(1, partial.waiting.size());
        assertEquals("GB", partial.waiting.get(0).getString("away_team"));
        ready.getJSONArray("games").put(new JSONObject(partial.waiting.get(0).toString()).put("prob_home", .65));
        GameCalendar.Round full = GameCalendar.select(ready, c.fixtures, c.results, KICK);
        assertEquals(2, full.ready.size());
        assertTrue(full.waiting.isEmpty());
        assertEquals(1, GameCalendar.select(ready, c.fixtures, c.results, FIRST_KICK).ready.size());
        assertEquals(1, GameCalendar.select(ready, c.fixtures, new JSONArray().put(full.ready.get(0)), KICK).ready.size());
    }

    @Test public void noLineOrExactTimeRequiredAndNoPlaceholders() throws Exception {
        String playoff = "2026_19_HOU_BAL,2026,WC,19,2027-01-16,,HOU,,BAL,\n";
        GameCalendar c = GameCalendar.parse(HEADER + OLD + FIRST + FIRST + playoff + playoff.replace("BAL","TBD")
                + SECOND.replace("GB,,CHI,", "GB,0,CHI,3"), KICK);
        assertEquals(1, c.results.length());
        assertEquals(1, c.fixtures.length());
        assertEquals("WC", c.fixtures.getJSONObject(0).getString("game_type"));
        assertFalse(c.fixtures.getJSONObject(0).has("kickoff_utc"));
        assertNull(c.lines.get("2026_16_HOU_PHI"));
        assertTrue(GameCalendar.select(null, c.fixtures, c.results, Instant.parse("2027-01-17T05:00:00Z")).waiting.isEmpty());
    }

    @Test public void preserveLocalPointInputOnlyInMemory() throws Exception {
        String csv = HEADER.trim() + ",spread_line\n" + FIRST.trim() + ",-2.5\n";
        GameCalendar c = GameCalendar.parse(csv, KICK);
        assertEquals("-2.5", c.lines.get("2026_16_HOU_PHI").getString("spread_line"));
        assertFalse(c.fixtures.getJSONObject(0).has("spread_line"));
        assertFalse(c.fixtures.getJSONObject(0).has("prob_home"));
    }
}
