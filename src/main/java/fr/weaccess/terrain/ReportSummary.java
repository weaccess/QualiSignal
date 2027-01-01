package fr.weaccess.terrain;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import fr.weaccess.terrain.BenchLog.Run;
import fr.weaccess.terrain.PlanReport.Card;
import fr.weaccess.terrain.PlanReport.NeighborRow;
import fr.weaccess.terrain.SignalProfile.Zone;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.PlanReport.*;

/** First A4 page shared by the master PDF, filtered exports and ZIP archives. */
final class ReportSummary {
    private static final int NAVY=0xff102941,PALE_BLUE=0xfff1f6f8,ICE=0xffe6f6f1,RED=0xffaa293b;
    private static final Paint section=paint(NAVY,15,true),bold=paint(NAVY,10,true),
        gold=paint(NeighborSignal.INK,10,true),rule=paint(FAINT,1,false);
    private final Survey s;
    private final PlanReport report;
    private final SignalProfile profile;
    private final int zoneCount;
    private final boolean voice;

    ReportSummary(Survey survey,PlanReport report){
        s=survey;
        this.report=report;
        profile=report.profile;
        zoneCount=profile.ranked.size();
        voice=s.hasVoice();
    }

    static int accent(int color){return color==SignalLevels.RED?RED:0xffae470c;}
    static String number(double value,int decimals){
        if(!Double.isFinite(value))return "—";
        return Voice.num(value,value==Math.rint(value)?0:decimals).replace('.',',');
    }
    private static String metric(double value,int decimals,String unit){
        return Double.isFinite(value)?number(value,decimals)+unit:"—";
    }
    private static void right(Canvas c,String text,int x,int y,Paint p){
        c.drawText(text,x-p.measureText(text),y,p);
    }
    private static void title(Canvas c,String text,String note,int y){
        c.drawText(text,36,y,section);
        right(c,clip(sub,note,515-(int)section.measureText(text)),559,y-1,sub);
    }

    static double meanTcp(BenchLog net,int direction){
        double sum=0;
        int n=0;
        for(Run run:net.runs){
            PerfClient.Result result=run.results[direction];
            if(result!=null&&Double.isFinite(result.mbps)){sum+=result.mbps;n++;}
        }
        return n==0?Double.NaN:sum/n;
    }

    private void header(Canvas c){
        c.drawColor(PAPER);
        c.drawRect(0,0,595,5,paint(SEA,1,false));
        for(int i=0;i<4;i++)c.drawRoundRect(36+i*5,37-i*3.5f,39.5f+i*5,41,1,1,tag);
        c.drawText("QualiSignal",61,41,paint(NAVY,15,true));
        c.drawLine(152,29,152,42,rule);
        c.drawText("WEACCESS",164,40,paint(GRAY,9,true));
        right(c,"MESURES LTE    /    "+s.when,559,40,sub);
        c.drawLine(36,56,559,56,rule);
        c.drawText("Diagnostic radio et réseau",36,87,paint(NAVY,23,true));
        String count=profile.size()+" point"+(profile.size()==1?"":"s");
        String metadata=s.now()+"    /    "+count+"    /    Android "+Build.VERSION.RELEASE;
        right(c,metadata,559,108,small);
        c.drawText(clip(tag,s.name,510-(int)small.measureText(metadata)),36,108,tag);

        double down=meanTcp(s.net,0),up=meanTcp(s.net,1);
        boolean tcp=Double.isFinite(down)||Double.isFinite(up);
        String[] names={s.coverageLabel(),"RSRP moyen",tcp?"TCP descendant":"RSRP minimal",tcp?"TCP montant":"Changements de cellule"};
        String[] values={s.coverage().replace('.',','),s.fresh==0?"—":metric(s.sum/s.fresh,1," dBm"),
            tcp?metric(down,1," Mbit/s"):s.fresh==0?"—":s.worst+" dBm",tcp?metric(up,1," Mbit/s"):""+s.changes};
        c.drawRoundRect(36,124,559,180,4,4,paint(PALE_BLUE,1,false));
        for(int j=0;j<4;j++){
            int x=48+130*j;
            if(j>0)c.drawLine(x-12,135,x-12,169,rule);
            c.drawText(names[j],x,143,sub);
            Paint p=paint(j==0?SEA:NAVY,15,true);
            if(p.measureText(values[j])>113)p.setTextSize(12);
            c.drawText(clip(p,values[j],113),x,166,p);
        }
        String counts=s.fresh+" relevés LTE"+(tcp?"    ·    Minimum "+(s.fresh>0?s.worst+" dBm":"—")+"    ·    Changements de cellule "+s.changes:"")+
            "    ·    Signalements "+s.reportMarkers();
        c.drawText(counts,36,196,sub);
        if(s.walk.enabled)right(c,"Marche  /  Retours rapides "+s.walk.returns,559,196,sub);
    }

