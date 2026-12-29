package pl.nflforecastlab;

import org.json.*;
import java.util.*;
import java.time.Instant;

/** Read-only analysis. The pick, the most likely winner and a scenario are distinct. */
final class StudioModel {
    static final String[] KEYS={"red_zone","early_down","third_short","third_long","all"};
    static final String[] AREAS={"Ostatnie 20 jardów","Pierwsza i druga próba","Krótka trzecia próba","Długa trzecia próba","Wszystkie akcje"};
    static final String[] LEVEL={"Niski","Umiarkowany","Wysoki","Krytyczny"};
    static final class Signal {
        final String title, detail;
        Signal(String label,String why){title=label;detail=why;}
    }
    static String num(double x){return String.format(Locale.forLanguageTag("pl"),"%.1f",x);}
    static String pct(double x){return Double.isFinite(x)?num(x*100)+"%":"—";}
    static JSONObject child(JSONObject o,String key){
        JSONObject x=o==null?null:o.optJSONObject(key);
        return x==null?new JSONObject():x;
    }
    static JSONArray array(JSONObject o,String key){
        JSONArray a=o==null?null:o.optJSONArray(key);
        return a==null?new JSONArray():a;
    }
    final JSONObject game, profile, data;
    final String away,home,id,fav,dog;
    final boolean host,complete;
    final double p;
    final List<Signal> warnings=new ArrayList<>();
    final SevenPick pick;
    final double[] absences={0,0};
    int severity;
    StudioModel(JSONObject g,JSONObject archive,boolean standard) {
        data=archive; game=g; away=g.optString("away_team");home=g.optString("home_team");
        id=g.optString("game_id"); p=RosterOdds.probability(g);pick=SevenPick.of(g);
        host=p>.5;fav=p==.5||!(p>=0&&p<=1)?"":host?home:away;dog=host?away:home;
        profile=standard?child(child(data,"live"),id):new JSONObject();
        complete=RoundHealth.complete(g,Instant.now());
        if(complete && g.optInt("week")>=5 && "REG".equals(g.optString("game_type","REG"))){
            JSONObject teams=child(child(g,"availability_v1"),"teams");
            absences[0]=RosterOdds.impact(child(teams,away));
            absences[1]=RosterOdds.impact(child(teams,home));
        }
        if(fav.isEmpty())return;
        if(absences[host?1:0]>0){
            JSONObject team=child(child(child(g,"availability_v1"),"teams"),fav);
            boolean qb=false;
            for(String msg:RosterStatus.names(team.optJSONArray("qb")))if(msg.endsWith(" (poprzedni QB) poza grą"))qb=true;
            flag(qb?"Zmiana rozgrywającego":absences[host?1:0]==.05?"Braki w linii ofensywnej":"Braki w obronie",
                 "Raport "+fav+" spełnia warunek korekty. Ten wpływ jest już uwzględniony w prognozie.",2);
        }
        if((host?1:-1)*profile.optDouble("form",0)<=-1)
            flag("Forma po uwzględnieniu rywali","W ostatnich meczach (do pięciu na drużynę) "+fav+" wypada słabiej od "+dog+
                " o "+num(Math.abs(profile.optDouble("form")))+" wygranej względem oczekiwań Elo.",1);
        if((host?1:-1)*profile.optInt("rest")<=-3)
            flag("Krótszy odpoczynek",fav+" ma o "+Math.abs(profile.optInt("rest"))+" dni mniej na regenerację niż "+dog+".",1);
        if(Reliability.of(g).lastWeek)flag("Finał sezonu zasadniczego","Możliwe rotacje w składzie. Sprawdź raporty przed rozpoczęciem gry.",1);
        if(!pick.winner.isEmpty()&&!pick.winner.equals(fav))
            flag("Rozbieżność wskazań",pick.label+". Procentowy faworyt modelu to "+fav+".",1);
        double elo=g.optDouble("prob_home_elo",Double.NaN),sit=g.optDouble("prob_home_situational",Double.NaN);
        if((elo-.5)*(sit-.5)<0 || Math.abs(elo-sit)>=.12)
            flag("Modele oceniają mecz inaczej","Szanse "+fav+" w Elo wynoszą "+pct(host?elo:1-elo)+", a w modelu sytuacyjnym "+pct(host?sit:1-sit)+".",1);
        JSONObject f=child(profile,fav),d=child(profile,dog);
        JSONArray off=array(f,"attack"),against=array(d,"against"),run=array(d,"attack"),def=array(f,"against");
        if(off.optInt(0)>=60&&against.optInt(0)>=60){
            double hit=ratio(off,1,0),sack=ratio(against,2,0);
            if(hit>=.20||sack>=.08)flag("Zagrożenie dla QB "+fav,
                "Ostatnie mecze ("+f.optInt("n")+"). QB "+fav+" byli uderzani w "+pct(hit)+
                " akcji podaniowych. Obrona "+dog+" zanotowała "+against.optInt(2)+" powaleń QB w "+against.optInt(0)+" akcjach ("+pct(sack)+").",1);
        }
        if(run.optInt(3)>=40&&def.optInt(3)>=40&&ratio(run,4,3)>=4.5&&ratio(def,4,3)>=4.1)
            flag("Groźne biegi "+dog,dog+" zdobywa "+num(ratio(run,4,3))+" jarda na bieg. Obrona "+fav+" oddaje "+num(ratio(def,4,3))+
                " jarda na bieg. Próby obu drużyn w ostatnich meczach wynoszą "+run.optInt(3)+" i "+def.optInt(3)+".",1);
        if(d.optInt("multi")>=3||off.optInt(5)>=8)
            flag("Ryzyko strat",dog+" wymusił co najmniej dwie straty w "+d.optInt("multi")+" z "+d.optInt("n")+" meczów. "+
                    fav+" stracił piłkę "+off.optInt(5)+" razy w "+f.optInt("n")+" meczach.",1);
        if(Math.max(p,1-p)<.55)flag("Minimalna przewaga",fav+" dzieli od rywala tylko "+num(Math.abs(2*p-1)*100)+" pkt proc.",1);
    }
    static double ratio(JSONArray a,int x,int n){return a.optInt(n)>0?a.optDouble(x)/a.optInt(n):Double.NaN;}
    void flag(String t,String d,int w){warnings.add(new Signal(t,d));severity+=w;}
    int level(){return severity==0?0:severity==1?1:severity<4?2:3;}
    String label(){return fav.isEmpty()?"Bez faworyta":profile.length()==0&&severity==0?"Brak profilu":LEVEL[level()];}
    String key(){
        if(fav.isEmpty())return "";
        StringBuilder s=new StringBuilder(fav+" · "+label());
        for(Signal a:warnings)s.append("\n").append(a.title);
        return s.toString();
    }
    static final class Rate {
        final int won,n;
        Rate(JSONObject j,boolean defense){
            won=j.optInt(defense?"successful_plays_allowed":"successful_plays",-1);
            n=j.optInt(defense?"plays_faced":"plays");
        }
        double value(){return n>0&&won>=0&&won<=n?(double)won/n:Double.NaN;}
        String fraction(){return Double.isFinite(value())?won+" / "+n:"Brak prób";}
    }
    Rate rate(String team,int area,boolean defense){
        JSONObject side=child(child(game,"preweek_context"),team.equals(home)?"home":"away");
        return new Rate(child(child(side,defense?"defense":"offense"),KEYS[area]),defense);
    }
    // A single, largest change per side. Do not penalise a known absence twice.
    double scenario(int left,int right){
        double[] loss={0,.05,.05,.034288};
        double base=game.optDouble("prob_home",p);
        double delta=Math.max(0,loss[left]-absences[0])-Math.max(0,loss[right]-absences[1]);
        return Math.max(0,Math.min(1,p+delta*4*base*(1-base)));
    }
    static final class Past {
        final String id,away,home;
        final int a,h,ot;
        final boolean favoriteHome, upset, flag;
        final double distance,weight;
        Past(JSONArray row,double chance,double points,double margin,boolean host,double form){
            id=row.optString(0);String[] teams=id.split("_");away=teams[2];home=teams[3];
            a=row.optInt(1);h=row.optInt(2);ot=row.optInt(3);
            double p=row.optInt(4)/10000.;
            favoriteHome=p>.5;upset=favoriteHome!=(h>a);
            int sign=favoriteHome?1:-1;
            flag=row.optInt(6)*sign<=-100||row.optInt(7)*sign<=-3||
                id.substring(5,7).equals(id.compareTo("2021")<0?"17":"18");
            distance=Math.abs(Math.max(p,1-p)-chance)*100+Math.abs(row.optInt(5)/10.-points)*.65+
                Math.abs(sign*row.optInt(6)/100.-form)*1.5+(host==favoriteHome?0:3);
            weight=Math.exp(-.5*(sq((h+a-points)/12)+sq((h-a-margin)/14)));
        }
        static double sq(double x){return x*x;}
    }
    List<Past> pool;
    List<Past> history(){
        if(pool!=null)return pool;
        pool=new ArrayList<>();
        if(!id.matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}"))return pool;
        JSONArray past=array(data,"past");
        double h=game.optDouble("home_points",Double.NaN),a=game.optDouble("away_points",Double.NaN);
        double points=Double.isFinite(h+a)?h+a:44,margin=Double.isFinite(h-a)?h-a:0;
        for(int i=0;i<past.length();i++){
            JSONArray row=past.optJSONArray(i);
            if(row==null||row.length()!=8)continue;
            String k=row.optString(0);
            if(k.length()<13||k.substring(0,7).compareTo(id.substring(0,7))>=0||k.split("_").length!=4
                    ||row.optInt(1)==row.optInt(2)||row.optInt(4)==5000)continue;
            pool.add(new Past(row,Math.max(p,1-p),points,margin,host,(host?1:-1)*profile.optDouble("form",0)));
        }
        pool.sort(Comparator.comparingDouble(x->x.distance));
        return pool;
    }
    List<Past> nearest(){
        List<Past> a=history();return a.subList(0,Math.min(80,a.size()));
    }
    static final class Simulation {
        int host,ot,close;
        final TreeMap<String,Integer> counts=new TreeMap<>();
        final List<String> scores=new ArrayList<>();
        Simulation(List<Past> past,long seed,double probability){
            Random rng=new Random(seed);
            List<Past> a=new ArrayList<>(),b=new ArrayList<>();
            for(Past g:past)(g.h>g.a?b:a).add(g);
            if(a.isEmpty()||b.isEmpty()||!(probability>=0 && probability<=1))return;
            double[] x=weights(a),y=weights(b);
            for(int i=0;i<10000;i++){
                boolean home=rng.nextDouble()<probability;
                double[] c=home?y:x;
                int index=Arrays.binarySearch(c,rng.nextDouble()*c[c.length-1]);
                Past g=(home?b:a).get(index>=0?index:-index-1);
                if(home)host++;
                if(g.ot==1)ot++;
                if(Math.abs(g.h-g.a)<=8)close++;
                String key=g.a+" – "+g.h;
                counts.put(key,counts.getOrDefault(key,0)+1);
            }
            scores.addAll(counts.keySet());scores.sort((i,j)->counts.get(j)-counts.get(i));
        }
        double[] weights(List<Past> list){
            double[] c=new double[list.size()];
            for(int i=0;i<c.length;i++)c[i]=(i>0?c[i-1]:0)+list.get(i).weight;
            return c;
        }
    }
}
