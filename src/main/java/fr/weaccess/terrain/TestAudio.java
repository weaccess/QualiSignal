package fr.weaccess.terrain;

import android.content.Context;
import android.media.AudioFormat;
import org.webrtc.audio.JavaAudioDeviceModule.*;
import java.io.*;
import java.nio.*;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Opt-in test channel. Outside a paired test, callbacks just delegate to WebRTC's client. */
public final class TestAudio {
    static volatile TestAudio current;
    static volatile Context scoringContext;
    static final ExecutorService disk=Executors.newSingleThreadExecutor();
    static final AtomicInteger writes=new AtomicInteger();
    static volatile boolean txInstalled,rxInstalled,silenceTail;
    static volatile String last="";
    final String key,dir;
    final short[] phrase;
    final boolean mobile,echo;
    final File root;
    final short[] incoming=new short[16000*61];
    volatile boolean started,accepted,invalid;
    volatile int received,emitted;
    long txFrames;
    int txRate,rxRate,step,hits;
    long rxFrames;
    final int[] pilot={720,1320,720,1320};
    static short[] load(Context ctx,boolean mobile)throws IOException{
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        try(InputStream f=ctx.getAssets().open(mobile?"mont.pcm":"desc.pcm")){
            byte[] buf=new byte[8192];int n;while((n=f.read(buf))>0)o.write(buf,0,n);
        }
        byte[] raw=o.toByteArray();short[] clip=new short[raw.length/2];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(clip);
        return clip;
    }
    TestAudio(File root,String key,boolean mobile,short[] phrase){
        this(root,key,mobile,phrase,false);
    }
    TestAudio(File root,String key,boolean mobile,short[] phrase,boolean echo){
        this.echo=echo;
        this.root=root;this.key=key;this.mobile=mobile;this.phrase=phrase;
        dir=echo?"echo":mobile?"desc":"mont";
        if(!key.matches("[a-f0-9]{12}"))throw new IllegalArgumentException();
    }
    static void arm(TestAudio a){last="Attente du média";current=a;}
    static void go(){TestAudio a=current;if(a!=null){last="Synchronisation audio";a.started=true;}}
    static void stop(boolean keep){
        TestAudio a=current;current=null;
        if(a==null)return;
        a.started=false;
        if(a.echo){
            // Never store or export a recording from an echo call.
            LocalScore.echo(scoringContext,a,keep);
            return;
        }
        if(!keep||a.invalid||!a.accepted||a.received<16000*5){
            if(scoringContext!=null){
                LocalScore.status=LocalScore.label(a.mobile)+" · aucune note";
                LocalScore.detail=a.key+" · pas de WAV exploitable";
            }
            last="Pas de WAV · "+(!keep?"essai interrompu":a.invalid?"format variable":!a.accepted?"pilote distant absent":"essai court");return;
        }
        int end=a.received;writes.incrementAndGet();
        LocalScore.afterCall(scoringContext,a,end);
        disk.execute(()->{
            File f=new File(a.root,a.key+"_"+a.dir+".wav");
            try{writeWav(f,a.incoming,end);last="WAV local · "+a.dir+" · "+a.key;}
            catch(IOException e){f.delete();last="Échec du stockage WAV";}
            finally{writes.decrementAndGet();}
        });
    }
    public static AudioBufferCallback chain(AudioBufferCallback other){
        txInstalled=true;
        return (b,fmt,ch,rate,n,t)->{
            long result=other==null?0:other.onBuffer(b,fmt,ch,rate,n,t);
            TestAudio a=current;
            if(a!=null)a.send(b,fmt,ch,rate,n);
            else if(silenceTail)for(int i=0;i<Math.min(n,b.limit());i++)b.put(i,(byte)0);
            return result;
        };
    }
    public static PlaybackSamplesReadyCallback chain(PlaybackSamplesReadyCallback other){
        rxInstalled=true;
        return s->{if(other!=null)other.onWebRtcAudioTrackSamplesReady(s);
            TestAudio a=current;if(a!=null&&a.started)a.receive(s);};
    }
    // A reference replaces the local microphone only in test mode. Never mix the room into the test.
    void send(ByteBuffer b,int fmt,int ch,int rate,int n){
        if(fmt!=AudioFormat.ENCODING_PCM_16BIT||ch<1||ch>2||rate<8000||rate>96000||n>b.limit()||
            (txRate!=0&&txRate!=rate))invalid=true;
        int len=Math.min(n,b.limit());
        if(!started||invalid){for(int i=0;i<len;i++)b.put(i,(byte)0);return;}
        txRate=rate;
        for(int i=0;i+2*ch<=len;i+=2*ch){
            long scaled=txFrames++*16000;int sample=(int)(scaled/rate);short v=signal(sample,scaled%rate,rate);
            for(int j=0;j<ch;j++){b.put(i+2*j,(byte)v);b.put(i+2*j+1,(byte)(v>>8));}
        }
        emitted=(int)(txFrames*16000/rate);
    }
    short signal(int p,long rem,int rate){
        int u=p-(echo?6400:16000);
        if(u>=0&&u<4*3200){
            int f=pilot[u/3200]+(mobile?160:0);
            double env=Math.min(1,Math.min(u%3200,3199-u%3200)/100.0);
            return (short)(5400*env*Math.sin(2*Math.PI*f*(p+rem/(double)rate)/16000));
        }
        int rel=p-(echo?2:mobile?13:4)*16000;
        if(rel<0||rel>=54*16000)return 0;
        int k=rel%(18*16000);
        if(k>=phrase.length-1)return 0;
        return (short)(phrase[k]+(phrase[k+1]-phrase[k])*rem/rate);
    }
    // Qualify a four-tone marker emitted by the other role before keeping test samples.
    double power(int pos,int freq){
        double q1=0,q2=0,c=2*Math.cos(2*Math.PI*freq/16000);
        for(int i=pos-160;i<pos;i++){
            double q0=incoming[i]+c*q1-q2;q2=q1;q1=q0;
        }
        return q1*q1+q2*q2-c*q1*q2;
    }
    void marker(int pos){
        if(accepted||pos>16000*5)return;
        int freq=pilot[step]+(echo||!mobile?160:0);
        double energy=1;
        for(int i=pos-160;i<pos;i++){double x=incoming[i];energy+=x*x;}
        if(energy>160*35*35&&power(pos,freq)>0.21*160*energy){
            if(++hits>=6){hits=0;if(++step==4){accepted=true;last="Pilote reçu · "+dir+" · "+key;}}
        }else hits=0;
    }
    void receive(AudioSamples s){
        int rate=s.getSampleRate(),ch=s.getChannelCount();byte[] raw=s.getData();
        if(s.getAudioFormat()!=2||ch<1||ch>2||rate<8000||rate>96000||(rxRate!=0&&rxRate!=rate)){invalid=true;return;}
        rxRate=rate;int count=received;
        for(int i=0;i+2*ch<=raw.length;i+=2*ch){
            int x=(short)((raw[i]&255)|(raw[i+1]<<8));
            if(ch==2)x=(x+(short)((raw[i+2]&255)|(raw[i+3]<<8)))/2;
            // Box low-pass when downsampling 48 or 32 kHz. PCM16 mono output.
            acc+=x;weight++;
            long target=(++rxFrames)*16000/rate;
            if(count<target){
                short sample=(short)(acc/weight);weight=acc=0;
                while(count<target&&count<incoming.length){
                    if(!accepted&&count>=80000){received=count;invalid=true;return;}
                    incoming[count++]=sample;
                    if(count%160==0)marker(count);
                }
            }
        }
        received=count;
    }
    int acc,weight;
    static void writeWav(File f,short[] a,int n)throws IOException{
        ByteBuffer head=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        head.putInt(0x46464952).putInt(36+2*n).putInt(0x45564157).putInt(0x20746d66).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(16000).putInt(32000)
            .putShort((short)2).putShort((short)16).putInt(0x61746164).putInt(2*n);
        try(OutputStream o=new BufferedOutputStream(new FileOutputStream(f))){
            o.write(head.array());byte[] buf=new byte[8192];
            for(int i=0;i<n;){
                int j=0;while(j<buf.length&&i<n){short s=a[i++];buf[j++]=(byte)s;buf[j++]=(byte)(s>>8);}
                o.write(buf,0,j);
            }
        }
    }
}
