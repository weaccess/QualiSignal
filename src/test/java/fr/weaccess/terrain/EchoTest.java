package fr.weaccess.terrain;

import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.file.Files;
import android.graphics.Bitmap;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.webrtc.audio.JavaAudioDeviceModule.AudioSamples;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,36})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class EchoTest {
    static final String ID="abcdef012345";
    @After public void cleanup(){TestAudio.current=null;}
    @Test public void validNetworkValuesOnly(){
        for(double x:new double[]{0,.99,-3,Double.NaN,Double.POSITIVE_INFINITY,5.01})
            assertEquals("",Voice.networkMos(x));
        assertEquals("4.25",Voice.networkMos(4.25));
        assertEquals("1.00",Voice.networkMos(1));
    }
    @Test public void unattendedStopsAndPairedResets(){
        Voice v=new Voice(s->{});
        v.foreground=v.ready=v.measuring=true;
        Trial t=v.trial;
        t.startEcho(true,2,5,new short[]{1},Voice.now());
        assertTrue(t.echo&&v.canPlace());assertFalse(t.station);
        t.engaged=true;t.dialed=1;t.finish(true,true,Voice.now());
        assertFalse(v.canPlace());assertTrue(t.armed);assertEquals(20,t.limit);
        assertTrue(Trial.cutoff(0,t.limit)<=20000);
        v.unattended();assertFalse(t.armed);assertNull(t.reference);
        t.start(false,"x","peer","123456",2,60,8,new short[]{0},0);
        assertFalse(t.echo);assertFalse(t.onPlan);
    }
    @Test public void noDirectOrdinaryCall(){
        ArrayList<String> events=new ArrayList<>();
        Voice v=new Voice(events::add);v.ready=true;v.dial(false,"x",30);
        assertTrue(events.get(0).contains("Appairage"));assertFalse(v.attempt);
    }
    static TestAudio simulate(boolean silent,int ticks,int latency)throws Exception{
        var app=RuntimeEnvironment.getApplication();
        TestAudio a=new TestAudio(app.getCacheDir(),ID,true,TestAudio.load(app,true),true);
        TestAudio.arm(a);TestAudio.go();
        var tx=TestAudio.chain((org.webrtc.audio.JavaAudioDeviceModule.AudioBufferCallback)null);
        var rx=TestAudio.chain((org.webrtc.audio.JavaAudioDeviceModule.PlaybackSamplesReadyCallback)null);
        byte[][] delay=new byte[latency][960];
        for(int i=0;i<ticks;i++){
            byte[] data=new byte[960];
            tx.onBuffer(ByteBuffer.wrap(data),2,1,48000,960,0);
            rx.onWebRtcAudioTrackSamplesReady(new AudioSamples(2,1,48000,delay[i%latency]));
            if(!silent)delay[i%latency]=data;
        }
        TestAudio.current=null;return a;
    }
    @Test public void delayedLoopbackFindsOwnPhrase()throws Exception{
        TestAudio a=simulate(false,885,24);
        assertEquals("echo",a.dir);assertTrue(a.accepted);
        Speech engine=LocalScore.engine(RuntimeEnvironment.getApplication(),false);
        var r=LocalScore.matchEcho(a,engine);
        assertEquals("OK",r.reason);assertEquals(35840,r.start,3);
        assertNotNull(r.features);assertEquals(84,r.features.length);
        for(double x:r.features)assertTrue(Double.isFinite(x));
    }
    @Test public void rejectSilenceTruncationNoiseAndWrongSpeech()throws Exception{
        var app=RuntimeEnvironment.getApplication();Speech s=LocalScore.engine(app,false);
        TestAudio a=simulate(true,880,20);
        assertFalse(a.accepted);assertNull(LocalScore.matchEcho(a,s).features);
        a=simulate(false,650,13);assertTrue(a.accepted);assertNull(LocalScore.matchEcho(a,s).features);
        a=simulate(false,890,15);
        Arrays.fill(a.incoming,30000,a.received,(short)0);
        assertNull(LocalScore.matchEcho(a,s).features);
        short[] other=TestAudio.load(app,false);
        System.arraycopy(other,0,a.incoming,32000,other.length);
        assertNull(LocalScore.matchEcho(a,s).features);
        Random rand=new Random(14);
        for(int i=32000;i<a.received;i++)a.incoming[i]=(short)rand.nextInt(30000);
        assertNull(LocalScore.matchEcho(a,s).features);
    }
    @Test public void echoReportAndWalkNeverCountDirections()throws Exception{
        Survey s=new Survey(RuntimeEnvironment.getApplication());s.begin("Simulation");s.directory().mkdirs();
        SitePoint p=new SitePoint(1,.5f,.5f,ID,"00:01",1000);
        p.metrics.echo=true;p.metrics.ale=p.ale="4.25";p.metrics.rtt="40";p.metrics.loss="0.35";p.connected=true;
        LocalScore.save(s.directory(),ID,"echo",ID+";echo;1;2.240;3.670;OK\n");
        p.end(10000,false);p.finishScore(s.directory());
        assertEquals(4.25,Plot.score(p.pin,Plot.ALE),.001);assertEquals(3.67,Plot.score(p.pin,Plot.ECHO),.001);
        assertTrue(p.desc().isEmpty()&&p.mont().isEmpty()&&p.minimum().isEmpty());
        assertFalse(p.apply(new double[]{4,4,4},"ZIP"));
        s.sites.add(p);s.points.add(p.pin);assertEquals(List.of("ALE","ECHO"),new PlanReport(s,Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888)).mapNames());
        s.walk.enable(s.start,s.start);
        Walk.Leg leg=new Walk.Leg(ID,s.start);leg.metrics.echo=true;leg.active=s.start+1000;leg.end=s.start+10000;
        leg.read(s.directory());s.walk.calls.put(ID,leg);assertEquals("3.67",leg.metrics.round);
        assertFalse(s.walk.apply(ID,new double[]{4,4,4}));assertEquals("",leg.desc());
        s.close();s.pdf(Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888));
        for(String name:new String[]{"points.csv","appels_marche.csv"}){
            List<String> rows=Files.readAllLines(new File(RasterPdf.tables(s.directory()),name).toPath());
            assertEquals(2,rows.size());assertEquals(rows.get(0).split(";",-1).length,rows.get(1).split(";",-1).length);
            assertTrue(rows.get(1).contains(";echo;3.67;OK;"));
        }
        assertTrue(LocalScore.history(s.directory()).contains("Aller-retour"));
        assertFalse(LocalScore.history(s.directory()).contains("Montant"));
        File dest=new File(s.root,s.base+".zip");
        MainActivity.bundle(dest,new FileOutputStream(dest));
        try(var z=new java.util.zip.ZipFile(dest)){
            assertNotNull(z.getEntry("visqol.csv"));assertNull(z.getEntry(ID+"_echo.wav"));
            assertNotNull(z.getEntry(s.base+".pdf"));assertNotNull(z.getEntry("appels_marche.csv"));
        }
        SitePoint pair=new SitePoint(2,.2f,.2f,"000000000001","00:02",2000);
        pair.down[0]=4;pair.up[0]=3;pair.updatePin();
        s.sites.add(pair);s.points.add(pair.pin);
        assertEquals(List.of("DOWN","UP","MIN","ALE","ECHO"),
            new PlanReport(s,Bitmap.createBitmap(600,400,Bitmap.Config.ARGB_8888)).mapNames());
    }
    @Test public void invalidEchoPreservesAle()throws Exception{
        var dir=RuntimeEnvironment.getApplication().getCacheDir();
        LocalScore.save(dir,ID,"echo",ID+";echo;1;;;silence\n");
        SitePoint p=new SitePoint(1,.1f,.1f,ID,"",1);
        p.metrics.echo=true;p.connected=true;p.metrics.ale=p.ale="3.90";
        p.end(9000,false);p.finishScore(dir);
        assertEquals("ALE seul",p.state);assertTrue(Float.isNaN(Plot.score(p.pin,Plot.ECHO)));
        assertEquals(3.9,Plot.score(p.pin,Plot.ALE),.01);assertTrue(p.summary().contains("silence"));
    }
}
