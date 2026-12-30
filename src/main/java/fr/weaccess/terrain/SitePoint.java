package fr.weaccess.terrain;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import static fr.weaccess.terrain.Survey.*;

/** A numbered plan position, its unique call reference and its own LTE observations. */
final class SitePoint {
    static final class Reading {
        final String pci,freq,eci,plmn,tac,band,p,q,s;
        final long time;
        Reading(String pci,String freq,String eci,String plmn,String tac,String band,String p,String q,String s,long time){
            this.pci=pci;this.freq=freq;this.eci=eci;this.plmn=plmn;this.tac=tac;this.band=band;
            this.p=p;this.q=q;this.s=s;this.time=time;
        }
        String id(){return plmn+"/"+eci+"/"+freq+"/"+pci;}
        boolean valid(long now){return time>0&&time<=now&&now-time<=5000&&(!pci.isEmpty()||!eci.isEmpty());}
        String label(){return "PCI "+val(pci,"")+" / "+val(freq,"");}
    }
    static final class Cell {
        final Reading first;
        final List<Double> power=new ArrayList<>(),quality=new ArrayList<>(),snr=new ArrayList<>();
        long last=-1;int count;
        Cell(Reading x){first=x;}
        boolean add(Reading x){
            if(x.time<=last)return false;
            last=x.time;count++;
            collect(power,x.p);collect(quality,x.q);collect(snr,x.s);
            return true;
        }
        static void collect(List<Double> values,String v){if(!v.isEmpty())values.add(Double.parseDouble(v));}
        double best(){return power.isEmpty()?-999:Collections.max(power);}
        String min(){return power.isEmpty()?"":Voice.num(Collections.min(power),0);}
        String med(List<Double> values){return values.isEmpty()?"":Voice.num(LocalScore.median(values),1);}
        String p(){return med(power);}
        String q(){return med(quality);}
        String s(){return med(snr);}
        String levels(){return "RSRP "+val(p()," dBm")+"   ·   RSRQ "+val(q()," dB")+"   ·   RSSNR "+val(s()," dB");}
        String csv(){return String.join(";",first.plmn,first.tac,first.eci,first.pci,first.freq,first.band,p(),min(),q(),s(),""+count);}
    }
    final LinkedHashMap<String,Cell> serving=new LinkedHashMap<>(),nearby=new LinkedHashMap<>();
    final LinkedHashSet<String> routes=new LinkedHashSet<>();
    final ArrayList<String> transitions=new ArrayList<>();
    final ArrayList<Reading> timeline=new ArrayList<>();
    final int number;
    static final int PIN_RSRQ=7,PIN_RSSNR=8;
    final float[] pin;
    final String key,when;
    final long start;
    final double[] down={Double.NaN,Double.NaN,Double.NaN},up=down.clone();
    final EchoMetrics metrics=new EchoMetrics();
    String source="";
    String last="",state="Appel en cours",ale="";
    boolean manual,finished,scored,connected,interrupted;
    long talkMs,closed,activeAt;
    Reading spot;
    SitePoint(int no,float x,float y,String id,String stamp,long started){
        number=no;pin=new float[]{x,y,0,Float.NaN,Float.NaN,Float.NaN,Float.NaN,Float.NaN,Float.NaN};key=id;when=stamp;start=started;
    }
    void setSpot(Reading reading){
        spot=reading;
        pin[2]=reading.p.isEmpty()?0:Float.parseFloat(reading.p);
        pin[PIN_RSRQ]=reading.q.isEmpty()?Float.NaN:Float.parseFloat(reading.q);
        pin[PIN_RSSNR]=reading.s.isEmpty()?Float.NaN:Float.parseFloat(reading.s);
    }
    static String fmt(double v){return Double.isFinite(v)?Voice.num(v,2):"";}
    static String median(double[] a){
        List<Double> v=new ArrayList<>();for(double n:a)if(Double.isFinite(n))v.add(n);
        return fmt(LocalScore.median(v));
    }
    static int count(double[] a){int n=0;for(double d:a)if(Double.isFinite(d))n++;return n;}
    String desc(){return median(down);}
    String mont(){return median(up);}
    String minimum(){
        if(desc().isEmpty()||mont().isEmpty())return "";
        return fmt(Math.min(Double.parseDouble(desc()),Double.parseDouble(mont())));
    }
    void updatePin(){
        pin[5]=ale.isEmpty()?Float.NaN:Float.parseFloat(ale);
        pin[6]=metrics.round.isEmpty()?Float.NaN:Float.parseFloat(metrics.round);
        String d=desc(),u=mont();
        pin[3]=d.isEmpty()?Float.NaN:Float.parseFloat(d);
        pin[4]=u.isEmpty()?Float.NaN:Float.parseFloat(u);
    }
    boolean apply(double[] data,String origin){
        if(metrics.echo)return false;
        if(count(up)>0&&count(data)<=count(up))return false;
        if(origin.equals(source)&&Arrays.equals(data,up))return false;
        System.arraycopy(data,0,up,0,3);source=origin;updatePin();return true;
    }
    void observe(Reading r,List<Reading> neighbors,long now,String route){
        if(!route.isEmpty())routes.add(route);
        if(r.valid(now)&&r.time>=start){
            Cell c=serving.computeIfAbsent(r.id(),k->new Cell(r));
            if(c.add(r)){timeline.add(r);if(!last.equals(r.id())){transitions.add(val(r.pci,""));last=r.id();}}
        }
        for(Reading x:neighbors)if(x.valid(now)&&x.time>=start&&!x.id().equals(r.id())){
            String key=x.freq+"/"+x.pci;
            nearby.computeIfAbsent(key,k->new Cell(x)).add(x);
        }
    }
    void sample(Radio radio,Voice v,long now){
        if(finished)return;
        if(!v.trial.engaged||!key.equals(v.trial.key))return;
        metrics.sample(v);
        if(v.active){
            connected=true;activeAt=v.activeAt;
            if(!v.mos.isEmpty())ale=v.mos;
        }
        observe(radio.reading(),radio.cells,now,radio.route);
    }
    Cell main(){
        Cell best=null;
        for(Cell c:serving.values())if(best==null||c.count>best.count)best=c;
        if(best==null&&spot!=null){best=new Cell(spot);best.add(spot);}
        return best;
    }
    List<Cell> neighbors(){
        List<Cell> sorted=new ArrayList<>(nearby.values());
        sorted.sort(Comparator.comparingDouble(Cell::best).reversed());return sorted;
    }
    void end(long now,boolean cancelled){
        if(finished)return;
        closed=now;finished=true;
        talkMs=activeAt>0?Math.max(0,now-activeAt):0;
        state=(cancelled||interrupted)?"Interrompu":connected?"Sans note":"Non établi";
        Cell c=main();
        if(c!=null){
            if(!c.power.isEmpty())pin[2]=(float)LocalScore.median(c.power);
            pin[PIN_RSRQ]=c.quality.isEmpty()?Float.NaN:Float.parseFloat(c.q());
            pin[PIN_RSSNR]=c.snr.isEmpty()?Float.NaN:Float.parseFloat(c.s());
        }
    }
    void finishScore(File dir){
        if(metrics.echo){
            metrics.read(dir,key);scored=true;updatePin();
            if(!state.equals("Interrompu")&&connected)state=!metrics.round.isEmpty()?"Écho mesuré":!ale.isEmpty()?"ALE seul":"Sans note";
            return;
        }
        File f=new File(dir,key+"_desc.scores");
        if(f.isFile())try(BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
            String line;while((line=br.readLine())!=null)parse(line,key,"desc",down);
        }catch(IOException e){state="Lecture impossible";}
        scored=true;updatePin();
        if(count(down)>0){
            pin[3]=(float)Double.parseDouble(desc());
            if(!state.equals("Interrompu"))state=count(down)==3?"Mesuré":"Partiel";
        }
    }
    static boolean parse(String line,String key,String dir,double[] target){
        String[] x=line.split(";",-1);
        if(x.length!=6||!x[0].equals(key)||!x[1].equals(dir)||!x[2].matches("[123]"))return false;
        try{
            double value=Double.parseDouble(x[4]);
            if(!(value>=1&&value<=5))return false;
            target[Integer.parseInt(x[2])-1]=value;return true;
        }catch(NumberFormatException e){return false;}
    }
    static Map<String,double[]> station(InputStream stream,Set<String> ids)throws IOException{
        Map<String,double[]> map=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(stream))){
            long total=0;byte[] b=new byte[8192];ZipEntry e;int entries=0;
            while((e=zip.getNextEntry())!=null){
                if(++entries>300)throw new IOException();
                boolean scores=e.getName().equals("visqol.csv");
                ByteArrayOutputStream data=new ByteArrayOutputStream();int n;
                while((n=zip.read(b))!=-1){
                    total+=n;if(total>100_000_000L)throw new IOException();
                    if(scores){if(data.size()+n>1000000)throw new IOException();data.write(b,0,n);}
                }
                if(scores){
                    for(String line:new String(data.toByteArray(),StandardCharsets.UTF_8).split("\\r?\\n")){
                        int cut=line.indexOf(';');if(cut!=12)continue;
                        String id=line.substring(0,cut);if(!ids.contains(id))continue;
                        double[] a=map.get(id);
                        if(a==null)a=new double[]{Double.NaN,Double.NaN,Double.NaN};
                        if(parse(line,id,"mont",a))map.put(id,a);
                    }
                    break;
                }
            }
        }
        return map;
    }
    String route(){return String.join(" / ",routes);}
    String summary(){
        Cell c=main();
        String score="MOS ↓ "+val(desc(),"")+"   ↑ "+val(mont(),"")+"   Min "+val(minimum(),"");
        if(metrics.echo)score=metrics.notes()+"\n"+metrics.network();
        else if(desc().isEmpty())score+="\n"+state;
        return "P"+number+"   ·   "+score+"\n"+(c==null?"Cellule indisponible":c.first.label()+"   ·   "+val(c.p()," dBm"))+
            "   ·   "+nearby.size()+" voisines";
    }
    String chain(){return String.join(" → ",transitions);}
    String xy(){return Voice.num(pin[0]*100,3)+";"+Voice.num(pin[1]*100,3);}
    static String clips(double[] a){return String.join(";",fmt(a[0]),fmt(a[1]),fmt(a[2]));}
    static void export(File dir,List<SitePoint> points)throws IOException{
        if(points.isEmpty())return;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("dossier");
        String cols="plmn;tac;eci;pci;earfcn;bande;rsrp_med_dbm;rsrp_min_dbm;rsrq_med_db;rssnr_med_db;releves";
        try(Writer p=out(dir,"points.csv");Writer c=out(dir,"cellules.csv")){
            p.write("\ufeffpoint;essai;temps_session;X_pct;Y_pct;etat;conversation_ms;route;mos_desc;phrases_desc;mos_mont;phrases_mont;desc_1;desc_2;desc_3;mont_1;mont_2;mont_3;mos_ale;source_radio;"+cols+";succession_pci;nb_voisines;mos_min;source_mont;"+EchoMetrics.HEADER+"\n");
            c.write("\ufeffpoint;essai;role;"+cols+";rsrp_max_dbm\n");
            for(SitePoint a:points){
                Cell best=a.main();
                String key=a.number+";"+a.key+";";
                String src=best==null?"absent":a.serving.isEmpty()?"au toucher":"pendant appel";
                p.write(key+String.join(";",a.when,a.xy(),a.state,a.manual?"":""+a.talkMs,a.route(),a.desc(),a.manual?"":""+count(a.down),a.mont(),a.manual?"":""+count(a.up),
                    clips(a.down),clips(a.up),a.ale,src,best==null?";;;;;;;;;;":best.csv(),a.chain(),""+a.nearby.size(),a.minimum(),a.source,a.manual?";;;;;;;":a.metrics.csv())+"\n");
                if(a.serving.isEmpty()&&best!=null)writeCell(c,key,"au toucher",best);
                for(Cell x:a.serving.values())writeCell(c,key,x==best?"principale":"servante",x);
                for(Cell x:a.neighbors())writeCell(c,key,"voisine",x);
            }
        }
    }
    static Writer out(File dir,String name)throws IOException{return new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File(dir,name)),StandardCharsets.UTF_8));}
    static void writeCell(Writer w,String key,String role,Cell x)throws IOException{
        w.write(key+role+";"+x.csv()+";"+(x.power.isEmpty()?"":Voice.num(x.best(),0))+"\n");
    }
}
