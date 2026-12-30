package pl.nflforecastlab;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Native text, club portraits and controls over illustration plates, in relative coordinates. */
final class Broadcast {
    static final int GOLD=0xffffd01b, ICE=0xffe6c6ff, VIOLET=0xffac6dff, PEACH=0xffffdbb2,
        RED=0xffff635c, INK=0xff04071a, WHITE=0xfffafaff, SOFT=0xffc7cce3, GREEN=0xff61edbe;
    final Activity a;
    Broadcast(Activity activity){a=activity;}
    int dp(float d){return Ui.dp(a,d);}
    String team(String code){return MatchDesign.teamName(code).toUpperCase(MatchDesign.PL);}
    TextView font(String s,int size,int color){
        TextView t=Ui.text(a,s,size,color,true);
        t.setGravity(Gravity.CENTER);
        t.getPaint().setTextSkewX(-.14f);
        t.setIncludeFontPadding(false);
        t.setPadding(dp(4),0,dp(5),0);
        t.setShadowLayer(dp(4),0,dp(2),0xef010314);
        return Blitz.fit(t,9,size,0);
    }
    void action(View v,String desc,Runnable onClick){
        v.setFocusable(true);v.setContentDescription(desc);v.setOnClickListener(x->onClick.run());
    }
    TextView line(LinearLayout b,String s,int size,int color,int height){
        TextView t=font(s,size,color);
        b.addView(t,new LinearLayout.LayoutParams(-1,dp(height)));return t;
    }
    TextView note(LinearLayout b,String s,int color){
        TextView t=Ui.text(a,s,16,color,false);
        t.setPadding(dp(10),dp(5),dp(10),dp(6));b.addView(t);return t;
    }
    void title(LinearLayout b,String s){
        TextView t=line(b,"///   "+s.toUpperCase(MatchDesign.PL),24,GOLD,44);
        t.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
    }
    Drawable slash(int tone){
        return new Arena.Layer(){
            final Path path=new Path();
            @Override public void draw(Canvas c){
                Rect b=getBounds();float d=b.height()*.28f;
                path.reset();path.moveTo(b.left+d,b.top);path.lineTo(b.right,b.top);
                path.lineTo(b.right-d,b.bottom);path.lineTo(b.left,b.bottom);path.close();
                paint.setColor(tone);c.drawPath(path,paint);
            }
        };
    }
    TextView button(String s,Runnable run){
        TextView t=font(s+"    →",22,INK);
        t.setBackground(slash(GOLD));t.setShadowLayer(0,0,0,0);
        t.setPadding(dp(18),0,dp(18),0);action(t,s,run);return t;
    }
    void cta(LinearLayout b,String s,Runnable r){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));
        lp.setMargins(dp(6),dp(8),dp(6),dp(8));b.addView(button(s,r),lp);
    }
    void link(LinearLayout b,String s,String sub,int tone,Runnable run){
        LinearLayout row=Ui.row(a);
        row.setMinimumHeight(dp(56));row.setBackgroundColor(0xc50d132c);
        row.addView(font("///",19,tone),dp(40),dp(44));
        LinearLayout label=Ui.column(a);
        TextView text=Ui.text(a,s,18,WHITE,true);
        text.getPaint().setTextSkewX(-.1f);label.addView(text);
        if(!sub.isEmpty())label.addView(Ui.text(a,sub,14,tone,false));
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(font("›",27,tone),dp(32),dp(44));
        row.setFocusable(true);row.setOnClickListener(v->run.run());
        b.addView(row);Ui.divider(b,a);
    }
    void options(LinearLayout b,String[] labels,int selected,IntConsumer change){
        LinearLayout buttons=Ui.row(a);
        buttons.setBackgroundColor(0xdb080c23);
        for(int i=0;i<labels.length;i++){
            int index=i;
            TextView t=font(labels[i],16,i==selected?GOLD:WHITE);
            if(i==selected)t.setBackground(Arena.underline(a));
            t.setSelected(i==selected);
            action(t,labels[i],()->change.accept(index));
            buttons.addView(t,new LinearLayout.LayoutParams(0,dp(46),1));
        }
        b.addView(buttons);
    }
    View share(double probability){
        View strip=new View(a);
        if(probability>=0&&probability<=1)strip.setBackground(Arena.bar(1-probability,false,VIOLET,GOLD));
        return strip;
    }
    /** The plate is decorative. All actionable elements remain separate Android targets. */
    final class Stage extends ViewGroup {
        final ArrayList<RectF> positions=new ArrayList<>();
        final Paint paint=new Paint(3);
        final Bitmap photo;
        final Rect src;
        final int type;
        final RectF dst=new RectF();
        Shader shade;
        float startX,startY;
        IntConsumer flip;
        boolean swipe,snow,wet;
        void precipitation(int code){
            snow=(code>=71&&code<=77)||code==85||code==86;
            wet=snow||(code>=51&&code<=67)||(code>=80&&code<=82)||code>=95;
        }
        Bitmap visitor,host;
        final RectF roadBox=new RectF(),homeBox=new RectF();
        Shader stadiumShade,roadLight,homeLight;
        int leftColor,rightColor;
        Stage(int kind){
            super(a);
            type=kind;
            setWillNotDraw(false);setBackgroundColor(INK);
            photo=kind<0 ? null : Arena.art(a,kind>=5&&kind<=8?"desk":kind==4?"studio":"kickoff");
            if(photo==null)src=null;
            else if(kind>=4&&kind<=8){
                int tile=kind==4?3:kind-5,x=tile%2,y=tile/2,w=photo.getWidth()/2,h=photo.getHeight()/2;
                src=new Rect(x*w+2,y*h+2,(x+1)*w-2,(y+1)*h-2);
            }else{
                int h=photo.getHeight()/2,y=kind==9?h:0;
                src=new Rect(0,y+2,photo.getWidth(),y+h-2);
            }
        }
        Stage matchup(String away,String home){
            if(away!=null){
                visitor=TeamArt.player(a,away,true);
                leftColor=Arena.accent(away);
            }
            if(home!=null){
                host=TeamArt.player(a,home,false);
                rightColor=Arena.accent(home);
            }
            return this;
        }
        void at(View v,double x,double y,double w,double h){
            positions.add(new RectF((float)x,(float)y,(float)(x+w),(float)(y+h)));
            addView(v,new ViewGroup.LayoutParams(-1,-1));
        }
        TextView text(String s,int size,int color,double x,double y,double w,double h){
            TextView t=font(s,size,color);at(t,x,y,w,h);return t;
        }
        @Override protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            if(type==0)h=Math.max(h,dp(530));
            setMeasuredDimension(w,h);
            for(int i=0;i<positions.size();i++){
                RectF r=positions.get(i);
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.round(w*r.width()),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round(h*r.height()),MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
            for(int i=0;i<positions.size();i++){
                RectF r=positions.get(i);View v=getChildAt(i);
                int x=Math.round(getWidth()*r.left),y=Math.round(getHeight()*r.top);
                v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());
            }
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent e){
            if(flip==null)return false;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                startX=e.getX();startY=e.getY();swipe=false;
            }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&Math.abs(e.getX()-startX)>dp(14)
                    &&Math.abs(e.getX()-startX)>1.4*Math.abs(e.getY()-startY)){
                requestDisallowInterceptTouchEvent(true);swipe=true;return true;
            }
            return false;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(flip==null)return super.onTouchEvent(e);
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE)onInterceptTouchEvent(e);
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                if(swipe&&Math.abs(e.getX()-startX)>dp(40))flip.accept(e.getX()<startX?1:-1);
                else if(!swipe)performClick();
            }
            return true;
        }
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            if(w<=0||h<=0)return;
            if(photo==null)return;
            // Keep the photographic aspect ratios even on narrow and landscape phones.
            float size=type==0?.58f*h:h;
            float scale=Math.max(w/(float)src.width(),size/src.height());
            float width=scale*src.width(),height=scale*src.height();
            float x=(w-width)/2f, y=(size-height)*.5f+(type==0?.147f*h:0);
            dst.set(x,y,x+width,y+height);
            if(type>=5){
                shade=new LinearGradient(0,0,w,0,new int[]{0xdb04071a,0x9904071a,0x0004071a},
                    new float[]{0,.39f,.79f},Shader.TileMode.CLAMP);
                return;
            }
            if(type==0){
                stadiumShade=vertical(h,new int[]{INK,0x1504071a,0x0004071a,INK},
                        new float[]{.15f,.31f,.55f,.725f});
            }else if(type!=4)stadiumShade=vertical(h,new int[]{0xf604071a,0x3804071a,0x2004071a,INK},
                    new float[]{0,.34f,.65f,1});
            if(visitor==null&&host==null)return;
            boolean solo=type==2||type==3;
            float top=type==0?.231f*h:solo?.035f*h:.18f*h;
            float span=type==0?Math.min(.567f*w,.303f*h):solo?Math.min(.48f*w,.8f*h):Math.min(.44f*w,.58f*h);
            float inset=type==0?span*.13f:solo?0:span*.15f;
            float bottom=top+span*4/3;
            roadBox.set(-inset,top,span-inset,bottom);
            homeBox.set(w-span+inset,top,w+inset,bottom);
            if(visitor!=null)roadLight=light(span*.4f,top+span*.65f,span,leftColor);
            if(host!=null)homeLight=light(w-span*.4f,top+span*.65f,span,rightColor);
            float end=Math.min(bottom/h,1);
            if(solo){
                float gradient=span*1.35f;
                shade=new LinearGradient(visitor==null?w:0,0,visitor==null?w-gradient:gradient,0,
                        new int[]{0x0004071a,0x1204071a,0xe204071a,INK},new float[]{0,.44f,.83f,1},Shader.TileMode.CLAMP);
            }else shade=vertical(h,new int[]{0x0004071a,0x7904071a,INK},
                    new float[]{end-.128f,end-.052f,end});
        }
        private Shader vertical(float h,int[] colors,float[] at){
            return new LinearGradient(0,0,0,h,colors,at,Shader.TileMode.CLAMP);
        }
        private Shader light(float x,float y,float radius,int color){
            return new RadialGradient(x,y,radius,0x99000000|(color&0xffffff),color&0xffffff,Shader.TileMode.CLAMP);
        }
        private void wash(Canvas c, Shader shader){
            if(shader==null)return;
            paint.setShader(shader);c.drawRect(0,0,getWidth(),getHeight(),paint);
            paint.setShader(null);
        }
        @Override protected void onDraw(Canvas c){
            if(photo==null)return;
            paint.setShader(null);paint.setColor(Color.WHITE);
            c.drawBitmap(photo,src,dst,paint);
            wash(c,stadiumShade);
            wash(c,roadLight);wash(c,homeLight);
            if(visitor!=null)c.drawBitmap(visitor,null,roadBox,paint);
            if(host!=null)c.drawBitmap(host,null,homeBox,paint);
            wash(c,shade);
            if(wet&&ValueAnimator.areAnimatorsEnabled()&&isShown()&&hasWindowFocus()){
                long t=android.os.SystemClock.uptimeMillis();
                paint.setColor(0x4ac6d3ff);
                for(int i=0;i<38;i++){
                    float y=((i*487+t/(snow?5:2))%1543)/1543f*getHeight();
                    if(y<.17f*getHeight()||y>.68f*getHeight())continue;
                    float x=((i*367)%981)/981f*getWidth();
                    if(snow)c.drawCircle(x,y,dp(1.7f),paint);else c.drawLine(x,y,x-dp(1),y+dp(7),paint);
                }
                postInvalidateDelayed(48);
            }
        }
    }
    void home(LinearLayout b,JSONObject g,int index,int count,IntConsumer flip,Runnable calendar,Runnable center,Runnable detail,String note,boolean local){
        String away=g.optString("away_team"),home=g.optString("home_team");
        Stage frame=new Stage(0).matchup(away,home);
        if(local&&detail!=null){
            JSONObject weather=StudioContext.weather(new StudioModel(g,StudioData.read(a),true),java.time.Instant.now());
            if(weather!=null)frame.precipitation(weather.optInt("code"));
        }
        if(count>1)frame.flip=flip;
        String round=MainActivity.playoffLabel(g.optString("game_type"));
        if(round.isEmpty())round=g.optInt("week")+". KOLEJKA";
        frame.text("NFL  PROGNOZY",20,WHITE,.009,.005,.32,.068);
        frame.text("GPT",20,GOLD,.321,.005,.104,.068);
        action(frame.text("Strefa",16,ICE,.45,.005,.19,.068),"Strefa kolejki",center);
        View calendarIcon=new NavigationIcon(a,0,WHITE);
        calendarIcon.setOnClickListener(v->calendar.run());
        frame.at(calendarIcon,.657,.023,.056,.031);
        action(frame.text(round,16,WHITE,.715,.005,.285,.068),"Otwórz terminarz",calendar);
        frame.text(MatchDesign.dateLine(g).toUpperCase(MatchDesign.PL),19,WHITE,.08,.075,.84,.05);
        frame.text(team(away),53,ICE,0,.117,.487,.096);
        frame.text(team(home),53,PEACH,.513,.117,.487,.096);
        frame.text(Blitz.city(away).toUpperCase(MatchDesign.PL),16,ICE,.012,.609,.45,.054);
        frame.text(Blitz.city(home).toUpperCase(MatchDesign.PL),16,PEACH,.538,.609,.45,.054);
        frame.text("VS",19,GOLD,.433,.607,.134,.054);
        if(detail==null){
            frame.text("CZEKAMY NA PROGNOZĘ",29,GOLD,.03,.678,.94,.085);
            String stadium=g.optString("stadium","");
            frame.text(stadium.isEmpty()?"Termin według terminarza":stadium,19,SOFT,.03,.776,.94,.058);
            frame.at(button("WRÓĆ DO TERMINARZA",calendar),.034,.848,.932,.079);
        }else{
            double p=RosterOdds.probability(g);
            SevenPick pick=SevenPick.of(g);
            frame.text(Blitz.pct(1-p),52,away.equals(pick.winner)?GOLD:WHITE,0,.664,.484,.095);
            frame.text(Blitz.pct(p),52,home.equals(pick.winner)?GOLD:WHITE,.516,.664,.484,.095);
            frame.at(share(p),.036,.763,.928,.015);
            String choice=pick.voted&&!pick.switched?"SPLOT   "+pick.awayVotes+" – "+pick.homeVotes:pick.switched?"Typ po korekcie":"Typ modelu";
            frame.text(pick.winner.isEmpty()?"Bez faworyta":choice+"   •   "+team(pick.winner)+"  ✓",20,WHITE,.03,.785,.94,.055);
            frame.at(button("ANALIZA MECZU",detail),.034,.848,.932,.079);
        }
        if(count>1){
            action(frame.text("‹",32,WHITE,.04,.925,.22,.075),"Poprzedni mecz",()->flip.accept(-1));
            action(frame.text(String.format(Locale.ROOT,"%02d  /  %02d",index+1,count)+note,15,SOFT,.25,.925,.5,.075),"Wszystkie mecze",calendar);
            action(frame.text("›",32,WHITE,.74,.925,.22,.075),"Następny mecz",()->flip.accept(1));
        }else if(detail!=null){
            action(frame.text("‹   Wróć do terminarza"+note,17,SOFT,.1,.925,.8,.075),"Wszystkie mecze",calendar);
        }
        b.addView(frame,new LinearLayout.LayoutParams(-1,dp(530),1));
    }
}
