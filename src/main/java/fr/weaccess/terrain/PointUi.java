package fr.weaccess.terrain;

import android.app.*;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import static fr.weaccess.terrain.MainActivity.*;
import static fr.weaccess.terrain.FieldArt.*;
import static fr.weaccess.terrain.FieldUi.unit;
import fr.weaccess.terrain.SignalLevels.Metric;

/** Selecting a point is side-effect free. Only the explicit action may launch a test. */
final class PointUi {
    final MainActivity a;
    final FieldUi ui;
    Survey owner;
    Bitmap image;
    SitePoint result;
    boolean diagnostic;
    float[] pick;
    int index;
    TextView layer,mode;
    ProgressBar progress;
    float zoom=1,dx,dy;
    static final String[] NAMES={"MOS descendant","MOS montant","MOS minimum","RSRP","MOS réseau","ViSQOL A/R","RSRQ","RSSNR"};
    PointUi(MainActivity a,FieldUi ui){this.a=a;this.ui=ui;}
    int dp(int n){return a.dp(n);}
    void check(){
        if(owner!=a.survey||image!=a.image){
            boolean samePlan=image!=null&&image==a.image;
            if(!samePlan||index!=0||owner==null||owner.file!=null)pick=null;
            if(!samePlan){zoom=1;dx=dy=0;}
            owner=a.survey;image=a.image;index=0;result=null;diagnostic=false;
        }
    }
    void open(SitePoint p,boolean dark){
        check();if(!owner.sites.contains(p))return;
        if(dark&&!p.finished){a.toast("Diagnostic disponible en fin d’appel");return;}
        result=p;diagnostic=dark;pick=p.pin;index=p.number;a.show(2);
    }
    void toMap(){result=null;diagnostic=false;a.show(2);}
    boolean back(){
        if(diagnostic){diagnostic=false;a.show(2);return true;}
        if(result!=null){toMap();return true;}
        if(pick!=null){pick=null;index=0;if(a.plan!=null)a.plan.selected=null;a.refresh();return true;}
        return false;
    }
    void select(float x,float y){
        Plot plot=a.plan;
        if(plot==null||owner.pending!=null||a.bench.run!=null){a.toast("Essai en cours");return;}
        float best=dp(18);int hit=-1;
        if(plot.area!=null)for(int i=owner.points.size()-1;i>=0;i--){
            float[] p=owner.points.get(i);
            float distance=(float)Math.hypot((p[0]-x)*plot.area.width(),(p[1]-y)*plot.area.height());
            if(distance<best){best=distance;hit=i;}
        }
        pick=hit<0?new float[]{x,y}:owner.points.get(hit);
        index=hit+1;
        plot.selected=pick;plot.invalidate();a.refresh();
    }
    SitePoint picked(){
        if(index>0)for(SitePoint p:owner.sites)if(p.number==index)return p;
        return null;
    }
    void render(){
        check();
        if(result!=null){if(diagnostic)detail();else outcome();return;}
        if(owner.pending!=null){result=owner.pending;outcome();return;}
        ui.panel();
        LinearLayout row=a.row();row.setGravity(Gravity.CENTER_VERTICAL);
        TextView site=a.txt(owner.name.isEmpty()?a.name():owner.name,17,FG,true);
        site.setMaxLines(1);site.setEllipsize(TextUtils.TruncateAt.END);site.setOnClickListener(v->ui.rename());
        row.addView(site,a.flex());
        layer=a.button(NAMES[a.layer],this::layers,SOFT);
        layer.setCompoundDrawables(new Icon("layers",MINT,dp(18)),null,null,null);
        layer.setCompoundDrawablePadding(dp(6));layer.setPadding(dp(10),0,dp(10),0);layer.setMinHeight(dp(44));row.addView(layer);
        a.add(row,0);
        a.walking.switcher();
        a.plan=new Plot(a,true);a.plan.data=owner;a.plan.image=image;a.plan.tap=this::select;a.plan.selected=pick;
        a.plan.layer=a.layer;a.plan.zoom=zoom;a.plan.shiftX=dx;a.plan.shiftY=dy;
        if(image==null){
            layer.setVisibility(View.GONE);
            EmptyPlan empty=new EmptyPlan(a);empty.setOnClickListener(v->a.pick());
            a.box.addView(empty,new LinearLayout.LayoutParams(-1,dp(164)));
            a.add(a.txt("Ajouter un plan",22,FG,true),5);
            a.text("Importer une image JPG ou PNG du bâtiment, puis sélectionner un point de mesure.");
            a.add(a.button("Mesurer sans plan",()->a.show(1),SOFT),14);
            ui.footer(a::pick);ui.cta("Importer un plan",MINT);return;
        }
        a.plan.setBackground(a.bg(0xffe6eef0,13));a.plan.setClipToOutline(true);
        int height=Math.max(190,Math.min(380,a.getResources().getConfiguration().screenHeightDp-502));
        LinearLayout.LayoutParams par=new LinearLayout.LayoutParams(-1,dp(height));par.topMargin=dp(8);a.box.addView(a.plan,par);
        var heat=a.heatSwitch();
        a.plan.heatEnabled=heat.isChecked();
        heat.setOnCheckedChangeListener((control,on)->{
            a.prefs.edit().putBoolean(HeatMap.PREFERENCE,on).apply();
            a.plan.heatEnabled=on;
            a.refresh();
        });
        LinearLayout tools=a.row();tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(heat,a.flex());
        tools.addView(ui.icon("plus","Agrandir le plan",()->a.plan.zoomBy(1.5f)));
        tools.addView(ui.icon("minus","Réduire le plan",()->a.plan.zoomBy(1/1.5f)));
        tools.addView(ui.icon("focus","Recentrer",()->a.plan.resetZoom()));
        a.add(tools,2);
        a.add(ui.tracked("legend",12,DIM),6);
        ui.panel();
        row=a.row();row.setGravity(Gravity.CENTER_VERTICAL);
        TextView pt=ui.tracked("point",19,FG);pt.setTypeface(Typeface.DEFAULT_BOLD);row.addView(pt,a.flex());
        mode=a.button("Appels sur plan",a::togglePlan,SOFT);row.addView(mode);a.add(row,0);
        a.add(ui.tracked("pointHint",14,DIM),4);
        ui.stats(false,"PCI","ppci","RSRP","prsrp","RSSNR","psnr");
        if(a.bench.auto())a.field("planNet",13,ORANGE);
        if(a.bench.auto()||!owner.net.runs.isEmpty())a.field("netLast",14,FG);
        a.pair("Tous les points",a::pointDetails,"Changer de plan",a::pick);
        a.field("counts",13,DIM);a.field("relay",13,MINT);
        ui.footer(this::main);
    }
    void layers(){
        new AlertDialog.Builder(a).setTitle("Afficher sur le plan").setSingleChoiceItems(NAMES,a.layer,(d,i)->{
            a.selectLayer(i);d.dismiss();a.refresh();
        }).setNegativeButton("Fermer",null).show();
    }
    void main(){
        SitePoint previous=picked();
        if(previous!=null){open(previous,false);return;}
        if(!owner.running()){a.startStop();return;}
        if(pick==null){a.toast("Sélectionner un emplacement sur le plan");return;}
        if(index>0){pick=null;index=0;a.plan.selected=null;a.refresh();return;}
        launch();
    }
    void launch(){
        if(pick==null||!owner.running())return;
        if(a.plan!=null){zoom=a.plan.zoom;dx=a.plan.shiftX;dy=a.plan.shiftY;}
        int n=owner.points.size();
        a.tapPlan(pick[0],pick[1]);
        if(owner.points.size()>n){
            pick=owner.points.get(n);index=n+1;
            if(a.plan!=null)a.plan.selected=pick;
            SitePoint test=picked();
            if(test!=null)open(test,false);else a.refresh();
        }
    }
    void retry(){
        if(!owner.running()){a.toast("Parcours terminé");return;}
        if(!a.voice.trial.onPlan){
            toMap();a.togglePlan();return;
        }
        if(a.voice.trial.echo!=result.metrics.echo){a.toast("Vérifier le mode d’appel sur le plan");toMap();return;}
        toMap();launch();
    }
    void outcome(){
        ui.panel();a.add(ui.tracked("which",14,MINT),0);
        a.add(ui.tracked("headline",24,FG),6);a.add(ui.tracked("testState",14,DIM),3);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);
        a.add(progress,8);
        LinearLayout summary=a.col();summary.setBackground(a.bg(SOFT,16));summary.setPadding(dp(15),dp(14),dp(15),dp(14));a.add(summary,11);
        summary.addView(a.txt("MOS réseau estimé",14,FG,true));
        TextView score=ui.tracked("resultScore",41,MINT);score.setTypeface(Typeface.DEFAULT_BOLD);summary.addView(score);
        summary.addView(ui.tracked("audioScore",15,FG));summary.addView(ui.tracked("reason",13,DIM));
        ui.stats(false,"RTT moyen","pointRtt","Gigue","pointJitter","Pertes","pointLoss");
        ui.panel();a.add(ui.tracked("pointCell",16,FG),1);a.add(ui.tracked("pointEvent",13,DIM),5);
        a.add(a.button("Diagnostic radio",()->open(result,true),SOFT),10);
        a.add(a.button("Retour au plan",this::toMap,SOFT),8);
        ui.footer(()->{
            if(owner.pending==result){if(a.voice.trial.engaged)a.togglePlan();else toMap();}
            else if(!owner.running()||a.bench.run!=null)toMap();else retry();
        });
    }
    void detail(){
        a.scroll.setBackgroundColor(NIGHT);
        a.box=a.col();a.box.setPadding(dp(9),dp(4),dp(9),dp(16));a.body.addView(a.box);
        a.add(a.txt("Diagnostic radio   /   P"+result.number,22,CARD,true),3);
        a.add(a.txt(result.when+"   ·   "+(result.metrics.echo?"Écho Rainbow":"Station appairée"),14,SUB,false),4);
        a.add(a.txt("MOS réseau estimé",14,SUB,false),15);
        a.add(ui.tracked("resultScore",38,ICE),0);
        ui.stats(true,"RTT moyen","pointRtt","Gigue","pointJitter","Pertes","pointLoss");
        a.add(a.txt("RSRP   ·   dBm",16,CARD,true),15);
        a.box.addView(new Trace(a,result,owner.levels.rsrp),new LinearLayout.LayoutParams(-1,dp(146)));
        a.add(a.txt("Traits verticaux bleus   ·   changements de cellule observés",12,0xff88caff,false),4);
        a.add(ui.tracked("pointCell",15,ICE),12);
        ui.stats(true,"RSRP méd.","medP","RSRQ méd.","medQ","RSSNR méd.","medS");
        a.add(ui.tracked("pointEvent",14,SUB),7);
        a.add(a.txt("Cellules servantes",17,CARD,true),20);
        for(SitePoint.Cell cell:result.serving.values())cell(cell);
        if(result.serving.isEmpty())a.add(a.txt(result.spot==null?"Aucun relevé récent":"Au toucher uniquement   ·   "+result.spot.label(),14,SUB,false),7);
        a.add(a.txt("Voisines détectées   ·   "+result.nearby.size(),17,CARD,true),18);
        for(SitePoint.Cell cell:result.neighbors())cell(cell);
        a.add(a.txt("Un changement de cellule ne confirme pas à lui seul un handover. Vérifier les traces réseau.",13,SUB,false),16);
        ui.footer(()->open(result,false));ui.cta("Retour au résultat",MINT);
    }
    void cell(SitePoint.Cell cell){
        a.add(a.txt(cell.first.label()+"    ·    ECI "+a.val(cell.first.eci),14,ICE,true),10);
        a.add(a.txt(cell.levels(),13,SUB,false),2);
    }
    void refresh(){
        if(owner!=a.survey||image!=a.image){a.show(2);return;}
        if(result!=null){updateResult();return;}
        if(image==null)return;
        Voice v=a.voice;boolean armed=v.trial.onPlan&&v.trial.armed;
        SitePoint p=picked();boolean run=owner.running();
        layer.setText(NAMES[a.layer]);
        Metric metric=ReportMap.PLAN_LAYERS[a.layer].metric;
        String legend=metric==null?"Vert ≥ 4   ·   Orange ≥ 3,5   ·   Rouge < 3,5   ·   Gris sans note":
            owner.levels.get(metric).legend(metric.unit);
        boolean samples=a.plan.updateHeat();
        if(a.plan.heatEnabled)legend+=samples?"\nTeinte estimée autour des mesures, sans tenir compte des murs.":"\nAucune mesure disponible pour cette carte.";
        a.set("legend",legend);
        mode.setText(armed?"Désarmer":"Appels sur plan");mode.setTextColor(armed?RED:MINT);
        String kind=armed?(v.trial.echo?"Écho ALE":"Station appairée"):a.bench.auto()?"Test réseau":"Relevé radio";
        a.set("point",pick==null?owner.points.size()+" repères":"Point P"+(index>0?index:owner.points.size()+1));
        String hint=pick==null?"Toucher le plan pour sélectionner un point":index>0?"Repère enregistré":kind+"   ·   Position sélectionnée";
        if(p!=null)hint=p.metrics.echo?p.metrics.notes():"MOS ↓ "+a.val(p.desc())+"   ↑ "+a.val(p.mont());
        long rest=(v.trial.next-Voice.now()+999)/1000;
        if(armed&&rest>0&&p==null)hint="Repos   ·   "+rest+" s";
        if(a.bench.run!=null)hint="Test réseau   ·   "+a.bench.phase;
        a.set("pointHint",hint);
        SitePoint.Cell c=p==null?null:p.main();
        a.set("ppci",p==null?index>0?"—":a.val(a.radio.pci):c==null?"—":a.val(c.first.pci));
        String power=p==null?index>0?(pick[2]==0?"":""+(int)pick[2]):a.radio.rsrp:c==null?"":c.p();
        String snr=p==null?index>0?"":a.radio.snr:c==null?"":c.s();
        boolean live=index==0,recent=!live||a.radio.age()>=0&&a.radio.age()<=5000;
        SignalLevels levels=live?a.levels:owner.levels;
        a.set("prsrp",unit(power," dBm"));a.set("psnr",unit(snr," dB"));
        ui.signal(a.fields.get("prsrp"),levels.rsrp,recent?power:"");
        ui.signal(a.fields.get("psnr"),levels.get(Metric.RSSNR),recent?snr:"");
        ui.cta(p!=null?"Voir le résultat":!run?"Démarrer le parcours":pick==null?"Sélectionner un point":index>0?"Nouveau point":armed||a.bench.auto()?"Lancer le test":"Enregistrer le repère",MINT);
        ui.action.setEnabled(p!=null||!run||pick!=null&&a.bench.run==null&&(!armed||rest<=0));
        ui.action.setAlpha(ui.action.isEnabled()?1:.62f);
        a.plan.invalidate();
    }
    void updateResult(){
        SitePoint p=result;EchoMetrics m=p.metrics;
        boolean pending=p==owner.pending,live=pending&&!p.finished;
        long ms=live?Math.max(0,Voice.now()-p.start):Math.max(0,p.closed-p.start);
        String direction=m.echo?"Écho Rainbow":"Station appairée";
        a.set("which","P"+p.number+"   /   "+direction);
        a.set("headline",live?"Test en cours":pending?"Calcul en cours":"Résultat du test");
        a.set("testState",(live?a.voice.state:p.state)+"   ·   "+Survey.fmt(ms).substring(3));
        if(!diagnostic){
            progress.setVisibility(live?View.VISIBLE:View.GONE);
            progress.setProgress((int)Math.min(100,ms/(Math.max(1,a.voice.trial.limit)*10L)));
        }
        a.set("resultScore",unit(p.ale,""));
        a.set("audioScore",m.echo?"ViSQOL aller-retour    "+unit(m.round,""):"ViSQOL   ↓ "+unit(p.desc(),"")+"    ↑ "+unit(p.mont(),""));
        a.set("reason",pending?"En attente de la fin de l’essai":m.echo&&m.round.isEmpty()?m.reason.isEmpty()?"Retour audio indisponible":m.reason:
            m.echo?"Phrase de référence reconnue":p.mont().isEmpty()?"Retour montant indisponible":"Notes par sens");
        a.set("pointRtt",unit(m.rtt," ms"));a.set("pointJitter",unit(m.jitter," ms"));a.set("pointLoss",unit(m.loss," %"));
        SitePoint.Cell c=p.main();
        a.set("pointCell","PCI  "+(p.chain().isEmpty()?c==null?"—":a.val(c.first.pci):p.chain()));
        a.set("pointEvent","Coupures   "+a.val(m.cuts)+"    ·    Durée cumulée   "+unit(m.gap," ms"));
        if(diagnostic){
            String power=c==null?"":c.p(),quality=c==null?"":c.q(),snr=c==null?"":c.s();
            a.set("medP",unit(power," dBm"));a.set("medQ",unit(quality," dB"));a.set("medS",unit(snr," dB"));
            ui.signal(a.fields.get("medP"),owner.levels.rsrp,power);
            ui.signal(a.fields.get("medQ"),owner.levels.get(Metric.RSRQ),quality);
            ui.signal(a.fields.get("medS"),owner.levels.get(Metric.RSSNR),snr);
            return;
        }
        long wait=Math.max(0,(a.voice.trial.next-Voice.now()+999)/1000);
        boolean retry=owner.running()&&a.bench.run==null;
        ui.cta(live?"Arrêter l’essai":pending||!retry?"Retour au plan":!a.voice.trial.onPlan?"Configurer un nouvel essai":wait>0?"Repos   ·   "+wait+" s":"Retester ce point",live?RED:MINT);
        ui.action.setEnabled(live||pending||!retry||!a.voice.trial.onPlan||wait==0);
        ui.action.setAlpha(ui.action.isEnabled()?1:.65f);
    }
}
