package pl.nflforecastlab;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.IntConsumer;
import org.json.JSONObject;

/** Kept separate from the fixtures: no extra panels in the schedule. */
final class RoundCenter {
    private static final String[] STAGES={"Dzika karta","Dywizje","Finały","Super Bowl"};
    private final Activity a;
    private final LinearLayout box;
    private final IntConsumer navigate;
    private final SharedPreferences store;

    RoundCenter(Activity a, LinearLayout box, IntConsumer navigate) {
        this.a=a;
        this.box=box;
        this.navigate=navigate;
        store=a.getPreferences(Activity.MODE_PRIVATE);
    }

    private LinearLayout.LayoutParams cell(int dp) {
        return new LinearLayout.LayoutParams(0,Ui.dp(a,dp),1);
    }

    private TextView button(String title,boolean active, Runnable action) {
        TextView v=Ui.text(a,title,16,active ? Blitz.GOLD : Ui.WHITE,true);
        v.setGravity(Gravity.CENTER);
        v.getPaint().setTextSkewX(-.12f);
        v.setSelected(active);
        v.setFocusable(true);
        v.setMinHeight(Ui.dp(a,48));
        if(active)v.setBackground(Arena.underline(a));
        v.setOnClickListener(t -> action.run());
        return Blitz.fit(v,10,16,0);
    }

    void render(int page,List<JSONObject> schedule,MatchSchedule.OpenGame open,String field,int season) {
        LinearLayout tabs=Ui.row(a);
        TextView back=button("‹  Mecze",false,()->navigate.accept(0));
        back.setTextColor(Ui.CYAN);
        tabs.addView(back,cell(48));
        tabs.addView(button("Strefa kolejki",page==1,()->navigate.accept(1)),cell(48));
        tabs.addView(button("Play-off",page>=2,()->navigate.accept(2)),cell(48));
        box.addView(tabs);
        Ui.gap(box,a,10);
        if(page==1) preview(schedule,open);
        else bracket(field,season,page-2);
    }

