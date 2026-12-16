package fr.weaccess.terrain;

import java.io.*;
import java.nio.charset.StandardCharsets;
import static fr.weaccess.terrain.Survey.val;

/** Session-scoped measurements. An empty field means unavailable, including for failed calls. */
final class EchoMetrics {
    boolean echo;
    String ale="",round="",reason="",rtt="",jitter="",loss="",cuts="",gap="";
    void sample(Voice v){
        echo=v.trial.echo;
        if(!v.active)return;
        if(!v.mos.isEmpty())ale=v.mos;
        if(!v.rtt.isEmpty())rtt=v.rtt;
        if(!v.jitter.isEmpty())jitter=v.jitter;
        if(!v.pctLost.isEmpty())loss=v.pctLost;
        if(!v.cuts.isEmpty())cuts=v.cuts;
        if(!v.gapMs.isEmpty())gap=v.gapMs;
    }
    void read(File dir,String key){
        if(!echo)return;
        reason="retour indisponible";
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir,key+"_echo.scores")),StandardCharsets.UTF_8))){
            String line=in.readLine();if(line==null)return;
            String[] a=line.split(";",-1);
            if(a.length!=6||!a[0].equals(key)||!a[1].equals("echo")||!"1".equals(a[2]))return;
            reason=Survey.safe(a[5]);
            if("OK".equals(reason)&&!a[4].isEmpty())round=Voice.networkMos(Double.parseDouble(a[4]));
        }catch(IOException|NumberFormatException ignored){}
    }
    String notes(){return "ALE estimé "+val(ale,"")+" · ViSQOL aller-retour "+val(round,"")+(round.isEmpty()?" · "+reason:"");}
    String network(){
        return "RTT moyen "+val(rtt," ms")+" · Gigue "+val(jitter," ms")+" · Pertes "+val(loss," %")+" · Coupures "+val(cuts,"");
    }
    static final String HEADER="mode_voix;mos_visqol_ar;diagnostic_ar;rtt_ale_moy_ms;gigue_fin_ms;perte_dernier_intervalle_pct;coupures;duree_coupures_ms";
    String csv(){return String.join(";",echo?"echo":"paire",round,reason,rtt,jitter,loss,cuts,gap);}
}
