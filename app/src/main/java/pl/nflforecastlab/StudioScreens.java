package pl.nflforecastlab;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;
import java.time.*;
import org.json.*;
import static pl.nflforecastlab.Broadcast.*;
import static pl.nflforecastlab.StudioModel.*;

/** Match studio. Only the original feed and SevenPick decide the displayed pick. */
final class StudioScreens {
    static final String[] PAGES={"ANALIZA MECZU","DETEKTOR PORAŻEK","10 000 SYMULACJI","MAPA PRZEWAG","PODOBNE MECZE","PRZED MECZEM"};
    final Broadcast ui;
    final Activity a;
    final StudioModel m;
    final JSONObject game;
    final IntConsumer open;
    final String away,home;
    final boolean local;
    boolean fromRadar;
    int area,attack,left,right,similarIndex,event=-1;
    long seed;
    StudioScreens(Activity a,JSONObject game,boolean local,IntConsumer open){
        this.a=a;this.local=local;this.open=open;this.game=game;
        ui=new Broadcast(a);
        m=new StudioModel(game,StudioData.read(a),local);
        away=m.away;home=m.home;attack=m.host?1:0;seed=m.id.hashCode();
    }
    int dp(int d){return ui.dp(d);}
    void add(LinearLayout b,View v,int h){b.addView(v,new LinearLayout.LayoutParams(-1,dp(h)));}
    String score(JSONObject g,String suffix){
        double x=g.optDouble("away_"+suffix,Double.NaN),y=g.optDouble("home_"+suffix,Double.NaN);
        return Double.isFinite(x+y)?Math.round(x)+" – "+Math.round(y):"—";
    }
    String names(){return away+"   •   "+home;}
    void pair(LinearLayout b,String left,String right,int size,int h){
        LinearLayout row=Ui.row(a);
        row.addView(ui.font(left,size,ICE),new LinearLayout.LayoutParams(0,dp(h),1));
        row.addView(ui.font(right,size,GOLD),new LinearLayout.LayoutParams(0,dp(h),1));
        b.addView(row);
    }
    String venue(){
        String s=game.optString("stadium",m.profile.optString("stadium"));
        return s.isEmpty()?"":s+("Neutral".equals(game.optString("location"))?"  ·  neutralny teren":"");
    }
    void hero(LinearLayout b){
        Broadcast.Stage f=ui.new Stage(1).matchup(away,home);
        f.text(MatchDesign.dateLine(game).toUpperCase(MatchDesign.PL),18,WHITE,.07,0,.86,.10);
        f.text(venue(),14,GOLD,.08,.096,.84,.075);
        f.text("PROGNOZA",15,GOLD,.345,.33,.31,.095);
        TextView score=f.text(score(game,"points"),42,WHITE,.295,.418,.41,.186);
        score.setBackground(ui.slash(0xcc070c22));
        f.text(ui.team(away),28,ICE,0,.70,.49,.136);
        f.text(ui.team(home),28,PEACH,.51,.70,.49,.136);
        f.text(Blitz.pct(1-m.p),26,away.equals(m.pick.winner)?GOLD:WHITE,0,.823,.49,.12);
        f.text(Blitz.pct(m.p),26,home.equals(m.pick.winner)?GOLD:WHITE,.51,.823,.49,.12);
        f.at(ui.share(m.p),.029,.956,.942,.03);
        add(b,f,Math.min(290,Math.max(229,(int)(Blitz.width(a)*.69))));
    }
    void summary(LinearLayout b){
        LinearLayout row=Ui.row(a);
        row.setBackgroundColor(0xe7090d23);
        row.addView(Arena.helmet(a,away,true,50),dp(54),dp(45));
        row.addView(ui.font(away+"  "+Blitz.pct(1-m.p),19,ICE),new LinearLayout.LayoutParams(0,dp(44),1));
        row.addView(ui.font("/",20,SOFT),dp(17),dp(44));
        row.addView(ui.font(home+"  "+Blitz.pct(m.p),19,GOLD),new LinearLayout.LayoutParams(0,dp(44),1));
        row.addView(Arena.helmet(a,home,false,50),dp(54),dp(45));
        b.addView(row);Ui.divider(b,a);
    }
    void feature(LinearLayout b,boolean top,String title,String main,String detail,int page){
        boolean host=top==(m.fav.isEmpty()||home.equals(m.fav));
        Broadcast.Stage f=ui.new Stage(host?2:3).matchup(host?null:away,host?home:null);
        double x=host?.01:.425;
        f.text(title,20,top?GOLD:WHITE,x,.035,.56,.21);
        f.text(main,41,top?GOLD:ICE,x,.235,.56,.375);
        TextView desc=Ui.text(a,detail,15,WHITE,false);
        desc.setGravity(Gravity.CENTER);desc.setShadowLayer(dp(4),0,1,INK);
        desc.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        f.at(desc,x+.012,.605,.535,.365);
        ui.action(f,title+" • "+main+" • "+detail,()->open.accept(page));
        add(b,f,130);
    }
    int tone(){return m.level()==0?GREEN:m.level()==1?GOLD:RED;}
    void analysis(LinearLayout b){
        String pick=m.pick.label.isEmpty()?"Brak prognozy":m.pick.label;
        ui.line(b,pick,16,WHITE,30);
        String fav=m.fav.isEmpty()?home:m.fav,dog=fav.equals(home)?away:home;
        Rate red=m.rate(fav,0,false),allowed=m.rate(dog,0,true);
        if(Double.isFinite(red.value())){
            feature(b,true,"///   KLUCZ DO WYGRANEJ",pct(red.value()),fav+" w ostatnich 20 jardach boiska rywala. Udane akcje "+red.fraction()+".",3);
        }else feature(b,true,"///   POJEDYNEK MODELI",fav,"Sprawdź, jak modele oceniają ten mecz.",3);
        Ui.divider(b,a);
        JSONObject d=child(m.profile,dog);
        JSONArray rush=array(d,"attack");
        if(!m.fav.isEmpty()&&rush.optInt(3)>=40&&ratio(rush,4,3)>=4.5){
            feature(b,false,"SZANSA NA NIESPODZIANKĘ",num(ratio(rush,4,3))+" jarda",dog+" na jeden bieg. Łącznie "+rush.optInt(4)+" jardów w "+rush.optInt(3)+" próbach.",1);
        }else if(d.has("multi")&&!m.fav.isEmpty()&&d.optInt("multi")>0){
            feature(b,false,"SZANSA NA NIESPODZIANKĘ",d.optInt("multi")+" z "+d.optInt("n"),
                    "W tylu ostatnich meczach "+dog+" wymusił co najmniej dwie straty.",1);
        }else if(Double.isFinite(allowed.value())){
            feature(b,false,"OBRONA  •  "+dog,pct(allowed.value()),"Tyle akcji rywali udawało się w ostatnich 20 jardach.",3);
        }
        ui.link(b,"Detektor porażek", "Alarm   •   "+m.label()+"      /      Sygnały  "+m.warnings.size(),tone(),()->open.accept(1));
        ui.link(b,"10 000 symulacji","Co się stanie po zmianie składu?",GOLD,()->open.accept(2));
        ui.link(b,"Mapa przewag","Strefy boiska, profile drużyn i modele",ICE,()->open.accept(3));
        ui.link(b,"Podobne mecze","Zobacz, co łączyło porażki",GOLD,()->open.accept(4));
        ui.link(b,"Dzień meczu","Odliczanie, pogoda i informacje o składach",GREEN,()->open.accept(5));
        if(local){
            String stakes=StudioContext.stakes(m);
            if(!stakes.isEmpty())expand(b,"Stawka meczu   •   walka o play-off",stakes,GOLD);
            String agreement=StudioContext.agreement(m);
            if(!agreement.isEmpty())expand(b,"Jak często głosy SPLOT się pokrywają?",agreement,ICE);
        }
    }
    void display(LinearLayout b,int page){
        summary(b);
        LinearLayout box=Ui.column(a);box.setBackgroundColor(0xd903061b);b.addView(box);
        switch(page){
            case 1:radar(box);break;
            case 2:simulation(box);break;
            case 3:map(box);break;
            case 4:similar(box);break;
            case 5:countdown(box);break;
        }
    }
    void expand(LinearLayout b,String title,String info,int color){
        LinearLayout holder=Ui.column(a);
        TextView more=ui.note(holder,info,SOFT);
        more.setVisibility(View.GONE);
        TextView row=ui.line(b,"   +    "+title,18,color,45);
        row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setOnClickListener(v->{
            boolean show=more.getVisibility()==View.GONE;
            more.setVisibility(show?View.VISIBLE:View.GONE);
            row.setText((show?"   −    ":"   +    ")+title);
        });
        b.addView(holder);Ui.divider(b,a);
    }
    void radar(LinearLayout b){
        if(m.fav.isEmpty()){ui.note(b,"Brak jednoznacznego faworyta do oceny.",WHITE);return;}
        Broadcast.Stage f=ui.new Stage(-1);
        f.at(new Sweep(a,tone()),0,0,1,1);
        f.at(Arena.helmet(a,m.fav,false,158),.46,.20,.53,.73);
        f.text("FAWORYT",22,WHITE,0,.09,.49,.15);
        f.text(ui.team(m.fav),35,GOLD,0,.24,.49,.22);
        f.text("Ryzyko porażki wg modelu",14,SOFT,0,.485,.49,.12);
        f.text(pct(Math.min(m.p,1-m.p)),32,WHITE,0,.60,.49,.18);
        f.text("ALARM  •  "+m.label().toUpperCase(MatchDesign.PL),17,tone(),0,.80,.52,.15);
        add(b,f,204);
        ui.title(b,"Sygnały ostrzegawcze   /   "+m.warnings.size());
        for(Signal warn:m.warnings)expand(b,warn.title,warn.detail,WHITE);
        if(m.warnings.isEmpty())ui.note(b,"Żaden z dostępnych sygnałów nie przekracza progu.",SOFT);
        if(!m.complete)ui.note(b,"Brak pełnego raportu obu składów. Absencje pozostają poza oceną.",GOLD);
        if(!m.profile.has(m.fav)||!m.profile.has(m.dog))ui.note(b,"Brak pełnych danych z ostatnich zagrań.",SOFT);
        ui.cta(b,"Sprawdź odporność typu",()->open.accept(2));
        expand(b,"Jak działa alarm?","To reguły eksperymentalne. Każdy sygnał daje 1 punkt, a potwierdzone osłabienie składu 2. Poziomy to niski (0), umiarkowany (1), wysoki (2–3), krytyczny (4+). Procent pochodzi z modelu meczu. Alarm nie zmienia typu ani szans.",GOLD);
        JSONArray v=array(m.data,"validation");
        if(v.length()==2){
            JSONArray no=v.optJSONArray(0),yes=v.optJSONArray(1);
            if(no!=null&&yes!=null)expand(b,"Sprawdzenie historyczne", "Sezony 2019–2025. Faworyci niezależnego Elo z szansą co najmniej 65% przy słabszej formie, krótszym odpoczynku lub w ostatniej kolejce przegrali "+
                yes.optInt(0)+" z "+yes.optInt(1)+" spotkań ("+pct(ratio(yes,0,1))+"). Bez tych trzech sygnałów przegrali "+no.optInt(0)+" z "+no.optInt(1)+" ("+pct(ratio(no,0,1))+"). Próba pomija remisy i obejmuje tylko te trzy reguły.",ICE);
        }
        ui.link(b,"Podobne mecze","Porównaj profile faworytów",GOLD,()->open.accept(4));
    }
    static final class Sweep extends View {
        final Paint p=new Paint(3);final int color;final RectF arc=new RectF();
        Shader glow;
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            if(w>0&&h>0)glow=new RadialGradient(w*.73f,h*.48f,h*.65f,
                new int[]{(color&0xffffff)|0x86000000,(color&0xffffff)|0x48000000,0x0004071a},
                new float[]{0f,.59f,1},Shader.TileMode.CLAMP);
        }
        Sweep(Activity a,int tone){super(a);color=tone;}
        @Override protected void onDraw(Canvas c){
            float x=getWidth()*.73f,y=getHeight()*.51f,r=getHeight()*.49f;
            boolean live=ValueAnimator.areAnimatorsEnabled()&&hasWindowFocus()&&isShown();
            float t=live?(android.os.SystemClock.uptimeMillis()%4000)*.09f:230;
            p.setShader(glow);p.setAlpha(255);p.setStyle(Paint.Style.FILL);
            c.drawRect(0,0,getWidth(),getHeight(),p);p.setShader(null);
            p.setColor(color);p.setAlpha(180);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(r/95);
            for(int i=1;i<=5;i++)c.drawCircle(x,y,r*i/4,p);
            arc.set(x-r,y-r,x+r,y+r);p.setStyle(Paint.Style.FILL);
            for(int i=0;i<13;i++){p.setAlpha(176-13*i);c.drawArc(arc,t-3*i,-3.1f,true,p);}
            p.setAlpha(200);c.drawLine(x-r,y,x+r,y,p);c.drawLine(x,y-r,x,y+r,p);
            for(int i=0;i<3;i++){
                float xx=x+r*(i==0?-.63f:i==1?.34f:.57f),yy=y+r*(i==1?-.86f:-.53f);
                p.setAlpha(64);c.drawCircle(xx,yy,r*.089f,p);p.setAlpha(255);c.drawCircle(xx,yy,r*.037f,p);
            }
            if(live)postInvalidateDelayed(45);
        }
    }
    void simulation(LinearLayout b){
        b.removeAllViews();
        if(!(m.p>=0&&m.p<=1)){ui.note(b,"Brak szans do symulacji.",SOFT);return;}
        double now=m.scenario(left,right);
        Simulation r=new Simulation(m.history(),seed,now);
        if(r.scores.isEmpty()){ui.note(b,"Za mało wcześniejszych wyników do symulacji.",SOFT);return;}
        String label=left+right==0?"Prognoza bazowa":"Scenariusz testowy";
        TextView refresh=ui.line(b,label+"   •   Losuj ponownie  ↻",18,WHITE,42);
        ui.action(refresh,"Losuj ponownie",()->{seed++;simulation(b);});
        Broadcast.Stage f=ui.new Stage(1);
        f.text(String.format(MatchDesign.PL,"%,d",10000-r.host),43,ICE,.02,.28,.43,.45).setBackground(ui.slash(0xc6050a20));
        f.text(String.format(MatchDesign.PL,"%,d",r.host),43,GOLD,.55,.28,.43,.45).setBackground(ui.slash(0xc6050a20));
        f.text("wygranych "+away,16,WHITE,.01,.73,.45,.22);f.text("wygranych "+home,16,WHITE,.54,.73,.45,.22);
        add(b,f,114);
        add(b,ui.share(r.host/10000.),7);
        ui.line(b,"Najczęstsze wyniki   •   "+away+" – "+home,17,WHITE,33);
        for(int i=0;i<Math.min(3,r.scores.size());i++){
            String k=r.scores.get(i);int count=r.counts.get(k);
            LinearLayout row=Ui.row(a);row.addView(ui.font(k,17,WHITE),dp(75),dp(27));
            View v=new View(a);v.setBackground(Arena.bar(count/(double)r.counts.get(r.scores.get(0)),false,i==0?GOLD:VIOLET,0xff29334f));
            row.addView(v,new LinearLayout.LayoutParams(0,dp(6),1));
            row.addView(ui.font(pct(count/10000.),16,WHITE),dp(63),dp(27));b.addView(row);
        }
        ui.line(b,"Dogrywka  "+pct(r.ot/10000.)+"     •     Różnica 1–8 pkt  "+pct(r.close/10000.),16,GOLD,34);
        ui.title(b,"Co by było, gdyby…");
        String[] cases={"Bez zmian","Bez QB","Bez 2 z linii","Bez 2 z obrony"};
        pair(b,away+"   "+pct(1-m.p)+" → "+pct(1-now),home+"   "+pct(m.p)+" → "+pct(now),18,33);
        for(int i=0;i<2;i++){
            int side=i;
            ui.options(b,new String[]{i==0?away:home,cases[1],cases[2],cases[3]},i==0?left:right,n->{
                if(side==0)left=n;else right=n;simulation(b);
            });
        }
        String choice=now==.5?"Równe szanse":((now>.5)!=m.host?"Zmiana faworyta   •   ":"Faworyt   •   ")+ui.team(now>.5?home:away);
        if(left+right!=0&&m.p!=.5&&now!=.5&&((now>.5)==m.host))choice="Faworyt bez zmian   •   "+m.fav;
        ui.line(b,choice,20,GOLD,38).setBackground(ui.slash(0xff351968));
        ui.note(b,"Wybierz skrót drużyny, aby cofnąć zmianę. Oficjalny typ pozostaje bez zmian.",SOFT);
        expand(b,"Skąd te wyniki?","Losujemy zwycięzcę według szans w scenariuszu, a następnie historyczny wynik NFL z tą stroną zwycięską. Większą wagę mają podobne sumy i różnice punktów. Pomijamy remisy. To ilustracja rozkładu, nie dodatkowy model szans. Brak QB lub dwóch graczy linii kosztuje do 5 pkt proc., dwóch obrońców do 3,43. Liczy się największa absencja w drużynie, z uwzględnieniem już naliczonych korekt.",ICE);
    }
    void map(LinearLayout b){
        b.removeAllViews();
        String team=attack==0?away:home,other=attack==0?home:away;
        ui.options(b,new String[]{"Atak "+away,"Atak "+home},attack,i->{attack=i;map(b);});
        Broadcast.Stage f=ui.new Stage(4);
        f.at(new View(a){
            final Paint p=new Paint(3);
            @Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight(),x=area==0?.79f:area==1?.33f:.57f;
                p.setColor(0x56ffcf0a);
                if(area==0)c.drawRect(.696f*w,.29f*h,.87f*w,.75f*h,p);
                else c.drawRect(.13f*w,.29f*h,.87f*w,.75f*h,p);
                p.setColor(GOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));
                c.drawCircle(x*w,.53f*h,dp(9),p);
                p.setStyle(Paint.Style.FILL);c.drawCircle(x*w,.53f*h,dp(4),p);
            }
        },0,0,1,1);
        f.text(AREAS[area].toUpperCase(MatchDesign.PL),18,WHITE,.07,.02,.86,.18);
        f.text("ATAK   "+team+"    →",15,WHITE,.05,.79,.90,.17);
        ui.action(f,"Następna sytuacja",()->{area=(area+1)%5;map(b);});
        add(b,f,173);
        ui.options(b,new String[]{"20 jardów","1. i 2.","3. krótka","3. długa","Całość"},area,i->{area=i;map(b);});
        Rate off=m.rate(team,area,false),def=m.rate(other,area,true);
        pair(b,"Udane akcje "+team,"Dopuszczone przez "+other,16,30);
        pair(b,pct(off.value()),pct(def.value()),37,46);
        pair(b,off.fraction(),def.fraction(),15,24);
        ui.note(b,"Porównanie wcześniejszych akcji ataku z akcjami, na które pozwalała obrona rywala.",SOFT);
        ui.title(b,"Pojedynek modeli");
        pair(b,away,home,17,22);
        GameInsights.compare(a,b,game,m.pick);
        String agreement=local?StudioContext.agreement(m):"";
        if(!agreement.isEmpty())expand(b,"Zgodność głosów SPLOT",agreement,ICE);
        expand(b,"Wiarygodność prognozy",Reliability.of(game).history+" "+(m.complete?"Oba raporty są aktualne.":"Brakuje pełnych raportów obu składów."),GOLD);
        ui.title(b,"DNA drużyn");
        pair(b,away,home,20,30);
        for(int i=0;i<5;i++){
            double x=m.rate(away,i,false).value(),y=m.rate(home,i,false).value();
            ui.line(b,pct(x)+"     "+AREAS[i]+"     "+pct(y),17,WHITE,29);
            if(Double.isFinite(x+y)&&x+y>0)add(b,ui.share(y/(x+y)),6);
        }
        ui.note(b,"Odsetek udanych akcji ofensywnych. Wymagane minimum zdobytych jardów to 40% dystansu w pierwszej próbie, 60% w drugiej i 100% w kolejnych. Kolory pokazują proporcję obu wskaźników.",SOFT);
    }
    void arrows(LinearLayout b,int index,int size,IntConsumer change){
        LinearLayout row=Ui.row(a);
        for(int i=-1;i<=1;i++){
            int next=(index+size+i)%size;
            TextView t=ui.font(i==0?(index+1)+"   /   "+size:i<0?"‹":"›",i==0?17:33,i==0?WHITE:GOLD);
            if(i!=0)ui.action(t,i<0?"Poprzednie":"Następne",()->change.accept(next));
            row.addView(t,new LinearLayout.LayoutParams(0,dp(44),1));
        }
        b.addView(row);
    }
    void similar(LinearLayout b){
        b.removeAllViews();
        List<Past> rows=m.nearest();int n=rows.size();
        if(n==0||m.fav.isEmpty()){ui.note(b,"Brak porównywalnych spotkań z wcześniejszych kolejek.",SOFT);return;}
        if(similarIndex>=n)similarIndex=0;
        Past s=rows.get(similarIndex);
        Broadcast.Stage f=ui.new Stage(1).matchup(s.away,s.home);
        f.text("SEZON "+s.id.substring(0,4)+"   •   KOLEJKA "+Integer.parseInt(s.id.substring(5,7)),16,WHITE,.08,.04,.84,.16);
        f.text(s.a+" – "+s.h,38,GOLD,.27,.25,.46,.31).setBackground(ui.slash(0xdb0a0a1a));
        f.text(s.away,23,WHITE,0,.70,.29,.2);
        f.text(s.home,23,WHITE,.71,.70,.29,.2);
        f.text("Faworyt Elo   •   "+(s.favoriteHome?s.home:s.away),15,WHITE,.25,.595,.5,.15);
        f.text(s.upset?"NIESPODZIANKA":"TRAFIENIE",16,s.upset?GOLD:GREEN,.27,.755,.46,.16);
        add(b,f,180);
        arrows(b,similarIndex,n,i->{similarIndex=i;similar(b);});
        int losses=0,l=0,w=0;
        for(Past g:rows){if(g.upset){losses++;if(g.flag)l++;}else if(g.flag)w++;}
        ui.line(b,n+"   SPOTKAŃ",18,WHITE,30);
        pair(b,""+(n-losses),""+losses,42,49);pair(b,"Wygrane faworyta","Porażki faworyta",17,32);
        add(b,ui.share((double)losses/n),9);
        ui.title(b,"Co łączyło porażki?");
        ui.note(b,"Słabsza forma względem Elo, minimum trzy dni odpoczynku mniej lub ostatnia kolejka sezonu.",WHITE);
        ui.line(b,"Przy porażkach    "+l+" z "+losses+"    "+pct((double)l/losses),18,GOLD,33);
        ui.line(b,"Przy wygranych    "+w+" z "+(n-losses)+"    "+pct((double)w/(n-losses)),18,ICE,33);
        expand(b,"Jak dobrano mecze?","Tylko wcześniejsze kolejki sezonu zasadniczego od 2011 r., bez remisów. Porównujemy siłę faworyta z historycznym Elo, typową sumę punktów, rolę gospodarza i formę względem oczekiwań. To opis próby, a nie skuteczność SPLOT.",SOFT);
        LinearLayout all=Ui.column(a);
        final boolean[] show={false};
        TextView list=ui.button("Lista wszystkich meczów",()->{
            show[0]=!show[0];all.setVisibility(show[0]?View.VISIBLE:View.GONE);
            if(all.getChildCount()>0)return;
            for(Past r:rows)ui.line(all,r.id.substring(0,4)+" / "+r.id.substring(5,7)+"     "+r.away+"   "+r.a+" – "+r.h+"   "+r.home+"     "+(r.upset?"Niespodzianka":"Trafienie"),16,r.upset?GOLD:WHITE,36);
        });
        add(b,list,48);b.addView(all);
    }
    void countdown(LinearLayout b){
        b.removeAllViews();
        Instant kickoff=RosterStatus.parse(game.optString("kickoff_utc"));
        if(kickoff==null){ui.note(b,"Godzina rozpoczęcia czeka na potwierdzenie.",SOFT);return;}
        Broadcast.Stage f=ui.new Stage(1).matchup(away,home);
        f.text(MatchDesign.dateLine(game).toUpperCase(MatchDesign.PL),19,WHITE,.05,.015,.90,.13);
        f.text(venue(),15,SOFT,.05,.155,.90,.10);
        JSONObject conditions=local?StudioContext.weather(m,Instant.now()):null;
        if(conditions!=null)f.precipitation(conditions.optInt("code"));
        f.text("DO PIERWSZEGO GWIZDKA",15,GOLD,.12,.32,.76,.105);
        TextView time=f.text("",41,WHITE,.128,.435,.744,.27);
        time.setBackground(ui.slash(0xda0b0c1d));
        f.text(ui.team(away)+"    –    "+ui.team(home),25,WHITE,.04,.79,.92,.187);
        add(b,f,216);
        time.post(new Runnable(){
            @Override public void run(){
                long s=Math.max(0,Duration.between(Instant.now(),kickoff).getSeconds());
                time.setText(String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60));
                if(s>0&&time.isAttachedToWindow())time.postDelayed(this,1000);
            }
        });
        String roof=m.profile.optString("roof");
        if(conditions!=null){
            ui.line(b,conditions.optInt("temp")+"°C     •     Wiatr "+conditions.optInt("wind")+" km/h     •     Opady "+conditions.optInt("rain")+"%",18,WHITE,31);
            ui.line(b,"Okolica stadionu   •   Open-Meteo   •   "+MainActivity.snapshotDate(conditions.optString("at")),13,SOFT,24);
        }else if("outdoors".equals(roof)||"dome".equals(roof)||"closed".equals(roof))
            ui.line(b,"outdoors".equals(roof)?"Stadion otwarty":"Stadion zadaszony",16,SOFT,27);
        ui.title(b,"Co się zmieniło?");
        RosterStatus status=RosterStatus.of(game);
        ui.note(b,status.label,m.complete?GREEN:GOLD);
        for(String s:status.warnings)ui.note(b,s,WHITE);
        for(String s:status.info)ui.note(b,s,SOFT);
        JSONArray list=array(game,"intel_history");
        for(int i=list.length()-1;i>=0;i--){
            JSONObject row=list.optJSONObject(i);
            if(row==null||!kickoff.equals(RosterStatus.parse(row.optString("kickoff_utc")))||
                !RosterStatus.valid(RosterStatus.parse(row.optString("recorded_utc")),Instant.now(),kickoff))continue;
            JSONObject qb=child(row,"qb");
            if(qb.length()>0)ui.note(b,"Hierarchia QB   •   "+MainActivity.snapshotDate(row.optString("recorded_utc"))+"\n"+
                away+"   "+qb.optString("away","—")+"     /     "+home+"   "+qb.optString("home","—"),WHITE);
            break;
        }
        if(!m.fav.isEmpty()){
            double p=m.scenario(m.host?0:1,m.host?1:0);
            ui.line(b,"Scenariusz bez QB   •   "+m.fav,18,WHITE,36);
            pair(b,"Teraz  "+pct(m.host?m.p:1-m.p),"Po zmianie  "+pct(m.host?p:1-p),19,34);
            add(b,ui.share(p),8);
        }
        if(local&&"REG".equals(game.optString("game_type","REG"))){
            ui.cta(b,MatchAlerts.enabled(a,m.id)?"Wyłącz powiadomienia":"Powiadom o zmianie składu",()->{
                MatchAlerts.toggle(a,game);countdown(b);
            });
            ui.note(b,"Telefon sprawdza aktualizacje w tle przed rozpoczęciem meczu. Android może opóźnić powiadomienie.",SOFT);
        }
        ui.link(b,"Sprawdź scenariusze","Porównaj wpływ absencji",GOLD,()->open.accept(2));
    }
    JSONObject saved(){
        try{
            Instant kick=RosterStatus.parse(game.optString("kickoff_utc"));
            if(kick==null)return null;
            String value=a.getSharedPreferences("private_predictions_v1",0).getString(DeviceReport.LAST+m.id,"{}");
            JSONObject log=new JSONObject(value);
            Instant at=RosterStatus.parse(log.optString("observed"));
            if(at!=null&&at.isBefore(kick)&&kick.equals(RosterStatus.parse(log.optString("kickoff")))&&!log.optString("pick").isEmpty())return log;
            String raw=a.getIntent().getStringExtra("official");
            if(raw==null)return null;
            JSONObject report=new JSONObject(raw);
            at=RosterStatus.parse(report.optString("recorded_utc"));
            if(at==null||!at.isBefore(kick)||!m.id.equals(report.optString("game_id"))||
                !kick.equals(RosterStatus.parse(report.optString("kickoff_utc"))))return null;
            double p=report.optDouble("prob_home",Double.NaN);
            if(!(p>=0&&p<=1))return null;
            report.put("pick",p>.5?home:p<.5?away:"");return report;
        }catch(Exception e){return null;}
    }
    void review(LinearLayout b){
        b.removeAllViews();
        JSONObject saved=saved();
        int h=game.optInt("home_score"),aw=game.optInt("away_score");
        String actual=h==aw?"":h>aw?home:away;
        Broadcast.Stage sign=ui.new Stage(-1);
        sign.at(Arena.helmet(a,away,true,74),0,.07,.205,.74);
        sign.at(Arena.helmet(a,home,false,74),.795,.07,.205,.74);
        sign.text("WYNIK KOŃCOWY",14,SOFT,.25,0,.5,.24);
        sign.text(away+"   "+aw+" – "+h+"   "+home,31,WHITE,.18,.234,.64,.48);
        String pick=saved==null?"":saved.optString("pick");
        String label=saved==null?"Brak zachowanej prognozy":"Prognoza    "+score(saved,"points")+"      •      Typ    "+(pick.isEmpty()?"—":pick);
        sign.text(label,17,GOLD,.05,.699,.90,.285).setBackground(ui.slash(0xff211743));
        add(b,sign,104);
        JSONArray events=array(child(m.data,"events"),m.id);
        int n=events.length();
        JSONArray last=events.optJSONArray(n-1);
        if(last!=null&&last.optInt(2)==aw&&last.optInt(3)==h){
            int losses=0;
            if(event<0||event>=n)event=n-1;
            for(int i=0;i<n;i++){
                JSONArray x=events.optJSONArray(i);
                if(x!=null&&!"PTS".equals(x.optString(4))&&pick.equals(x.optString(5)))losses++;
            }
            JSONArray e=events.optJSONArray(event);
            if(e!=null){
                String kind=e.optString(4),team=e.optString(5);
                boolean turnover=!"PTS".equals(kind);
                String title="INT".equals(kind)?"PRZECHWYT":turnover?"STRATA PIŁKI":"PUNKTY";
                boolean road=away.equals(team);
                Broadcast.Stage photo=ui.new Stage(road?3:2).matchup(road?team:null,road?null:team);
                double x=road?.40:.01;
                photo.text("POWTÓRKA    /    "+(e.optInt(0)>4?"DOGRYWKA":e.optInt(0)+". KWARTA")+"    "+e.optString(1),15,GOLD,x,.08,.59,.19);
                photo.text(title,26,WHITE,x,.30,.59,.24);
                photo.text((turnover?"Piłkę traci ":"Zdobywa ")+team,17,SOFT,x,.55,.59,.17);
                photo.text(away+"   "+e.optInt(2)+" – "+e.optInt(3)+"   "+home,20,GOLD,x,.734,.59,.17);
                add(b,photo,166);
            }
            LinearLayout timeline=Ui.row(a);
            for(int i=0;i<n;i++){
                int k=i;JSONArray item=events.optJSONArray(i);if(item==null)continue;
                View dot=new View(a);dot.setBackgroundColor(i==event?GOLD:!"PTS".equals(item.optString(4))?RED:0xff655090);
                ui.action(dot,"Zagranie "+(i+1),()->{event=k;review(b);});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(i==event?11:6),1);
                lp.setMargins(dp(1),dp(6),dp(1),0);timeline.addView(dot,lp);
            }
            b.addView(timeline);
            arrows(b,event,n,i->{event=i;review(b);});
            if(!pick.isEmpty())ui.line(b,"Straty w kluczowych akcjach   •   "+pick+"    "+losses,17,WHITE,33);
        }else ui.note(b,"Czekamy na potwierdzony przebieg tego meczu.",SOFT);
        ui.title(b,"Czy był sygnał?");
        if(saved==null){ui.note(b,"Brak prognozy z potwierdzoną datą sprzed rozpoczęcia meczu. Wynik pozostaje bez oceny.",SOFT);return;}
        boolean local=saved.has("observed");
        String forecast=local?"Twój ostatni zapis":"Archiwum modelu";
        ui.note(b,forecast+"    •    "+MainActivity.snapshotDate(saved.optString(local?"observed":"recorded_utc")),SOFT);
        String verdict=pick.isEmpty()?"Brak faworyta":actual.isEmpty()?"Remis":pick.equals(actual)?"Trafiony typ":"Porażka wskazanej drużyny";
        ui.line(b,verdict,23,actual.equals(pick)?GREEN:GOLD,36);
        if(saved.has("warning_v1"))ui.note(b,"Alarm przed meczem   •   "+saved.optString("warning_v1"),WHITE);
        else ui.note(b,"Nie zapisano alarmu przed meczem. Nie odtwarzamy go z wyniku.",SOFT);
        if(saved.has("away_points")&&saved.has("home_points")){
            double da=aw-saved.optDouble("away_points"),dh=h-saved.optDouble("home_points");
            ui.note(b,String.format(MatchDesign.PL,"Odchylenie od prognozy punktów\n%s   %+.1f pkt      /      %s   %+.1f pkt",away,da,home,dh),WHITE);
            String worse=Math.abs(dh)>Math.abs(da)?home:away;
            double delta=worse.equals(home)?dh:da;
            ui.note(b,"Największa różnica dotyczy "+worse+". Drużyna zdobyła o "+num(Math.abs(delta))+" pkt "+(delta<0?"mniej":"więcej")+", niż zakładał model.",SOFT);
        }
    }
}
