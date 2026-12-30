package pl.nflforecastlab;

import org.json.JSONObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** One upcoming calendar across forecast and schedule rows, after GameCalendar's
 * conflict, cutoff and duplicate checks. Predictions never pass between fixtures. */
final class KickoffAgenda {
    static final ZoneId WARSAW=ZoneId.of("Europe/Warsaw");
    private static final Locale PL=new Locale("pl","PL");
    final List<Week> weeks=new ArrayList<>();
    final Instant nextChange;

    static ZonedDateTime start(JSONObject game){
        Instant at=RosterStatus.parse(game.optString("kickoff_utc"));
        return at==null?null:at.atZone(WARSAW);
    }
    static LocalDate date(JSONObject game){
        ZonedDateTime at=start(game);
        if(at!=null)return at.toLocalDate();
        try{return LocalDate.parse(game.optString("gameday"));}
        catch(java.time.DateTimeException unknown){return null;}
    }
    static String games(int n){
        int unit=n%10;
        return n==1?"mecz":unit>=2&&unit<=4&&n/10%10!=1?"mecze":"meczów";
    }

    static final class Week {
        final String key,type;
        final int number,season;
        final List<JSONObject> all=new ArrayList<>(),ready=new ArrayList<>(),waiting=new ArrayList<>();
        final Map<LocalDate,List<JSONObject>> dates=new TreeMap<>();

        Week(String key,int season,int number,String type){
            this.key=key;this.season=season;this.number=number;this.type=type;
        }
        void add(JSONObject game,boolean available){
            all.add(game);
            (available?ready:waiting).add(game);
            dates.computeIfAbsent(date(game),k->new ArrayList<>()).add(game);
        }
        LocalDate validDay(String iso){
            for(LocalDate day:dates.keySet())if(day.toString().equals(iso))return day;
            return null;
        }
        List<JSONObject> gamesOn(LocalDate day){
            return day==null?all:dates.getOrDefault(day,all);
        }
        boolean sameKickoff(){
            if(all.size()<2||start(all.get(0))==null)return false;
            Instant at=GameCalendar.expiry(all.get(0));
            for(JSONObject g:all)if(!at.equals(GameCalendar.expiry(g)))return false;
            return true;
        }
        String range(){
            LocalDate a=date(all.get(0)),b=date(all.get(all.size()-1));
            String start=a.getYear()!=b.getYear()?"d MMM yyyy":a.getMonth()!=b.getMonth()?"d MMM":"d";
            return (a.equals(b)?"":a.format(DateTimeFormatter.ofPattern(start,PL))+"–")
                    +b.format(DateTimeFormatter.ofPattern("d MMMM yyyy",PL));
        }
    }

    KickoffAgenda(GameCalendar.Round round,JSONObject feed){
        List<JSONObject> rows=new ArrayList<>(round.ready);
        rows.addAll(round.scheduled);
        rows.sort(Comparator.comparing(KickoffAgenda::date)
                .thenComparing(GameCalendar::expiry).thenComparing(g->g.optString("game_id")));
        Map<String,Week> groups=new LinkedHashMap<>();
        Instant first=null;
        for(JSONObject game:rows){
            int season=game.optInt("season",feed==null?0:feed.optInt("season"));
            int number=game.optInt("week",feed==null?0:feed.optInt("week"));
            String key=season+"/"+number;
            groups.computeIfAbsent(key,k->new Week(k,season,number,game.optString("game_type","REG")))
                    .add(game,round.ready.contains(game));
            Instant expiry=GameCalendar.expiry(game);
            if(first==null||expiry.isBefore(first))first=expiry;
        }
        weeks.addAll(groups.values());
        nextChange=first;
    }

    Week select(String key,String requestedGame){
        if(!requestedGame.isEmpty()){
            for(Week week:weeks)for(JSONObject game:week.all)
                if(requestedGame.equals(game.optString("game_id")))return week;
        }
        for(Week week:weeks)if(week.key.equals(key))return week;
        return weeks.isEmpty()?null:weeks.get(0);
    }
}
