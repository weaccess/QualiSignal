package fr.weaccess.terrain;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.List;
import static fr.weaccess.terrain.MainActivity.*;

/** Vector artwork and charts. No location, signal or audio sample is invented. */
final class FieldArt {
    static final int NIGHT=0xff0d1d2b, ICE=0xff60efd0, SUB=0xffadc3ce, INK=0xff162c3a, LINE=0xffdce7ea;
    static final class Icon extends Drawable {
        final String key; final int size;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(String name,int color,int size){
            key=name;this.size=size;p.setColor(color);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            setBounds(0,0,size,size);
        }
        void line(Canvas c,float...xy){for(int i=2;i<xy.length;i+=2)c.drawLine(xy[i-2],xy[i-1],xy[i],xy[i+1],p);}
        public void draw(Canvas c){
            c.save();c.translate(getBounds().left,getBounds().top);c.scale(size/24f,size/24f);
            switch(key){
                case "logo":case "voice":
                    p.setStrokeWidth(key.equals("logo")?3:2);
                    for(int i=-2;i<=2;i++){int h=10-4*Math.abs(i);line(c,12+5*i,12-h,12+5*i,12+h);}break;
                case "plan":
                    line(c,3,5,9,3,15,6,21,4,21,19,15,21,9,18,3,20,3,5);
                    line(c,9,3,9,18);line(c,15,6,15,21);break;
                case "radio":
                    c.drawCircle(12,9,1.3f,p);
                    for(int r:new int[]{5,9})for(int a:new int[]{-46,134})c.drawArc(12-r,9-r,12+r,9+r,a,92,false,p);
                    line(c,8,21,12,10,16,21);line(c,10,18,14,18);break;
                case "net":
                    c.drawArc(3,4,21,22,150,240,false,p);line(c,4.2f,17.5f,19.8f,17.5f);
                    line(c,11,14,16,9);c.drawCircle(11,14,1,p);break;
                case "report":
                    line(c,5,3,14,3,19,8,19,21,5,21,5,3);line(c,14,3,14,8,19,8);
                    line(c,9,12,15,12);line(c,9,16,13,16);break;
                case "flag":line(c,5,21,5,4,11,3,15,6,20,5,20,15,15,16,11,13,5,14);break;
                case "layers":line(c,2,8,12,3,22,8,12,13,2,8);line(c,3,12,12,17,21,12);line(c,3,16,12,21,21,16);break;
                case "settings":
                    line(c,3,7,6,7);line(c,11,7,21,7);c.drawCircle(8.5f,7,2.4f,p);
                    line(c,3,17,13,17);line(c,18,17,21,17);c.drawCircle(15.5f,17,2.4f,p);break;
                case "focus":c.drawCircle(12,12,7,p);c.drawCircle(12,12,2,p);line(c,12,2,12,5);line(c,12,19,12,22);line(c,2,12,5,12);line(c,19,12,22,12);break;
                case "back":line(c,11,5,4,12,11,19);line(c,4,12,21,12);break;
                case "plus":line(c,12,5,12,19);line(c,5,12,19,12);break;
                case "minus":line(c,5,12,19,12);break;
                case "next":line(c,9,5,16,12,9,19);break;
            }
            c.restore();
        }
        public void setAlpha(int a){p.setAlpha(a);}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static final class EmptyPlan extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pin=new Path();
        private static final float[] WALLS={-77,-4,-57,-4,-44,-4,-30,-4,-30,-40,-30,-4,-30,45,-30,20,-30,20,-50,20,-63,20,-77,20,9,45,9,12,9,12,34,12,47,12,76,12,49,-40,49,-12,49,-12,76,-12};
        EmptyPlan(Context c){
            super(c);setContentDescription("Importer une image du bâtiment");
            pin.moveTo(20,15);pin.cubicTo(12,5,-4,-10,-4,-23);pin.cubicTo(-4,-56,44,-56,44,-23);pin.cubicTo(44,-10,28,5,20,15);
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            c.save();float f=Math.min(getWidth()/320f,getHeight()/168f);
            c.translate(getWidth()/2f,getHeight()/2f);c.scale(f,f);
            p.setStyle(Paint.Style.FILL);p.setColor(0xffc7e2df);
            for(int x=-10;x<=10;x++)for(int y=-5;y<=5;y++)c.drawCircle(x*16,y*16,1.3f,p);
            c.rotate(-6);p.setColor(0xffc7e4dc);c.drawRoundRect(-84,-44,93,64,7,7,p);
            p.setColor(Color.WHITE);c.drawRoundRect(-89,-51,88,57,7,7,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(0xff507d80);
            c.drawRect(-77,-40,76,45,p);
            c.drawLines(WALLS,p);
            c.rotate(6);p.setStyle(Paint.Style.FILL);p.setColor(MINT);
            c.drawPath(pin,p);
            p.setColor(Color.WHITE);c.drawCircle(20,-23,8,p);c.restore();
        }
    }

