package pl.nflforecastlab;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** Illustrated venue lighting, composed from the shipped field and the two helmet atlases. */
final class MatchStage {
    private static boolean neutral(JSONObject g) {
        return "Neutral".equalsIgnoreCase(g.optString("location")) || "SB".equals(g.optString("game_type"));
    }

    private static Drawable lights(Activity a, JSONObject g) {
        Bitmap field = Arena.art(a,"turf");
        int home = neutral(g) ? 0xffdcaf58 : Arena.accent(g.optString("home_team"));
        // Remap the red lamps to home colours, retaining grass, highlights and shadows.
        float[] matrix = new float[20];
        for (int i=0;i<3;i++) {
            float c = ((home >> (16-8*i)) & 255) / 255f;
            float k = .12f + .88f*c;
            matrix[i*5] = k;
            matrix[i*5+1] = i==1 ? .93f : .07f;
            matrix[i*5+2] = 1.22f-k-matrix[i*5+1];
        }
        matrix[18]=1;
        ColorMatrixColorFilter tint = new ColorMatrixColorFilter(matrix);
        return new Arena.Layer() {
            @Override public void draw(Canvas cv) {
                Rect bounds=getBounds();
                int w=bounds.width(), h=bounds.height();
                if (w<=0 || h<=0) return;
                if(field!=null) {
                    paint.setColorFilter(tint);
                    cv.drawBitmap(field,null,bounds,paint);
                    paint.setColorFilter(null);
                    cv.save();
                    cv.clipRect(0,(int)(h*.65f),w,h);
                    cv.drawBitmap(field,null,bounds,paint);
                    cv.restore();
                }
                // A team-coloured fascia follows the upper bowl.
                paint.setColor(home);
                paint.setAlpha(174);
                paint.setStrokeWidth(Math.max(2,w/110f));
                paint.setStyle(Paint.Style.STROKE);
                Path rail=new Path();
                rail.moveTo(0,h*.44f);
                rail.quadTo(w*.50f,h*.70f,w,h*.44f);
                cv.drawPath(rail,paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setAlpha(255);
            }
        };
    }

    static void venue(Activity a,LinearLayout box,JSONObject game) {
        String stadium=game.optString("stadium","").trim();
        if (stadium.isEmpty() || stadium.equals("null")) return;
        TextView sign=Ui.text(a, (neutral(game) ? "Neutralny teren  ·  " : "")+stadium,14,Ui.WHITE,true);
        sign.setGravity(Gravity.CENTER);
        sign.setLetterSpacing(.08f);
        // Darken bright team colours for legibility.
        int color=neutral(game) ? Ui.SURFACE : Arena.color(game.optString("home_team"));
        sign.setBackgroundColor(Color.rgb(Color.red(color)*2/3,Color.green(color)*2/3,Color.blue(color)*2/3));
        box.addView(Blitz.fit(sign,10,14,0),new LinearLayout.LayoutParams(-1,Ui.dp(a,24)));
    }

    static void prepare(Activity a,LinearLayout row,JSONObject game,boolean animate) {
        row.setBackground(lights(a,game));
        if(!animate || !ValueAnimator.areAnimatorsEnabled()) return;
        row.setClipChildren(false);
        View[] helmets=new View[2];
        for(int i=0;i<2;i++) {
            LinearLayout holder=(LinearLayout) row.getChildAt(i);
            holder.setClipChildren(false);
            helmets[i]=holder.getChildAt(holder.getChildCount()-1);
        }
        row.post(() -> {
            if(!row.isAttachedToWindow() || !ValueAnimator.areAnimatorsEnabled()) return;
            float width=helmets[0].getWidth();
            if(width<=0) return;
            float contact=Math.max(width*.045f,(width-helmets[0].getHeight()*1.20f)*.5f);
            ValueAnimator hit=ValueAnimator.ofFloat(0,1);
            hit.setDuration(640);
            hit.addUpdateListener(anim -> {
                float t=anim.getAnimatedFraction();
                float in=t/.52f, out=(t-.52f)/.48f;
                float position=t<.52f ? -width*.38f+(contact+width*.38f)*in*in
                        : (float)(contact*Math.cos(5.2*out)*(1-out)*(1-out));
                for(int i=0;i<2;i++) {
                    int sign=i==0 ? 1 : -1;
                    helmets[i].setTranslationX(sign*position);
                    helmets[i].setRotation(sign*(t<.52f ? 5f*in : 5f*(1-out)*(1-out)));
                }
            });
            hit.start();
        });
    }
}
