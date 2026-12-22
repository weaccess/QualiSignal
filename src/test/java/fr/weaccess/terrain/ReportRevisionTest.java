package fr.weaccess.terrain;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Looper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,36})
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ReportRevisionTest {
    static final String KEY="abcdef123456";
    ActivityController<MainActivity> controller;
    MainActivity a;
    Survey s;
    File pdf;

    @Before public void setup()throws Exception{
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        a=controller.get();
        shadowOf(Looper.getMainLooper()).idle();
        s=a.survey;
        s.begin("Rapport");
        pdf=new File(s.root,s.base+".pdf");
    }
    @After public void close(){controller.pause().stop().destroy();}

    void waitForFiles()throws Exception{
        for(int i=0;i<500;i++){
            shadowOf(Looper.getMainLooper()).idle();
            if(!ReportStore.busy()&&!a.reporting&&!a.loadingScores){
                shadowOf(Looper.getMainLooper()).idle();
                if(!ReportStore.busy()&&!a.reporting&&!a.loadingScores)return;
            }
            Thread.sleep(10);
        }
        fail("Opération sur les rapports bloquée");
    }
    SitePoint call(){
        SitePoint p=s.markCall(.2f,.3f,a.radio,KEY);
        p.end(Voice.now(),false);
        s.pending=null;
        return p;
    }
    void importNotes()throws Exception{
        File zip=new File(a.getCacheDir(),"station.zip");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){
            out.putNextEntry(new ZipEntry("visqol.csv"));
            out.write((LocalScore.head+KEY+";mont;1;13;3.200;OK\n"+KEY+";mont;2;31;3.800;OK\n"+
                       "222222222222;mont;1;13;4.8;OK\n").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(KEY+"_mont.wav"));out.write(42);
        }
        a.onActivityResult(14,MainActivity.RESULT_OK,new Intent().setData(Uri.fromFile(zip)));
        waitForFiles();
    }
    Map<String,byte[]> bundle()throws Exception{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        MainActivity.bundle(new File(s.root,s.base+".zip"),data);
        Map<String,byte[]> result=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data.toByteArray()))){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null)result.put(entry.getName(),zip.readAllBytes());
        }
        return result;
    }
    String csv(String name)throws Exception{return new String(bundle().get(name),StandardCharsets.UTF_8);}
    @Test public void failedRegenerationPreservesCompleteOldArchiveAndAllowsRetry()throws Exception{
        SitePoint p=call();
        p.apply(new double[]{3,Double.NaN,Double.NaN},"Rainbow");
        s.finish();s.pdf(null);
        File previous=RasterPdf.tables(s.directory());
        Map<String,byte[]> old=bundle();
        Path occupied=Files.createDirectory(new File(s.root,s.base+".pdf.part").toPath());
        importNotes();
        assertTrue(s.error.startsWith("Échec du PDF"));
        assertEquals("3.00",p.mont());assertEquals("Rainbow",p.source);
        assertEquals(previous,RasterPdf.tables(s.directory()));
        Map<String,byte[]> after=bundle();
        assertEquals(old.keySet(),after.keySet());
        for(String name:old.keySet())assertArrayEquals(name,old.get(name),after.get(name));
        Files.delete(occupied);
        importNotes();
        assertEquals("",s.error);
        assertFalse(previous.exists());
        assertEquals("3.50",p.mont());assertEquals("ZIP",p.source);
        assertTrue(csv("points.csv").contains(";3.50;2;"));
        assertTrue(csv("visqol.csv").contains(KEY+";mont;1;;3.200;ZIP"));
        assertFalse(bundle().containsKey(KEY+"_mont.wav"));
        assertFalse(csv("visqol.csv").contains("222222222222"));
        assertTrue(LocalScore.history(s.directory()).contains("3,50"));
        File published=RasterPdf.tables(s.directory());
        importNotes();
        assertEquals(published,RasterPdf.tables(s.directory()));
        assertEquals("Aucune note supplémentaire à importer",ShadowToast.getTextOfLatestToast());
        LocalScore.save(s.directory(),KEY,"mont",KEY+";mont;1;;1.200;Rainbow\n");
        assertEquals(1,LocalScore.files(s.directory()).length);
        assertTrue(LocalScore.history(s.directory()).contains("3,50"));
        controller.recreate();a=controller.get();a.show(3);a.scores();waitForFiles();
        var picker=ShadowAlertDialog.getLatestAlertDialog();
        assertEquals(s.base,picker.getListView().getItemAtPosition(0));
        shadowOf(picker).clickOnItem(0);waitForFiles();
        var detail=ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(shadowOf(detail).getMessage().toString().contains("3,50"));
    }
    @Test public void walkImportChangesOnlyMatchingCalls()throws Exception{
        s.walk.enable(s.start,s.start);
        Walk.Leg leg=new Walk.Leg(KEY,s.start);
        s.walk.calls.put(KEY,leg);
        s.finish();s.pdf(null);
        importNotes();
        assertEquals("3.50",leg.mont());
        assertTrue(csv("appels_marche.csv").contains(";3.50;"));
        assertTrue(csv("appels_marche.csv").contains(";ZIP\n"));
        assertTrue(csv("visqol.csv").contains(KEY+";mont;2;;3.800;ZIP"));
        assertTrue(LocalScore.history(s.directory()).contains("3,50"));
        assertFalse(bundle().containsKey("points.csv"));
    }
    @Test public void manualAndPairedPointsShareOrderedTables()throws Exception{
        a.radio.measured=Voice.now();a.radio.pci="222";a.radio.rsrp="-91";
        SitePoint first=s.point(.1f,.1f,a.radio);
        SitePoint second=call();
        SitePoint third=s.point(.3f,.3f,a.radio);
        s.finish();s.pdf(null);
        String[] points=csv("points.csv").split("\n");
        assertEquals(4,points.length);
        assertTrue(points[1].startsWith("1;"+first.key+";"));
        assertTrue(points[2].startsWith("2;"+second.key+";"));
        assertTrue(points[3].startsWith("3;"+third.key+";"));
        assertTrue(csv("cellules.csv").contains("1;"+first.key+";au toucher"));
        assertTrue(csv("cellules.csv").contains("3;"+third.key+";au toucher"));
        String[] headers=points[0].split(";",-1),manual=points[1].split(";",-1);
        assertEquals(headers.length,manual.length);
        for(String col:List.of("mode_voix","phrases_mont","conversation_ms","mos_desc"))
            assertEquals("",manual[Arrays.asList(headers).indexOf(col)]);
    }
    @Test public void lateArrivalCannotMixGenerations()throws Exception{
        SitePoint p=call();s.finish();s.pdf(null);
        double[] scores={4,4,4};
        LocalScore.save(s.directory(),KEY,"mont",LocalScore.uplink(KEY,scores,"Rainbow"));
        assertFalse(bundle().containsKey("visqol.csv"));
        s.pdf(null);
        assertFalse(bundle().containsKey("visqol.csv"));
        p.apply(scores,"Rainbow");s.pdf(null);
        assertTrue(csv("visqol.csv").contains("4.000;Rainbow"));
        assertTrue(csv("points.csv").contains(";4.00;3;"));
    }
    @Test public void legacyTablesAndPdfStillExport()throws Exception{
        s.finish();assertTrue(s.directory().mkdirs());
        Files.write(pdf.toPath(),new byte[]{1,2,3});
        Files.writeString(new File(s.directory(),"points.csv").toPath(),"ancien");
        assertEquals("ancien",csv("points.csv"));
        assertArrayEquals(new byte[]{1,2,3},bundle().get(pdf.getName()));
    }
    @Test public void planChangeRechecksPendingReturnsAndSessionIdentity(){
        SitePoint p=call();s.finish();
        a.voice.relay.begin(s.directory(),KEY,"x","x@lab",false,"123456",Voice.now());
        a.voice.relay.end(KEY,true,Voice.now());
        a.pick();
        assertNull(shadowOf(a).getNextStartedActivityForResult());
        ShadowAlertDialog.getLatestAlertDialog().getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(11,shadowOf(a).getNextStartedActivityForResult().requestCode);
        a.onActivityResult(11,MainActivity.RESULT_CANCELED,null);
        a.installPlan(s,Bitmap.createBitmap(20,20,Bitmap.Config.ARGB_8888),false);
        assertSame(s,a.survey);assertNull(a.image);assertSame(p,s.sites.get(0));
        assertEquals(1,a.voice.relay.waiting());
        Bitmap plan=Bitmap.createBitmap(30,30,Bitmap.Config.ARGB_8888);
        a.installPlan(s,plan,true);
        assertNotSame(s,a.survey);assertNull(a.survey.file);assertSame(plan,a.image);
        assertEquals(0,a.voice.relay.waiting());
        a.installPlan(s,Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888),false);
        assertSame(plan,a.image);
    }
    @Test public void historyDoesNotReopenAfterNavigation()throws Exception{
        s.finish();
        for(int i=0;i<200;i++){
            File dir=new File(s.root,"Terrain_index_"+i);
            assertTrue(dir.mkdirs());
            LocalScore.save(dir,KEY,"desc",KEY+";desc;1;;3.50;OK\n");
        }
        assertEquals(200,LocalScore.sessions(s.root).length);
        a.show(3);
        var before=ShadowAlertDialog.getLatestAlertDialog();
        a.scores();a.show(1);waitForFiles();
        assertSame(before,ShadowAlertDialog.getLatestAlertDialog());
    }
}
