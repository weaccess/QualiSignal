package fr.weaccess.terrain;

import android.os.Handler;
import android.os.Looper;
import com.ale.rainbowsdk.RainbowSdk;
import com.ale.rainbowsdk.im.Im;
import com.ale.rainbowsdk.im.model.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.function.Consumer;

/** Single-session UL exchange. SDK callbacks are filtered and marshalled to the UI thread.
 * Each exchange survives the last call disarming the trial and is bound to the two users. */
final class ScoreRelay implements Im.IRainbowImListener {
    static final String PREFIX="WT24 ";
    static final long TTL=180000;
    static final int MAX_TRIES=3;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Consumer<String> event;
    final Map<String,Job> jobs=new LinkedHashMap<>();
    final ArrayDeque<Job> updates=new ArrayDeque<>();
    String status="MOS ↑ automatique · comptes de test appairés";
    Im api;
    String owner="";
    volatile int generation;
    interface Transport { boolean post(Job job,String text); }
    Transport transport=this::viaRainbow;
    ScoreRelay(Consumer<String> event){this.event=event;}
    static String bare(String value){
        if(value==null)return "";
        return value.split("/",2)[0].toLowerCase(Locale.ROOT);
    }
    static final class Job {
        final String key,peer,jid,token;
        final boolean station;
        final File dir;
        final double[] notes={Double.NaN,Double.NaN,Double.NaN};
        boolean ended,done;
        long expires,next,ackAt=-1;
        String packet;
        int attempts,acks;
        Job(File dir,String key,String peer,String jid,boolean station,String code,long now){
            this.dir=dir;this.key=key;this.peer=peer;this.jid=bare(jid);this.station=station;
            token=tag(code,"WT24:"+key);
            expires=now+TTL+60000;
        }
        String signed(String content){
            String msg=PREFIX+key+" "+content;
            return msg+" "+tag(token,msg);
        }
        String ack(){return signed("OK "+tag(token,packet));}
        void load()throws IOException{
            File f=new File(dir,key+"_mont.scores");
            if(f.isFile())try(BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
                String line;while((line=br.readLine())!=null)SitePoint.parse(line,key,"mont",notes);
            }
            StringJoiner text=new StringJoiner(" ");
            for(double d:notes)text.add(Double.isFinite(d)?Voice.num(d,3):"-");
            packet=signed("UL "+text);
        }
        void persist(double[] scores)throws IOException{
            StringBuilder rows=new StringBuilder();
            for(int i=0;i<3;i++)rows.append(key+";mont;"+(i+1)+";;"+Voice.num(scores[i],3)+";"+
                    (Double.isFinite(scores[i])?"Rainbow":"Indisponible")+"\n");
            LocalScore.save(dir,key,"mont",rows.toString());
        }
    }
    static String tag(String key,String body){
        try{
            Mac m=Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key.getBytes(StandardCharsets.US_ASCII),"HmacSHA256"));
            byte[] sig=m.doFinal(body.getBytes(StandardCharsets.US_ASCII));
            StringBuilder out=new StringBuilder();
            for(int i=0;i<12;i++)out.append(String.format(Locale.US,"%02x",sig[i]&255));
            return out.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    void note(String text){status=text;event.accept(text);}
    void detach(){
        generation++;
        if(api!=null)try{api.unregisterListener(this);}catch(RuntimeException ignored){}
        api=null;
    }
    void clear(){detach();owner="";jobs.clear();updates.clear();status="MOS ↑ automatique · comptes de test appairés";}
    void connect(RainbowSdk sdk){
        try{
            String user=sdk.user().getConnectedUser().getId();
            if(user==null||user.isEmpty()){detach();return;}
            if(!owner.isEmpty()&&!user.equals(owner))clear();
            owner=user;
            Im next=sdk.im();
            if(api!=next){detach();next.registerListener(this);api=next;}
        }catch(RuntimeException e){detach();}
    }
    boolean viaRainbow(Job job,String body){
        if(api==null||owner.isEmpty())return false;
        try{
            var c=api.getConversationFromContact(job.jid);
            if(!valid(c,job.peer,job.jid))return false;
            api.sendMessageToConversation(c,body);
            return true;
        }catch(RuntimeException e){return false;}
    }
    static boolean valid(IRainbowConversation c,String id,String jid){
        return c!=null&&c.isChatType()&&!c.isRoomType()&&c.getContact()!=null&&id!=null&&!id.isEmpty()&&
               id.equals(c.getContact().getId())&&jid!=null&&!jid.isEmpty()&&jid.equals(bare(c.getJid()));
    }
    @Override public void onImReceived(IRainbowConversation c,IMMessage m){
        try{
            if(m==null||m.isMsgSent()||m.isDeleted()||m.isModified()||m.getForwardInformation()!=null)return;
            String text=m.getMessageContent();
            if(text==null||text.length()>120||!text.startsWith(PREFIX)||c==null||c.getContact()==null)return;
            String id=c.getContact().getId(),jid=bare(m.getContactJid());
            if(!valid(c,id,jid))return;
            int g=generation;
            handler.post(()->{if(g==generation)receive(id,jid,text,Voice.now());});
        }catch(RuntimeException ignored){}
    }
    @Override public void onMessagesListUpdated(int state,IRainbowConversation c,List<IMMessage> list){
        if(state==Im.SUCCESS&&list!=null)for(IMMessage m:list)onImReceived(c,m);
    }
    void begin(File dir,String key,String peer,String jid,boolean station,String code,long now){
        if(jid==null||jid.isEmpty()){note("Contact sans adresse de messagerie · utiliser le ZIP");return;}
        jobs.put(key,new Job(dir,key,peer,jid,station,code,now));
        status=station?"Envoi du MOS ↑ après le calcul":"Retour MOS ↑ activé · "+key;
    }
    void end(String key,boolean connected,long now){
        Job j=jobs.get(key);if(j==null)return;
        if(!connected&&!j.done){jobs.remove(key);status="Pas de retour MOS ↑ · appel non établi";return;}
        j.ended=true;j.expires=now+TTL;
        if(!j.done)status=j.station?"Calcul du MOS ↑ avant envoi":"En attente du MOS ↑ de la station";
    }
    int waiting(){
        int n=0;for(Job j:jobs.values())if(j.ended&&!j.done)n++;return n;
    }
    void tick(long now,boolean online){
        for(Iterator<Job> it=jobs.values().iterator();it.hasNext();){
            Job j=it.next();
            if(now>=j.expires){
                it.remove();if(!j.done)note("Retour MOS ↑ non confirmé · "+j.key+" · ZIP disponible");
                continue;
            }
            if(!online||j.done||!j.ended||!j.station||now<j.next||j.attempts>=MAX_TRIES)continue;
            if(j.packet==null){
                if(LocalScore.jobs.get()!=0)continue;
                try{j.load();}catch(IOException e){j.next=now+3000;continue;}
            }
            j.attempts++;j.next=now+(j.attempts==1?15000:30000);
            boolean sent=transport.post(j,j.packet);
            if(!j.done)note((sent?"MOS ↑ transmis · attente de confirmation":"Envoi MOS ↑ indisponible")+" · "+j.key+" · "+j.attempts+"/3");
        }
    }
    void receive(String id,String jid,String text,long now){
        if(text==null||text.length()>120||!text.startsWith(PREFIX))return;
        String[] parts=text.split(" ",-1);if(parts.length<4)return;
        Job j=jobs.get(parts[1]);
        if(j==null||now>=j.expires||!j.peer.equals(id)||!j.jid.equals(bare(jid)))return;
        if(j.station){
            if(j.packet!=null&&!j.done&&j.ack().equals(text)){j.done=true;note("Réception du MOS ↑ confirmée · "+j.key);}
            return;
        }
        if(parts.length!=7||!"UL".equals(parts[2]))return;
        String body=text.substring(0,text.lastIndexOf(' '));
        if(!MessageDigest.isEqual(tag(j.token,body).getBytes(StandardCharsets.US_ASCII),parts[6].getBytes(StandardCharsets.US_ASCII)))return;
        if(j.done&&!text.equals(j.packet))return;
        if(!j.done){
            double[] values={Double.NaN,Double.NaN,Double.NaN};
            for(int i=0;i<3;i++){
                String v=parts[3+i];
                if(v.equals("-"))continue;
                if(!v.matches("[1-5]\\.[0-9]{3}")||Double.parseDouble(v)>5)return;
                values[i]=Double.parseDouble(v);
            }
            try{j.persist(values);}catch(IOException e){note("MOS ↑ reçu · vérifier le stockage");return;}
            System.arraycopy(values,0,j.notes,0,3);
            j.packet=text;j.done=true;updates.add(j);
            String score=SitePoint.median(values);
            note("Rainbow · MOS ↑ "+(score.isEmpty()?"sans note":score)+" · "+j.key);
        }
        if(j.acks<MAX_TRIES&&(j.ackAt<0||now-j.ackAt>=3000)){
            j.acks++;j.ackAt=now;transport.post(j,j.ack());
        }
    }
}