    void draw(Canvas c){
        header(c);
        int destinations=s.net.continuous.size();
        // Keep the summary on one sheet, including three ping targets and voice.
        int reserve=(voice?87:0)+(destinations==0?0:62+22*destinations);
        int y;
        if(profile.measured>0){
            // Up to 211 pt between the bottom of the plot and the last zone caption.
            int bottom=Math.min(375,743-reserve-211);
            String missing=profile.measured==profile.size()?"":"   ·   Sans mesure "+(profile.size()-profile.measured);
            title(c,"Profil RSRP","Ordre du parcours    /    dBm"+missing,221);
            new RsrpChart(profile,s.levels.rsrp,244,bottom).draw(c);
            y=zones(c,bottom+56);
        }else{
            y=distribution(c);
        }
        if(destinations>0)y=ping(c,y+29);
        if(voice)y=voicePanel(c,y+28);
        if(y<686&&s.neighborPeak.gap>0){
            peak(c,s,y+19);
        }else if(s.neighborPeak.gap>0){
            NeighborSignal.Peak p=s.neighborPeak;
            int color=NeighborSignal.highlighted(p.gap)?NeighborSignal.HIGHLIGHT:PALE;
            c.drawRoundRect(36,749,559,770,3,3,paint(color,1,false));
            String detail="Écart maximal instantané   "+NeighborSignal.label(p.gap)+" dB    ·    "+fmt(p.observedAt-s.start)+
                "    ·    Voisine "+p.neighbor.label()+"  "+Walk.power(p.neighbor)+"    ·    Service "+p.service.label()+"  "+Walk.power(p.service);
            c.drawText(clip(sub,detail,508),43,763,sub);
        }
        c.drawLine(36,786,559,786,rule);
        c.drawText("QualiSignal "+BuildConfig.VERSION_NAME+"   /   "+(s.name.contains("SIMULATION")?"Données simulées":"Rapport de mesures"),36,809,sub);
        right(c,clip(sub,Build.MANUFACTURER+" "+Build.MODEL,189),484,809,sub);
    }

    private int distribution(Canvas c){
        title(c,"Couverture LTE",profile.size()==0?"Session sans repère":"Aucun repère avec un RSRP valide",231);
        if(s.fresh==0){
            c.drawText("Aucun relevé LTE récent avec un RSRP disponible.",36,260,small);
            return 274;
        }
        int[] counts=s.signalBands();
        int[] colors={SignalLevels.GREEN,SignalLevels.YELLOW,SignalLevels.ORANGE,SignalLevels.RED};
        String[] labels=s.levels.rsrp.labels();
        float left=36;
        for(int i=0;i<4;i++){
            int x=36+i*131;
            float width=523f*counts[i]/s.fresh;
            Paint color=paint(colors[i],1,false);
            c.drawRect(left,252,left+width,267,color);
            left+=width;
            c.drawCircle(x+4,290,4,color);
            c.drawText(labels[i]+" dBm",x+13,293,sub);
            c.drawText(number(counts[i]*100d/s.fresh,1)+" %",x,317,section);
        }
        c.drawText("La couverture correspond à la part des relevés LTE valides dans les plages verte et jaune.",36,345,small);
        return 355;
    }

    private String calls(){
        int total=s.sites.size()+s.walk.calls.size(),connected=0;
        if(total==0)return "";
        String failed="";
        for(SitePoint a:s.sites){
            if(a.connected)connected++;
            else failed="P"+a.number+" non établi";
        }
        for(Walk.Leg leg:s.walk.calls.values())if(leg.active>0)connected++;
        return "Appels établis   "+connected+" / "+total+(total-connected==1&&!failed.isEmpty()?"   ·   "+failed:"");
    }

