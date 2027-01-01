package fr.weaccess.terrain;
import android.graphics.*;
import java.util.*;
import java.io.IOException;
import static fr.weaccess.terrain.PlanReport.*;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.Walk.*;

final class WalkReport {
    static final int BLUE=0xff2863c5,RED=0xffb52b46,AMBER=0xffffbe53;
    static int color(Change c){return c.audio?RED:c.back?AMBER:BLUE;}
    static void marker(Canvas c,float x,float y,float factor,String s,int color,boolean square){
        float r=factor*(square?11:8);
        Paint edge=paint(INK,1,false),body=paint(color,1,false);
        if(square){
            c.drawRoundRect(x-r,y-r,x+r,y+r,4*factor,4*factor,edge);
            r-=factor;c.drawRoundRect(x-r,y-r,x+r,y+r,3*factor,3*factor,body);
        }else{c.drawCircle(x,y,r,edge);c.drawCircle(x,y,r-factor,body);}
        Paint t=paint(color==RED||color==BLUE?PAPER:INK,8,true);
        t.setTextSize((s.length()>=4?7:9)*factor);t.setTextAlign(Paint.Align.CENTER);
        c.drawText(s,x,y-(t.ascent()+t.descent())/2,t);
    }
    static RectF map(Canvas c,Bitmap img,RectF bounds,float scale,Walk w){
        return map(c,img,bounds,scale,w,false);
    }
    private static RectF map(Canvas c,Bitmap img,RectF bounds,float scale,Walk w,boolean report){
        RectF r=Plot.background(c,img,bounds);
        Paint path=paint(INK,1,false);path.setStrokeCap(Paint.Cap.ROUND);
        Path line=new Path();long last=0;
        for(Mark m:w.marks){
            float x=r.left+m.pin[0]*r.width(),y=r.top+m.pin[1]*r.height();
            if(last==0||m.time-last>INTERPOLATE)line.moveTo(x,y);else line.lineTo(x,y);
            last=m.time;
        }
        path.setStyle(Paint.Style.STROKE);path.setStrokeWidth(5*scale);path.setColor(PAPER);c.drawPath(line,path);
        path.setStrokeWidth(2.4f*scale);path.setColor(SEA);c.drawPath(line,path);
        int n=0;
        if(report){
            ReportPins pins=new ReportPins(bounds,r);
            for(Mark m:w.marks)pins.add(m.pin,Integer.toString(++n),MINT,false);
            for(Change h:w.changes)if(h.position!=null)pins.add(h.position,"T"+h.no,color(h),true);
            pins.draw(c);
            return r;
        }
        for(Mark m:w.marks)marker(c,r.left+m.pin[0]*r.width(),r.top+m.pin[1]*r.height(),scale,""+(++n),MINT,false);
        for(Change h:w.changes)if(h.position!=null){
            float x=r.left+h.position[0]*r.width(),y=r.top+h.position[1]*r.height();
            float above=0,below=0;
            for(int j=Math.max(0,h.left-2);j<Math.min(w.marks.size(),h.right+1);j++){
                float[] pin=w.marks.get(j).pin;
                float dx=r.left+pin[0]*r.width()-x,dy=r.top+pin[1]*r.height()-y;
                if(Math.abs(dx)<20*scale){
                    if(Math.abs(dy+24*scale)<20*scale)above++;
                    if(Math.abs(dy-24*scale)<20*scale)below++;
                }
            }
            float cy=y+(y<r.top+35*scale||above>below&&y<r.bottom-35*scale?24:-24)*scale;
            path.setStrokeWidth(1.3f*scale);path.setColor(INK);c.drawLine(x,y,x,cy,path);
            marker(c,x,cy,scale,"T"+h.no,color(h),true);
        }
        return r;
    }
    static int groups(int n,int per){return (n+per-1)/per;}
    static int perPage(Survey s){return s.hasVoice()?6:8;}
    static int pages(Survey s){
        Walk w=s.walk;
        if(!w.enabled)return 0;
        return 1+groups(w.changes.size(),perPage(s))+groups(w.matrix.size(),18)+groups(w.calls.size(),16)+groups(w.alerts.size(),12);
    }
    static void line(Canvas c,String[] labels,int[] pos,int y,int index){
        boolean head=index<0;
        c.drawRect(36,y-15,559,y+9,paint(head?INK:index%2==0?PALE:PAPER,1,false));
        for(int i=0;i<pos.length;i++){
            int width=(i+1==pos.length?559:pos[i+1])-pos[i]-4;
            Paint p=head?paint(PAPER,9,true):i==0?tag:normal;
            c.drawText(clip(p,labels[i],width),pos[i],y+1,p);
        }
    }
    static void overview(RasterPdf doc,Survey s,Bitmap img,SignalProfile profile)throws IOException{
        Walk w=s.walk;
        Canvas c=doc.page();frame(c,s,"Marche   /   Mobilité LTE");
        boolean voice=s.hasVoice();
        int[] metrics={w.marks.size(),w.changes.size(),voice?w.activeChanges:w.alerts.size(),w.returns};
        String[] titles={"Repères","Transitions",voice?"En appel":"Alertes de voisinage","Retours rapides"};
        for(int i=0;i<4;i++){
            int x=36+i*132;
            c.drawRoundRect(x,116,x+126,169,6,6,paint(PALE,1,false));
            c.drawText(titles[i],x+10,134,small);c.drawText(""+metrics[i],x+10,158,paint(SEA,18,true));
        }
        c.drawRect(36,181,559,488,paint(PALE,1,false));
        if(img!=null&&!w.marks.isEmpty())map(c,img,new RectF(50,197,545,472),1,w,true);
        else c.drawText("Parcours sans repères sur plan",54,220,dark);
        int[] colors={MINT,BLUE,AMBER,RED};
        String[] labels={"Repère","Transition","Retour ≤ 10 s","Coupure proche"};
        for(int i=0;i<(voice?4:3);i++){int x=45+i*(voice?125:175);marker(c,x,510,.73f,i==0?"1":"T",colors[i],i!=0);c.drawText(labels[i],x+14,514,normal);}
        int located=0;for(Change h:w.changes)if(h.position!=null)located++;
        c.drawText("Transitions situées   "+located+" / "+w.changes.size()+"    ·    Relevés LTE   "+w.fresh+"    ·    Ruptures de suivi   "+w.breaks,36,550,dark);
        if(voice)c.drawText("Interruptions WebRTC cumulées   "+w.audio()+"    ·    Alertes de voisinage   "+w.alerts.size(),36,573,dark);
        if(profile.ranked.size()>SignalProfile.SUMMARY_LIMIT){
            zoneIndex(c,profile);
            doc.finishPage();
            return;
        }
        c.drawText("Lecture du parcours",36,612,paint(INK,14,true));
        String[] guide={"La position de chaque transition est estimée entre deux appuis espacés de 60 s au maximum.",
        "L’heure correspond au premier relevé de la nouvelle cellule. La précision dépend du modem.",
        voice?"Une transition en appel suppose deux relevés pendant la même communication active."
            :"Un retour rapide correspond à un trajet A → B → A en 10 s maximum.",
        voice?"Le rouge repère une interruption WebRTC dans les 2 s avant ou après la transition."
            :"Une rupture de suivi indique une période sans relevé LTE exploitable.",
        voice?"Une proximité temporelle ne prouve pas la cause. Confirmer le handover dans les traces RRC."
            :"Un changement de cellule doit être confirmé dans les traces RRC pour établir un handover.",
        "Les tirets indiquent une donnée absente. Les détails horodatés sont dans le ZIP."};
        for(int i=0;i<guide.length;i++)c.drawText(guide[i],36,635+i*19,small);
        doc.finishPage();
    }
    // Walking sessions have no fixed-point comparison pages. Use the existing
    // mobility overview to list the weak stretches in order of severity.
    private static void zoneIndex(Canvas c,SignalProfile profile){
        int count=profile.ranked.size();
        c.drawText("Zones à contrôler",36,606,paint(INK,14,true));
        c.drawText("Repères consécutifs sous "+profile.threshold+" dBm, classés par RSRP minimal (dBm).",36,623,small);
        int columns=Math.min(5,Math.max(2,groups(count,12)));
        int rows=Math.min(12,groups(count,columns));
        int width=523/columns;
        int step=Math.min(21,150/rows);
        for(int i=0;i<Math.min(count,columns*rows);i++){
            SignalProfile.Zone z=profile.ranked.get(i);
            int x=36+i/rows*width,y=638+i%rows*step;
            if((i%rows)%2==0)c.drawRect(x,y-9,x+width-2,y+3,paint(PALE,1,false));
            c.drawText(z.label(),x+4,y,tag);
            String power=ReportSummary.number(profile.power(z.lowest),1);
            c.drawText(power,x+width-8-normal.measureText(power),y,normal);
        }
        if(count>columns*rows)c.drawText("Les "+columns*rows+" premières zones sur "+count+" sont affichées. Tous les repères figurent dans marche.csv.",36,780,sub);
    }

