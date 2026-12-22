package fr.weaccess.terrain;

import android.graphics.Canvas;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.PlanReport.normal;

/** Stable names are stored with each locally generated PDF. */
enum ReportMap {
    RSRP("RSRP · Puissance du signal","dBm",-95,-105,true),
    RSRQ("RSRQ · Qualité du signal","dB",-10,-15,false),
    RSSNR("RSSNR · Rapport signal / bruit","dB",13,0,false),
    DOWN("MOS descendant · Station vers mobile",Plot.DOWN,false),
    UP("MOS montant · Mobile vers station",Plot.UP,false),
    MIN("MOS minimum · Les deux sens",Plot.MIN,true),
    ALE("MOS réseau estimé · Rainbow",Plot.ALE,true),
    ECHO("ViSQOL aller-retour · Écho ALE",Plot.ECHO,false),
    ROUTE("Parcours de mesure",-1,true),
    MOBILITY("Marche · Bilan et carte des transitions",-1,true);

    final String title,unit;
    final int layer;
    final boolean defaultSelection;
    final float high,low;
    static final int GOOD=0xff006e66,FAIR=0xff995300,POOR=0xffb23936,MISSING=0xff64778a;

    ReportMap(String title,String unit,int high,int low,boolean selected){
        this.title=title;this.unit=unit;this.high=high;this.low=low;
        this.layer=-1;this.defaultSelection=selected;
    }
    ReportMap(String title,int layer,boolean selected){
        this.title=title;this.unit="";this.high=4;this.low=3.5f;
        this.layer=layer;this.defaultSelection=selected;
    }
    float value(float[] pin,SitePoint.Cell cell){
        if(layer>=0)return Plot.score(pin,layer);
        if(this==RSRP)return pin[2]==0?Float.NaN:pin[2];
        if(cell==null||this==ROUTE)return Float.NaN;
        String level=this==RSRQ?cell.q():cell.s();
        return level.isEmpty()?Float.NaN:Float.parseFloat(level);
    }
    int color(float v){
        if(this==ROUTE)return GOOD;
        if(!Float.isFinite(v))return MISSING;
        return v>=high?GOOD:v>=low?FAIR:POOR;
    }
    void legend(Canvas c,int y){
        if(this==ROUTE)return;
        String best=unit.isEmpty()?"4,00":Integer.toString((int)high);
        String limit=unit.isEmpty()?"3,50":Integer.toString((int)low);
        String[] labels={"≥ "+best+" "+unit,limit+" à < "+best+" "+unit,"< "+limit+" "+unit,"Indisponible"};
        int[] colors={GOOD,FAIR,POOR,MISSING};
        for(int i=0;i<4;i++){
            int x=42+i*133;
            c.drawCircle(x,y-3,4,paint(colors[i],1,false));
            c.drawText(labels[i],x+10,y,normal);
        }
    }
}
