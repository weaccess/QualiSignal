package fr.weaccess.terrain;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import java.util.Arrays;
import java.util.List;

/** Snapshot in plan coordinates. Computation stays off the UI thread, independent of zoom. */
final class HeatMap {
    static final String PREFERENCE="heatMap";
    final ReportMap layer;
    private final SignalLevels levels;
    private final float[] samples;
    private final int width,height;
    final int count;

    HeatMap(Bitmap plan,ReportMap layer,SignalLevels levels,List<float[]> points,float[] values){
        this.layer=layer;
        this.levels=levels;
        // Bound memory independently of the size of the imported image.
        float factor=480f/Math.max(plan.getWidth(),plan.getHeight());
        width=Math.max(1,Math.round(plan.getWidth()*factor));
        height=Math.max(1,Math.round(plan.getHeight()*factor));
        samples=new float[3*points.size()];
        int n=0;
        for(int i=0;i<points.size();i++){
            float[] pin=points.get(i);
            float v=values==null?layer.value(pin,null):values[i];
            if(!Float.isFinite(v)||!(pin[0]>=0&&pin[0]<=1&&pin[1]>=0&&pin[1]<=1))continue;
            samples[n++]=pin[0]*(width-1);
            samples[n++]=pin[1]*(height-1);
            samples[n++]=v;
        }
        count=n/3;
    }

    boolean sameAs(HeatMap other){
        return other!=null&&other.layer==layer&&other.levels==levels&&other.width==width&&other.height==height
            &&other.count==count&&Arrays.equals(samples,other.samples);
    }

    Bitmap render(){
        if(count==0)return null;
        int length=width*height;
        float[] mean=new float[length],weight=new float[length],nearest=new float[length];
        // Modified Shepard interpolation with compact support. Use isotropic distances
        // in image pixels, not percentages of two different sides of the plan.
        float radius=Math.max(1,Math.min(.14f*Math.max(width,height),.26f*Math.min(width,height)));
        float r2=radius*radius;
        for(int i=0;i<count*3;i+=3){
            if(Thread.currentThread().isInterrupted())return null;
            float cx=samples[i],cy=samples[i+1],value=samples[i+2];
            int left=Math.max(0,(int)(cx-radius)),right=Math.min(width-1,(int)(cx+radius));
            int top=Math.max(0,(int)(cy-radius)),bottom=Math.min(height-1,(int)(cy+radius));
            for(int y=top;y<=bottom;y++){
                float dy=y-cy;
                for(int x=left;x<=right;x++){
                    float dx=x-cx,d2=dx*dx+dy*dy;
                    if(d2>=r2)continue;
                    float falloff=1-d2/r2;
                    float w=falloff*falloff/Math.max(.25f,d2);
                    int k=y*width+x;
                    weight[k]+=w;
                    mean[k]+=(value-mean[k])*(w/weight[k]);
                    nearest[k]=Math.max(nearest[k],falloff);
                }
            }
        }
        int[] pixels=new int[length];
        for(int k=0;k<length;k++)if(weight[k]>0){
            // Fade with distance to the closest observation, never with the number of tests.
            float t=nearest[k];
            int alpha=Math.round(120*t*t*(3-2*t));
            int rgb=layer.color(mean[k],levels);
            pixels[k]=(alpha<<24)|(rgb&0xffffff);
        }
        return Bitmap.createBitmap(smoothEdges(pixels),width,height,Bitmap.Config.ARGB_8888);
    }

    // Antialias the boundaries between threshold bands without extending the
    // estimated area or changing the opacity at any location.
    private int[] smoothEdges(int[] pixels){
        int[] result=pixels.clone();
        for(int y=1;y<height-1;y++)for(int x=1;x<width-1;x++){
            int k=y*width+x;
            int alpha=Color.alpha(pixels[k]);
            if(alpha==0)continue;
            int red=0,green=0,blue=0,total=0;
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                int color=pixels[k+dy*width+dx],w=Color.alpha(color);
                red+=Color.red(color)*w;
                green+=Color.green(color)*w;
                blue+=Color.blue(color)*w;
                total+=w;
            }
            result[k]=Color.argb(alpha,red/total,green/total,blue/total);
        }
        return result;
    }

    static void draw(Canvas canvas,RectF area,Bitmap overlay){
        if(overlay!=null)canvas.drawBitmap(overlay,null,area,new Paint(Paint.FILTER_BITMAP_FLAG));
    }
}
