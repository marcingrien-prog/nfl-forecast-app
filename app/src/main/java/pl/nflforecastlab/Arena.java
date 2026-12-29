package pl.nflforecastlab;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

final class Arena {
    static final int GOLD=0xffffd260;
    static final Map<String,Bitmap> images=new HashMap<>();
    static Bitmap art(Context c,String key){
        if(!images.containsKey(key))images.put(key,Blitz.bitmap(c,key+".webp"));
        return images.get(key);
    }
    // One cached portrait pitch anchored to the window, independent of scrolling content.
    static void backdrop(View root){
        Bitmap field=art(root.getContext(),"nightfield");
        if(field==null){root.setBackgroundColor(Ui.BG);return;}
        root.setBackground(new Layer(){
            final RectF target=new RectF();
            Shader tint;
            @Override protected void onBoundsChange(Rect bounds){
                if(bounds.isEmpty())return;
                float scale=Math.max(bounds.width()/(float)field.getWidth(),bounds.height()/(float)field.getHeight());
                float w=scale*field.getWidth(),h=scale*field.getHeight();
                float x=bounds.exactCenterX()-w/2,y=bounds.top+(bounds.height()-h)*.59f;
                target.set(x,y,x+w,y+h);
                // Dim floodlights and touchlines, keep the stands visible through the gaps.
                tint=new LinearGradient(0,bounds.top,0,bounds.bottom,
                        new int[]{0x53031122,0x74031122,0xb9031122,0xa2031122,0xc3031122,0xd1031122},
                        new float[]{0f,.26f,.41f,.53f,.7f,1f},Shader.TileMode.CLAMP);
            }
            @Override public void draw(Canvas canvas){
                if(target.isEmpty())return;
                paint.setShader(null);
                canvas.drawBitmap(field,null,target,paint);
                paint.setShader(tint);
                canvas.drawRect(getBounds(),paint);
            }
        });
    }
    static final List<String> teams=Arrays.asList(("CIN CAR MIA GB JAX HOU CLE BUF BAL PIT IND TEN KC LV DEN LAC "+
        "NE NYJ DAL NYG PHI WAS CHI DET MIN ATL NO TB ARI LA SF SEA").split(" "));
    static final List<String> reverse=Arrays.asList("GB BAL KC LV NYJ NYG CHI SF PIT HOU WAS TEN CAR JAX CIN MIA".split(" "));
    static View helmet(Activity a,String team,boolean left,int size){
        String key=team.equals("LAR")?"LA":team.equals("WSH")?"WAS":team;
        int n=teams.indexOf(key),r=left?-1:reverse.indexOf(key);
        if(n<0)return MatchDesign.logo(a,team,size);
        boolean flip=!left&&r<0;
        Bitmap page=art(a,r>=0?"reverse":n<16?"afc":"nfc");
        int tile=r>=0?r:n%16;
        int col=tile%4,row=tile/4;
        int w=page.getWidth(),h=page.getHeight();
        Rect src=new Rect(col*w/4+1,row*h/4+1,(col+1)*w/4-1,(row+1)*h/4-1);
        return new View(a){
            final Paint p=new Paint(3);
            @Override protected void onDraw(Canvas c){
                float scale=Math.min(getWidth()*.98f/src.width(),getHeight()*.98f/src.height());
                float x=scale*src.width()/2,y=scale*src.height()/2;
                c.translate(getWidth()/2f,getHeight()/2f);
                if(flip)c.scale(-1,1);
                c.drawBitmap(page,src,new RectF(-x,-y,x,y),p);
            }
        };
    }
    static int color(String team){
        switch(team){
            case "JAX":return 0xff008c92;case "HOU":return 0xffb40030;
            case "CIN":return 0xfff6590a;case "CAR":return 0xff0088c5;
            case "MIA":return 0xff009f9e;case "GB":return 0xff106539;
            default:return MatchDesign.teamColor(team);
        }
    }
    static int accent(String team){
        switch(team){case "GB":case "PIT":return 0xffffc32e;case "JAX":case "MIA":return 0xff00cbc4;
            case "HOU":return 0xffee123e;case "CAR":return 0xff14b2fa;default:return color(team);}
    }
    static GradientDrawable gold(Context c){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xffffc41a,0xffffed83,0xffffc41a});
        g.setCornerRadius(Ui.dp(c,5));return g;
    }
    static void banner(Activity a,LinearLayout content){
        ImageView v=new ImageView(a);
        v.setAdjustViewBounds(true);
        v.setImageBitmap(art(a,"banner"));
        v.setContentDescription("NFL Prognozy · GPT");
        content.addView(v,new LinearLayout.LayoutParams(-1,MatchSchedule.compact(a)?Ui.dp(a,76):-2));
    }

    static abstract class Layer extends Drawable {
        final Paint paint=new Paint(3);
        public void setAlpha(int a){paint.setAlpha(a);}
        public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static Drawable rivalry(Context c,String away,String home){
        Bitmap fabric=art(c,"grain");
        return new Layer(){
            public void draw(Canvas cv){
                int w=getBounds().width(),h=getBounds().height();
                if(w*h==0)return;
                float split=w*.5f,offset=w*.105f;
                Path left=new Path();left.moveTo(0,0);left.lineTo(split+offset,0);left.lineTo(split-offset,h);left.lineTo(0,h);left.close();
                paint.setColor(color(home));cv.drawRect(getBounds(),paint);paint.setColor(color(away));cv.drawPath(left,paint);
                paint.setAlpha(210);paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
                cv.drawBitmap(fabric,null,getBounds(),paint);
                paint.setXfermode(null);paint.setAlpha(255);
                paint.setShader(new LinearGradient(0,0,0,h,new int[]{0x05000000,0x39000000,0xee020710},null,Shader.TileMode.CLAMP));
                cv.drawRect(getBounds(),paint);paint.setShader(null);
                paint.setColor(GOLD);paint.setStrokeWidth(Ui.dp(c,1));cv.drawLine(split+offset,0,split-offset,h,paint);
            }
        };
    }
    static Drawable bar(double share,boolean comparison,int a,int b){
        return new Layer(){
            final RectF bounds=new RectF();
            final Path clip=new Path();
            void gradient(Canvas cv,float h,int start,int end,int light,int dark){
                paint.setShader(new LinearGradient(0,0,0,h,new int[]{light,dark,light},new float[]{0f,.78f,1f},Shader.TileMode.CLAMP));
                cv.drawRect(start,0,end,h,paint);paint.setShader(null);
            }
            public void draw(Canvas cv){
                int w=getBounds().width(),h=getBounds().height();
                if(w<=0||h<=0)return;
                float radius=comparison?h*.23f:h*.5f;
                bounds.set(1,1,w-1,h-1);
                clip.reset();clip.addRoundRect(bounds,radius,radius,Path.Direction.CW);
                cv.save();cv.clipPath(clip);
                paint.setStyle(Paint.Style.FILL);
                int x=(int)Math.round(w*share);
                gradient(cv,h,0,x,a,shade(a,.55f));
                gradient(cv,h,x,w,b,shade(b,.56f));
                if(comparison){
                    Path p=new Path();p.moveTo(.27f*w,0);p.lineTo(.77f*w,0);p.lineTo(.73f*w,h);p.lineTo(.23f*w,h);p.close();
                    paint.setShader(new LinearGradient(0,0,0,h,0xff293949,0xff03101d,Shader.TileMode.CLAMP));
                    cv.drawPath(p,paint);paint.setShader(null);
                }
                paint.setShader(new LinearGradient(0,0,0,h*.36f,0x73ffffff,0x00ffffff,Shader.TileMode.CLAMP));
                cv.drawRect(bounds,paint);paint.setShader(null);cv.restore();
                paint.setStyle(Paint.Style.STROKE);paint.setColor(0xbbf6ffff);paint.setStrokeWidth(Math.max(1,w/300f));
                cv.drawRoundRect(bounds,radius,radius,paint);paint.setStyle(Paint.Style.FILL);
            }
        };
    }
    static Drawable underline(Context c){
        return new Layer(){
            public void draw(Canvas cv){
                int y=getBounds().bottom;
                paint.setColor(GOLD);
                cv.drawRect(8,y-Ui.dp(c,3),getBounds().right-8,y,paint);
            }
        };
    }
    static int shade(int col,float k){return Color.rgb((int)(Color.red(col)*k),(int)(Color.green(col)*k),(int)(Color.blue(col)*k));}

    // Coordinates in the original 498 x 288 stadium frame. Only the housing and lights are artwork.
    static final class Scoreboard extends View {
        final Bitmap frame;
        final String away,home;
        final int first,second;
        final Paint paint=new Paint(3);
        final Typeface type;
        static final int[][] NUM={
            {14,17,17,17,17,17,14},{4,12,4,4,4,4,14},{14,17,1,6,8,16,31},
            {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
            {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},{14,17,17,15,1,1,14}};
        Scoreboard(Context c,JSONObject g){
            super(c);frame=art(c,"scoreboard");type=Blitz.face(c,"barlow");
            away=MatchDesign.teamName(g.optString("away_team")).toUpperCase(Locale.ROOT);
            home=MatchDesign.teamName(g.optString("home_team")).toUpperCase(Locale.ROOT);
            first=(int)Math.round(g.optDouble("away_points"));second=(int)Math.round(g.optDouble("home_points"));
            setContentDescription("Prognoza punktów. "+away+" "+first+", "+home+" "+second);
        }
        protected void onMeasure(int ws,int hs){int w=MeasureSpec.getSize(ws);setMeasuredDimension(w,Math.round(w*288f/498));}
        void label(Canvas c,String name,float x){
            paint.setTextSize(34);paint.setTextSkewX(-.15f);paint.setTypeface(type);paint.setTextAlign(Paint.Align.CENTER);
            paint.setFakeBoldText(true);paint.setColor(Color.WHITE);
            float length=paint.measureText(name);
            if(length>175)paint.setTextSize(34*175/length);
            c.drawText(name,x,131,paint);
        }
        void lamp(Canvas c,float x,float y,float unit){
            for(int i=0;i<2;i++)for(int j=0;j<2;j++){
                float xx=x+(i-.5f)*unit*.5f,yy=y+(j-.5f)*unit*.5f;
                paint.setColor(0x55ff8800);c.drawCircle(xx,yy,unit*.52f,paint);
                paint.setColor(0xffffb636);c.drawCircle(xx,yy,unit*.247f,paint);
                paint.setColor(0xfffff7b0);c.drawCircle(xx,yy,unit*.175f,paint);
            }
        }
        void digits(Canvas c,int value,float center){
            String str=Integer.toString(Math.max(0,value));
            float u=Math.min(10,169f/(str.length()*6));
            for(int k=0;k<str.length();k++){
                int[] rows=NUM[str.charAt(k)-'0'];
                for(int y=0;y<7;y++)for(int x=0;x<5;x++)if((rows[y]&(16>>x))!=0)
                    lamp(c,center+(x-2+6*k-3*(str.length()-1))*u,180+(y-3)*u,u);
            }
        }
        protected void onDraw(Canvas c){
            c.scale(getWidth()/498f,getHeight()/288f);
            c.drawBitmap(frame,null,new Rect(0,0,498,288),paint);
            paint.setColor(0xff040a11);c.drawRect(57,101,442,226,paint);
            paint.setColor(0xff11151b);
            for(int i=61;i<441;i+=5)for(int j=105;j<225;j+=5)c.drawCircle(i,j,1.3f,paint);
            label(c,away,149);label(c,home,349);
            digits(c,first,149);digits(c,second,349);
            for(int x=239;x<=259;x+=10)lamp(c,x,180,10);
        }
    }
}
