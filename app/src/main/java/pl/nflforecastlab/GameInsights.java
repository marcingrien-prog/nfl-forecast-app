package pl.nflforecastlab;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Displays two views of the same prediction. Neither writes to the model. */
final class GameInsights {
    static void render(Activity a, LinearLayout content, JSONObject game, SevenPick pick,
                       String snapshot,boolean local) {
        LinearLayout shell=Ui.column(a), tabs=Ui.row(a), body=Ui.column(a);
        shell.setBackground(Ui.background(0xed0a1e31,12,a));
        int pad=Ui.dp(a,10);
        body.setPadding(pad,pad/2,pad,pad);
        TextView why=Ui.text(a,"Dlaczego taki typ?",16,Blitz.GOLD,true);
        TextView history=Ui.text(a,"Historia szans",16,Ui.WHITE,true);
        for(TextView t:new TextView[]{why,history}) {
            t.setGravity(Gravity.CENTER);
            t.setFocusable(true);
            tabs.addView(Blitz.fit(t,11,16,0),new LinearLayout.LayoutParams(0,Ui.dp(a,48),1));
            t.setOnClickListener(v->{
                for(TextView x:new TextView[]{why,history}) {
                    x.setSelected(t==x);
                    x.setTextColor(t==x ? Blitz.GOLD : Ui.MUTED);
                    x.setBackground(t==x ? Arena.underline(a) : null);
                }
                body.removeAllViews();
                if(t==why) compare(a,body,game,pick);
                else history(a,body,game,snapshot,local);
            });
        }
        shell.addView(tabs);
        shell.addView(body);
        content.addView(shell);
        why.callOnClick();
        Ui.gap(content,a,8);
    }

    private static void compare(Activity a,LinearLayout box,JSONObject game,SevenPick pick) {
        String away=game.optString("away_team"),home=game.optString("home_team");
        double p=RosterOdds.probability(game);
        comparison(a,box,"Elo",game.optDouble("prob_home_elo",Double.NaN),false);
        comparison(a,box,"Sytuacja",game.optDouble("prob_home_situational",Double.NaN),false);
        comparison(a,box,"Model",p,false);
        if(pick.voted) comparison(a,box,"SPLOT",pick.homeVotes/7.0,true);
        String selected=MatchDesign.teamName(pick.winner);
        String reason;
        if(pick.switched) reason=pick.explanation;
        else if(pick.voted) {
            String votes=Math.max(pick.homeVotes,pick.awayVotes)+" z 7 głosów";
            reason=(pick.changed ? "Model wskazuje "+(p>.5?home:away)+". " : "")
                    +"Poniżej 65% decyduje SPLOT. "+selected+" mają "+votes+".";
        } else if(pick.missing) reason="Brak pełnego głosowania SPLOT. "+pick.label+".";
        else if(pick.winner.isEmpty()) reason="Równe szanse według modelu.";
        else reason="Typ modelu to "+selected+" ("+Blitz.pct(Math.max(p,1-p))+").";
        Ui.gap(box,a,4);
        TextView note=Ui.text(a,reason,15,Ui.WHITE,false);
        note.setGravity(Gravity.CENTER);
        box.addView(note);
    }

    private static void comparison(Activity a,LinearLayout box,String title,double p,boolean votes) {
        if(!RoundInsights.valid(p))return;
        LinearLayout row=Ui.row(a);
        String left=votes ? Math.round((1-p)*7)+" / 7" : Blitz.pct(1-p);
        String right=votes ? Math.round(p*7)+" / 7" : Blitz.pct(p);
        for(String s:new String[]{left,title,right}) {
            boolean middle=s.equals(title);
            TextView t=Ui.text(a,s,15,middle ? Ui.MUTED : Ui.WHITE,!middle);
            t.setGravity((middle ? Gravity.CENTER : row.getChildCount()==0 ? Gravity.START : Gravity.END)|Gravity.CENTER_VERTICAL);
            row.addView(Blitz.fit(t,11,15,0),new LinearLayout.LayoutParams(0,Ui.dp(a,23),1));
        }
        box.addView(row);
        View strip=new View(a);
        strip.setBackground(Arena.bar(1-p,false,Blitz.AQUA,Blitz.RED));
        box.addView(strip,new LinearLayout.LayoutParams(-1,Ui.dp(a,6)));
        Ui.gap(box,a,3);
    }

