package fr.weaccess.terrain;
import android.app.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.widget.SwitchCompat;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;

public class MainActivity extends ComponentActivity {
    static final int BG=0xfff3f7f8,CARD=0xffffffff,DARK=0xffeef3f6,SOFT=0xffe1f3ee,FG=0xff142b3a,
        MINT=0xff006f64,DIM=0xff506676,ORANGE=0xff915208,RED=0xffb12e35,BLUE=0xff2456d9;
    FieldUi ui;
    final Handler handler=new Handler(Looper.getMainLooper());
    final HashMap<String,TextView> fields=new HashMap<>();
    Bench bench;
    WalkUi walking;
    final String[] tabs={"Radio","Mesure","Plan","Rapports","Réseau"};
    final TextView[] nav=new TextView[5];
    int page;
    boolean visible,reporting,stopPending,loadingScores;
    // Accessed on the main thread. A replacement Activity must also wait for deletion.
    static boolean deletingReports;
    private int historyRequest;
    private Survey planSource;
    private boolean allowPendingReturns;
    TextView planArm;
    int layer=Plot.ALE;
    void selectLayer(int which){
        layer=which;
        if(plan!=null){plan.layer=which;plan.invalidate();}
    }
    void applyReceived(){
        if(reporting||loadingScores||deletingReports)return;
        boolean changed=false;
        ScoreRelay.Job j;
        while((j=voice.relay.updates.poll())!=null){
            if(!survey.directory().equals(j.dir))continue;
            boolean standalone=!survey.walk.calls.containsKey(j.key);
            if(survey.walk.enabled&&survey.walk.apply(j.key,j.notes))changed=true;
            for(SitePoint a:survey.sites)if(a.key.equals(j.key)){
                standalone=false;
                if(a.apply(j.notes,"Rainbow"))changed=true;
                break;
            }
            // A standalone paired test also has a published visqol.csv.
            if(standalone)changed=true;
        }
        if(changed&&!survey.running()&&survey.file!=null)report(survey,false);
    }
    Radio radio;Survey survey;Voice voice;Plot chart,plan;
    Bitmap image;
    LinearLayout root,body,box;
    TextView toggle,mark,status,clock,last;
    ScrollView scroll;
    EditText label,number,duration;
    SwitchCompat gps,via;
    TextView sandboxTab,productionTab;
    SharedPreferences prefs;
    SignalLevels levels;
    LocationManager lm;Location fix;
    File exporting;
    Set<String> exportMaps;
    boolean exportHeat;
    String lastError="";
    boolean wantCall;
    final LocationListener locations=new LocationListener(){
        public void onLocationChanged(Location l){fix=l;}
        public void onProviderDisabled(String provider){fix=null;}
        public void onProviderEnabled(String provider){}
        public void onStatusChanged(String p,int s,Bundle b){}
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(handleBack())return;
                setEnabled(false);
                try{getOnBackPressedDispatcher().onBackPressed();}
                finally{setEnabled(true);}
            }
        });
        prefs=getSharedPreferences("terrain",MODE_PRIVATE);
        survey=new Survey(this);radio=new Radio(this);voice=new Voice(this::voiceEvent,()->survey.voiceStarted());bench=new Bench(this);walking=new WalkUi(this);
        levels=survey.levels;
        lm=getSystemService(LocationManager.class);
        root=col();root.setBackgroundColor(CARD);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        ui=new FieldUi(this);ui.mount();setContentView(root);show(homePage());
    }
    int homePage(){
        int home=prefs.getInt("homePage",1);
        return home>=0&&home<tabs.length?home:1;
    }
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
    LinearLayout.LayoutParams equal(int h){var p=new LinearLayout.LayoutParams(0,dp(h),1);p.setMargins(dp(3),0,dp(3),0);return p;}
    GradientDrawable bg(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
    TextView txt(String s,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(true);
        t.setLineSpacing(dp(1),1);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    TextView button(String s,Runnable action,int c){
        TextView t=txt(s,14,c==MINT||c==RED?CARD:c==SOFT?MINT:FG,true);t.setGravity(Gravity.CENTER);t.setBackground(bg(c,12));t.setMinHeight(dp(45));t.setPadding(dp(5),dp(5),dp(5),dp(5));
        t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
    }
    void add(View t,int margin){var p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);box.addView(t,p);}
    void card(String title){
        box=col();GradientDrawable panel=bg(CARD,17);panel.setStroke(dp(1),FieldArt.LINE);box.setBackground(panel);box.setPadding(dp(15),dp(13),dp(15),dp(14));
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);body.addView(box,lp);
        TextView header=txt(title,17,FG,true);header.setTypeface(Typeface.DEFAULT_BOLD);add(header,0);
    }
    void text(String t){add(txt(t,13,DIM,false),7);}
    void field(String k,int sz,int c){TextView t=txt("—",sz,c,true);fields.put(k,t);add(t,6);}
    void set(String k,String s){TextView t=fields.get(k);if(t!=null&&!t.getText().toString().equals(s))t.setText(s);}
    void metric(String... pairs){
        LinearLayout l=row();add(l,13);
        for(int i=0;i<pairs.length;i+=2){
            LinearLayout a=col();a.addView(txt(pairs[i],11.5f,DIM,false));TextView t=txt("—",pairs.length>4?19:21,FG,true);t.setSingleLine(true);t.setAutoSizeTextTypeUniformWithConfiguration(11,21,1,TypedValue.COMPLEX_UNIT_SP);t.setMinHeight(dp(32));a.addView(t,new LinearLayout.LayoutParams(-1,dp(33)));fields.put(pairs[i+1],t);l.addView(a,flex());
        }
    }
    void pair(String a,Runnable ra,String b,Runnable rb){
        LinearLayout l=row();l.addView(button(a,ra,SOFT),equal(47));l.addView(button(b,rb,SOFT),equal(47));add(l,10);
    }
    EditText input(String hint,String initial,boolean secret){
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(DIM);e.setTextColor(FG);e.setTextSize(15);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setText(initial);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setSaveEnabled(false);e.setPadding(dp(10),dp(11),dp(10),dp(11));e.setBackground(bg(DARK,10));return e;
    }
    String str(EditText e){return e.getText().toString().trim();}
    String name(){return prefs.getString("label","Parcours LTE");}
    boolean fine(){return checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")==PackageManager.PERMISSION_GRANTED;}
    boolean microphone(){return checkSelfPermission("android.permission.RECORD_AUDIO")==PackageManager.PERMISSION_GRANTED;}
    void permissions(boolean audio){
        ArrayList<String> ask=new ArrayList<>();
        if(!fine()){ask.add("android.permission.ACCESS_COARSE_LOCATION");ask.add("android.permission.ACCESS_FINE_LOCATION");}
        if(checkSelfPermission("android.permission.READ_PHONE_STATE")!=PackageManager.PERMISSION_GRANTED)ask.add("android.permission.READ_PHONE_STATE");
        if(audio&&!microphone())ask.add("android.permission.RECORD_AUDIO");
        if(audio&&Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=PackageManager.PERMISSION_GRANTED)ask.add("android.permission.BLUETOOTH_CONNECT");
        if(ask.isEmpty()){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));return;}
        requestPermissions(ask.toArray(new String[0]),7);
    }
    public void onRequestPermissionsResult(int req,String[] ps,int[] res){
        super.onRequestPermissionsResult(req,ps,res);if(req==7){
            if(!fine())toast("Pour la radio, autoriser la position précise dans les paramètres.");
            boolean resumeCall=wantCall;wantCall=false;
            if(resumeCall){
                if(microphone()&&checkSelfPermission("android.permission.READ_PHONE_STATE")==PackageManager.PERMISSION_GRANTED)login();
                else toast("Autoriser Micro et Téléphone dans les réglages de l’application.");
            }
            refresh();
        }
    }
    void saveFields(){
        if(label!=null&&!str(label).isEmpty())prefs.edit().putString("label",str(label)).apply();
        if(number!=null){target=str(number);seconds=str(duration);pbx=via.isChecked();}
    }
    String stationTarget="",target="",seconds="60";boolean pbx;
    void selectServer(Environment server){
        if(voice.environment()==server)return;
        if(!voice.select(server))return;
        if(number!=null)number.setText("");
        if(via!=null)via.setChecked(false);
        stationTarget=target="";pbx=false;show(1);
    }
    void show(int n){
        historyRequest++;
        saveFields();label=number=duration=null;gps=null;page=n;body.removeAllViews();fields.clear();plan=chart=null;
        ui.prepare(page);
        switch(n){
        case 4:bench.screen();break;
        case 0:
            card("Cellule de service");field("cell",23,FG);field("network",12,DIM);
            metric("RSRP · dBm","rsrp","RSRQ · dB","rsrq","RSSNR · dB","snr");
            metric("RSSI · dBm","rssi","CQI","cqi","Timing Adv.","ta");
            chart=new Plot(this,false);chart.data=survey;chart.power=levels.rsrp;box.addView(chart,new LinearLayout.LayoutParams(-1,dp(122)));
            field("age",12,DIM);metric("EARFCN","earfcn","TAC","tac","ECI","eci");
            if(!fine())add(button("Autoriser les mesures LTE",()->permissions(false),MINT),10);
            ui.neighborCard();
            card("Parcours");label=input("Site et zone",survey.running()?survey.name:name(),false);label.setEnabled(!survey.running());add(label,9);
            gps=new SwitchCompat(this);gps.setText(R.string.attach_gps);gps.setTextColor(FG);gps.setTextSize(14);gps.setChecked(prefs.getBoolean("gps",false));gps.setOnCheckedChangeListener((w,b)->{prefs.edit().putBoolean("gps",b).apply();gpsUpdate();});add(gps,12);field("gps",12,DIM);
            metric("Transitions","changes",survey.coverageLabel(),"cover");
            text("Le graphique couvre environ 60 s. Une transition de cellule reste à confirmer dans les traces eNodeB.");
            pair("Autorisations",()->permissions(false),"Localisation",()->startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));break;
        case 1:
            ui.home();
            LinearLayout options=row();
            options.addView(button("Compte Rainbow",()->{ui.accountOpen=!ui.accountOpen;show(1);if(ui.accountOpen)scroll.post(()->{if(page==1)scroll.smoothScrollTo(0,((View)sandboxTab.getParent().getParent()).getTop());});},SOFT),equal(47));
            options.addView(button("Tests avancés",()->new AlertDialog.Builder(this).setTitle("Choisir le test").setItems(
                new String[]{"Écho ALE","Terrain avec station","Station fixe","Poste PBX","Statistiques WebRTC"},
                (d,i)->{if(i==0)ui.quick();else if(i==1||i==2)setup(i==2);
                    else if(i==3&&!voice.environment().pbx())toast("PBX disponible en production");
                    else {TextView t=i==3?via:fields.get("scope");scroll.smoothScrollTo(0,((View)t.getParent()).getTop());}})
                .show(),SOFT),equal(47));
            var params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=dp(10);body.addView(options,params);
            card("Compte Rainbow");
            boolean sandbox=voice.environment()==Environment.SANDBOX;
            if(sandbox)pbx=false;
            LinearLayout profiles=row();
            sandboxTab=button("Sandbox",()->selectServer(Environment.SANDBOX),sandbox?MINT:SOFT);
            productionTab=button("Production",()->selectServer(Environment.PRODUCTION),sandbox?SOFT:MINT);
            profiles.addView(sandboxTab,equal(44));profiles.addView(productionTab,equal(44));add(profiles,9);
            text(sandbox?"sandbox.openrainbow.com  ·  WebRTC uniquement":"openrainbow.com  ·  Usage potentiellement facturé");
            field("connection",18,FG);field("call",14,MINT);
            pair("Connexion",this::login,"Déconnexion",()->voice.logout());
            pair("Code MFA",this::mfa,"Oublier les accès",this::forget);
            if(!ui.accountOpen)box.setVisibility(View.GONE);
            card("ViSQOL  /  Deux terminaux");
            field("series",15,FG);field("relay",13,FG);field("pilot",13,MINT);
            pair("Terrain",()->setup(false),"Station fixe",()->setup(true));
            add(button("Arrêter la série",()->{voice.abort();refresh();},SOFT),7);
            text("Station en premier. Même code sur les deux appareils. Le calcul démarre après chaque appel.");
            card("ViSQOL  /  MOS-LQO local");
            field("local",20,MINT);field("extraits",14,FG);
            text("Médiane des phrases reçues. Descendant sur Terrain, montant sur la station. Les tirets signalent une phrase non notée.");
            pair("Autotest",this::selfCheck,"Historique",this::scores);
            field("diagnostic",13,DIM);
            card("Passerelle PBX  /  Production");
            via=new SwitchCompat(this);via.setTextColor(FG);via.setTextSize(15);via.setChecked(pbx);via.setEnabled(!sandbox);
            via.setText(sandbox?R.string.pbx_production:R.string.via_pbx);add(via,10);
            number=input("Poste interne de test",target,false);number.setEnabled(pbx);add(number,9);
            via.setOnCheckedChangeListener((b,x)->{number.setText("");number.setEnabled(x);});
            text("Poste d’écho ou serveur vocal configuré sur le PBX. Limite de 10 à 60 s, sonnerie comprise.");
            duration=input("Durée en secondes",seconds,false);duration.setInputType(InputType.TYPE_CLASS_NUMBER);add(duration,5);
            pair("Test PBX",this::dial,"Raccrocher",()->voice.end());
            if(sandbox)box.setVisibility(View.GONE);
            card("Qualité de réception");field("scope",13,DIM);metric("MOS ALE moy.","mos","Codec","codec","Qualité","quality");
            metric("RTT RTCP · ms","rawRtt","Gigue RTP · ms","jitter");metric("Pertes RX · %","loss","Masquage · %","plc");
            metric("Reçus","rx","Perdus","lost","Rejetés","discard");metric("Coupures","cuts","Cumul · ms","gap");
            metric("RTT moy. · ms","rtt","Tampon moy. · ms","buf");field("fresh",12,ORANGE);
            text("Le MOS ALE est estimé sur le réseau. Les pertes et le masquage portent sur le dernier intervalle WebRTC. ViSQOL se calcule sur chaque téléphone après un appel appairé.");break;
        case 2:
            if(walking.mode){card("Marche");walking.switcher();walking.screen();}
            else ui.points.render();
            break;
        default:
            card("Résultats");field("res",18,FG);metric("Changements","changes","Incidents","incidents","Relevés LTE","count");
            field("summary",13,DIM);field("relay",13,MINT);
            if(!survey.net.runs.isEmpty()||!survey.net.continuous.isEmpty()){
                card("Réseau");field("netLast",14,FG);field("pings",13,MINT);
                add(button("Tous les essais réseau",bench::details,SOFT),8);
            }
            if(survey.walk.enabled)walking.journal();
            card("ViSQOL  /  Dernier calcul local");
            field("local",19,MINT);field("extraits",14,FG);
            add(button("Notes par session",this::scores,SOFT),8);
            text("Les notes ViSQOL par phrase figurent dans visqol.csv à l’intérieur du ZIP.");
            if(!survey.sites.isEmpty()){
                card("Plan · "+survey.sites.size()+" essais");field("planStats",15,MINT);
                add(button("Détail des points",this::pointDetails,SOFT),8);
                add(button("Importer le ZIP de la station",this::importStation,SOFT),8);
                text("Secours si un retour Rainbow manque. Importer le ZIP après arrêt, avant de changer de parcours.");
            }
            card("Rapports enregistrés");
            add(button("Exporter ZIP · audio des appels appairés",()->choose("zip"),MINT),12);
            pair("Exporter CSV",()->choose("csv"),"Exporter PDF",()->choose("pdf"));text("Les sessions restent sur ce téléphone. Arrêter la mesure pour créer le PDF et exporter le CSV complet.");
            TextView remove=button("Supprimer tous les rapports",this::confirmDeleteReports,DARK);
            remove.setTextColor(RED);add(remove,12);
            card("Journal • 80 dernières entrées");field("events",13,FG);
            card("À propos");text("QualiSignal • V"+BuildConfig.VERSION_NAME+" • Mesures en premier plan. Pas d’accès aux statistiques du client Rainbow officiel. Les colonnes vides indiquent une donnée indisponible.");break;
        }
        scroll.scrollTo(0,0);refresh();
    }
    String val(String s){return Survey.val(s,"");}
    void refresh(){
        var r=radio;var v=voice;var s=survey;
        boolean run=s.running();clock.setText(s.now());clock.setTextColor(run?MINT:FG);
        String net=r.route.isEmpty()?"…":r.route;
        String t=run?"●  Mesure":s.file==null?"Prêt":"Terminée";
        if(v.trial.armed)t=v.trial.echo?"● Écho":v.trial.station?"● Station":"● Terrain";
        status.setText(getString(R.string.measurement_status,t,net,v.inCall?v.state:r.status));
        status.setTextColor(v.incoming?ORANGE:run?MINT:DIM);
        String ctl=run?"Arrêter":"Démarrer";
        if(!ctl.contentEquals(toggle.getText())){toggle.setText(ctl);toggle.setBackground(bg(run?RED:MINT,12));}
        mark.setAlpha(run?1f:0.6f);
        last.setText(!s.error.isEmpty()?s.error:s.logs.isEmpty()?"Mesure en premier plan · écran actif":s.logs.get(0));
        set("relay",v.relay.status+(v.relay.waiting()>0?"  ·  "+v.relay.waiting()+" en attente":""));
        set("counts",s.mapSummary());
        bench.refresh();walking.refresh();ui.refresh();
        set("local",LocalScore.status);set("extraits",LocalScore.detail);
        set("diagnostic",LocalScore.diagnostic.isEmpty()?"Autotest hors ligne · deux extraits synthétiques":LocalScore.diagnostic);
        set("changes",""+s.changes);set("count",""+s.fresh);
        if(page==0){
            set("cell",r.pci.isEmpty()?r.status:"PCI "+r.pci+"   ·   "+r.band);
            set("network","PLMN "+val(r.plmn)+"    /    SIM données "+(r.dataId<0?"—":r.dataId));
            set("rsrp",val(r.rsrp));set("rsrq",val(r.rsrq));set("snr",val(r.snr));
            ui.liveSignals("rsrp","rsrq","snr");
            set("rssi",val(r.rssi));set("cqi",val(r.cqi));set("ta",val(r.ta));
            set("earfcn",val(r.freq));set("tac",val(r.tac));set("eci",val(r.ci));
            ui.refreshNeighbors();
            set("age",r.age()<0?"Activer la localisation et la position précise":"Âge du relevé  "+Voice.num(r.age()/1000d,1)+" s"+(r.age()>5000?"   •   Ancien":""));
            set("cover",s.coverage());chart.invalidate();
            set("gps",fix==null?(gps.isChecked()?(run?"Recherche GPS…":"GPS au démarrage"):"Position non enregistrée"):Voice.num(fix.getLatitude(),5)+"    "+Voice.num(fix.getLongitude(),5)+"   ± "+Math.round(fix.getAccuracy())+" m");
        }else if(page==1){
            set("series",v.trial.info());

            set("pilot",TestAudio.last.isEmpty()?"Limite de 60 s · sonnerie comprise":TestAudio.last);
            set("connection",v.account);set("call",v.state+"  "+(v.inCall?v.path:"")+(v.activeAt>0?"  "+Survey.fmt(Voice.now()-v.activeAt):"")+v.countdown());
            set("scope",v.active?"Appel en cours":v.sdkCount>0||v.lastRaw>0?"Dernier appel mesuré":"Aucune mesure WebRTC");
            set("mos",val(v.mos));set("quality",val(v.quality));set("rtt",val(v.rtt));set("buf",val(v.buffer));set("codec",val(v.codec));
            set("rawRtt",val(v.rawRtt));set("jitter",val(v.jitter));set("plc",val(v.deltaConceal));set("loss",val(v.pctLost));set("rx",val(v.received));set("lost",val(v.lost));set("discard",val(v.discard));
            set("cuts",val(v.cuts));set("gap",val(v.gapMs));
            set("fresh",!v.warning.isEmpty()?v.warning:v.lastRaw==0?"En attente de statistiques RTP":"Dernière mesure RTP il y a "+Voice.num((Voice.now()-v.lastRaw)/1000d,1)+" s");
        }else if(page==2){
            return;
        }else{
            set("planStats",loadingScores?"Lecture du ZIP…":s.mapSummary());
            set("res",deletingReports?"Suppression en cours…":s.name.isEmpty()?"Aucune session":s.name);set("incidents",""+s.markers);
            set("summary",s.coverageLabel()+"    "+s.coverage()+(s.hasVoice()?"     /     MOS ALE    "+val(Voice.num(s.lastScore,2)):"")+(reporting?"\nGénération du PDF…":""));
            set("events",s.logs.isEmpty()?"Aucun événement":String.join("\n\n",s.logs));
        }
    }
    void voiceEvent(String msg){survey.voiceEvent(msg);if(!survey.running())toast(msg);}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void startStop(){
        if(deletionInProgress())return;
        saveFields();
        if(loadingScores||stopPending){toast("Finalisation en cours");return;}
        if(survey.running()){
            if(bench.run!=null&&!bench.queued){
                new AlertDialog.Builder(this).setTitle("Interrompre le débit et clôturer la session ?")
                  .setNegativeButton("Continuer",null).setPositiveButton("Arrêter",(d,w)->stopSurvey()).show();return;
            }
            if(voice.inCall||voice.attempt||voice.trial.engaged){
                new AlertDialog.Builder(this).setTitle("Terminer la mesure et l’appel ?").setPositiveButton("Terminer",(d,w)->{if(survey.pending!=null)survey.pending.interrupted=true;voice.end();stopSurvey();}).setNegativeButton("Annuler",null).show();
            }else stopSurvey();
        }else{
            if(reporting){toast("Attendre la fin du rapport");return;}
            if(voice.relay.waiting()>0){
                new AlertDialog.Builder(this).setTitle("Retours MOS en attente")
                    .setMessage("Un nouveau parcours arrêtera les échanges automatiques de cette session.")
                    .setPositiveButton("Nouveau parcours",(d,w)->{voice.relay.clear();startStop();}).setNegativeButton("Attendre",null).show();return;
            }
            if(!fine()&&(page==0||page==2||walking.mode)){permissions(false);toast("Puis appuyer sur Démarrer");return;}
            try{
                voice.relay.clear();voice.automatic=false;survey=new Survey(this);survey.begin(name());
                if(!voice.inCall&&!voice.attempt&&!voice.trial.engaged&&!voice.trial.armed){
                    voice.reset();voice.trial.total=0;voice.trial.dialed=0;
                }
                if(walking.mode)walking.enable();voice.measuring=true;survey.voiceEvent("Serveur sélectionné · "+voice.environment().label);gpsUpdate();radio.read();survey.sample(radio,voice,fix);show(page);
            }catch(IOException e){survey.close();toast("Stockage indisponible");}
        }
        keep();
    }
    void stopSurvey(){
        bench.stop();voice.abort();
        if(survey.pending!=null||voice.trial.engaged||LocalScore.jobs.get()!=0){
            stopPending=true;toast("Clôture après la fin de l’appel et du calcul");return;
        }
        logEcho();stopPending=false;voice.measuring=false;Survey s=survey;voice.walk=null;s.walk.tick(s,radio,voice,Voice.now());s.finish();gpsUpdate();keep();
        report(s);
    }
    void report(Survey s){report(s,true);}
    void report(Survey s,boolean navigate){report(s,navigate,Collections.emptyList());}
    private void report(Survey s,boolean navigate,List<Runnable> imported){
        reporting=true;Bitmap snapshot=image;
        ReportStore.execute(()->{
            String failure;
            try{s.pdf(snapshot);failure="";}
            catch(Exception|OutOfMemoryError e){
                android.util.Log.e("Terrain","Rapport PDF",e);
                failure=new File(s.root,s.base+".pdf").exists()?"Échec du PDF · ancien rapport conservé":"Échec du PDF · vérifier le CSV";
            }
            String error=failure;
            handler.post(()->{
                reporting=false;
                if(isDestroyed())return;
                if(!error.isEmpty()){
                    for(Runnable undo:imported)undo.run();
                    s.error=error;
                }else{
                    if(s.error.startsWith("Échec du PDF"))s.error="";
                    if(!imported.isEmpty())toast(imported.size()==1?"1 essai complété":"Essais complétés · "+imported.size());
                }
                applyReceived();refresh();
            });
        });
        if(navigate)show(3);
    }
    void incident(){
        if(!survey.running()){toast("Démarrer une mesure pour signaler un défaut");return;}
        List<String> audio=Arrays.asList("Audio haché entendu sur le mobile","Audio haché au poste distant","Silence sur le mobile","Silence au poste distant","Appel coupé");
        List<String> items=new ArrayList<>(audio);
        items.addAll(Arrays.asList("Perte de couverture","Retour en couverture","Note libre"));
        new AlertDialog.Builder(this).setTitle("Marquer un événement").setItems(items.toArray(new String[0]),(d,k)->{
            if(k==items.size()-1){EditText note=input("Décrire le défaut","",false);new AlertDialog.Builder(this).setTitle("Note terrain").setView(note).setPositiveButton("Ajouter",(dlg,w)->{if(!str(note).isEmpty())flag(str(note));}).show();}
            else {survey.flag(items.get(k),k<audio.size());refresh();}
        }).show();
    }
    void flag(String s){survey.flag(s,false);refresh();}
    void gpsUpdate(){
        if(lm==null)return;
        try{lm.removeUpdates(locations);fix=null;
            if(survey.running()&&fine()&&prefs.getBoolean("gps",false))lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,locations);
        }catch(SecurityException e){fix=null;toast("Autoriser la position précise pour joindre le GPS");}
        catch(IllegalArgumentException e){fix=null;toast("GPS indisponible");}
    }
    void forget(){
        Environment profile=voice.environment();
        new AlertDialog.Builder(this).setTitle("Oublier les accès · "+profile.label)
          .setMessage("Effacer les quatre champs mémorisés sur ce téléphone ? La session en cours reste ouverte jusqu’à la déconnexion.")
          .setNegativeButton("Annuler",null).setPositiveButton("Effacer",(d,w)->{
            try{new LoginStore(this,profile).clear();toast("Accès effacés · "+profile.label);}
            catch(Exception e){toast("Effacement incomplet · vérifier les données de l’application");}
          }).show();
    }
    void login(){
        if(!microphone()||checkSelfPermission("android.permission.READ_PHONE_STATE")!=PackageManager.PERMISSION_GRANTED||(Build.VERSION.SDK_INT>=31&&!prefs.getBoolean("askedBluetooth",false)&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=PackageManager.PERMISSION_GRANTED)){
            prefs.edit().putBoolean("askedBluetooth",true).apply();
            wantCall=true;permissions(true);return;
        }
        if(voice.busy()){toast("Compte connecté ou connexion en cours");return;}
        Environment profile=voice.environment();
        LinearLayout l=col();l.setPadding(dp(18),dp(10),dp(18),dp(10));
        l.addView(txt(profile.host,14,MINT,true));
        l.addView(txt(profile.pbx()?"Utiliser les clés de production et un compte de test autorisé. Des frais peuvent s’appliquer.":"Utiliser les clés et le compte de test de la Sandbox. Le secret se saisit ici sur le téléphone.",13,DIM,false));
        EditText id=input("Application ID",profile.defaultId,false),secret=input("Application Secret","",true),user=input("Adresse e-mail","",false),pass=input("Mot de passe","",true);
        LoginStore vault=new LoginStore(this,profile);
        CheckBox remember=new CheckBox(this);
        remember.setTextColor(FG);remember.setText(R.string.save_login);remember.setChecked(true);
        try{
            String[] stored=vault.read();
            if(stored!=null){
                id.setText(stored[0]);secret.setText(stored[1]);user.setText(stored[2]);pass.setText(stored[3]);
            }
        }catch(Exception e){toast("Accès illisibles · utiliser Oublier les accès puis les ressaisir");}
        for(EditText e:new EditText[]{id,secret,user,pass}){var p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(e,p);}
        l.addView(remember);
        l.addView(txt("Quatre champs conservés à la validation. Décocher puis valider les efface. Le code MFA reste temporaire.",12,DIM,false));
        ScrollView sv=new ScrollView(this);sv.addView(l);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Connexion · "+profile.label).setView(sv).setPositiveButton("Connexion",null).setNegativeButton("Annuler",null).create();
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.setOnDismissListener(d->{secret.setText("");pass.setText("");});
        dlg.show();dlg.getButton(-1).setOnClickListener(v->{
            if(str(id).isEmpty()||str(secret).isEmpty()||str(user).isEmpty()||str(pass).isEmpty()){toast("Renseigner les quatre champs");return;}
            if(voice.environment()!=profile){dlg.dismiss();return;}
            try{
                if(remember.isChecked())vault.save(new String[]{str(id),str(secret),str(user),pass.getText().toString()});
                else vault.clear();
            }catch(Exception e){
                if(!remember.isChecked()){toast("Effacement impossible · réessayer");return;}
                toast("Mémorisation indisponible · connexion sans nouvelle sauvegarde");
            }
            voice.login(this,str(id),str(secret),str(user),pass.getText().toString());secret.setText("");pass.setText("");dlg.dismiss();refresh();
        });
    }
    void mfa(){
        EditText code=input("Code à usage unique","",true);
        new AlertDialog.Builder(this).setTitle("MFA Rainbow").setView(code).setPositiveButton("Valider",(d,w)->voice.mfa(str(code))).setNegativeButton("Annuler",null).show();
    }
    EditText option(LinearLayout l,String text,String value,boolean numeric){
        TextView t=txt(text,13,DIM,false);t.setPadding(0,dp(9),0,dp(4));l.addView(t);
        EditText e=input(text,value,false);if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER);
        l.addView(e);return e;
    }
    void togglePlan(){
        if(voice.trial.onPlan||walking.mode&&voice.trial.armed){
            if(voice.trial.engaged){
                new AlertDialog.Builder(this).setTitle("Interrompre cet appel et désarmer ?")
                .setPositiveButton("Arrêter",(d,w)->{if(survey.pending!=null)survey.pending.interrupted=true;voice.abort();refresh();})
                .setNegativeButton("Continuer",null).show();
            }else{voice.abort();refresh();}
            return;
        }
        if(image==null){pick();return;}
        if(!survey.running()){toast("Appuyer sur Démarrer puis sur Appels sur plan");return;}
        chooseVoice(true);
    }
    void tapPlan(float x,float y){
        if(!survey.running()||image==null){toast("Démarrer une mesure sur un plan");return;}
        if(survey.walk.enabled){
            if(stopPending)return;
            radio.read();survey.sample(radio,voice,fix);
            if(!survey.running())return;
            SitePoint point=survey.point(x,y,radio);
            survey.walk.mark(point,survey.walk.media(voice));
            plan.invalidate();refresh();return;
        }
        if(bench.run!=null){toast("Test réseau en cours · attendre ou annuler dans Réseau");return;}
        if(stopPending||survey.pending!=null||voice.inCall||voice.attempt||voice.trial.engaged||LocalScore.jobs.get()!=0){
            toast("Attendre la fin du test et du calcul");return;
        }
        radio.read();
        if(voice.trial.onPlan){
            if(!voice.canPlace()){toast("Attendre la fin du repos et vérifier Rainbow");return;}
            survey.sample(radio,voice,fix);
            if(!survey.running()){toast("Vérifier le stockage");return;}
            String key=Trial.id();
            if(survey.sites.isEmpty()&&ReportMap.PLAN_LAYERS[layer].metric!=null)selectLayer(voice.trial.echo?Plot.ALE:Plot.DOWN);
            SitePoint a=survey.markCall(x,y,radio,key);a.metrics.echo=voice.trial.echo;
            if(bench.auto())bench.start(a.number,key,a.pin,true);
            if(!voice.place(key)){a.end(Voice.now(),false);a.state="Échec du lancement";survey.settle(voice,radio,false);}
            else survey.sample(radio,voice,fix);
        }else if(!voice.trial.armed){
            SitePoint point=survey.point(x,y,radio);
            if(survey.sites.isEmpty()&&ReportMap.PLAN_LAYERS[layer].metric==null)selectLayer(Plot.RSRP);
            if(bench.auto())bench.start(point.number,point.key,point.pin,false);
        }
        else{toast("Arrêter la série dans Mesure avant de tester sur le plan");return;}
        plan.invalidate();refresh();
    }
    void pointDetails(){
        if(survey.sites.isEmpty()){if(!survey.net.runs.isEmpty())bench.details();else toast("Aucun appel sur plan");return;}
        SitePoint[] list=survey.sites.toArray(new SitePoint[0]);String[] names=new String[list.length];
        for(int i=0;i<list.length;i++)names[i]=list[i].summary();
        new AlertDialog.Builder(this).setTitle("Points du parcours").setItems(names,(d,i)->{
            SitePoint a=list[i];
            StringBuilder details=new StringBuilder("Essai "+a.key+" · "+a.when+"\n"+a.summary()+"\n"+a.state+"   ·   "+a.route());
            if(!a.metrics.echo)details.append("\nPhrases ↓ "+SitePoint.count(a.down)+"/3    ↑ "+SitePoint.count(a.up)+"/3");
            if(!a.source.isEmpty())details.append("\nRetour montant · "+a.source);
            for(BenchLog.Run t:survey.net.runs)if(t.id.equals(a.key))details.append("\n\nRéseau · "+t.summary());
            if(!a.chain().isEmpty())details.append("\nSuccession PCI   "+a.chain());
            if(a.serving.isEmpty()&&a.main()!=null)details.append("\n\nAu toucher · "+a.main().levels());
            for(SitePoint.Cell cell:a.serving.values())details.append("\n\nServante · "+cell.first.label()+" · ECI "+val(cell.first.eci)+"\n"+cell.levels()+"\nRSRP min "+val(cell.min())+" dBm · "+cell.count+" relevés");
            for(SitePoint.Cell cell:a.neighbors())details.append("\n\nVoisine · "+cell.first.label()+"\n"+cell.levels());
            new AlertDialog.Builder(this).setTitle("Point "+a.number).setMessage(details.toString()).setNeutralButton("Diagnostic radio",(q,j)->ui.points.open(a,true)).setPositiveButton("Fermer",null).show();
        }).show();
    }
    void importStation(){
        if(deletionInProgress())return;
        if(survey.running()||reporting||loadingScores||voice.inCall||voice.attempt){toast("Arrêter le parcours et attendre le PDF");return;}
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE),14);
    }
    void chooseVoice(boolean planMode){
        new AlertDialog.Builder(this).setTitle("Choisir le trajet voix")
            .setItems(new String[]{"Écho ALE · un téléphone","Station appairée · deux sens"},
                (d,i)->{if(i==0)echoSetup(planMode);else setup(false,planMode);})
            .setNegativeButton("Annuler",null).show();
    }
    void echoSetup(boolean planMode){
        if(!voice.ready){login();return;}
        if(!survey.running()){toast("Appuyer d’abord sur Démarrer");return;}
        if(bench.run!=null||LocalScore.testing||LocalScore.jobs.get()!=0||voice.inCall||voice.attempt||voice.trial.armed||survey.pending!=null){
            toast("Terminer le test en cours");return;
        }
        LinearLayout l=col();l.setPadding(dp(18),dp(10),dp(18),dp(12));
        l.addView(txt((planMode?"Sélectionner un point puis lancer le test.":"La série démarre immédiatement.")+
            " Audio seul, 20 s maximum par appel. Écran actif requis. Le serveur peut refuser l’écho.",14,MINT,true));
        EditText count=option(l,"Nombre maximal d’appels · 1 à 100",planMode?"100":walking.mode?"3":"1",true);
        EditText gap=option(l,"Repos entre appels · 5 à 300 s","5",true);
        l.addView(txt("Compte de test uniquement. Une phrase synthétique remplace le micro. Analyse du retour en mémoire, sans fichier audio. Le MOS réseau reste distinct de ViSQOL aller-retour.",14,FG,false));
        CheckBox consent=new CheckBox(this);consent.setTextColor(FG);
        consent.setText(R.string.consent_echo);l.addView(consent);
        ScrollView sv=new ScrollView(this);sv.addView(l);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Écho · "+voice.environment().label)
            .setView(sv).setNegativeButton("Annuler",null).setPositiveButton(planMode?"Armer":"Lancer",null).create();
        dlg.show();
        dlg.getButton(-1).setOnClickListener(v->{
            if(!consent.isChecked()){toast("Autoriser le test audio");return;}
            try{
                int n=Integer.parseInt(str(count)),pause=Integer.parseInt(str(gap));
                if(n<1||n>100||pause<5||pause>300)throw new NumberFormatException();
                File out=survey.directory();
                if(!out.isDirectory()&&!out.mkdirs()){toast("Stockage indisponible");return;}
                voice.armEcho(this,out,planMode,n,pause);
                if(voice.trial.armed&&voice.trial.echo){if(planMode)selectLayer(Plot.ALE);dlg.dismiss();refresh();}
            }catch(NumberFormatException e){toast("Vérifier le nombre et le repos");}
        });
    }
    void setup(boolean fixed){setup(fixed,false);}
    void setup(boolean fixed,boolean onPlan){
        if(bench.run!=null){toast("Terminer le test réseau");return;}
        if(LocalScore.testing||LocalScore.jobs.get()!=0){toast("Attendre la fin du calcul ViSQOL");return;}
        saveFields();
        if(!voice.ready){login();return;}
        if(!survey.running()){toast("Appuyer d’abord sur Démarrer");return;}
        if(voice.inCall||voice.attempt||voice.trial.armed){toast("Terminer l’appel ou la série en cours");return;}
        LinearLayout l=col();l.setPadding(dp(18),dp(10),dp(18),dp(12));
        l.addView(txt(onPlan?"Sélectionner un point et appuyer sur Lancer le test. Aucun appel au moment de l’armement.":fixed?"Décroché automatique réservé au contact et au code indiqués. Garder l’écran ouvert.":walking.mode?"La série démarre immédiatement. Chaque appui sur le plan marque votre position. Garder l’écran ouvert.":"Appels directs automatiques au seul contact indiqué. Garder l’écran ouvert.",14,MINT,true));
        EditText peer=option(l,fixed?"E-mail du mobile autorisé":"E-mail de la station",stationTarget,false);
        EditText code=option(l,"Code commun de 6 chiffres","",true);
        EditText cnt=option(l,"Nombre maximal d’appels · 1 à 100",(fixed||onPlan)?"100":walking.mode?"3":"1",true);
        EditText cap=option(l,"Limite totale par appel · 30 à 60 s","60",true);
        EditText gap=(fixed||onPlan)?null:option(l,"Repos entre appels · 5 à 300 s",walking.mode?"5":"10",true);
        TextView info=txt("Comptes dédiés uniquement. Le test remplace le micro par une voix synthétique et conserve le son reçu après détection du signal. Export ZIP manuel. Arrêt après 2 h ou à la sortie de l’écran actif.",13,DIM,false);
        info.setPadding(0,dp(12),0,0);l.addView(info);
        CheckBox send=new CheckBox(this);send.setChecked(true);send.setTextColor(MINT);
        send.setText(R.string.send_mos);l.addView(send);
        l.addView(txt("Les deux comptes échangent des messages privés visibles dans Rainbow avec l’identifiant du test, les notes et la confirmation. Aucun son ni plan envoyé. Activer sur les deux appareils V2.4 ou ultérieure.",13,DIM,false));
        CheckBox consent=new CheckBox(this);consent.setTextColor(FG);consent.setText(R.string.consent_pair);l.addView(consent);
        ScrollView sv=new ScrollView(this);sv.addView(l);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle((onPlan?"Appels sur plan":fixed?"Station":walking.mode?"Appels marche":"Terrain")+" · "+voice.environment().label)
            .setView(sv).setNegativeButton("Annuler",null).setPositiveButton((fixed||onPlan)?"Armer":"Lancer",null).create();
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dlg.show();
        dlg.getButton(-1).setOnClickListener(v->{
            if(!str(peer).matches("[^@ ]+@[^@ ]+")){peer.setError("Adresse du compte distant");return;}
            if(!str(code).matches("[0-9]{6}")){code.setError("Six chiffres identiques sur les deux téléphones");return;}
            if(!consent.isChecked()){toast("Autorisation nécessaire sur les deux terminaux");return;}
            try{
                int n=Integer.parseInt(str(cnt)),limit=Integer.parseInt(str(cap)),pause=onPlan?5:fixed?10:Integer.parseInt(str(gap));
                if(n<1||n>100||limit<30||limit>60||pause<5||pause>300)throw new NumberFormatException();
                File out=new File(survey.root,survey.base);
                if(!out.isDirectory()&&!out.mkdirs()){toast("Vérifier l’espace disponible");return;}
                voice.arm(this,out,fixed,str(peer),str(code),n,limit,pause,send.isChecked());
                if(voice.trial.armed)voice.relay.status=send.isChecked()?"Retour MOS ↑ activé · Rainbow":"Retour automatique désactivé · ZIP";
                if(voice.trial.armed&&onPlan){
                    voice.trial.onPlan=true;stationTarget=str(peer);selectLayer(Plot.DOWN);
                    survey.voiceEvent("Mode plan · un appel par point");
                }
                code.setText("");dlg.dismiss();refresh();
            }catch(NumberFormatException e){toast("Vérifier le nombre, la limite et le repos");}
        });
    }
    void dial(){
        if(bench.run!=null){toast("Terminer le test réseau");return;}
        if(voice.trial.armed||voice.trial.engaged){toast("Désarmer la série avant le test PBX");return;}
        saveFields();
        if(!voice.ready){login();return;}
        if(!survey.running()){toast("Démarrer d’abord une mesure");return;}
        if(!pbx||!voice.environment().pbx()){toast("Activer le poste de test PBX en production");return;}
        int len;
        try{len=Integer.parseInt(seconds);}catch(Exception e){len=0;}
        if(len<10||len>60||target.isEmpty()){toast("Renseigner la cible et une durée de 10 à 60 s");return;}
        int limit=len;
        if(pbx){
            try{if(getSystemService(android.telephony.TelephonyManager.class).isEmergencyNumber(target)){toast("Numéro non autorisé pour un test");return;}}catch(Exception ignored){}
        }
        new AlertDialog.Builder(this).setTitle("Test PBX"+" · "+voice.environment().label).setMessage("Appeler "+target+" pendant "+limit+" s maximum, sonnerie comprise ?\n\nAccès par défaut · "+radio.route+". Garder l’application ouverte.").setPositiveButton("Appeler",(d,w)->voice.dial(true,target,limit)).setNegativeButton("Annuler",null).show();
    }
    private boolean canChangePlan(boolean abandon){
        if(deletionInProgress())return false;
        if((!abandon&&voice.relay.waiting()>0)||!voice.relay.updates.isEmpty()){
            toast("Attendre les retours MOS avant de changer de plan");return false;
        }
        if(reporting||loadingScores||stopPending){toast("Finalisation en cours");return false;}
        if(bench.run!=null){toast("Terminer le test réseau");return false;}
        if(voice.trial.armed||voice.trial.engaged||voice.inCall||voice.attempt){toast("Désarmer avant de changer de plan");return false;}
        if(survey.running()&&(survey.walk.enabled||!survey.points.isEmpty())){
            toast("Terminer le parcours avant de changer de plan");return false;
        }
        return true;
    }
    void pick(){
        if(!survey.running()&&voice.relay.waiting()>0){
            if(!canChangePlan(true))return;
            Survey source=survey;
            new AlertDialog.Builder(this).setTitle("Retours MOS en attente")
                .setMessage("Charger un nouveau plan abandonnera les retours MOS encore en attente. Annuler la sélection de l’image conserve les échanges en cours.")
                .setNegativeButton("Attendre",null)
                .setPositiveButton("Changer de plan",(d,w)->openPlan(source,true)).show();
        }else openPlan(survey,false);
    }
    private void openPlan(Survey source,boolean abandon){
        if(source!=survey||!canChangePlan(abandon))return;
        planSource=source;allowPendingReturns=abandon;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,11);
    }
    void installPlan(Survey source,Bitmap bitmap,boolean abandon){
        if(isDestroyed()||source!=survey||!canChangePlan(abandon)){bitmap.recycle();return;}
        image=bitmap;
        if(!survey.running()){
            survey=new Survey(this);voice.relay.clear();voice.automatic=false;
            voice.walk=null;voice.root=null;
        }
        ui.points.check();
        show(page);
    }
    void selfCheck(){
        if(voice.inCall||voice.attempt||voice.trial.armed||LocalScore.jobs.get()!=0){
            toast("Attendre la fin de la campagne et du calcul");return;
        }
        LocalScore.check(this);refresh();
    }
    void scores(){
        if(deletionInProgress())return;
        File directory=survey.root;
        readHistory(()->LocalScore.sessions(directory),dirs->{
            if(dirs.length==0){toast(LocalScore.jobs.get()>0?"Calcul en cours":"Aucune note locale enregistrée");return;}
            String[] sessions=new String[dirs.length];for(int i=0;i<dirs.length;i++)sessions[i]=dirs[i].getName();
            new AlertDialog.Builder(this).setTitle("ViSQOL · sessions").setItems(sessions,(dlg,w)->
                readHistory(()->LocalScore.history(dirs[w]),text->
                    new AlertDialog.Builder(this).setTitle("MOS-LQO · résultats par sens")
                        .setMessage(text).setPositiveButton("Fermer",null).show())).show();
        });
    }
    private <T> void readHistory(java.util.concurrent.Callable<T> read,java.util.function.Consumer<T> display){
        int request=++historyRequest;
        ReportStore.execute(()->{
            try{
                T result=read.call();
                handler.post(()->{if(currentHistory(request))display.accept(result);});
            }catch(Exception e){handler.post(()->{if(currentHistory(request))toast("Résultats illisibles");});}
        });
    }
    private boolean currentHistory(int request){
        return request==historyRequest&&visible&&!isFinishing()&&!isDestroyed()&&!deletingReports;
    }
    boolean deletionInProgress(){
        if(!deletingReports)return false;
        toast("Suppression des rapports en cours");return true;
    }
    boolean canDeleteReports(){
        if(deletionInProgress())return false;
        if(Survey.recording()||stopPending||bench.run!=null||voice.inCall||voice.attempt||voice.trial.engaged||voice.trial.armed){
            toast("Terminer la mesure et les appels avant de supprimer les rapports");return false;
        }
        if(voice.relay.waiting()>0){
            toast("Attendre les retours MOS avant de supprimer les rapports");return false;
        }
        if(reporting||loadingScores||exporting!=null||ReportStore.busy()||
            TestAudio.current!=null||TestAudio.writes.get()!=0||LocalScore.jobs.get()!=0){
            toast("Attendre la fin du calcul, de l’écriture ou du transfert");return false;
        }
        return true;
    }
    void confirmDeleteReports(){
        if(!canDeleteReports())return;
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle("Supprimer tous les rapports ?")
            .setMessage("Toutes les sessions de ce téléphone seront définitivement supprimées, y compris les PDF, les mesures CSV, les notes ViSQOL et les enregistrements audio associés.\n\nLes fichiers déjà exportés, les réglages et les accès Rainbow seront conservés.")
            .setNegativeButton("Annuler",null)
            .setPositiveButton("Tout supprimer",(d,w)->deleteReports()).show();
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(RED);
    }
    private void deleteReports(){
        // A call or a late score may have arrived while the confirmation was open.
        if(!canDeleteReports())return;
        deletingReports=true;
        historyRequest++;
        File directory=survey.root;
        voice.relay.clear();voice.automatic=false;
        refresh();
        ReportStore.execute(()->{
            ReportStore.Result result=ReportStore.deleteAll(directory);
            handler.post(()->afterDeletion(result));
        });
    }
    private void afterDeletion(ReportStore.Result result){
        deletingReports=false;
        boolean changed=result==ReportStore.Result.DELETED||result==ReportStore.Result.INCOMPLETE;
        if(changed){LocalScore.status=LocalScore.IDLE;LocalScore.detail=TestAudio.last="";}
        if(isDestroyed())return;
        if(changed){
            survey=new Survey(this);ui.points.check();lastEcho=lastError="";
            voice.walk=null;voice.root=null;
            if(!voice.inCall&&!voice.attempt)voice.reset();
            voice.trial.total=voice.trial.dialed=0;voice.trial.key="";
            show(page);keep();
        }else refresh();
        switch(result){
            case DELETED -> toast("Tous les rapports locaux ont été supprimés");
            case EMPTY -> toast("Aucun rapport à supprimer");
            case UNAVAILABLE -> toast("Stockage inaccessible · suppression impossible");
            case INCOMPLETE -> new AlertDialog.Builder(this).setTitle("Suppression incomplète")
                .setMessage("Certains fichiers sont encore sur ce téléphone. Réessayez de supprimer les rapports.")
                .setPositiveButton("Fermer",null).show();
        }
    }
    SwitchCompat heatSwitch(){
        SwitchCompat control=new SwitchCompat(this);
        control.setText(R.string.heat_map);
        control.setTextColor(FG);
        control.setTextSize(14);
        control.setMinHeight(dp(44));
        control.setChecked(prefs.getBoolean(HeatMap.PREFERENCE,false));
        return control;
    }
    void choose(String ext){
        if(deletionInProgress())return;
        if(exporting!=null){toast("Export en cours");return;}
        if(loadingScores){toast("Import en cours");return;}
        if(ext.equals("zip")&&LocalScore.jobs.get()>0){toast("Calcul ViSQOL en cours · attendre le résultat");return;}
        if(survey.running()){toast("Arrêter la mesure avant l’export");return;}
        if((reporting||TestAudio.writes.get()>0)&&!ext.equals("csv")){toast("Génération du PDF en cours");return;}
        boolean bundle=ext.equals("zip");
        File[] list=survey.root.listFiles((d,n)->n.endsWith(bundle?".csv":"."+ext));
        if(list==null||list.length==0){toast("Aucun fichier disponible");return;}
        Arrays.sort(list,(x,y)->y.getName().compareTo(x.getName()));
        String[] names=new String[list.length];for(int i=0;i<list.length;i++)names[i]=list[i].getName();
        new AlertDialog.Builder(this).setTitle("Sessions · plus récente en haut").setItems(names,(d,w)->{
            File target=bundle?new File(survey.root,names[w].replace(".csv",".zip")):list[w];
            if(ext.equals("csv")){createExport(target,null);return;}
            File pdf=bundle?new File(survey.root,names[w].replace(".csv",".pdf")):target;
            try{
                List<String> maps=RasterPdf.maps(pdf);
                if(maps.isEmpty()){createExport(target,null);return;}
                boolean[] checked=new boolean[maps.size()];
                String[] labels=new String[maps.size()];
                for(int j=0;j<maps.size();j++){
                    ReportMap layer=ReportMap.valueOf(maps.get(j));
                    labels[j]=layer.title;
                    checked[j]=layer.defaultSelection||maps.size()==1;
                }
                AlertDialog.Builder options=new AlertDialog.Builder(this);
                boolean available=RasterPdf.hasHeat(pdf,maps);
                SwitchCompat heat=heatSwitch();
                if(available){
                    LinearLayout title=col();
                    title.setPadding(dp(22),dp(17),dp(22),0);
                    title.addView(txt("Cartes à inclure dans le PDF",19,FG,true));
                    title.addView(heat);
                    title.addView(txt("Estimation autour des points de mesure. Le bilan de mobilité reste inchangé.",13,DIM,false));
                    options.setCustomTitle(title);
                }else options.setTitle("Cartes à inclure dans le PDF");
                Runnable updateStyle=()->{
                    boolean enabled=false;
                    for(int j=0;j<checked.length;j++)if(checked[j]&&ReportMap.valueOf(maps.get(j)).supportsHeat())enabled=true;
                    heat.setEnabled(available&&enabled);
                };
                updateStyle.run();
                options.setMultiChoiceItems(labels,checked,(dialog,index,on)->{
                        checked[index]=on;updateStyle.run();
                    })
                    .setNegativeButton("Annuler",null)
                    .setPositiveButton("Continuer",(dialog,button)->{
                        Set<String> selected=new HashSet<>();
                        for(int j=0;j<checked.length;j++)if(checked[j])selected.add(maps.get(j));
                        createExport(target,selected,heat.isEnabled()&&heat.isChecked());
                    }).show();
            }catch(IOException|IllegalArgumentException e){toast("Impossible de lire la liste des cartes");}
        }).show();
    }
    void createExport(File target,Set<String> maps){
        createExport(target,maps,false);
    }
    void createExport(File target,Set<String> maps,boolean heat){
        exporting=target;
        exportMaps=maps;
        exportHeat=heat;
        String name=target.getName();
        String mime=name.endsWith(".zip")?"application/zip":name.endsWith(".pdf")?"application/pdf":"text/csv";
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime)
            .putExtra(Intent.EXTRA_TITLE,name).addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent,12);
    }
    public void onActivityResult(int req,int result,Intent i){
        super.onActivityResult(req,result,i);
        if(result!=RESULT_OK||i==null||i.getData()==null||deletingReports){
            if(req==12){exporting=null;exportMaps=null;exportHeat=false;}
            if(req==11){planSource=null;allowPendingReturns=false;}
            return;
        }
        Uri uri=i.getData();
        if(req==14){
            Survey original=survey;
            if(original.running()||loadingScores||reporting)return;
            Set<String> ids=new HashSet<>(original.walk.calls.keySet());for(SitePoint a:original.sites)ids.add(a.key);
            loadingScores=true;
            ReportStore.execute(()->{
                try{
                    Map<String,double[]> data=SitePoint.station(getContentResolver().openInputStream(uri),ids);
                    handler.post(()->{
                        loadingScores=false;
                        if(isDestroyed()||original!=survey)return;
                        if(data.isEmpty()){toast("Aucun MOS montant correspondant dans ce ZIP");return;}
                        List<Runnable> changes=original.applyStation(data);
                        if(changes.isEmpty()){toast("Aucune note supplémentaire à importer");return;}
                        report(original,true,changes);
                    });
                }catch(Exception e){handler.post(()->{loadingScores=false;toast("Impossible de lire le ZIP de la station");});}
            });
        }else if(req==11){
            Survey source=planSource;
            boolean abandon=allowPendingReturns;
            planSource=null;allowPendingReturns=false;
            if(source!=survey||!canChangePlan(abandon))return;
            new Thread(()->{
                try{
                    Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        decoder.setTargetSampleSize(Math.max(1,(Math.max(w,h)+2047)/2048));});
                    handler.post(()->installPlan(source,bitmap,abandon));
                }catch(Exception|OutOfMemoryError x){handler.post(()->toast("Image illisible"));}
            }).start();
        }else if(req==12&&exporting!=null){
            File src=exporting;
            Set<String> selected=exportMaps;
            boolean heat=exportHeat;
            exportMaps=null;exportHeat=false;
            ReportStore.execute(()->{
                boolean success;
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(src.getName().endsWith(".zip"))bundle(src,out,selected,heat);
                    else if(src.getName().endsWith(".pdf"))RasterPdf.export(src,out,selected,heat);
                    else transfer(src,out);
                    success=true;
                }catch(Exception e){success=false;}
                String message=success?"Fichier exporté":"Échec de l’export";
                handler.post(()->{exporting=null;if(!isDestroyed())toast(message);});
            });
        }
    }
    static void transfer(File src,OutputStream out)throws IOException{
        try(InputStream in=new FileInputStream(src)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
    }
    static void bundle(File src,OutputStream out)throws IOException{
        bundle(src,out,null);
    }
    static void bundle(File src,OutputStream out,Set<String> maps)throws IOException{
        bundle(src,out,maps,false);
    }
    static void bundle(File src,OutputStream out,Set<String> maps,boolean heat)throws IOException{
        String base=src.getName().replace(".zip","");
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){
            for(String suffix:new String[]{".csv",".pdf"}){
                File f=new File(src.getParentFile(),base+suffix);
                if(!f.isFile())continue;
                zip.putNextEntry(new ZipEntry(f.getName()));
                if(suffix.equals(".pdf"))RasterPdf.export(f,zip,maps,heat);
                else transfer(f,zip);
                zip.closeEntry();
            }
            File session=new File(src.getParentFile(),base);
            File published=RasterPdf.tables(session);
            List<String> tables=new ArrayList<>(Arrays.asList("points.csv","cellules.csv","reseau.csv","ping.csv"));
            if(published.equals(session))LocalScore.export(session,zip);
            else tables.add(0,"visqol.csv");
            tables.addAll(Arrays.asList(Walk.TABLES));
            for(String file:tables){
                File table=new File(published,file);
                if(table.isFile()){zip.putNextEntry(new ZipEntry(file));transfer(table,zip);zip.closeEntry();}
            }
            File[] clips=new File(src.getParentFile(),base).listFiles((d,n)->n.matches("[a-f0-9]{12}_(mont|desc)[.]wav"));
            if(clips!=null)for(File f:clips){zip.putNextEntry(new ZipEntry(f.getName()));transfer(f,zip);zip.closeEntry();}
        }
    }
    void keep(){
        if(survey.running()||voice.inCall||voice.relay.waiting()>0)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    String lastEcho="";
    void logEcho(){
        Trial t=voice.trial;
        if(!survey.running()||!t.echo||t.engaged||t.key.isEmpty()||t.key.equals(lastEcho)||LocalScore.jobs.get()!=0)return;
        if(!new File(survey.directory(),t.key+"_echo.scores").isFile())return;
        EchoMetrics m=new EchoMetrics();m.echo=true;m.read(survey.directory(),t.key);
        lastEcho=t.key;survey.voiceEvent("Écho "+t.key+" · ViSQOL aller-retour "+val(m.round)+" · "+m.reason);
    }
    final Runnable tick=new Runnable(){
        public void run(){
            if(!visible&&!survey.running()&&!voice.inCall&&!voice.attempt)return;
            radio.read();voice.foreground=visible;voice.measuring=survey.running();voice.tick();survey.sample(radio,voice,fix);bench.tick();
            applyReceived();logEcho();
            // A failed CSV write closes the writer before sample() can settle the last point.
            if(!survey.running()&&bench.run!=null)bench.stop();
            if(stopPending&&!voice.trial.engaged&&LocalScore.jobs.get()==0){
                if(!survey.running())survey.settle(voice,radio,true);
                if(survey.pending==null)stopSurvey();
            }
            if(!survey.error.equals(lastError)){lastError=survey.error;if(!lastError.isEmpty())toast(lastError);}
            if(visible){refresh();keep();}
            handler.postDelayed(this,500);
        }
    };
    public void onResume(){super.onResume();if(survey.walk.enabled&&survey.running())survey.walk.cutoff=Voice.now();visible=true;voice.foreground=true;handler.removeCallbacks(tick);if(page==0)show(0);handler.post(tick);}
    public void onPause(){if(survey.walk.enabled&&survey.running()){survey.walk.gap();survey.walk.cutoff=Long.MAX_VALUE;}bench.stop();saveFields();visible=false;if(survey.pending!=null&&voice.trial.engaged)survey.pending.interrupted=true;voice.unattended();super.onPause();}
    public void onStop(){if(survey.running())survey.event("Application en arrière-plan · mesures susceptibles d’être limitées");super.onStop();}
    private boolean handleBack(){
        if(page==2&&!walking.mode&&ui.points.back())return true;
        int home=homePage();
        if(page!=home)show(home);
        else if(survey.running()||voice.inCall||voice.attempt)toast("Terminer la mesure et l’appel avant de quitter");
        else return false;
        return true;
    }
    public void onDestroy(){bench.stop();bench.pool.shutdownNow();handler.removeCallbacks(tick);voice.destroy();if(lm!=null)lm.removeUpdates(locations);survey.finish();super.onDestroy();}
}
