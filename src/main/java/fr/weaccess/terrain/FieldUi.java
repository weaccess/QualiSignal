package fr.weaccess.terrain;
import android.app.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import static fr.weaccess.terrain.MainActivity.*;
import static fr.weaccess.terrain.FieldArt.*;
import static fr.weaccess.terrain.SignalLevels.Metric.*;

/** Field navigation and quick measurement. All measurements come from the current survey. */
final class FieldUi {
    final MainActivity a;
    final PointUi points;
    static final int[] TAB_ORDER={1,2,0,4,3};
    LinearLayout neighborTable;
    TextView noNeighbors,neighborHint;
    final String[] icons={"radio","voice","plan","report","net"};
    TextView action,settings;
    LinearLayout dock,top,nav;
    Gauge gauge;
    boolean accountOpen;
    int activated=-1;
    FieldUi(MainActivity a){this.a=a;points=new PointUi(a,this);}
    int dp(int n){return a.dp(n);}
    TextView icon(String key,String label,Runnable task){
        TextView t=a.button("",task,CARD);t.setContentDescription(label);t.setPadding(dp(11),0,dp(11),0);
        t.setCompoundDrawables(new Icon(key,FG,dp(22)),null,null,null);
        t.setMinHeight(dp(44));return t;
    }
    void mount(){
        top=a.row();top.setGravity(Gravity.CENTER_VERTICAL);top.setBackgroundColor(CARD);
        top.setPadding(dp(15),dp(6),dp(7),dp(5));
        TextView title=a.txt("QualiSignal",20,FG,true);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setCompoundDrawables(new Icon("logo",MINT,dp(24)),null,null,null);
        title.setCompoundDrawablePadding(dp(8));title.setLetterSpacing(-.035f);
        title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(13,21,1,TypedValue.COMPLEX_UNIT_SP);
        top.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
        a.toggle=a.button("Démarrer",a::startStop,MINT);a.toggle.setMinHeight(dp(44));
        a.toggle.setPadding(dp(12),0,dp(12),0);a.toggle.setTextSize(14);top.addView(a.toggle);
        a.mark=icon("flag","Signaler un incident",a::incident);top.addView(a.mark);
        settings=icon("settings","Réglages",this::menu);top.addView(settings);a.root.addView(top);
        LinearLayout row=a.row();row.setBackgroundColor(CARD);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(17),0,dp(16),dp(8));a.root.addView(row);
        a.status=a.txt("",12,DIM,false);a.status.setMaxLines(1);a.status.setEllipsize(TextUtils.TruncateAt.END);row.addView(a.status,a.flex());
        a.clock=a.txt("",13,FG,true);a.clock.setTypeface(Typeface.MONOSPACE);row.addView(a.clock);
        a.scroll=new ScrollView(a);a.scroll.setFillViewport(true);a.scroll.setClipToPadding(false);a.body=a.col();a.scroll.addView(a.body);
        a.root.addView(a.scroll,new LinearLayout.LayoutParams(-1,0,1));
        a.last=a.txt("",13,RED,true);a.last.setMaxLines(2);a.last.setPadding(dp(14),0,dp(14),0);a.root.addView(a.last);
        dock=a.row();dock.setBackgroundColor(CARD);dock.setPadding(dp(13),dp(7),dp(13),dp(9));a.root.addView(dock);
        nav=a.row();nav.setBackgroundColor(CARD);nav.setPadding(dp(4),dp(3),dp(4),dp(5));
        for(int i:TAB_ORDER){
            int k=i;TextView v=a.button(a.tabs[i],()->{
                if(k==2&&a.page==2)points.toMap();
                else {if(k==1)accountOpen=false;a.show(k);}
            },CARD);
            v.setTextSize(11);v.setMaxLines(1);v.setPadding(0,dp(5),0,dp(3));v.setCompoundDrawablePadding(dp(3));
            a.nav[i]=v;nav.addView(v,new LinearLayout.LayoutParams(0,dp(58),1));
        }
        a.root.addView(nav);
    }
    void prepare(int page){
        neighborTable=null;noNeighbors=neighborHint=null;
        gauge=null;action=null;activated=-1;dock.removeAllViews();dock.setVisibility(View.GONE);
        a.scroll.setPadding(dp(13),dp(10),dp(13),dp(14));a.scroll.setBackgroundColor(BG);
        for(int i=0;i<5;i++){
            int color=i==page?(page==1?BLUE:MINT):DIM;TextView v=a.nav[i];
            v.setTextColor(color);v.setSelected(i==page);
            v.setBackground(a.bg(i==page?(page==1?0xffeaf0ff:SOFT):CARD,14));
            v.setCompoundDrawables(null,new Icon(icons[i],color,dp(23)),null,null);
        }
    }
    void menu(){
        String[] list={"Compte Rainbow et MFA","Nom du parcours","Paramètres réseau","Importer un plan","Autorisations Android","Signaler un incident","Écran d’accueil · "+a.tabs[a.homePage()],"Niveaux de signal"};
        new AlertDialog.Builder(a).setTitle("QualiSignal   ·   "+BuildConfig.VERSION_NAME)
          .setItems(list,(dlg,id)->{
            switch(id){
                case 0: accountOpen=true;a.show(1);a.scroll.post(()->{if(a.page==1&&a.sandboxTab!=null)a.scroll.smoothScrollTo(0,((View)a.sandboxTab.getParent().getParent()).getTop());});break;
                case 1: rename();break;
                case 2: a.show(4);break;
                case 3: a.pick();break;
                case 4: a.permissions(true);break;
                case 5: a.incident();break;
                case 6: chooseHome();break;
                case 7: new SignalDialog(a).show();break;
            }
        }).setNegativeButton("Fermer",null).show();
    }
    void chooseHome(){
        String[] labels=new String[TAB_ORDER.length];
        int home=a.homePage(),selected=0;
        for(int i=0;i<TAB_ORDER.length;i++){
            labels[i]=a.tabs[TAB_ORDER[i]];
            if(TAB_ORDER[i]==home)selected=i;
        }
        new AlertDialog.Builder(a).setTitle("Écran d’accueil")
            .setSingleChoiceItems(labels,selected,(dialog,index)->{
                a.prefs.edit().putInt("homePage",TAB_ORDER[index]).apply();
                dialog.dismiss();
            }).setNegativeButton("Annuler",null).show();
    }

    void liveSignals(String power,String quality,String snr){
        Radio r=a.radio;
        long age=r.age();
        boolean fresh=age>=0&&age<=5000;
        signal(a.fields.get(power),a.levels.rsrp,fresh?r.rsrp:"");
        signal(a.fields.get(quality),a.levels.get(RSRQ),fresh?r.rsrq:"");
        signal(a.fields.get(snr),a.levels.get(RSSNR),fresh?r.snr:"");
    }

    void signal(TextView view,SignalLevels.Scale scale,String value){
        int color=value.isEmpty()?SignalLevels.GRAY:scale.color(Float.parseFloat(value));
        if(view.getTag() instanceof Integer old&&old==color)return;
        view.setTag(color);
        GradientDrawable dot=a.bg(color,5);
        dot.setBounds(0,0,dp(9),dp(9));
        view.setCompoundDrawablePadding(dp(4));
        view.setCompoundDrawables(dot,null,null,null);
    }

    void neighborCard(){
        a.card("Cellules voisines");
        noNeighbors=a.txt("Aucune voisine publiée",13,DIM,false);
        a.add(noNeighbors,8);
        neighborHint=a.txt("Écart RSRP avec la servante · Surligné dès +"+NeighborSignal.HIGHLIGHT_DB+" dB",12,DIM,false);
        a.add(neighborHint,4);
        neighborTable=a.col();
        a.add(neighborTable,7);
        LinearLayout header=neighborRow(true);
        String[] labels={"PCI","EARFCN","RSRP\ndBm","RSRQ\ndB","Écart\ndB"};
        for(int i=0;i<labels.length;i++)((TextView)header.getChildAt(i)).setText(labels[i]);
    }

    LinearLayout neighborRow(boolean header){
        LinearLayout row=a.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(7),0,dp(7));
        if(header)row.setBackground(a.bg(SOFT,8));
        float[] weights={.72f,1.22f,1.17f,1.05f,.84f};
        for(int i=0;i<weights.length;i++){
            TextView value=a.txt("",header?12:14,header?MINT:FG,header||i==0||i==4);
            value.setGravity(Gravity.CENTER);
            value.setFontFeatureSettings("tnum");
            row.addView(value,new LinearLayout.LayoutParams(0,-2,weights[i]));
        }
        neighborTable.addView(row);
        return row;
    }

    void refreshNeighbors(){
        var cells=a.radio.cells;
        long now=Voice.now();
        SitePoint.Reading service=a.radio.reading();
        noNeighbors.setVisibility(cells.isEmpty()?View.VISIBLE:View.GONE);
        neighborHint.setVisibility(cells.isEmpty()?View.GONE:View.VISIBLE);
        neighborTable.setVisibility(cells.isEmpty()?View.GONE:View.VISIBLE);
        int required=1+cells.size();
        int extra=neighborTable.getChildCount()-required;
        if(extra>0)neighborTable.removeViews(required,extra);
        for(int i=0;i<cells.size();i++){
            SitePoint.Reading cell=cells.get(i);
            LinearLayout row=(LinearLayout)neighborTable.getChildAt(i+1);
            if(row==null)row=neighborRow(false);
            double gap=NeighborSignal.live(service,cell,now);
            boolean highlighted=NeighborSignal.highlighted(gap);
            row.setBackgroundColor(highlighted?NeighborSignal.HIGHLIGHT:i%2==0?CARD:BG);
            String[] values={cell.pci,cell.freq,cell.p,cell.q,NeighborSignal.label(gap)};
            for(int j=0;j<values.length;j++){
                TextView view=(TextView)row.getChildAt(j);
                String value=a.val(values[j]);
                if(!value.contentEquals(view.getText()))view.setText(value);
                if(j==2||j==3)signal(view,j==2?a.levels.rsrp:a.levels.get(RSRQ),cell.valid(now)?values[j]:"");
                if(j==4)view.setTextColor(highlighted?NeighborSignal.INK:DIM);
            }
        }
    }

    void rename(){
        if(a.survey.running()){a.toast("Terminer le parcours avant de le renommer");return;}
        EditText t=a.input("Site et zone",a.name(),false);
        new AlertDialog.Builder(a).setTitle("Prochain parcours").setView(t).setPositiveButton("Enregistrer",(d,i)->{
            String name=a.str(t);if(!name.isEmpty()){
                a.prefs.edit().putString("label",name).apply();
                if(a.label!=null)a.label.setText(name);a.show(a.page);
            }
        }).setNegativeButton("Annuler",null).show();
    }
    void footer(Runnable onMain){
        dock.removeAllViews();dock.setVisibility(View.VISIBLE);
        action=a.button("",onMain,MINT);action.setTextSize(16);action.setTypeface(Typeface.DEFAULT_BOLD);
        dock.addView(action,a.equal(52));activated=-1;
    }
    void cta(String label,int color){
        if(!label.contentEquals(action.getText()))action.setText(label);
        if(activated==color)return;activated=color;action.setBackground(a.bg(color,15));action.setTextColor(Color.WHITE);
    }
    TextView tracked(String key,int size,int color){
        TextView t=a.txt("",size,color,true);a.fields.put(key,t);return t;
    }
    void panel(){
        a.box=a.col();a.box.setPadding(dp(15),dp(11),dp(15),dp(12));
        GradientDrawable bg=a.bg(CARD,18);bg.setStroke(dp(1),LINE);a.box.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);a.body.addView(a.box,lp);
    }
    void stats(boolean night,String... pairs){
        LinearLayout line=a.row();line.setGravity(Gravity.CENTER_VERTICAL);a.add(line,5);
        for(int i=0;i<pairs.length;i+=2){
            if(i!=0){
                View v=new View(a);v.setBackgroundColor(night?0xff304453:LINE);
                line.addView(v,new LinearLayout.LayoutParams(dp(1),dp(35)));
            }
            LinearLayout col=a.col();col.setGravity(Gravity.CENTER);
            TextView label=a.txt(pairs[i],13,night?SUB:DIM,false);label.setGravity(Gravity.CENTER);col.addView(label);
            TextView t=tracked(pairs[i+1],18,night?CARD:FG);t.setGravity(Gravity.CENTER);t.setMaxLines(1);
            t.setAutoSizeTextTypeUniformWithConfiguration(11,19,1,TypedValue.COMPLEX_UNIT_SP);
            t.setTypeface(Typeface.DEFAULT_BOLD);col.addView(t,new LinearLayout.LayoutParams(-1,dp(32)));line.addView(col,a.flex());
        }
    }
    void home(){
        panel();LinearLayout line=a.row();line.setGravity(Gravity.CENTER_VERTICAL);
        TextView place=tracked("site",19,FG);place.setTypeface(Typeface.DEFAULT_BOLD);place.setMaxLines(1);place.setEllipsize(TextUtils.TruncateAt.END);
        place.setOnClickListener(v->rename());line.addView(place,a.flex());
        TextView state=tracked("env",12,MINT);state.setPadding(dp(9),dp(5),dp(9),dp(5));state.setBackground(a.bg(SOFT,12));line.addView(state);
        a.add(line,1);
        a.add(tracked("quickState",14,DIM),5);
        gauge=new Gauge(a);int h=Math.max(150,Math.min(216,a.getResources().getConfiguration().screenHeightDp-538));
        a.box.addView(gauge,new LinearLayout.LayoutParams(-1,dp(h)));
        stats(false,"RTT moyen","qRtt","Gigue","qJitter","Pertes","qLoss");
        panel();TextView cell=tracked("quickCell",15,FG);
        cell.setCompoundDrawables(new Icon("radio",MINT,dp(21)),null,new Icon("next",DIM,dp(17)),null);
        cell.setCompoundDrawablePadding(dp(9));a.add(cell,0);a.box.setOnClickListener(v->a.show(0));
        stats(false,"RSRP","qP","RSRQ","qQ","RSSNR","qS");
        panel();a.add(tracked("quickAudio",15,MINT),1);
        a.add(tracked("quickInfo",13,DIM),5);
        footer(this::quick);
    }
    void quick(){
        Voice v=a.voice;
        if(v.trial.armed||v.trial.engaged){if(a.survey.pending!=null)a.survey.pending.interrupted=true;v.abort();a.refresh();return;}
        if(v.inCall||v.attempt){v.end();a.refresh();return;}
        if(!v.ready){if(v.mfaRequired())a.mfa();else a.login();return;}
        if(!a.survey.running()){a.startStop();if(!a.survey.running())return;}
        a.echoSetup(false);
    }
    static String unit(String s,String suffix){return s==null||s.isEmpty()?"—":s.replace('.',',')+suffix;}
    static String quality(String mos){
        if(mos.isEmpty())return "Indisponible";
        double m=Double.parseDouble(mos);
        return m>=4?"Bonne qualité":m>=3.5?"Qualité moyenne":"Qualité faible";
    }
    void refresh(){
        Voice v=a.voice;Survey s=a.survey;
        boolean run=s.running();a.mark.setVisibility(run?View.VISIBLE:View.GONE);
        a.clock.setVisibility(run||s.file!=null?View.VISIBLE:View.GONE);
        a.last.setVisibility(!s.error.isEmpty()?View.VISIBLE:View.GONE);
        if(a.page==2&&!a.walking.mode){points.refresh();return;}
        if(a.page!=1||gauge==null)return;
        boolean armed=v.trial.armed||v.trial.engaged;
        boolean active=v.active||v.attempt||v.inCall;
        boolean fresh=active||v.sdkCount>0||v.lastRaw>0;
        boolean failed=!active&&!armed&&v.trial.total>0&&v.trial.failures>0&&!fresh;
        String m=fresh?v.mos:"";
        gauge.bind(m,!m.isEmpty()?quality(m):active?"Mesure en cours":fresh||failed?"Score indisponible":"En attente d’un test","MOS réseau estimé");
        a.set("site",s.name.isEmpty()?a.name():s.name);
        a.set("env",v.environment().label);
        a.set("quickState",active?v.path+"  ·  "+v.state+v.countdown():armed?v.trial.info().split("\n")[0]:
            failed?v.state:fresh?"Dernier appel  ·  "+v.path:v.ready?"Écho Rainbow  ·  Prêt":v.account);
        a.set("qRtt",unit(v.rtt," ms"));a.set("qJitter",unit(v.jitter," ms"));a.set("qLoss",unit(v.pctLost," %"));
        Radio r=a.radio;
        a.set("quickCell",r.pci.isEmpty()?"Radio  ·  "+r.status:"LTE "+r.band+"   ·   PCI "+r.pci+(r.age()>5000?"   ·   Ancien":""));
        a.set("qP",unit(r.rsrp," dBm"));a.set("qQ",unit(r.rsrq," dB"));a.set("qS",unit(r.snr," dB"));
        liveSignals("qP","qQ","qS");
        String audio=TestAudio.last,score=LocalScore.status;
        boolean analysis=v.trial.total>0&&v.trial.dialed>0&&!failed;
        a.set("quickAudio",active?"Audio  ·  "+v.state:failed?"Échec du test":analysis?score:"Écho Rainbow");
        a.set("quickInfo",failed?"Vérifier le journal dans Rapports.":analysis?
            (audio.equals(score)?LocalScore.detail:audio):"Un téléphone, sans correspondant. Limite de 20 s par appel.");
        cta(armed?(v.trial.engaged?"Arrêter l’essai":"Désarmer la série"):v.inCall||v.attempt?"Raccrocher":!v.ready?(v.mfaRequired()?"Saisir le code MFA":"Connexion Rainbow"):fresh?"Relancer le test d’écho":"Lancer le test d’écho",armed||v.inCall||v.attempt?RED:BLUE);
    }
}