    private int voicePanel(Canvas c,int y){
        title(c,"Tests voix",calls(),y);
        String[] names={"Dernier MOS ALE","Dernier codec","Pertes RX max.","Audio masqué max."};
        String[] values={metric(s.lastScore,2,""),show(s.lastCodec),val(s.maxLost," %").replace('.',','),val(s.maxConcealed," %").replace('.',',')};
        c.drawRoundRect(36,y+11,559,y+59,4,4,paint(ICE,1,false));
        for(int i=0;i<4;i++){
            int x=48+i*131;
            if(i>0)c.drawLine(x-12,y+20,x-12,y+50,rule);
            c.drawText(names[i],x,y+28,tag);
            c.drawText(clip(section,values[i],110),x,y+49,section);
        }
        return y+59;
    }

    private int ping(Canvas c,int y){
        title(c,"Latence par destination","Ping de session",y);
        int[] x={48,239,331,429,544};
        String[] headers={"Destination","Moyenne","P95","Pertes","Reçus / émis"};
        c.drawRoundRect(36,y+11,559,y+33,2,2,bold);
        Paint white=paint(PAPER,9,true);
        c.drawText(headers[0],x[0],y+26,white);
        for(int i=1;i<headers.length;i++)right(c,headers[i],x[i],y+26,white);
        y+=33;
        for(BenchLog.Echo e:s.net.continuous.values()){
            c.drawText(clip(normal,e.target,121),x[0],y+15,normal);
            right(c,metric(e.mean(),1," ms"),x[1],y+15,normal);
            right(c,metric(e.p95(),1," ms"),x[2],y+15,normal);
            right(c,metric(e.loss(),2," %"),x[3],y+15,normal);
            right(c,e.good.size()+" / "+e.sent,x[4],y+15,normal);
            y+=22;
            c.drawLine(36,y,559,y,rule);
        }
        return y;
    }

    private int zones(Canvas c,int y){
        String count=zoneCount+(zoneCount==1?" zone":" zones")+"    /    "+profile.weak+(profile.weak==1?" point":" points")+" sous "+profile.threshold+" dBm";
        title(c,"Zones à contrôler",count,y);
        if(zoneCount==0){
            c.drawRoundRect(36,y+14,559,y+55,4,4,paint(ICE,1,false));
            c.drawText("Tous les repères avec un RSRP disponible atteignent le seuil de "+profile.threshold+" dBm.",48,y+39,tag);
            return y+57;
        }
        int shown=Math.min(zoneCount,SignalProfile.SUMMARY_LIMIT);
        int start=y+14;
        int height=zoneCount<=2?110:22+shown*(shown==3?27:18);
        if(zoneCount>2){
            c.drawRoundRect(36,start,559,start+22,2,2,bold);
            row(c,45,start+15,new int[]{70,121,178,247,315,378,504},paint(PAPER,9,true),
                "Zone","Point bas","RSRP","PCI serv.","PCI vois.","Écart","TCP desc. / mont.");
        }
        for(int i=0;i<shown;i++){
            Zone zone=profile.ranked.get(i);
            PointInfo point=new PointInfo(zone);
            if(zoneCount<=2)point.card(c,36+267*i,start,zoneCount==1?523:256);
            else point.rowAt(c,start+22,i,(height-22)/shown);
        }
        int end=start+height;
        if(zoneCount>SignalProfile.SUMMARY_LIMIT){
            String message="Les "+shown+" zones au RSRP le plus faible figurent ici. "+
                (s.walk.enabled?"Voir le bilan de marche et marche.csv.":"Les "+zoneCount+" zones sont repérées dans le comparatif.");
            c.drawText(message,36,end+13,tag);
            end+=14;
        }
        String notes=zoneCount<=2?"Surlignage dès +"+NeighborSignal.HIGHLIGHT_DB+" dB entre voisine et service. Les pertes UDP sont mesurées en réception sur le mobile."
            :"Valeurs au point le plus faible de chaque zone. RSRP en dBm, écart en dB et débits TCP en Mbit/s.";
        c.drawText(notes,36,end+15,sub);
        return end+15;
    }

