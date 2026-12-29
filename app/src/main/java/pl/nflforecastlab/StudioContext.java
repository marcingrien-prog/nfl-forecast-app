package pl.nflforecastlab;

import org.json.*;
import java.util.*;
import java.time.*;
import static pl.nflforecastlab.StudioModel.*;

/** Evidence available before this round. Keep team incentives separate from factual absences. */
final class StudioContext {
    static JSONObject weather(StudioModel m,Instant now){
        if(!"outdoors".equals(m.profile.optString("roof")))return null;
        JSONObject weather=child(m.profile,"weather");
        Instant at=RosterStatus.parse(weather.optString("at")),start=RosterStatus.parse(m.game.optString("kickoff_utc"));
        if(at==null||at.isAfter(now)||at.isBefore(now.minusSeconds(24*3600))||start==null||!now.isBefore(start)
                ||!start.equals(RosterStatus.parse(weather.optString("kick"))))return null;
        for(String k:new String[]{"code","temp","rain","wind"})if(!weather.has(k))return null;
        return weather;
    }
    static String agreement(StudioModel m){
        if(m.id.length()<8)return "";
        JSONObject weeks=child(m.data,"agreement");
        int total=0,same=0,all[]=new int[21];
        Iterator<String> keys=weeks.keys();
        while(keys.hasNext()){
            String week=keys.next();
            if(!week.matches("[0-9]{4}_[0-9]{2}")||week.compareTo(m.id.substring(0,7))>=0)continue;
            JSONObject summary=child(weeks,week);
            int n=summary.optInt("n");
            JSONArray list=array(summary,"pairs");
            if(n<=0||n>16||list.length()!=21)continue;
            total+=n;same+=summary.optInt("unanimous");
            for(int i=0;i<21;i++)all[i]+=list.optInt(i);
        }
        if(total==0)return "";
        JSONObject votes=m.pick.voted?m.game.optJSONObject("splot_seven_v1"):null;
        String[] names=PointCheck.KEYS;
        int max=-1,idx=0;
        List<String> pairs=new ArrayList<>();
        for(int i=0;i<7;i++)for(int j=i+1;j<7;j++){
            int count=all[idx++];
            if(votes!=null && (!m.pick.winner.equals(votes.optString(names[i]))||!m.pick.winner.equals(votes.optString(names[j]))))continue;
            if(count>max){pairs.clear();max=count;}
            if(count==max)pairs.add(names[i]+" + "+names[j]);
        }
        if(max<0)return "";
        return "W "+same+" z "+total+" wcześniejszych meczów wszystkie głosy były zgodne. "+
            (votes==null?"Najczęściej zgodne pary":"Wśród głosów na "+m.pick.winner+" najczęściej zgodne pary")+" ("+max+" z "+total+")\n"+
            String.join(", ",pairs.subList(0,Math.min(pairs.size(),5)))+
            (pairs.size()>5?"…":"")+".\nZgodność nie dowodzi niezależności. Siedem głosów to jeden typ. Próba od 15. kolejki 2026.";
    }
    static String stakes(StudioModel m){
        if(m.id.length()<8||!"REG".equals(m.game.optString("game_type","REG")))return "";
        int season=m.game.optInt("season"),week=m.game.optInt("week");
        if(week<=1||week>18)return "";
        try{
            List<JSONObject> before=new ArrayList<>();
            JSONArray rows=array(m.data,"past");
            for(int i=0;i<rows.length();i++){
                JSONArray row=rows.optJSONArray(i);
                if(row==null)continue;
                String id=row.optString(0);
                if(!id.startsWith(season+"_")||id.length()<10||id.substring(0,7).compareTo(m.id.substring(0,7))>=0)continue;
                String[] parts=id.split("_");
                if(parts.length!=4)continue;
                before.add(result(id,season,Integer.parseInt(parts[1]),parts[2],parts[3],row.getInt(1),row.getInt(2)));
            }
            String base=Playoff.projection(before,season);
            if(base.isEmpty())return "";
            before.add(result(m.id,season,week,m.away,m.home,1,0));
            String awayWins=Playoff.projection(before,season);
            before.set(before.size()-1,result(m.id,season,week,m.away,m.home,0,1));
            String homeWins=Playoff.projection(before,season);
            if(awayWins.isEmpty()||homeWins.isEmpty())return "";
            return stake(m.away,base,awayWins,homeWins)+"\n"+stake(m.home,base,homeWins,awayWins)+
                    "\nPrzy niezmienionych wynikach pozostałych drużyn. Uproszczone rozstawienie według bilansu sprzed kolejki, bez pełnych reguł NFL. Nie przesądza o awansie ani o występie podstawowych graczy.";
        }catch(Exception e){return "";}
    }
    static JSONObject result(String id,int y,int w,String a,String h,int x,int z)throws Exception{
        return new JSONObject().put("game_id",id).put("season",y).put("week",w).put("game_type","REG")
            .put("away_team",a).put("home_team",h).put("away_score",x).put("home_score",z);
    }
    static String stake(String team,String start,String win,String loss){
        return team+"   •   "+seed(team,start)+"\nPo wygranej "+seed(team,win)+"   /   po porażce "+seed(team,loss);
    }
    static String seed(String team,String field){
        int pos=Arrays.asList(field.split(" ")).indexOf(team)-3;
        return pos<0?"poza siódemką":"nr "+(pos%7+1);
    }
}
