package fr.weaccess.terrain;
import android.content.*;
import android.graphics.*;
import android.os.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;

final class Survey {
    static final int PAPER=0xffffffff,INK=0xff0d1d30,MINT=0xff57e5bb,GRAY=0xff486175,TEAL=0xff006857;
    final Walk walk=new Walk();
    final NeighborSignal.Peak neighborPeak=new NeighborSignal.Peak();
    final BenchLog net=new BenchLog();
    final File root;
    final ArrayList<String> logs=new ArrayList<>();
    final ArrayList<float[]> points=new ArrayList<>();
    final ArrayList<SitePoint> sites=new ArrayList<>();
    final ArrayList<SitePoint> radioPoints=new ArrayList<>();
    SitePoint pending;
    File directory(){return new File(root,base);}
    List<SitePoint> fixedPoints(){
        List<SitePoint> ordered=new ArrayList<>(sites);
        ordered.addAll(radioPoints);
        ordered.sort(Comparator.comparingInt(p->p.number));
        return ordered;
    }
    // Mutate only on the main thread. The undo list lives until publication so
    // a failed import can be retried without losing the previous values.
    List<Runnable> applyStation(Map<String,double[]> data){
        List<Runnable> undo=new ArrayList<>();
        for(SitePoint p:sites){
            double[] values=data.get(p.key);
            if(values==null||SitePoint.count(values)==0)continue;
            double[] old=p.up.clone();
            String source=p.source;
            if(p.apply(values,"ZIP"))undo.add(()->{
                System.arraycopy(old,0,p.up,0,old.length);p.source=source;p.updatePin();
            });
        }
        for(Walk.Leg leg:walk.calls.values()){
            double[] values=data.get(leg.key);
            if(values==null)continue;
            double[] old=leg.up;
            String source=leg.source;
            if(walk.apply(leg.key,values,"ZIP"))undo.add(()->{leg.up=old;leg.source=source;});
        }
        return undo;
    }
    SitePoint markCall(float x,float y,Radio r,String id){
        long t=Voice.now();
        SitePoint a=new SitePoint(points.size()+1,x,y,id,now(),t);
        SitePoint.Reading cell=r.reading();
        if(cell.valid(t))a.setSpot(cell);
        points.add(a.pin);sites.add(a);pending=a;
        String old=statsId;statsId=";"+id+";terrain;";
        save("POINT","Appel P"+a.number+" · "+id,Voice.num(x*100,3),Voice.num(y*100,3));
        statsId=old;
        return a;
    }
    void settle(Voice v,Radio r,boolean cancelled){
        SitePoint a=pending;if(a==null)return;
        long t=Voice.now();
        if(v.trial.engaged&&a.key.equals(v.trial.key)){
            a.sample(r,v,t);return;
        }
        a.end(t,cancelled);
        if(LocalScore.jobs.get()!=0){return;}
        a.finishScore(directory());
        pending=null;
        event("P"+a.number+" · "+a.key+" · "+a.state+(a.metrics.echo?" · "+a.metrics.notes():" · MOS desc. "+val(a.desc(),"")));
    }
    final ArrayList<String> events=new ArrayList<>();
    final ArrayDeque<Integer> graph=new ArrayDeque<>();
    String name="",base="",lastKey="",lastPci="",lastRoute="",lastData="",when="",error="",lastRaw="";
    File file;
    BufferedWriter writer;
    // Writers are opened and closed on the main thread. Two windows can share filesDir.
    private static int openWriters;
    static boolean recording(){return openWriters>0;}
    int rows,changes,markers,fresh;
    SignalLevels levels;
    // Keep distinct sample counts so a threshold change also applies to the start of the run.
    private final Map<Integer,Integer> powers=new HashMap<>();
    double sum=0;int worst=0;
    long start,elapsed,prevTs=-1,prevStats=-1;
    double minScore=Double.POSITIVE_INFINITY,lastScore=Double.NaN;
    String lastCodec="",maxLost="",maxConcealed="";
    boolean radioBreak=true;
    Survey(Context c){
        root=new File(c.getFilesDir(),"sessions");root.mkdirs();
        levels=new SignalLevels(c.getSharedPreferences("terrain",Context.MODE_PRIVATE));
    }
    static String fmt(long ms){long s=ms/1000;return String.format(Locale.FRANCE,"%02d:%02d:%02d",s/3600,(s/60)%60,s%60);}
    boolean running(){return writer!=null;}
    String now(){return fmt(running()?Voice.now()-start:elapsed);}
    static String safe(String str){String s=str.replace(';',',').replaceAll("[\\r\\n\\t\"]"," ").trim();return s.matches("^[=+@-].*")?"'"+s:s;}
    void begin(String label) throws IOException{
        if(running())throw new IOException("Session déjà ouverte");
        name=safe(label);when=LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm:ss"));
        base="Terrain_"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        file=new File(root,base+".csv");writer=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8));
        openWriters++;
        writer.write("\ufeffutc;t_ms;type;parcours;evenement;route;sim_data;plmn;tac;eci;pci;earfcn;bande;rsrp_dbm;rsrq_db;rssnr_android_db;age_radio_ms;voisins;appel;media;codec;mos_ale_moyen_appel;qualite_ale;rtt_ale_moy_ms;buffer_ale_moy_ms;rtt_rtcp_ms;jitter_rtp_ms;rx_cumul;perdus_cumul;rejetes_cumul;perte_intervalle_pct;echantillons_cumul;masques_cumul;masquage_intervalle_pct;interruptions_cumul;duree_interruptions_cumul_ms;age_stats_ms;x_plan_pct;y_plan_pct;terminal;android;latitude;longitude;precision_m;age_position_ms;numero_releve_ale;essai;role;temps_audio_ms;rssi_dbm;cqi;timing_advance\n");
        start=Voice.now();event("Début · "+name);
    }
    void event(String msg){
        String line=now()+"   "+msg;
        logs.add(0,line);if(logs.size()>80)logs.remove(logs.size()-1);
        if(running()){
            if(events.size()<2000)events.add(line);
            save("EVT",safe(msg),"","");
        }
    }
    void finish(){if(!running())return;elapsed=Voice.now()-start;event("Fin de session");close();}
    void close(){
        if(writer==null)return;
        try{writer.close();}catch(IOException e){error="Échec d’écriture";}
        finally{writer=null;openWriters--;}
    }
    void save(String type,String msg,String x,String y){
        if(!running())return;
        try{
            String suffix=lastData;
            if(lastData.isEmpty()) suffix=new String(new char[31]).replace((char)0,(char)59);
            writer.write(String.join(";",Instant.now().toString(),""+(Voice.now()-start),type,name,msg,suffix,x,y,safe(Build.MANUFACTURER+" "+Build.MODEL),Build.VERSION.RELEASE,geo,statsId,extraRadio)+"\n");
            if(!type.equals("MES")||rows%4==0)writer.flush();
        }catch(IOException e){error="Stockage indisponible · session arrêtée";close();}
    }
    String extraRadio=";;";
    String geo=";;;",statsId=";;;";
    SitePoint point(float x,float y,Radio r){
        long time=Voice.now();
        SitePoint point=new SitePoint(points.size()+1,x,y,Trial.id(),now(),time);
        point.state="Repère radio";point.manual=true;
        SitePoint.Reading cell=r.reading();
        if(cell.valid(time))point.setSpot(cell);
        if(!walk.enabled){
            for(SitePoint.Reading neighbor:r.cells){
                if(neighbor.valid(time))point.nearby.computeIfAbsent(neighbor.freq+"/"+neighbor.pci,
                    key->new SitePoint.Cell(neighbor)).add(neighbor);
            }
            radioPoints.add(point);
        }
        points.add(point.pin);
        String msg="Repère "+points.size()+" · PCI "+r.pci;
        String line=now()+"   "+msg;
        logs.add(0,line);if(logs.size()>80)logs.remove(logs.size()-1);
        save("POINT",msg,Voice.num(x*100,3),Voice.num(y*100,3));
        return point;
    }
    String current="",feed="";
    void sample(Radio r,Voice v,android.location.Location gps){
        boolean valid=r.age()>=0&&r.age()<=5000&&!r.rsrp.isEmpty();
        int strength=valid?Integer.parseInt(r.rsrp):0;
        graph.add(strength);if(graph.size()>120)graph.removeFirst();
        if(!running())return;
        neighborPeak.observe(r,Voice.now());
        long age=v.lastRaw==0?-1:Voice.now()-v.lastRaw;
        boolean raw=v.active&&age>=0&&age<2500;
        String[] data={r.route,""+r.dataId,r.plmn,r.tac,r.ci,r.pci,r.freq,r.band,r.rsrp,r.rsrq,r.snr,r.age()<0?"":""+r.age(),r.neighbors,v.state,v.inCall?v.environment().label+" · "+v.path:"",
            v.active?v.codec:"",v.active?v.mos:"",v.active?v.quality:"",v.active?v.rtt:"",v.active?v.buffer:"",raw?v.rawRtt:"",raw?v.jitter:"",
            v.active?v.received:"",v.active?v.lost:"",v.active?v.discard:"",raw?v.pctLost:"",raw?v.samples:"",raw?v.concealed:"",raw?v.deltaConceal:"",raw?v.cuts:"",raw?v.gapMs:"",age>=0&&v.active?""+age:""};
        lastData=String.join(";",data);extraRadio=String.join(";",r.rssi,r.cqi,r.ta);
        geo=gps==null?";;;":gps.getLatitude()+";"+gps.getLongitude()+";"+gps.getAccuracy()+";"+(Voice.now()-gps.getElapsedRealtimeNanos()/1000000);
        statsId=(v.active&&v.sdkCount>0?""+v.sdkCount:"")+";"+(v.trial.engaged?v.trial.key+";"+(v.trial.echo?"echo":v.trial.station?"station":"terrain")+";"+(v.activeAt>0?""+(Voice.now()-v.activeAt):""):";;");
        settle(v,r,false);
        walk.tick(this,r,v,Voice.now());
        SitePoint a=pending;
        boolean marked=a!=null&&v.trial.engaged&&a.key.equals(v.trial.key);
        rows++;save("MES","",marked?Voice.num(a.pin[0]*100,3):"",marked?Voice.num(a.pin[1]*100,3):"");
        if(!lastRoute.equals(r.route)){event("Accès par défaut · "+r.route);lastRoute=r.route;}
        if(walk.enabled){changes=walk.changes.size();}else if(!r.key.isEmpty()&&r.age()<=5000&&r.age()>=0){
            String key=r.dataId+"|"+r.key;
            if(!lastKey.isEmpty()&&!key.equals(lastKey)&&!radioBreak){
                changes++;event("Cellule observée · PCI "+lastPci+" → "+r.pci);
            }
            if(radioBreak)event("Cellule LTE · PCI "+r.pci+" · EARFCN "+r.freq);
            radioBreak=false;lastKey=key;lastPci=r.pci;
        }else if(!radioBreak){event("Cellule absente ou relevé ancien");radioBreak=true;}
        if(valid&&prevTs!=r.measured){
            prevTs=r.measured;recordPower(strength);
        }
        if(v.active&&!v.mos.isEmpty()){
            lastScore=Double.parseDouble(v.mos);minScore=Math.min(minScore,lastScore);lastCodec=v.codec;
        }
        if(raw&&prevStats!=v.lastRaw){
            prevStats=v.lastRaw;
            if(!v.pctLost.isEmpty()&&(maxLost.isEmpty()||Double.parseDouble(v.pctLost)>Double.parseDouble(maxLost)))maxLost=v.pctLost;
            if(!v.deltaConceal.isEmpty()&&(maxConcealed.isEmpty()||Double.parseDouble(v.deltaConceal)>Double.parseDouble(maxConcealed)))maxConcealed=v.deltaConceal;
        }
    }
    static String val(String x,String suffix){return x.isEmpty()?"—":x+suffix;}
    String mapSummary(){
        int down=0,up=0,both=0;
        for(SitePoint a:sites){if(SitePoint.count(a.down)>0)down++;if(SitePoint.count(a.up)>0)up++;if(SitePoint.count(a.down)>0&&SitePoint.count(a.up)>0)both++;}
        int echoes=0,ar=0,ale=0;
        for(SitePoint a:sites)if(a.metrics.echo){echoes++;if(!a.metrics.round.isEmpty())ar++;if(!a.ale.isEmpty())ale++;}
        if(echoes>0)return "Écho ALE "+ale+"/"+echoes+"   ·   ViSQOL A/R "+ar+"/"+echoes+"   ·   Appairés ↓ "+down+" ↑ "+up;
        return "Descendant  "+down+"/"+sites.size()+"     ·     Montant  "+up+"/"+sites.size()+"     ·     Deux sens  "+both+"/"+sites.size();
    }
    void recordPower(int strength){
        fresh++;sum+=strength;worst=Math.min(strength,worst);
        powers.merge(strength,1,Integer::sum);
    }
    String coverageLabel(){return "RSRP ≥ "+levels.rsrp.yellow+" dBm";}
    String coverage(){
        if(fresh==0)return "—";
        int good=0;
        for(var e:powers.entrySet())if(e.getKey()>=levels.rsrp.yellow)good+=e.getValue();
        return Voice.num(100d*good/fresh,1)+" %";
    }
    String[][] results(){return new String[][]{
        {"Durée de la session",now()},{"Relevés LTE distincts et récents",""+fresh},{"RSRP moyen",fresh==0?"—":Voice.num(sum/fresh,1)+" dBm"},
        {"RSRP minimal",fresh==0?"—":worst+" dBm"},{"Relevés avec "+coverageLabel(),coverage()},{"Changements de cellule observés",""+changes},
        {"Défauts signalés par le technicien",""+markers},{"Dernier codec observé",val(lastCodec,"")},{"Dernier MOS moyen ALE (appel)",val(Voice.num(lastScore,2),"")},
        {"Pertes RX maximales par intervalle",val(maxLost," %")},{"Audio masqué maximal par intervalle",val(maxConcealed," %")},{"Repères sur plan",""+points.size()}};}
    static Paint paint(int color,int size,boolean bold){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(size);p.setColor(color);if(bold)p.setTypeface(Typeface.DEFAULT_BOLD);return p;
    }
    static String clip(Paint p,String s,int w){return p.measureText(s)>w?s.substring(0,p.breakText(s,true,w-13,null))+"…":s;}
    void pdf(Bitmap plan)throws IOException{
        ReportStore.publish(this,plan);
    }
    void writeReport(Bitmap plan,File tables,File temp)throws IOException{
        SitePoint.export(tables,fixedPoints());
        net.export(tables);walk.export(tables);
        LocalScore.snapshot(this,tables);
        PlanReport report=new PlanReport(this,plan);
        int pages=1+report.pages()+WalkReport.pages(walk)+(events.size()+26)/27;
        try(OutputStream stream=new FileOutputStream(temp);
            RasterPdf doc=new RasterPdf(stream,pages,report.mapNames(),tables.getName())){
            Canvas summary=doc.page();
            PlanReport.frame(summary,this,"Synthèse de la session");
            summary.drawText(Build.MANUFACTURER+" "+Build.MODEL+"    ·    Android "+Build.VERSION.RELEASE,36,117,PlanReport.small);
            String[][] metrics=results();
            for(int i=0;i<metrics.length;i++){
                int x=36+(i%2)*265,y=132+(i/2)*56;
                summary.drawRoundRect(x,y,x+258,y+49,5,5,paint(PlanReport.PALE,1,false));
                summary.drawText(metrics[i][0],x+11,y+17,PlanReport.small);
                summary.drawText(clip(PlanReport.heading,metrics[i][1],235),x+11,y+39,PlanReport.heading);
            }
            if(!net.continuous.isEmpty()){
                String[] headers={"Ping de session","Moyenne (ms)","P95 (ms)","Pertes (%)","Reçus / émis"};
                int[] columns={45,240,330,401,475};
                summary.drawRect(36,478,559,502,paint(INK,1,false));
                for(int i=0;i<headers.length;i++)summary.drawText(headers[i],columns[i],494,paint(PAPER,10,true));
                int y=520;
                for(BenchLog.Echo echo:net.continuous.values()){
                    summary.drawText(clip(PlanReport.normal,echo.target,185),columns[0],y,PlanReport.normal);
                    summary.drawText(BenchLog.num(echo.mean()),columns[1],y,PlanReport.normal);
                    summary.drawText(BenchLog.num(echo.p95()),columns[2],y,PlanReport.normal);
                    summary.drawText(BenchLog.num(echo.loss()),columns[3],y,PlanReport.normal);
                    summary.drawText(echo.good.size()+" / "+echo.sent,columns[4],y,PlanReport.normal);
                    y+=20;
                }
                summary.drawText("Le ping de session inclut les phases de débit.",36,584,PlanReport.small);
            }
            boolean peak=neighborPeak.gap>0;
            if(peak)PlanReport.peak(summary,this,net.continuous.isEmpty()?478:595);
            boolean compact=peak&&!net.continuous.isEmpty();
            summary.drawText("Interprétation",36,compact?656:615,paint(INK,16,true));
            String[] notes={"Le MOS ALE est une estimation réseau cumulée par appel. ViSQOL est calculé séparément.",
                "Le signal est compté une fois par horodatage radio, avec une ancienneté maximale de 5 s.",
                "Un changement de cellule doit être confirmé dans les traces réseau pour établir un handover.",
                "Les maxima par intervalle utilisent les écarts entre compteurs WebRTC successifs.",
                "Un tiret indique une valeur indisponible. Le CSV fournit les horodatages UTC et le détail.",
                "Une position GPS peut être ancienne. Consulter son âge et sa précision dans le CSV."};
            for(int n=0;n<notes.length;n++)summary.drawText(notes[n],36,compact?675+n*16:644+n*19,PlanReport.small);
            if(walk.enabled){
                String mobility="Marche    ·    "+walk.changes.size()+" transitions    ·    "+walk.activeChanges+
                    " en appel    ·    "+walk.returns+" retours rapides    ·    "+walk.breaks+" ruptures de suivi";
                summary.drawText(clip(PlanReport.tag,mobility,522),36,770,PlanReport.tag);
            }
            doc.finishPage();

            report.write(doc,tables);
            WalkReport.render(doc,this);
            for(int start=0;start<events.size();start+=27){
                Canvas c=doc.page();
                PlanReport.frame(c,this,"Journal des événements");
                Paint text=paint(INK,11,false);
                for(int n=start;n<Math.min(start+27,events.size());n++)
                    c.drawText(clip(text,events.get(n),519),36,133+(n-start)*23,text);
                if(events.size()==2000)c.drawText("Limité à 2 000 événements. Voir le CSV pour la suite.",36,765,PlanReport.small);
                doc.finishPage();
            }
        }
    }
}