    /** Elapsed time and actual RSRP samples, with gaps for missing coverage. */
    static final class Trace extends View {
        final SitePoint point;
        private final SignalLevels.Scale power;
        final float d;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        public Trace(Context c){this(c,null,SignalLevels.Metric.RSRP.defaults);}
        Trace(Context c,SitePoint s,SignalLevels.Scale power){super(c);point=s;this.power=power;d=getResources().getDisplayMetrics().density;if(s!=null)setContentDescription("Historique RSRP et changements de cellule du point "+s.number);}
        protected void onDraw(Canvas c){
            super.onDraw(c);
            if(point==null)return;
            List<SitePoint.Reading> rows=point.timeline;
            float w=getWidth()/d-5,h=getHeight()/d-25;
            p.setTextSize(12);p.setStrokeWidth(1);p.setTextAlign(Paint.Align.LEFT);
            c.save();c.scale(d,d);
            for(int i=0;i<4;i++){
                float y=12+(h-12)*i/3;p.setColor(0xff304453);c.drawLine(41,y,w,y,p);
                p.setColor(SUB);c.drawText("−"+(65+i*20),0,y+4,p);
            }
            long duration=Math.max(1000,point.closed-point.start);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(Voice.num(duration/1000.,1)+" s",w,h+20,p);
            p.setTextAlign(Paint.Align.LEFT);c.drawText("0 s",41,h+20,p);
            float lx=-1,ly=0;SitePoint.Reading prev=null;int n=0;
            for(SitePoint.Reading r:rows){
                float x=41+Math.min(1f,(r.time-point.start)/(float)duration)*(w-41);
                if(prev!=null&&!r.id().equals(prev.id())){
                    p.setColor(0xff88caff);p.setStrokeWidth(1.3f);c.drawLine(x,5,x,h,p);
                }
                if(!r.p.isEmpty()){
                    float dbm=Float.parseFloat(r.p);
                    float y=12+(h-12)*Math.max(0,Math.min(1,(-65-dbm)/60f));
                    p.setColor(power.powerColor(dbm));p.setStrokeWidth(2.4f);
                    if(lx>=0&&prev!=null&&r.time-prev.time<=5000)c.drawLine(lx,ly,x,y,p);
                    c.drawCircle(x,y,2.5f,p);lx=x;ly=y;n++;
                }else lx=-1;
                prev=r;
            }
            if(n==0){p.setColor(SUB);p.setTextAlign(Paint.Align.CENTER);c.drawText("Pas de relevé pendant l’appel",w/2+17,h/2,p);}
            c.restore();
        }
    }
    static final class Gauge extends View {
        String score="",caption="Aucun essai",source="MOS réseau estimé";
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Gauge(Context c){super(c);paint.setTextAlign(Paint.Align.CENTER);paint.setStrokeCap(Paint.Cap.ROUND);}
        void bind(String s,String label,String metric){
            if(s.equals(score)&&caption.equals(label)&&metric.equals(source))return;
            score=s;caption=label;source=metric;
            setContentDescription(metric+" · "+(score.isEmpty()?"indisponible":score)+" · "+label);
            invalidate();
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            float f=Math.min(getWidth()/285f,getHeight()/210f);c.save();c.translate(getWidth()/2f,128*f);c.scale(f,f);
            double value=score.isEmpty()?0:Double.parseDouble(score);
            int color=value>=4?MINT:value>=3.5?ORANGE:RED;
            paint.setStrokeWidth(4.5f);
            for(int i=0;i<61;i++){
                double a=Math.toRadians(-210+i*4);float x=(float)Math.cos(a),y=(float)Math.sin(a);
                paint.setColor(i<Math.round(value*61/5d)?BLUE:0xffdde6f5);
                c.drawLine(x*100,y*100,x*117,y*117,paint);
            }
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            paint.setColor(DIM);paint.setTextSize(15);c.drawText(source,0,-41,paint);
            paint.setColor(FG);paint.setTextSize(68);paint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(score.isEmpty()?"—":score.replace('.',','),0,24,paint);
            paint.setColor(score.isEmpty()?DIM:color);paint.setTextSize(15);
            c.drawText(caption,0,62,paint);c.restore();
        }
    }
}