    private void preview(List<JSONObject> schedule, MatchSchedule.OpenGame open) {
        RoundInsights info=new RoundInsights(schedule);
        if(info.spotlight==null) {
            Blitz.center(a,box,"Po publikacji kolejnych prognoz zobaczysz tu mecz tygodnia i radar niespodzianek.",Ui.MUTED);
            return;
        }
        JSONObject g=info.spotlight.game;
        String away=g.optString("away_team"),home=g.optString("home_team");
        Broadcast ui=new Broadcast(a);
        double p=info.spotlight.home;
        SevenPick pick=SevenPick.of(g);
        Broadcast.Stage f=ui.new Stage(1).matchup(away,home);
        f.text("MECZ TYGODNIA",24,Blitz.GOLD,.04,0,.92,.13);
        f.text(MatchDesign.dateLine(g),16,Ui.WHITE,.06,.12,.88,.093);
        f.text("VS",32,Blitz.GOLD,.39,.39,.22,.21).setBackground(ui.slash(0xdf04071a));
        f.text(ui.team(away),28,Broadcast.ICE,0,.688,.49,.149);
        f.text(ui.team(home),28,Broadcast.PEACH,.51,.688,.49,.149);
        f.text(Blitz.pct(1-p),26,away.equals(pick.winner)?Blitz.GOLD:Ui.WHITE,0,.825,.49,.13);
        f.text(Blitz.pct(p),26,home.equals(pick.winner)?Blitz.GOLD:Ui.WHITE,.51,.825,.49,.13);
        f.at(ui.share(p),.03,.96,.94,.03);
        f.setOnClickListener(v->open.open(g,0,0));
        box.addView(f,new LinearLayout.LayoutParams(-1,ui.dp(235)));
        ui.line(box,"Najmniejsza różnica szans w kolejce",16,Ui.MUTED,32);
        ui.cta(box,"Zobacz analizę",()->open.open(g,0,0));
        ui.title(box,"Radar niespodzianek");
        if(info.radar.isEmpty()) {
            box.addView(Ui.text(a,"Brak rozbieżnych wskazań i meczów z szansami faworyta do 55%.",15,Ui.MUTED,false));
            return;
        }
        for(RoundInsights.Entry entry:info.radar) {
            JSONObject match=entry.game;
            String left=match.optString("away_team"),right=match.optString("home_team");
            LinearLayout item=Ui.row(a);
            item.setBackground(Ui.background(Ui.PANEL,4,a));
            int pad=Ui.dp(a,7);
            item.setPadding(pad,pad,pad,pad);
            int size=Ui.dp(a,44);
            item.addView(Blitz.helmet(a,left,true,44),new LinearLayout.LayoutParams(size,size));
            LinearLayout text=Ui.column(a);
            TextView game=Blitz.title(a,left+"  "+Blitz.pct(1-entry.home)+"   –   "+Blitz.pct(entry.home)+"  "+right,15,Ui.WHITE);
            text.addView(Blitz.fit(game,9,16,0),new LinearLayout.LayoutParams(-1,Ui.dp(a,26)));
            TextView why=Ui.text(a,entry.warning,14,entry.priority<3 ? Blitz.GOLD : Ui.CYAN,false);
            why.setGravity(Gravity.CENTER);
            text.addView(why);
            item.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            item.addView(Blitz.helmet(a,right,false,44),new LinearLayout.LayoutParams(size,size));
            item.setFocusable(true);
            item.setContentDescription(MatchDesign.teamName(left)+" – "+MatchDesign.teamName(right)+". "+entry.warning+". Otwórz analizę");
            item.setOnClickListener(v->open.open(match,0,0));
            box.addView(item);
            Ui.gap(box,a,7);
        }
        box.addView(Ui.text(a,"Radar wyróżnia rozbieżne wskazania oraz wyrównane mecze. Procenty pokazują szanse według modelu.",14,Ui.MUTED,false));
    }

