package pl.nflforecastlab;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** B2. Values always come from the game and the active forecast rules. */
final class Blitz {
    static final int GOLD=0xffffd01b, DARK=0xff04071a, AQUA=0xff00bcb8, RED=0xffcd1641;
    private static final Map<String,Typeface> fonts=new HashMap<>();
    static Typeface face(Context c,String name){
        if(!fonts.containsKey(name)){
            try{fonts.put(name,Typeface.createFromAsset(c.getAssets(),"blitz/"+name+".ttf"));}
            catch(RuntimeException e){fonts.put(name,Typeface.DEFAULT_BOLD);}
        }
        return fonts.get(name);
    }
    static TextView title(Context c,String s,int size,int color){
        TextView t=Ui.text(c,s.toUpperCase(MatchDesign.PL),size,color,false);
        t.getPaint().setFakeBoldText(true);
        t.setIncludeFontPadding(false);
        t.getPaint().setTextSkewX(-.14f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(c,3),0,Ui.dp(c,4),0);
        return t;
    }
    static TextView fit(TextView t,int min,int max,int height){
        t.setMaxLines(1);
        t.setMinHeight(Ui.dp(t.getContext(),height));
        t.setAutoSizeTextTypeUniformWithConfiguration(min,max,1,TypedValue.COMPLEX_UNIT_DIP);
        return t;
    }
    private static LinearLayout.LayoutParams weight(int height){return new LinearLayout.LayoutParams(0,height,1);}
    static Bitmap bitmap(Context c,String file){
        try(java.io.InputStream in=c.getAssets().open("blitz/"+file)){
            return BitmapFactory.decodeStream(in);
        }catch(Exception e){return null;}
    }
    static String city(String code){
        switch(code){
            case "ARI":return "Arizona";case "ATL":return "Atlanta";case "BAL":return "Baltimore";
            case "BUF":return "Buffalo";case "CAR":return "Carolina";case "CHI":return "Chicago";
            case "CIN":return "Cincinnati";case "CLE":return "Cleveland";case "DAL":return "Dallas";
            case "DEN":return "Denver";case "DET":return "Detroit";case "GB":return "Green Bay";
            case "HOU":return "Houston";case "IND":return "Indianapolis";case "JAX":return "Jacksonville";
            case "KC":return "Kansas City";case "LA":case "LAR":case "LAC":return "Los Angeles";
            case "LV":return "Las Vegas";case "MIA":return "Miami";case "MIN":return "Minnesota";
            case "NE":return "New England";case "NO":return "New Orleans";case "NYG":case "NYJ":return "New York";
            case "PHI":return "Philadelphia";case "PIT":return "Pittsburgh";case "SEA":return "Seattle";
            case "SF":return "San Francisco";case "TB":return "Tampa Bay";case "TEN":return "Tennessee";
            case "WAS":case "WSH":return "Washington";default:return "";
        }
    }
    static View helmet(Activity a,String team,boolean left,int size){
        return Arena.helmet(a,team,left,size);
    }
    static int width(Activity a){return a.getResources().getConfiguration().screenWidthDp;}
    static LinearLayout helmets(Activity a,String away,String home,SevenPick pick,boolean full){
        LinearLayout row=Ui.row(a);
        int size=full?Math.min(194,(width(a)-32)/2):Math.min(122,(width(a)-96)/2);
        size=Math.max(54,size);

        for(String code:new String[]{away,home}){
            LinearLayout holder=Ui.column(a);
            holder.setGravity(Gravity.CENTER);
            boolean chosen=pick!=null && code.equals(pick.winner);
            TextView badge=title(a,chosen?"TYP":"",full?14:11,DARK);
            if(chosen)badge.setBackground(Arena.gold(a));
            badge.setContentDescription(chosen?"Typ aplikacji "+MatchDesign.teamName(code):null);
            Ui.gap(holder,a,3);
            if(full)holder.addView(badge,new LinearLayout.LayoutParams(Ui.dp(a,full?70:52),Ui.dp(a,full?26:21)));
            holder.addView(helmet(a,code,code.equals(away),size),new LinearLayout.LayoutParams(-1,Ui.dp(a,size*.82f)));
            if (pick == null) {
                TextView name = fit(title(a, MatchDesign.teamName(code), 16, Ui.WHITE), 9, 16, 0);
                holder.addView(name, new LinearLayout.LayoutParams(-1, Ui.dp(a, 25)));
                Ui.gap(holder, a, 5);
            } else if(!full){
                TextView pickTag=Ui.text(a,chosen?"✓ TYP · "+MatchDesign.teamName(code).toUpperCase(MatchDesign.PL):"",14,DARK,true);
                pickTag.getPaint().setTextSkewX(-.14f);
                pickTag.setGravity(Gravity.CENTER);
                if(chosen)pickTag.setBackground(Arena.gold(a));
                holder.addView(fit(pickTag,9,15,0),new LinearLayout.LayoutParams(Ui.dp(a,size),Ui.dp(a,21)));
            }
            row.addView(holder,weight(-2));
        }
        return row;
    }
    static final class Stripe extends Drawable{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int color;
        Stripe(int c){color=c;}
        public void draw(Canvas c){
            Rect z=getBounds();float w=z.width(),h=z.height();
            if(w<=0||h<=0)return;
            Path p=new Path();p.moveTo(h*.25f,0);p.lineTo(w,0);p.lineTo(w-h*.25f,h);p.lineTo(0,h);p.close();
            paint.setShader(new LinearGradient(0,0,w,0,color,0xdd05121e,Shader.TileMode.CLAMP));c.drawPath(p,paint);
        }
        public void setAlpha(int a){paint.setAlpha(a);}
        public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static String pct(double val){return Double.isFinite(val)&&val>=0&&val<=1?String.format(MatchDesign.PL,"%.1f%%",val*100):"—";}
    static void teams(Activity a,LinearLayout box,JSONObject game,boolean full){
        String away=game.optString("away_team"),home=game.optString("home_team");
        SevenPick pick=SevenPick.of(game);double p=RosterOdds.probability(game);
        LinearLayout matchup=helmets(a,away,home,pick,full);
        if(full){
            MatchStage.venue(a,box,game);
            MatchStage.prepare(a,matchup,game,true);
        }
        box.addView(matchup);
        LinearLayout row=Ui.row(a);
        for(String code:new String[]{away,home}){
            boolean left=code.equals(away);
            LinearLayout unit=Ui.column(a);
            unit.setGravity(Gravity.CENTER);
            int pad=Ui.dp(a,3);unit.setPadding(pad,0,pad,0);
            if(full){
                TextView city=Ui.text(a,city(code).toUpperCase(MatchDesign.PL),14,left?0xff61e4df:0xffff8494,true);
                city.setLetterSpacing(.12f);city.setGravity(Gravity.CENTER);
                unit.addView(fit(city,10,15,23),new LinearLayout.LayoutParams(-1,Ui.dp(a,23)));
            }
            TextView name=fit(title(a,MatchDesign.teamName(code),20,Ui.WHITE),8,full?23:16,0);
            if(full)name.setBackground(new Stripe(Arena.color(code)));
            name.setShadowLayer(3,0,2,Color.BLACK);
            unit.addView(name,new LinearLayout.LayoutParams(-1,Ui.dp(a,full?36:23)));
            TextView chance=fit(title(a,pct(left?1-p:p),26,Ui.WHITE),12,full?36:22,0);
            unit.addView(chance,new LinearLayout.LayoutParams(-1,Ui.dp(a,full?52:34)));
            row.addView(unit,weight(-2));
        }
        box.addView(row);
        if(p>=0&&p<=1){
            View bar=new View(a);
            int l=full?AQUA:Arena.accent(away),r=full?RED:Arena.accent(home);
            if(l==r){l=AQUA;r=RED;}
            bar.setBackground(Arena.bar(1-p,false,l,r));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Ui.dp(a,full?12:10));
            lp.setMargins(Ui.dp(a,6),0,Ui.dp(a,6),Ui.dp(a,6));
            box.addView(bar,lp);
        }
    }
    static void section(Activity a,LinearLayout box,String one,String two){
        Ui.gap(box,a,16);Ui.divider(box,a);Ui.gap(box,a,12);
        TextView t=title(a,one+" "+two,18,Ui.WHITE);
        android.text.SpannableString s=new android.text.SpannableString(t.getText());
        s.setSpan(new android.text.style.ForegroundColorSpan(GOLD),one.length()+1,s.length(),33);
        t.setText(s);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        box.addView(fit(t,11,19,0),new LinearLayout.LayoutParams(-1,Ui.dp(a,32)));Ui.gap(box,a,6);
    }
    static void center(Activity a,LinearLayout box,String s,int color){
        TextView t=Ui.text(a,s,16,color,false);t.setGravity(Gravity.CENTER);
        box.addView(t,new LinearLayout.LayoutParams(-1,-2));
    }
    static void strip(Activity a,LinearLayout box,String label,double p){
        LinearLayout row=Ui.row(a);
        row.addView(Ui.text(a,label,15,Ui.WHITE,false),weight(-2));
        FrameLayout frame=new FrameLayout(a);
        frame.setBackground(Arena.bar(1-p,false,AQUA,RED));
        LinearLayout text=Ui.row(a);
        for(double value:new double[]{1-p,p}){
            TextView t=Ui.text(a,pct(value),16,Ui.WHITE,true);t.setGravity(Gravity.CENTER);
            text.addView(fit(t,11,16,0),weight(-1));
        }
        frame.addView(text,new FrameLayout.LayoutParams(-1,-1));
        row.addView(frame,new LinearLayout.LayoutParams(0,Ui.dp(a,25),2));
        box.addView(row);Ui.gap(box,a,9);
    }
    static String success(JSONObject ctx,String side,String key){
        JSONObject x=ctx==null?null:ctx.optJSONObject(side);
        x=x==null?null:x.optJSONObject("offense");
        x=x==null?null:x.optJSONObject(key);
        if(x==null||x.optInt("plays")<=0)return "—";
        return pct(x.optDouble("successful_plays")/x.optInt("plays"));
    }
    static void attack(Activity a,LinearLayout box,JSONObject game){
        JSONObject ctx=game.optJSONObject("preweek_context");
        if(ctx==null)return;
        section(a,box,"Skuteczność","ataku");
        for(String[] pair:new String[][]{{"all","Udane zagrania"},{"red_zone","W red zone"},{"third_long","Długie trzecie próby"}}){
            LinearLayout row=Ui.row(a);
            row.setBackground(Arena.bar(.5,true,AQUA,RED));
            for(String side:new String[]{"away","", "home"}){
                boolean mid=side.isEmpty();
                TextView t=Ui.text(a,mid?pair[1]:success(ctx,side,pair[0]),16,Ui.WHITE,true);
                t.setGravity(Gravity.CENTER);
                t.getPaint().setTextSkewX(-.14f); t.setShadowLayer(3,0,2,Color.BLACK);
                row.addView(fit(t,10,mid?16:19,0),new LinearLayout.LayoutParams(0,Ui.dp(a,35),mid?2.1f:1));
            }
            box.addView(row);Ui.gap(box,a,7);
        }
    }
    static void board(Activity a,LinearLayout box,JSONObject game){
        double x=game.optDouble("away_points"),y=game.optDouble("home_points");
        if(!Double.isFinite(x)||!Double.isFinite(y))return;
        Ui.gap(box,a,10);
        box.addView(new Arena.Scoreboard(a,game),new LinearLayout.LayoutParams(-1,-2));
    }
    static void votes(Activity a,LinearLayout box,JSONObject game,SevenPick pick){
        if(!pick.voted)return;
        String away=game.optString("away_team"),home=game.optString("home_team");
        JSONObject ballot=game.optJSONObject("splot_seven_v1");
        if(ballot==null)return;
        section(a,box,"Głosowanie","SPLOT");
        LinearLayout helmets=Ui.row(a);int count=0;
        int size=Math.min(60,(width(a)-34)/7);
        for(String key:new String[]{"v1","v4","v5","v6","v7","v8","v12"}){
            String team=ballot.optString(key);
            boolean left=team.equals(away);if(left)count++;
            helmets.addView(helmet(a,team,left,size),weight(Ui.dp(a,size)));
        }
        TextView total=title(a,count+" : "+(7-count),34,GOLD);
        total.setContentDescription(away+" "+count+" głosów, "+home+" "+(7-count)+" głosów");
        box.addView(total);box.addView(helmets);
        center(a,box,(count==0||count==7?"Wszystkie głosy za ":"Większość głosów za ")+MatchDesign.teamName(pick.original),GOLD);
        center(a,box,pick.switched ? "Po korekcie punktowej typem jest "+pick.winner+"." : "Głosy wybierają typ i nie zmieniają procentów.",Ui.MUTED);
    }
}
