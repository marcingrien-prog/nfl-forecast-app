package pl.nflforecastlab;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.json.JSONObject;
import static pl.nflforecastlab.Broadcast.*;

/** The landing page is a chronological index. Both the calendar and carousel
 * use the same selected week, day and eligible fixtures. */
final class FixtureBoard {
    private final Activity a;
    private final LinearLayout body;
    private final Broadcast ui;
    private final KickoffAgenda agenda;
    private final KickoffAgenda.Week week;
    private final LocalDate day;
    private static final String[] SHORT={"PON","WT","ŚR","CZW","PT","SOB","ND"};
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEEE, d MMMM",MatchDesign.PL);

    FixtureBoard(Activity a,LinearLayout body,KickoffAgenda agenda,KickoffAgenda.Week week,LocalDate day){
        this.a=a;this.body=body;this.ui=new Broadcast(a);
        this.agenda=agenda;this.week=week;this.day=day;
    }

    private LinearLayout.LayoutParams cell(int height,float weight){
        return new LinearLayout.LayoutParams(0,ui.dp(height),weight);
    }

    void render(Consumer<String> move,Consumer<String> filter,Consumer<JSONObject> open,
                Runnable cards,Runnable zone,String sync,Runnable refresh){
        String period=week==null?"Czas polski":week.range()+"   •   czas PL";
        new LeaguePanels(a,body).cover(7,"NFL  PROGNOZY  GPT","TERMINARZ",period.toUpperCase(MatchDesign.PL),106);
        if(week!=null){
            roundNav(move);
            dayBar(filter);
        }
        LinearLayout tools=Ui.row(a);
        tools.setBackgroundColor(0xff0a0e25);
        if(week!=null&&!week.ready.isEmpty())
            tool(tools,"Karty i ranking  ›",WHITE,"Karty i ranking",cards,1.32f);
        tool(tools,"Strefa  ›",ICE,"Strefa kolejki",zone,.8f);
        tool(tools,sync+"   ↻",sync.equals("Offline")?PEACH:SOFT,"Odśwież prognozy i wyniki",refresh,1);
        body.addView(tools);
        if(week==null){
            ui.title(body,"Brak kolejnych spotkań");
            ui.note(body,"Kiedy pojawią się nowe pary, zobaczysz je tutaj. Możesz też odświeżyć terminarz.",SOFT);
            return;
        }
        if(!week.waiting.isEmpty()){
            String hint=week.ready.isEmpty()?"Czekamy na prognozy dla tej kolejki.":"Część spotkań czeka na prognozę.";
            if(week.sameKickoff())hint+=" W źródle wszystkie mecze mają tę samą godzinę. Terminy mogą się zmienić.";
            ui.note(body,hint,ICE);
        }
        for(Map.Entry<LocalDate,List<JSONObject>> entry:week.dates.entrySet()){
            LocalDate date=entry.getKey();
            if(day!=null&&!day.equals(date))continue;
            List<JSONObject> games=entry.getValue();
            dateHeader(date,games.size());
            for(JSONObject g:games)fixture(g,week.ready.contains(g),()->open.accept(g));
        }
    }

    private void tool(LinearLayout row,String label,int color,String description,Runnable run,float weight){
        TextView t=ui.font(label,16,color);
        ui.action(t,description,run);
        row.addView(t,cell(46,weight));
    }

    private void roundNav(Consumer<String> move){
        LinearLayout nav=Ui.row(a);
        nav.setBackgroundColor(INK);
        int index=agenda.weeks.indexOf(week);
        arrow(nav,index-1,-1,move);
        String label=MainActivity.playoffLabel(week.type);
        if(label.isEmpty())label=week.number>0?week.number+". kolejka":"Najbliższe mecze";
        nav.addView(ui.font(label.toUpperCase(MatchDesign.PL),22,WHITE),cell(48,1.14f));
        nav.addView(ui.font("/",23,VIOLET),ui.dp(20),ui.dp(48));
        int n=week.all.size();
        nav.addView(ui.font((n+" "+KickoffAgenda.games(n)).toUpperCase(MatchDesign.PL),20,GOLD),cell(48,1));
        arrow(nav,index+1,1,move);
        body.addView(nav);
    }

    private void arrow(LinearLayout nav,int target,int direction,Consumer<String> move){
        boolean enabled=target>=0&&target<agenda.weeks.size();
        TextView t=ui.font(direction<0?"‹":"›",35,enabled?GOLD:0xff49506d);
        if(enabled){
            String key=agenda.weeks.get(target).key;
            ui.action(t,direction<0?"Poprzednia kolejka":"Następna kolejka",()->move.accept(key));
        }else t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        nav.addView(t,ui.dp(48),ui.dp(48));
    }

