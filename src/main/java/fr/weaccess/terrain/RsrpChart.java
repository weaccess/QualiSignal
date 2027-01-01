package fr.weaccess.terrain;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.BitSet;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.PlanReport.center;

/** The x axis follows the numbered points, not elapsed time or physical distance. */
final class RsrpChart {
    private static final int LEFT=73,RIGHT=558,SHADE=0xfffff5e7;
    private final SignalProfile profile;
    private final SignalLevels.Scale levels;
    private final int top,bottom,high,low;
    private final float step,margin;
    private final boolean dense;
    private final Paint ink=paint(INK,9,true),white=paint(PAPER,9,true),dot=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line=paint(INK,1,false);
    private final BitSet occupied=new BitSet(RIGHT);

    RsrpChart(SignalProfile profile,SignalLevels.Scale levels,int top,int bottom){
        this.profile=profile;
        this.levels=levels;
        this.top=top;
        this.bottom=bottom;
        high=10*(int)Math.ceil((Math.max(profile.max,profile.threshold)+4)/10);
        low=10*(int)Math.floor((Math.min(profile.min,profile.threshold)-4)/10);
        dense=profile.size()>10;
        margin=dense?16:23;
        step=(RIGHT-LEFT-2*margin)/Math.max(1,profile.size()-1);
        line.setStyle(Paint.Style.STROKE);
    }

    private float x(int i){return profile.size()==1?(LEFT+RIGHT)/2f:LEFT+margin+(i-1)*step;}
    private float y(float power){return top+(high-power)*(bottom-top)/(high-low);}

    private void grid(Canvas c,int power,boolean threshold){
        float y=y(power);
        line.setColor(threshold?0xffbe7627:PlanReport.FAINT);
        line.setStrokeWidth(threshold?1:.65f);
        if(threshold)line.setPathEffect(new DashPathEffect(new float[]{3,2},0));
        c.drawLine(LEFT,y,RIGHT,y,line);
        line.setPathEffect(null);
        Paint p=threshold?paint(NeighborSignal.INK,9,true):PlanReport.sub;
        String s=Integer.toString(power);
        c.drawText(s,65-p.measureText(s),y+3,p);
    }

    private float reserve(float x,float half,boolean highlight){
        // Only zone markers have a leader, so ordinary ticks must stay in place.
        int reach=highlight?22:0;
        for(int shift=0;shift<=reach;shift++){
            for(int direction=-1;direction<=1;direction+=2){
                float px=x+direction*shift;
                if(px-half<LEFT||px+half>RIGHT)continue;
                int from=(int)(px-half)-2,to=(int)(px+half)+3;
                int next=occupied.nextSetBit(from);
                if(next>=0&&next<to)continue;
                occupied.set(from,to);
                return px;
            }
        }
        return Float.NaN;
    }

    private void label(Canvas c,int i,boolean highlight){
        String s="P"+i;
        float half=highlight?Math.max(12,ink.measureText(s)/2+5):PlanReport.sub.measureText(s)/2;
        float px=reserve(x(i),half,highlight);
        if(!Float.isFinite(px))return;
        if(!highlight){
            center(c,s,px,bottom+20,PlanReport.sub);
            return;
        }
        int color=levels.color(profile.power(i));
        line.setStrokeWidth(1);
        line.setColor(ReportSummary.accent(color));
        line.setPathEffect(new DashPathEffect(new float[]{1.5f,1.8f},0));
        c.drawLine(x(i),y(profile.power(i))+5,x(i),bottom,line);
        c.drawLine(x(i),bottom,px,bottom+10,line);
        line.setPathEffect(null);
        dot.setColor(color);
        c.drawRoundRect(px-half,bottom+8,px+half,bottom+26,9,9,dot);
        center(c,s,px,bottom+20,color==SignalLevels.RED?white:ink);
    }

    void draw(Canvas c){
        float threshold=y(profile.threshold);
        c.drawRect(LEFT,threshold,RIGHT,bottom,paint(SHADE,1,false));
        for(SignalProfile.Zone zone:profile.ranked){
            float pad=Math.max(1,Math.min(step/2,4));
            dot.setColor(profile.power(zone.lowest)<levels.orange?0xfff9dcd6:0xffffe2ba);
            c.drawRect(x(zone.first)-pad,threshold,x(zone.last)+pad,bottom,dot);
        }
        int spacing=high-low>75?20:10;
        for(int p=low;p<=high;p+=spacing)if(Math.abs(y(p)-threshold)>10)grid(c,p,false);
        grid(c,profile.threshold,true);

        // Reserve labels for the most critical zones first. Bands and points remain
        // visible even where printing every number would create overlapping text.
        for(SignalProfile.Zone zone:profile.ranked)label(c,zone.lowest,true);
        label(c,1,false);
        label(c,profile.size(),false);
        int tick=dense?10*Math.max(1,(int)Math.ceil(profile.size()/100d)):1;
        for(int i=tick;i<profile.size();i+=tick)label(c,i,false);

        Path path=new Path();
        boolean joined=false;
        for(int i=1;i<=profile.size();i++){
            float v=profile.power(i);
            if(!Float.isFinite(v)){joined=false;continue;}
            if(joined)path.lineTo(x(i),y(v));else path.moveTo(x(i),y(v));
            joined=true;
        }
        line.setColor(INK);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(dense?1.3f:1.9f);
        c.drawPath(path,line);
        for(int i=1;i<=profile.size();i++){
            float value=profile.power(i),px=x(i);
            if(!Float.isFinite(value)){
                dot.setColor(SignalLevels.GRAY);
                c.drawCircle(px,bottom,Math.min(3,step/2),dot);
                continue;
            }
            float py=y(value);
            SignalProfile.Zone zone=profile.zone(i);
            boolean minimum=zone!=null&&zone.lowest==i;
            float radius=minimum?Math.min(5.5f,Math.max(2.5f,step)):dense?Math.min(3,Math.max(1,step*.41f)):4.9f;
            int color=levels.color(value);
            c.drawCircle(px,py,radius,ink);
            dot.setColor(color);
            c.drawCircle(px,py,radius-(dense?.55f:.9f),dot);
            if(!dense){
                String text=ReportSummary.number(value,1);
                Paint p=zone==null?ink:paint(ReportSummary.accent(color),9,true);
                float half=p.measureText(text)/2+2;
                dot.setColor(py-20>threshold?SHADE:PAPER);
                c.drawRect(px-half,py-20,px+half,py-8,dot);
                center(c,text,px,py-10,p);
            }
        }
    }
}
