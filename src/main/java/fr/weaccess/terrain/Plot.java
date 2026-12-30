package fr.weaccess.terrain;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;
import java.util.concurrent.*;

final class Plot extends View {
    final float d;
    Survey data;
    SignalLevels.Scale power;
    Bitmap image;
    boolean floor,moved,walking;
    static final int DOWN=0,UP=1,MIN=2,RSRP=3,ALE=4,ECHO=5;
    int layer=DOWN;
    private static final ExecutorService renderer=Executors.newSingleThreadExecutor();
    private Future<?> rendering;
    private HeatMap requested;
    Bitmap overlay;
    boolean heatEnabled;

    // Called on data or style changes, never during a zoom or redraw.
    boolean updateHeat(){
        if(!heatEnabled||image==null||walking||data==null){
            clearHeat();
            return false;
        }
        HeatMap next=new HeatMap(image,ReportMap.PLAN_LAYERS[layer],data.levels,data.points,null);
        if(next.sameAs(requested))return next.count>0;
        clearHeat();
        requested=next;
        if(next.count==0)return false;
        rendering=renderer.submit(()->{
            Bitmap result=next.render();
            if(result!=null)post(()->{
                if(requested!=next){result.recycle();return;}
                overlay=result;
                invalidate();
            });
        });
        return true;
    }
    private void clearHeat(){
        if(rendering!=null)rendering.cancel(true);
        rendering=null;
        requested=null;
        overlay=null;
    }
    @Override protected void onDetachedFromWindow(){
        clearHeat();
        super.onDetachedFromWindow();
    }
    static float score(float[] p,int layer){
        float down=p.length>3?p[3]:Float.NaN,up=p.length>4?p[4]:Float.NaN;
        if(layer==ALE||layer==ECHO)return p.length>layer+1?p[layer+1]:Float.NaN;
        return layer==DOWN?down:layer==UP?up:Math.min(down,up);
    }
    float zoom=1,shiftX,shiftY,prevX,prevY;
    ScaleGestureDetector pinch;
    void resetZoom(){zoom=1;shiftX=shiftY=0;invalidate();}
    static int quality(double v){return !Double.isFinite(v)?0xffc7d2dc:v>=4?0xff46ddaf:v>=3.5?0xffffc05a:0xffff777b;}
    void constrain(){
        float x=getWidth()*(zoom-1)/2,y=getHeight()*(zoom-1)/2;
        shiftX=Math.min(x,Math.max(-x,shiftX));shiftY=Math.min(y,Math.max(-y,shiftY));
    }
    RectF area;
    private final RectF bounds=new RectF();
    java.util.function.BiConsumer<Float,Float> tap;
    public Plot(Context c){this(c,false);}
    Plot(Context c,boolean plan){super(c);d=getResources().getDisplayMetrics().density;floor=plan;setClickable(plan);
        if(plan)pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector g){
                float old=zoom;zoom=Math.max(1,Math.min(6,zoom*g.getScaleFactor()));
                float fx=g.getFocusX()-getWidth()/2f,fy=g.getFocusY()-getHeight()/2f;
                shiftX=fx-(fx-shiftX)*zoom/old;shiftY=fy-(fy-shiftY)*zoom/old;
                constrain();moved=true;invalidate();return true;
            }
        });
    }
    protected void onDraw(Canvas c){
        super.onDraw(c);
        float w=getWidth(),h=getHeight();
        if(data==null)return;
        if(floor){
            if(image==null){
                Paint p=Survey.paint(0xff31495d,1,false);
                for(float x=0;x<w;x+=24*d)c.drawLine(x,0,x,h,p);
                for(float y=0;y<h;y+=24*d)c.drawLine(0,y,w,y,p);
                Paint msg=Survey.paint(0xffc7dae8,(int)(14*d),true);msg.setTextAlign(Paint.Align.CENTER);
                c.drawText("Importer un plan pour commencer",w/2,h/2,msg);
            }else {
                float dx=w*(1-zoom)/2,dy=h*(1-zoom)/2;
                bounds.set(dx,dy,w-dx,h-dy);bounds.offset(shiftX,shiftY);
                area=walking?WalkReport.map(c,image,bounds,d,data.walk):map(c,image,bounds,data.points,d,layer,data.levels,overlay);
                if(selected!=null){
                    float x=area.left+selected[0]*area.width(),y=area.top+selected[1]*area.height();
                    Paint pen=Survey.paint(0x35006f64,1,false);c.drawCircle(x,y,d*20,pen);
                    pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(3*d);pen.setColor(Color.WHITE);c.drawCircle(x,y,16*d,pen);
                    pen.setStrokeWidth(2*d);pen.setColor(MainActivity.MINT);c.drawCircle(x,y,15*d,pen);
                    if(selected.length==2){pen.setStyle(Paint.Style.FILL);c.drawCircle(x,y,8*d,pen);}
                }
            }
            return;
        }
        Paint label=Survey.paint(0xff506676,(int)(10*d),false);
        Paint line=Survey.paint(0xffdce7ea,1,false);line.setStrokeWidth(d);
        float left=38*d,right=w-8*d,top=11*d,dy=(h-34*d)/60;
        for(int i=0;i<4;i++){float y=top+20*dy*i;c.drawText("−"+(65+i*20),0,y+3*d,label);c.drawLine(left,y,right,y,line);}
        c.drawText("−60 s",left,h-4*d,label);label.setTextAlign(Paint.Align.RIGHT);c.drawText("Maintenant",right,h-4*d,label);
        int k=120-data.graph.size();float lx=-1,ly=0;
        line.setStrokeWidth(d*2.3f);line.setStrokeCap(Paint.Cap.ROUND);
        for(int r:data.graph){
            float x=left+(right-left)*k++/119;
            if(r==0){lx=-1;continue;}
            float y=top+dy*Math.max(0,Math.min(60,-65-r));
            line.setColor((power==null?data.levels.rsrp:power).powerColor(r));if(lx>=0)c.drawLine(lx,ly,x,y,line);else c.drawCircle(x,y,2*d,line);lx=x;ly=y;
        }
    }
    static RectF background(Canvas c,Bitmap img,RectF bounds){
        float factor=Math.min(bounds.width()/img.getWidth(),bounds.height()/img.getHeight());
        float hw=img.getWidth()*factor/2,hh=img.getHeight()*factor/2;
        RectF r=new RectF(bounds.centerX()-hw,bounds.centerY()-hh,bounds.centerX()+hw,bounds.centerY()+hh);
        c.drawBitmap(img,null,r,new Paint(Paint.FILTER_BITMAP_FLAG));
        return r;
    }
    static boolean compactMarkers(RectF area,int count,float scale){
        float spacing=32*scale;
        return count*spacing*spacing>area.width()*area.height();
    }
    static RectF map(Canvas c,Bitmap img,RectF bounds,List<float[]> points,float scale,int layer,SignalLevels levels,Bitmap overlay){
        ReportMap metric=ReportMap.PLAN_LAYERS[layer];
        boolean mos=metric.metric==null;
        RectF r=background(c,img,bounds);
        HeatMap.draw(c,r,overlay);
        if(overlay!=null)route(c,r,points,scale*.65f);
        boolean compact=overlay!=null&&compactMarkers(r,points.size(),scale);
        Paint p=Survey.paint(0xff0a2133,(int)(10*scale),true);p.setTextAlign(Paint.Align.CENTER);
        float px=-1,py=0;int i=0;
        for(float[] point:points){
            float x=r.left+point[0]*r.width(),y=r.top+point[1]*r.height();
            p.setColor(0xff0f273b);p.setStrokeWidth(2*scale);if(!mos&&overlay==null&&px>=0)c.drawLine(px,py,x,y,p);
            float value=metric.value(point,null);
            int color=mos?quality(value):metric.color(value,levels);
            if(compact){
                c.drawCircle(x,y,4.2f*scale,p);
                p.setColor(color);c.drawCircle(x,y,3*scale,p);
                i++;continue;
            }
            float radius=(i>=99?13:11)*scale;
            float ax=x,ay=y;
            if(r.width()>2*radius&&r.height()>2*radius){
                x=Math.max(r.left+radius,Math.min(x,r.right-radius));
                y=Math.max(r.top+radius,Math.min(y,r.bottom-radius));
            }
            c.drawLine(ax,ay,x,y,p);
            c.drawCircle(x,y,radius,p);p.setColor(color);c.drawCircle(x,y,radius-1.6f*scale,p);
            p.setColor(color==SignalLevels.RED?Color.WHITE:0xff0a2033);c.drawText(""+(++i),x,y+3*scale,p);px=x;py=y;
        }
        return r;
    }
    // Draw the route first so later segments never cover point numbers.
    static void route(Canvas c,RectF area,List<float[]> points,float scale){
        Path path=new Path();
        for(int i=1;i<points.size();i++){
            float[] from=points.get(i-1),to=points.get(i);
            float x=area.left+from[0]*area.width(),y=area.top+from[1]*area.height();
            float dx=(to[0]-from[0])*area.width(),dy=(to[1]-from[1])*area.height();
            path.moveTo(x,y);
            path.lineTo(x+dx,y+dy);
            float length=(float)Math.hypot(dx,dy);
            if(length<31*scale)continue;
            float midX=x+dx/2,midY=y+dy/2;
            float ux=scale*dx/length,uy=scale*dy/length;
            path.moveTo(midX-5*ux-3*uy,midY-5*uy+3*ux);
            path.lineTo(midX,midY);
            path.lineTo(midX-5*ux+3*uy,midY-5*uy-3*ux);
        }
        Paint pen=Survey.paint(Color.WHITE,1,false);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(4*scale);
        c.drawPath(path,pen);
        pen.setColor(0xff2463bb);
        pen.setStrokeWidth(2*scale);
        c.drawPath(path,pen);
    }
    float[] selected;
    void zoomBy(float factor){float last=zoom;zoom=Math.max(1,Math.min(6,zoom*factor));shiftX*=zoom/last;shiftY*=zoom/last;constrain();invalidate();}
    float downX,downY;
    public boolean onTouchEvent(MotionEvent e){
        if(!floor)return false;
        pinch.onTouchEvent(e);
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            moved=false;prevX=downX=e.getX();prevY=downY=e.getY();
            if(zoom>1&&getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        }else if(action==MotionEvent.ACTION_POINTER_DOWN){
            moved=true;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        }else if(action==MotionEvent.ACTION_MOVE){
            if(Math.hypot(e.getX()-downX,e.getY()-downY)>8*d)moved=true;
            if(moved&&zoom>1&&e.getPointerCount()==1&&!pinch.isInProgress()){
                shiftX+=e.getX()-prevX;shiftY+=e.getY()-prevY;constrain();invalidate();
            }
            prevX=e.getX();prevY=e.getY();
        }else if(action==MotionEvent.ACTION_POINTER_UP){
            int remain=e.getActionIndex()==0?1:0;prevX=e.getX(remain);prevY=e.getY(remain);
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
            if(action==MotionEvent.ACTION_UP&&!moved&&area!=null&&image!=null&&area.contains(e.getX(),e.getY())&&Math.hypot(e.getX()-downX,e.getY()-downY)<8*d){
                performClick();if(tap!=null)tap.accept((e.getX()-area.left)/area.width(),(e.getY()-area.top)/area.height());
            }
        }return true;
    }
    public boolean performClick(){super.performClick();return true;}
}
