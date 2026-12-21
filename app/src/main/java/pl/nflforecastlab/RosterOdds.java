package pl.nflforecastlab;

import org.json.*;
import java.time.*;
import java.util.Locale;

final class RosterOdds {
    static final Locale PL=Locale.forLanguageTag("pl-PL");
    final double base, home;
    final String badge, details;

    static double probability(JSONObject game) {
        Instant now=Instant.now();
        double p=rosterOnly(game,now);
        if(game==null || !game.optBoolean(PointCheck.ENABLED))return p;
        PointCheck check=PointCheck.of(game,p,now);
        return check!=null ? check.after : p;
    }

    static double rosterOnly(JSONObject game,Instant now) {
        if(game==null)return Double.NaN;
        if(!game.has("availability_v1"))return game.optDouble("prob_home",Double.NaN);
        return new RosterOdds(game,now).home;
    }

    // Public availability_v1 distinguishes previous snap leader from chart QB.
    static double impact(JSONObject team) {
        if(team==null || !Boolean.TRUE.equals(team.opt("coverage")))return Double.NaN;
        for(String key:new String[]{"line","defense","qb"}){
            JSONArray list=team.optJSONArray(key);
            if(list==null || list.length()>20)return Double.NaN;
            for(int i=0;i<list.length();i++)
                if(!(list.opt(i) instanceof String) || RosterStatus.value(list.optString(i)).isEmpty())return Double.NaN;
        }
        for(String message:RosterStatus.names(team.optJSONArray("qb")))
            if(message.endsWith(" (poprzedni QB) poza grą"))return .05;
        if(RosterStatus.names(team.optJSONArray("line")).size()>=2)return .05;
        return RosterStatus.names(team.optJSONArray("defense")).size()>=2?.034288:0;
    }

    RosterOdds(JSONObject g,Instant now){
        base=g.optDouble("prob_home",Double.NaN);
        String away=g.optString("away_team"), host=g.optString("home_team");
        int week=g.optInt("week"),year=g.optInt("season");
        JSONObject report=g.optJSONObject("availability_v1");
        Instant kick=RosterStatus.parse(g.optString("kickoff_utc"));
        Instant at=report==null?null:RosterStatus.parse(report.optString("checked"));
        String id=String.format(Locale.ROOT,"%d_%02d_%s_%s",year,week,away,host);
        double shift=0;
        String reason="Brak pełnego raportu obu drużyn.";
        if(week<5 || week>(year<2021?17:18) || !"REG".equals(g.optString("game_type","REG")))
            reason="Korekta działa od 5. kolejki sezonu zasadniczego.";
        else if(base>=0 && base<=1 && kick!=null && now.isBefore(kick) && report!=null &&
                year>=2005 && !away.equals(host) && away.matches("[A-Z]{2,3}") && host.matches("[A-Z]{2,3}") &&
                id.equals(g.optString("game_id")) && id.equals(report.optString("game_id")) &&
                kick.equals(RosterStatus.parse(report.optString("kickoff_utc"))) &&
                RosterStatus.valid(at,now,kick) && report.optJSONObject("teams")!=null){
            JSONObject teams=report.optJSONObject("teams");
            double a=impact(teams.optJSONObject(away)),h=impact(teams.optJSONObject(host));
            if(at.isBefore(now.minus(Duration.ofHours(24))))reason="Raport jest starszy niż 24 godziny.";
            else if(Double.isFinite(a+h)){
                shift=(a-h)*4*base*(1-base);
                reason=a==h && a>0?"Osłabienia obu drużyn się równoważą.":"Brak potwierdzonej absencji spełniającej kryteria korekty.";
            }
        }
        home=base+shift;
        badge=shift==0?"Skład · bez korekty":String.format(PL,"Skład · %s −%.1f pkt proc.",shift>0?away:host,100*Math.abs(shift));
        details=shift==0?"Bez korekty. "+reason:String.format(PL,"%s   %.1f%% → %.1f%%\n%s   %.1f%% → %.1f%%",
            away,100*(1-base),100*(1-home),host,100*base,100*home);
    }
}
