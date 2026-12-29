package pl.nflforecastlab;

import org.json.JSONObject;
import java.util.*;

/** Isolated, local what-if bracket. Its outcomes never enter the prediction log. */
final class Playoff {
    static final String[] CONFERENCES = {"AFC","NFC"};
    static final String[][] DIVISIONS = {
            {"BUF MIA NE NYJ", "BAL CIN CLE PIT", "HOU IND JAX TEN", "DEN KC LAC LV"},
            {"DAL NYG PHI WAS", "CHI DET GB MIN", "ATL CAR NO TB", "ARI LA SEA SF"}
    };

    static String canonical(String s) {
        return s.equals("WSH") ? "WAS" : s.equals("LAR") ? "LA" : s;
    }

    static final class Record {
        final String code;
        int played, halfWins;
        Record(String code) { this.code = code; }
        void add(int own, int other) { played++; halfWins += own>other ? 2 : own==other ? 1 : 0; }
    }

    private static final Comparator<Record> ORDER = (a,b) -> {
        int p = Integer.compare(b.halfWins*a.played, a.halfWins*b.played);
        return p != 0 ? p : a.code.compareTo(b.code);
    };

    // Four division winners, then the best remaining three. Ties use the displayed
    // simplified rule, not the league's multi-stage tiebreaker.
    static String projection(List<JSONObject> scores, int season) {
        Map<String,Record> teams = new HashMap<>();
        for (String[] conf : DIVISIONS)
            for (String division : conf)
                for (String code : division.split(" ")) teams.put(code,new Record(code));
        Set<String> seen = new HashSet<>();
        int week = 0;
        for (JSONObject g : scores) {
            if (g.optInt("season") != season || !"REG".equals(g.optString("game_type"))) continue;
            Record a = teams.get(canonical(g.optString("away_team")));
            Record b = teams.get(canonical(g.optString("home_team")));
            int x = g.optInt("away_score",-1), y = g.optInt("home_score",-1);
            if (a == null || b == null || a == b || x<0 || y<0 || g.optString("game_id").isEmpty()
                    || !seen.add(g.optString("game_id"))) return "";
            a.add(x,y);
            b.add(y,x);
            week = Math.max(week,g.optInt("week"));
        }
        for (Record r : teams.values()) if (r.played==0) return "";
        StringBuilder out = new StringBuilder(season+" "+week+" "+seen.size());
        for (String[] conf : DIVISIONS) {
            List<Record> leaders = new ArrayList<>(), rest = new ArrayList<>();
            for (String division : conf) {
                List<Record> group = new ArrayList<>();
                for (String code : division.split(" ")) group.add(teams.get(code));
                group.sort(ORDER);
                leaders.add(group.remove(0));
                rest.addAll(group);
            }
            leaders.sort(ORDER);
            rest.sort(ORDER);
            leaders.addAll(rest.subList(0,3));
            for (Record r : leaders) out.append(' ').append(r.code);
        }
        return out.toString();
    }

    static final class Pair {
        final String key, a, b;
        final int conf, stage;
        final String winner;
        Pair(int stage,int conf,String a,String b,Map<String,String> picks) {
            this.a=a;
            this.b=b;
            this.conf=conf;
            this.stage=stage;
            key=stage+"/"+conf+"/"+a+"/"+b;
            String value=picks.get(key);
            winner=a.equals(value)||b.equals(value) ? value : "";
        }
    }

    final int season, week, count;
    final List<String> seeds;
    final List<Pair> games = new ArrayList<>();
    final Map<String,String> picks = new TreeMap<>();

    Playoff(String field, String saved) {
        List<String> data = Arrays.asList(field.split(" "));
        if (data.size()!=17) throw new IllegalArgumentException();
        season=Integer.parseInt(data.get(0));
        week=Integer.parseInt(data.get(1));
        count=Integer.parseInt(data.get(2));
        seeds=data.subList(3,17);
        if (new HashSet<>(seeds).size()!=14) throw new IllegalArgumentException();
        for (int i=0;i<14;i++) {
            boolean found=false;
            for (String d: DIVISIONS[i/7]) if (Arrays.asList(d.split(" ")).contains(seeds.get(i))) found=true;
            if (!found) throw new IllegalArgumentException();
        }
        Map<String,String> old=new HashMap<>();
        for (String token:saved.split(" ")) {
            String[] pair=token.split("=");
            if(pair.length==2)old.put(pair[0],pair[1]);
        }
        String afc=conference(0,old), nfc=conference(1,old);
        if(!afc.isEmpty()&&!nfc.isEmpty()) add(3,2,afc,nfc,old);
    }

    int rank(String code) { return seeds.indexOf(code)%7+1; }

    private String conference(int conf,Map<String,String> old) {
        List<String> pool=seeds.subList(7*conf,7*conf+7);
        ArrayList<String> wins=new ArrayList<>();
        for(int i=1;i<=3;i++) wins.add(add(0,conf,pool.get(i),pool.get(7-i),old));
        if(wins.contains("")) return "";
        wins.sort(Comparator.comparingInt(this::rank));
        String x=add(1,conf,pool.get(0),wins.get(2),old);
        String y=add(1,conf,wins.get(0),wins.get(1),old);
        if(x.isEmpty() || y.isEmpty()) return "";
        return rank(x)<rank(y) ? add(2,conf,x,y,old) : add(2,conf,y,x,old);
    }

    private String add(int stage,int conf,String a,String b,Map<String,String> old) {
        Pair p=new Pair(stage,conf,a,b,old);
        games.add(p);
        if(!p.winner.isEmpty()) picks.put(p.key,p.winner);
        return p.winner;
    }

    String save() {
        StringBuilder out=new StringBuilder();
        for(Map.Entry<String,String> e:picks.entrySet())out.append(e.getKey()).append('=').append(e.getValue()).append(' ');
        return out.toString();
    }

    String chosen(Pair game,String team) {
        if (!games.contains(game) || (!team.equals(game.a)&&!team.equals(game.b))) throw new IllegalArgumentException();
        if (game.winner.equals(team)) picks.remove(game.key);
        else picks.put(game.key,team);
        return save();
    }

    int completed() {
        for(int i=0;i<4;i++) for(Pair g:games) if(g.stage==i && g.winner.isEmpty()) return i;
        return 4;
    }
}
