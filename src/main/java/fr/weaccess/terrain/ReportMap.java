package fr.weaccess.terrain;

import android.graphics.Canvas;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.PlanReport.normal;
import fr.weaccess.terrain.SignalLevels.Metric;

/** Stable names are stored with each locally generated PDF. */
enum ReportMap {
    RSRP("RSRP · Puissance du signal",Metric.RSRP,true),
    RSRQ("RSRQ · Qualité du signal",Metric.RSRQ,false),
    RSSNR("RSSNR · Rapport signal / bruit",Metric.RSSNR,false),
    DOWN("MOS descendant · Station vers mobile",Plot.DOWN,false),
    UP("MOS montant · Mobile vers station",Plot.UP,false),
    MIN("MOS minimum · Les deux sens",Plot.MIN,true),
    ALE("MOS réseau estimé · Rainbow",Plot.ALE,true),
    ECHO("ViSQOL aller-retour · Écho ALE",Plot.ECHO,false),
    ROUTE("Parcours de mesure",-1,true),
    MOBILITY("Marche · Bilan et carte des transitions",-1,true);

    static final ReportMap[] PLAN_LAYERS={DOWN,UP,MIN,RSRP,ALE,ECHO,RSRQ,RSSNR};
    boolean supportsHeat(){return metric!=null||layer>=0;}

    final String title;
    final Metric metric;
    final int layer;
    final boolean defaultSelection;
    static final int GOOD=0xff006e66,FAIR=0xff995300,POOR=0xffb23936,MISSING=0xff64778a;

    ReportMap(String title,Metric metric,boolean selected){
        this.title=title;this.metric=metric;
        this.layer=-1;this.defaultSelection=selected;
    }
    ReportMap(String title,int layer,boolean selected){
        this.title=title;this.metric=null;
        this.layer=layer;this.defaultSelection=selected;
    }
    float value(float[] pin,SitePoint.Cell cell){
        if(layer>=0)return Plot.score(pin,layer);
        if(this==RSRP)return pin[2]==0?Float.NaN:pin[2];
        if(!supportsHeat())return Float.NaN;
        if(cell==null){
            int index=this==RSRQ?SitePoint.PIN_RSRQ:SitePoint.PIN_RSSNR;
            return pin.length>index?pin[index]:Float.NaN;
        }
        String level=this==RSRQ?cell.q():cell.s();
        return level.isEmpty()?Float.NaN:Float.parseFloat(level);
    }
    int color(float v,SignalLevels levels){
        if(this==ROUTE)return GOOD;
        if(metric!=null)return levels.get(metric).color(v);
        if(!Float.isFinite(v))return MISSING;
        return v>=4?GOOD:v>=3.5f?FAIR:POOR;
    }
    void legend(Canvas c,int y,SignalLevels levels,int width){
        if(this==ROUTE)return;
        String[] labels={"≥ 4,00","3,50 à < 4,00","< 3,50","Indisponible"};
        int[] colors={GOOD,FAIR,POOR,MISSING};
        if(metric!=null){
            labels=levels.get(metric).labels();
            labels[0]+=" "+metric.unit;
            if(metric==Metric.RSRP)labels[4]="Sans mesure";
            colors=new int[]{SignalLevels.GREEN,SignalLevels.YELLOW,SignalLevels.ORANGE,SignalLevels.RED,SignalLevels.GRAY};
        }
        for(int i=0;i<labels.length;i++){
            int x=42+i*width/labels.length;
            c.drawCircle(x,y-3,4,paint(colors[i],1,false));
            c.drawText(labels[i],x+10,y,normal);
        }
    }
}
