package fr.weaccess.terrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;
import static fr.weaccess.terrain.Survey.*;

/** Place numbered labels in A4 points, independently of the underlying route. */
final class ReportPins {
    static final class Pin {
        final float x,y;
        final String label;
        final int color;
        final boolean transition;
        float cx,cy,radius;
        Pin(float x,float y,String label,int color,boolean transition){
            this.x=x;this.y=y;this.label=label;
            this.color=color;this.transition=transition;
            cx=x;cy=y;
        }
        boolean moved(){return cx!=x||cy!=y;}
    }

    final List<Pin> pins=new ArrayList<>();
    private final RectF bounds,area;
    ReportPins(RectF bounds,RectF area){
        this.bounds=bounds;this.area=area;
    }
    void add(float[] point,String label,int color,boolean transition){
        float x=area.left+point[0]*area.width(),y=area.top+point[1]*area.height();
        pins.add(new Pin(x,y,label,color,transition));
    }
    static void draw(Canvas c,RectF bounds,RectF area,List<float[]> points,int[] colors){
        ReportPins layout=new ReportPins(bounds,area);
        for(int i=0;i<points.size();i++)layout.add(points.get(i),Integer.toString(i+1),colors[i],false);
        layout.draw(c);
    }
    private boolean free(Pin p,float x,float y){
        float r=p.radius;
        if(x-r<bounds.left||x+r>bounds.right||y-r<bounds.top||y+r>bounds.bottom)return false;
        for(Pin other:pins){
            if(other==p)continue;
            // Reserve both the true position and the number, including unplaced labels.
            if(Math.abs(x-other.x)<r+3&&Math.abs(y-other.y)<r+3)return false;
            float gap=r+other.radius+1;
            float dx=x-other.cx,dy=y-other.cy;
            if(p.transition||other.transition){
                if(Math.abs(dx)<gap&&Math.abs(dy)<gap)return false;
            }else if(dx*dx+dy*dy<gap*gap)return false;
        }
        return true;
    }
    void place(){
        // Use the area actually occupied by the plan, excluding the margins.
        float spacing=(float)Math.sqrt(area.width()*area.height()/Math.max(1,pins.size()));
        float normal=Math.min(10.5f,4+.075f*spacing);
        for(Pin p:pins){
            float radius=normal;
            for(Pin other:pins)if(p!=other){
                float distance=(float)Math.hypot(p.x-other.x,p.y-other.y);
                radius=Math.min(radius,(distance-1.5f)/2);
            }
            // Preserve a readable number at 144 dpi, even when two anchors coincide.
            float minimum=6.8f+Math.max(0,p.label.length()-2)*2.2f;
            p.radius=Math.max(minimum,radius);
        }
        for(Pin p:pins){
            if(!p.transition&&free(p,p.x,p.y))continue;
            // Search nearby first. Keeping a bounded search also limits work for extreme clusters.
            boolean found=false;
            for(float d=p.radius+6;d<=135&&!found;d+=4){
                int steps=4*(int)Math.ceil(d/4);
                for(int i=0;i<steps;i++){
                    // Opposite sides first, so repeated measurements fan out from one anchor.
                    double angle=(i/2)*2*Math.PI/steps+(i%2)*Math.PI;
                    float x=p.x+d*(float)Math.sin(angle),y=p.y-d*(float)Math.cos(angle);
                    if(free(p,x,y)){p.cx=x;p.cy=y;found=true;break;}
                }
            }
            if(!found){
                p.cx=Math.max(bounds.left+p.radius,Math.min(p.x,bounds.right-p.radius));
                p.cy=Math.max(bounds.top+p.radius,Math.min(p.y,bounds.bottom-p.radius));
            }
        }
    }
    void draw(Canvas c){
        place();
        Paint pen=paint(INK,1,false);
        Paint text=paint(INK,8,true);
        text.setTextAlign(Paint.Align.CENTER);
        for(Pin p:pins)if(p.moved()){
            pen.setColor(PAPER);pen.setStrokeWidth(2.5f);c.drawLine(p.x,p.y,p.cx,p.cy,pen);
            pen.setColor(INK);pen.setStrokeWidth(1);c.drawLine(p.x,p.y,p.cx,p.cy,pen);
        }
        for(Pin p:pins)if(p.moved())c.drawCircle(p.x,p.y,2,pen);
        for(Pin p:pins){
            pen.setColor(INK);shape(c,p,p.radius,pen);
            pen.setColor(p.color);shape(c,p,p.radius-1,pen);
            text.setColor(android.graphics.Color.luminance(p.color)<.29f?PAPER:INK);
            text.setTextSize(p.label.length()>=3?7.5f:Math.min(10,p.radius+.6f));
            c.drawText(p.label,p.cx,p.cy-(text.ascent()+text.descent())/2,text);
        }
    }
    private static void shape(Canvas c,Pin p,float r,Paint paint){
        if(p.transition)c.drawRoundRect(p.cx-r,p.cy-r,p.cx+r,p.cy+r,2,2,paint);
        else c.drawCircle(p.cx,p.cy,r,paint);
    }
}
