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
        LinearLayout hero=Ui.column(a);
        hero.setBackground(Ui.outline(0xea061622,Blitz.GOLD,a));
        hero.setPadding(Ui.dp(a,2),Ui.dp(a,8),Ui.dp(a,2),Ui.dp(a,4));
        hero.addView(Blitz.title(a,"Mecz tygodnia",22,Blitz.GOLD));
        Blitz.center(a,hero,MatchDesign.dateLine(g),Ui.WHITE);
        Ui.gap(hero,a,6);
        LinearLayout pitch=Blitz.helmets(a,away,home,null,false);
        MatchStage.prepare(a,pitch,g,false);
        hero.addView(pitch);
        LinearLayout chances=Ui.row(a);
        double p=info.spotlight.home;
        for(double chance:new double[]{1-p,p})
            chances.addView(Blitz.title(a,Blitz.pct(chance),23,Ui.WHITE),cell(38));
        hero.addView(chances);
        TextView reason=Ui.text(a,"Najmniejsza różnica szans w kolejce",15,Ui.MUTED,false);
        reason.setGravity(Gravity.CENTER);
        hero.addView(reason);
        TextView read=button("Zobacz analizę  ›",false,()->open.open(g,0,0));
        read.setTextColor(Blitz.GOLD);
        hero.addView(read,new LinearLayout.LayoutParams(-1,Ui.dp(a,48)));
        hero.setFocusable(true);
        hero.setOnClickListener(v -> open.open(g,0,0));
        box.addView(hero);
        Blitz.section(a,box,"Radar","niespodzianek");
        if(info.radar.isEmpty()) {
            box.addView(Ui.text(a,"Brak rozbieżnych wskazań i meczów z szansami faworyta do 55%.",15,Ui.MUTED,false));
            return;
        }
        for(RoundInsights.Entry entry:info.radar) {
            JSONObject match=entry.game;
            String left=match.optString("away_team"),right=match.optString("home_team");
            LinearLayout item=Ui.row(a);
            item.setBackground(Ui.background(0xe9102439,10,a));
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
        LinearLayout header=Ui.row(a);
        TextView title=Blitz.title(a,"Droga do Super Bowl",18,Ui.WHITE);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        header.addView(Blitz.fit(title,10,19,0),new LinearLayout.LayoutParams(0,Ui.dp(a,34),1));
        header.addView(Ui.text(a,pool.picks.size()+" / 13  ",16,Blitz.GOLD,true));
        box.addView(header);
        Blitz.center(a,box,"Symulacja  ·  "+season+"  ·  "+pool.count+" meczów sezonu",Ui.CYAN);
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
                    LinearLayout big=Ui.column(a);
                    big.setBackground(Arena.rivalry(a,pair.winner,pair.winner));
                    big.addView(Blitz.helmet(a,pair.winner,true,170),new LinearLayout.LayoutParams(-1,Ui.dp(a,144)));
                    big.addView(Blitz.title(a,MatchDesign.teamName(pair.winner),24,Ui.WHITE));
                    Blitz.center(a,big,"Twój mistrz Super Bowl",Blitz.GOLD);
                    Ui.gap(big,a,12);
                    box.addView(big);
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
            tile.setBackground(won ? Ui.outline(0xff443318,Blitz.GOLD,a) : Ui.background(0xed132a41,18,a));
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
