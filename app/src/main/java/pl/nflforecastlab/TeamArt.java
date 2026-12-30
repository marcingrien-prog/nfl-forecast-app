package pl.nflforecastlab;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** An athlete is one complete illustration, including the painted helmet and jersey. */
final class TeamArt {
    // At most ten recently used 384 x 512 portraits. Live views keep their own references.
    private static final Map<Integer,Bitmap> CACHE = new LinkedHashMap<Integer,Bitmap>(16,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer,Bitmap> eldest) {
            return size()>10;
        }
    };

    @SuppressWarnings("deprecation") // InputStream overload supporting Android 8+
    static synchronized Bitmap player(Context context, String team, boolean visitor) {
        int cell=UniformIndex.cell(team,visitor);
        if(cell<0)return null;
        Bitmap cached=CACHE.get(cell);
        if(cached!=null)return cached;
        String path="blitz/club"+(cell/8)+".webp";
        try(InputStream in=context.getAssets().open(path)){
            BitmapRegionDecoder page=BitmapRegionDecoder.newInstance(in,false);
            if(page==null)return null;
            try {
                int col=cell%4,row=(cell%8)/4;
                int w=page.getWidth()/4,h=page.getHeight()/2;
                Rect box=new Rect(col*w+3,row*h+(row==0?0:3),(col+1)*w-3,(row+1)*h-5);
                Bitmap player=page.decodeRegion(box,null);
                if(player!=null)CACHE.put(cell,player);
                return player;
            } finally { page.recycle(); }
        } catch(IOException | IllegalArgumentException badAsset) {
            // The score, names and navigation still work over the stadium.
            return null;
        }
    }
}