    static void render(RasterPdf doc,Survey s)throws IOException{
        Walk w=s.walk;
        if(!w.enabled)return;
        Canvas c;
        boolean voice=s.hasVoice();
        int perPage=perPage(s),step=voice?98:76;
        for(int i=0;i<w.changes.size();i+=perPage){
            c=doc.page();frame(c,s,"Chronologie des transitions");
            for(int j=0;j<perPage&&i+j<w.changes.size();j++){
                Change h=w.changes.get(i+j);int y=115+step*j;
                c.drawRoundRect(36,y,559,y+step-7,6,6,paint(PALE,1,false));marker(c,56,y+20,1,"T"+h.no,color(h),true);
                c.drawText(ms(h.time-w.start)+"    ·    "+kind(h.from,h.to)+"    ·    "+h.location()+(h.back?"    ·    Retour rapide":""),77,y+24,dark);
                c.drawText("PCI / EARFCN   "+label(h.from)+"   "+power(h.from)+"     →     "+label(h.to)+"   "+power(h.to),48,y+44,tag);
                String detail=voice?(h.call.isEmpty()?"Appel actif non établi sur les deux relevés":"Appel "+h.call+"   ·   "+h.route)
                    :"ECI   "+Walk.show(h.from.eci)+" → "+Walk.show(h.to.eci);
                c.drawText("Relevés espacés de "+(h.time-h.from.time)+" ms    ·    "+detail,48,y+60,normal);
                if(voice)c.drawText("Coupures "+PlanReport.show(h.count())+"     Cumul "+val(h.duration()," ms")+"     Perte max "+val(h.loss," %")+"     Gigue max "+val(h.jitter," ms")+"     Masquage "+val(h.mask," %"),48,y+79,small);
            }
            if(voice)c.drawText("Fenêtre audio de ±2 s. Des fenêtres proches peuvent partager une même interruption.",36,731,small);
            c.drawText("L’intervalle entre deux mesures ne donne pas la durée du handover.",36,748,small);
            doc.finishPage();
        }
        List<Pair> pairs=new ArrayList<>(w.matrix.values());
        for(int i=0;i<pairs.size();i+=18){
            c=doc.page();frame(c,s,"Matrice des transitions observées");
            c.drawText("Source et cible indiquées par PCI / EARFCN. Une ligne par paire orientée de cellules.",36,122,small);
            int[] pos=voice?new int[]{44,150,255,318,387,464}:new int[]{44,188,332,430};
            line(c,voice?new String[]{"Source","Cible","Total","En appel","Retours","Avec coupure"}
                :new String[]{"Source","Cible","Total","Retours rapides"},pos,155,-1);
            for(int j=0;j<18&&i+j<pairs.size();j++){
                Pair p=pairs.get(i+j);
                line(c,voice?new String[]{label(p.from),label(p.to),""+p.count,""+p.active,""+p.returns,""+p.audio}
                    :new String[]{label(p.from),label(p.to),""+p.count,""+p.returns},pos,182+27*j,j);
            }
            c.drawText("Retours rapides    A → B → A en 10 s maximum, comptés sur la transition de retour.",36,700,small);
            if(voice)c.drawText("Avec coupure    nombre de transitions proches d’une interruption signalée par WebRTC.",36,718,small);
            c.drawText("Les identifiants ECI et les niveaux avant et après figurent dans les fichiers CSV.",36,voice?736:718,small);
            doc.finishPage();
        }
        List<Leg> legs=new ArrayList<>(w.calls.values());
        for(int i=0;i<legs.size();i+=16){
            c=doc.page();frame(c,s,"Appels Rainbow pendant la marche");
            int[] pos={41,100,191,264,316,357,404,454,503};
            line(c,new String[]{"Début","Essai","État","Voix (s)","Cell.","↓","↑","ALE","A/R"},pos,144,-1);
            for(int j=0;j<16&&i+j<legs.size();j++){
                Leg l=legs.get(i+j);line(c,new String[]{fmt(l.start-w.start),l.key,l.metrics.echo?"Écho "+(l.active>0?"OK":"KO"):l.state(),l.active>0&&l.end>0?Voice.num((l.end-l.active)/1000d,1):"—",""+l.transitions,PlanReport.show(l.desc()),PlanReport.show(l.mont()),PlanReport.show(l.metrics.ale),PlanReport.show(l.metrics.round)},pos,172+28*j,j);
            }
            c.drawText("ALE = MOS réseau estimé. A/R = ViSQOL aller-retour. ↓ et ↑ = ViSQOL appairé. Cell. = transitions.",36,676,small);
            c.drawText("Chaque appel peut traverser plusieurs cellules. Les repères ne reçoivent pas de MOS individuel.",36,694,small);
            c.drawText("Les pauses entre appels sont exclues du décompte des transitions en communication.",36,712,small);doc.finishPage();
        }
        for(int i=0;i<w.alerts.size();i+=12){
            c=doc.page();frame(c,s,"Voisines durablement plus fortes");
            c.drawText("Écart d’au moins 6 dB pendant 5 s ou plus, avec trois mesures distinctes au minimum.",36,124,small);
            for(int j=0;j<12&&j+i<w.alerts.size();j++){
                Alert h=w.alerts.get(j+i);int y=158+j*46;
                c.drawRect(36,y-16,559,y+25,paint(NeighborSignal.HIGHLIGHT,1,false));
                c.drawText(ms(h.source.time-w.start)+"   ·   "+h.title(),46,y,paint(NeighborSignal.INK,11,true));
                c.drawText("Servante   "+power(h.source)+"    ·    Voisine   "+power(h.neighbor)+"    ·    Durée observée   "+Voice.num((h.neighbor.time-h.since)/1000d,1)+" s",46,y+17,normal);
            }
            c.drawText("Ces observations invitent à vérifier la mobilité, les priorités et les traces du réseau.",36,743,small);doc.finishPage();
        }
    }
}
