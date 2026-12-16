package fr.weaccess.terrain;
import android.app.*;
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

public class MainActivity extends Activity {
    static final int BG=0xff0b1725,CARD=0xff14283b,DARK=0xff102236,SOFT=0xff203b50,FG=0xfff3f8fc,
        MINT=0xff57e5bb,DIM=0xffa4bed1,ORANGE=0xffffbd72,RED=0xffff8782;
    final Handler handler=new Handler(Looper.getMainLooper());
    final HashMap<String,TextView> fields=new HashMap<>();
    Bench bench;
    WalkUi walking;
    final String[] tabs={"Radio","Voix","Plan","Journal","Réseau"};
    final TextView[] nav=new TextView[5];
    int page;
    boolean visible,reporting,stopPending,loadingScores;
    TextView planArm;
    int layer=Plot.DOWN;
    final TextView[] layers=new TextView[6];
    void selectLayer(int which){
        layer=which;
        if(plan==null)return;
        plan.layer=which;
        for(int i=0;i<layers.length;i++)if(layers[i]!=null){
            layers[i].setBackground(bg(i==layer?MINT:SOFT,10));
            layers[i].setTextColor(i==layer?BG:FG);
        }
        plan.invalidate();
    }
    void applyReceived(){
        if(reporting||loadingScores)return;
        boolean changed=false;
        ScoreRelay.Job j;
        while((j=voice.relay.updates.poll())!=null){
            if(!survey.directory().equals(j.dir))continue;
            if(survey.walk.enabled&&survey.walk.apply(j.key,j.notes))changed=true;
            for(SitePoint a:survey.sites)if(a.key.equals(j.key)){
                if(a.apply(j.notes,"Rainbow"))changed=true;
                break;
            }
        }
        if(changed&&!survey.running()&&survey.file!=null)report(survey,false);
    }
    Radio radio;Survey survey;Voice voice;Plot chart,plan;
    Bitmap image;
    LinearLayout root,body,box;
    TextView toggle,mark,status,clock,last;
    ScrollView scroll;
    EditText label,number,duration;
    Switch gps,via;
    TextView sandboxTab,productionTab;
    SharedPreferences prefs;
    LocationManager lm;Location fix;
    File exporting;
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
        prefs=getSharedPreferences("terrain",MODE_PRIVATE);
        survey=new Survey(this);radio=new Radio(this);voice=new Voice(this::event);bench=new Bench(this);walking=new WalkUi(this);
        lm=getSystemService(LocationManager.class);
        root=col();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        LinearLayout row=row();row.setPadding(dp(16),dp(10),dp(16),dp(8));row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=txt("weaccess",22,FG,true);row.addView(title);
        TextView tag=txt("   TERRAIN",11,MINT,true);tag.setLetterSpacing(0.13f);row.addView(tag,flex());
        clock=txt("00:00:00",15,FG,true);clock.setTypeface(Typeface.MONOSPACE);row.addView(clock);root.addView(row);
        status=txt("",12,DIM,false);status.setPadding(dp(16),dp(2),dp(16),dp(10));root.addView(status);
        LinearLayout bar=row();bar.setPadding(dp(12),0,dp(12),dp(4));root.addView(bar);
        for(int i:new int[]{0,1,4,2,3}){
            int n=i;nav[i]=button(tabs[i],()->show(n),SOFT);nav[i].setTextSize(12);nav[i].setPadding(0,0,0,0);bar.addView(nav[i],equal(42));
        }
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setPadding(dp(14),dp(6),dp(14),dp(10));body=col();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        last=txt("Prêt pour une mesure",12,DIM,false);last.setMaxLines(2);last.setEllipsize(TextUtils.TruncateAt.END);last.setPadding(dp(16),dp(6),dp(16),dp(6));root.addView(last);
        LinearLayout buttons=row();buttons.setPadding(dp(12),dp(4),dp(12),dp(12));root.addView(buttons);
        toggle=button("Démarrer",this::startStop,MINT);mark=button("Signaler",this::incident,SOFT);
        buttons.addView(toggle,equal(50));buttons.addView(mark,equal(50));
        setContentView(root);show(0);
    }
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
    LinearLayout.LayoutParams equal(int h){var p=new LinearLayout.LayoutParams(0,dp(h),1);p.setMargins(dp(3),0,dp(3),0);return p;}
    GradientDrawable bg(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
    TextView txt(String s,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(true);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;
    }
    TextView button(String s,Runnable action,int c){
        TextView t=txt(s,14,c==MINT||c==RED?BG:FG,true);t.setGravity(Gravity.CENTER);t.setBackground(bg(c,12));t.setMinHeight(dp(45));t.setPadding(dp(5),dp(5),dp(5),dp(5));
        t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
    }
    void add(View t,int margin){var p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);box.addView(t,p);}
    void card(String title){
        box=col();box.setBackground(bg(CARD,17));box.setPadding(dp(15),dp(13),dp(15),dp(14));
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);body.addView(box,lp);
        TextView header=txt(title.toUpperCase(Locale.FRANCE),11,MINT,true);header.setLetterSpacing(0.095f);add(header,0);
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
    boolean microphone(){return checkSelfPermission("android.permission.RECORD_AUDIO")==0;}
    void permissions(boolean audio){
        ArrayList<String> ask=new ArrayList<>();
        if(!fine()){ask.add("android.permission.ACCESS_COARSE_LOCATION");ask.add("android.permission.ACCESS_FINE_LOCATION");}
        if(checkSelfPermission("android.permission.READ_PHONE_STATE")!=0)ask.add("android.permission.READ_PHONE_STATE");
        if(audio&&!microphone())ask.add("android.permission.RECORD_AUDIO");
        if(audio&&Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0)ask.add("android.permission.BLUETOOTH_CONNECT");
        if(ask.isEmpty()){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));return;}
        requestPermissions(ask.toArray(new String[0]),7);
    }
    public void onRequestPermissionsResult(int req,String[] ps,int[] res){
        super.onRequestPermissionsResult(req,ps,res);if(req==7){
            if(!fine())toast("Pour la radio, autoriser la position précise dans les paramètres.");
            boolean resumeCall=wantCall;wantCall=false;
            if(resumeCall){
                if(microphone()&&checkSelfPermission("android.permission.READ_PHONE_STATE")==0)login();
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
        saveFields();label=number=duration=null;gps=null;page=n;body.removeAllViews();fields.clear();plan=chart=null;
        for(int i=0;i<nav.length;i++){nav[i].setBackground(bg(i==page?SOFT:BG,10));nav[i].setTextColor(i==page?MINT:DIM);}
        switch(n){
        case 4:bench.screen();break;
        case 0:
            card("Cellule de service");field("cell",23,FG);field("network",12,DIM);
            metric("RSRP · dBm","rsrp","RSRQ · dB","rsrq","RSSNR · dB","snr");
            metric("RSSI · dBm","rssi","CQI","cqi","Timing Adv.","ta");
            chart=new Plot(this,false);chart.data=survey;box.addView(chart,new LinearLayout.LayoutParams(-1,dp(122)));
            field("age",12,DIM);metric("EARFCN","earfcn","TAC","tac","ECI","eci");
            if(!fine())add(button("Autoriser les mesures LTE",()->permissions(false),MINT),10);
            card("Parcours");label=input("Site et zone",survey.running()?survey.name:name(),false);label.setEnabled(!survey.running());add(label,9);
            gps=new Switch(this);gps.setText("Joindre le GPS extérieur");gps.setTextColor(FG);gps.setTextSize(14);gps.setChecked(prefs.getBoolean("gps",false));gps.setOnCheckedChangeListener((w,b)->{prefs.edit().putBoolean("gps",b).apply();gpsUpdate();});add(gps,12);field("gps",12,DIM);
            metric("Transitions","changes","RSRP ≥ −105","cover");
            text("Le graphique couvre environ 60 s. Une transition de cellule reste à confirmer dans les traces eNodeB.");
            card("Cellules voisines");field("near",13,FG);text("PCI / EARFCN / RSRP · selon le modem");
            pair("Autorisations",()->permissions(false),"Localisation",()->startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));break;
        case 1:
            card("Rainbow  •  SDK 2.83.0");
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
            card("Écho ALE  /  Un téléphone");
            pair("Test autonome",()->echoSetup(false),"Arrêter",()->{voice.abort();refresh();});
            field("echoResult",15,MINT);
            text("MOS réseau estimé et ViSQOL aller-retour expérimental. Accès selon le compte. Pour un point, utiliser Plan.");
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
            via=new Switch(this);via.setTextColor(FG);via.setTextSize(15);via.setChecked(pbx);via.setEnabled(!sandbox);
            via.setText(sandbox?"PBX indisponible en Sandbox":"Poste à réponse automatique");add(via,10);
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
            card("Recette sur plan");field("planTitle",16,FG);
            walking.switcher();if(walking.mode){walking.screen();break;}
            LinearLayout actions=row();
            actions.addView(button(image==null?"Importer un plan":"Changer de plan",this::pick,SOFT),equal(49));
            planArm=button("Appels sur plan",this::togglePlan,MINT);actions.addView(planArm,equal(49));add(actions,9);
            field("mode",13,MINT);
            if(bench.auto())field("planNet",13,ORANGE);
            plan=new Plot(this,true);plan.data=survey;plan.image=image;plan.tap=this::tapPlan;
            if(image!=null){
                LinearLayout modes=row();
                String[] choices={"MOS ↓","MOS ↑","Min","RSRP","ALE estimé","ViSQOL A/R"};
                for(int i=0;i<choices.length;i++){
                    if(i==4){add(modes,9);modes=row();}
                    int k=i;
                    TextView b=button(choices[i],()->{selectLayer(k);refresh();},SOFT);
                    b.setTextSize(13);layers[i]=b;modes.addView(b,equal(42));
                }
                add(modes,9);selectLayer(layer);
                field("legend",12,DIM);
            }
            box.addView(plan,new LinearLayout.LayoutParams(-1,dp(image==null?220:295)));
            field("points",14,FG);
            if(image!=null){
                field("relay",13,MINT);
                pair("Détail des points",this::pointDetails,"Recentrer",()->plan.resetZoom());
                if(bench.auto())text("Un appui lance le test réseau. Avec la voix armée, rester sur place après l’appel jusqu’à la fin du débit.");
                else text("Pincer pour zoomer. Rester au même endroit jusqu’au raccrochage. Hors mode appel, un toucher pose un repère radio.");
            }else text("Importer une image JPG ou PNG puis démarrer la mesure. Choisir ensuite Écho ALE ou Station appairée.");
            card("Dernier emplacement");field("mapResults",14,FG);
            field("counts",13,DIM);if(bench.auto()||!survey.net.runs.isEmpty())field("netLast",14,FG);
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
            add(button("Exporter ZIP · audio des appels appairés",()->choose("zip"),MINT),12);
            pair("Exporter CSV",()->choose("csv"),"Exporter PDF",()->choose("pdf"));text("Les sessions restent sur ce téléphone. Arrêter la mesure pour créer le PDF et exporter le CSV complet.");
            card("Journal • 80 dernières entrées");field("events",13,FG);
            card("À propos");text("Weaccess Terrain • V"+BuildConfig.VERSION_NAME+" • Mesures en premier plan. Pas d’accès aux statistiques du client Rainbow officiel. Les colonnes vides indiquent une donnée indisponible.");break;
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
        status.setText(t+"    /    "+net+"    /    "+(v.inCall?v.state:r.status));
        status.setTextColor(v.incoming?ORANGE:run?MINT:DIM);
        toggle.setText(run?"Arrêter":"Démarrer");toggle.setBackground(bg(run?RED:MINT,12));
        mark.setAlpha(run?1f:0.6f);
        last.setText(!s.error.isEmpty()?s.error:s.logs.isEmpty()?"Mesure en premier plan · écran actif":s.logs.get(0));
        set("relay",v.relay.status+(v.relay.waiting()>0?"  ·  "+v.relay.waiting()+" en attente":""));
        set("counts",s.mapSummary());
        bench.refresh();walking.refresh();
        set("local",LocalScore.status);set("extraits",LocalScore.detail);
        set("diagnostic",LocalScore.diagnostic.isEmpty()?"Autotest hors ligne · deux extraits synthétiques":LocalScore.diagnostic);
        set("changes",""+s.changes);set("count",""+s.fresh);
        if(page==0){
            set("cell",r.pci.isEmpty()?r.status:"PCI "+r.pci+"   ·   "+r.band);
            set("network","PLMN "+val(r.plmn)+"    /    SIM données "+(r.dataId<0?"—":r.dataId));
            set("rsrp",val(r.rsrp));set("rsrq",val(r.rsrq));set("snr",val(r.snr));
            fields.get("rsrp").setTextColor(Plot.signal(r.rsrp.isEmpty()||r.age()>5000?0:Integer.parseInt(r.rsrp)));
            set("rssi",val(r.rssi));set("cqi",val(r.cqi));set("ta",val(r.ta));
            set("earfcn",val(r.freq));set("tac",val(r.tac));set("eci",val(r.ci));set("near",r.neighbors.isEmpty()?"Aucune voisine publiée":r.neighbors);
            set("age",r.age()<0?"Activer la localisation et la position précise":"Âge du relevé  "+Voice.num(r.age()/1000d,1)+" s"+(r.age()>5000?"   •   Ancien":""));
            set("cover",s.coverage());chart.invalidate();
            set("gps",fix==null?(gps.isChecked()?(run?"Recherche GPS…":"GPS au démarrage"):"Position non enregistrée"):Voice.num(fix.getLatitude(),5)+"    "+Voice.num(fix.getLongitude(),5)+"   ± "+Math.round(fix.getAccuracy())+" m");
        }else if(page==1){
            set("series",v.trial.info());
            set("echoResult",v.trial.echo?v.trial.info()+"\nMOS réseau "+val(v.mos)+" · "+LocalScore.status:"Disponible après connexion et démarrage de la mesure");
            set("pilot",TestAudio.last.isEmpty()?"Limite de 60 s · sonnerie comprise":TestAudio.last);
            set("connection",v.account);set("call",v.state+"  "+(v.inCall?v.path:"")+(v.activeAt>0?"  "+Survey.fmt(Voice.now()-v.activeAt):"")+v.countdown());
            set("scope",v.active?"Appel en cours":v.sdkCount>0||v.lastRaw>0?"Dernier appel mesuré":"Aucune mesure WebRTC");
            set("mos",val(v.mos));set("quality",val(v.quality));set("rtt",val(v.rtt));set("buf",val(v.buffer));set("codec",val(v.codec));
            set("rawRtt",val(v.rawRtt));set("jitter",val(v.jitter));set("plc",val(v.deltaConceal));set("loss",val(v.pctLost));set("rx",val(v.received));set("lost",val(v.lost));set("discard",val(v.discard));
            set("cuts",val(v.cuts));set("gap",val(v.gapMs));
            set("fresh",!v.warning.isEmpty()?v.warning:v.lastRaw==0?"En attente de statistiques RTP":"Dernière mesure RTP il y a "+Voice.num((Voice.now()-v.lastRaw)/1000d,1)+" s");
        }else if(page==2){
            set("planTitle",s.name.isEmpty()?name():s.name);
            if(walking.mode)return;
            boolean map=v.trial.onPlan&&v.trial.armed;
            planArm.setText(map?"Désarmer":"Appels sur plan");
            planArm.setBackground(bg(map?RED:MINT,12));
            long wait=Math.max(0,(v.trial.next-Voice.now()+999)/1000);
            String mode=s.pending!=null?"P"+s.pending.number+" · "+(s.pending.finished?"Calcul ViSQOL…":v.state+v.countdown()):
                map?(wait>0?"Repos · "+wait+" s":"Touchez un point pour appeler · "+v.trial.limit+" s max"):
                !run?"Appuyer sur Démarrer":v.trial.armed?"Série en cours · voir Voix":"Repères radio · appels désarmés";
            if(bench.run!=null&&!bench.queued)mode="Rester sur place · test réseau";
            else if(run&&bench.auto()&&!map&&!v.trial.armed&&s.pending==null)mode="Touchez un point pour tester le réseau";
            set("mode",mode);
            set("points",s.points.size()+" repères   ·   PCI "+val(r.pci)+"   ·   "+val(r.rsrp)+" dBm");
            String title=layer==Plot.ALE?"MOS réseau estimé":layer==Plot.ECHO?"ViSQOL aller-retour":layer==Plot.DOWN?"Descendant":layer==Plot.UP?"Montant":layer==Plot.MIN?"Minimum des deux sens":"RSRP";
            set("legend",layer!=Plot.RSRP?title+"    •    Vert ≥ 4    Orange ≥ 3,5    Rouge < 3,5"+(layer==Plot.MIN?"\nGris si un sens manque":""):
                "RSRP   Vert ≥ −95   ·   Orange ≥ −105   ·   Rouge < −105 dBm");
            SitePoint recent=s.sites.isEmpty()?null:s.sites.get(s.sites.size()-1);
            set("mapResults",recent==null?(s.points.isEmpty()?"Aucun essai":"Dernier repère · P"+s.points.size()):recent.summary());
            plan.invalidate();
        }else{
            set("planStats",loadingScores?"Lecture du ZIP…":s.mapSummary());
            set("res",s.name.isEmpty()?"Aucune session":s.name);set("incidents",""+s.markers);
            set("summary","RSRP ≥ −105 dBm    "+s.coverage()+"     /     MOS ALE    "+val(Voice.num(s.lastScore,2))+(reporting?"\nGénération du PDF…":""));
            set("events",s.logs.isEmpty()?"Aucun événement":String.join("\n\n",s.logs));
        }
    }
    void event(String msg){survey.event(msg);if(!survey.running())toast(msg);}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void startStop(){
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
            if(!fine()&&page!=1&&page!=4){permissions(false);toast("Puis appuyer sur Démarrer");return;}
            try{
                voice.relay.clear();voice.automatic=false;survey=new Survey(this);survey.begin(name());if(walking.mode)walking.enable();voice.measuring=true;survey.event("Serveur sélectionné · "+voice.environment().label);gpsUpdate();radio.read();survey.sample(radio,voice,fix);show(page);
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
    void report(Survey s,boolean navigate){
        reporting=true;Bitmap snapshot=image;
        new Thread(()->{
            try{s.pdf(snapshot);if(s.error.startsWith("Échec du PDF"))s.error="";}catch(Exception|OutOfMemoryError e){android.util.Log.e("Terrain","Rapport PDF",e);File dest=new File(s.root,s.base+".pdf");new File(s.root,s.base+".pdf.part").delete();s.error=dest.exists()?"Échec du PDF · ancien rapport conservé":"Échec du PDF · vérifier le CSV";}
            handler.post(()->{reporting=false;if(!isDestroyed()){applyReceived();refresh();}});
        },"rapport").start();
        if(navigate)show(3);
    }
    void incident(){
        if(!survey.running()){toast("Démarrer une mesure pour signaler un défaut");return;}
        String[] items={"Audio haché entendu sur le mobile","Audio haché au poste distant","Silence sur le mobile","Silence au poste distant","Appel coupé","Perte de couverture","Retour en couverture","Note libre"};
        new AlertDialog.Builder(this).setTitle("Marquer un événement").setItems(items,(d,k)->{
            if(k==7){EditText note=input("Décrire le défaut","",false);new AlertDialog.Builder(this).setTitle("Note terrain").setView(note).setPositiveButton("Ajouter",(dlg,w)->{if(!str(note).isEmpty())flag(str(note));}).show();}
            else flag(items[k]);
        }).show();
    }
    void flag(String s){if(survey.running()){survey.markers++;event("Signalé · "+s);refresh();}}
    void gpsUpdate(){
        if(lm==null)return;
        try{lm.removeUpdates(locations);fix=null;
            if(survey.running()&&fine()&&prefs.getBoolean("gps",false))lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,locations);
        }catch(Exception e){toast("GPS indisponible");}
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
        if(!microphone()||checkSelfPermission("android.permission.READ_PHONE_STATE")!=0||(Build.VERSION.SDK_INT>=31&&!prefs.getBoolean("askedBluetooth",false)&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0)){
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
        remember.setTextColor(FG);remember.setText("Mémoriser sur cet appareil · stockage chiffré");remember.setChecked(true);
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
            survey.point(x,y,radio);
            survey.walk.mark(Voice.now(),survey.points.get(survey.points.size()-1),radio.reading(),survey.walk.media(voice));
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
            if(survey.sites.isEmpty()&&layer==Plot.RSRP)selectLayer(Plot.DOWN);
            SitePoint a=survey.markCall(x,y,radio,key);a.metrics.echo=voice.trial.echo;
            if(bench.auto())bench.start(a.number,key,a.pin,true);
            if(!voice.place(key)){a.end(Voice.now(),false);a.state="Échec du lancement";survey.settle(voice,radio,false);}
            else survey.sample(radio,voice,fix);
        }else if(!voice.trial.armed){
            survey.point(x,y,radio);
            if(survey.sites.isEmpty())selectLayer(Plot.RSRP);
            if(bench.auto())bench.start(survey.points.size(),Trial.id(),survey.points.get(survey.points.size()-1),false);
        }
        else{toast("Arrêter la série dans Voix avant de tester sur le plan");return;}
        plan.invalidate();refresh();
    }
    void pointDetails(){
        if(survey.sites.isEmpty()){if(!survey.net.runs.isEmpty())bench.details();else toast("Aucun appel sur plan");return;}
        SitePoint[] list=survey.sites.toArray(new SitePoint[0]);String[] names=new String[list.length];
        for(int i=0;i<list.length;i++)names[i]=list[i].summary();
        new AlertDialog.Builder(this).setTitle("Points du parcours").setItems(names,(d,i)->{
            SitePoint a=list[i];
            StringBuilder details=new StringBuilder("Essai "+a.key+" · "+a.when+"\n"+a.summary()+"\n"+a.state+"   ·   "+a.route());
            details.append("\nPhrases ↓ "+SitePoint.count(a.down)+"/3    ↑ "+SitePoint.count(a.up)+"/3");
            if(!a.source.isEmpty())details.append("\nRetour montant · "+a.source);
            for(BenchLog.Run t:survey.net.runs)if(t.id.equals(a.key))details.append("\n\nRéseau · "+t.summary());
            if(!a.chain().isEmpty())details.append("\nSuccession PCI   "+a.chain());
            if(a.serving.isEmpty()&&a.main()!=null)details.append("\n\nAu toucher · "+a.main().levels());
            for(SitePoint.Cell cell:a.serving.values())details.append("\n\nServante · "+cell.first.label()+" · ECI "+val(cell.first.eci)+"\n"+cell.levels()+"\nRSRP min "+val(cell.min())+" dBm · "+cell.count+" relevés");
            for(SitePoint.Cell cell:a.neighbors())details.append("\n\nVoisine · "+cell.first.label()+"\n"+cell.levels());
            new AlertDialog.Builder(this).setTitle("Point "+a.number).setMessage(details.toString()).setPositiveButton("Fermer",null).show();
        }).show();
    }
    void importStation(){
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
        l.addView(txt((planMode?"Un appel par point touché.":"La série démarre immédiatement.")+
            " Audio seul, 20 s maximum par appel. Écran actif requis. Le serveur peut refuser l’écho.",14,MINT,true));
        EditText count=option(l,"Nombre maximal d’appels · 1 à 100",planMode?"100":walking.mode?"3":"1",true);
        EditText gap=option(l,"Repos entre appels · 5 à 300 s","5",true);
        l.addView(txt("Compte de test uniquement. Une phrase synthétique remplace le micro. Analyse du retour en mémoire, sans fichier audio. Le MOS réseau reste distinct de ViSQOL aller-retour.",14,FG,false));
        CheckBox consent=new CheckBox(this);consent.setTextColor(FG);
        consent.setText("J’autorise le test audio sur ce serveur.");l.addView(consent);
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
        l.addView(txt(onPlan?"Chaque toucher sur le plan lancera un seul appel direct. Aucun appel au moment de l’armement.":fixed?"Décroché automatique réservé au contact et au code indiqués. Garder l’écran ouvert.":walking.mode?"La série démarre immédiatement. Chaque appui sur le plan marque votre position. Garder l’écran ouvert.":"Appels directs automatiques au seul contact indiqué. Garder l’écran ouvert.",14,MINT,true));
        EditText peer=option(l,fixed?"E-mail du mobile autorisé":"E-mail de la station",stationTarget,false);
        EditText code=option(l,"Code commun de 6 chiffres","",true);
        EditText cnt=option(l,"Nombre maximal d’appels · 1 à 100",(fixed||onPlan)?"100":walking.mode?"3":"1",true);
        EditText cap=option(l,"Limite totale par appel · 30 à 60 s","60",true);
        EditText gap=(fixed||onPlan)?null:option(l,"Repos entre appels · 5 à 300 s",walking.mode?"5":"10",true);
        TextView info=txt("Comptes dédiés uniquement. Le test remplace le micro par une voix synthétique et conserve le son reçu après détection du signal. Export ZIP manuel. Arrêt après 2 h ou à la sortie de l’écran actif.",13,DIM,false);
        info.setPadding(0,dp(12),0,0);l.addView(info);
        CheckBox send=new CheckBox(this);send.setChecked(true);send.setTextColor(MINT);
        send.setText("Retour automatique du MOS ↑ via Rainbow");l.addView(send);
        l.addView(txt("Les deux comptes échangent des messages privés visibles dans Rainbow avec l’identifiant du test, les notes et la confirmation. Aucun son ni plan envoyé. Activer sur les deux appareils V2.4 ou ultérieure.",13,DIM,false));
        CheckBox consent=new CheckBox(this);consent.setTextColor(FG);consent.setText("J’autorise ces essais et la capture audio locale sur ce terminal.");l.addView(consent);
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
                    event("Mode plan · un appel par point");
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
    void pick(){
        if(survey.walk.enabled&&(survey.running()||voice.relay.waiting()>0)){toast("Terminer la marche et attendre les retours MOS");return;}
        if(bench.run!=null){toast("Terminer le test réseau");return;}
        if(voice.trial.armed||voice.inCall||voice.attempt||loadingScores){toast("Désarmer avant de changer de plan");return;}
        if(survey.running()&&!survey.points.isEmpty()){toast("Terminer le parcours avant de changer de plan");return;}
        if(reporting){toast("Rapport en cours");return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,11);
    }
    void selfCheck(){
        if(voice.inCall||voice.attempt||voice.trial.armed||LocalScore.jobs.get()!=0){
            toast("Attendre la fin de la campagne et du calcul");return;
        }
        LocalScore.check(this);refresh();
    }
    void scores(){
        File[] dirs=survey.root.listFiles(f->f.isDirectory()&&f.getName().startsWith("Terrain_")&&LocalScore.files(f).length>0);
        if(dirs==null||dirs.length==0){toast(LocalScore.jobs.get()>0?"Calcul en cours":"Aucune note locale enregistrée");return;}
        Arrays.sort(dirs,(a,b)->b.getName().compareTo(a.getName()));
        String[] sessions=new String[dirs.length];for(int i=0;i<dirs.length;i++)sessions[i]=dirs[i].getName();
        new AlertDialog.Builder(this).setTitle("ViSQOL · sessions").setItems(sessions,(dlg,w)->{
            try{
                new AlertDialog.Builder(this).setTitle("MOS-LQO · résultats par sens")
                    .setMessage(LocalScore.history(dirs[w])).setPositiveButton("Fermer",null).show();
            }catch(Exception e){toast("Résultats illisibles");}
        }).show();
    }
    void choose(String ext){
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
            exporting=bundle?new File(survey.root,names[w].replace(".csv",".zip")):list[w];Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(bundle?"application/zip":ext.equals("pdf")?"application/pdf":"text/csv").putExtra(Intent.EXTRA_TITLE,exporting.getName()).addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,12);
        }).show();
    }
    public void onActivityResult(int req,int result,Intent i){
        super.onActivityResult(req,result,i);if(result!=RESULT_OK||i==null||i.getData()==null)return;
        Uri uri=i.getData();
        if(req==14){
            Survey original=survey;
            if(original.running()||loadingScores||reporting)return;
            Set<String> ids=new HashSet<>(original.walk.calls.keySet());for(SitePoint a:original.sites)ids.add(a.key);
            loadingScores=true;
            new Thread(()->{
                try{
                    Map<String,double[]> data=SitePoint.station(getContentResolver().openInputStream(uri),ids);
                    handler.post(()->{
                        loadingScores=false;
                        if(isDestroyed()||original!=survey)return;
                        if(data.isEmpty()){toast("Aucun MOS montant correspondant dans ce ZIP");return;}
                        for(SitePoint a:original.sites)if(data.containsKey(a.key))a.apply(data.get(a.key),"ZIP");
                        for(var item:data.entrySet())original.walk.apply(item.getKey(),item.getValue());
                        toast(data.size()+" essais complétés · mise à jour du rapport");
                        report(original);
                    });
                }catch(Exception e){handler.post(()->{loadingScores=false;toast("Impossible de lire le ZIP de la station");});}
            },"station").start();
        }else if(req==11){
            new Thread(()->{
                try{
                    Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,src)->{
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        decoder.setTargetSampleSize(Math.max(1,(Math.max(w,h)+2047)/2048));});
                    handler.post(()->{if(!survey.running()||survey.points.isEmpty()){image=bitmap;if(!survey.running()){if(survey.walk.enabled)survey=new Survey(this);else{survey.points.clear();survey.sites.clear();}voice.relay.clear();}if(page==2)show(2);}});
                }catch(Exception|OutOfMemoryError x){handler.post(()->toast("Image illisible"));}
            }).start();
        }else if(req==12&&exporting!=null){
            File src=exporting;
            new Thread(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(src.getName().endsWith(".zip"))bundle(src,out);else transfer(src,out);
                }catch(Exception e){handler.post(()->toast("Échec de l’export"));return;}
                handler.post(()->toast("Fichier exporté"));
            }).start();
        }
    }
    static void transfer(File src,OutputStream out)throws IOException{
        try(InputStream in=new FileInputStream(src)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
    }
    static void bundle(File src,OutputStream out)throws IOException{
        String base=src.getName().replace(".zip","");
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){
            for(String suffix:new String[]{".csv",".pdf"}){
                File f=new File(src.getParentFile(),base+suffix);
                if(f.isFile()){zip.putNextEntry(new ZipEntry(f.getName()));transfer(f,zip);zip.closeEntry();}
            }
            LocalScore.export(new File(src.getParentFile(),base),zip);
            List<String> tables=new ArrayList<>(Arrays.asList("points.csv","cellules.csv","reseau.csv","ping.csv"));
            tables.addAll(Arrays.asList(Walk.TABLES));
            for(String file:tables){
                File table=new File(new File(src.getParentFile(),base),file);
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
        lastEcho=t.key;survey.event("Écho "+t.key+" · ViSQOL aller-retour "+val(m.round)+" · "+m.reason);
    }
    final Runnable tick=new Runnable(){
        public void run(){
            if(!visible&&!survey.running()&&!voice.inCall&&!voice.attempt)return;
            radio.read();voice.foreground=visible;voice.measuring=survey.running();voice.tick();survey.sample(radio,voice,fix);bench.tick();
            applyReceived();logEcho();
            if(stopPending&&survey.pending==null&&!voice.trial.engaged&&LocalScore.jobs.get()==0)stopSurvey();
            if(!survey.error.equals(lastError)){lastError=survey.error;if(!lastError.isEmpty())toast(lastError);}
            if(visible){refresh();keep();}
            handler.postDelayed(this,500);
        }
    };
    public void onResume(){super.onResume();if(survey.walk.enabled&&survey.running())survey.walk.cutoff=Voice.now();visible=true;voice.foreground=true;handler.removeCallbacks(tick);if(page==0)show(0);handler.post(tick);}
    public void onPause(){if(survey.walk.enabled&&survey.running()){survey.walk.gap();survey.walk.cutoff=Long.MAX_VALUE;}bench.stop();saveFields();visible=false;if(survey.pending!=null&&voice.trial.engaged)survey.pending.interrupted=true;voice.unattended();super.onPause();}
    public void onStop(){if(survey.running())survey.event("Application en arrière-plan · mesures susceptibles d’être limitées");super.onStop();}
    public void onBackPressed(){
        if(page!=0)show(0);
        else if(survey.running()||voice.inCall||voice.attempt)toast("Terminer la mesure et l’appel avant de quitter");
        else super.onBackPressed();
    }
    public void onDestroy(){bench.stop();bench.pool.shutdownNow();handler.removeCallbacks(tick);voice.end();voice.relay.clear();if(lm!=null)lm.removeUpdates(locations);survey.finish();super.onDestroy();}
}
