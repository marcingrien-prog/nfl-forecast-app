package pl.nflforecastlab;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

final class RosterStatus {
    final Set<String> warnings = new LinkedHashSet<>(), info = new LinkedHashSet<>();
    final Set<String> clubs = new LinkedHashSet<>(), links = new LinkedHashSet<>();
    Instant checked, chartTime, officialTime;
    boolean partial, stale;
    String label = "Brak aktualnego raportu";
    static RosterStatus of(JSONObject g) { return new RosterStatus(g, Instant.now()); }
    static Instant parse(String s) {
        try { return Instant.parse(s); } catch (Exception ex) { return null; }
    }
    static boolean valid(Instant t, Instant now, Instant kick) {
        return t != null && !t.isAfter(now) && t.isBefore(kick) && t.isAfter(kick.minus(Duration.ofDays(10)));
    }
    void warn(String team,String reason) {
        clubs.add(team);
        warnings.add(team + "  ·  " + reason);
    }
    static String value(String s) {
        return s == null || "null".equals(s) ? "" : s.trim();
    }
    static Set<String> names(JSONArray a) {
        Set<String> set=new LinkedHashSet<>();
        if (a!=null) for(int j=0;j<a.length() && j<20;j++){
            String name=value(a.optString(j));
            if(!name.isEmpty() && name.length()<120)set.add(name);
        }
        return set;
    }
    RosterStatus(JSONObject g, Instant now) {
        if (g==null || !"REG".equals(g.optString("game_type","REG"))) return;
        Instant kick=parse(g.optString("kickoff_utc"));
        String away=g.optString("away_team"),home=g.optString("home_team");
        if(kick==null || !now.isBefore(kick) || away.equals(home) ||
                !g.optString("game_id").matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}") ||
                !g.optString("game_id").endsWith("_"+away+"_"+home))return;
        JSONObject report=g.optJSONObject("availability_v1");
        if(report!=null && g.optString("game_id").equals(report.optString("game_id")) &&
                kick.equals(parse(report.optString("kickoff_utc"))) &&
                valid(parse(report.optString("checked")),now,kick) && report.optJSONObject("teams")!=null) {
            checked=parse(report.optString("checked"));
            for(String team:new String[]{away,home}){
                JSONObject side=report.optJSONObject("teams").optJSONObject(team);
                if(side==null){partial=true;continue;}
                partial |= !side.optBoolean("coverage",false);
                boolean confirmed=false;
                JSONObject note=side.optJSONObject("notice");
                if(note!=null && kick.equals(parse(note.optString("kickoff_utc"))) &&
                        valid(parse(note.optString("published")),checked,kick)){
                    String text=value(note.optString("text")), url=note.optString("url");
                    if(!text.isEmpty() && text.length()<=300 && url.startsWith("https://")){
                        warn(team,text);
                        links.add(url);
                        confirmed="starter".equals(note.optString("kind"));
                    }
                }
                if(!confirmed)for(String msg:names(side.optJSONArray("qb")))warn(team,msg);
                JSONArray depth=side.optJSONArray("depth");
                if(!confirmed && depth!=null && depth.length()==2 && names(depth).size()==2)
                    info.add(team+"  ·  Ostatnio najwięcej grał "+depth.optString(0)+". Teraz pierwszy na liście QB jest "+depth.optString(1)+". To nie potwierdza startu.");
                for(String key:new String[]{"line","defense"}){
                    Set<String> group=names(side.optJSONArray(key));
                    if(group.size()>=2)warn(team,("line".equals(key)?"Linia ofensywna":"Obrona")+" bez "+group.size()+" regularnych graczy. "+String.join(", ",group)+".");
                }
            }
        }
        JSONArray history=g.optJSONArray("intel_history");
        JSONObject latest=null,official=null;
        for(int i=0;history!=null && i<history.length();i++){
            JSONObject row=history.optJSONObject(i);
            if(row==null || !kick.equals(parse(row.optString("kickoff_utc"))))continue;
            Instant at=parse(row.optString("recorded_utc"));
            if(!valid(at,now,kick))continue;
            JSONObject src=row.optJSONObject("official");
            if("official".equals(row.optString("stage")) && src!=null &&
                    src.optString("url").startsWith("https://www.nfl.com/news/") &&
                    valid(parse(src.optString("published_utc")),at,kick) &&
                    (officialTime==null || at.isAfter(officialTime))){
                official=row;officialTime=at;
            }
            if("day".equals(row.optString("stage")) && row.optJSONObject("qb")!=null &&
                row.optJSONObject("qb").length()>0 && (chartTime==null || at.isAfter(chartTime))){
                latest=row;chartTime=at;
            }
        }
        if(official!=null)latest=official;
        for(String side:new String[]{"away","home"}){
            String team=side.equals("home")?home:away;
            Set<String> line=new LinkedHashSet<>();
            for(String key:new String[]{"changes","inactive_roles"}){
                JSONArray items=latest==null?null:latest.optJSONArray(key);
                for(int j=0;items!=null && j<items.length();j++){
                    JSONObject r=items.optJSONObject(j);
                    if(r==null || !side.equals(r.optString("side")))continue;
                    String role=r.optString("role");
                    if(key.equals("changes")){
                        String b=value(r.optString("before")),a=value(r.optString("after"));
                        if(role.equals("QB") && !a.isEmpty() && !b.isEmpty() && !a.equals(b))
                            warn(team,"Zmiana na liście QB. "+b+" → "+a+". Start niepotwierdzony.");
                    } else if(official!=null){
                        String name=value(r.optString("name"));
                        if(name.isEmpty())continue;
                        if(role.equals("QB"))warn(team,name+" (QB) na liście nieaktywnych NFL.");
                        if(role.matches("LT|LG|C|RG|RT"))line.add(name);
                    }
                }
            }
            if(line.size()>=2)warn(team,"Nieaktywni w linii ofensywnej według NFL — "+String.join(", ",line)+".");
        }
        Instant recent=checked;
        if(chartTime!=null && (recent==null || recent.isBefore(chartTime)))recent=chartTime;
        if(officialTime!=null && (recent==null || recent.isBefore(officialTime)))recent=officialTime;
        stale=recent!=null && (recent.isBefore(now.minus(Duration.ofHours(24))) ||
                (now.isAfter(kick.minus(Duration.ofMinutes(90))) && officialTime==null));
        if(!warnings.isEmpty())label="Uwaga na skład  ·  "+String.join(" i ",clubs);
        else if(!info.isEmpty())label="Sprawdź obsadę QB";
        else if(officialTime!=null)label="Listy nieaktywnych NFL";
        else if(stale)label="Potrzebna aktualizacja składu";
        else if(checked!=null && !partial)label="Sprawdzono raporty drużyn";
        else if(chartTime!=null)label="Wstępne składy";
        else if(checked!=null)label="Niepełne dane o składzie";
    }
    boolean attention(){return !warnings.isEmpty() || !info.isEmpty();}
}