    private void bracket(String field,int season,int stage) {
        Playoff pool;
        String key="bracket_v1/"+season;
        try {
            pool=new Playoff(field,store.getString(key,""));
            if(pool.season!=season)throw new IllegalArgumentException();
        } catch(IllegalArgumentException ex) {
            Blitz.center(a,box,"Czekamy na wyniki wszystkich drużyn w tym sezonie. Odśwież terminarz, aby pobrać dane.",Ui.MUTED);
            return;
        }
        int unlocked=pool.completed();
        int current=Math.min(stage,unlocked);
        Broadcast ui=new Broadcast(a);
        Broadcast.Stage header=ui.new Stage(8);
        header.text("DROGA DO SUPER BOWL",20,Ui.WHITE,.005,.02,.65,.49);
        header.text(pool.picks.size()+" / 13",21,Blitz.GOLD,.735,.02,.254,.49);
        header.text("Symulacja  ·  "+season+"  ·  "+pool.count+" meczów sezonu",15,Broadcast.ICE,.01,.49,.69,.45);
        box.addView(header,new LinearLayout.LayoutParams(-1,ui.dp(56)));
        LinearLayout steps=Ui.row(a);
        for(int i=0;i<4;i++) {
            int target=i;
            TextView step=button(STAGES[i],i==current,()->navigate.accept(2+target));
            if(i>unlocked) {
                step.setTextColor(Ui.MUTED);
                step.setEnabled(false);
            }
            steps.addView(step,cell(48));
        }
        box.addView(steps);
        if(current<3) {
            for(int conf=0;conf<2;conf++) {
                String note=current==0 ? "Wolny los dla "+pool.seeds.get(7*conf) : "";
                LinearLayout label=Ui.row(a);
                label.addView(Blitz.title(a,Playoff.CONFERENCES[conf],17,conf==0?0xffff8494:Ui.CYAN));
                TextView bye=Ui.text(a,note,14,Ui.MUTED,false);
                bye.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
                label.addView(bye,cell(32));
                box.addView(label);
                for(Playoff.Pair pair:pool.games)
                    if(pair.stage==current && pair.conf==conf) pairing(field,key,pool,pair);
            }
        } else {
            Ui.gap(box,a,14);
            Blitz.center(a,box,"Mistrz AFC  –  Mistrz NFC",Ui.MUTED);
            for(Playoff.Pair pair:pool.games) if(pair.stage==3) {
                pairing(field,key,pool,pair);
                if(!pair.winner.isEmpty()) {
                    Ui.gap(box,a,14);
                    Broadcast.Stage big=ui.new Stage(2).matchup(null,pair.winner);
                    big.text("Twój mistrz Super Bowl",18,Blitz.GOLD,0,.22,.58,.21);
                    big.text(ui.team(pair.winner),33,Ui.WHITE,0,.426,.58,.33);
                    box.addView(big,new LinearLayout.LayoutParams(-1,ui.dp(174)));
                }
            }
        }
        if(current<3 && current<unlocked) {
            TextView next=button("Dalej   ·   "+STAGES[current+1]+"   ›",false,()->navigate.accept(3+current));
            next.setBackground(Arena.gold(a));
            next.setTextColor(Blitz.DARK);
            box.addView(next,new LinearLayout.LayoutParams(-1,Ui.dp(a,48)));
        } else if(unlocked<4) {
            Blitz.center(a,box,"Dotknij kasku, aby wybrać zwycięzcę.",Ui.WHITE);
        }
        Ui.gap(box,a,10);
        box.addView(Ui.text(a,"Przewidywane rozstawienie według odsetka zwycięstw. Liderzy dywizji zajmują miejsca 1–4. Remis liczy się za pół wygranej. Przy równym bilansie decyduje skrót klubu. Oficjalne pary znajdziesz w terminarzu po ich ogłoszeniu.",14,Ui.MUTED,false));
        if(!pool.picks.isEmpty()) box.addView(button("Wyczyść moje wybory",false,()->new AlertDialog.Builder(a)
                .setMessage("Usunąć wszystkie wybory w tej symulacji?")
                .setNegativeButton("Anuluj",null).setPositiveButton("Wyczyść",(d,i)->{
                    store.edit().remove(key).apply();
                    navigate.accept(2);
                }).show()));
    }

    private void pairing(String field,String key,Playoff pool,Playoff.Pair pair) {
        LinearLayout row=Ui.row(a);
        for(String code:new String[]{pair.a,pair.b}) {
            boolean left=code.equals(pair.a), won=code.equals(pair.winner);
            LinearLayout tile=Ui.row(a);
            tile.setBackground(won ? Ui.background(0xff42351d,6,a) : Ui.background(Ui.PANEL,6,a));
            String label="#"+pool.rank(code)+"  "+code+(won?"  ✓":"");
            TextView name=Blitz.title(a,label,16,won?Blitz.GOLD:Ui.WHITE);
            int w=Ui.dp(a,56);
            LinearLayout.LayoutParams h=new LinearLayout.LayoutParams(w,Ui.dp(a,46));
            if(left)tile.addView(Blitz.helmet(a,code,true,56),h);
            tile.addView(Blitz.fit(name,9,16,0),cell(42));
            if(!left)tile.addView(Blitz.helmet(a,code,false,56),h);
            tile.setFocusable(true);
            tile.setSelected(won);
            tile.setContentDescription((won?"Cofnij wybór ":"Wybierz ")+code);
            tile.setOnClickListener(v->{
                Playoff revised=new Playoff(field,pool.chosen(pair,code));
                store.edit().putString(key,revised.save()).apply();
                navigate.accept(2+pair.stage);
            });
            row.addView(tile,cell(49));
            if(left)row.addView(Ui.text(a,"   –   ",13,Ui.MUTED,true));
        }
        box.addView(row);
        Ui.gap(box,a,5);
    }
}
