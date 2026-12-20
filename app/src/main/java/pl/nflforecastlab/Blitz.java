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
    static final int GOLD=0xffffd260, DARK=0xff04101a, AQUA=0xff00bcb8, RED=0xffcd1641;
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
        t.setTypeface(face(c,"bungee"));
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
    private static Bitmap shell,stadium;
    static Bitmap bitmap(Context c,String file){
        try(java.io.InputStream in=c.getAssets().open("blitz/"+file)){
            return BitmapFactory.decodeStream(in);
        }catch(Exception e){return null;}
    }
    static void field(View v){
        if(stadium==null)stadium=bitmap(v.getContext(),"stadium.jpg");
        if(stadium!=null)v.setBackground(new BitmapDrawable(v.getResources(),stadium));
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
    static int helmetColor(String team){
        switch(team){
            case "ARI":case "BUF":case "LAC":case "MIA":case "IND":return 0xffe6edf2;
            case "ATL":case "BAL":case "JAX":case "PIT":return 0xff191c23;
            case "CIN":case "CLE":return 0xffff6610;
            case "GB":return 0xffffbb18;
            case "NO":case "SF":return 0xffd5b47a;
            case "CAR":case "DAL":case "DET":case "LV":case "NE":return 0xffb5c3d2;
            case "CHI":case "HOU":case "SEA":case "TEN":case "DEN":return 0xff182940;
            case "TB":return 0xff756455;
            default:return MatchDesign.teamColor(team);
        }
    }
    static View helmet(Activity a,String team,boolean left,int size){
        FrameLayout frame=new FrameLayout(a);
        int px=Ui.dp(a,size);
        if(shell==null)shell=bitmap(a,"helmet.png");
        ImageView img=new ImageView(a);
        img.setImageBitmap(shell);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if(!left)img.setScaleX(-1);
        int col=helmetColor(team);
        float r=Color.red(col)/210f,g=Color.green(col)/210f,b=Color.blue(col)/210f;
        img.setColorFilter(new ColorMatrixColorFilter(new float[]{
            1,-r,r,0,0, 0,1-g,g,0,0, 0,1-b,b,0,0, 0,0,0,1,0}));
        frame.addView(img,new FrameLayout.LayoutParams(px,px,Gravity.CENTER));
        int d=(int)(px*.42f);
        FrameLayout logo=MatchDesign.logo(a,team,d);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(d,d,Gravity.CENTER);
        logo.setTranslationX((left?-1:1)*px*.193f);
        logo.setTranslationY(-px*.072f);
        TextView fallback=(TextView)logo.getChildAt(1);
        fallback.setTextColor(Color.red(col)+Color.green(col)+Color.blue(col)>450?DARK:Ui.WHITE);
        fallback.setShadowLayer(2,0,1,0x99000000);
        fit(fallback,5,Math.max(7,size/6),0);
        frame.addView(logo,lp);
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        return frame;
    }
    static int width(Activity a){return a.getResources().getConfiguration().screenWidthDp;}
    static LinearLayout helmets(Activity a,String away,String home,SevenPick pick,boolean full){
        LinearLayout row=Ui.row(a);
        int size=full?Math.min(170,(width(a)-42)/2):Math.min(105,(width(a)-110)/2);
        size=Math.max(54,size);
        if(full)field(row);
        for(String code:new String[]{away,home}){
            LinearLayout holder=Ui.column(a);
            holder.setGravity(Gravity.CENTER);
            boolean chosen=code.equals(pick.winner);
            TextView badge=title(a,chosen?"TYP":"",full?14:11,DARK);
            if(chosen)badge.setBackground(Ui.background(GOLD,5,a));
            badge.setContentDescription(chosen?"Typ aplikacji "+MatchDesign.teamName(code):null);
            Ui.gap(holder,a,3);
            holder.addView(badge,new LinearLayout.LayoutParams(Ui.dp(a,full?70:52),Ui.dp(a,full?26:21)));
            holder.addView(helmet(a,code,code.equals(away),size),new LinearLayout.LayoutParams(-1,Ui.dp(a,size*.82f)));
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
        box.addView(helmets(a,away,home,pick,full));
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
            name.setBackground(new Stripe(MatchDesign.teamColor(code)));
            name.setShadowLayer(3,0,2,Color.BLACK);
            unit.addView(name,new LinearLayout.LayoutParams(-1,Ui.dp(a,full?36:28)));
            TextView chance=fit(title(a,pct(left?1-p:p),26,Ui.WHITE),12,full?36:22,0);
            unit.addView(chance,new LinearLayout.LayoutParams(-1,Ui.dp(a,full?52:34)));
            row.addView(unit,weight(-2));
        }
        box.addView(row);
        if(p>=0&&p<=1){
            LinearLayout bar=Ui.row(a);
            for(double value:new double[]{1-p,p}){
                View v=new View(a);v.setBackgroundColor(bar.getChildCount()==0?AQUA:RED);
                bar.addView(v,new LinearLayout.LayoutParams(0,Ui.dp(a,full?11:5),(float)value));
            }
            box.addView(bar);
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
        LinearLayout graph=Ui.row(a);
        for(double val:new double[]{1-p,p}){
            int color=graph.getChildCount()==0?0xff017b7a:0xffb20a36;
            View block=new View(a);block.setBackgroundColor(color);
            graph.addView(block,new LinearLayout.LayoutParams(0,-1,(float)val));
        }
        FrameLayout frame=new FrameLayout(a);
        frame.setBackground(Ui.background(DARK,12,a));frame.setClipToOutline(true);
        frame.addView(graph,new FrameLayout.LayoutParams(-1,-1));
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
            row.setBackground(Ui.background(Ui.SURFACE,8,a));row.setClipToOutline(true);
            for(String side:new String[]{"away","", "home"}){
                boolean mid=side.isEmpty();
                TextView t=Ui.text(a,mid?pair[1]:success(ctx,side,pair[0]),16,Ui.WHITE,true);
                t.setGravity(Gravity.CENTER);
                if(!mid)t.setBackgroundColor("away".equals(side)?0xff007e7b:0xffaa1036);
                row.addView(fit(t,10,mid?16:19,0),new LinearLayout.LayoutParams(0,Ui.dp(a,35),mid?2.3f:1));
            }
            box.addView(row);Ui.gap(box,a,7);
        }
    }
    static void board(Activity a,LinearLayout box,JSONObject game){
        double x=game.optDouble("away_points"),y=game.optDouble("home_points");
        if(!Double.isFinite(x)||!Double.isFinite(y))return;
        Ui.gap(box,a,10);
        LinearLayout field=Ui.column(a);field(field);
        int margin=Ui.dp(a,25);
        field.setPadding(margin,margin,margin,margin);
        LinearLayout board=Ui.column(a);
        GradientDrawable panel=Ui.background(0xf5040b13,7,a);
        panel.setStroke(Ui.dp(a,1),0xffbd9d59);
        board.setBackground(panel);
        board.setPadding(6,Ui.dp(a,8),6,Ui.dp(a,5));
        board.addView(title(a,"Prognoza punktów",15,Ui.WHITE));
        Ui.gap(board,a,5);Ui.divider(board,a);Ui.gap(board,a,5);
        LinearLayout row=Ui.row(a);
        for(String key:new String[]{"away_team","home_team"}){
            TextView name=title(a,MatchDesign.teamName(game.optString(key)),12,Ui.WHITE);
            name.setTypeface(face(a,"graduate"));
            row.addView(fit(name,8,14,0),weight(Ui.dp(a,20)));
        }
        board.addView(row);
        TextView score=title(a,Math.round(x)+"  –  "+Math.round(y),40,GOLD);
        int dot=Math.max(3,Ui.dp(a,2.4f));
        Bitmap tile=Bitmap.createBitmap(dot,dot,Bitmap.Config.ARGB_8888);
        Canvas lamps=new Canvas(tile);
        lamps.drawColor(0xff9a540f);
        Paint bulb=new Paint(Paint.ANTI_ALIAS_FLAG);
        bulb.setColor(0xffffdf7b);
        lamps.drawCircle(dot*.5f,dot*.5f,dot*.43f,bulb);
        score.getPaint().setShader(new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
        score.setShadowLayer(7,0,0,0xafff9000);
        board.addView(fit(score,16,45,0),new LinearLayout.LayoutParams(-1,Ui.dp(a,65)));
        field.addView(board);box.addView(field);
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
        center(a,box,(count==0||count==7?"Wszystkie głosy za ":"Większość głosów za ")+MatchDesign.teamName(pick.winner),GOLD);
        center(a,box,"Głosy wybierają typ i nie zmieniają procentów.",Ui.MUTED);
    }
}
