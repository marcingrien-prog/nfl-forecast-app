package pl.nflforecastlab;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URISyntaxException;

public class GameDetailActivity extends Activity {
    private LinearLayout content;
    private ScrollView scroll;
    private StudioScreens screens;
    private boolean review;
    private int page,tab,returnAt;
    private TextView title,time;
    private Object backAction;
    private LinearLayout statistics;
    private JSONObject game;
    private String snapshot;
    private final android.os.Handler clock = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable expire = new Runnable() {
        @Override public void run() {
            if (review || game == null || isFinishing()) return;
            java.time.Instant at = GameCalendar.expiry(game);
            if (at == null) return;
            long left = java.time.Duration.between(java.time.Instant.now(), at).toMillis();
            if (left <= 0) {
                Toast.makeText(GameDetailActivity.this, "Minął termin rozpoczęcia meczu.", Toast.LENGTH_SHORT).show();
                finish();
            } else clock.postDelayed(this, Math.min(left, 60_000L));
        }
    };

    @Override protected void onResume() {
        super.onResume();
        expire.run();
    }

    @Override protected void onPause() {
        clock.removeCallbacks(expire);
        super.onPause();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try { game = new JSONObject(getIntent().getStringExtra("game")); }
        catch (Exception e) { finish(); return; }
        snapshot = getIntent().getStringExtra("snapshot");
        review=getIntent().getBooleanExtra("review",false);
        if(state!=null){tab=state.getInt("tab");page=state.getInt("page");returnAt=state.getInt("returnAt");}
        screens=new StudioScreens(this,game,getIntent().getBooleanExtra("default_source",false),this::open);
        if(state!=null){
            screens.left=state.getInt("left");screens.right=state.getInt("right");
            screens.area=state.getInt("area");screens.attack=state.getInt("attack");
            screens.fromRadar=state.getBoolean("fromRadar");screens.event=state.getInt("event",-1);
            screens.seed=state.getLong("seed",screens.seed);
            screens.similarIndex=state.getInt("similar");
        }
        LinearLayout root = Ui.column(this);
        Arena.backdrop(root);
        MatchDesign.screenPadding(this, root, 8, 3, 4);
        LinearLayout toolbar = Ui.row(this);
        TextView back = Ui.text(this, "‹", 36, Ui.MINT, false);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setContentDescription("Wróć do meczów");
        back.setOnClickListener(v -> back());
        toolbar.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        title = new Broadcast(this).font("",21,Ui.WHITE);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        toolbar.addView(title,new LinearLayout.LayoutParams(0,Ui.dp(this,48),1));
        if(!review){
            time=new Broadcast(this).font("Przed meczem  ›",15,Broadcast.GOLD);
            time.setOnClickListener(v->{if(page==5){tab=1;open(0);}else open(5);});
            toolbar.addView(time,new LinearLayout.LayoutParams(Ui.dp(this,112),Ui.dp(this,48)));
        }
        root.addView(toolbar);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0,0,0,Ui.dp(this,18));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tabs = Ui.row(this);
        MatchDesign.fillTabs(this, tabs, review?1:0, tab -> {
            setResult(RESULT_OK, new Intent().putExtra(MainActivity.SELECT_TAB, tab));
            finish();
        });
        root.addView(tabs);
        setContentView(root);
        root.requestApplyInsets();
        if(android.os.Build.VERSION.SDK_INT>=33){
            android.window.OnBackInvokedCallback callback=this::back;
            backAction=callback;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
        }
        render();
    }

    @Override public void onBackPressed(){back();}
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("tab",tab);out.putInt("page",page);out.putInt("returnAt",returnAt);
        if(screens!=null){
            out.putInt("left",screens.left);out.putInt("right",screens.right);
            out.putInt("area",screens.area);out.putInt("attack",screens.attack);
            out.putBoolean("fromRadar",screens.fromRadar);out.putInt("event",screens.event);
            out.putLong("seed",screens.seed);out.putInt("similar",screens.similarIndex);
        }
        super.onSaveInstanceState(out);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code!=MatchAlerts.REQUEST||review||game==null)return;
        if(results.length>0&&results[0]==0){
            if(!MatchAlerts.enabled(this,game.optString("game_id")))MatchAlerts.toggle(this,game);
            render();
        }else Toast.makeText(this,"Powiadomienia pozostały wyłączone.",Toast.LENGTH_SHORT).show();
    }
    private void back(){
        if(page==0||review){finish();return;}
        if(page==2&&screens.fromRadar){open(1);return;}
        open(0);
        scroll.post(()->scroll.scrollTo(0,returnAt));
    }
    private void open(int target){
        if(page==0)returnAt=scroll.getScrollY();
        screens.fromRadar=page==1&&target==2;
        page=target;render();scroll.scrollTo(0,0);
    }
    private void render(){
        content.removeAllViews();
        title.setText(review?"PO MECZU":StudioScreens.PAGES[page]);
        if(review){screens.review(content);return;}
        time.setText(page==5?"Składy  ›":"Przed meczem  ›");
        if(page!=0){screens.display(content,page);return;}
        screens.hero(content);
        screens.ui.options(content,new String[]{"Analiza","Składy","Historia szans"},tab,n->{
            tab=n;render();scroll.scrollTo(0,0);
        });
        if(tab==2){
            GameInsights.history(this,content,game,snapshot,getIntent().getBooleanExtra("default_source",false));
        }else if(tab==1){
            rosterPanel(content,RosterStatus.of(game));
            renderUpdates(content,game.optString("away_team"),game.optString("home_team"));
            screens.ui.cta(content,"Przed meczem",()->open(5));
        }else{
            screens.analysis(content);
            advanced();
        }
    }

    private void advanced() {
        String away = game.optString("away_team");
        String home = game.optString("home_team");
        double pHome = RosterOdds.probability(game);
        double awayPoints = game.optDouble("away_points");
        double homePoints = game.optDouble("home_points");
        String playoffRound = MainActivity.playoffLabel(game.optString("game_type"));

        Reliability rating=Reliability.of(game);
        SevenPick pick=SevenPick.of(game);
        RosterStatus status=RosterStatus.of(game);
        RosterOdds odds=new RosterOdds(game,java.time.Instant.now());
        screens.ui.title(content,"Dlaczego taki typ?");
        if(rating.available)GameInsights.compare(this,content,game,pick);
        if ("REG".equals(game.optString("game_type","REG")) && !RoundHealth.complete(game,java.time.Instant.now()))
            content.addView(Ui.text(this,"Brak kompletu aktualnych raportów obu drużyn. Korekta za skład jest nieaktywna.",14,Ui.MUTED,false));
        Ui.gap(content,this,8);
        if(rating.available){
            String lead=pHome==.5?"Równe szanse":"Przewaga "+MatchDesign.teamName(pHome>.5?home:away)+"  "+String.format(MatchDesign.PL,"%.1f pkt proc.",Math.abs(Math.round(pHome*1000)-Math.round((1-pHome)*1000))/10.0);
            Blitz.center(this,content,lead,Blitz.GOLD);
            if(pick.comparison!=null && pick.comparison.enabled && Math.abs(pick.comparison.after-pick.comparison.before)>=.0005) {
                boolean host=pick.winner.equals(home);
                double first=pick.comparison.before,last=pick.comparison.after;
                Blitz.center(this,content,String.format(MatchDesign.PL,"Korekta punktowa · %s  %.1f%% → %.1f%%",
                        pick.winner,100*(host?first:1-first),100*(host?last:1-last)),Ui.MUTED);
            }
            if(rating.lastWeek)Blitz.center(this,content,rating.warning,Blitz.GOLD);
        }else Blitz.center(this,content,"Brak prognozy",Ui.MUTED);

        LinearLayout roster=Ui.column(this);
        rosterPanel(roster,status);
        renderUpdates(roster,away,home);
        boolean adjusted=rating.available && odds.home!=odds.base;
        if(adjusted){
            Blitz.section(this,content,"Wpływ","składu");
            Blitz.strip(this,content,"Przed korektą",odds.base);
            Blitz.strip(this,content,"Po korekcie",odds.home);
        }
        String label=status.attention()&&rating.available?odds.badge:"Raporty i zmiany składu";
        if(adjusted){
            String weaker=odds.home>odds.base?away:home;
            JSONObject side=game.optJSONObject("availability_v1").optJSONObject("teams").optJSONObject(weaker);
            String change="Osłabienie obrony";
            if(RosterStatus.names(side.optJSONArray("line")).size()>=2)change="Osłabienie linii ofensywnej";
            for(String msg:RosterStatus.names(side.optJSONArray("qb")))if(msg.endsWith(" (poprzedni QB) poza grą"))change="Zmiana rozgrywającego";
            label=change+"\n"+MatchDesign.teamName(weaker)+String.format(MatchDesign.PL,"  −%.1f pkt proc.",Math.abs(odds.home-odds.base)*100);
        }
        if(status.stale)label+=" · odśwież dane";
        if(roster.getChildCount()>0)disclosure(label,roster,null,adjusted||status.stale?Blitz.GOLD:Ui.WHITE);
        LinearLayout full=Ui.column(this);
        Blitz.attack(this,full,game);
        Blitz.board(this,full,game);
        Blitz.votes(this,full,game,pick);
        if(full.getChildCount()>0)disclosure("Profile zagrań i głosy SPLOT",full,null,Ui.WHITE);

        LinearLayout reasons=Ui.column(this);
        if(rating.available)renderReasons(reasons,pHome,away,home,rating,pick,game.optJSONObject("analysis"));
        renderPregameAnalysis(reasons,game.optJSONObject("analysis"));
        if(reasons.getChildCount()>0)disclosure("Szczegółowe uzasadnienie",reasons,null,Ui.WHITE);
        if(rating.available){
            statistics=Ui.column(this);
            disclosure("Dane modeli",statistics,()->renderStatistics(away,home,awayPoints,homePoints,playoffRound),Ui.WHITE);
        }
        LinearLayout signals = Ui.column(this);
        SignalPanel.details(this, signals, game);
        if (signals.getChildCount() > 0) disclosure("Dodatkowe sygnały SPLOT", signals, null, Ui.WHITE);
        if (snapshot != null && !snapshot.isEmpty()) {
            Ui.gap(content, this, 16);
            content.addView(Ui.text(this, "Dane z " + MainActivity.snapshotDate(snapshot)
                    + "  ·  czas polski", 13, Ui.MUTED, false));
        }
    }

    private void disclosure(String label, LinearLayout body, Runnable populate, int color) {
        Ui.gap(content, this, 9);
        LinearLayout header = Ui.row(this);
        boolean impact=label.contains("\n")&&label.contains("pkt proc.");
        header.setBackground(impact?Arena.gold(this):Ui.background(Ui.PANEL, 12, this));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(Ui.dp(this, 52));
        int pad = Ui.dp(this, 14);
        header.setPadding(pad, pad / 2, pad, pad / 2);
        TextView caption=Ui.text(this,label,impact?18:16,impact?Ui.BG:color,true); if(impact)caption.getPaint().setTextSkewX(-.1f);header.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow = Ui.text(this, "+", 20, impact?Ui.BG:Ui.MINT, false);
        header.addView(arrow);
        header.setFocusable(true);
        header.setContentDescription("Rozwiń " + label);
        body.setVisibility(View.GONE);
        header.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            if (open && populate != null && body.getChildCount() == 0) populate.run();
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            arrow.setText(open ? "−" : "+");
            header.setContentDescription((open ? "Zwiń " : "Rozwiń ") + label);
        });
        content.addView(header);
        content.addView(body);
    }

    private void renderReasons(LinearLayout box, double pHome, String away, String home,
                               Reliability rating, SevenPick pick, JSONObject analysis) {
        int amber = 0xFFFFD28B;
        Ui.gap(box, this, 10);
        
        if (!rating.warning.isEmpty()) box.addView(Ui.text(this, rating.warning, 14, amber, false));
        if (!pick.explanation.isEmpty()) {
            Ui.gap(box, this, 5);
            box.addView(Ui.text(this, pick.explanation, 14, pick.missing || pick.changed ? amber : Ui.WHITE, false));
        }
        Ui.gap(box, this, 12);

        String favorite = pHome > .5 ? home : away;
        String subject = pHome == .5 ? "MODEL" : "MODEL  ·  " + favorite;
        int rank = getIntent().getIntExtra("rank", 0);
        int total = getIntent().getIntExtra("rankTotal", 0);
        if (rank > 0 && rank <= total) subject += "   /   RANKING  " + rank + " z " + total;
        box.addView(Ui.text(this, subject, 13, Ui.MUTED, true));
        String reason = analysis == null ? "" : optionalText(analysis, "model_reason");
        if (!reason.isEmpty()) {
            Ui.gap(box, this, 14);
            TextView reasonView = Ui.text(this, (pHome!=game.optDouble("prob_home")?"Przed korektami • ":"")+reason, 15, Ui.WHITE, false);
            reasonView.setLineSpacing(Ui.dp(this, 2), 1f);
            box.addView(reasonView);
        }
    }

    private boolean hasProbability(String key) {
        double value = game.optDouble(key);
        return value >= 0 && value <= 1;
    }

    private void renderStatistics(String away, String home, double awayPoints, double homePoints, String playoffRound) {
        if (Double.isFinite(awayPoints) && Double.isFinite(homePoints)) {
            Ui.gap(statistics, this, 16);
            section(statistics, "Prognozowane średnie punkty");
            statistics.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f  –  %.1f %s",
                    away, awayPoints, homePoints, home), 24, Ui.WHITE, true));
            Ui.gap(statistics, this, 26);
            section(statistics, "Analiza punktowa");
            double gap = Math.abs(awayPoints - homePoints);
            String leader = awayPoints >= homePoints ? away : home;
            metric("Przewaga w średniej punktów", String.format(MatchDesign.PL, "%s  +%.1f pkt", leader, gap));
            metric("Suma średnich punktów", String.format(MatchDesign.PL, "%.1f pkt", awayPoints + homePoints));
            statistics.addView(Ui.text(this, "To różnica i suma prognozowanych średnich. Nie oznaczają szansy na dokładny wynik ani osobnej prognozy sumy punktów.", 12, Ui.MUTED, false));
        }
        if (Double.isFinite(game.optDouble("away_points_80_low"))
                && Double.isFinite(game.optDouble("away_points_80_high"))
                && Double.isFinite(game.optDouble("home_points_80_low"))
                && Double.isFinite(game.optDouble("home_points_80_high"))) {
            Ui.gap(statistics, this, 26);
            section(statistics, "Zakres punktów 80%");
            range(away, game.optDouble("away_points_80_low"), game.optDouble("away_points_80_high"), Ui.MINT);
            range(home, game.optDouble("home_points_80_low"), game.optDouble("home_points_80_high"), Ui.CYAN);
            statistics.addView(Ui.text(this, "Każdy zakres dotyczy punktów jednej drużyny osobno. Model nie podaje szansy na dokładny wynik meczu.", 12, Ui.MUTED, false));
        }

        if (hasProbability("prob_home_elo")) {
            Ui.gap(statistics, this, 26);
            section(statistics, hasProbability("prob_home_situational") ? "Składowe prognozy" : "Punkt odniesienia: Elo");
            double eloHome = game.optDouble("prob_home_elo");
            probabilitySource("Elo", eloHome, away, home);
            if (hasProbability("prob_home_situational")) {
                double situationalHome = game.optDouble("prob_home_situational");
                Ui.gap(statistics, this, 14);
                probabilitySource("Model sytuacyjny", situationalHome, away, home);
                if (hasProbability("blend_weight_situational")) {
                    double weight = game.optDouble("blend_weight_situational");
                    Ui.gap(statistics, this, 14);
                    statistics.addView(Ui.text(this, String.format(MatchDesign.PL,
                            "Wagi modelu  ·  %.0f%% Elo + %.0f%% model sytuacyjny.",
                            100 * (1 - weight), 100 * weight), 13, Ui.WHITE, false));
                }
                Ui.gap(statistics, this, 9);
                statistics.addView(Ui.text(this, "Wagi dobrano na wcześniejszych prognozach historycznych. Różnica między modelami nie określa pewności wyniku.", 12, Ui.MUTED, false));
            } else {
                statistics.addView(Ui.text(this, "Elo to prostszy model porównawczy. Różnica między modelami nie jest miarą pewności prognozy.", 12, Ui.MUTED, false));
            }
        }

        if (game.has("preweek_context")) renderProfiles(away, home);

        Ui.gap(statistics, this, 26);
        section(statistics, "Jak powstaje prognoza?");
        String method = playoffRound.isEmpty()
                ? "Model zwycięzcy łączy ocenę Elo z profilami zagrywek ofensywy i defensywy z wcześniejszych tygodni. Punkty szacuje osobny model statystyczny. Wyniki pokazują prawdopodobieństwa i średnie, nie gwarancję przebiegu meczu."
                : "W play-offach model punktów korzysta z danych zakończonego sezonu regularnego. Szansa zwycięstwa wynika z rozkładów prognozowanych punktów obu drużyn. Elo służy jako porównanie. Wyniki nie gwarantują przebiegu meczu.";
        statistics.addView(Ui.text(this, method, 14, Ui.WHITE, false));
        Ui.gap(statistics, this, 17);
        statistics.addView(Ui.text(this, "Źródło: nflverse (CC BY 4.0)  •  Dane: " + MainActivity.snapshotDate(snapshot == null ? "" : snapshot), 11, Ui.MUTED, false));
    }

    private void rosterPanel(LinearLayout parent, RosterStatus status) {
        if (!"REG".equals(game.optString("game_type","REG"))) return;
        int amber = 0xFFFFD28B;
        Ui.gap(parent,this,10);
        LinearLayout panel = Ui.column(this);
        int pad=Ui.dp(this,12);
        panel.setPadding(pad,pad,pad,pad);
        panel.setBackground(Ui.background(Ui.PANEL,12,this));
        RosterOdds odds=new RosterOdds(game,java.time.Instant.now());
        panel.addView(Ui.text(this,status.label,16,status.attention()?amber:Ui.CYAN,true));
        if(status.attention() && Double.isFinite(odds.home))panel.addView(Ui.text(this,odds.details,15,Ui.WHITE,true));
        for(String reason:status.warnings){
            Ui.gap(panel,this,5);
            panel.addView(Ui.text(this,reason,15,Ui.WHITE,false));
        }
        for(String reason:status.info){
            Ui.gap(panel,this,5);
            panel.addView(Ui.text(this,reason,14,Ui.WHITE,false));
        }
        for(String url:status.links){
            Uri uri=httpsSource(url);
            if(uri==null)continue;
            TextView link=Ui.text(this,"Komunikat klubu  ↗  "+uri.getHost(),13,Ui.MINT,true);
            link.setMinHeight(Ui.dp(this,48));
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setOnClickListener(v -> openSource(uri));
            panel.addView(link);
        }
        if(status.checked!=null)panel.addView(Ui.text(this,
                "Odczyt raportów  ·  "+MainActivity.snapshotDate(status.checked.toString())+"  PL",12,Ui.MUTED,false));
        if(status.officialTime!=null)panel.addView(Ui.text(this,
                "Lista NFL  ·  "+MainActivity.snapshotDate(status.officialTime.toString())+"  PL",12,Ui.MUTED,false));
        else if(status.chartTime!=null)panel.addView(Ui.text(this,
                "Hierarchia QB  ·  "+MainActivity.snapshotDate(status.chartTime.toString())+"  PL",12,Ui.MUTED,false));
        if(status.stale || status.partial || status.officialTime==null){
            String hint=status.stale?"Dane mogą być nieaktualne. Odśwież przed meczem.":
                    status.partial?"Niepełne dane o składzie.":"Brak potwierdzonej listy nieaktywnych NFL.";
            panel.addView(Ui.text(this,hint,13,status.stale?amber:Ui.MUTED,false));
        }

        parent.addView(panel);
    }

    private void renderUpdates(LinearLayout content, String away, String home) {
        JSONArray updates = game.optJSONArray("intel_history");
        if (updates == null || updates.length() == 0) return;
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 15);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.outline(Ui.PANEL, Ui.SURFACE_ALT, this));
        box.addView(MatchDesign.heading(this, "Historia prognozy bazowej", 18));
        int shown = 0;
        for (int i = updates.length() - 1; i >= 0 && shown < 3; i--) {
            JSONObject r = updates.optJSONObject(i);
            if (r == null) continue;
            String key = r.optString("stage");
            String title;
            Uri link = null;
            if ("opening".equals(key)) title = "Pierwsza prognoza";
            else if ("day".equals(key)) title = "Dzień przed meczem";
            else if ("official".equals(key) && r.optJSONObject("official") != null) {
                link = httpsSource(r.optJSONObject("official").optString("url"));
                if (link == null || !"www.nfl.com".equals(link.getHost())) continue;
                title = "Listy nieaktywnych NFL";
            } else continue;
            double p = r.optDouble("prob_home");
            if (!Double.isFinite(p) || p < 0 || p > 1) continue;
            shown++;
            Ui.gap(box, this, 12);
            Ui.divider(box, this);
            Ui.gap(box, this, 9);
            box.addView(Ui.text(this, title, 15, Ui.MINT, true));
            box.addView(Ui.text(this, MainActivity.snapshotDate(r.optString("recorded_utc")) + "  •  czas polski", 12, Ui.MUTED, false));
            Ui.gap(box, this, 5);
            box.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f%%   ·   %s %.1f%%",
                    away, 100*(1-p), home, 100*p), 15, Ui.WHITE, true));
            JSONObject qb = r.optJSONObject("qb");
            if (qb != null && qb.length() > 0) {
                for (String side : new String[]{"away", "home"}) {
                    String name = qb.optString(side);
                    if (!name.isEmpty()) box.addView(Ui.text(this, ("home".equals(side) ? home : away)
                            + "  ·  QB na liście składu  " + name, 13, Ui.MUTED, false));
                }
            }
            for (String field : new String[]{"changes", "inactive_roles"}) {
                JSONArray entries = r.optJSONArray(field);
                if (entries == null) continue;
                for (int j = 0; j < entries.length() && j < 12; j++) {
                    JSONObject item = entries.optJSONObject(j);
                    if (item == null) continue;
                    String team = "home".equals(item.optString("side")) ? home : away;
                    String text = "changes".equals(field) ? item.optString("before") + " → " + item.optString("after")
                            : item.optString("name") + " na liście nieaktywnych";
                    box.addView(Ui.text(this, team + "  ·  " + item.optString("role") + "  " + text, 14, Ui.WHITE, false));
                }
            }
            double test = r.optDouble("scenario_home");
            if (Double.isFinite(test) && test >= 0 && test <= 1) {
                box.addView(Ui.text(this, String.format(MatchDesign.PL,
                        "Test wpływu QB  ·  %s %.1f%%  /  %s %.1f%%", away, 100*(1-test), home, 100*test),
                        13, Ui.CYAN, false));
            }
            if (link != null) {
                final Uri source = link;
                TextView action = Ui.text(this, "Zobacz listy na NFL.com  ↗", 14, Ui.MINT, true);
                action.setMinHeight(Ui.dp(this, 48));
                action.setGravity(Gravity.CENTER_VERTICAL);
                action.setOnClickListener(v -> openSource(source));
                box.addView(action);
            }
        }
        if (shown == 0) return;
        Ui.gap(box, this, 10);
        box.addView(Ui.text(this, "Kolejność na liście składu nie potwierdza występu. Test wpływu QB jest eksperymentalny i nie zmienia głównej prognozy.", 12, Ui.MUTED, false));
        Ui.gap(content, this, 14);
        content.addView(box);
    }

    private void renderPregameAnalysis(LinearLayout content, JSONObject analysis) {
        if (analysis == null) return;
        JSONArray sources = analysis.optJSONArray("context");
        boolean hasContext = false;
        if (sources != null) {
            for (int i = 0; i < sources.length(); i++) {
                JSONObject entry = sources.optJSONObject(i);
                if (entry == null) continue;
                String summary = optionalText(entry, "text");
                String label = optionalText(entry, "source_label");
                Uri source = httpsSource(optionalText(entry, "source_url"));
                if (summary.isEmpty() || label.isEmpty() || source == null) continue;
                if (!hasContext) {
                    Ui.gap(content, this, 20);
                    Ui.divider(content, this);
                    Ui.gap(content, this, 13);
                    section(content, "Co może zmienić obraz meczu");
                    hasContext = true;
                } else {
                    Ui.gap(content, this, 12);
                    Ui.divider(content, this);
                    Ui.gap(content, this, 12);
                }
                content.addView(Ui.text(this, summary, 14, Ui.WHITE, false));
                String time = optionalText(entry, "published_utc");
                String sourceText = label;
                if (!time.isEmpty()) sourceText += "  •  " + MainActivity.snapshotDate(time);
                TextView link = Ui.text(this, sourceText + "  ↗", 13, Ui.MINT, true);
                link.setGravity(Gravity.CENTER_VERTICAL);
                link.setMinHeight(Ui.dp(this, 48));
                link.setFocusable(true);
                link.setContentDescription("Otwórz źródło: " + sourceText);
                link.setOnClickListener(v -> openSource(source));
                content.addView(link);
            }
        }

        String watch = optionalText(analysis, "watch");
        if (!watch.isEmpty()) {
            Ui.gap(content, this, 20);
            Ui.divider(content, this);
            Ui.gap(content, this, 13);
            section(content, "Na co patrzeć");
            content.addView(Ui.text(this, watch, 14, Ui.WHITE, false));
        }
    }

    private static String optionalText(JSONObject object, String key) {
        Object value = object.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static Uri httpsSource(String value) {
        try {
            URI parsed = new URI(value);
            if ("https".equalsIgnoreCase(parsed.getScheme())
                    && parsed.getHost() != null && parsed.getRawUserInfo() == null) {
                return Uri.parse(parsed.normalize().toASCIIString()).normalizeScheme();
            }
        } catch (URISyntaxException ignored) {
        }
        return null;
    }

    private void openSource(Uri source) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, source);
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Brak aplikacji do otwarcia źródła.", Toast.LENGTH_SHORT).show();
        }
    }

    private void section(LinearLayout container, String title) {
        container.addView(MatchDesign.heading(this, title, 21));
        Ui.gap(container, this, 8);
    }

    private void metric(String label, String value) {
        LinearLayout row = Ui.row(this);
        TextView left = Ui.text(this, label, 13, Ui.MUTED, false);
        TextView right = Ui.text(this, value, 14, Ui.WHITE, true);
        right.setGravity(Gravity.END);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        statistics.addView(row);
        Ui.gap(statistics, this, 10);
        Ui.divider(statistics, this);
        Ui.gap(statistics, this, 10);
    }

    private void probabilitySource(String label, double homeChance, String away, String home) {
        statistics.addView(Ui.text(this, label.toUpperCase(MatchDesign.PL), 11, Ui.MINT, true));
        Ui.gap(statistics, this, 4);
        statistics.addView(Ui.text(this, String.format(MatchDesign.PL, "%s %.1f%%   •   %s %.1f%%",
                away, (1 - homeChance) * 100, home, homeChance * 100), 16, Ui.WHITE, true));
    }

    private void range(String club, double low, double high, int color) {
        LinearLayout row = Ui.row(this);
        TextView name = Ui.text(this, club, 17, color, true);
        TextView values = Ui.text(this, String.format(MatchDesign.PL, "%.0f–%.0f punktów", low, high), 17, Ui.WHITE, true);
        values.setGravity(Gravity.END);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(values, new LinearLayout.LayoutParams(0, -2, 1));
        statistics.addView(row);
        Ui.gap(statistics, this, 12);
    }

    private void renderProfiles(String away, String home) {
        JSONObject data = game.optJSONObject("preweek_context");
        if (data == null) return;
        Ui.gap(statistics, this, 26);
        section(statistics, "Profile z wcześniejszych tygodni");
        profile(away, data.optJSONObject("away"));
        profile(home, data.optJSONObject("home"));
        String period = MainActivity.playoffLabel(game.optString("game_type")).isEmpty()
                ? "w bieżącym sezonie przed tą kolejką"
                : "w zakończonym sezonie regularnym";
        statistics.addView(Ui.text(this, "Wskaźniki opisują zagrywki " + period + ". Udane zagranie oznacza zdobycie co najmniej 40% potrzebnych jardów na 1. próbie, 60% na 2. lub 100% na 3. i 4. To opis stylu drużyn, a nie bezpośrednie wyjaśnienie decyzji modelu.", 12, Ui.MUTED, false));
    }

    private void profile(String club, JSONObject side) {
        if (side == null) return;
        JSONObject offense = side.optJSONObject("offense");
        JSONObject defense = side.optJSONObject("defense");
        JSONObject allOff = offense == null ? null : offense.optJSONObject("all");
        JSONObject allDef = defense == null ? null : defense.optJSONObject("all");
        statistics.addView(Ui.text(this, club, 17, Ui.MINT, true));
        Ui.gap(statistics, this, 8);
        if (allOff != null && allOff.optInt("plays") >= 30) {
            int plays = allOff.optInt("plays");
            int success = allOff.optInt("successful_plays");
            int passes = allOff.optInt("pass_plays");
            metric("Udane zagrywki w ataku", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
            metric("Udział podań", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * passes / plays, plays));
        } else {
            statistics.addView(Ui.text(this, "Za mało zagrań ofensywnych z wcześniejszych tygodni.", 13, Ui.MUTED, false));
        }
        if (allDef != null && allDef.optInt("plays_faced") >= 30) {
            int plays = allDef.optInt("plays_faced");
            int success = allDef.optInt("successful_plays_allowed");
            metric("Udane zagrywki rywali", String.format(MatchDesign.PL, "%.1f%%  (n=%d)", 100.0 * success / plays, plays));
        }
        Ui.gap(statistics, this, 10);
    }
}


