package fr.weaccess.terrain;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.*;

final class Trial {
    static final int MAX=60;
    static long cutoff(long start,int seconds){
        if(seconds<10||seconds>MAX)throw new IllegalArgumentException();
        return start+1000L*seconds-2000;
    }
    static String label(String code,String id,int seconds){
        try{
            String prefix="WT2-"+id+"-"+seconds;
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(code.getBytes(StandardCharsets.US_ASCII),"HmacSHA256"));
            byte[] sig=mac.doFinal(prefix.getBytes(StandardCharsets.US_ASCII));
            StringBuilder out=new StringBuilder(prefix+"-");
            for(int j=0;j<8;j++)out.append(String.format(Locale.US,"%02x",sig[j]&255));
            return out.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static boolean matches(String code,String subject,String peer,String actual){
        if(peer==null||peer.isEmpty()||!peer.equals(actual)||subject==null||code==null||!code.matches("[0-9]{6}")||
           !subject.matches("WT2-[a-f0-9]{12}-([345][0-9]|60)-[a-f0-9]{16}"))return false;
        String[] parts=subject.split("-");
        return label(code,parts[1],Integer.parseInt(parts[2])).equals(subject);
    }
    static String id(){return UUID.randomUUID().toString().replace("-","").substring(0,12);}
    boolean armed,station,engaged,onPlan,echo;
    void startEcho(boolean plan,int total,int interval,short[] ref,long now){
        if(total<1||total>100||interval<5||interval>300||ref==null||ref.length==0)
            throw new IllegalArgumentException();
        echo=true;onPlan=plan;station=false;armed=true;engaged=false;
        this.total=total;limit=20;this.interval=interval;reference=ref;
        key=sid=peer=target=code="";next=now;expires=now+7200000L;
        dialed=picked=failures=early=0;
    }
    String peer="",code="",target="",key="",sid="";
    long next,expires;
    int total,limit,interval,dialed,picked,early,failures;
    short[] reference;
    final Set<String> used=new HashSet<>();
    void start(boolean fixed,String target,String peer,String code,int total,int limit,int interval,short[] ref,long now){
        if(!code.matches("[0-9]{6}")||peer==null||peer.isEmpty()||total<1||total>100||limit<30||limit>60||interval<5||interval>300)throw new IllegalArgumentException();
        echo=false;this.target=target;this.peer=peer;this.code=code;this.total=total;this.interval=interval;this.limit=limit;
        onPlan=false;reference=ref;armed=true;station=fixed;engaged=false;next=now;expires=now+7200000L;
        key=sid="";dialed=picked=failures=early=0;
    }
    void disarm(){armed=false;onPlan=false;reference=null;code="";peer="";target="";}
    void finish(boolean connected,boolean requested,long now){
        if(!engaged)return;
        if(!connected)failures++;
        else if(!requested)early++;
        next=now+interval*1000L;engaged=false;sid="";
        if(dialed>=total)disarm();
    }
    String info(){
        if(total==0)return "Deux Android · appairage par code";
        String status=armed?(station?"Station en écoute":engaged?"Test terrain":onPlan?"Prêt sur le plan":"Prochain test dans "+Math.max(0,(next-Voice.now()+999)/1000)+" s"):"Série terminée";
        return (echo?"Écho ALE · ":"")+status+"   ·   "+dialed+" / "+total+"\n"+picked+" décrochés   ·   "+failures+" échecs   ·   "+early+" fins distantes";
    }
}
