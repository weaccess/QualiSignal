package fr.weaccess.terrain;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.util.regex.*;
import java.util.concurrent.*;
import java.net.*;
import java.time.Instant;
import static fr.weaccess.terrain.BenchLog.*;
import static fr.weaccess.terrain.MainActivity.*;

/** One foreground network campaign per Survey. All report state is owned by the UI thread. */
final class Bench {
    final MainActivity a;
    final SharedPreferences pref;
    Config config;
    volatile PerfClient client;
    volatile int generation;
    boolean queued;
    long nextPing,until;
    int index;
    Run run;
    String phase="Repos";
    long phaseStart;
    final HashSet<String> busy=new HashSet<>();
    final ExecutorService pool=Executors.newFixedThreadPool(4,r->{Thread t=new Thread(r,"Terrain-réseau");t.setDaemon(true);return t;});
    Bench(MainActivity a){this.a=a;pref=a.prefs;}
    boolean auto(){return config!=null&&config.auto;}
    void screen(){
        a.card("Campagne réseau");
        a.field("cfg",14,FG);
        a.pair("Configurer",this::setup,"Désactiver",this::disable);
        a.text("Serveur iPerf3 autorisé sur le réseau de test. Laisser le serveur vide pour un ping seul en désactivant TCP et UDP.");
        a.card("Mesure à la demande");
        a.field("phase",15,MINT);
        a.pair("Lancer ici",this::manual,"Annuler",()->{if(run!=null)cancel("Annulé");else a.toast("Aucun essai en cours");});
        a.metric("TCP ↓ Mbit/s","tcpd","TCP ↑ Mbit/s","tcpu");
        a.metric("UDP ↓ Mbit/s","udpd","UDP ↑ Mbit/s","udpu");
        a.metric("Gigue ↓ ms","jitd","Gigue ↑ ms","jitu");
        a.metric("Pertes ↓ %","lossd","Pertes ↑ %","lossu");
        a.field("netErr",13,ORANGE);
        a.card("Ping continu");
        a.field("pings",14,FG);
        a.text("Un ping par seconde et par cible tant que la mesure est active au premier plan. RTT moyen et pertes ICMP.");
        a.add(a.button("Résultats du parcours",this::details,SOFT),9);
    }
    void details(){
        List<Run> runs=a.survey.net.runs;
        if(runs.isEmpty()){a.toast("Pas encore de test réseau");return;}
        String[] names=new String[runs.size()];
        for(int i=0;i<names.length;i++){Run t=runs.get(i);names[i]=t.name()+"     "+t.when+"   ·   "+t.state;}
        new AlertDialog.Builder(a).setTitle("Essais réseau").setItems(names,(d,i)->{
            Run t=runs.get(i);
            new AlertDialog.Builder(a).setTitle("Essai "+t.id).setMessage(t.summary()+"\n\n"+t.route+"\n"+t.config.label())
              .setPositiveButton("Fermer",null).show();
        }).show();
    }
    CheckBox check(LinearLayout l,String text,boolean on){
        CheckBox b=new CheckBox(a);b.setText(text);b.setTextColor(FG);b.setChecked(on);l.addView(b);return b;
    }
    void setup(){
        if(a.survey.running()||a.reporting){a.toast("Arrêter la session avant de modifier les cibles");return;}
        LinearLayout l=a.col();l.setPadding(a.dp(18),a.dp(6),a.dp(18),a.dp(8));
        EditText host=a.option(l,"Serveur iPerf3 · IPv4 ou DNS",pref.getString("nh",""),false);
        EditText port=a.option(l,"Port TCP et UDP",pref.getString("np","5201"),true);
        CheckBox tcp=check(l,"TCP descendant et montant",pref.getBoolean("nt",true));
        CheckBox udp=check(l,"UDP descendant et montant",pref.getBoolean("nu",true));
        EditText seconds=a.option(l,"Secondes par sens · 2 à 15",pref.getString("ns","5"),true);
        EditText rate=a.option(l,"Charge UDP · 64 à 20 000 kbit/s",pref.getString("nr","1000"),true);
        EditText targets=a.option(l,"Ping continu · 1 à 3 cibles séparées par une virgule",pref.getString("ng",""),false);
        targets.setHint("Facultatif · IPv4 ou noms DNS");
        CheckBox auto=check(l,"Tester chaque point du plan",pref.getBoolean("na",false));
        l.addView(a.txt("Sur le plan, sélectionner un emplacement puis lancer le test. Si les appels sont armés, le débit est testé après le raccrochage. TCP peut saturer le lien et consommer beaucoup de données. Utiliser uniquement des cibles autorisées.",13,DIM,false));
        ScrollView sv=new ScrollView(a);sv.addView(l);
        AlertDialog dlg=new AlertDialog.Builder(a).setTitle("Réseau · paramètres").setView(sv)
            .setNegativeButton("Annuler",null).setPositiveButton("Activer",null).create();dlg.show();
        dlg.getButton(-1).setOnClickListener(v->{
            try{
                Config c=new Config(a.str(host),tcp.isChecked()||udp.isChecked()?Integer.parseInt(a.str(port)):5201,
                    Integer.parseInt(a.str(seconds)),udp.isChecked()?Integer.parseInt(a.str(rate)):1000,
                    tcp.isChecked(),udp.isChecked(),auto.isChecked(),a.str(targets));
                config=c;
                pref.edit().putString("nh",c.host).putString("np",""+c.port).putString("ns",""+c.seconds).putString("nr",""+c.rate)
                    .putBoolean("nt",c.tcp).putBoolean("nu",c.udp).putBoolean("na",c.auto).putString("ng",String.join(", ",c.pings)).apply();
                dlg.dismiss();a.refresh();
            }catch(NumberFormatException e){a.toast("Vérifier les valeurs numériques");}
            catch(IllegalArgumentException e){a.toast(e.getMessage());}
        });
    }
    void disable(){
        if(a.survey.running()){a.toast("Arrêter le parcours avant de désactiver les tests");return;}
        config=null;a.refresh();
    }
    void manual(){
        if(a.walking.mode){a.toast("Débit suspendu en mode Marche");return;}
        if(config==null){setup();return;}
        if(run!=null||a.voice.trial.armed||a.voice.trial.engaged||a.voice.inCall||a.voice.attempt||a.survey.pending!=null||a.stopPending||a.reporting){
            a.toast("Attendre la fin du test et désarmer la voix");return;
        }
        if(!a.survey.running())a.startStop();
        if(a.survey.running())start(0,Trial.id(),null,false);
    }
    void start(int point,String key,float[] pin,boolean voice){
        if(config==null||run!=null||!a.survey.running())return;
        run=new Run(config,point,key,a.survey.now(),pin,a.radio);
        a.survey.net.runs.add(run);
        queued=voice;index=0;phase=voice?"Voix":"Préparation";
        phaseStart=Voice.now();until=0;
        if(!voice)next();
    }
    void next(){
        if(run==null)return;
        if(!a.visible||!a.survey.running()||a.voice.inCall||a.voice.attempt){cancel("Interrompu");return;}
        if(!config.tcp&&!config.udp){
            phase="Ping";until=Voice.now()+config.seconds*1000L;phaseStart=Voice.now();return;
        }
        while(index<4&&!config.enabled(index))index++;
        if(index==4){finish(run.errors().isEmpty()?"Terminé":Arrays.stream(run.results).anyMatch(Objects::nonNull)?"Partiel":"Échec");return;}
        int n=index++;Run current=run;
        phase=TESTS[n];phaseStart=Voice.now();
        a.radio.read();
        current.times[n]=Instant.now().toString();current.radio[n]=Run.snapshot(a.radio);
        a.survey.event(current.name()+" · "+phase+" · "+a.radio.route+" · PCI "+a.radio.pci);
        final PerfClient p=new PerfClient();client=p;
        pool.execute(()->{
            try{
                InetAddress address=ipv4(current.config.host);
                PerfClient.Result result=p.run(address,current.config.port,n>=2,n%2==0,current.config.seconds,current.config.rate);
                a.handler.post(()->complete(current,n,result,""));
            }catch(Exception e){
                p.close();
                String why=p.timeout||e instanceof SocketTimeoutException?"Délai dépassé":e instanceof UnknownHostException?"DNS ou IPv4":
                    e instanceof ConnectException?"Connexion refusée":e instanceof NoRouteToHostException?"Pas de route":
                    e instanceof IOException&&e.getMessage()!=null&&e.getMessage().contains("occupé")?"Serveur occupé":"Vérifier iPerf3 et le port";
                a.handler.post(()->complete(current,n,null,why));
            }
        });
    }
    void complete(Run current,int n,PerfClient.Result result,String why){
        if(run!=current)return;
        if(n>=2&&result!=null&&!Double.isFinite(result.loss))why="Pertes UDP indisponibles · compteurs incomplets ou incompatibles";
        client=null;run.results[n]=result;run.failures[n]=why;
        a.survey.event(current.name()+" · "+TESTS[n]+" · "+(result!=null?f(result.mbps)+" Mbit/s":why));
        if(result==null&&(why.startsWith("DNS")||why.startsWith("Connexion")||why.startsWith("Pas de route")||why.contains("occupé"))){
            for(int i=n+1;i<4;i++)if(config.enabled(i))run.failures[i]="Non testé";
            index=4;
        }
        phase="Transition";a.handler.postDelayed(()->{if(run==current)next();},450);
    }
    void finish(String state){
        if(run==null)return;
        run.state=state;run.endCell=Run.snapshot(a.radio);
        a.survey.event(run.name()+" · Réseau · "+state);
        run=null;queued=false;until=0;phase="Repos";client=null;
    }
    void cancel(String reason){PerfClient p=client;if(p!=null)p.close();finish(reason);}
    void stop(){generation++;busy.clear();nextPing=0;cancel("Interrompu");}
    static InetAddress ipv4(String host)throws UnknownHostException{
        for(InetAddress addr:InetAddress.getAllByName(host))if(addr instanceof Inet4Address&&!addr.isAnyLocalAddress()&&!addr.isMulticastAddress()&&
              !addr.getHostAddress().endsWith(".255"))return addr;
        throw new UnknownHostException();
    }
    static final Pattern MS=Pattern.compile("time\\s*[=<]\\s*([0-9]+(?:[.,][0-9]+)?)\\s*ms",Pattern.CASE_INSENSITIVE);
    static double parse(String out,int exit){
        Matcher m=MS.matcher(out);
        if(m.find())return Double.parseDouble(m.group(1).replace(',','.'));
        return exit==1&&(out.contains("packet loss")||out.contains("0 received")||out.contains("0 packets received"))?-1:Double.NaN;
    }
    static double ping(String host){
        Process process=null;
        try{
            ProcessBuilder pb=new ProcessBuilder("/system/bin/ping","-n","-c","1","-W","1",ipv4(host).getHostAddress());
            pb.environment().put("LC_ALL","C");process=pb.redirectErrorStream(true).start();
            if(!process.waitFor(2100,TimeUnit.MILLISECONDS))return Double.NaN;
            byte[] buf=new byte[4096];int len=process.getInputStream().read(buf);
            return len>0?parse(new String(buf,0,len,java.nio.charset.StandardCharsets.UTF_8),process.exitValue()):Double.NaN;
        }catch(Exception e){return Double.NaN;}finally{if(process!=null){process.destroyForcibly();try{process.getInputStream().close();}catch(IOException ignored){}}}
    }
    void tick(){
        if(config==null||!a.survey.running()||!a.visible||a.stopPending)return;
        long now=Voice.now();
        if(queued&&a.survey.pending==null&&!a.stopPending){
            queued=false;next();
        }else if(!queued&&run!=null&&a.voice.inCall)cancel("Appel concurrent");
        if(until>0&&now>=until)finish(Arrays.stream(run.echoes).anyMatch(e->e.sent>0)?"Terminé":"Ping indisponible");
        if(now<nextPing)return;
        nextPing=now+1000;
        for(String target:config.pings){
            if(!busy.add(target))continue;
            int g=generation;
            Survey s=a.survey;String ts=Instant.now().toString(),time=s.now(),stage=a.voice.inCall?"Voix":phase;
            String route=a.radio.route,cell=Run.snapshot(a.radio);Run current=run;
            pool.execute(()->{
                double ms=ping(target);
                a.handler.post(()->{
                    if(generation!=g||s!=a.survey||!s.running())return;
                    busy.remove(target);s.net.echo(target,ms,current,ts,time,stage,route,cell);
                });
            });
        }
    }
    String status(){
        if(a.walking.mode)return "Marche · débit suspendu";
        if(run==null)return config==null?"Tests désactivés":a.survey.running()?"Prêt · mesure active":"Prêt · démarrer ou lancer ici";
        return run.name()+"  ·  "+phase+(queued?" puis réseau":"  ·  "+((Voice.now()-phaseStart)/1000)+" s");
    }
    void refresh(){
        var net=a.survey.net;
        a.set("cfg",config==null?"Choisir les cibles et les tests":config.label());
        a.set("phase",status());a.set("planNet",auto()?(run==null?"Réseau par point activé":status()):"");
        Run last=net.runs.isEmpty()?null:net.runs.get(net.runs.size()-1);
        if(last!=null){
            String[] tags={"tcpd","tcpu","udpd","udpu"};for(int i=0;i<4;i++)a.set(tags[i],last.mb(i));
            a.set("jitd",last.j(2));a.set("jitu",last.j(3));a.set("lossd",last.loss(2));a.set("lossu",last.loss(3));
            a.set("netErr",last.errors().isEmpty()?last.name()+"   ·   "+last.state:last.errors());
            a.set("netLast",last.summary());
        }else{a.set("netErr","");a.set("netLast","Aucun essai réseau");}
        StringJoiner t=new StringJoiner("\n");for(Echo e:net.continuous.values())t.add(e.summary());
        a.set("pings",t.length()>0?t.toString():config==null||config.pings.length==0?"Aucune cible ping configurée":"En attente des premières réponses");
    }
}