    private void dayBar(Consumer<String> filter){
        int total=week.dates.size()+1;
        if(total==2)return;
        // Split an unusually long round instead of shrinking the tap targets.
        int max=Math.max(4,(Blitz.width(a)-14)/48);
        int rows=(total+max-1)/max,columns=(total+rows-1)/rows;
        LinearLayout strip=Ui.row(a);
        dayTile(strip,null,week.all.size(),filter);
        for(Map.Entry<LocalDate,List<JSONObject>> entry:week.dates.entrySet()){
            if(strip.getChildCount()==columns){body.addView(strip);strip=Ui.row(a);}
            dayTile(strip,entry.getKey(),entry.getValue().size(),filter);
        }
        body.addView(strip);
    }

    private void dayTile(LinearLayout strip,LocalDate date,int n,Consumer<String> filter){
        boolean selected=date==null?day==null:date.equals(day);
        String title=date==null?"CAŁA":SHORT[date.getDayOfWeek().getValue()-1]+" "+date.getDayOfMonth();
        String full=date==null?"Cała kolejka":DATE.format(date);
        LinearLayout tile=Ui.column(a);
        tile.setGravity(Gravity.CENTER);
        tile.setSelected(selected);
        tile.setBackground(Ui.background(selected?GOLD:Ui.SURFACE_ALT,6,a));
        TextView top=ui.line(tile,title,14,selected?INK:ICE,18);
        TextView number=ui.line(tile,Integer.toString(n),26,selected?INK:WHITE,27);
        TextView caption=ui.line(tile,KickoffAgenda.games(n),13,selected?INK:SOFT,17);
        if(selected)for(TextView t:new TextView[]{top,number,caption})t.setShadowLayer(0,0,0,0);
        ui.action(tile,full+", "+n+" "+KickoffAgenda.games(n),()->filter.accept(date==null||selected?"":date.toString()));
        LinearLayout.LayoutParams lp=cell(67,1);
        int gap=ui.dp(1.5f);
        lp.setMargins(gap,gap,gap,gap);
        strip.addView(tile,lp);
    }

    private void dateHeader(LocalDate date,int count){
        LinearLayout row=Ui.row(a);
        TextView label=ui.font("///   "+DATE.format(date).toUpperCase(MatchDesign.PL),20,GOLD);
        label.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        row.addView(label,cell(38,1));
        row.addView(ui.font(count+" "+KickoffAgenda.games(count),15,SOFT),ui.dp(73),ui.dp(38));
        body.addView(row);
    }

    private void fixture(JSONObject g,boolean available,Runnable open){
        String away=g.optString("away_team"),home=g.optString("home_team");
        String time=MatchDesign.time(g);
        String pick=available?SevenPick.of(g).winner:"";
        double p=available?RosterOdds.probability(g):Double.NaN;
        LinearLayout line=Ui.row(a);
        line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{
            Arena.shade(Arena.accent(away),.48f),Ui.PANEL,0xff090d23,Ui.PANEL,Arena.shade(Arena.accent(home),.48f)}));
        int icon=ui.dp(Blitz.width(a)<350?39:47);
        line.addView(Arena.helmet(a,away,true,44),icon,icon);
        side(line,away,1-p,pick);
        LinearLayout center=Ui.column(a);
        center.setGravity(Gravity.CENTER);
        TextView start=ui.line(center,time.isEmpty()?"—":time,20,WHITE,28);
        start.setBackground(ui.slash(0xff302454));
        ui.line(center,time.isEmpty()?"Godzina do ustalenia":available?"VS":"Bez typu",13,SOFT,18);
        line.addView(center,new LinearLayout.LayoutParams(ui.dp(65),-2));
        side(line,home,p,pick);
        line.addView(Arena.helmet(a,home,false,44),icon,icon);
        line.addView(ui.font("›",24,WHITE),ui.dp(17),ui.dp(46));
        String label="Mecz "+away+" – "+home+", "+(time.isEmpty()?"godzina do ustalenia":time)
                +(available?", "+Blitz.pct(1-p)+" i "+Blitz.pct(p)+(pick.isEmpty()?"":", typ "+pick):", bez prognozy");
        ui.action(line,label,open);
        body.addView(line,new LinearLayout.LayoutParams(-1,ui.dp(62)));
        Ui.divider(body,a);
    }

    private void side(LinearLayout line,String team,double probability,String picked){
        LinearLayout col=Ui.column(a);
        col.setGravity(Gravity.CENTER);
        ui.line(col,ui.team(team),18,WHITE,24);
        boolean choice=team.equals(picked);
        String detail=Double.isFinite(probability)?(choice?"✓  ":"")+Blitz.pct(probability):Blitz.city(team);
        ui.line(col,detail,16,choice?GOLD:SOFT,21);
        line.addView(col,cell(59,1));
    }
}
