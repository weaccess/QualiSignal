package fr.weaccess.terrain;

import android.content.Context;
import java.io.File;
import android.os.*;
import com.ale.rainbowsdk.RainbowSdk;
import com.ale.rainbowsdk.webrtc.WebRTC;
import com.ale.rainbowsdk.webrtc.manager.TelephonyMgr;
import com.ale.rainbowsdk.webrtc.model.*;
import com.ale.rainbowsdk.connection.Connection;
import com.ale.rainbowsdk.telephony.model.*;
import com.ale.rainbowsdk.contacts.model.PhoneNumber;
import com.ale.infra.rest.listeners.RainbowResult;
import kotlin.coroutines.*;
import kotlin.Unit;
import org.webrtc.*;
import java.util.*;
import java.util.function.Consumer;

final class Voice {
    private final Handler h=new Handler(Looper.getMainLooper());
    final Consumer<String> event;
    private final Runnable onTestStarted;
    private static RainbowSdk sdk;
    private static Environment current=Environment.SANDBOX;
    private boolean waiting,needMfa;
    Environment environment(){return current;}
    boolean mfaRequired(){return needMfa;}
    boolean busy(){
        if(ready||inCall||attempt||waiting)return true;
        try{return initialized&&!sdk.connection().getState().isDisconnected();}
        catch(Throwable e){return true;}
    }
    boolean select(Environment next){
        if(trial.armed||busy()){event.accept("Déconnecter Rainbow avant de changer de serveur");return false;}
        if(next!=current){
            current=next;needMfa=false;reset();account="Hors connexion";state="En attente";
            event.accept("Serveur sélectionné · "+current.label);
        }
        return true;
    }
    private static boolean initialized=false;
    private boolean seen,ending; boolean attempt;
    String account="Hors connexion", state="En attente", codec="", path="", quality="",warning="";
    String mos="",rtt="",jitter="",buffer="",lost="",received="",discard="",concealed="",samples="",deltaConceal="",pctLost="",cuts="",gapMs="",rawRtt="";
    long dialAt,activeAt,lastRaw,until,deadline,planned,requestedAt,serial;
    int sdkCount;
    boolean ready,inCall,incoming,active;
    private String previous="",stream="";
    private long preRecv=-1,preLost=-1,preSamples=-1,preCon=-1,preEvents=-1;
    private double preDuration=-1;
    private WebRTCCall call;
    private ISession pbx;
    final ScoreRelay relay;
    String pairedJid="";
    boolean automatic;
    Walk walk;
    final Trial trial=new Trial();
    File root;
    private Context scoringContext;
    boolean foreground,measuring;
    long cut,hangAt;
    String trace="";
    final Runnable watchdog=new Runnable(){
        public void run(){
            if(cut==0)return;
            long left=cut-now();
            if(left>0){h.postDelayed(this,left);return;}
            stopLeg("Limite de durée · libération");
        }
    };
    void clock(long start,int seconds){
        h.removeCallbacks(watchdog);
        cut=Trial.cutoff(start,seconds);
        h.postDelayed(watchdog,Math.max(0,cut-now()));
    }
    void cancelClock(){cut=0;h.removeCallbacks(watchdog);}
    String countdown(){return cut>0?" · fin dans "+Math.max(0,(cut-now()+999)/1000)+" s":"";}
    void arm(Context ctx,File root,boolean station,String email,String code,int count,int limit,int pause,boolean automatic){
        if(!ready||inCall||attempt||trial.armed||trial.engaged||!foreground||!measuring){event.accept("Connexion et mesure au premier plan requises, hors appel");return;}
        try{
            var c=sdk.contacts().getContactFromEmail(email);
            if(c==null||c.getId()==null||c.getId().isEmpty()||c.getId().equals(sdk.user().getConnectedUser().getId())){
                event.accept("Vérifier le compte distant dans les contacts synchronisés");return;
            }
            this.root=root;
            pairedJid=c.getJid();
            this.automatic=automatic;
            if(automatic)relay.connect(sdk);
            scoringContext=ctx.getApplicationContext();
            trial.start(station,email,c.getId(),code,count,limit,pause,TestAudio.load(ctx,!station),now());
            event.accept((station?"Station armée":"Série terrain")+" · "+count+" essais max · "+limit+" s max");
            TestAudio.last="En attente du correspondant";
        }catch(Exception e){event.accept("Préparation impossible · "+e.getClass().getSimpleName());}
    }
    void abort(){
        if(trial.armed){trial.disarm();event.accept("Automatisation désarmée");}
        if(trial.engaged)stopLeg("Arrêt manuel");
    }
    void unattended(){
        foreground=false;
        if(trial.armed||trial.engaged)abort();
    }
    void prepare(String id){
        trial.engaged=true;trial.dialed++;trial.key=id;trial.sid="";
        onTestStarted.run();
        if(automatic)relay.begin(root,id,trial.peer,pairedJid,trial.station,trial.code,now());
        TestAudio.arm(new TestAudio(root,id,!trial.station,trial.reference));
        event.accept("Essai "+trial.dialed+" · "+id+" · "+(trial.station?"station":"terrain"));
    }
    // All transitions run on the main looper. One coroutine job per attempt:
    // stopEchoTest() by itself does not complete the SDK's suspended await().
    private EchoRun echoRun;
    static String networkMos(double value){
        return value>=1&&value<=5?num(value,2):"";
    }
    void armEcho(Context ctx,File dir,boolean plan,int count,int pause){
        if(!ready||inCall||attempt||trial.armed||trial.engaged||!foreground||!measuring||
           LocalScore.testing||LocalScore.jobs.get()!=0){
            event.accept("Connexion et mesure au premier plan requises, hors appel");return;
        }
        try{
            root=dir;automatic=false;scoringContext=ctx.getApplicationContext();
            trial.startEcho(plan,count,pause,TestAudio.load(ctx,true),now());
            event.accept("Écho ALE · "+current.label+" · "+count+" essais max · 20 s max");
            TestAudio.last="Écho audio prêt";
        }catch(Exception e){event.accept("Préparation de l’écho impossible");}
    }
    boolean startLeg(String key){
        if(!trial.echo){
            prepare(key);dial(false,trial.target,trial.limit);
            if(!attempt){TestAudio.stop(scoringContext,false);relay.end(trial.key,false,now());trial.finish(false,false,now());trial.disarm();event.accept("Échec de numérotation");}
            return attempt;
        }
        try{
            if(!sdk.webRTC().getCalls().isEmpty()||sdk.telephony().getCallSessionsToDisplay().getSessionsToDisplay().length!=0){
                trial.disarm();event.accept("Écho refusé · autre appel présent");return false;
            }
            EchoRun run=new EchoRun();
            TestAudio audio=new TestAudio(root,key,true,trial.reference,true);
            reset();path="Écho ALE";state="Connexion à l’écho";dialAt=now();
            trial.engaged=true;trial.dialed++;trial.key=key;trial.sid="";
            onTestStarted.run();
            attempt=true;planned=trial.limit;clock(dialAt,trial.limit);
            echoRun=run;
            TestAudio.arm(audio);
            LocalScore.status="Écho en cours";LocalScore.detail=key;
            event.accept("Écho ALE · "+key+" · "+current.label);
            echoRun.start();return true;
        }catch(Exception|LinkageError e){
            if(echoRun!=null)echoRun.close("Écho indisponible · "+e.getClass().getSimpleName(),false);
            else {trial.disarm();event.accept("Service d’écho indisponible");}
            return false;
        }
    }
    private final class EchoRun implements Continuation<RainbowResult<CallQuality>> {
        final kotlinx.coroutines.CompletableJob job=kotlinx.coroutines.JobKt.Job((kotlinx.coroutines.Job)null);
        public CoroutineContext getContext(){return job.plus(kotlinx.coroutines.Dispatchers.getMain());}
        public void resumeWith(Object result){h.post(()->completeEcho(result));}
        void start(){
            Object res=sdk.echoTest().startEchoTest(this);
            if(res!=kotlin.coroutines.intrinsics.IntrinsicsKt.getCOROUTINE_SUSPENDED())resumeWith(res);
        }
        void completeEcho(Object res){
            if(echoRun!=this)return;
            boolean ok=res instanceof RainbowResult<?> r&&r.isSuccess();
            int code=res instanceof RainbowResult<?> r&&r.getError()!=null?r.getError().getCode():0;
            boolean audioDone=activeAt>0&&now()-activeAt>=7900;
            String message=ok?"Écho terminé":code==418&&audioDone?"Phase vidéo bloquée":
                "Écho ALE interrompu ou refusé"+(code>0?" · code "+code:"")+" · "+current.label;
            close(message,ok||audioDone);
        }
        void poll(WebRTC rtc,List<WebRTCCall> calls,boolean phoneBusy){
            if(phoneBusy||calls.size()>1){close("Écho annulé · appel concurrent",false);return;}
            if(calls.isEmpty()){
                if(seen)close("Fin du média d’écho",activeAt>0&&now()-activeAt>=7900);
                return;
            }
            WebRTCCall c=calls.get(0);
            if(!c.isEchoTestCall()||c.getHasVideo()||c.getInitiatedWithVideo()||c.getInitiatedWithShare()||
                (!trial.sid.isEmpty()&&!trial.sid.equals(c.getSid()))){
                close("Écho annulé · média inattendu",false);return;
            }
            call=c;trial.sid=c.getSid();seen=inCall=true;
            if(!c.isAudioConnected()){
                if(active)close("Audio de l’écho perdu",false);
                return;
            }
            if(!active){
                // EchoTestMgr muted all remote tracks at connection. Only restore
                // playback when this single, explicitly requested echo is present.
                rtc.muteOnlyDistant(false);
                active=true;attempt=false;activeAt=now();trial.picked++;
                state="Écho audio";TestAudio.go();
                event.accept("Écho connecté · "+(activeAt-dialAt)+" ms");
            }
            sampleStats(rtc);
            if(now()-activeAt>=9000||sdkCount>=9)close("Fin de la fenêtre audio",true);
        }
        void close(String reason,boolean keep){
            if(echoRun!=this)return;
            echoRun=null;cancelClock();
            if(!keep||activeAt==0)trial.disarm();
            if(seen)TestAudio.silenceTail=true;
            if(TestAudio.current!=null)TestAudio.current.started=false;
            job.cancel((java.util.concurrent.CancellationException)null);
            try{sdk.echoTest().stopEchoTest();}
            catch(Exception e){trial.disarm();event.accept("Vérifier la libération de l’écho");}
            event.accept(reason+" · "+trial.key+" · MOS réseau "+(mos.isEmpty()?"indisponible":mos));
            ending=keep;
            if(!keep)TestAudio.stop(scoringContext,false);
            finished();
            state=reason;previous=state;
        }
    }
    void schedule(){
        if(!trial.armed||LocalScore.testing)return;
        if(!foreground||!measuring||!ready||now()>=trial.expires){abort();return;}
        if(!trial.onPlan&&!trial.station&&!trial.engaged&&!inCall&&!attempt&&now()>=trial.next&&LocalScore.jobs.get()==0){
            startLeg(Trial.id());
        }
    }
    boolean canPlace(){
        return ready&&foreground&&measuring&&trial.onPlan&&trial.armed&&!trial.station&&!inCall&&!attempt&&!trial.engaged&&
            now()<trial.expires&&now()>=trial.next&&LocalScore.jobs.get()==0&&!LocalScore.testing;
    }
    boolean place(String key){
        if(!canPlace())return false;
        return startLeg(key);
    }
    boolean paired(WebRTCCall c){
        return c!=null&&c.getDistant()!=null&&trial.peer.equals(c.getDistant().getId())&&
          c.getRoomId()==null&&!c.isMediaPillar()&&!c.getInitiatedWithVideo()&&!c.getHasVideo()&&!c.getInitiatedWithShare();
    }
    void acceptTest(WebRTCCall c){
        if(!trial.armed||!trial.station||trial.engaged||!foreground||!measuring||!incoming||!paired(c)||
            !Trial.matches(trial.code,c.getSubject(),trial.peer,c.getDistant().getId()))return;
        String[] parts=c.getSubject().split("-");
        if(!trial.used.add(parts[1]))return;
        prepare(parts[1]);trial.sid=c.getSid();
        int cap=Math.min(trial.limit,Integer.parseInt(parts[2]));
        clock(now(),cap);
        try{sdk.webRTC().takeCall(c,false,false);event.accept("Décroché automatique autorisé · "+trial.key);}
        catch(Exception e){stopLeg("Erreur au décroché");}
    }
    Voice(Consumer<String> event){this(event,()->{});}
    Voice(Consumer<String> event,Runnable onTestStarted){
        this.event=event;this.onTestStarted=onTestStarted;relay=new ScoreRelay(event);
    }
    void login(Context ctx,String id,String secret,String email,String password){
        try {
            if(busy()){event.accept("Connexion déjà active ou en cours");return;}
            needMfa=false;
            if(!initialized){
                sdk=RainbowSdk.instance();
                sdk.initialize(ctx.getApplicationContext(),id,secret);
                initialized=true;
            }else{
                // Update the app key even on retry after a typo. The SDK singleton persists.
                com.ale.rainbowsdk.connection.manager.HttpAuthorizationUtil.INSTANCE.setAuthorizationApplicationCredentials(id,secret);
            }
            account="Connexion en cours…";waiting=true;until=now()+45000;
            Continuation<RainbowResult<Unit>> cb=new Continuation<RainbowResult<Unit>>(){
                public CoroutineContext getContext(){return EmptyCoroutineContext.INSTANCE;}
                public void resumeWith(Object result){h.post(()->complete(result));}
            };
            event.accept("Connexion Rainbow · "+current.label);
            Object result=current.connect(sdk.connection(),email,password,cb);
            if(result!=kotlin.coroutines.intrinsics.IntrinsicsKt.getCOROUTINE_SUSPENDED())complete(result);
        }catch(Throwable e){waiting=false;account="Connexion impossible · "+e.getClass().getSimpleName();event.accept(account);}
    }
    void complete(Object result){
        if(result instanceof RainbowResult<?> res && res.isSuccess())return;
        waiting=false;
        account="Connexion refusée";
        if(result instanceof RainbowResult<?> res && res.getError()!=null){
            int code=res.getError().getCode();
            if(code==418001||code==418002){needMfa=true;account="Code MFA requis · utiliser Code MFA";event.accept(account);return;}
            account+=" · ALE "+code;
        }
        event.accept(account+" · vérifier compte, accès et MFA");
    }
    void mfa(String code){
        if(!initialized||!needMfa||waiting){event.accept("Attendre la demande de code MFA");return;}
        try{
            waiting=true;until=now()+30000;
            Continuation<RainbowResult<Unit>> cb=new Continuation<RainbowResult<Unit>>(){
                public CoroutineContext getContext(){return EmptyCoroutineContext.INSTANCE;}
                public void resumeWith(Object result){h.post(()->complete(result));}
            };
            Object r=sdk.connection().signInWithMFACode(code,false,cb);
            if(r!=kotlin.coroutines.intrinsics.IntrinsicsKt.getCOROUTINE_SUSPENDED())complete(r);
        }catch(Throwable e){waiting=false;event.accept("Code non validé");}
    }
    void logout(){
        if(trial.armed||inCall||attempt||waiting){event.accept("Attendre la fin de la connexion ou de l’appel");return;}
        relay.clear();automatic=false;
        try{if(initialized){sdk.connection().signOut();initialized=false;}}catch(Throwable e){event.accept("Erreur de déconnexion ALE");return;}
        needMfa=false;
        account="Hors connexion";ready=waiting=false;reset();
    }
    void dial(boolean standard,String target,int duration){
        if(duration<10||duration>60){event.accept("Durée autorisée de 10 à 60 s");return;}
        if(!standard&&(!trial.engaged||trial.echo)){event.accept("Appairage requis");return;}
        if(standard&&!current.pbx()){event.accept("PBX indisponible en Sandbox");return;}
        if(!ready||inCall||attempt){event.accept("Connexion requise ou appel déjà en cours");return;}
        long began=now();
        try{
            if(standard){
                if(!target.matches("[0-9]{3,10}")||target.matches("112|911|999|114|115|119|191|196|197")){event.accept("Indiquer uniquement un poste de test interne");return;}
                if(!sdk.routing().isNomadicActivatedOnMyMobile()&&!(sdk.user().getConnectedUser() instanceof com.ale.rainbowsdk.contacts.model.Contact c&&c.hasRemoteExtension())){event.accept("PBX non configuré · activer le routage VoIP dans Rainbow");return;}
                PhoneNumber n=new PhoneNumber(target,PhoneNumber.PhoneNumberType.WORK);
                onTestStarted.run();
                sdk.telephony().makeCall(n,null,null);
            }else{
                var contact=sdk.contacts().getContactFromEmail(target);
                if(contact==null){event.accept("Contact absent · utiliser un compte déjà dans l’annuaire Rainbow synchronisé");return;}
                if(trial.engaged&&!trial.peer.equals(contact.getId())){event.accept("Identité du contact modifiée");return;}
                sdk.webRTC().makeCall(contact,false,false,Trial.label(trial.code,trial.key,duration));
            }
            reset();dialAt=began;clock(began,duration);deadline=Math.min(cut,dialAt+16000);attempt=true;planned=duration;path=standard?"PBX demandé":"Rainbow";
            event.accept("Appel sortant · "+path+" · "+duration+" s maximum, sonnerie comprise");
        }catch(Throwable e){event.accept("Échec d’appel · "+e.getClass().getSimpleName());}
    }
    void end(){
        if(trial.armed)trial.disarm();
        if(inCall||attempt||trial.engaged)stopLeg("Arrêt demandé");
    }
    void destroy(){
        end();
        // No more ticks will observe the asynchronous hang-up. Discard this
        // interrupted capture and keep the microphone muted until the SDK is idle.
        TestAudio audio=TestAudio.current;
        if(trial.engaged&&audio!=null&&trial.key.equals(audio.key)){
            TestAudio.silenceTail=true;
            TestAudio.stop(scoringContext,false);
        }
        relay.clear();
    }
    void stopLeg(String why){
        if(echoRun!=null){echoRun.close(why,why.startsWith("Limite")&&activeAt>0);return;}
        if(!ending)event.accept(why);
        cancelClock();ending=true;planned=0;hangAt=now();
        if(TestAudio.current!=null)TestAudio.current.started=false;
        try{
            if(pbx!=null)sdk.telephony().clearCall(pbx);
            else if(call!=null)sdk.webRTC().hangupCall(call);
            else if(attempt&&path.startsWith("PBX"))sdk.telephony().abortMakeCall();
            else if(attempt&&initialized){
                var live=sdk.webRTC().getCalls();
                if(live.size()==1&&live.get(0).getState()!=MediaState.RINGING_INCOMING)sdk.webRTC().hangupCall(live.get(0));
            }
        }catch(Throwable err){event.accept("Vérifier la libération de l’appel");}
        if(!seen&&!inCall)finished();
    }
    void finished(){
        cancelClock();
        boolean ok=activeAt>0;
        long duration=ok?now()-activeAt:0;
        event.accept((ending?"Fin demandée":"Fin distante · cause à vérifier")+(ok?" · "+duration+" ms":" · sans conversation"));
        if(trial.engaged){
            TestAudio.stop(scoringContext,ok);
            if(!trial.echo)relay.end(trial.key,ok,now());
            event.accept("Bilan "+trial.key+" · "+(ok?"conversation "+duration+" ms":"échec")+" · MOS ALE "+(mos.isEmpty()?"indisponible":mos));
            trial.finish(ok,ending,now());
            if(!trial.armed)event.accept(trial.info().replace('\n',' '));
        }
        serial++;seen=attempt=ending=active=incoming=inCall=false;planned=activeAt=dialAt=deadline=0;
        call=null;pbx=null;
    }
    static long now(){return SystemClock.elapsedRealtime();}
    void reset(){
        serial++;mos=rtt=buffer=jitter=lost=received=discard=concealed=samples=deltaConceal=pctLost=cuts=gapMs=rawRtt=codec=quality=warning=stream="";
        lastRaw=activeAt=dialAt=planned=requestedAt=0;preRecv=preLost=preSamples=preCon=preEvents=-1;preDuration=-1;sdkCount=0;ending=false;
    }
    void tick(){
        if(!initialized)return;
        try{
            var cs=sdk.connection().getState();
            boolean was=ready;
            ready=cs.isReady();
            if(ready){account="Connecté · "+current.label;waiting=needMfa=false;}
            else if(waiting&&now()>until){waiting=false;account="Connexion expirée · vérifier l’accès ALE";}
            else if(waiting)account="Connexion · "+cs.name();
            else if(was)account="Connexion perdue";
            if(ready!=was)event.accept(account);
            if(!ready&&was)relay.detach();
            if(automatic||!relay.jobs.isEmpty()){
                if(ready&&relay.api==null)relay.connect(sdk);
                relay.tick(now(),ready&&foreground&&relay.api!=null);
            }
            if(trial.armed&&(!ready||!foreground||!measuring))abort();
            if(!ready&&!inCall&&!attempt&&!TestAudio.silenceTail)return;
            WebRTC rtc=sdk.webRTC();
            var cps=rtc.getCalls();
            pbx=null;
            try {var sessions=sdk.telephony().getCallSessionsToDisplay().getSessionsToDisplay();
                if(sessions.length>0)pbx=sessions[0];} catch(Exception ignored){}
            if(echoRun!=null){echoRun.poll(rtc,cps,pbx!=null);return;}
            // A delayed echo must never become an ordinary or a paired call.
            for(WebRTCCall c:cps)if(c.isEchoTestCall()){
                rtc.hangupCall(c);return;
            }
            if(cps.isEmpty()&&pbx==null)TestAudio.silenceTail=false;
            call=pbx==null?null:pbx.getWebRTCCall();
            if(call==null&&!cps.isEmpty())call=cps.get(0);
            if(trial.engaged&&!trial.sid.isEmpty()){
                call=rtc.getCallBySid(trial.sid);
                if(call==null){finished();return;}
                if(pbx!=null||cps.size()!=1||(!ending&&!paired(call))){
                    pbx=null;TestAudio.stop(scoringContext,false);trial.disarm();stopLeg("Fin de l’essai · contexte média modifié");return;
                }
            }
            MediaState st=pbx!=null?pbx.getState():(call!=null?call.getState():null);
            inCall=pbx!=null||call!=null;
            incoming=st==MediaState.RINGING_INCOMING; active=st==MediaState.ACTIVE;
            if(inCall&&!seen){
                if(!attempt){reset();path=pbx!=null?"PBX":"Rainbow";clock(now(),60);}
                seen=true;
            }
            if(trial.engaged&&trial.sid.isEmpty()&&inCall){
                if(cps.size()!=1||pbx!=null||!paired(call)||incoming){
                    TestAudio.stop(scoringContext,false);relay.end(trial.key,false,now());trial.disarm();trial.finish(false,false,now());
                    event.accept("Essai annulé · appel concurrent ou identité différente");
                    attempt=false;if(!incoming)stopLeg("Libération de l’appel sortant");return;
                }
                trial.sid=call.getSid();
            }
            if(incoming&&pbx==null&&cps.size()==1&&!ending)acceptTest(call);
            if(inCall&&pbx!=null)path=call==null?"PBX · média à vérifier":"PBX WebRTC";
            if(inCall&&active&&activeAt==0&&!ending){
                activeAt=now();attempt=false;
                if(trial.engaged){trial.picked++;TestAudio.go();event.accept("Audio "+trial.key+" · "+(trial.station?"mont":"desc"));}
                event.accept("Décroché · "+path+(dialAt>0?" · établissement "+(activeAt-dialAt)+" ms":""));
            }
            if(seen&&!inCall){finished();}
            else if(ending&&inCall&&now()-hangAt>=750){stopLeg("Relance de la libération");}
            else if(!ending&&cut>0&&now()>=cut)stopLeg("Limite de durée");
            else if(!ending&&attempt&&now()>=deadline)stopLeg("Pas de décroché dans le délai");
            if(trial.engaged&&activeAt>0&&!ending&&now()-activeAt>6500){
                TestAudio a=TestAudio.current;
                if(a==null||!a.accepted||a.invalid||a.emitted==0){trial.disarm();TestAudio.stop(scoringContext,false);stopLeg("Pilote audio absent · vérifier les deux V2");}
            }
            schedule();
            if(echoRun!=null)return;
            state=incoming?"Appel entrant":active?"En communication":inCall?(st==null?"Établissement":st.name()):attempt?"Numérotation":"En attente";
            if(!state.equals(previous)){if(!previous.isEmpty())event.accept(state);previous=state;}
            if(call==null||!active)return;
            sampleStats(rtc);
        }catch(Throwable e){
            warning="ALE · "+e.getClass().getSimpleName();
            if(echoRun!=null)echoRun.close(warning,false);
        }
    }
    private void sampleStats(WebRTC rtc){
        try{
            var s=rtc.getCallStatistics();
            if(s!=null&&s.getNumberOfStats()>0){
                sdkCount=s.getNumberOfStats();codec=s.getAudioCodecName();
                String score=networkMos(s.getMeanMOS());if(!score.isEmpty())mos=score;rtt=num(s.getMeanRTT(),0);
                buffer=num(s.getMeanJitter(),1);
                if(lastRaw==0){received=num(s.getAudioPacketsReceived(),0);lost=num(s.getAudioPacketsLost(),0);discard=num(s.getAudioPacketsDiscarded(),0);}
                quality=call.getCallQuality().getAudioQuality().name();
            }
            if(rtc instanceof TelephonyMgr mgr && now()-requestedAt>=480){
                var session=mgr.getSessionBySid(call.getSid());
                if(session!=null){
                    long id=serial,stamp=requestedAt=now();
                    session.getPeerConnection().getStats(report->h.post(()->{if(id==serial&&stamp>lastRaw&&active)consume(report,stamp);}));
                }
            }
        }catch(Throwable e){warning="ALE · "+e.getClass().getSimpleName();}
    }
    static String num(double n,int decimals){return Double.isFinite(n)?String.format(Locale.US,"%."+decimals+"f",n):"";}
    static double value(Map<String,Object> map,String key){Object v=map.get(key);return v instanceof Number n?n.doubleValue():Double.NaN;}
    static long count(Map<String,Object> m,String k){Object v=m.get(k);return v instanceof Number n?n.longValue():-1;}
    void consume(RTCStatsReport report,long stamp){
        try{
            RTCStats best=null;
            for(RTCStats stat:report.getStatsMap().values()){
                Map<String,Object> m=stat.getMembers();
                if(!"audio".equals(m.get("kind"))&&!"audio".equals(m.get("mediaType")))continue;
                if(stat.getType().equals("remote-inbound-rtp"))rawRtt=num(value(m,"roundTripTime")*1000,1);
                if(stat.getType().equals("inbound-rtp")&&(best==null||count(m,"packetsReceived")>count(best.getMembers(),"packetsReceived")))best=stat;
            }
            if(best==null)return;
            Map<String,Object> m=best.getMembers();
            long rx=count(m,"packetsReceived"),ls=count(m,"packetsLost"),sc=count(m,"totalSamplesReceived"),cc=count(m,"concealedSamples"),ev=count(m,"interruptionCount");
            double dur=value(m,"totalInterruptionDuration");
            if(!best.getId().equals(stream)){stream=best.getId();preRecv=preLost=preSamples=preCon=preEvents=-1;preDuration=-1;}
            jitter=num(value(m,"jitter")*1000,1);lastRaw=stamp;
            received=rx<0?"":""+rx;lost=ls<0?"":""+ls;discard=num(value(m,"packetsDiscarded"),0);
            samples=sc<0?"":""+sc;concealed=cc<0?"":""+cc;
            pctLost=ratio(rx,preRecv,ls,preLost,true);deltaConceal=ratio(sc,preSamples,cc,preCon,false);
            gapMs=num(dur*1000,0);cuts=ev<0?"":""+ev;
            if(walk!=null&&walk.enabled&&active){
                long nc=preEvents>=0&&ev>=preEvents?ev-preEvents:-1;
                long diff=preDuration>=0&&dur>=preDuration?Math.round((dur-preDuration)*1000):-1;
                walk.sound(new Walk.Sound(stamp,walk.media(this),nc,diff,pctLost,jitter,deltaConceal));
            }
            if((preEvents>=0&&ev>preEvents)||(preDuration>=0&&dur>preDuration))
                event.accept("Interruption WebRTC signalée"+(preDuration>=0&&dur>preDuration?" · "+num((dur-preDuration)*1000,0)+" ms":""));
            if(preRecv>=0&&rx==preRecv&&preCon>=0&&cc>preCon)event.accept("RX sans paquet et compensation audio sur le dernier intervalle");
            preRecv=rx;preLost=ls;preCon=cc;preSamples=sc;preEvents=ev;preDuration=dur;
        }catch(Exception e){warning="Statistiques partielles";}
    }
    static String ratio(long total,long prev,long part,long old,boolean add){
        if(prev<0||old<0||total<prev||part<old)return "";
        long den=total-prev+(add?part-old:0);
        return den>0?num(100d*(part-old)/den,2):"";
    }
}
