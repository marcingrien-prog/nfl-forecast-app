package pl.nflforecastlab;

import android.app.Activity;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import static pl.nflforecastlab.Broadcast.*;

/** Shared editorial elements outside the forecast carousel. */
final class LeaguePanels {
    private final Broadcast ui;
    private final Activity a;
    private final LinearLayout body;

    LeaguePanels(Activity activity,LinearLayout content){
        ui=new Broadcast(activity);
        a=activity;
        body=content;
    }

    private void label(Broadcast.Stage scene,String text,int size,int tone,double y,double w,double h){
        TextView t=scene.text(text,size,tone,.032,y,w,h);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
    }

    void cover(int kind,String section,String title,String caption,int dp){
        Broadcast.Stage f=ui.new Stage(kind);
        label(f,"///   "+section,18,WHITE,.07,.63,.19);
        label(f,title,dp>130?65:41,GOLD,.235,.63,.46);
        label(f,caption,17,ICE,.71,.64,.20);
        body.addView(f,new LinearLayout.LayoutParams(-1,ui.dp(dp)));
    }

    void stats(String[] labels,String[] values,int[] inks){
        LinearLayout row=Ui.row(a);
        row.setBackgroundColor(Ui.PANEL);
        for(int i=0;i<values.length;i++){
            if(i>0)row.addView(ui.font("/",36,0xff585b8a),ui.dp(17),ui.dp(62));
            LinearLayout col=Ui.column(a);
            ui.line(col,values[i],31,inks[i],37);
            ui.line(col,labels[i],14,SOFT,23);
            row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(row,new LinearLayout.LayoutParams(-1,ui.dp(74)));
    }

    void result(JSONObject g,String day,boolean lead,Runnable replay){
        String away=g.optString("away_team"),home=g.optString("home_team");
        String left=g.optString("away_score"),right=g.optString("home_score");
        int x=g.optInt("away_score"),y=g.optInt("home_score");
        int road=x>y?GOLD:WHITE,host=y>x?GOLD:WHITE;
        String description="Powtórka "+away+" "+left+" – "+right+" "+home;
        if(lead){
            Broadcast.Stage f=ui.new Stage(1).matchup(away,home);
            f.text("///   WYNIKI",22,GOLD,.01,.006,.32,.14);
            f.text(day.toUpperCase(MatchDesign.PL),16,SOFT,.33,.013,.66,.13);
            f.text("KONIEC",15,WHITE,.33,.29,.34,.105);
            f.text(left+" – "+right,41,WHITE,.286,.396,.428,.21).setBackground(ui.slash(0xe0050a21));
            f.text(ui.team(away),31,road,.008,.714,.482,.145);
            f.text(ui.team(home),31,host,.51,.714,.482,.145);
            f.text("ZOBACZ POWTÓRKĘ   →",17,GOLD,.12,.864,.76,.119);
            ui.action(f,description,replay);
            body.addView(f,new LinearLayout.LayoutParams(-1,ui.dp(Math.min(280,Math.max(216,(int)(Blitz.width(a)*.67))))));
            return;
        }
        LinearLayout row=Ui.row(a);
        row.setBackgroundColor(Ui.PANEL);
        int px=ui.dp(46);
        row.addView(Arena.helmet(a,away,true,46),px,px);
        row.addView(ui.font(away,20,road),new LinearLayout.LayoutParams(0,px,1));
        row.addView(ui.font(left,28,road),new LinearLayout.LayoutParams(0,px,.8f));
        row.addView(ui.font("–",20,SOFT),ui.dp(16),px);
        row.addView(ui.font(right,28,host),new LinearLayout.LayoutParams(0,px,.8f));
        row.addView(ui.font(home,20,host),new LinearLayout.LayoutParams(0,px,1));
        row.addView(Arena.helmet(a,home,false,46),px,px);
        row.addView(ui.font("›",24,ICE),ui.dp(20),px);
        ui.action(row,description,replay);
        body.addView(row,new LinearLayout.LayoutParams(-1,ui.dp(60)));
        Ui.divider(body,a);
    }
}
