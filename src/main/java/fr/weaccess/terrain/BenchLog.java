package fr.weaccess.terrain;
import android.graphics.*;
import java.util.*;
import java.io.*;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import static fr.weaccess.terrain.Survey.*;
import static fr.weaccess.terrain.PlanReport.*;

final class BenchLog {
    static final String[] TESTS={"TCP ↓","TCP ↑","UDP ↓","UDP ↑"};
    static String f(double n){return Voice.num(n,2);}
    static String num(double n){return val(f(n),"");}
    static final class Config {
        final String host; final String[] pings;
        final boolean tcp,udp,auto;
        final int port,seconds,rate;
        Config(String h,int p,int t,int r,boolean tcp,boolean udp,boolean auto,String targets){
            host=h.trim();port=p;seconds=t;rate=r;this.tcp=tcp;this.udp=udp;this.auto=auto;
            if((tcp||udp)&&!valid(host))throw new IllegalArgumentException("Indiquer le nom ou l’adresse IPv4 du serveur iPerf3");
            if(p<1||p>65535||t<2||t>15||r<64||r>20000)throw new IllegalArgumentException("Port 1 à 65535, durée 2 à 15 s, UDP 64 à 20 000 kbit/s");
            Set<String> names=new LinkedHashSet<>();
            for(String target:targets.trim().split("[,;\\s]+"))if(!target.isEmpty()){
                if(!valid(target))throw new IllegalArgumentException("Vérifier la cible ping · nom DNS ou IPv4");
                names.add(target);
            }
            if(names.size()>3)throw new IllegalArgumentException("Trois cibles ping maximum");
            pings=names.toArray(new String[0]);
            if(!tcp&&!udp&&pings.length==0)throw new IllegalArgumentException("Activer au moins un test");
        }
        static boolean valid(String host){
            if(host.length()>253||host.isEmpty())return false;
            String[] parts=host.split("\\.",-1);
            for(String p:parts)if(!p.matches("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?"))return false;
            if(host.matches("[0-9.]+")){
                if(parts.length!=4)return false;
                for(String p:parts)if(p.length()>3||Integer.parseInt(p)>255||(p.length()>1&&p.startsWith("0")))return false;
                if(Integer.parseInt(parts[0])>=224||parts[0].equals("0")||parts[3].equals("255"))return false;
            }
            return true;
        }
        boolean enabled(int i){return i<2?tcp:udp;}
        String label(){return (tcp||udp?host+"  ·  "+port+"   /   "+(tcp?"TCP ":"")+(udp?"UDP ":"")+seconds+" s par sens":"Ping seul")+
            (pings.length==0?"":"\nPing   "+String.join("   ·   ",pings))+(auto?"\nTest automatique sur le plan":"");}
    }
    static final class Echo {
        final String target;
        int sent,failed;
        double sum,max;
        final ArrayList<Double> good=new ArrayList<>();
        Echo(String target){this.target=target;}
        void add(double ms){
            if(Double.isNaN(ms)){failed++;return;}
            sent++;if(ms<0)return;
            good.add(ms);sum+=ms;max=Math.max(max,ms);
        }
        double mean(){return good.isEmpty()?Double.NaN:sum/good.size();}
        double p95(){
            if(good.isEmpty())return Double.NaN;
            List<Double> values=new ArrayList<>(good);Collections.sort(values);
            return values.get((int)Math.ceil(values.size()*.95)-1);
        }
        double loss(){return sent==0?Double.NaN:100d*(sent-good.size())/sent;}
        String summary(){return target+"   ·   "+(sent==0?(failed>0?"Indisponible":"En attente"):num(mean())+" ms   ·   "+num(loss())+" % perdus   ·   "+good.size()+"/"+sent);}
    }
    static final class Run {
        final int point;final String id,when,xy,utc,route,cell;
        final Config config;
        final Echo[] echoes;
        final PerfClient.Result[] results=new PerfClient.Result[4];
        final String[] failures={"","","",""};
        String state="En cours",endCell="";
        String[] times={"","","",""},radio={"","","",""};
        Run(Config c,int point,String id,String time,float[] pin,Radio r){
            this.point=point;this.id=id;config=c;when=time;utc=Instant.now().toString();
            xy=pin==null?";":Voice.num(pin[0]*100,3)+";"+Voice.num(pin[1]*100,3);
            route=r.route;cell=snapshot(r);
            echoes=new Echo[c.pings.length];for(int i=0;i<echoes.length;i++)echoes[i]=new Echo(c.pings[i]);
        }
        static String snapshot(Radio r){return r.age()>=0&&r.age()<=5000?String.join(";",r.pci,r.freq,r.rsrp,r.rsrq,r.snr):";;;;";}
        String name(){return point>0?"P"+point:"Libre";}
        String mb(int i){return results[i]==null?"—":num(results[i].mbps);}
        String j(int i){return results[i]==null?"—":num(results[i].jitterMs);}
        String loss(int i){return results[i]==null?"—":num(results[i].loss);}
        String errors(){
            StringJoiner v=new StringJoiner("   ·   ");
            for(int i=0;i<4;i++)if(!failures[i].isEmpty())v.add(TESTS[i]+" "+failures[i]);
            return v.toString();
        }
        String summary(){
            StringBuilder t=new StringBuilder(name()+"  ·  "+when+"  ·  "+state);
            if(config.tcp)t.append("\nTCP ↓ "+mb(0)+"    ↑ "+mb(1)+" Mbit/s");
            if(config.udp)t.append("\nUDP ↓ "+mb(2)+"    ↑ "+mb(3)+" Mbit/s\nGigue ↓ "+j(2)+"    ↑ "+j(3)+" ms\nPertes ↓ "+loss(2)+"    ↑ "+loss(3)+" %");
            for(Echo e:echoes)t.append("\n").append(e.summary());
            if(!errors().isEmpty())t.append("\n").append(errors());
            return t.toString();
        }
    }
    final ArrayList<Run> runs=new ArrayList<>();
    final LinkedHashMap<String,Echo> continuous=new LinkedHashMap<>();
    final ArrayList<String> samples=new ArrayList<>();
    void echo(String host,double ms,Run run,String ts,String time,String phase,String route,String cell){
        continuous.computeIfAbsent(host,Echo::new).add(ms);
        if(run!=null)for(Echo e:run.echoes)if(host.equals(e.target))e.add(ms);
        samples.add(String.join(";",ts,time,run==null?"":run.name(),run==null?"":run.id,host,phase,route,cell,
            Double.isNaN(ms)?"indisponible":ms<0?"sans_reponse":"ok",ms>=0?f(ms):""));
    }
    void export(File dir)throws IOException{
        if(runs.isEmpty()&&samples.isEmpty())return;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        if(!samples.isEmpty())try(Writer w=SitePoint.out(dir,"ping.csv")){
            w.write("\ufeffutc;temps_session;point;essai;cible;phase;acces;pci;earfcn;rsrp_dbm;rsrq_db;rssnr_db;etat;rtt_ms\n");
            for(String line:samples)w.write(line+"\n");
        }
        if(!runs.isEmpty())try(Writer w=SitePoint.out(dir,"reseau.csv")){
            w.write("\ufeffutc;temps_session;point;essai;x_pct;y_pct;acces;pci;earfcn;rsrp_dbm;rsrq_db;rssnr_db;test;cible;port;duree_cible_s;charge_udp_kbit_s;debit_recu_mbit_s;gigue_ms;pertes_pct;rtt_moy_ms;rtt_p95_ms;ping_envoyes;ping_recus;etat\n");
            for(Run a:runs){
                Config c=a.config;
                String prefix=String.join(";",a.when,a.name(),a.id,a.xy,a.route);
                for(int i=0;i<4;i++)if(c.enabled(i)){
                    PerfClient.Result v=a.results[i];
                    String status=v!=null?"OK":a.failures[i].isEmpty()?a.state:a.failures[i];
                    w.write(String.join(";",a.times[i].isEmpty()?a.utc:a.times[i],prefix,a.radio[i].isEmpty()?a.cell:a.radio[i],TESTS[i],c.host,""+c.port,""+c.seconds,i>=2?""+c.rate:"",
                        v==null?"":f(v.mbps),v==null?"":f(v.jitterMs),v==null?"":f(v.loss),"","","","",safe(status))+"\n");
                }
                for(Echo e:a.echoes)w.write(String.join(";",a.utc,prefix,a.cell,"ICMP",e.target,"","","","","",f(e.loss()),f(e.mean()),f(e.p95()),""+e.sent,""+e.good.size(),e.sent>0?"OK":"indisponible")+"\n");
            }
        }
    }
    int pages(){return runs.isEmpty()&&continuous.isEmpty()?0:Math.max(1,(runs.size()+3)/4);}
    void report(RasterPdf doc,Survey survey,int start,int total)throws IOException{
        for(int p=0;p<pages();p++){
            Canvas c=doc.page();frame(c,survey,"Performances réseau",start+p,total);
            c.drawText("PING ICMP    /    SESSION",36,120,tag);
            c.drawText("Moyenne       P95       Pertes       Reçus / émis",308,120,small);
            int y=140;
            for(Echo e:continuous.values()){
                c.drawText(clip(normal,e.target,260),36,y,normal);
                c.drawText(num(e.mean())+" ms",308,y,normal);c.drawText(num(e.p95()),380,y,normal);
                c.drawText(num(e.loss())+" %",433,y,normal);c.drawText(e.good.size()+" / "+e.sent,504,y,normal);
                y+=17;
            }
            if(continuous.isEmpty())c.drawText("Aucune mesure de ping disponible",36,y,small);
            for(int j=0;j<4&&p*4+j<runs.size();j++){
                Run a=runs.get(p*4+j);y=193+j*129;
                c.drawRoundRect(new RectF(36,y,559,y+121),7,7,paint(PALE,1,false));
                c.drawText(a.name()+"    "+a.when+"    "+a.state,47,y+17,dark);
                c.drawText(clip(small,a.route+"   ·   "+(a.config.tcp||a.config.udp?a.config.host+" / "+a.config.port:"Ping seul"),226),320,y+17,small);
                c.drawText("Débit reçu (Mbit/s)",47,y+36,small);c.drawText("TCP",180,y+36,small);c.drawText("UDP",257,y+36,small);
                c.drawText("Gigue UDP (ms)",331,y+36,small);c.drawText("Perte UDP (%)",447,y+36,small);
                for(int k=0;k<2;k++){
                    int yy=y+54+k*16;
                    c.drawText(k==0?"↓   Descendant":"↑   Montant",47,yy,tag);
                    c.drawText(a.mb(k),180,yy,dark);c.drawText(a.mb(k+2),257,yy,dark);
                    c.drawText(a.j(k+2),331,yy,normal);c.drawText(a.loss(k+2),447,yy,normal);
                }
                c.drawText(clip(small,"PCI au départ   "+val(a.cell.split(";",-1)[0],"")+"    ·    "+(a.config.udp?"Cible UDP "+a.config.rate+" kbit/s    ·    ":"")+"Essai "+a.id,495),47,y+90,small);
                c.drawText(clip(normal,!a.errors().isEmpty()?a.errors():a.echoes.length>0?a.echoes[0].summary():"Détail dans reseau.csv",495),47,y+108,normal);
            }
            c.drawText("Le ping de session inclut les phases de débit. Les temps sont exprimés en millisecondes.",36,729,small);
            c.drawText("Un tiret indique une valeur indisponible. Le ZIP distingue les cibles et les phases de test.",36,749,small);
            doc.finishPage();
        }
    }
}
