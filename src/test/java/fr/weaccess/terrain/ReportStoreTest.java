package fr.weaccess.terrain;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import java.nio.file.*;
import java.util.*;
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
@LooperMode(LooperMode.Mode.PAUSED)
public class ReportStoreTest {
    ActivityController<MainActivity> controller;
    MainActivity a;
    Path root;

    @Before public void setup(){
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        a=controller.get();
        a.show(3);
        root=a.survey.root.toPath();
    }
    @After public void close(){
        controller.pause().stop().destroy();
    }
    void waitForFiles()throws Exception{
        for(int i=0;i<200&&ReportStore.busy();i++)Thread.sleep(10);
        assertFalse(ReportStore.busy());
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(MainActivity.deletingReports);
    }
    AlertDialog openConfirmation(){
        ArrayList<View> buttons=new ArrayList<>();
        a.body.findViewsWithText(buttons,"Supprimer tous les rapports",View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,buttons.size());
        buttons.get(0).performClick();
        return ShadowAlertDialog.getLatestAlertDialog();
    }
    void click(AlertDialog dialog,int button){
        dialog.getButton(button).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void cancelThenClearAllSessionsAndStartAgain()throws Exception{
        Survey old=a.survey;
        old.begin("Bâtiment A");
        old.point(.25f,.2f,a.radio);
        old.finish();
        a.prefs.edit().putInt("homePage",4).apply();
        a.voice.mos="3.40";a.voice.sdkCount=5;
        LocalScore.detail="ancien score";TestAudio.last="ancien appel";
        a.show(2);a.show(3);
        Path data=Files.createDirectories(old.directory().toPath());
        for(String file:List.of("points.csv","cellules.csv","reseau.csv","ping.csv","0123456789ab_mont.wav",
                "0123456789ab_mont.scores","0123456789ab_desc.scores.tmp","0123456789ab_echo.scores"))
            Files.createFile(data.resolve(file));
        Files.createFile(root.resolve(old.base+".pdf"));
        Files.createFile(root.resolve("Terrain_ancien.csv"));
        Files.createFile(root.resolve("Terrain_ancien.pdf.part"));
        Files.createFile(Files.createDirectories(root.resolve("Terrain_ancien")).resolve(Walk.TABLES[0]));
        Path exported=Files.createFile(root.resolveSibling("export.pdf"));
        Path other=Files.createFile(root.resolve("autre.txt"));
        Path account=Files.createFile(a.getNoBackupFilesDir().toPath().resolve("acces"));

        click(openConfirmation(),AlertDialog.BUTTON_NEGATIVE);
        assertTrue(old.file.exists());assertTrue(Files.exists(data));
        assertSame(old,a.survey);
        click(openConfirmation(),AlertDialog.BUTTON_POSITIVE);
        waitForFiles();
        assertEquals(List.of("autre.txt"),Arrays.asList(old.root.list()));
        assertTrue(Files.exists(exported));assertTrue(Files.exists(other));assertTrue(Files.exists(account));
        assertEquals(4,a.homePage());
        assertNotSame(old,a.survey);assertSame(a.survey,a.ui.points.owner);
        assertTrue(a.survey.points.isEmpty());assertNull(a.survey.file);
        assertEquals("Aucune session",a.fields.get("res").getText().toString());
        assertEquals("",LocalScore.detail);assertEquals("",TestAudio.last);assertEquals("",a.voice.mos);
        a.choose("zip");assertEquals("Aucun fichier disponible",ShadowToast.getTextOfLatestToast());
        a.startStop();assertTrue(a.survey.running());assertTrue(a.survey.file.exists());
    }
    @Test public void onlyPrivateReportsAreRemoved()throws Exception{
        assertEquals(ReportStore.Result.EMPTY,ReportStore.deleteAll(root.toFile()));
        Path outside=Files.createDirectories(root.resolveSibling("outside"));
        Path saved=Files.createFile(outside.resolve("Terrain_save.csv"));
        Path alias=Files.createSymbolicLink(root.resolveSibling("alias"),outside);
        assertEquals(ReportStore.Result.UNAVAILABLE,ReportStore.deleteAll(alias.toFile()));
        assertEquals(ReportStore.Result.UNAVAILABLE,ReportStore.deleteAll(saved.toFile()));
        Path nested=Files.createDirectories(root.resolve("Terrain_test/audio"));
        Files.createSymbolicLink(nested.resolve("link"),outside);
        Files.createSymbolicLink(root.resolve("archive.pdf"),saved);
        Path unrelated=Files.createDirectories(root.resolve("utilisateur")).resolve("archive.csv");
        Files.createFile(unrelated);
        assertEquals(ReportStore.Result.DELETED,ReportStore.deleteAll(root.toFile()));
        assertTrue(Files.exists(saved));assertTrue(Files.exists(unrelated));assertFalse(Files.exists(nested));
        assertEquals(ReportStore.Result.EMPTY,ReportStore.deleteAll(root.toFile()));
    }
    @Test public void checkAgainWhenConfirmingAndBlockActiveWork()throws Exception{
        Path pdf=Files.createFile(root.resolve("Terrain_test.pdf"));
        AlertDialog confirm=openConfirmation();
        a.reporting=true;
        click(confirm,AlertDialog.BUTTON_POSITIVE);
        assertFalse(MainActivity.deletingReports);assertTrue(Files.exists(pdf));
        a.reporting=false;
        a.survey.begin("Active");assertFalse(a.canDeleteReports());a.survey.finish();
        a.loadingScores=true;assertFalse(a.canDeleteReports());a.loadingScores=false;
        a.stopPending=true;assertFalse(a.canDeleteReports());a.stopPending=false;
        a.voice.inCall=true;assertFalse(a.canDeleteReports());a.voice.inCall=false;
        LocalScore.jobs.incrementAndGet();
        try{assertFalse(a.canDeleteReports());}finally{LocalScore.jobs.decrementAndGet();}
        TestAudio.writes.incrementAndGet();
        try{assertFalse(a.canDeleteReports());}finally{TestAudio.writes.decrementAndGet();}
        a.voice.relay.begin(a.survey.directory(),"0123456789ab","x","x@lab",false,"128356",0);
        a.voice.relay.end("0123456789ab",true,1);
        assertFalse(a.canDeleteReports());a.voice.relay.clear();
        a.createExport(pdf.toFile(),Set.of("RSRP"));
        assertFalse(a.canDeleteReports());
        a.onActivityResult(12,MainActivity.RESULT_CANCELED,null);
        assertNull(a.exporting);assertNull(a.exportMaps);
        assertTrue(a.canDeleteReports());assertTrue(Files.exists(pdf));
    }
    @Test public void exportBlocksDeletionUntilCopyCompletes()throws Exception{
        Path pdf=Files.write(root.resolve("Terrain_test.pdf"),new byte[]{1,2,3});
        Path copy=Files.createFile(root.resolveSibling("copy.pdf"));
        a.createExport(pdf.toFile(),null);
        a.onActivityResult(12,MainActivity.RESULT_OK,new Intent().setData(Uri.fromFile(copy.toFile())));
        assertFalse(a.canDeleteReports());
        waitForFiles();
        assertArrayEquals(Files.readAllBytes(pdf),Files.readAllBytes(copy));
        assertTrue(a.canDeleteReports());
    }
    @Test public void anotherRecorderAlsoProtectsSharedHistory()throws Exception{
        Survey other=new Survey(a);
        other.begin("Autre fenêtre");
        try{assertFalse(a.canDeleteReports());}finally{other.finish();}
        assertTrue(a.canDeleteReports());
    }
    @Test public void failedCsvDuringStopDoesNotLockHistory()throws Exception{
        Survey s=a.survey;
        s.begin("Stockage");
        s.markCall(.2f,.3f,a.radio,"0123456789ab");
        a.stopSurvey();assertTrue(a.stopPending);
        s.writer.close();
        s.event("Échec simulé");
        assertFalse(s.running());
        a.tick.run();
        waitForFiles();
        assertFalse(a.stopPending);assertNull(s.pending);
        assertTrue(a.canDeleteReports());
    }
    @Test public void interruptedCaptureDoesNotBlockHistoryAfterRecreation()throws Exception{
        a.survey.begin("Appel interrompu");
        a.voice.trial.engaged=true;a.voice.inCall=true;
        a.voice.trial.key="0123456789ab";
        TestAudio.arm(new TestAudio(a.survey.directory(),a.voice.trial.key,true,new short[]{0,0}));
        try{
            controller.recreate();
            a=controller.get();
            assertNull(TestAudio.current);
            assertTrue(TestAudio.silenceTail);
            assertEquals(0,TestAudio.writes.get());
            assertTrue(a.canDeleteReports());
        }finally{TestAudio.silenceTail=false;TestAudio.current=null;}
    }
    @Test public void deletionBlocksNewMeasurementsUntilUiIsReset()throws Exception{
        Files.createFile(root.resolve("Terrain_test.csv"));
        openConfirmation().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        // Android dispatches the positive button through its own Handler.
        for(int i=0;i<100&&!MainActivity.deletingReports;i++)shadowOf(Looper.getMainLooper()).runOneTask();
        assertTrue(MainActivity.deletingReports);
        a.startStop();assertFalse(a.survey.running());
        waitForFiles();
        assertTrue(a.canDeleteReports());
    }
}
