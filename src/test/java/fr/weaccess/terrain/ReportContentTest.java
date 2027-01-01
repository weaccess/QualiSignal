package fr.weaccess.terrain;

import android.graphics.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowSystemClock;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,36})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ReportContentTest {
    private static class Labels extends Canvas {
        final List<String> text=new ArrayList<>();
        @Override public void drawText(String value,float x,float y,Paint p){text.add(value);}
    }

    @Test public void setupIsNotACallAndJournalIsFilteredBeforePagination()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        Voice v=new Voice(s::voiceEvent);
        s.begin("Radio");
        v.ready=true;v.trial.armed=true;
        s.sample(new Radio(app),v,null);
        s.voiceEvent("Serveur sélectionné · Rainbow");
        s.voiceEvent("Mode plan · un appel par point");
        s.flag("Appel coupé",true);
        s.flag("Local du serveur",false);
        for(int i=0;i<24;i++)s.event("Débit "+i);
        s.finish();
        assertFalse(s.hasVoice());
        Labels page=new Labels();
        new ReportSummary(s,new PlanReport(s,null)).draw(page);
        assertFalse(page.text.stream().anyMatch(t->t.contains("MOS")||t.contains("voix")||t.contains("codec")));
        assertEquals(2,s.markers);
        assertEquals(1,s.reportMarkers());
        assertEquals(30,s.events.size());
        assertEquals(27,s.reportEvents().size());
        assertTrue(s.reportEvents().get(1).endsWith("Local du serveur"));
        assertTrue(s.reportEvents().get(26).endsWith("Fin de session"));
        s.pdf(null);
        try(var pdf=new RandomAccessFile(new File(s.root,s.base+".pdf"),"r")){
            pdf.readLine();pdf.readLine();
            assertTrue(pdf.readLine().startsWith("%QualiSignal1 2 "));
        }
        assertTrue(java.nio.file.Files.readAllLines(new File(s.root,s.base+".csv").toPath())
            .stream().anyMatch(line->line.contains("Serveur sélectionné")));
    }

    @Test public void failedAttemptsAndMixedSessionsKeepVoice()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        Radio r=new Radio(app);
        Voice v=new Voice(s::voiceEvent,s::voiceStarted);
        s.begin("Téléphonie");
        s.voiceEvent("Serveur sélectionné · Rainbow");
        v.prepare("0123456789ab");
        v.trial.engaged=false;
        TestAudio.stop(app,false);
        s.voiceEvent("Pas de décroché dans le délai");
        s.flag("Appel coupé",true);
        s.finish();
        assertTrue(s.hasVoice());
        assertSame(s.events,s.reportEvents());
        Labels page=new Labels();
        new ReportSummary(s,new PlanReport(s,null)).draw(page);
        assertTrue(page.text.containsAll(List.of("Tests voix","Dernier MOS ALE","Dernier codec")));
        assertEquals(1,s.reportMarkers());
        assertTrue(s.reportEvents().stream().anyMatch(line->line.contains("Appel coupé")));
        Survey mixed=new Survey(app);
        mixed.point(.2f,.3f,r);
        mixed.markCall(.8f,.3f,r,"0123456789ab");
        assertTrue(mixed.hasVoice());
        Labels c=new Labels();
        new PlanReport(mixed,null).comparison(c,0,492,22);
        assertTrue(c.text.containsAll(List.of("MOS ↓","MOS ↑","ALE")));
        Survey walk=new Survey(app);
        walk.walk.calls.put("id",new Walk.Leg("id",1000));
        assertTrue(walk.hasVoice());
    }

    @Test public void walkWithoutCallsFitsEightTransitionsOnOnePage()throws Exception{
        Survey s=new Survey(RuntimeEnvironment.getApplication());
        s.begin("SIMULATION   /   Marche LTE");
        Walk w=s.walk;w.enable(1000,1000);
        for(int i=0;i<=8;i++){
            long t=1000+3000*i;
            var r=new SitePoint.Reading(""+(207+i),"1300",""+(123000+i),"20801","17","3","-95","-10","8",t);
            w.observe(r,List.of(),t,1,"","Mobile");
            s.recordPower(-95);
        }
        s.changes=w.changes.size();
        ShadowSystemClock.advanceBy(24,TimeUnit.SECONDS);
        s.finish();
        assertFalse(s.hasVoice());
        assertEquals(8,s.changes);
        assertEquals(3,WalkReport.pages(s));
        s.pdf(null);
        export(s,"walk-radio",Set.of());
    }

    private static void export(Survey s,String name,Set<String> maps)throws IOException{
        try(var out=new FileOutputStream("build/"+name+"-"+Build.VERSION.SDK_INT+".pdf")){
            RasterPdf.export(new File(s.root,s.base+".pdf"),out,maps,true);
        }
    }

    @Test public void groupsBreakAtThresholdAndAtMissingMeasurements(){
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        var prefs=app.getSharedPreferences("profile-test",0);
        var edit=prefs.edit();
        SignalLevels.save(edit,SignalLevels.Metric.RSRP,new SignalLevels.Scale(-90,-100,-110));
        edit.apply();
        s.levels=new SignalLevels(prefs);
        for(float dbm:new float[]{-101,-102.5f,-100,-101,0,-118,Float.NaN,-118,-115,-99,-102})
            s.points.add(new float[]{0,0,dbm});
        SignalProfile profile=new SignalProfile(s);
        assertEquals(-100,profile.threshold);
        assertEquals(9,profile.measured);
        assertEquals(7,profile.weak);
        assertEquals(5,profile.ranked.size());
        assertSame(profile.zone(1),profile.zone(2));
        assertEquals("P1 à P2",profile.zone(1).label());
        assertEquals(2,profile.zone(1).lowest);
        assertNull(profile.zone(3));
        assertNull(profile.zone(5));
        assertNull(profile.zone(7));
        assertEquals("P6",profile.ranked.get(0).label());
        assertEquals("P8 à P9",profile.ranked.get(1).label());
        assertEquals("P11",profile.zone(11).label());
        assertEquals(-102.5f,profile.power(2),0);
    }

    @Test public void missingDirectionsDoNotCountAsZero(){
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        Radio radio=new Radio(app);
        var config=new BenchLog.Config("iperf.lab",5201,5,1000,true,false,true,"");
        for(int i=0;i<3;i++){
            var run=new BenchLog.Run(config,0,"t"+i,"00:00",null,radio);
            s.net.runs.add(run);
            if(i!=1)run.results[0]=new PerfClient.Result(10*i,0,0);
        }
        assertEquals(10,ReportSummary.meanTcp(s.net,0),0);
        assertTrue(Double.isNaN(ReportSummary.meanTcp(s.net,1)));
    }

    @Test public void walkUsesTheNeighbourAtTheTimeOfEachMark()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Radio r=new Radio(app);
        Survey s=new Survey(app);
        s.begin("SIMULATION   /   Marche avec repères");
        s.walk.enable(s.start,s.start);
        r.pci="12";r.freq="1300";r.ci="12345";
        for(int i=1;i<=13;i++){
            ShadowSystemClock.advanceBy(5,TimeUnit.SECONDS);
            r.measured=Voice.now();
            r.rsrp=i%2==0?"-90":"-110";
            r.cells.clear();
            r.cells.add(new SitePoint.Reading(""+(20+i),r.freq,"","","","","-105","","",r.measured));
            SitePoint point=s.point(i/14f,.5f,r);
            s.walk.mark(point,"");
            s.recordPower(Integer.parseInt(r.rsrp));
        }
        s.finish();
        Bitmap plan=TerrainTest.factory();
        var report=new PlanReport(s,plan);
        assertEquals(7,report.profile.ranked.size());
        assertTrue(report.cards.isEmpty());
        Labels page=new Labels();
        new ReportSummary(s,report).draw(page);
        assertTrue(page.text.containsAll(List.of("21","+5","P1","P9")));
        assertFalse(page.text.contains("33"));
        s.pdf(plan);
        export(s,"zones-marche",Set.of("MOBILITY"));
        plan.recycle();
    }

    @Test public void eightZonesKeepTheirRangesAcrossComparisonPages()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        s.begin("SIMULATION   /   Site logistique · Bâtiment 02");
        Radio r=new Radio(app);
        r.route="Mobile";r.freq="1300";r.band="3";r.plmn="20801";r.tac="17";
        int[][] valleys={{7,-109},{16,-114},{34,-118},{45,-110},{50,-112},{58,-113},{67,-114},{78,-116}};
        var cfg=new BenchLog.Config("iperf.lab",5201,5,1000,true,true,true,"192.0.2.1,192.0.2.5,192.0.2.6");
        for(int i=1;i<=100;i++){
            ShadowSystemClock.advanceBy(57,TimeUnit.SECONDS);
            int power=-91+(int)Math.round(6*Math.cos(i*.32)+4*Math.sin(i*.22));
            for(int[] valley:valleys)power=Math.min(power,valley[1]+6*Math.abs(i-valley[0]));
            int pci=206+(i-1)/14;
            r.measured=Voice.now();
            r.pci=""+pci;r.ci=""+(12000+pci);r.rsrp=""+power;r.rsrq="-11";r.snr="9";
            r.cells.clear();
            int gap=i==34?14:i==67?5:i==58?3:Math.max(-15,-104-power);
            r.cells.add(new SitePoint.Reading(""+(pci+2),r.freq,""+(12002+pci),r.plmn,r.tac,r.band,""+(power+gap),"-12","7",r.measured));
            s.neighborPeak.observe(r,r.measured);
            int row=(i-1)/20,col=(i-1)%20;
            SitePoint point=s.point(((row%2==0?col:19-col)+.5f)/20,.14f+.18f*row,r);
            var run=new BenchLog.Run(cfg,i,point.key,point.when,point.pin,r);
            run.state="Terminé";s.net.runs.add(run);
            int speed=Math.max(7,75+3*(power+90));
            run.results[0]=new PerfClient.Result(speed,0,0);
            run.results[1]=new PerfClient.Result(speed/3.,0,0);
            for(int k=0;k<3;k++)s.net.echo(cfg.pings[k],14+6*k+i%10,run,run.utc,run.when,"Repos",run.route,run.cell);
            s.recordPower(power);
        }
        s.changes=7;
        s.finish();
        Bitmap plan=TerrainTest.factory();
        PlanReport report=new PlanReport(s,plan);
        assertEquals(8,report.profile.ranked.size());
        assertSame(report.profile.zone(50),report.profile.zone(51));
        assertEquals(34,report.profile.ranked.get(0).lowest);
        assertEquals(3+2+25,report.pages());
        Labels page=new Labels();
        new ReportSummary(s,report).draw(page);
        assertTrue(page.text.containsAll(List.of("P7","P16","P34","P45","P50","P58","P67","P78")));
        assertTrue(page.text.contains("P32 à P36"));
        assertTrue(page.text.stream().anyMatch(t->t.contains("8 zones")));
        assertFalse(page.text.contains("P49 à P51"));
        for(int offset:new int[]{0,50}){
            Labels table=new Labels();
            report.comparison(table,offset,112,12);
            assertTrue(table.text.contains("P49 à P51"));
        }
        s.pdf(plan);
        export(s,"zones",Set.of("RSRP"));
        s.lastCodec="Opus";s.lastScore=4.1;
        s.pdf(plan);
        export(s,"zones-voice",Set.of());
        plan.recycle();
    }

    @Test public void radioPointsAndThroughputKeepOnlyNetworkColumns()throws Exception{
        var app=RuntimeEnvironment.getApplication();
        Survey s=new Survey(app);
        s.begin("SIMULATION   /   Site logistique · Bâtiment 01");
        s.when="16/12/2026 · 09:30";
        s.voiceEvent("Serveur sélectionné · Rainbow");
        Radio r=new Radio(app);
        r.route="Mobile";r.freq="1300";r.band="3";r.plmn="20801";r.tac="17";
        int[] powers={-86,-91,-96,-103,-117,-108,-98,-90},pci={207,207,205,205,205,204,204,207};
        int[] down={86,79,64,46,8,24,57,81},up={27,23,19,12,2,6,16,24};
        int[] gap={-14,-9,-5,4,12,6,-3,-9};
        float[] x={.16f,.41f,.61f,.85f};
        var cfg=new BenchLog.Config("iperf.lab",5201,5,1000,true,true,true,"192.0.2.1,192.0.2.5");
        for(int i=0;i<8;i++){
            ShadowSystemClock.advanceBy(i==0?30:95,TimeUnit.SECONDS);
            r.measured=Voice.now();
            r.pci=""+pci[i];r.ci=""+(12000+pci[i]);r.rsrp=""+powers[i];
            r.rsrq=""+(-8-(i==4?8:i));r.snr=""+(18-Math.abs(86+powers[i])*2/3);
            r.cells.clear();
            int other=pci[i]==204?207:204;
            r.cells.add(new SitePoint.Reading(""+other,r.freq,""+(12000+other),r.plmn,r.tac,r.band,""+(powers[i]+gap[i]),"-12","7",r.measured));
            s.neighborPeak.observe(r,r.measured);
            SitePoint point=s.point(x[i<4?i:7-i],i<4?.27f:.81f,r);
            var run=new BenchLog.Run(cfg,i+1,point.key,point.when,point.pin,r);
            run.state="Terminé";s.net.runs.add(run);
            run.results[0]=new PerfClient.Result(down[i],0,0);
            run.results[1]=new PerfClient.Result(up[i],0,0);
            run.results[2]=new PerfClient.Result(i==4?.94:1,i==4?9:2,i==4?6:0);
            run.results[3]=new PerfClient.Result(1,2.1,0);
            for(int j=0;j<20;j++){
                s.net.echo(cfg.pings[0],j<18?16:26,run,run.utc,run.when,"Repos",run.route,run.cell);
                s.net.echo(cfg.pings[1],j<18?24:i==4?-1:44,run,run.utc,run.when,"Repos",run.route,run.cell);
            }
            s.event("P"+point.number+" · PCI "+r.pci+" · RSRP "+r.rsrp+" dBm · Test réseau terminé");
        }
        for(int i=0;i<400;i++)s.recordPower(i<240?-90:i<370?-100:i<392?-110:-117);
        s.changes=3;
        ShadowSystemClock.advanceBy(65,TimeUnit.SECONDS);
        s.finish();
        assertFalse(s.hasVoice());
        assertEquals("92.5 %",s.coverage());
        Bitmap plan=TerrainTest.factory();
        PlanReport report=new PlanReport(s,plan);
        assertEquals(Set.of(ReportMap.RSRP,ReportMap.RSRQ,ReportMap.RSSNR),report.maps.keySet());
        Labels c=new Labels();
        report.comparison(c,0,492,22);
        assertTrue(c.text.containsAll(List.of("EARFCN","Voisines","TCP ↓","TCP ↑","8.00","2.00")));
        assertFalse(c.text.stream().anyMatch(t->t.contains("MOS")||t.contains("ALE")));
        s.pdf(plan);
        export(s,"radio-report",Set.of("RSRP"));
        plan.recycle();
    }
}