    private static void history(Activity a,LinearLayout box,JSONObject g,String snapshot,boolean local) {
        ProbabilityHistory trend=new ProbabilityHistory(g,Instant.now());
        String id=g.optString("game_id");
        if(local && id.matches("[0-9]{4}_[0-9]{2}_[A-Z]{2,3}_[A-Z]{2,3}")) {
            SharedPreferences prefs=a.getSharedPreferences("private_predictions_v1", Context.MODE_PRIVATE);
            trend.restore(prefs.getString(ProbabilityHistory.PREFIX+id,"{}"));
            Instant cutoff=RosterStatus.parse(snapshot);
            trend.saved(prefs.getString(id,"{}"),cutoff);
            trend.saved(prefs.getString(DeviceReport.LAST+id,"{}"),cutoff);
        }
        trend.feed(g,snapshot);
        if(trend.values.isEmpty()) {
            Blitz.center(a,box,"Brak datowanych prognoz dla tego terminu.",Ui.MUTED);
            return;
        }
        String home=g.optString("home_team"),away=g.optString("away_team");
        List<Map.Entry<Instant,Double>> rows=trend.changes();
        int last=rows.size()-1;
        double first=rows.get(0).getValue(), latest=rows.get(last).getValue();
        double delta=(Math.round(latest*1000)-Math.round(first*1000))/10.0;
        String diff=delta==0 ? "bez zmiany" : String.format(MatchDesign.PL,"%+.1f pkt proc.",delta);
        Ui.gap(box,a,5);
        Blitz.center(a,box,"Szanse "+home+" od pierwszej prognozy",Ui.MUTED);
        if(last==0) {
            Ui.gap(box,a,9);
            box.addView(Blitz.title(a,home+"   "+Blitz.pct(first),23,Ui.WHITE));
            String stamp=MainActivity.snapshotDate(rows.get(0).getKey().toString());
            Blitz.center(a,box,"●   "+stamp,Blitz.GOLD);
            Ui.gap(box,a,8);
            Blitz.center(a,box,trend.values.size()==1 ? "Pierwszy pomiar. Wykres pojawi się po zmianie prognozy."
                    : "Bez zmian do "+MainActivity.snapshotDate(trend.values.lastKey().toString())+".",Ui.WHITE);
        } else {
            Blitz.center(a,box,Blitz.pct(first)+"   →   "+Blitz.pct(latest)+"     "+diff,Blitz.GOLD);
            Plot plot=new Plot(a,rows);
            box.addView(plot,new LinearLayout.LayoutParams(-1,Ui.dp(a,84)));
            LinearLayout controls=Ui.row(a);
            TextView prev=Ui.text(a,"‹",28,Ui.CYAN,true), next=Ui.text(a,"›",28,Ui.CYAN,true);
            TextView selected=Ui.text(a,"",14,Ui.WHITE,true);
            prev.setContentDescription("Poprzedni pomiar");
            next.setContentDescription("Następny pomiar");
            selected.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            for(TextView t:new TextView[]{prev,selected,next}) {
                t.setGravity(Gravity.CENTER);
                controls.addView(t,t==selected ? new LinearLayout.LayoutParams(0,-2,1)
                        : new LinearLayout.LayoutParams(Ui.dp(a,48),Ui.dp(a,48)));
            }
            box.addView(controls);
            Runnable show=()->{
                Map.Entry<Instant,Double> point=rows.get(plot.index);
                selected.setText(MainActivity.snapshotDate(point.getKey().toString())+"   ·   "+(plot.index+1)+"/"+rows.size()
                        +"\n"+away+"  "+Blitz.pct(1-point.getValue())+"      "+home+"  "+Blitz.pct(point.getValue()));
                prev.setEnabled(plot.index>0);
                next.setEnabled(plot.index<last);
                prev.setAlpha(prev.isEnabled()?1f:.3f);
                next.setAlpha(next.isEnabled()?1f:.3f);
                plot.invalidate();
            };
            prev.setOnClickListener(v->{if(plot.index>0)plot.index--; show.run();});
            next.setOnClickListener(v->{if(plot.index<last)plot.index++; show.run();});
            show.run();
        }
        Ui.gap(box,a,7);
        Blitz.center(a,box,"Model bazowy przed korektami i głosowaniem SPLOT. Czas polski.",Ui.MUTED);
        String device=trend.deviceChange(home);
        if (!device.isEmpty()) {
            Ui.gap(box,a,6);
            Blitz.center(a,box,device,Ui.CYAN);
        }
    }

    private static final class Plot extends View {
        final List<Map.Entry<Instant,Double>> values;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        int index;
        double min=1, max=0;
        Plot(Activity a,List<Map.Entry<Instant,Double>> rows) {
            super(a);
            values=rows;
            index=rows.size()-1;
            for(Map.Entry<Instant,Double> row:rows) {
                min=Math.min(min,row.getValue());
                max=Math.max(max,row.getValue());
            }
            double padding=Math.max(.015,(max-min)*.1);
            min=Math.max(0,min-padding);
            max=Math.min(1,max+padding);
        }

        @Override protected void onDraw(Canvas c) {
            float edge=Ui.dp(getContext(),8), h=getHeight()-edge*2, w=getWidth()-edge*2;
            paint.setStrokeWidth(1);
            paint.setColor(0x553b779b);
            for(int i=0;i<3;i++) c.drawLine(edge,edge+h*i/2,edge+w,edge+h*i/2,paint);
            float x0=0,y0=0, focusX=0,focusY=0;
            long from=values.get(0).getKey().toEpochMilli();
            long span=values.get(values.size()-1).getKey().toEpochMilli()-from;
            paint.setStrokeWidth(Ui.dp(getContext(),2));
            paint.setColor(Ui.CYAN);
            for(int i=0;i<values.size();i++) {
                Map.Entry<Instant,Double> point=values.get(i);
                float t=span==0 ? (float)i/(values.size()-1) : (float)(point.getKey().toEpochMilli()-from)/span;
                float x=edge+w*t, y=edge+h*(float)((max-point.getValue())/(max-min));
                if(i>0)c.drawLine(x0,y0,x,y,paint);
                c.drawCircle(x,y,edge*.38f,paint);
                if(index==i) { focusX=x; focusY=y; }
                x0=x; y0=y;
            }
            paint.setColor(Blitz.GOLD);
            c.drawCircle(focusX,focusY,edge*.65f,paint);
        }
    }
}
