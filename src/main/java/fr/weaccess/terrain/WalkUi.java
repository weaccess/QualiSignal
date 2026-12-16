package fr.weaccess.terrain;
import android.app.AlertDialog;
import android.widget.*;
import java.util.*;
import static fr.weaccess.terrain.MainActivity.*;
import static fr.weaccess.terrain.Walk.*;
import static fr.weaccess.terrain.Survey.val;

final class WalkUi {
    final MainActivity a;
    boolean mode;
    WalkUi(MainActivity a){this.a=a;}
    void choose(boolean walking){
        if(mode==walking)return;
        if(a.reporting||a.loadingScores||a.stopPending||a.voice.trial.armed||a.voice.inCall||a.voice.attempt||a.bench.run!=null){
            a.toast("Terminer le test en cours");return;
        }
        Survey s=a.survey;
        if(s.running()&&(s.walk.enabled||!s.points.isEmpty()||!s.net.runs.isEmpty())){
            a.toast("Arrêter ce parcours avant de changer de mode");return;
        }
        if(!s.running()&&s.file!=null){
            if(a.voice.relay.waiting()>0){a.toast("Retours MOS en attente · patienter avant de changer de mode");return;}
            a.survey=new Survey(a);
        }
        mode=walking;
        if(walking&&s.running())enable();
        a.show(2);
    }
    void enable(){
        Survey s=a.survey;
        s.walk.enable(s.start,Voice.now());a.voice.walk=s.walk;
        s.event("Marche · suivi des transitions LTE");
        if(a.bench.auto())s.event("Marche · tests automatiques de débit suspendus");
    }
    void switcher(){
        LinearLayout l=a.row();l.addView(a.button("Points fixes",()->choose(false),mode?SOFT:MINT),a.equal(42));
        l.addView(a.button("Marche",()->choose(true),mode?MINT:SOFT),a.equal(42));a.add(l,8);
    }
    void screen(){
        Survey s=a.survey;
        LinearLayout l=a.row();
        l.addView(a.button(a.image==null?"Importer un plan":"Changer de plan",a::pick,SOFT),a.equal(46));
        a.planArm=a.button("Appels marche",this::calls,SOFT);l.addView(a.planArm,a.equal(46));a.add(l,7);
        a.field("mode",13,MINT);
        a.plan=new Plot(a,true);a.plan.walking=true;a.plan.data=s;a.plan.image=a.image;a.plan.tap=a::tapPlan;
        if(a.image!=null){
            a.box.addView(a.plan,new LinearLayout.LayoutParams(-1,a.dp(272)));
            a.text("● Repère     T bleu · transition     Orange · retour     Rouge · coupure proche");
        }else a.text("Le suivi LTE fonctionne aussi sans plan. Pour situer les transitions, importer une image et toucher sa position pendant la marche.");
        a.field("walkCell",15,FG);
        a.metric("Transitions","walkN","En appel","walkActive","Retours","walkBack");
        a.field("walkLast",14,MINT);
        a.pair("Chronologie",this::timeline,"Matrice",this::matrix);
        if(a.image!=null)a.pair("Recentrer",()->a.plan.resetZoom(),"Voisines fortes",this::alerts);
        else a.add(a.button("Voisines fortes",this::alerts,SOFT),8);
        a.card("Voix en marche");a.field("walkVoice",14,FG);a.field("walkAudio",14,MINT);a.field("relay",13,DIM);
        a.add(a.button("Notes par appel",this::legs,SOFT),8);
        a.text("Chaque appui marque le passage. Appels de 60 s maximum, pauses entre appels. Le débit par point est suspendu en marche. Les pings configurés restent actifs.");
        a.text("Un changement de cellule est un indice de mobilité. Vérifier la signalisation pour confirmer un handover.");
    }
    void journal(){
        a.card("Marche · suivi LTE");a.field("walkDigest",14,FG);a.field("walkAudio",14,MINT);
        a.pair("Chronologie",this::timeline,"Matrice",this::matrix);
        a.pair("Voisines fortes",this::alerts,"Notes par appel",this::legs);
        a.add(a.button("Importer le ZIP de la station",a::importStation,SOFT),8);
    }
    void refresh(){
        var v=a.voice;var s=a.survey;Walk w=s.walk;
        if(a.page==2&&mode){
            boolean armed=v.trial.armed;
            a.planArm.setText(armed?"Arrêter la série":"Appels marche");
            a.planArm.setBackground(a.bg(armed?RED:SOFT,12));a.planArm.setTextColor(armed?BG:FG);
            String msg=!s.running()?s.file==null?"Démarrer la mesure pour marcher":"Parcours terminé":
                v.inCall?v.state+v.countdown():v.attempt?"Appel en cours d’établissement":armed?v.trial.info().split("\n")[0]:
                a.image==null?"Suivi LTE actif":"Touchez le plan à chaque passage";
            a.set("mode",msg);
            String cell=a.radio.reading().valid(Voice.now())?"PCI "+show(a.radio.pci)+"    ·    "+val(a.radio.rsrp," dBm"):a.radio.status;
            a.set("walkCell",(s.running()?cell+"    ·    ":"")+w.marks.size()+" repères");
            a.set("walkN",""+w.changes.size());a.set("walkActive",""+w.activeChanges);a.set("walkBack",""+w.returns);
            a.set("walkLast",w.note);a.set("walkVoice",w.calls.size()+" appels de test   ·   "+w.alerts.size()+" alertes de voisinage");
            a.plan.invalidate();
        }
        a.set("walkAudio","Interruptions WebRTC cumulées   "+w.audio());
        a.set("walkDigest",w.digest());
    }
    void calls(){
        if(!a.survey.running()){a.toast("Appuyer sur Démarrer");return;}
        if(a.voice.trial.armed){a.togglePlan();return;}
        a.chooseVoice(false);
    }
    void timeline(){
        Walk w=a.survey.walk;
        if(w.changes.isEmpty()){a.toast("Aucune transition observée");return;}
        Change[] list=w.changes.toArray(new Change[0]);String[] titles=new String[list.length];
        for(int i=0;i<list.length;i++){
            Change c=list[i];titles[i]=c.title()+"\n"+ms(c.time-w.start)+"  ·  "+c.location()+(c.audio?"  ·  Coupure":"");
        }
        new AlertDialog.Builder(a).setTitle("Transitions LTE").setItems(titles,(d,i)->{
            Change c=list[i];
            message("T"+c.no+" · "+kind(c.from,c.to),c.summary(w.start)+"\nECI "+show(c.from.eci)+" → "+show(c.to.eci)+
                "\nÉcart entre relevés "+(c.time-c.from.time)+" ms\nGigue max "+val(c.jitter," ms")+" · Masquage max "+val(c.mask," %")+
                "\n\nPosition estimée entre repères. Statistiques dans les 2 s avant et après. Le handover reste à confirmer.");
        }).show();
    }
    void matrix(){
        StringBuilder text=new StringBuilder("PCI / EARFCN   →   PCI / EARFCN\n");
        for(Pair p:a.survey.walk.matrix.values())text.append("\n"+label(p.from)+"   →   "+label(p.to)+"\n"+p.count+" passages · "+p.active+" en appel\n"+p.returns+" retours ≤ 10 s · "+p.audio+" avec coupure proche\n");
        message("Matrice de mobilité",a.survey.walk.matrix.isEmpty()?"Aucune paire observée":text.toString());
    }
    void alerts(){
        Walk w=a.survey.walk;
        StringBuilder text=new StringBuilder("Voisine au moins 6 dB plus forte pendant au moins 5 s sur trois relevés distincts. Vérifier les priorités radio.");
        for(Alert h:w.alerts)text.append("\n\n"+ms(h.source.time-w.start)+"   ·   "+h.title()+"\n"+power(h.source)+"   /   "+power(h.neighbor));
        message(w.alerts.size()+" alertes de voisinage",text.toString());
    }
    void legs(){
        Walk w=a.survey.walk;StringBuilder text=new StringBuilder();
        for(Leg l:w.calls.values())text.append(ms(l.start-w.start)+"   ·   "+l.key+"\n"+l.state()+"   ·   "+l.transitions+" transitions\n"+(l.metrics.echo?l.metrics.notes()+"\n"+l.metrics.network():"MOS ↓ "+show(l.desc())+"    ↑ "+show(l.mont()))+"\n\n");
        message("Voix par appel",text.length()>0?text.toString():"Aucun appel de test");
    }
    void message(String title,String text){new AlertDialog.Builder(a).setTitle(title).setMessage(text).setPositiveButton("Fermer",null).show();}
}
