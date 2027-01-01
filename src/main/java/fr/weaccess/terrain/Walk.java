package fr.weaccess.terrain;
import java.io.*;
import java.util.*;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import static fr.weaccess.terrain.SitePoint.Reading;
import static fr.weaccess.terrain.Survey.val;

/** All times on the Android elapsedRealtime clock, including modem timestamps. */
final class Walk {
    static final long FRESH=5000,RETURN=10000,WINDOW=2000,INTERPOLATE=60000;
    static final int ADVANTAGE=6;
    static final long HOLD=5000;
    boolean enabled;
    long start,epoch,cutoff;
    int returns,breaks,activeChanges,fresh,interruptions;
    long duration;
    int durationSamples;
    Reading last;
    String lastCall="",lastRoute="";
    int sim;
    String candidate="";
    long since,lastNeighbor;
    boolean alerted;
    int streak;
    Change previous;
    final ArrayList<Mark> marks=new ArrayList<>();
    final ArrayList<Change> changes=new ArrayList<>();
    final ArrayList<Alert> alerts=new ArrayList<>();
    final ArrayList<Sound> sounds=new ArrayList<>();
    final LinkedHashMap<String,Leg> calls=new LinkedHashMap<>();
    final LinkedHashMap<String,Pair> matrix=new LinkedHashMap<>();
    final TreeMap<Long,List<Sound>> recent=new TreeMap<>();
    Leg live;
    String note="En attente d’un relevé LTE";
    static String show(String s){return val(s,"");}
    static String label(Reading r){return show(r.pci)+" / "+show(r.freq);}
    static String power(Reading r){return val(r.p," dBm");}
    static String cell(Reading r){return String.join(";",r.plmn,r.eci,r.pci,r.freq,r.p,r.q,r.s);}
    static String xy(float[] pin){return pin==null?";":Voice.num(pin[0]*100,3)+";"+Voice.num(pin[1]*100,3);}
    static String ms(long t){return Survey.fmt(Math.max(0,t))+String.format(Locale.US,".%03d",Math.max(0,t)%1000);}
    static String kind(Reading a,Reading b){
        return a.freq.isEmpty()||b.freq.isEmpty()?"Fréquence inconnue":a.freq.equals(b.freq)?"Intra-fréquence":"Inter-fréquence";
    }
    void enable(long began,long now){
        enabled=true;start=began;epoch=System.currentTimeMillis()-(Voice.now()-began);cutoff=now;
        note="Marche · en attente du LTE";
    }
    String utc(long t){return Instant.ofEpochMilli(epoch+t-start).toString();}
    static boolean same(Reading a,Reading b){
        if(!a.eci.isEmpty()&&!b.eci.isEmpty())return a.eci.equals(b.eci);
        return a.freq.equals(b.freq)&&a.pci.equals(b.pci)&&!a.freq.isEmpty()&&!a.pci.isEmpty();
    }
    static boolean identifiable(Reading a){return !a.eci.isEmpty()||(!a.freq.isEmpty()&&!a.pci.isEmpty());}
    static final class Mark {
        final long time;final float[] pin;final String call;final Reading cell;
        final SitePoint point;
        Mark(long t,float[] p,String id,Reading r,SitePoint point){
            time=t;pin=p;call=id;cell=r;this.point=point;
        }
    }
    static final class Pair {
        final Reading from,to;int count,active,returns,audio;
        Pair(Reading a,Reading b){from=a;to=b;}
    }
    static final class Sound {
        final long time;final String call;final long count,ms;final String loss,jitter,mask;
        Sound(long t,String call,long n,long d,String l,String j,String m){time=t;this.call=call;count=n;ms=d;loss=l;jitter=j;mask=m;}
        boolean gap(){return count>0||ms>0;}
    }
    static final class Change {
        final Reading from,to;final long time;final int no;
        final boolean back;final String call,route;final Pair pair;
        String loss="",jitter="",mask="";
        int cuts,knownCount,knownDuration;
        long duration;
        boolean audio;
        int left,right;
        float[] position;
        Change(Reading a,Reading b,int no,boolean back,String call,String route,Pair pair){
            from=a;to=b;time=b.time;this.no=no;this.back=back;this.call=call;this.route=route;this.pair=pair;
        }
        static String max(String old,String v){return v.isEmpty()||!old.isEmpty()&&Double.parseDouble(v)<=Double.parseDouble(old)?old:v;}
        void match(Sound s){
            if(call.isEmpty()||!call.equals(s.call)||Math.abs(time-s.time)>WINDOW)return;
            if(s.count>=0){knownCount++;cuts+=s.count;}
            if(s.ms>=0){knownDuration++;duration+=s.ms;}
            if(s.gap()&&!audio){audio=true;pair.audio++;}
            loss=max(loss,s.loss);jitter=max(jitter,s.jitter);mask=max(mask,s.mask);
        }
        String count(){return knownCount==0?"":""+cuts;}
        String duration(){return knownDuration==0?"":""+duration;}
        String location(){return position==null?"Non situé":left==right?"P"+left:"P"+left+" → P"+right;}
        String title(){return "T"+no+"   "+show(from.pci)+" → "+show(to.pci)+(back?"   ·   Retour rapide":"");}
        String summary(long start){return title()+"\n"+ms(time-start)+"   ·   "+location()+"\n"+label(from)+"   "+power(from)+"  →  "+label(to)+"   "+power(to)+
            "\n"+(call.isEmpty()?"Hors appel actif":"Appel "+call+" · "+route+"\nCoupures "+show(count())+" · Durée "+val(duration()," ms")+" · Perte max "+val(loss," %"));}
    }
    static final class Alert {
        final Reading source,neighbor;final long since;final int delta;
        Alert(Reading a,Reading b,long first,int diff){source=a;neighbor=b;since=first;delta=diff;}
        String title(){return label(source)+"   ·   voisine "+label(neighbor)+"   +"+delta+" dB";}
    }
    static final class Leg {
        final EchoMetrics metrics=new EchoMetrics();
        final String key;final long start;
        long active,end;
        int transitions;
        double[] down={Double.NaN,Double.NaN,Double.NaN},up=down.clone();
        String source="";
        boolean loaded;
        Leg(String id,long t){key=id;start=t;}
        String desc(){return SitePoint.median(down);}
        String mont(){return SitePoint.median(up);}
        String state(){return end==0?"En cours":active==0?"Non établi":"Établi";}
        void read(File dir){
            if(metrics.echo){metrics.read(dir,key);loaded=true;return;}
            for(String side:new String[]{"desc","mont"}){
                File f=new File(dir,key+"_"+side+".scores");
                if(!f.isFile())continue;
                double[] vals={Double.NaN,Double.NaN,Double.NaN};
                try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
                    String line;while((line=r.readLine())!=null)SitePoint.parse(line,key,side,vals);
                    if(side.equals("desc"))down=vals;else if(SitePoint.count(vals)>SitePoint.count(up))up=vals;
                }catch(IOException ignored){}
            }
            loaded=true;
        }
    }
    boolean apply(String key,double[] data){
        return apply(key,data,"Rainbow");
    }
    boolean apply(String key,double[] data,String source){
        Leg l=calls.get(key);if(l==null||l.metrics.echo||SitePoint.count(l.up)>=SitePoint.count(data))return false;
        l.up=data.clone();l.source=source;return true;
    }
    void mark(long now,float[] pin,Reading r,String call){
        mark(new Mark(now,pin,call,r.valid(now)?r:null,null));
    }
    void mark(SitePoint point,String call){
        mark(new Mark(point.start,point.pin,call,point.spot,point));
    }
    private void mark(Mark mark){
        marks.add(mark);
        for(Change c:changes)if(c.position==null)locate(c);
    }
    void locate(Change c){
        for(int i=marks.size()-1;i>=0;i--){
            Mark l=marks.get(i);
            if(l.time>c.time)continue;
            if(l.time==c.time){c.left=c.right=i+1;c.position=l.pin;return;}
            if(i+1==marks.size())return;
            Mark r=marks.get(i+1);
            if(r.time-l.time>INTERPOLATE||r.time<=l.time)return;
            c.left=i+1;c.right=i+2;
            float k=(float)(c.time-l.time)/(r.time-l.time);
            c.position=new float[]{l.pin[0]+k*(r.pin[0]-l.pin[0]),l.pin[1]+k*(r.pin[1]-l.pin[1])};return;
        }
    }
    void sound(Sound s){
        if(!enabled||s.time<cutoff||s.call.isEmpty())return;
        if(s.gap()){sounds.add(s);interruptions+=s.count>0?s.count:1;}
        if(s.ms>=0){duration+=s.ms;durationSamples++;}
        recent.computeIfAbsent(s.time,k->new ArrayList<>()).add(s);
        recent.headMap(s.time-FRESH-WINDOW,false).clear();
        for(int i=changes.size()-1;i>=0;i--){
            Change c=changes.get(i);if(c.time<s.time-WINDOW)break;c.match(s);
        }
    }
    void clearCandidate(){candidate="";since=lastNeighbor=0;alerted=false;streak=0;}
    void gap(){
        if(last!=null)breaks++;
        last=null;lastCall="";previous=null;clearCandidate();
    }
    void compare(Reading a,List<Reading> near,long now){
        Reading best=null;
        if(!a.p.isEmpty())for(Reading n:near){
            if(!n.valid(now)||n.time<cutoff||n.p.isEmpty()||n.freq.isEmpty()||n.pci.isEmpty()||
              Math.abs(n.time-a.time)>2000||same(a,n)||n.freq.equals(a.freq)&&n.pci.equals(a.pci))continue;
            if(!n.plmn.isEmpty()&&!a.plmn.isEmpty()&&!a.plmn.equals(n.plmn))continue;
            if(best==null||Integer.parseInt(n.p)>Integer.parseInt(best.p))best=n;
        }
        if(best==null){clearCandidate();return;}
        int delta=Integer.parseInt(best.p)-Integer.parseInt(a.p);
        if(delta<ADVANTAGE){clearCandidate();return;}
        String k=best.freq+"/"+best.pci;
        if(!k.equals(candidate)||best.time-lastNeighbor>FRESH){
            clearCandidate();candidate=k;since=best.time;
        }
        if(best.time<=lastNeighbor)return;
        lastNeighbor=best.time;streak++;
        if(!alerted&&streak>=3&&lastNeighbor-since>=HOLD){
            Alert item=new Alert(a,best,since,delta);
            alerts.add(item);alerted=true;note="Servante à vérifier · "+item.title();
        }
    }
    void observe(Reading r,List<Reading> neighbors,long now,int simId,String call,String route){
        if(!enabled)return;
        if(!r.valid(now)||!identifiable(r)||r.time<cutoff){gap();return;}
        if(last!=null&&(simId!=sim||!last.plmn.equals(r.plmn)||r.time-last.time>FRESH))gap();
        if(last!=null&&r.time<=last.time)return;
        fresh++;
        if(last!=null&&!same(last,r)){
            boolean comparable=(!r.eci.isEmpty()&&!last.eci.isEmpty())||(!r.pci.isEmpty()&&!last.pci.isEmpty()&&!r.freq.isEmpty()&&!last.freq.isEmpty());
            if(!comparable)gap();
        }
        if(last!=null&&!same(last,r)){
            String active=lastCall.equals(call)?call:"";
            boolean back=previous!=null&&r.time-previous.time<=RETURN&&same(previous.from,r)&&same(previous.to,last);
            String key=simId+"|"+last.id()+">"+r.id();
            Pair p=matrix.get(key);if(p==null){p=new Pair(last,r);matrix.put(key,p);}
            p.count++;
            Change c=new Change(last,r,changes.size()+1,back,active,route,p);
            if(back){p.returns++;returns++;}
            if(!active.isEmpty()){
                p.active++;activeChanges++;
                Leg leg=calls.get(active);if(leg!=null)leg.transitions++;
                for(List<Sound> list:recent.subMap(c.time-WINDOW,true,c.time+WINDOW,true).values())for(Sound s:list)c.match(s);
            }
            changes.add(c);previous=c;locate(c);clearCandidate();note=c.title();
        }
        last=r;lastCall=call;sim=simId;lastRoute=route;
        compare(r,neighbors,now);
    }
    String media(Voice v){return !v.active?"":v.trial.engaged?v.trial.key:"appel-"+v.serial;}
    void tick(Survey s,Radio r,Voice v,long now){
        if(!enabled)return;
        String key=v.trial.engaged?v.trial.key:"";
        if(live!=null&&!live.key.equals(key)){live.end=now;live=null;}
        if(!key.isEmpty()){
            live=calls.computeIfAbsent(key,k->new Leg(k,now));
            live.metrics.sample(v);
            if(v.active&&live.active==0)live.active=v.activeAt>0?v.activeAt:now;
        }
        if(LocalScore.jobs.get()==0)for(Leg l:calls.values())if(l.end>0&&!l.loaded)l.read(s.directory());
        int n=changes.size(),m=alerts.size();
        observe(r.reading(),r.cells,now,r.dataId,r.measured>=v.activeAt?media(v):"",r.route);
        if(changes.size()>n)s.event(previous.title()+" · "+kind(previous.from,previous.to));
        if(alerts.size()>m)s.event(note);
    }
    String digest(){
        return changes.size()+" transitions · "+activeChanges+" en appel · "+returns+" retours rapides\n"+alerts.size()+" alertes de voisinage · "+breaks+" ruptures de relevés";
    }
    String audio(){return durationSamples>0?duration+" ms":interruptions>0?"Durée indisponible":"—";}
    static final String[] TABLES={"marche.csv","transitions.csv","matrice.csv","interruptions.csv","voisines_fortes.csv","appels_marche.csv"};
    void export(File dir)throws IOException{
        if(!enabled)return;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Dossier marche");
        try(Writer w=SitePoint.out(dir,TABLES[0])){
            w.write("\ufeffrepere;utc;t_ms;x_pct;y_pct;essai;pci;earfcn;eci;rsrp_dbm\n");
            int i=0;for(Mark m:marks){
                Reading r=m.cell;
                w.write(String.join(";","P"+(++i),utc(m.time),""+(m.time-start),xy(m.pin),m.call,r==null?";;;":String.join(";",r.pci,r.freq,r.eci,r.p))+"\n");
            }
        }
        try(Writer w=SitePoint.out(dir,TABLES[1])){
            w.write("\ufefftransition;utc;t_ms;intervalle_releves_ms;type;plmn_av;eci_av;pci_av;earfcn_av;rsrp_av;rsrq_av;rssnr_av;plmn_ap;eci_ap;pci_ap;earfcn_ap;rsrp_ap;rsrq_ap;rssnr_ap;retour_10s;essai_actif;acces;repere_av;repere_ap;x_estime_pct;y_estime_pct;interruptions;duree_audio_ms;pertes_max_pct;gigue_max_ms;masquage_max_pct\n");
            for(Change c:changes)w.write(String.join(";","T"+c.no,utc(c.time),""+(c.time-start),""+(c.time-c.from.time),kind(c.from,c.to),cell(c.from),cell(c.to),c.back?"1":"0",c.call,c.route,c.left==0?"":"P"+c.left,c.right==0?"":"P"+c.right,xy(c.position),c.count(),c.duration(),c.loss,c.jitter,c.mask)+"\n");
        }
        try(Writer w=SitePoint.out(dir,TABLES[2])){
            w.write("\ufeffplmn;eci_source;pci_source;earfcn_source;eci_cible;pci_cible;earfcn_cible;total;en_appel;retours_rapides;avec_interruption_proche\n");
            for(Pair p:matrix.values())w.write(String.join(";",p.from.plmn,p.from.eci,p.from.pci,p.from.freq,p.to.eci,p.to.pci,p.to.freq,""+p.count,""+p.active,""+p.returns,""+p.audio)+"\n");
        }
        try(Writer w=SitePoint.out(dir,TABLES[3])){
            w.write("\ufeffutc;t_ms;essai;interruptions;duree_delta_ms;pertes_pct;gigue_ms;masquage_pct\n");
            for(Sound s:sounds)w.write(String.join(";",utc(s.time),""+(s.time-start),s.call,s.count<0?"":""+s.count,s.ms<0?"":""+s.ms,s.loss,s.jitter,s.mask)+"\n");
        }
        try(Writer w=SitePoint.out(dir,TABLES[4])){
            w.write("\ufeffutc;t_ms;duree_observee_ms;eci;pci;earfcn;rsrp;pci_voisin;earfcn_voisin;rsrp_voisin;ecart_db\n");
            for(Alert a:alerts)w.write(String.join(";",utc(a.source.time),""+(a.source.time-start),""+(a.neighbor.time-a.since),a.source.eci,a.source.pci,a.source.freq,a.source.p,a.neighbor.pci,a.neighbor.freq,a.neighbor.p,""+a.delta)+"\n");
        }
        try(Writer w=SitePoint.out(dir,TABLES[5])){
            w.write("\ufeffessai;utc;debut_ms;conversation_ms;etat;transitions;mos_desc;mos_mont;phrases_desc;phrases_mont;mos_ale;"+EchoMetrics.HEADER+";source_mont\n");
            for(Leg l:calls.values())w.write(String.join(";",l.key,utc(l.start),""+(l.start-start),l.active>0&&l.end>0?""+(l.end-l.active):"",l.state(),""+l.transitions,l.desc(),l.mont(),""+SitePoint.count(l.down),""+SitePoint.count(l.up),l.metrics.ale,l.metrics.csv(),l.source)+"\n");
        }
    }
}
