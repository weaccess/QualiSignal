package fr.weaccess.terrain;
import android.app.Application;
import android.graphics.*;
import android.view.*;
import android.os.*;
import java.util.*;
import java.nio.file.Files;
import java.io.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,36},qualifiers="w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TerrainTest {
    @Test public void screenAndExport() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions("android.permission.ACCESS_COARSE_LOCATION","android.permission.ACCESS_FINE_LOCATION","android.permission.READ_PHONE_STATE");
        var controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=controller.get();
        shadowOf(Looper.getMainLooper()).idle();
        a.toggle.performClick();
        assertTrue(a.survey.running());
        shadowOf(Looper.getMainLooper()).idleFor(1500,TimeUnit.MILLISECONDS);
        for(int p:new int[]{0,1,2,3,4}){
            a.nav[p].performClick();assertEquals(p,a.page);
            a.root.measure(View.MeasureSpec.makeMeasureSpec(1080,1073741824),View.MeasureSpec.makeMeasureSpec(2220,1073741824));
            a.root.layout(0,0,1080,2220);assertTrue(a.body.getHeight()>50);
            Bitmap screen=Bitmap.createBitmap(1080,2220,Bitmap.Config.ARGB_8888);a.root.draw(new Canvas(screen));
            try(FileOutputStream stream=new FileOutputStream("build/screen-"+p+".png")){screen.compress(Bitmap.CompressFormat.PNG,100,stream);}
        }
        Survey s=a.survey;
        a.flag("Essai;test");a.image=Bitmap.createBitmap(420,420,Bitmap.Config.ARGB_8888);
        s.point(0.2f,0.3f,a.radio);s.point(0.4f,0.6f,a.radio);
        a.toggle.performClick();assertFalse(s.running());
        for(int j=0;j<100&&a.reporting;j++){Thread.sleep(30);shadowOf(Looper.getMainLooper()).idle();}
        assertFalse(a.reporting);assertEquals("",s.error);
        assertTrue(new File(s.root,s.base+".pdf").length()>20);
        Files.copy(new File(s.root,s.base+".pdf").toPath(),new File("build/preview-"+Build.VERSION.SDK_INT+".pdf").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        List<String> lines=Files.readAllLines(s.file.toPath());assertTrue(lines.size()>5);
        for(String line:lines)assertEquals(line,lines.get(0).split(";",-1).length,line.split(";",-1).length);
        assertTrue(lines.stream().anyMatch(x->x.contains("POINT")));
        assertEquals(1,s.markers);controller.pause().stop().destroy();
    }
    @Test public void offlineRadio() {
        var c=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=c.get();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("",a.radio.rsrp);assertFalse(a.voice.ready);assertFalse(a.survey.running());
        assertEquals("2.00",Voice.ratio(198,100,2,0,true));
        assertEquals("5.00",Voice.ratio(2100,1100,80,30,false));
        assertEquals("",Voice.ratio(2,225,2,5,true));
        assertEquals("",Voice.ratio(0,0,0,0,true));c.pause().stop().destroy();
    }
    @Test public void offlineSdkInit(){
        var sdk=com.ale.rainbowsdk.RainbowSdk.instance();
        sdk.initialize(RuntimeEnvironment.getApplication(),"local-fixture","local-fixture");
        assertNotNull(sdk.connection());
        assertNotNull(sdk.webRTC());var relay=new ScoreRelay(t->{});sdk.im().registerListener(relay);sdk.im().unregisterListener(relay);
        assertNull(sdk.webRTC().getCallStatistics());
    }
    @Test public void sdkClasses() throws Exception{
        for(String name:new String[]{"com.ale.rainbowsdk.webrtc.manager.TelephonyMgr","com.ale.rainbowsdk.webrtc.model.Statistics","com.ale.rainbowsdk.RainbowSdk","org.webrtc.PeerConnection","com.ale.rainbowsdk.Infrastructure","com.ale.rainbowsdk.im.xmpp.RawReactionConverter","com.ale.rainbowsdk.push.Push"}){
            Class.forName(name,false,TerrainTest.class.getClassLoader()).getDeclaredMethods();
        }
    }
    @Test public void rtpStats(){
        ArrayList<String> log=new ArrayList<>(); Voice v=new Voice(log::add);
        for(int i=0;i<2;i++){
            Map<String,Object> audio=new HashMap<>();
            audio.put("kind","audio");audio.put("packetsReceived",30+98*i);audio.put("packetsLost",2*i);
            audio.put("totalSamplesReceived",24000*(i+1));audio.put("concealedSamples",1200*i);
            audio.put("jitter",0.018);audio.put("interruptionCount",i);audio.put("totalInterruptionDuration",i*0.17);
            Map<String,org.webrtc.RTCStats> stats=new HashMap<>();
            stats.put("a",new org.webrtc.RTCStats(i,"inbound-rtp","a",audio));
            stats.put("b",new org.webrtc.RTCStats(i,"remote-inbound-rtp","b",Map.of("kind","audio","roundTripTime",0.064)));
            v.consume(new org.webrtc.RTCStatsReport(i,stats),100+i);
            if(i==0)assertEquals("",v.pctLost);
        }
        assertEquals("2.00",v.pctLost);assertEquals("5.00",v.deltaConceal);
        assertEquals("18.0",v.jitter);assertEquals("64.0",v.rawRtt);
        assertEquals("170",v.gapMs);assertEquals(1,log.size());
    }
    @Test public void cellChanges()throws IOException {
        Application ctx=RuntimeEnvironment.getApplication();
        Survey s=new Survey(ctx);Radio r=new Radio(ctx); Voice v=new Voice(s::event);
        s.begin("Test");r.rsrp="-88";r.pci="207";r.key="207";r.measured=Voice.now()+2;
        s.sample(r,v,null);s.sample(r,v,null);
        assertEquals(1,s.fresh);assertEquals(0,s.changes);
        r.pci="205";r.key="205";r.rsrp="-112";r.measured++;
        s.sample(r,v,null);assertEquals(1,s.changes);assertEquals("50.0 %",s.coverage());
        r.clear();s.sample(r,v,null);r.pci="207";r.key="207";r.measured=Voice.now()+4;
        s.sample(r,v,null);assertEquals(1,s.changes);s.finish();
    }
    @Test public void loginTargets(){
        List<String> hosts=new ArrayList<>();
        Class<?> api=com.ale.rainbowsdk.connection.Connection.class;
        var client=(com.ale.rainbowsdk.connection.Connection)java.lang.reflect.Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},(proxy,method,argv)->{
            assertEquals("signIn",method.getName());assertEquals(4,argv.length);
            hosts.add((String)argv[2]);return null;
        });
        Environment.SANDBOX.connect(client,"a@local.test","dummy",null);
        Environment.PRODUCTION.connect(client,"b@local.test","dummy",null);
        assertEquals(List.of("sandbox.openrainbow.com","openrainbow.com"),hosts);
        assertEquals("",Environment.PRODUCTION.defaultId);
        assertEquals("",Environment.SANDBOX.defaultId);
    }
    @Test public void environmentSelection(){
        var c=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=c.get();a.show(1);
        assertEquals(Environment.SANDBOX,a.voice.environment());assertFalse(a.via.isEnabled());
        a.voice.dial(true,"300",15);
        assertTrue(a.survey.logs.get(0).contains("PBX indisponible"));
        a.number.setText("test@local.test");a.productionTab.performClick();
        assertEquals(Environment.PRODUCTION,a.voice.environment());assertTrue(a.via.isEnabled());
        assertEquals("",a.str(a.number));a.via.setChecked(true);a.number.setText("310");
        a.voice.ready=true;a.sandboxTab.performClick();assertEquals(Environment.PRODUCTION,a.voice.environment());
        a.voice.ready=false;a.sandboxTab.performClick();assertFalse(a.via.isChecked());assertFalse(a.via.isEnabled());
        assertEquals("",a.str(a.number));assertEquals(Environment.SANDBOX,a.voice.environment());
        c.pause().stop().destroy();
    }
    @Test public void credentialDialog(){
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.READ_PHONE_STATE","android.permission.RECORD_AUDIO","android.permission.BLUETOOTH_CONNECT");
        var c=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=c.get();a.show(1);
        for(Environment env:Environment.values()){
            a.selectServer(env);a.login();
            android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());
            assertTrue((dialog.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            ArrayList<android.widget.EditText> inputs=new ArrayList<>();collectInputs(dialog.getWindow().getDecorView(),inputs);
            assertEquals(4,inputs.size());assertEquals(env.defaultId,a.str(inputs.get(0)));
            for(int i=1;i<4;i++)assertEquals("",a.str(inputs.get(i)));
            dialog.dismiss();
        }
        a.selectServer(Environment.SANDBOX);c.pause().stop().destroy();
    }
    static void collectInputs(View v,List<android.widget.EditText> l){
        if(v instanceof android.widget.EditText e)l.add(e);
        if(v instanceof ViewGroup g)for(int j=0;j<g.getChildCount();j++)collectInputs(g.getChildAt(j),l);
    }
    @Test public void rememberProfile()throws Exception{
        var gen=javax.crypto.KeyGenerator.getInstance("AES");gen.init(256);
        var key=gen.generateKey();
        String[] data={"id","fake secret","test@example.invalid","   mot test éè  "};
        byte[] record=LoginStore.seal(key,"SANDBOX",data);
        assertArrayEquals(data,LoginStore.open(key,"SANDBOX",record));
        assertFalse(Arrays.equals(record,LoginStore.seal(key,"SANDBOX",data)));
        assertFalse(new String(record,java.nio.charset.StandardCharsets.ISO_8859_1).contains("fake secret"));
        assertThrows(java.security.GeneralSecurityException.class,()->LoginStore.open(key,"PRODUCTION",record));
        record[23]^=1;
        assertThrows(java.security.GeneralSecurityException.class,()->LoginStore.open(key,"SANDBOX",record));
    }
    @Test public void guardDeadline(){
        ArrayList<String> log=new ArrayList<>();Voice v=new Voice(log::add);
        long now=Voice.now();
        v.clock(now,60);
        assertEquals(58000L,v.cut-now);
        v.attempt=true;
        shadowOf(Looper.getMainLooper()).idleFor(15500,TimeUnit.MILLISECONDS);
        v.attempt=false;v.activeAt=Voice.now();v.inCall=true;
        shadowOf(Looper.getMainLooper()).idleFor(42499,TimeUnit.MILLISECONDS);
        assertTrue(log.isEmpty());
        shadowOf(Looper.getMainLooper()).idleFor(1,TimeUnit.MILLISECONDS);
        assertEquals(0,v.cut);assertTrue(log.get(0).startsWith("Limite"));
        assertThrows(IllegalArgumentException.class,()->Trial.cutoff(0,61));
        v.dial(false,"x",120);assertTrue(log.get(log.size()-1).contains("60 s"));
    }
    @Test public void campaignLimits(){
        Trial t=new Trial();short[] ref={0,1};
        t.start(false,"example","test","123456",2,60,8,ref,500);
        t.engaged=true;t.dialed=1;t.finish(false,false,1000);assertEquals(9000,t.next);
        assertEquals(1,t.failures);assertTrue(t.armed);
        t.engaged=true;t.dialed=2;t.finish(true,true,60000);
        assertFalse(t.armed);assertEquals("",t.code);
        assertThrows(IllegalArgumentException.class,()->t.start(false,"example","test","123456",1,61,10,ref,0));
    }
    @Test public void allowList(){
        String s=Trial.label("123456","123456789abc",60);
        assertTrue(Trial.matches("123456",s,"a","a"));
        assertFalse(Trial.matches("123456",s,"a","b"));
        assertFalse(Trial.matches("123456",s,"",""));
        assertFalse(Trial.matches("123457",s,"a","a"));
        assertFalse(Trial.matches("123456",Trial.label("123456","123456789abc",61),"a","a"));
        assertFalse(Trial.matches("123456",null,"a","a"));
    }
    @Test public void audioNoPilot()throws Exception{
        TestAudio a=new TestAudio(new File("build"),"000000000000",false,new short[100]);
        TestAudio.arm(a);TestAudio.go();
        var rx=TestAudio.chain((org.webrtc.audio.JavaAudioDeviceModule.PlaybackSamplesReadyCallback)null);
        for(int i=0;i<550;i++)rx.onWebRtcAudioTrackSamplesReady(new org.webrtc.audio.JavaAudioDeviceModule.AudioSamples(2,1,16000,new byte[320]));
        assertFalse(a.accepted);assertTrue(a.invalid);TestAudio.stop(null,true);
        assertFalse(new File("build/000000000000_mont.wav").exists());
    }
    @Test public void syntheticCall()throws Exception{
        File root=new File("build/check");root.mkdirs();
        String id="aa11bb22cc33";
        for(boolean mobile:new boolean[]{true,false}){
            TestAudio local=new TestAudio(root,id,mobile,TestAudio.load(RuntimeEnvironment.getApplication(),mobile));
            TestAudio remote=new TestAudio(root,id,!mobile,TestAudio.load(RuntimeEnvironment.getApplication(),!mobile));
            local.started=true;remote.started=true;
            byte[] buf=new byte[960];
            java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(buf);
            var tx=TestAudio.chain((org.webrtc.audio.JavaAudioDeviceModule.AudioBufferCallback)null);
            var rx=TestAudio.chain((org.webrtc.audio.JavaAudioDeviceModule.PlaybackSamplesReadyCallback)null);
            for(int j=0;j<5600;j++){
                TestAudio.current=remote;Arrays.fill(buf,(byte)88);
                tx.onBuffer(b,2,1,48000,buf.length,0);
                if(j<90)assertEquals(0,buf[12]);
                TestAudio.current=local;
                rx.onWebRtcAudioTrackSamplesReady(new org.webrtc.audio.JavaAudioDeviceModule.AudioSamples(2,1,48000,buf));
            }
            assertTrue(local.accepted);assertEquals(56*16000,local.received);assertFalse(local.invalid);
            TestAudio.stop(null,true);
            TestAudio.disk.submit(()->{}).get(5,TimeUnit.SECONDS);
            assertEquals(44+56*32000,new File(root,id+"_"+local.dir+".wav").length());
        }
        try(var stream=new FileOutputStream("build/check.zip")){MainActivity.bundle(new File("build/check.zip"),stream);}
        try(var z=new java.util.zip.ZipFile("build/check.zip")){assertEquals(2,z.size());}
    }

    @Test public void speechFrontend()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Speech s=LocalScore.engine(app,true);
        assertEquals(104791,s.ref.length);
        assertEquals(87398,LocalScore.engine(app,false).ref.length);
        double[] x=new double[12*16000];
        assertNull(s.analyse(x,4).features);
        assertNull(s.analyse(x,22).features);
        System.arraycopy(s.ref,0,x,68800,s.ref.length);
        Speech.Result r=s.analyse(x,4);
        assertEquals(68800,r.start);
        assertEquals(84,r.features.length);
        assertEquals(1.,r.features[0],.000001);
        assertEquals(85,LocalScore.inputs(r.features).size());
        assertTrue(LocalScore.inputs(r.features).containsKey("fvnsim10_20"));
        Arrays.fill(x,84800,100800,0.);
        double[] bad=s.analyse(x,4).features;
        assertTrue(Arrays.stream(bad,0,21).average().getAsDouble()<.99);
        try(var in=app.getAssets().open("speech.tflite")){
            byte[] hdr=new byte[8];assertEquals(8,in.read(hdr));
            assertEquals("TFL3",new String(hdr,4,4,"ASCII"));
        }
    }
    @Test public void scoreArchive()throws Exception{
        assertEquals(3.75,LocalScore.median(Arrays.asList(4.5,3.,4.,3.5)),.0001);
        assertTrue(Double.isNaN(LocalScore.median(Collections.emptyList())));
        File dir=new File("build/scoreTest");dir.mkdirs();
        Speech.Result r=new Speech.Result();r.mos=3.1289;r.start=67200;
        String id="112233445566",row=LocalScore.row(id,"mont",1,r);
        assertTrue(row.contains("4.200;3.129;OK"));
        LocalScore.save(dir,id,"mont",row);
        assertTrue(LocalScore.history(dir).contains("3,13"));
        try(var stream=new FileOutputStream("build/scoreTest.zip")){MainActivity.bundle(new File("build/scoreTest.zip"),stream);}
        try(var z=new java.util.zip.ZipFile("build/scoreTest.zip")){
            assertEquals(1,z.size());assertNotNull(z.getEntry("visqol.csv"));
        }
    }
    private static SitePoint.Reading lte(int pci,int dbm,long time){
        int f=pci%2==0?38200:37900;
        return new SitePoint.Reading(""+pci,""+f,""+(120000+pci),"00101","17","B38",""+dbm,""+(dbm < -105?-15:-9),""+Math.max(-8,dbm+107),time);
    }
    static List<SitePoint.Reading> neighborReadings(long now){
        return List.of(
            new SitePoint.Reading("207","37900","","","","B38","-96","-11","",now),
            new SitePoint.Reading("503","262143","","","","LTE","-98","-17","",now),
            new SitePoint.Reading("202","38200","","","","LTE","-99","-12","",now),
            new SitePoint.Reading("200","37900","","","","B38","-103","-9","",now),
            new SitePoint.Reading("208","37900","","","","B38","-117","-20","",now),
            new SitePoint.Reading("204","38200","","","","B38","","-14","",now));
    }

    @Test public void neighborGapsExcludeOldMissingAndDuplicateReadings(){
        var serving=lte(205,-103,6000);
        assertEquals(7,NeighborSignal.live(serving,lte(207,-96,6000),11000),0);
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(207,-96,6000),11001)));
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(207,-96,3999),6000)));
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(207,-96,6001),6000)));
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(207,-96,999),6000)));
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(205,-96,6000),6000)));
        assertTrue(Double.isNaN(NeighborSignal.live(serving,lte(207,0,6000),6000)));
        assertEquals("—",NeighborSignal.label(Double.NaN));
        assertEquals("+0.5",NeighborSignal.label(.5));
    }

    @Test public void neighborSummaryKeepsSmallGapsNeutralAndHighlightsFromFiveDb(){
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        Radio r=new Radio(app);
        r.pci="205";r.rsrp="-103";r.measured=1000;
        Bitmap page=Bitmap.createBitmap(595,50,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(page);
        for(int gap:new int[]{1,4,5,7}){
            r.cells.clear();
            r.cells.add(lte(207,-103+gap,1000));
            s.neighborPeak.observe(r,1000);
            assertEquals(gap,s.neighborPeak.gap,0);
            PlanReport.peak(canvas,s,0);
            assertEquals(gap>=5?NeighborSignal.HIGHLIGHT:PlanReport.PALE,page.getPixel(40,20));
        }
        page.recycle();
    }

    @Test public void neighborReportUsesMediansBeforePeaksAndKeepsLiveMaximum()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        s.begin("SIMULATION / Comparaison des cellules LTE");
        s.when="Site fictif   ·   Bâtiment 01";
        Radio r=new Radio(app);
        Voice v=new Voice(m->{});
        r.pci="205";r.freq="37900";r.ci="120205";r.plmn="00101";r.band="B38";
        r.key="205";r.route="Mobile";r.rsrq="-13";r.snr="7";
        int[][] levels={{-103,-96},{-90,-90,-103,-111},{-112,-97,-100,-103,-104}};
        for(int i=0;i<levels.length;i++){
            org.robolectric.shadows.ShadowSystemClock.advanceBy(20,TimeUnit.SECONDS);
            r.measured=Voice.now();r.rsrp=""+levels[i][0];r.cells.clear();
            if(i==0)r.cells.addAll(neighborReadings(r.measured));
            else for(int j=1;j<levels[i].length;j++)r.cells.add(lte(206+j,levels[i][j],r.measured));
            s.sample(r,v,null);
            var p=s.point(.15f+.21f*i,.3f,r);
            var rows=PlanReport.neighborRows(new PlanReport.Card(p,true));
            assertEquals(levels[i][1]-levels[i][0],rows.get(0).gap,0);
            if(i==2)assertEquals(4,rows.size());
        }
        assertEquals(15,s.neighborPeak.gap,0);
        assertEquals("207",s.neighborPeak.neighbor.pci);
        r.rsrp="-99";s.sample(r,v,null);
        assertEquals("-112",s.neighborPeak.service.p);
        assertTrue(s.walk.alerts.isEmpty());
        SitePoint p=new SitePoint(4,.8f,.3f,"000000000004","00:01:20",1000);
        for(int k=0;k<2;k++){
            long t=1000+1000*k;
            p.observe(lte(205,-100-k,t),List.of(lte(207,k==0?-80:-112,t),lte(208,k==0?-81:-123,t),
                lte(209,k==0?-83:-125,t),lte(210,-95-k,t)),t,"Mobile");
        }
        p.end(2100,false);
        assertEquals("207",p.neighbors().get(0).first.pci);
        var card=new PlanReport.Card(p,false);
        var rows=PlanReport.neighborRows(card);
        assertEquals("210",rows.get(0).cell.first.pci);
        assertEquals(5,rows.get(0).gap,0);
        assertEquals(4.5,rows.get(1).gap,0);
        assertEquals(-1.5,rows.get(2).gap,0);
        Bitmap page=Bitmap.createBitmap(595,200,Bitmap.Config.ARGB_8888);
        PlanReport.radio(new Canvas(page),card,0);
        assertEquals(NeighborSignal.HIGHLIGHT,page.getPixel(43,85));
        assertNotEquals(NeighborSignal.HIGHLIGHT,page.getPixel(43,101));
        page.recycle();
        s.sites.add(p);s.points.add(p.pin);
        for(int i=1;i<=3;i++)s.net.echo("192.0.2."+i,10+i,null,"","00:00:30","Repos","Mobile","");
        s.finish();s.elapsed=100000;s.pdf(null);
        File pdf=new File(s.root,s.base+".pdf");
        try(var out=new FileOutputStream("build/neighbors-"+Build.VERSION.SDK_INT+".pdf")){
            RasterPdf.export(pdf,out,Set.of());
        }
    }
    @Test public void planOnlyOnDemand(){
        Voice v=new Voice(m->{});
        v.ready=v.foreground=v.measuring=true;
        v.trial.start(false,"example","peer","123456",10,60,5,new short[]{0,1},Voice.now());
        v.trial.onPlan=true;
        v.schedule();v.schedule();
        assertTrue(v.canPlace());assertEquals(0,v.trial.dialed);
        v.trial.engaged=true;assertFalse(v.canPlace());
        v.trial.finish(true,true,Voice.now());
        assertFalse(v.canPlace());shadowOf(Looper.getMainLooper()).idleFor(5100,TimeUnit.MILLISECONDS);
        assertTrue(v.canPlace());v.schedule();assertEquals(0,v.trial.dialed);
        v.trial.disarm();assertFalse(v.canPlace());
    }
    @Test public void pointCellChanges(){
        SitePoint p=new SitePoint(1,.3f,.6f,"abcdef123456","00:00:01",10000);
        p.observe(lte(207,-90,9000),Collections.emptyList(),10000,"Mobile");
        assertNull(p.main());
        p.observe(lte(207,-100,10050),Arrays.asList(lte(206,-104,10050)),10100,"Mobile");
        p.observe(lte(207,-100,10050),Arrays.asList(lte(206,-104,10050)),10150,"Mobile");
        p.observe(lte(204,-110,11000),Arrays.asList(lte(203,-105,10050)),11100,"Mobile");
        p.observe(lte(207,-90,12000),Collections.emptyList(),12100,"Mobile");
        p.observe(lte(205,-60,12500),Collections.emptyList(),20000,"Mobile");
        assertEquals(2,p.serving.size());assertEquals(2,p.main().count);assertEquals("-95.0",p.main().p());
        assertEquals("207 → 204 → 207",p.chain());assertEquals(2,p.nearby.size());assertEquals(1,p.neighbors().get(0).count);
        p.end(21000,false);p.finishScore(new File("build/noscore"));
        assertTrue(p.desc().isEmpty());assertEquals("Non établi",p.state);
    }
    @Test public void stationMatch()throws Exception{
        ByteArrayOutputStream o=new ByteArrayOutputStream();
        try(var z=new java.util.zip.ZipOutputStream(o)){
            z.putNextEntry(new java.util.zip.ZipEntry("visqol.csv"));
            z.write((LocalScore.head+"abcdef123456;mont;1;12;4.125;OK\nabcdef123456;desc;2;13;4.8;OK\nabcdef123456;mont;3;15;9;OK\n"+
              "010203040506;mont;2;21;3.1;OK\n").getBytes("UTF-8"));z.closeEntry();
        }
        var result=SitePoint.station(new ByteArrayInputStream(o.toByteArray()),Collections.singleton("abcdef123456"));
        assertEquals(1,result.size());assertEquals(1,SitePoint.count(result.get("abcdef123456")));
        assertEquals(4.125,result.get("abcdef123456")[0],.0001);
    }
    @Test public void singleScoreAttribution()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);s.begin("Mesure");
        Voice v=new Voice(s::event);Radio r=new Radio(app);
        r.pci="207";r.freq="37900";r.ci="123";r.rsrp="-88";r.measured=Voice.now();
        SitePoint a=s.markCall(.11f,.22f,r,"aaaabbbbcccc");
        v.trial.engaged=true;v.trial.key=a.key;v.active=true;v.activeAt=Voice.now();v.mos="3.1";
        s.sample(r,v,null);
        assertTrue(s.directory().mkdirs());
        LocalScore.save(s.directory(),"111122223333","desc","111122223333;desc;1;4;1.0;OK\n");
        LocalScore.save(s.directory(),a.key,"desc",a.key+";desc;1;4;4.2;OK\n"+a.key+";desc;2;22;3.8;OK\n");
        v.trial.engaged=false;v.active=false;
        LocalScore.jobs.incrementAndGet();
        try{s.sample(r,v,null);assertNotNull(s.pending);}finally{LocalScore.jobs.decrementAndGet();}
        s.sample(r,v,null);s.finish();
        assertNull(s.pending);assertEquals("4.00",a.desc());assertEquals("3.1",a.ale);
        assertTrue(Files.readAllLines(s.file.toPath()).stream().anyMatch(x->x.contains(";MES;")&&x.contains("11.000;22.000")&&x.contains(a.key)));
    }
    static Bitmap factory(){
        Bitmap img=Bitmap.createBitmap(1500,740,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(img);c.drawColor(0xfff3f6fa);
        Paint wall=Survey.paint(0xff526677,1,false);wall.setStrokeWidth(7);wall.setStyle(Paint.Style.STROKE);
        Paint text=Survey.paint(0xff425367,27,true);text.setTextAlign(Paint.Align.CENTER);
        Paint fill=Survey.paint(0xffe6eef1,1,false);
        c.drawRect(20,20,1480,720,fill);c.drawRect(20,20,1480,720,wall);
        fill.setColor(0xfff9fafb);
        for(int i=0;i<3;i++){
            int x=new int[]{20,475,1050}[i],w=new int[]{455,575,430}[i];
            for(int j=0;j<2;j++){
                int y=j==0?20:438,ht=j==0?282:282;
                c.drawRect(x,y,x+w,y+ht,fill);c.drawRect(x,y,x+w,y+ht,wall);
                int middle=x+w/2;
                c.drawText(new String[]{"QUAIS","ATELIER A","RÉSERVE","STOCKAGE","ATELIER B","EXPÉDITION"}[j*3+i],middle,y+48,text);
                int edge=j==0?302:438;
                c.drawRect(middle-42,edge-6,middle+42,edge+6,fill);
                for(int k=0;k<4;k++){
                    Paint pl=Survey.paint(0xffdde7ed,1,false);
                    c.drawRect(x+32,y+85+42*k,x+78,y+110+42*k,pl);
                    c.drawRect(x+w-78,y+85+42*k,x+w-32,y+110+42*k,pl);
                }
            }
        }
        c.drawText("CIRCULATION",750,379,text);
        return img;
    }
    @Test public void reportMatchesEachTestAtTheSameLocation(){
        var app=RuntimeEnvironment.getApplication();
        Survey survey=new Survey(app);
        Radio radio=new Radio(app);
        var config=new BenchLog.Config("",5201,5,1000,false,false,true,"192.0.2.1");
        for(int i=1;i<=4;i++)survey.sites.add(new SitePoint(i,.32f,.34f,"test"+i,"00:01",1));
        var pin=survey.sites.get(0).pin;
        for(int i:new int[]{4,2})survey.net.runs.add(new BenchLog.Run(config,i,"test"+i,"00:02",pin,radio));
        survey.net.runs.add(new BenchLog.Run(config,0,"manual","00:03",null,radio));
        survey.net.runs.add(new BenchLog.Run(config,1,"other","00:04",pin,radio));
        var report=new PlanReport(survey,null);
        assertEquals(2,report.pages());
        assertNull(report.cards.get(0).run);
        assertSame(survey.net.runs.get(1),report.cards.get(1).run);
        assertSame(survey.sites.get(2),report.cards.get(2).site);
        assertSame(survey.net.runs.get(0),report.cards.get(3).run);
        assertSame(survey.net.runs.get(2),report.cards.get(4).run);
        assertSame(survey.net.runs.get(3),report.cards.get(5).run);
    }

    @Test public void radioThresholdsAndPlanColors(){
        var defaults=SignalLevels.Metric.RSRP.defaults;
        assertEquals(SignalLevels.GREEN,defaults.powerColor(-95));
        assertEquals(SignalLevels.YELLOW,defaults.powerColor(-95.5f));
        assertEquals(SignalLevels.YELLOW,defaults.powerColor(-105));
        assertEquals(SignalLevels.ORANGE,defaults.powerColor(-105.5f));
        assertEquals(SignalLevels.ORANGE,defaults.powerColor(-115));
        assertEquals(SignalLevels.RED,defaults.powerColor(-115.5f));
        assertEquals(SignalLevels.GRAY,defaults.powerColor(0));
        assertEquals(SignalLevels.GRAY,defaults.powerColor(Float.NaN));
        var app=RuntimeEnvironment.getApplication();
        var editor=app.getSharedPreferences("terrain",0).edit();
        SignalLevels.save(editor,SignalLevels.Metric.RSRP,new SignalLevels.Scale(-80,-90,-100));
        editor.apply();
        Survey survey=new Survey(app);
        survey.points.add(new float[]{.1f,.2f,-95});
        survey.points.add(new float[]{.2f,.3f,0});
        PlanReport report=new PlanReport(survey,factory());
        assertArrayEquals(new int[]{SignalLevels.ORANGE,SignalLevels.GRAY},report.maps.get(ReportMap.RSRP));
        assertEquals(SignalLevels.YELLOW,ReportMap.RSSNR.color(0,survey.levels));
        assertEquals(ReportMap.FAIR,ReportMap.DOWN.color(3.75f,survey.levels));
    }

    @Test public void heatUsesLocalValuesAndRespectsMissingSamples(){
        var app=RuntimeEnvironment.getApplication();
        Bitmap plan=Bitmap.createBitmap(480,240,Bitmap.Config.ARGB_8888);
        Survey survey=new Survey(app);
        var samples=survey.points;
        samples.add(new float[]{.05f,.05f,0});
        assertNull(new HeatMap(plan,ReportMap.RSRP,survey.levels,samples,null).render());
        samples.add(new float[]{211f/479,120f/239,-90});
        samples.add(new float[]{267f/479,120f/239,-110});
        var map=new HeatMap(plan,ReportMap.RSRP,survey.levels,samples,null);
        assertEquals(2,map.count);
        Bitmap overlay=map.render();
        assertEquals(0,overlay.getPixel(24,12));
        assertEquals(0,overlay.getPixel(211,190));
        assertTrue(Color.alpha(overlay.getPixel(211,120))>Color.alpha(overlay.getPixel(211,170)));
        assertTrue(Color.green(overlay.getPixel(211,120))>Color.red(overlay.getPixel(211,120)));
        assertTrue(Color.green(overlay.getPixel(239,120))>190);
        assertTrue(Color.red(overlay.getPixel(239,120))>230);
        assertTrue(Color.green(overlay.getPixel(267,120))<175);
        samples.get(2)[0]=211f/479;
        var repeated=new HeatMap(plan,ReportMap.RSRP,survey.levels,samples,null);
        assertFalse(map.sameAs(repeated));
        Bitmap together=repeated.render();
        assertTrue(Color.alpha(overlay.getPixel(239,120))>0);
        assertTrue(Color.red(together.getPixel(211,120))>230);
        assertTrue(Color.green(together.getPixel(211,120))>190);
        assertEquals(Color.alpha(overlay.getPixel(211,120)),Color.alpha(together.getPixel(211,120)));
        assertFalse(ReportMap.ROUTE.supportsHeat());assertFalse(ReportMap.MOBILITY.supportsHeat());
        overlay.recycle();together.recycle();plan.recycle();
    }

    @Test public void adaptivePinsAvoidOverlapsAndStayOnPage(){
        RectF bounds=new RectF(0,0,515,550);
        RectF area=new RectF(0,145,515,405);
        float previous=Float.MAX_VALUE;
        for(int count:new int[]{10,50,100}){
            ReportPins layout=new ReportPins(bounds,area);
            for(int i=0;i<count;i++){
                float[] position={.025f+(i%20)*.05f,.1f+(i/20)*.2f};
                if(i>=40&&i<46)position=new float[]{.15f,.5f};
                if(i==99)position=new float[]{1,1};
                layout.add(position,Integer.toString(i+1),SignalLevels.GREEN,false);
            }
            layout.place();
            float radius=layout.pins.get(0).radius;
            assertTrue(radius<previous);
            previous=radius;
            for(var p:layout.pins){
                assertTrue(p.radius>=6.8f);
                assertTrue(p.cx>=bounds.left+p.radius&&p.cx<=bounds.right-p.radius);
                assertTrue(p.cy>=bounds.top+p.radius&&p.cy<=bounds.bottom-p.radius);
                for(var q:layout.pins)if(p!=q)
                    assertTrue(p.label+" / "+q.label,Math.hypot(p.cx-q.cx,p.cy-q.cy)>=p.radius+q.radius);
            }
        }
    }

    @Test public void denseMapForFiftyPoints()throws Exception{
        Survey survey=new Survey(RuntimeEnvironment.getApplication());
        survey.name="SIMULATION   /   50 points de mesure";
        survey.when="Site fictif   ·   Bâtiment 01";
        Bitmap plan=factory();
        int[] levels={-88,-92,-95,-98,-103,-105,-108,-112,-115,-119,-125,0};
        for(int i=0;i<50;i++){
            int row=i/10,col=row%2==0?i%10:9-i%10;
            float x=.08f+col*.093f,y=.17f+row*.175f;
            // Repeat a measurement in place, then cluster several readings near a doorway.
            if(i==13)x=.08f+7*.093f;
            if(i>=21&&i<=23){x=.16f+(i-21)*.012f;y=.49f;}
            if(i==47){x=.18f;y=.86f;}
            survey.points.add(new float[]{x,y,levels[i%levels.length]});
        }
        PlanReport report=new PlanReport(survey,plan);
        assertEquals(List.of("RSRP"),report.mapNames());
        try(var stream=new FileOutputStream("build/dense-"+Build.VERSION.SDK_INT+".pdf");
            RasterPdf doc=new RasterPdf(stream,1,report.mapNames())){
            report.write(doc,null);
        }
        plan.recycle();
    }

    @Test public void compactReportForFiftyPoints()throws Exception{compactReport(50);}
    @Test public void compactReportForHundredPoints()throws Exception{compactReport(100);}
    private void compactReport(int count)throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey survey=new Survey(app);
        Radio radio=new Radio(app);
        Bitmap plan=factory();
        var config=new BenchLog.Config("iperf.lab",5201,5,1000,true,true,true,"192.0.2.1");
        survey.begin("SIMULATION / "+count+" points");
        survey.when="Site fictif   ·   Bâtiment 01";
        int width=count/5;
        radio.route="Mobile";
        for(int i=1;i<=count;i++){
            int row=(i-1)/width,col=(i-1)%width;
            float x=(.5f+(row%2==0?col:width-1-col))/width,y=.18f+row*.17f;
            if(count==100){
                if(i==32)x=survey.points.get(i-2)[0];
                if(i>=43&&i<=45){x=.15f+(i-43)*.012f;y=.49f;}
                if(i==100){x=.99f;y=.98f;}
            }
            SitePoint point=new SitePoint(i,x,y,"id"+i,Survey.fmt(i*60000L),1);
            point.connected=true;
            point.activeAt=1000;
            int level=-81-i%41;
            boolean missing=i%37==0;
            if(!missing)point.observe(lte(200+row,level,2000),List.of(lte(210,-113,2000)),2100,"Mobile");
            point.end(56000,false);
            Arrays.fill(point.down,4.2-(i%10)*.1);
            point.state="Mesuré";
            point.updatePin();
            survey.sites.add(point);
            survey.points.add(point.pin);
            if(!missing)survey.recordPower(level);
            radio.pci=missing?"":point.main().first.pci;
            radio.measured=Voice.now();
            var run=new BenchLog.Run(config,i,point.key,point.when,point.pin,radio);
            run.state="Terminé";
            run.results[0]=new PerfClient.Result(35+i,0,0);
            run.results[1]=new PerfClient.Result(13+i%8,0,0);
            run.results[2]=new PerfClient.Result(.99,1.3,1);
            run.results[3]=new PerfClient.Result(1,2.1,0);
            survey.net.runs.add(run);
            survey.net.echo(config.pings[0],14+i%9,run,run.utc,run.when,"Repos",run.route,run.cell);
        }
        survey.close();
        survey.elapsed=(count+1)*60000L;
        survey.changes=4;
        PlanReport report=new PlanReport(survey,plan);
        assertEquals(List.of("RSRP","RSRQ","RSSNR","DOWN"),report.mapNames());
        assertEquals(count==50?4+1+13:4+2+25,report.pages());
        survey.pdf(plan);
        File pdf=new File(survey.root,survey.base+".pdf");
        File selected=new File("build/points"+count+"-"+Build.VERSION.SDK_INT+".pdf");
        try(var out=new FileOutputStream(selected)){
            RasterPdf.export(pdf,out,Set.of("RSRP"));
        }
        assertTrue(RasterPdf.hasHeat(pdf,RasterPdf.maps(pdf)));
        assertFalse(RasterPdf.hasHeat(selected,RasterPdf.maps(selected)));
        File heat=new File("build/heat"+count+"-"+Build.VERSION.SDK_INT+".pdf");
        try(var out=new FileOutputStream(heat)){
            RasterPdf.export(pdf,out,Set.of("RSRP"),true);
        }
        assertEquals(List.of("RSRP"),RasterPdf.maps(heat));
        assertFalse(Arrays.equals(Files.readAllBytes(selected.toPath()),Files.readAllBytes(heat.toPath())));
        String pages=Files.readString(selected.toPath(),java.nio.charset.StandardCharsets.ISO_8859_1);
        assertTrue(pages.contains("/Count "+(count==50?17:30)+" "));
        assertEquals(1,pages.split("/MediaBox \\[0 0 842 595\\]",-1).length-1);
        assertEquals(1,pages.split("/Width 1684 /Height 1190 ",-1).length-1);
        if(count==100){
            File zip=new File(survey.root,survey.base+".zip");
            try(var out=new FileOutputStream(zip)){
                MainActivity.bundle(zip,out,Set.of("RSRP"),true);
            }
            try(var archive=new java.util.zip.ZipFile(zip);
                var in=archive.getInputStream(archive.getEntry(pdf.getName()))){
                assertArrayEquals(Files.readAllBytes(heat.toPath()),in.readAllBytes());
                assertFalse(archive.stream().anyMatch(e->e.getName().endsWith(".jpg")));
            }
        }
        plan.recycle();
    }

    @Test public void exportDialogUsesArchivedMaps()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey survey=new Survey(app);
        survey.begin("Radio");
        Radio radio=new Radio(app);
        radio.measured=Voice.now();
        radio.pci="205";radio.rsrp="-86";radio.rsrq="-11";radio.snr="0";
        survey.point(.2f,.4f,radio);
        survey.finish();
        survey.pdf(factory());
        File pdf=new File(survey.root,survey.base+".pdf");
        assertEquals(List.of("RSRP","RSRQ","RSSNR"),RasterPdf.maps(pdf));
        var controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity=controller.get();
        activity.choose("zip");
        var sessions=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        shadowOf(sessions).clickOnItem(0);
        var dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        shadowOf(Looper.getMainLooper()).idle();
        var list=dialog.getListView();
        assertEquals(3,list.getCount());
        assertTrue(list.isItemChecked(0));
        assertFalse(list.isItemChecked(2));
        var choices=new ArrayList<View>();
        dialog.getWindow().getDecorView().findViewsWithText(choices,"Carte de chaleur",View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,choices.size());
        var heat=(android.widget.CompoundButton)choices.get(0);
        assertFalse(heat.isChecked());heat.performClick();
        list.performItemClick(list.getChildAt(2),2,2);
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Set.of("RSRP","RSSNR"),activity.exportMaps);
        assertTrue(activity.exportHeat);
        assertEquals(survey.base+".zip",activity.exporting.getName());
        activity.onActivityResult(12,MainActivity.RESULT_CANCELED,null);
        assertFalse(activity.exportHeat);
        File alternate=new File(RasterPdf.tables(survey.directory()),"heat-RSRP.jpg");
        assertTrue(alternate.delete());
        assertFalse(RasterPdf.hasHeat(pdf,RasterPdf.maps(pdf)));
        var fallback=new ByteArrayOutputStream();
        RasterPdf.export(pdf,fallback,Set.of("RSRP"));
        assertTrue(fallback.size()>0);
        controller.pause().stop().destroy();
    }

    @Test public void mappedReport()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);s.begin("SIMULATION   /   Site fictif · bâtiment 01");
        s.when="Exemple de recette";s.start=Voice.now();s.events.clear();
        int[] cell={207,207,205,207,205,204,204,202};
        int[] signal={-82,-91,-99,-103,-107,-95,-85,-110};
        double[] scores={4.34,4.09,3.83,3.62,2.96,3.95,4.22,Double.NaN};
        float[][] coords={{.17f,.25f},{.48f,.25f},{.85f,.25f},{.29f,.5f},{.73f,.5f},{.16f,.8f},{.52f,.8f},{.83f,.8f}};
        Radio r=new Radio(app);s.directory().mkdirs();Bitmap plan=factory();
        for(int j=0;j<8;j++){
            String id=String.format(Locale.US,"ab%010d",j+1);
            SitePoint a=new SitePoint(j+1,coords[j][0],coords[j][1],id,Survey.fmt(20000+75000*j),1000);
            s.points.add(a.pin);s.sites.add(a);
            int n=j==7?4:14;
            for(int k=0;k<n;k++){
                long t=1000+4000*k;
                int pc=j==3&&k>9?205:cell[j];
                var list=new ArrayList<SitePoint.Reading>();
                if(j!=7){list.add(lte(201,-115+j,t));list.add(lte(206,-103-j,t));}
                int value=signal[j]+k%3-1;
                a.observe(lte(pc,value,t),list,t+100,"Mobile");
                s.recordPower(value);
            }
            if(j<7){
                a.connected=true;a.activeAt=4000;a.ale=Voice.num(Math.min(4.45,scores[j]+0.13),2);
                String rows="";
                for(int k=0;k<3;k++){
                    a.up[k]=new double[]{4.18,3.12,4.23,3.49,4.13,Double.NaN,4.04}[j]+.05*(k-1);
                    rows+=id+";desc;"+(k+1)+";"+(4+k*18)+";"+Voice.num(scores[j]+.1*(k-1),3)+";OK\n";
                }
                LocalScore.save(s.directory(),id,"desc",rows);
            }
            a.end(j==7?17000:59000,false);a.finishScore(s.directory());
            s.events.add(a.when+"   P"+(j+1)+"   ·   "+a.state+"   ·   "+id+"   ·   PCI "+a.chain());
        }
        
        var cfg=new BenchLog.Config("iperf.example",5201,5,1000,true,true,true,"192.0.2.1,192.0.2.5");
        for(int i=0;i<8;i++){
            SitePoint point=s.sites.get(i);
            r.pci=""+cell[i];r.freq=cell[i]==204?"38200":"37900";r.measured=Voice.now();r.rsrp=""+signal[i];r.route="Mobile";
            BenchLog.Run t=new BenchLog.Run(cfg,i+1,point.key,point.when,point.pin,r);s.net.runs.add(t);
            t.state=i==7?"Partiel":"Terminé";
            double down=new double[]{81,72,48,29,25,42,71,7}[i];
            double up=new double[]{21,4,18,8,15,11,19,1}[i];
            t.results[0]=new PerfClient.Result(down,Double.NaN,Double.NaN);
            t.results[1]=new PerfClient.Result(up,Double.NaN,Double.NaN);
            t.results[2]=new PerfClient.Result(i==4?.93:.998,130/down,i==4?6.7:.2);
            if(i!=7)t.results[3]=new PerfClient.Result(i==1?.91:.995,112/up,i==1?8.7:.4);else t.failures[3]="Délai dépassé";
            for(String host:cfg.pings)for(int k=0;k<8;k++)s.net.echo(host,k==0&&i==7?-1:12+i*2+k,t,t.utc,t.when,"Repos",r.route,t.cell);
        }

        s.close();s.elapsed=580000;s.lastScore=4.35;s.lastCodec="Opus";s.changes=4;s.pdf(plan);
        File master=new File(s.root,s.base+".pdf");
        List<String> maps=RasterPdf.maps(master);
        assertEquals(List.of("RSRP","RSRQ","RSSNR","DOWN","UP","MIN","ALE"),maps);
        try(OutputStream out=new FileOutputStream("build/heat-mos-"+Build.VERSION.SDK_INT+".pdf")){
            RasterPdf.export(master,out,Set.of("RSRP","DOWN","RSSNR"),true);
        }
        File compact=new File("build/compact-"+Build.VERSION.SDK_INT+".pdf");
        try(OutputStream out=new FileOutputStream(compact)){
            RasterPdf.export(master,out,Set.of("RSRP","RSSNR"));
        }
        assertEquals(List.of("RSRP","RSSNR"),RasterPdf.maps(compact));
        assertTrue(compact.length()<master.length());
        assertEquals(maps,RasterPdf.maps(master));
        File filtered=new File("build/without-maps-"+Build.VERSION.SDK_INT+".pdf");
        var bytes=new ByteArrayOutputStream();
        MainActivity.bundle(new File(s.root,s.base+".zip"),bytes,Collections.emptySet());
        try(var archive=new java.util.zip.ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))){
            assertEquals(s.base+".csv",archive.getNextEntry().getName());
            assertEquals(s.base+".pdf",archive.getNextEntry().getName());
            Files.copy(archive,filtered.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            assertNotNull(archive.getNextEntry());
        }
        assertTrue(RasterPdf.maps(filtered).isEmpty());
        assertTrue(filtered.length()<compact.length());
        File dest=new File("build/plan-"+Build.VERSION.SDK_INT+".pdf");
        Files.copy(new File(s.root,s.base+".pdf").toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        for(String file:new String[]{"points.csv","cellules.csv","reseau.csv","ping.csv"}){
            List<String> rows=Files.readAllLines(new File(RasterPdf.tables(s.directory()),file).toPath());
            for(String line:rows)assertEquals(line,rows.get(0).split(";",-1).length,line.split(";",-1).length);
            assertTrue(rows.size()>=9);
        }
        try(var o=new FileOutputStream("build/plan-"+Build.VERSION.SDK_INT+".zip")){MainActivity.bundle(new File(s.root,s.base+".zip"),o);}
        try(var z=new java.util.zip.ZipFile("build/plan-"+Build.VERSION.SDK_INT+".zip")){
            assertNotNull(z.getEntry("points.csv"));assertNotNull(z.getEntry("cellules.csv"));
        }
        var controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity=controller.get();activity.image=plan;activity.survey=s;activity.show(2);
        activity.root.measure(View.MeasureSpec.makeMeasureSpec(1080,1073741824),View.MeasureSpec.makeMeasureSpec(2400,1073741824));
        activity.root.layout(0,0,1080,2400);Bitmap screen=Bitmap.createBitmap(1080,2400,Bitmap.Config.ARGB_8888);
        activity.root.draw(new Canvas(screen));
        activity.bench.config=cfg;activity.show(4);
        activity.root.measure(View.MeasureSpec.makeMeasureSpec(1080,1073741824),View.MeasureSpec.makeMeasureSpec(2400,1073741824));
        activity.root.layout(0,0,1080,2400);Bitmap nw=Bitmap.createBitmap(1080,2400,Bitmap.Config.ARGB_8888);
        activity.root.draw(new Canvas(nw));try(var out=new FileOutputStream("build/data.png")){nw.compress(Bitmap.CompressFormat.PNG,100,out);}
        try(var out=new FileOutputStream("build/plan-screen.png")){screen.compress(Bitmap.CompressFormat.PNG,100,out);}
        controller.pause().stop().destroy();
    }


    @Test public void snrUnits(){
        assertEquals("12.5",Radio.rssnr(125,29));
        assertEquals("-4.5",Radio.rssnr(-45,29));
        assertEquals("12",Radio.rssnr(12,30));
        assertEquals("",Radio.rssnr(Integer.MAX_VALUE,29));
    }
    @Test public void zoomedPositionAndDrag(){
        Application app=RuntimeEnvironment.getApplication();
        Plot v=new Plot(app,true);v.layout(0,0,800,400);v.data=new Survey(app);
        v.image=Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888);
        v.zoom=2;v.shiftY=40;v.shiftX=80;
        v.draw(new Canvas(Bitmap.createBitmap(800,400,Bitmap.Config.ARGB_8888)));
        List<Float> points=new ArrayList<>();v.tap=(x,y)->{points.add(x);points.add(y);};
        v.onTouchEvent(MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,80,240,0));
        v.onTouchEvent(MotionEvent.obtain(0,10,MotionEvent.ACTION_UP,80,240,0));
        assertEquals(Arrays.asList(0.25f,0.5f),points);
        v.onTouchEvent(MotionEvent.obtain(100,100,MotionEvent.ACTION_DOWN,80,240,0));
        v.onTouchEvent(MotionEvent.obtain(100,110,MotionEvent.ACTION_MOVE,300,240,0));
        v.onTouchEvent(MotionEvent.obtain(100,120,MotionEvent.ACTION_UP,300,240,0));
        assertEquals(2,points.size());
    }

    static final String TRIAL="ab12345678ef";
    static final String PAIR="357124";
    @Test public void twoDevicesLossAndAck()throws Exception{
        var fixed=new ScoreRelay(s->{});var phone=new ScoreRelay(s->{});
        File a=Files.createTempDirectory("fixed").toFile(),b=Files.createTempDirectory("mobile").toFile();
        fixed.begin(a,TRIAL,"phone","p@lab",true,PAIR,0);
        phone.begin(b,TRIAL,"fixed","f@lab",false,PAIR,0);
        String rows=TRIAL+";mont;1;13;3.200;OK\n"+TRIAL+";mont;2;31;3.800;OK\n";
        LocalScore.save(a,TRIAL,"mont",rows);
        ArrayList<String> ul=new ArrayList<>(),acks=new ArrayList<>();
        fixed.transport=(j,t)->ul.add(t);phone.transport=(j,t)->acks.add(t);
        fixed.tick(10,true);assertTrue(ul.isEmpty());
        fixed.end(TRIAL,true,20);phone.end(TRIAL,true,25);
        fixed.tick(100,false);assertTrue(ul.isEmpty());
        fixed.tick(200,true);assertEquals(1,ul.size());assertEquals(1,fixed.waiting());
        assertFalse(ul.get(0).contains("p@lab"));assertTrue(ul.get(0).startsWith("WT24 "+TRIAL+" UL 3.200 3.800 - "));
        phone.receive("fixed","f@lab",ul.get(0),300);
        assertEquals(1,acks.size());assertEquals(0,phone.waiting());
        assertEquals("3.50",SitePoint.median(phone.updates.element().notes));
        assertTrue(LocalScore.history(b).contains("3,50"));
        fixed.tick(16000,true);assertEquals(2,ul.size());
        phone.receive("fixed","f@lab",ul.get(1),16500);
        assertEquals(2,acks.size());assertEquals(1,phone.updates.size());
        fixed.receive("phone","p@lab",acks.get(1),17000);
        assertEquals(0,fixed.waiting());fixed.tick(60000,true);assertEquals(2,ul.size());
        fixed.tick(190000,true);assertTrue(fixed.jobs.isEmpty());
    }
    @Test public void rejectWrongPeerAndAlteredScores()throws Exception{
        var rx=new ScoreRelay(s->{});rx.transport=(j,t)->true;
        File d=Files.createTempDirectory("rx").toFile();
        rx.begin(d,TRIAL,"a","a@lab",false,PAIR,0);
        var j=rx.jobs.get(TRIAL);
        String msg=j.signed("UL 3.200 - 3.000");
        rx.receive("b","a@lab",msg,100);rx.receive("a","b@lab",msg,100);
        rx.receive("a","a@lab",msg.replace("3.200","4.500"),100);
        rx.receive("a","a@lab",msg.replace(TRIAL,"abcdef012345"),100);
        rx.receive("a","a@lab",j.signed("UL 5.001 - 3.000"),100);
        rx.receive("a","a@lab",j.signed("UL NaN - 3.000"),100);
        rx.receive("a","a@lab",new ScoreRelay.Job(d,TRIAL,"a","a@lab",true,"111111",0).signed("UL 3.200 - 3.000"),100);
        rx.receive("a","a@lab",msg,500000);
        assertTrue(rx.updates.isEmpty());assertEquals(0,LocalScore.files(d).length);
        rx.receive("a","a@lab",msg,200);
        rx.receive("a","a@lab",j.signed("UL 4.500 - 3.000"),300);
        assertEquals(1,rx.updates.size());assertEquals("3.10",SitePoint.median(j.notes));
    }
    @Test public void retryLimitAndMissingScore()throws Exception{
        var tx=new ScoreRelay(s->{});
        File d=Files.createTempDirectory("tx").toFile();
        tx.begin(d,TRIAL,"a","a@lab",true,PAIR,0);
        ArrayList<String> sends=new ArrayList<>();tx.transport=(j,t)->sends.add(t);
        tx.end(TRIAL,true,100);
        for(int i=1;i<200;i++)tx.tick(i*1000,true);
        assertEquals(3,sends.size());assertTrue(sends.get(0).contains("UL - - - "));
        assertTrue(tx.jobs.isEmpty());assertEquals(0,tx.waiting());
    }
    @Test public void scoreLayerRules(){
        var point=new SitePoint(1,.2f,.4f,TRIAL,"",5);
        assertTrue(point.apply(new double[]{3.1,Double.NaN,3.3},"Rainbow"));
        assertTrue(point.minimum().isEmpty());assertTrue(Float.isNaN(Plot.score(point.pin,Plot.MIN)));
        point.down[0]=4.2;point.updatePin();
        assertEquals(4.2,Plot.score(point.pin,Plot.DOWN),.001);
        assertEquals(3.2,Plot.score(point.pin,Plot.UP),.001);
        assertEquals(3.2,Plot.score(point.pin,Plot.MIN),.001);
        assertEquals("3.20",point.minimum());
        assertFalse(point.apply(new double[]{3.8,Double.NaN,Double.NaN},"ZIP"));
        point.down[0]=2.15;point.updatePin();assertEquals("2.15",point.minimum());
        assertTrue(Float.isNaN(Plot.score(new float[]{.4f,.1f,-87},Plot.MIN)));
    }
    static <T> T stub(Class<T> type,Map<String,Object> methods){
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                (p,m,args)->methods.get(m.getName())));
    }
    @Test public void sdkIncomingAndOutgoing()throws Exception{
        var c=stub(com.ale.rainbowsdk.contacts.model.IRainbowContact.class,Map.of("getId","station"));
        var conv=stub(com.ale.rainbowsdk.im.model.IRainbowConversation.class,
            Map.of("isChatType",true,"isRoomType",false,"getContact",c,"getJid","s@lab"));
        var bad=stub(com.ale.rainbowsdk.im.model.IRainbowConversation.class,
            Map.of("isChatType",false,"isRoomType",true,"getContact",c,"getJid","s@lab"));
        var rx=new ScoreRelay(s->{});
        File d=Files.createTempDirectory("sdk").toFile();
        rx.begin(d,TRIAL,"station","s@lab",false,PAIR,Voice.now());
        rx.owner="phone";
        List<String> sent=new ArrayList<>();
        Class<?> api=com.ale.rainbowsdk.im.Im.class;
        rx.api=(com.ale.rainbowsdk.im.Im)java.lang.reflect.Proxy.newProxyInstance(api.getClassLoader(),new Class<?>[]{api},(p,m,args)->{
            if(m.getName().equals("getConversationFromContact"))return conv;
            if(m.getName().equals("sendMessageToConversation"))sent.add((String)args[1]);
            return null;
        });
        String text=rx.jobs.get(TRIAL).signed("UL 3.200 - 3.000");
        var message=new com.ale.rainbowsdk.im.model.IMMessage("s@lab",text,false);
        rx.onImReceived(bad,message);
        rx.onImReceived(conv,new com.ale.rainbowsdk.im.model.IMMessage("s@lab",text,true));
        shadowOf(Looper.getMainLooper()).idle();assertTrue(sent.isEmpty());
        rx.onImReceived(conv,message);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,sent.size());assertTrue(sent.get(0).startsWith("WT24 "+TRIAL+" OK "));
        assertEquals("3.10",SitePoint.median(rx.updates.element().notes));rx.clear();
    }
    @Test public void lateArrivalDuringReport()throws Exception{
        var controller=Robolectric.buildActivity(MainActivity.class).setup();
        var activity=controller.get();Survey s=activity.survey;s.begin("late");
        s.directory().mkdirs();
        SitePoint point=new SitePoint(1,.1f,.2f,TRIAL,"00:01",500);s.sites.add(point);s.points.add(point.pin);
        var rx=activity.voice.relay;rx.transport=(j,t)->true;
        rx.begin(s.directory(),TRIAL,"a","a@lab",false,PAIR,0);
        rx.end(TRIAL,true,90);
        var j=rx.jobs.get(TRIAL);
        activity.reporting=true;
        rx.receive("a","a@lab",j.signed("UL 4.200 4.400 -"),100);activity.applyReceived();
        assertTrue(point.mont().isEmpty());assertEquals(1,rx.updates.size());
        activity.reporting=false;activity.applyReceived();assertEquals("4.30",point.mont());
        assertEquals("Rainbow",point.source);assertTrue(rx.updates.isEmpty());
        s.finish();controller.pause().stop().destroy();
    }


    @Test public void parseNetworks(){
        var c=new BenchLog.Config("iperf.lab",5201,5,1000,true,true,true,"192.168.10.1, test.example, 192.168.10.1");
        assertEquals(2,c.pings.length);
        for(String bad:new String[]{"-arg","999.1.1.1","1.2.3.4;echo 1","https://example.test","224.0.0.1","example..net",""})assertFalse(bad,BenchLog.Config.valid(bad));
        assertThrows(IllegalArgumentException.class,()->new BenchLog.Config("host",5201,5,1000,true,true,true,"a,b,c,d"));
        assertThrows(IllegalArgumentException.class,()->new BenchLog.Config("host",5201,16,1000,true,true,true,"a"));
        assertThrows(IllegalArgumentException.class,()->new BenchLog.Config("host",5201,5,1000,false,false,true,""));
    }
    @Test public void statsAndPing(){
        assertEquals(1.42,Bench.parse("64 bytes from test: icmp_seq=1 ttl=61 time=1.42 ms",0),1e-6);
        assertEquals(19.2,Bench.parse("time=19,2 ms",0),1e-6);
        assertEquals(-1,Bench.parse("1 transmitted, 0 received, 100% packet loss",1),0);
        assertTrue(Double.isNaN(Bench.parse("not allowed",2)));
        BenchLog.Echo e=new BenchLog.Echo("test");
        for(double n:new double[]{1,2,6,-1,Double.NaN})e.add(n);
        assertEquals(4,e.sent);assertEquals(1,e.failed);
        assertEquals(25,e.loss(),1e-5);assertEquals(3,e.mean(),0);assertEquals(6,e.p95(),0);
    }
    @Test public void udpJitterAndReorderedPackets(){
        PerfClient.Received r=new PerfClient.Received();r.add(1,1200,0.12);r.add(3,1200,0.136);
        assertEquals(1,r.errors());assertEquals(0.001,r.jitter,1e-6);
        r.add(2,1200,0.14);r.add(2,1200,0.15);r.add(-1,20,0.19);
        assertEquals(0,r.errors());assertEquals(3600,r.bytes);
    }
    @Test public void udpLossIncludesMissingTailInBothDirections()throws Exception{
        PerfClient.Received rx=new PerfClient.Received();
        for(int i=1;i<=95;i++)if(i!=30)rx.add(i,1200,.01);
        org.json.JSONObject peer=new org.json.JSONObject().put("packets",100).put("end_time",2.01);
        assertEquals(6,PerfClient.udpLoss(true,0,rx,peer,2),0);
        rx.add(30,1200,.03);rx.add(30,1200,.04);
        assertEquals(5,PerfClient.udpLoss(true,0,rx,peer,2),0);
        assertEquals(100,PerfClient.udpLoss(true,0,new PerfClient.Received(),peer,2),0);
        peer.put("packets",95).put("errors",2);
        assertEquals(7,PerfClient.udpLoss(false,100,rx,peer,2),0);
        assertEquals(5,PerfClient.udpLoss(false,100,rx,peer.put("errors",0),2),0);
        assertTrue(Double.isNaN(PerfClient.udpLoss(false,90,rx,peer,2)));
        assertTrue(Double.isNaN(PerfClient.udpLoss(true,0,rx,new org.json.JSONObject(),2)));
        assertTrue(Double.isNaN(PerfClient.udpLoss(false,100,rx,peer.put("errors",96),2)));
        assertTrue(Double.isNaN(PerfClient.udpLoss(true,0,rx,peer.put("omitted_packets",3),2)));
        assertTrue(Double.isNaN(PerfClient.udpLoss(true,0,rx,peer.put("omitted_packets",0).put("end_time",6),2)));
    }
    @Test public void dataAfterVoiceAndStop()throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        var a=ctl.get();a.survey.begin("combined");a.survey.directory().mkdirs();
        a.bench.config=new BenchLog.Config("test.example",5201,2,200,true,true,true,"");
        var p=a.survey.markCall(.2f,.4f,a.radio,TRIAL);
        a.bench.start(1,p.key,p.pin,true);a.bench.tick();
        assertNull(a.bench.client);assertTrue(a.bench.queued);
        assertEquals(TRIAL,a.bench.run.id);
        a.bench.stop();assertNull(a.bench.run);assertEquals("Interrompu",a.survey.net.runs.get(0).state);
        a.survey.pending=null;a.survey.finish();ctl.pause().stop().destroy();
    }
    @Test public void pingOnlyPoints()throws Exception{
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        var a=ctl.get();a.survey.begin("data");a.image=factory();
        a.bench.config=new BenchLog.Config("",5201,4,500,false,false,true,"127.0.0.1");
        a.show(2);a.tapPlan(.3f,.6f);a.tapPlan(.33f,.5f);
        assertEquals(1,a.survey.net.runs.size());assertEquals(1,a.survey.points.size());
        assertFalse(a.voice.attempt);assertEquals("Ping",a.bench.phase);
        a.bench.stop();a.survey.finish();a.survey.pdf(a.image);a.show(4);
        a.bench.setup();org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().dismiss();
        ctl.pause().stop().destroy();
    }
    @Test public void signalCsv()throws Exception{
        var ctx=RuntimeEnvironment.getApplication();Survey s=new Survey(ctx);Radio r=new Radio(ctx);
        r.cqi="13";r.ta="1";r.rssi="-79";s.begin("radio");s.sample(r,new Voice(t->{}),null);s.finish();
        List<String> rows=Files.readAllLines(s.file.toPath());assertTrue(rows.get(0).endsWith("rssi_dbm;cqi;timing_advance"));
        assertTrue(rows.stream().anyMatch(x->x.endsWith(";-79;13;1")));
        r.clear();assertEquals("",r.cqi);
    }


    @Test public void walkBreaksAndDisjointCalls(){
        Walk w=new Walk();w.enable(1000,1000);
        List<SitePoint.Reading> none=Collections.emptyList();
        w.observe(lte(207,-92,1000),none,1100,0,"a","Mobile");
        w.observe(lte(205,-93,1000),none,1200,0,"a","Mobile");
        w.observe(lte(205,-94,1500),none,1600,1,"a","Mobile");
        w.observe(lte(206,-95,2000),none,7100,1,"a","Mobile");
        w.observe(lte(207,-90,8000),none,8000,1,"a","Mobile");
        w.observe(lte(205,-92,14000),none,14000,1,"a","Mobile");
        w.observe(new SitePoint.Reading("203","37900","12345","99999","17","B38","-89","","",14500),none,14500,1,"a","Mobile");
        w.observe(lte(207,-90,15000),none,15000,1,"a","Mobile");
        assertEquals(0,w.changes.size());
        w.observe(lte(205,-92,15500),none,15500,1,"b","Mobile");
        w.observe(lte(207,-90,16500),none,16500,1,"b","Mobile");
        assertEquals(2,w.changes.size());assertEquals(1,w.returns);assertEquals(1,w.activeChanges);
        assertEquals("",w.changes.get(0).call);
    }
    @Test public void walkIdentityAndNeighbors(){
        Walk w=new Walk();w.enable(1000,1000);
        for(int i=1;i<=9;i++){
            int t=i*1000;
            w.observe(lte(207,-103,t),Arrays.asList(lte(205,-97,t)),t,1,"","Mobile");
            if(i<6)assertTrue(w.alerts.isEmpty());
        }
        assertEquals(1,w.alerts.size());
        w.observe(new SitePoint.Reading("207","37900","120010","00101","17","B38","-100","","",10000),Collections.emptyList(),10000,1,"","Mobile");
        w.observe(new SitePoint.Reading("207","37900","","00101","17","B38","-104","","",11000),Collections.emptyList(),11000,1,"","Mobile");
        assertEquals(1,w.changes.size());
        w.observe(lte(206,-83,12000),Collections.emptyList(),12000,1,"","Mobile");
        assertEquals(2,w.changes.size());assertEquals(0,w.activeChanges);
    }
    @Test public void walkAudioAndInterpolation(){
        Walk w=new Walk();w.enable(1000,1000);
        w.mark(1000,new float[]{.1f,.3f},lte(207,-100,1000),"leg");
        w.observe(lte(207,-95,3000),Collections.emptyList(),3000,1,"leg","Mobile");
        w.sound(new Walk.Sound(3000,"leg",1,100,"3","15","2"));
        w.observe(lte(205,-89,5000),Collections.emptyList(),5000,1,"leg","Mobile");
        Walk.Change c=w.changes.get(0);
        assertNull(c.position);assertTrue(c.audio);assertEquals("100",c.duration());
        w.sound(new Walk.Sound(5900,"other",2,550,"11","22","6"));
        w.sound(new Walk.Sound(7000,"leg",1,130,"5","14","3"));
        w.sound(new Walk.Sound(7001,"leg",1,100,"8","20","4"));
        assertEquals("230",c.duration());assertEquals("2",c.count());assertEquals(1,c.pair.audio);
        assertEquals("5",c.loss);assertEquals("15",c.jitter);
        w.mark(9000,new float[]{.7f,.5f},lte(205,-85,9000),"leg");
        assertEquals(.4f,c.position[0],.001f);
        w.observe(lte(205,-89,9500),Collections.emptyList(),9500,1,"leg","Mobile");
        w.observe(lte(202,-82,10000),Collections.emptyList(),10000,1,"leg","Mobile");
        w.mark(71000,new float[]{.8f,.3f},lte(202,-85,71000),"leg");
        assertNull(w.changes.get(1).position);assertEquals("",w.changes.get(1).duration());
    }
    @Test public void walkLateScores(){
        Walk w=new Walk();Walk.Leg l=new Walk.Leg("123abc000123",5000);w.calls.put(l.key,l);
        assertFalse(w.apply("missing",new double[]{4,4,4}));
        assertTrue(w.apply(l.key,new double[]{4,3.8,4.2}));
        assertFalse(w.apply(l.key,new double[]{2,Double.NaN,Double.NaN}));
        assertEquals(4,Double.parseDouble(l.mont()),.01);
    }
    @Test public void walkNeedsLocation(){
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.ACCESS_FINE_LOCATION");
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=ctl.get();a.show(2);a.walking.choose(true);a.toggle.performClick();
        assertFalse(a.survey.running());assertFalse(a.survey.walk.enabled);assertTrue(a.walking.mode);
        ctl.pause().stop().destroy();
    }
    @Test public void walkTapDuringCall(){
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.ACCESS_COARSE_LOCATION","android.permission.ACCESS_FINE_LOCATION","android.permission.READ_PHONE_STATE");
        var controller=Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a=controller.get();
        a.image=factory();a.show(2);a.walking.choose(true);a.toggle.performClick();
        assertTrue(a.survey.walk.enabled);assertSame(a.survey.walk,a.voice.walk);
        a.voice.active=a.voice.inCall=true;a.voice.activeAt=Voice.now();
        a.voice.trial.engaged=true;a.voice.trial.key="001122334455";
        a.tapPlan(.2f,.3f);a.tapPlan(.5f,.5f);
        assertEquals(2,a.survey.walk.marks.size());assertEquals(0,a.voice.trial.dialed);
        assertEquals("001122334455",a.survey.walk.marks.get(0).call);assertNull(a.bench.run);
        assertEquals(0,a.survey.sites.size());assertEquals(1,a.survey.walk.calls.size());
        a.voice.trial.engaged=a.voice.active=a.voice.inCall=false;
        a.survey.sample(a.radio,a.voice,null);a.survey.finish();
        controller.pause().stop().destroy();
    }
    @Test public void walkDemonstrationReport() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);s.begin("SIMULATION   /   Site fictif");s.start=1000;s.when="Exemple de recette en marche";s.events.clear();
        Walk w=s.walk;w.enable(1000,1000);w.epoch=1797379200000L;
        Bitmap plan=factory();String id="b604fe1040a1";
        Walk.Leg leg=new Walk.Leg(id,1000);leg.active=2000;leg.end=53000;leg.loaded=true;
        leg.down=new double[]{4.03,3.2,4.13};leg.up=new double[]{3.9,3.4,4.1};w.calls.put(id,leg);
        float[][] coords={{.12f,.25f},{.21f,.5f},{.43f,.5f},{.60f,.5f},{.79f,.5f},{.88f,.8f}};
        for(int i=0;i<=50;i++){
            int t=1000+i*1000,pc=i<6?207:i<14?205:i<26?207:i<44?204:202;
            int p=i<6?-100-i:i<14?-101:i<26?-99-(i-14):i<44?-89-(i-26):-84;
            SitePoint.Reading r=lte(pc,p,t);String active=i==0?"":id;
            w.observe(r,i>=17&&i<=24?Arrays.asList(lte(204,p+8,t)):Collections.emptyList(),t,1,active,"Mobile");
            if(i%10==0){
                float[] pos=coords[i/10],pin={pos[0],pos[1],p};s.points.add(pin);w.mark(t,pin,r,active);
            }
            boolean hit=i==27;
            if(i>=2)w.sound(new Walk.Sound(t,id,hit?1:0,hit?180:0,hit?"7.3":"0.0",hit?"47":"9",hit?"9.6":"0.2"));
            s.recordPower(p);
        }
        assertEquals(4,w.activeChanges);assertEquals(1,w.returns);assertEquals(1,w.alerts.size());
        assertEquals(180,w.duration);assertTrue(w.changes.get(2).audio);
        for(Walk.Change h:w.changes)s.events.add(Walk.ms(h.time-w.start)+"   "+h.title());
        s.close();s.elapsed=52000;s.changes=w.changes.size();s.lastCodec="Opus";s.maxLost="7.3";s.maxConcealed="9.6";s.pdf(plan);
        String out="build/marche-"+Build.VERSION.SDK_INT;
        Files.copy(new File(s.root,s.base+".pdf").toPath(),new File(out+".pdf").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        try(var stream=new FileOutputStream(out+".zip")){MainActivity.bundle(new File(s.root,s.base+".zip"),stream);}
        try(var z=new java.util.zip.ZipFile(out+".zip")){
            for(String file:Walk.TABLES){
                assertNotNull(z.getEntry(file));
                List<String> rows=Files.readAllLines(new File(RasterPdf.tables(s.directory()),file).toPath());
                assertTrue(rows.size()>=2);
                for(String line:rows)assertEquals(line,rows.get(0).split(";",-1).length,line.split(";",-1).length);
            }
        }
        var ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();
        a.survey=s;a.walking.mode=true;a.image=plan;a.show(2);
        a.root.measure(View.MeasureSpec.makeMeasureSpec(1080,1073741824),View.MeasureSpec.makeMeasureSpec(2400,1073741824));
        a.root.layout(0,0,1080,2400);Bitmap b=Bitmap.createBitmap(1080,2400,Bitmap.Config.ARGB_8888);
        a.root.draw(new Canvas(b));try(var stream=new FileOutputStream("build/marche.png")){b.compress(Bitmap.CompressFormat.PNG,100,stream);}
        a.show(3);assertNotNull(a.fields.get("walkDigest"));ctl.pause().stop().destroy();
    }
}