    private final class PointInfo {
        final Zone zone;
        final int color;
        final String pci,other,power,neighborPower,gap,down,up,loss;
        final boolean highlighted;

        PointInfo(Zone zone){
            this.zone=zone;
            int no=zone.lowest;
            Card card=report.points.get(no);
            Walk.Mark mark=no<=s.walk.marks.size()?s.walk.marks.get(no-1):null;
            if(card==null&&mark!=null&&mark.point!=null)card=new Card(mark.point,true);
            SitePoint.Reading service=card!=null&&card.cell!=null?card.cell.first:mark==null?null:mark.cell;
            NeighborRow neighbor=card==null?null:card.strongest();
            color=s.levels.rsrp.color(profile.power(no));
            power=number(profile.power(no),1);
            pci=service==null?"—":show(service.pci);
            other=neighbor==null?"—":show(neighbor.cell.first.pci);
            neighborPower=neighbor==null?"—":number(Double.parseDouble(neighbor.power),1)+" dBm";
            gap=neighbor==null?"—":NeighborSignal.label(neighbor.gap).replace('.',',');
            highlighted=neighbor!=null&&NeighborSignal.highlighted(neighbor.gap);
            Run run=card==null?null:card.run;
            down=run==null||run.results[0]==null?"—":number(run.results[0].mbps,2);
            up=run==null||run.results[1]==null?"—":number(run.results[1].mbps,2);
            loss=run==null||run.results[2]==null?"—":metric(run.results[2].loss,2," %");
        }

        void card(Canvas c,int x,int y,int width){
            int end=x+width;
            c.drawRoundRect(x,y,end,y+110,6,6,paint(FAINT,1,false));
            c.drawRoundRect(x+1,y+1,end-1,y+109,5,5,paint(PAPER,1,false));
            c.drawRoundRect(x+11,y+10,x+49,y+28,9,9,paint(color,1,false));
            center(c,"P"+zone.lowest,x+30,y+22,paint(color==SignalLevels.RED?PAPER:INK,9,true));
            c.drawText("Service PCI "+pci,x+56,y+23,bold);
            right(c,power+" dBm",end-13,y+23,paint(accent(color),12,true));
            if(zone.first!=zone.last)c.drawText("Zone "+zone.label(),x+13,y+39,sub);
            c.drawText("Voisine PCI "+other,x+13,y+56,normal);
            right(c,neighborPower,end-89,y+56,small);
            if(highlighted)c.drawRoundRect(end-75,y+43,end-13,y+61,3,3,paint(NeighborSignal.HIGHLIGHT,1,false));
            center(c,gap.equals("—")?gap:gap+" dB",end-44,y+56,highlighted?gold:bold);
            c.drawLine(x+13,y+68,end-13,y+68,rule);
            String[] labels={"TCP desc.","TCP mont.","Pertes UDP"};
            String[] values={speed(down),speed(up),loss};
            for(int j=0;j<3;j++){
                int left=x+13+j*width/3;
                c.drawText(labels[j],left,y+84,sub);
                c.drawText(values[j],left,y+100,bold);
            }
        }

        String speed(String value){return value.equals("—")?value:value+" Mbit/s";}

        void rowAt(Canvas c,int start,int index,int height){
            int y=start+height*index;
            if(index%2==0)c.drawRect(36,y,559,y+height,paint(PALE,1,false));
            c.drawRect(36,y,39,y+height,paint(color,1,false));
            int baseline=y+height/2+3;
            c.drawText(zone.label(),45,baseline,tag);
            right(c,"P"+zone.lowest,166,baseline,normal);
            right(c,power,223,baseline,paint(accent(color),10,true));
            right(c,pci,292,baseline,normal);
            right(c,other,360,baseline,normal);
            if(highlighted)c.drawRoundRect(383,y+2,429,y+height-2,2,2,paint(NeighborSignal.HIGHLIGHT,1,false));
            right(c,gap,423,baseline,highlighted?gold:normal);
            right(c,down+" / "+up,549,baseline,normal);
        }
    }
}
