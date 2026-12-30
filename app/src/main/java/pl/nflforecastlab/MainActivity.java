package pl.nflforecastlab;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private static final int GAME_DETAIL = 2;
    static final String SELECT_TAB = "select_tab";
    private static final String DEFAULT_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/forecast.json";
    private static final String PERFORMANCE_FEED = "https://raw.githubusercontent.com/marcingrien-prog/nfl-forecast-feed/main/public/performance.json";
    private static final int PERFORMANCE_TAB = 2;
    private LinearLayout content;
    private TextView status;
    private LinearLayout header;
    private LinearLayout navigation;
    private ScrollView scroll;
    private final MatchSchedule matchSchedule = new MatchSchedule();
    private JSONObject forecast;
    // The actively displayed data can still be an import while the default endpoint is refreshing.
    private boolean fromDefaultFeed = true;
    private boolean hasPrivateVotes() {
        JSONArray rows=forecast==null ? null : forecast.optJSONArray("games");
        for (int i=0;rows!=null && i<rows.length();i++) {
            JSONObject g=rows.optJSONObject(i);
            if(g!=null && g.optBoolean("private_seven")) return true;
        }
        return false;
    }

    private void loadPrivateVotes() {
        String saved = getPreferences(MODE_PRIVATE).getString(PrivateVotes.CACHE, null);
        if (forecast == null || !fromDefaultFeed || !DEFAULT_FEED.equals(
                getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED))) return;
        try {
            if (saved != null && PrivateVotes.apply(forecast, new JSONObject(saved), Instant.now()) > 0) return;
        } catch (Exception mismatch) { /* A package from another week must not affect the model. */ }
        if (!getPreferences(MODE_PRIVATE).getBoolean("ignoreBundledVotes",false)) {
            try {
                String bundled = read(getAssets().open("splot_mobile.json"));
                PrivateVotes.apply(forecast, new JSONObject(bundled), Instant.now());
            } catch (Exception absent) { /* Optional, only with a matching private batch. */ }
        }
    }

    private static final String AVAILABILITY = DEFAULT_FEED.replace("forecast.json","availability.json");

    private void mergeReports(JSONObject target, JSONObject reports) {
        JSONArray rows=target.optJSONArray("games");
        if(rows==null || reports==null)return;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            JSONObject extra=reports.optJSONObject(row.optString("game_id"));
            if(extra==null || !row.optString("game_id").equals(extra.optString("game_id")))continue;
            java.time.Instant kickoff=RosterStatus.parse(row.optString("kickoff_utc"));
            if(kickoff==null || !kickoff.equals(RosterStatus.parse(extra.optString("kickoff_utc"))))continue;
            try {row.put("availability_v1",extra);} catch(org.json.JSONException ignored){}
        }
    }

    private void prepareRound() {
        if (forecast == null) return;
        JSONArray rows = forecast.optJSONArray("games");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject g = rows.optJSONObject(i);
            if (g == null) continue;
            try {
                if (g.isNull("season")) g.put("season", forecast.optInt("season"));
                if (g.isNull("week")) g.put("week", forecast.optInt("week"));
                g.put(PointCheck.ENABLED,getPreferences(MODE_PRIVATE).getBoolean(PointCheck.ENABLED,false));
            } catch (org.json.JSONException ignored) { }
        }
    }
    private JSONObject performance;
    private final PerformancePanel performancePanel = new PerformancePanel();
    private boolean loadingPerformance;
    private JSONArray recentGames = new JSONArray();
    private JSONArray fixtures = new JSONArray();
    private Instant nextChange;
    private int selectedTab = 0;
    private int centerPage;
    private boolean cardsOpen;
    private String weekKey="",dayKey="";
    private int boardScroll;
    private String featuredId="";
    private String playoffField = "";
    private Object backAction;
    private final java.util.Set<String> expandedTopics = new java.util.HashSet<>();
    private String syncNote = "";
    private boolean loading = false;
    private long lastAttempt;
    private final android.os.Handler syncHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean foreground;
    private int retryIndex;
    private static final long[] RETRY_DELAYS={5_000L,30_000L,120_000L};
    private final Runnable retrySync=()->{
        if(!foreground||loading||isFinishing()||isDestroyed()||!retryNeeded())return;
        if(!DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url",DEFAULT_FEED)))return;
        retryIndex++;
        refreshOnline(false);
    };
    private boolean retryNeeded(){
        return syncNote.startsWith("Offline")||syncNote.startsWith("Część");
    }
    private void retryLater(){
        syncHandler.removeCallbacks(retrySync);
        if(foreground&&retryNeeded()&&retryIndex<RETRY_DELAYS.length)
            syncHandler.postDelayed(retrySync,RETRY_DELAYS[retryIndex]);
    }
    private final Runnable checkSync = new Runnable() {
        @Override public void run() {
            boolean expired = selectedTab == 0 && nextChange != null && !nextChange.isAfter(Instant.now());
            if (expired) render();
            if ((expired || android.os.SystemClock.elapsedRealtime() - lastAttempt >= 30 * 60_000L)
                    && !syncNote.equals("Z pliku · ")) refreshOnline();
            syncHandler.postDelayed(this, 60_000L);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        foreground=true;
        if(retryNeeded()&&!loading){retryIndex=0;retryLater();}
        syncHandler.post(checkSync);
    }

    @Override protected void onPause() {
        foreground=false;
        syncHandler.removeCallbacks(retrySync);
        syncHandler.removeCallbacks(checkSync);
        super.onPause();
    }

    private String updateTimes() {
        if (forecast == null) return "Brak prognoz";
        String source = forecast.optString("source_retrieved_utc");
        Instant calculated = RosterStatus.parse(source);
        Instant latest = null;
        JSONArray games = forecast.optJSONArray("games");
        for (int i = 0; games != null && i < games.length(); i++) {
            JSONObject game = games.optJSONObject(i);
            JSONObject report = game == null ? null : game.optJSONObject("availability_v1");
            if (report == null) continue;
            Instant checked = RosterStatus.parse(report.optString("checked"));
            if (checked != null && (latest == null || checked.isAfter(latest))) latest = checked;
        }
        boolean stale = calculated == null || calculated.isBefore(Instant.now().minusSeconds(36 * 3600));
        return "Prognozy · " + (calculated == null ? "brak daty" : snapshotDate(source))
                + (stale ? " · nieaktualne" : "")
                + "\nOstatnia kontrola składów · " + (latest == null ? "brak danych" : snapshotDate(latest.toString()));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try{MatchAlerts.restore(this);}catch(RuntimeException ignored){ /* Background execution restricted. */ }
        try {
            String saved = getPreferences(MODE_PRIVATE).getString("forecast_json", null);
            String initial = read(getAssets().open("initial_forecasts.json"));
            JSONObject bundled = new JSONObject(initial);
            forecast = bundled;
            if (saved != null) {
                try {
                    JSONObject cached = new JSONObject(saved);
                    Instant at = RosterStatus.parse(cached.optString("source_retrieved_utc"));
                    Instant seed = RosterStatus.parse(bundled.optString("source_retrieved_utc"));
                    boolean own = DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED));
                    if (!own || seed == null || (at!=null && !at.isBefore(seed))) {
                        forecast = cached;
                        fromDefaultFeed = own && "default".equals(getPreferences(MODE_PRIVATE)
                                .getString("forecast_origin","default"));
                    }
                } catch (Exception ignored) { /* Use the bundled data. */ }
            }
            PointCheck.clear(forecast);
            prepareRound();
            loadPrivateVotes();
            recentGames = new JSONArray(getPreferences(MODE_PRIVATE).getString("recent_games", "[]"));
        } catch (Exception ignored) { forecast = null; }
        try {
            String savedSchedule = getPreferences(MODE_PRIVATE).getString("fixtures_v2", null);
            if (savedSchedule != null) fixtures = new JSONArray(savedSchedule);
        } catch (Exception ignored) { /* Fall back to the bundled schedule. */ }
        playoffField=getPreferences(MODE_PRIVATE).getString("playoff_field_v1","");
        if (fixtures.length()==0 || playoffField.isEmpty() || recentGames.length()==0) {
            try {
                GameCalendar initial=GameCalendar.parse(read(getAssets().open("initial_schedule.csv")),
                        Instant.parse("2026-12-29T07:02:24.340621Z"));
                if(recentGames.length()==0)recentGames=initial.results;
                if (fixtures.length()==0) fixtures=initial.fixtures;
                else {
                    // Upgrade old cached schedules without changing any kickoff.
                    for(int i=0;i<fixtures.length();i++) {
                        JSONObject row=fixtures.optJSONObject(i);
                        if(row==null || row.has("stadium")) continue;
                        JSONObject venue=initial.lines.get(row.optString("game_id"));
                        if(venue!=null && GameCalendar.sameSlot(row,venue))
                            for(String name:new String[]{"location","stadium"})row.put(name,venue.optString(name));
                    }
                }
                if (playoffField.isEmpty()) playoffField=initial.playoffField;
            } catch (Exception ignored) { /* Online refresh can still recover. */ }
        }
        try {
            String cache=getPreferences(MODE_PRIVATE).getString("performance_json", null);
            performance=parsePerformance(cache==null?read(getAssets().open("first_report.json")):cache);
        } catch (Exception ignored) { performance = null; }
        if (state != null) {
            selectedTab = state.getInt(SELECT_TAB, 0);
            centerPage = state.getInt("center",0);
            cardsOpen=state.getBoolean("cards");
            weekKey=state.getString("weekKey","");
            dayKey=state.getString("dayKey","");
            boardScroll=state.getInt("boardScroll",0);
            featuredId=state.getString("featured","");
            ArrayList<String> topics = state.getStringArrayList("topics");
            if (topics != null) expandedTopics.addAll(topics);
        }
        if(state==null&&getIntent().getStringExtra("show_game")!=null)
            featuredId=getIntent().getStringExtra("show_game");
        buildShell();
        render();
        if(state!=null&&onBoard())restoreBoardScroll();
        refreshOnline();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(SELECT_TAB, selectedTab);
        out.putInt("center",centerPage);
        out.putBoolean("cards",cardsOpen);
        out.putString("weekKey",weekKey);
        out.putString("dayKey",dayKey);
        out.putInt("boardScroll",onBoard()?scroll.getScrollY():boardScroll);
        out.putString("featured",featuredId);
        out.putStringArrayList("topics", new ArrayList<>(expandedTopics));
        super.onSaveInstanceState(out);
    }

    private void buildShell() {
        LinearLayout root = Ui.column(this);
        Arena.backdrop(root);
        MatchDesign.screenPadding(this, root, 7, 0, 3);
        header=Ui.row(this);
        header.setBackgroundColor(0xff090d23);
        status = Ui.text(this, "", 13, Ui.MUTED, false);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(Ui.dp(this,6),0,0,0);
        header.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        TextView refresh = Ui.text(this, "↻", 30, Ui.MINT, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setContentDescription("Odśwież prognozy i wyniki");
        refresh.setFocusable(true);
        refresh.setOnClickListener(v -> refreshOnline());
        header.addView(refresh, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));


        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.column(this);
        content.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 20));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        navigation = Ui.row(this);
        root.addView(navigation);
        setContentView(root);
        root.requestApplyInsets();
    }

    private void showCenter(int page) {
        if(onBoard())boardScroll=scroll.getScrollY();
        boolean top=page!=centerPage;
        centerPage=page;
        render();
        if(onBoard())restoreBoardScroll();
        else if(top)scroll.scrollTo(0,0);
    }

    @Override public void onBackPressed() {
        if (centerPage>0) showCenter(centerPage>1 ? 1 : 0);
        else if(selectedTab==0&&!onBoard())returnToBoard();
        else super.onBackPressed();
    }

    private void syncBackAction() {
        if (android.os.Build.VERSION.SDK_INT<33) return;
        boolean intercept=selectedTab==0&&!onBoard();
        if (intercept && backAction==null) {
            android.window.OnBackInvokedCallback callback=this::onBackPressed;
            backAction=callback;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
        } else if (!intercept && backAction!=null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback)backAction);
            backAction=null;
        }
    }

    private boolean onBoard(){
        return selectedTab==0&&centerPage==0&&!cardsOpen&&featuredId.isEmpty();
    }

    private void restoreBoardScroll(){
        scroll.post(()->{if(onBoard())scroll.scrollTo(0,boardScroll);});
    }

    private void returnToBoard(){
        centerPage=0;
        cardsOpen=false;
        featuredId="";
        render();
        restoreBoardScroll();
    }

    private void changePeriod(String key,String day){
        weekKey=key;
        dayKey=day;
        boardScroll=0;
        render();
        scroll.scrollTo(0,0);
    }

    private void render() {
        content.removeAllViews();
        content.setPadding(0,Ui.dp(this,4),0,Ui.dp(this,20));
        nextChange=null;
        if(selectedTab==0)renderFixtures();
        else if(selectedTab==1)renderResults();
        else if(selectedTab==PERFORMANCE_TAB)
            performancePanel.render(this,content,RecentSettlement.merge(performance,recentGames,Instant.now()),header,this::render);
        else renderInformation();
        syncBackAction();
        renderNavigation();
        if(!loading)status.setText(syncNote+updateTimes());
    }

    private void renderNavigation() {
        MatchDesign.fillTabs(this, navigation, selectedTab, tab -> {
            if(tab==0&&selectedTab==0&&!onBoard())returnToBoard();
            else if(tab==selectedTab)scroll.smoothScrollTo(0,0);
            else selectTab(tab);
        });
    }

    private void selectTab(int tab) {
        if(tab<0||tab>3)return;
        if(tab==selectedTab){
            if(tab==0&&!onBoard())returnToBoard();
            return;
        }
        if(onBoard())boardScroll=scroll.getScrollY();
        centerPage=0;
        cardsOpen=false;
        featuredId="";
        selectedTab=tab;
        render();
        if(onBoard())restoreBoardScroll();
        else scroll.scrollTo(0,0);
    }

    private boolean usesDefaultSchedule() {
        return fromDefaultFeed && DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED))
                && !"Z pliku · ".equals(syncNote);
    }

    private GameCalendar.Round currentRound(Instant now) {
        return GameCalendar.select(forecast, usesDefaultSchedule() ? fixtures : new JSONArray(),
                recentGames, now);
    }

    private void renderFixtures(){
        KickoffAgenda agenda=new KickoffAgenda(currentRound(Instant.now()),forecast);
        nextChange=agenda.nextChange;
        KickoffAgenda.Week week=agenda.select(weekKey,featuredId);
        if(week==null||!week.key.equals(weekKey)){
            weekKey=week==null?"":week.key;
            dayKey="";
            boardScroll=0;
        }
        LocalDate day=week==null?null:week.validDay(dayKey);
        if(day==null)dayKey="";
        if(centerPage>0){
            new RoundCenter(this,content,this::showCenter).render(centerPage,
                    week==null?java.util.Collections.emptyList():week.ready,
                    this::openGame,playoffField,week==null?(forecast==null?0:forecast.optInt("season")):week.season);
            return;
        }
        if(cardsOpen&&week!=null&&!week.ready.isEmpty()){
            new LeaguePanels(this,content).cover(7,"NFL  PROGNOZY  GPT","PROGNOZY","Cała kolejka   /   czas polski",103);
            matchSchedule.render(this,content,forecast,week.ready,week.waiting,this::openGame,this::render,header,()->showCenter(1));
            return;
        }
        cardsOpen=false;
        if(!featuredId.isEmpty()&&week!=null&&feature(week,day))return;
        // A selected fixture may have started, moved, or been removed during an update.
        featuredId="";
        String sync=syncNote.startsWith("Offline")?"Offline":loading?"Odświeżanie…":
                syncNote.startsWith("Część")?"Z pamięci":syncNote.startsWith("Z pliku")?"Z pliku":"Odśwież";
        new FixtureBoard(this,content,agenda,week,day).render(
            key->changePeriod(key,""),key->changePeriod(weekKey,key),
            game->{
                boardScroll=scroll.getScrollY();
                featuredId=game.optString("game_id");
                render();scroll.scrollTo(0,0);
            },
            ()->{
                boardScroll=scroll.getScrollY();
                cardsOpen=true;
                render();scroll.scrollTo(0,0);
            },()->showCenter(1),sync,()->{refreshOnline();render();});
    }

    private boolean feature(KickoffAgenda.Week week,LocalDate day){
        java.util.List<JSONObject> games=week.gamesOn(day);
        int n=games.size();
        for(int i=0;i<n;i++){
            JSONObject game=games.get(i);
            if(!game.optString("game_id").equals(featuredId))continue;
            final int index=i;
            Runnable analysis=week.ready.contains(game)
                    ?()->openGame(game,Reliability.rank(game,week.ready),week.ready.size()):null;
            content.setPadding(0,0,0,0);
            new Broadcast(this).home(content,game,index,n,delta->{
                featuredId=games.get((index+delta+n)%n).optString("game_id");
                render();
            },this::returnToBoard,()->showCenter(1),analysis,
                loading?"  ·  ↻":syncNote.startsWith("Offline")?"   ·   offline":syncNote.startsWith("Część")?"  ·  z pamięci":"",usesDefaultSchedule());
            return true;
        }
        return false;
    }

    public static String playoffLabel(String type) {
        if ("WC".equals(type)) return "Dzika karta";
        if ("DIV".equals(type)) return "Runda dywizyjna";
        if ("CON".equals(type)) return "Finał konferencji";
        if ("SB".equals(type)) return "Super Bowl";
        return "";
    }

    private void openGame(JSONObject game, int rank, int total) {
        Instant cutoff = GameCalendar.expiry(game);
        if (cutoff == null || !Instant.now().isBefore(cutoff)) { render(); return; }
        Intent intent = new Intent(this, GameDetailActivity.class);
        JSONObject detail;
        try {
            detail = new JSONObject(game.toString());
            if (usesDefaultSchedule()) {
                for(int i=0;i<fixtures.length();i++) {
                    JSONObject slot=fixtures.optJSONObject(i);
                    if (slot==null || !slot.optString("game_id").equals(game.optString("game_id"))
                            || !GameCalendar.sameSlot(game,slot)) continue;
                    for(String name:new String[]{"stadium","location","game_type"})
                        if(slot.has(name))detail.put(name,slot.get(name));
                    break;
                }
            }
            if (!detail.has("season")) detail.put("season", forecast.optInt("season"));
            if (!detail.has("week")) detail.put("week", forecast.optInt("week"));
        } catch (Exception ignored) { detail = game; }
        intent.putExtra("game", detail.toString());
        intent.putExtra("default_source",usesDefaultSchedule());
        if (rank > 0) {
            intent.putExtra("rank", rank);
            intent.putExtra("rankTotal", total);
        }
        intent.putExtra("snapshot", forecast.optString("source_retrieved_utc"));
        startActivityForResult(intent, GAME_DETAIL);
    }

    private void renderResults() {
        LeaguePanels panels=new LeaguePanels(this,content);
        Broadcast ui=new Broadcast(this);
        String previousDay=null;
        boolean lead=true;
        for(int i=0;i<Math.min(32,recentGames.length());i++){
            JSONObject row=recentGames.optJSONObject(i);
            if(row==null)continue;
            LocalDate local=MatchDesign.day(row);
            String day=local==null?row.optString("gameday"):local.toString();
            if(!lead&&!day.equals(previousDay)){
                previousDay=day;
                ui.title(content,gameDate(day));
            }
            panels.result(row,gameDate(day),lead,()->openReview(row));
            if(lead)content.addView(header);
            lead=false;
        }
        if(lead){
            panels.cover(9,"NFL  PROGNOZY  GPT","WYNIKI","Ostatnie spotkania",148);
            content.addView(header);
            ui.note(content,"Wyniki pojawią się po synchronizacji.",Ui.MUTED);
        }
    }

    private void openReview(JSONObject result){
        Intent intent=new Intent(this,GameDetailActivity.class);
        intent.putExtra("game",result.toString());
        intent.putExtra("review",true);
        JSONArray games=performance==null?null:performance.optJSONArray("games");
        for(int i=0;games!=null&&i<games.length();i++){
            JSONObject row=games.optJSONObject(i);
            if(row!=null && result.optString("game_id").equals(row.optString("game_id"))){
                intent.putExtra("official",row.toString());break;
            }
        }
        startActivityForResult(intent,GAME_DETAIL);
    }

    private void renderInformation() {
        Instant now=Instant.now();
        GameCalendar.Round round=currentRound(now);
        RoundHealth health=new RoundHealth(round.ready,now);
        int ready=round.ready.size(),all=ready+round.waiting.size();
        Broadcast ui=new Broadcast(this);
        LeaguePanels panels=new LeaguePanels(this,content);
        panels.cover(5,"NFL  PROGNOZY  GPT","INFO","Ustawienia i przewodnik",143);
        panels.stats(new String[]{"PROGNOZY","SKŁADY","SPLOT"},
                new String[]{coverage(ready,all),coverage(health.reports,health.regular),coverage(health.voted,health.eligible)},
                new int[]{Broadcast.GOLD,Broadcast.ICE,Broadcast.WHITE});
        content.addView(header);
        ui.title(content,"Ustawienia");
        TextView layout = dataAction("Widok terminarza  ·  "
                + (MatchSchedule.compact(this) ? "Lista kompaktowa" : "Karty z kaskami") + "  ▾");
        layout.setOnClickListener(v -> MatchSchedule.chooseLayout(this, this::render));
        content.addView(layout);
        Ui.divider(content,this);
        boolean comparison=getPreferences(MODE_PRIVATE).getBoolean(PointCheck.ENABLED,false);
        TextView mode=dataAction("Korekta punktowa  ·  "+(comparison?"Włączona":"Wyłączona"));
        mode.setTextColor(comparison ? Ui.CYAN : Ui.MINT);
        mode.setOnClickListener(v -> {
            String message="Dla meczów poniżej 65% porównujemy prognozę punktów z rynkową linią z terminarza nflverse. "+
                    "Test może zmienić szanse i typ, także bez głosów SPLOT. Bez linii zostaje zwykła prognoza.\n\n"+
                    "To eksperyment. Oba warianty porównujemy na tych samych meczach na telefonie.";
            new android.app.AlertDialog.Builder(this).setTitle("Korekta punktowa").setMessage(message)
                .setNegativeButton("Anuluj",null)
                .setPositiveButton(comparison?"Wyłącz":"Włącz test",(dialog,which)->{
                    getPreferences(MODE_PRIVATE).edit().putBoolean(PointCheck.ENABLED,!comparison).apply();
                    prepareRound();
                    render();
                    if(!loading && DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url",DEFAULT_FEED))
                            && !syncNote.equals("Z pliku · "))refreshOnline();
                }).show();
        });
        content.addView(mode);
        Ui.gap(content,this,8);
        ui.title(content,"Przewodnik");
        infoLine("Jak czytać typ i procenty?",
                "Typ wskazuje drużynę wybraną przez aplikację. Procenty pokazują szanse według Elo i modelu sytuacyjnego po ewentualnej korekcie składu.\n\n"
                + "Jeśli faworyt ma mniej niż 65% w sezonie zasadniczym, o typie decyduje większość z siedmiu głosów SPLOT, o ile dostępne są wszystkie. Typ może wtedy wskazać drużynę z niższym procentem. Głosy nie zmieniają szans. Punkty prognozuje model Ridge.\n\nOpcjonalna korekta punktowa działa również bez głosów SPLOT. Wtedy typ pozostaje zgodny z wyższym procentem. Linia rynkowa z terminarza może przesunąć szanse do 10 pkt proc., maksymalnie do 64,9%. Typ zmienia się tylko wtedy, gdy szanse po korekcie, prognoza punktowa i linia wskazują tę samą stronę, a linia wskazuje większą przewagę od naszej prognozy punktów.");
        infoLine("Kiedy skład zmienia szanse?",
                "Od 5. kolejki sezonu zasadniczego raporty obu stron mogą przesunąć szanse do 5 pkt proc. Raport wygasa po 24 godzinach.\n\n"
                + "Liczy się potwierdzony brak rozgrywającego z największą liczbą akcji w poprzednim meczu, co najmniej dwóch regularnych graczy linii ofensywnej lub dwóch regularnych obrońców. Po każdej stronie uwzględniamy największy wpływ. Regularny gracz ma medianę udziału co najmniej 60% w ostatnich czterech meczach.\n\n"
                + "Sama zmiana na liście rozgrywających (QB) nie wystarcza do korekty. Brak alertu nie potwierdza pełnego składu.");
        infoLine("Jak liczymy skuteczność?",
                "Baza pokazuje prognozę sprzed kolejki. Pierwszy i ostatni typ pochodzą z synchronizacji telefonu przed meczem. W sekcji błędów można porównać obie reguły na tych samych meczach z kompletem danych. Remisy pomijamy w trafności.");
        infoLine("Skąd pochodzą dane?",
                "Dane meczowe pochodzą z nflverse (CC BY 4.0). Składy sprawdzamy w nflverse, NFL i wybranych komunikatach klubów. Zawodnicy i kaski to ilustracje dostępne offline. Stroje reprezentują drużyny, a ich wybór nie potwierdza stroju ani składu na dany mecz.");
        infoLine("Co zostaje na telefonie?",
                "Ostatnio pobrany plik prognoz i zapisane logotypy są dostępne offline. Pierwszą i ostatnią prognozę z domyślnego źródła oraz porównanie trybu testowego zapisujemy tylko na tym urządzeniu. W ostatniej kolejce 2026 sprawdzamy osobno korektę ryzyka bez wpływu na widoczne szanse.");
        Ui.gap(content, this, 14);
        ui.title(content,"Źródło prognoz");
        Ui.gap(content, this, 6);
        content.addView(Ui.text(this, "Pakiet SPLOT uzupełnia tylko głosy dla tej samej kolejki i godziny. Po odświeżeniu pozostaje na telefonie.", 14, Ui.MUTED, false));
        TextView importButton = dataAction("Wczytaj prognozę lub pakiet SPLOT");
        importButton.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, PICK_FILE);
        });
        content.addView(importButton);
        if (getPreferences(MODE_PRIVATE).contains(PrivateVotes.CACHE) || hasPrivateVotes()) {
            TextView clear = dataAction("Odłącz głosy SPLOT");
            clear.setOnClickListener(v -> {
                getPreferences(MODE_PRIVATE).edit().remove(PrivateVotes.CACHE).putBoolean("ignoreBundledVotes",true).apply();
                PrivateVotes.clear(forecast);
                render();
            });
            content.addView(clear);
        }
        Ui.divider(content, this);
        TextView endpointButton = dataAction("Zmień adres źródła");
        endpointButton.setOnClickListener(v -> editEndpoint());
        content.addView(endpointButton);
    }

    private String coverage(int count,int total){
        return total==0?"—":count+" / "+total;
    }

    private TextView dataAction(String text) {
        TextView button=Ui.text(this,text,17,Ui.MINT,true);
        button.getPaint().setTextSkewX(-.11f);
        button.setPadding(Ui.dp(this,14),Ui.dp(this,6),Ui.dp(this,10),Ui.dp(this,6));
        button.setBackgroundColor(Ui.PANEL);
        button.setMinHeight(Ui.dp(this, 48));
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setFocusable(true);
        return button;
    }

    private void infoLine(String title, String value) {
        LinearLayout card = Ui.column(this);
        card.setBackgroundColor(Ui.PANEL);
        int pad = Ui.dp(this, 14);
        card.setPadding(pad, 0, pad, 0);
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(Ui.dp(this, 54));
        row.setFocusable(true);
        TextView label = Ui.text(this, title, 17, Ui.WHITE, true);
        label.getPaint().setTextSkewX(-.11f);
        label.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        TextView indicator = Ui.text(this, "", 22, Ui.MINT, false);
        indicator.setGravity(Gravity.END);
        row.addView(indicator, new LinearLayout.LayoutParams(Ui.dp(this, 32), -2));
        card.addView(row);
        TextView answer = Ui.text(this, value, 15, Ui.WHITE, false);
        answer.setLineSpacing(0, 1.12f);
        answer.setPadding(0, 0, 0, pad);
        card.addView(answer);
        Runnable update = () -> {
            boolean open = expandedTopics.contains(title);
            indicator.setText(open ? "−" : "+");
            answer.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
            row.setContentDescription(title + (open ? " Zwiń" : " Rozwiń"));
        };
        row.setOnClickListener(v -> {
            if (!expandedTopics.add(title)) expandedTopics.remove(title);
            update.run();
        });
        update.run();
        content.addView(card);
        Ui.divider(content,this);
    }

    private void editEndpoint() {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED));
        new android.app.AlertDialog.Builder(this).setTitle("Adres prognoz HTTPS")
                .setView(field).setNegativeButton("Anuluj", null)
                .setPositiveButton("Zapisz", (dialog, which) -> {
                    String value = field.getText().toString().trim();
                    if (!value.startsWith("https://")) { status.setText("Adres musi zaczynać się od HTTPS"); return; }
                    getPreferences(MODE_PRIVATE).edit().putString("forecast_url", value).apply();
                    refreshOnline();
                }).show();
    }

    private void refreshOnline() {refreshOnline(true);}
    private void refreshOnline(boolean fresh) {
        if (loading) return;
        syncHandler.removeCallbacks(retrySync);
        if(fresh)retryIndex=0;
        refreshPerformance();
        lastAttempt = android.os.SystemClock.elapsedRealtime();
        loading = true;
        if(fresh)status.setText("Odświeżanie…");
        final String endpoint = getPreferences(MODE_PRIVATE).getString("forecast_url", DEFAULT_FEED);
        new Thread(() -> {
            boolean forecastOk = false;
            boolean resultsOk = false;
            boolean reportsOk = true;
            GameCalendar schedule = null;
            try {
                String csv = download("https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv");
                GameCalendar nextSchedule = GameCalendar.parse(csv, Instant.now());
                if (nextSchedule.results.length() == 0) throw new Exception("Niepełny terminarz");
                schedule = nextSchedule;
                JSONArray calendarRows = nextSchedule.snapshot();
                resultsOk = true;
                getPreferences(MODE_PRIVATE).edit()
                        .putString("recent_games", nextSchedule.results.toString())
                        .putString("fixtures_v2", calendarRows.toString())
                        .putString("playoff_field_v1",nextSchedule.playoffField).apply();
                runOnUiThread(() -> {
                    recentGames = nextSchedule.results;
                    fixtures = calendarRows;
                    playoffField=nextSchedule.playoffField;
                    render();
                });
            } catch (Exception ignored) { }
            try {
                if (!endpoint.startsWith("https://")) throw new Exception("Adres prognoz musi używać HTTPS");
                String json = download(endpoint);
                JSONObject next = new JSONObject(json);
                if (next.optInt("schema_version", 0) < 1 || next.optInt("schema_version", 0) > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy plik prognoz");
                PointCheck.clear(next);
                JSONObject reports=null;
                if(DEFAULT_FEED.equals(endpoint)){
                    try {
                        reports=new JSONObject(download(AVAILABILITY));
                        getPreferences(MODE_PRIVATE).edit().putString("last_reports",reports.toString()).apply();
                    } catch(Exception unavailable){
                        reportsOk = false;
                        try { reports=new JSONObject(getPreferences(MODE_PRIVATE).getString("last_reports","{}")); }
                        catch(Exception ignored){}
                    }
                    mergeReports(next,reports);
                    json=next.toString();
                    if(schedule != null) PointCheck.attach(next, schedule.lines, Instant.now());
                }
                forecastOk = true;
                getPreferences(MODE_PRIVATE).edit().putString("forecast_json", json)
                        .putString("forecast_origin",DEFAULT_FEED.equals(endpoint)?"default":"custom").apply();
                runOnUiThread(() -> {
                    forecast = next;
                    fromDefaultFeed = DEFAULT_FEED.equals(endpoint);
                    prepareRound();
                    if (DEFAULT_FEED.equals(endpoint)) {
                        loadPrivateVotes();
                        ForecastLog.capture(this, forecast, fixtures, recentGames);
                    }
                    render();
                });
            } catch (Exception ignored) { }
            final boolean allOk = forecastOk && resultsOk && reportsOk;
            final boolean anyOk = forecastOk || resultsOk;
            runOnUiThread(() -> {
                loading = false;
                // Keep the active touch target and scroll position during a failed retry.
                if(!fresh&&!anyOk&&syncNote.startsWith("Offline")){
                    retryLater();
                    return;
                }
                syncNote = allOk ? "" : anyOk ? "Część danych z pamięci\n" : "Offline\n";
                if(!allOk&&DEFAULT_FEED.equals(endpoint))retryLater();
                render();
            });
        }).start();
    }

    private static JSONObject parsePerformance(String json) throws Exception {
        JSONObject report = new JSONObject(json);
        if (report.optInt("schema_version") != 1 || report.optJSONArray("games") == null
                || report.optJSONObject("summary") == null || report.optJSONObject("seasons") == null) {
            throw new Exception("Nieprawidłowy raport skuteczności");
        }
        return report;
    }

    private void refreshPerformance() {
        if (loadingPerformance) return;
        loadingPerformance = true;
        new Thread(() -> {
            JSONObject fresh;
            try {
                String json = download(PERFORMANCE_FEED);
                fresh = parsePerformance(json);
                getPreferences(MODE_PRIVATE).edit().putString("performance_json", json).apply();
            } catch (Exception ignored) {
                fresh = null;
            }
            JSONObject report = fresh;
            runOnUiThread(() -> {
                loadingPerformance = false;
                if (report != null) {
                    performance = report;
                    if (selectedTab == PERFORMANCE_TAB && !isFinishing() && !isDestroyed()) render();
                }
            });
            try { StudioData.update(this,download(StudioData.URL+"studio.json")); }
            catch(Exception ignored){ /* Retain the last usable diagnostics. */ }
        }).start();
    }

    private String download(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setUseCaches(false);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "NFLForecastLab/0.13.0");
        try {
            if (conn.getResponseCode() != 200) throw new Exception("HTTP " + conn.getResponseCode());
            return read(conn.getInputStream());
        } finally { conn.disconnect(); }
    }

    private String read(InputStream input) throws Exception {
        try (InputStream stream = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (out.size() + count > 16 * 1024 * 1024) throw new Exception("Plik przekracza 16 MB");
                out.write(buffer, 0, count);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == GAME_DETAIL) {
            selectTab(data.getIntExtra(SELECT_TAB, -1));
            return;
        }
        if (requestCode != PICK_FILE) return;
        if (loading) { status.setText("Poczekaj na zakończenie synchronizacji"); return; }
        Uri uri=data.getData();
        loading=true;
        status.setText("Wczytywanie pliku…");
        new Thread(() -> {
            try {
                JSONObject next = new JSONObject(read(getContentResolver().openInputStream(uri)));
                runOnUiThread(() -> { loading=false; if (!isDestroyed()) importFile(next); });
            } catch (Exception e) {
                runOnUiThread(() -> { loading=false; status.setText("Nie udało się odczytać pliku JSON."); });
            }
        }).start();
    }

    private void importFile(JSONObject next) {
        try {
            if (PrivateVotes.KIND.equals(next.optString("kind"))) {
                if (!fromDefaultFeed || !DEFAULT_FEED.equals(getPreferences(MODE_PRIVATE).getString("forecast_url",DEFAULT_FEED))
                        || syncNote.equals("Z pliku · ")) throw new Exception("Najpierw odśwież domyślne prognozy");
                if (forecast == null) throw new Exception("Brak prognozy");
                JSONObject candidate = new JSONObject(forecast.toString());
                PrivateVotes.clear(candidate);
                int added = PrivateVotes.apply(candidate,next,Instant.now());
                if (added == 0) throw new Exception("Brak nowych głosów przed meczem");
                getPreferences(MODE_PRIVATE).edit().putString(PrivateVotes.CACHE,next.toString()).apply();
                forecast = candidate;
                if ("default".equals(getPreferences(MODE_PRIVATE).getString("forecast_origin","")))
                    ForecastLog.capture(this,forecast,fixtures,recentGames);
                selectTab(0);
                android.widget.Toast.makeText(this, "Wczytano głosy SPLOT · "+added, android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            if (next.optInt("schema_version") < 1 || next.optInt("schema_version") > 2 || next.optJSONArray("games") == null) throw new Exception("Nieprawidłowy format");
            PointCheck.clear(next);
            forecast = next;
            fromDefaultFeed = false;
            prepareRound();
            JSONObject imported=PrivateVotes.fromImport(next,Instant.now());
            if (imported!=null) getPreferences(MODE_PRIVATE).edit().putString(PrivateVotes.CACHE,imported.toString()).apply();
            getPreferences(MODE_PRIVATE).edit().putString("forecast_json", next.toString()).putString("forecast_origin","file").apply();
            selectedTab = 0;
            weekKey=dayKey=featuredId="";
            boardScroll=0;
            cardsOpen=false;
            syncNote = "Z pliku · ";
            render();
            scroll.scrollTo(0, 0);
        } catch (Exception e) { status.setText("Błąd importu: " + e.getMessage()); }
    }

    static String gameDate(String iso) {
        try {
            LocalDate date = LocalDate.parse(iso);
            return date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", new Locale("pl", "PL")));
        } catch (Exception ignored) { return iso; }
    }

    static String snapshotDate(String iso) {
        try {
            Instant instant = Instant.parse(iso);
            return DateTimeFormatter.ofPattern("d MMM, HH:mm", new Locale("pl", "PL")).withZone(ZoneId.of("Europe/Warsaw")).format(instant);
        } catch (Exception ignored) { return "nieznanej daty"; }
    }
}
