package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;

/** Private pregame comparison. Reads only the point differential, never prices. */
final class PointCheck {
    static final String DATA = "local_point_96";
    static final String ENABLED = "use_point_96";
    static final String[] KEYS = {"v1","v4","v5","v6","v7","v8","v12"};
    final double before, after;
    final int side;
    final boolean enabled;

    private PointCheck(double p, double margin, double line, boolean enabled, boolean hasVotes) {
        this.enabled=enabled;
        before=p;
        double gap=line-margin;
        double correction=Math.max(-.10,Math.min(.10,.0125*gap*4*p*(1-p)));
        double candidate=Math.max(.351,Math.min(.649,p+correction));
        int choice=Double.compare(candidate,.5);
        side=choice*line>0 && choice*margin>0 && choice*gap>0 ? choice : 0;
        // A model-only pick must match the displayed favourite. Do not show an
        // unsupported reversal when the three signals do not confirm it.
        after=!hasVotes && side==0 && choice!=Double.compare(p,.5) ? p : candidate;
    }

    static void clear(JSONObject feed) {
        JSONArray rows=feed.optJSONArray("games");
        if(rows==null)return;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row!=null){row.remove(DATA);row.remove(ENABLED);}
        }
    }

    static void attach(JSONObject feed,Map<String,JSONObject> byId,Instant observed) {
        clear(feed);
        JSONArray rows=feed.optJSONArray("games");
        for(int i=0;rows!=null && i<rows.length();i++) {
            try {
                JSONObject game=rows.getJSONObject(i);
                String id=game.getString("game_id");
                JSONObject row=byId.get(id);
                if(row==null || !id.equals(row.getString("game_id")) || !"REG".equals(row.getString("game_type"))
                        || !row.getString("away_team").equals(game.getString("away_team"))
                        || !row.getString("home_team").equals(game.getString("home_team"))
                        || !row.getString("home_score").isEmpty() || !row.getString("away_score").isEmpty())continue;
                Instant kick=LocalDateTime.parse(row.getString("gameday")+"T"+row.getString("gametime"))
                    .atZone(ZoneId.of("America/New_York")).toInstant();
                double line=Double.parseDouble(row.getString("spread_line"));
                if(!Double.isFinite(line)||Math.abs(line)>40||!kick.isAfter(observed)
                        || !kick.equals(Instant.parse(game.getString("kickoff_utc"))))continue;
                game.put(DATA,new JSONObject().put("id",id).put("kick",kick.toString())
                        .put("observed",observed.toString()).put("line",line));
            } catch(Exception incomplete) { /* Missing line, unconfirmed start or incomplete pairing. */ }
        }
    }

    static PointCheck of(JSONObject game,double p,Instant now) {
        if(game==null || !(p>.35 && p<.65) || !"REG".equals(game.optString("game_type","REG")))return null;
        JSONObject data=game.optJSONObject(DATA),votes=game.optJSONObject("splot_seven_v1");
        if(data==null || (votes==null && (game.has("splot_seven_v1") || p==.5)))return null;
        int week=game.optInt("week"),year=game.optInt("season");
        String home=game.optString("home_team"),away=game.optString("away_team");
        String id=String.format(Locale.ROOT,"%d_%02d_%s_%s",year,week,away,home);
        if(week<1 || week>18 || year<2021 || !home.matches("[A-Z]{2,3}") || !away.matches("[A-Z]{2,3}")
                || home.equals(away) || !id.equals(game.optString("game_id")) || (votes!=null && !id.equals(votes.optString("game_id")))
                || !id.equals(data.optString("id")))return null;
        if (votes != null) {
            for(String key:KEYS)if(!home.equals(votes.optString(key)) && !away.equals(votes.optString(key)))return null;
        }
        try {
            Instant at=Instant.parse(data.getString("observed")),kick=Instant.parse(data.getString("kick"));
            if(at.isAfter(now) || !now.isBefore(kick) || !kick.equals(Instant.parse(game.getString("kickoff_utc"))))return null;
            double h=game.getDouble("home_points"),a=game.getDouble("away_points"),line=data.getDouble("line");
            if(!(h>=0 && a>=0 && Double.isFinite(h+a) && Math.abs(line)<=40))return null;
            return new PointCheck(p,h-a,line,game.optBoolean(ENABLED,false),votes!=null);
        } catch(Exception bad) { return null; }
    }
}
