package fr.weaccess.terrain;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.robolectric.shadows.ShadowAlertDialog;
import android.os.*;
import java.util.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,36},qualifiers="w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class FieldUiTest {
    ActivityController<MainActivity> controller;
    MainActivity a;
    @Before public void setup(){
        controller=Robolectric.buildActivity(MainActivity.class).setup();
        a=controller.get();
    }
    @After public void close(){
        a.voice.ready=false;controller.pause().stop().destroy();
    }
    void render(String name,int width,int height)throws Exception{
        int w=a.dp(width),h=a.dp(height);
        // Apply the layout request made by Android when auto-sizing metric values.
        for(int pass=0;pass<2;pass++){
            a.root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            a.root.layout(0,0,w,h);
        }
        if(a.ui.dock.getVisibility()!=View.GONE)assertTrue(a.ui.dock.getBottom()<=a.ui.nav.getTop());
        assertTrue(a.ui.nav.getBottom()<=h);
        assertTrue(a.scroll.getHeight()>a.dp(100));
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        a.root.draw(new Canvas(b));
        try(var stream=new FileOutputStream("build/ui-"+name+".png")){b.compress(Bitmap.CompressFormat.PNG,100,stream);}
        b.recycle();
    }
    @Test public void chooseRadioHomeAndRestart(){
        a.ui.settings.performClick();
        var menu=ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(menu).clickOnItem(6);
        var choices=ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Mesure",choices.getListView().getItemAtPosition(choices.getListView().getCheckedItemPosition()));
        assertEquals("Radio",choices.getListView().getItemAtPosition(2));
        Shadows.shadowOf(choices).clickOnItem(2);
        controller.recreate();
        a=controller.get();
        assertEquals(0,a.page);
        assertTrue(a.nav[0].isSelected());
        a.show(1);
        a.getOnBackPressedDispatcher().onBackPressed();
        assertEquals(0,a.page);
    }
    @Test public void signalSettingsValidateAndPersist()throws Exception{
        a.survey.begin("Seuils");
        a.survey.recordPower(-103);a.survey.recordPower(-106);
        assertEquals("50.0 %",a.survey.coverage());
        a.ui.settings.performClick();
        var menu=ShadowAlertDialog.getLatestAlertDialog();
        Shadows.shadowOf(menu).clickOnItem(7);
        var dialog=ShadowAlertDialog.getLatestAlertDialog();
        ArrayList<EditText> inputs=new ArrayList<>();
        View decor=dialog.getWindow().getDecorView();
        TerrainTest.collectInputs(decor,inputs);
        assertEquals(9,inputs.size());
        int width=a.dp(340),height=a.dp(740);
        decor.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));
        decor.layout(0,0,width,decor.getMeasuredHeight());
        decor.getViewTreeObserver().dispatchOnPreDraw();
        for(EditText input:inputs){
            assertTrue(input.getWidth()>input.getCompoundPaddingLeft()+input.getCompoundPaddingRight());
            float start=input.getLayout().getLineLeft(0)-input.getScrollX();
            float end=input.getLayout().getLineRight(0)-input.getScrollX();
            assertTrue("Champ hors cadre "+input.getContentDescription()+" "+start+".."+end,start>=-1&&end<=input.getWidth()+1);
            assertEquals(1,input.getLineCount());
        }
        Bitmap preview=Bitmap.createBitmap(width,decor.getMeasuredHeight(),Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(preview));
        try(var stream=new FileOutputStream("build/ui-seuils.png")){
            preview.compress(Bitmap.CompressFormat.PNG,100,stream);
        }
        preview.recycle();
        assertEquals("-95",a.str(inputs.get(0)));
        var save=dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
        inputs.get(1).setText("-107");
        inputs.get(4).setText("-10");
        save.performClick();
        assertTrue(dialog.isShowing());assertNotNull(inputs.get(4).getError());
        assertEquals(-105,new SignalLevels(a.prefs).rsrp.yellow);
        inputs.get(4).setText("-13");
        inputs.get(6).setText("");
        save.performClick();
        assertTrue(dialog.isShowing());assertNotNull(inputs.get(6).getError());
        inputs.get(6).setText("10");
        save.performClick();
        assertFalse(dialog.isShowing());
        assertEquals("100.0 %",a.survey.coverage());
        assertEquals("RSRP ≥ -107 dBm",a.survey.coverageLabel());
        a.survey.finish();
        new SignalDialog(a).show();
        dialog=ShadowAlertDialog.getLatestAlertDialog();
        ArrayList<View> buttons=new ArrayList<>();
        dialog.getWindow().getDecorView().findViewsWithText(buttons,"Rétablir",View.FIND_VIEWS_WITH_TEXT);
        buttons.get(0).performClick();
        dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        controller.recreate();a=controller.get();
        assertEquals(-107,a.survey.levels.rsrp.yellow);
        assertEquals(-13,a.levels.get(SignalLevels.Metric.RSRQ).yellow);
        assertEquals(10,a.levels.get(SignalLevels.Metric.RSSNR).green);
        a.survey.begin("Seuils mémorisés");
        a.survey.recordPower(-106);
        a.survey.finish();
        new SignalDialog(a).show();
        dialog=ShadowAlertDialog.getLatestAlertDialog();
        buttons.clear();
        dialog.getWindow().getDecorView().findViewsWithText(buttons,"Rétablir",View.FIND_VIEWS_WITH_TEXT);
        buttons.get(0).performClick();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals(-105,a.levels.rsrp.yellow);
        assertEquals(-105,new Survey(a).levels.rsrp.yellow);
        assertEquals(-107,a.survey.levels.rsrp.yellow);
        assertEquals("100.0 %",a.survey.coverage());
    }

    @Test public void liveColorsAndMissingReadings(){
        a.show(0);
        a.radio.measured=Voice.now();a.radio.pci="205";
        a.radio.rsrp="-95";a.radio.rsrq="-17";a.radio.snr="0";
        a.radio.cells.add(new SitePoint.Reading("207","37900","","","","B38","-103","-19","",Voice.now()));
        a.refresh();
        assertEquals(SignalLevels.GREEN,a.fields.get("rsrp").getTag());
        assertEquals(SignalLevels.ORANGE,a.fields.get("rsrq").getTag());
        assertEquals(SignalLevels.YELLOW,a.fields.get("snr").getTag());
        var neighbor=(LinearLayout)a.ui.neighborTable.getChildAt(1);
        assertEquals(SignalLevels.YELLOW,neighbor.getChildAt(2).getTag());
        a.radio.clear();a.refresh();
        assertEquals(SignalLevels.GRAY,a.fields.get("rsrp").getTag());
        assertEquals(SignalLevels.GRAY,a.fields.get("snr").getTag());
    }

    @Test public void neighborsFollowServingCellAndRefresh()throws Exception{
        a.show(0);
        var table=a.ui.neighborTable;
        assertSame(a.body.getChildAt(1),table.getParent());
        assertEquals(View.GONE,table.getVisibility());
        a.radio.cells.add(new SitePoint.Reading("207","37900","","","","B38","-101","-11","",1));
        a.radio.cells.add(new SitePoint.Reading("503","262143","","","","LTE","-120","","",1));
        a.refresh();
        assertEquals(3,table.getChildCount());
        assertEquals(View.VISIBLE,table.getVisibility());
        render("voisines",320,860);
        LinearLayout row=(LinearLayout)table.getChildAt(2);
        String[] expected={"503","262143","-120","—"};
        for(int i=0;i<expected.length;i++){
            TextView value=(TextView)row.getChildAt(i);
            assertEquals(expected[i],value.getText().toString());
            assertEquals(1,value.getLineCount());
        }
        a.radio.cells.remove(0);
        a.refresh();
        assertEquals(2,table.getChildCount());
        assertEquals("503",((TextView)((LinearLayout)table.getChildAt(1)).getChildAt(0)).getText().toString());
        a.radio.clear();
        a.refresh();
        assertEquals(View.GONE,table.getVisibility());
        assertEquals(View.VISIBLE,a.ui.noNeighbors.getVisibility());
    }
    @Test public void neighborGapsFollowCurrentServiceAndClearOnRefresh()throws Exception{
        Shadows.shadowOf(a.getApplication()).grantPermissions("android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION","android.permission.READ_PHONE_STATE");
        a.show(0);
        Radio r=a.radio;
        r.status="Simulation";r.route="Mobile";r.band="B38";r.pci="205";r.freq="37900";
        r.ci="120205";r.plmn="00101";r.tac="17";r.rsrp="-103";r.rsrq="-13";r.snr="7";
        r.rssi="-76";r.ta="1";r.cqi="10";r.dataId=1;
        for(int i=0;i<120;i++)a.survey.graph.add(-103+(int)(5*Math.sin(i*.12)+2*Math.cos(i*.5)));
        long now=r.measured=Voice.now();
        r.cells.addAll(TerrainTest.neighborReadings(now));
        a.refresh();
        render("voisines-ecart",384,970);
        render("voisines-compact",320,970);
        var table=a.ui.neighborTable;
        String[] gaps={"+7","+5","+4","0","-14","—"};
        for(int i=0;i<gaps.length;i++){
            LinearLayout row=(LinearLayout)table.getChildAt(i+1);
            assertEquals(gaps[i],((TextView)row.getChildAt(4)).getText().toString());
            assertEquals(i<2,((android.graphics.drawable.ColorDrawable)row.getBackground()).getColor()==NeighborSignal.HIGHLIGHT);
            assertEquals(i<2?NeighborSignal.INK:MainActivity.DIM,((TextView)row.getChildAt(4)).getCurrentTextColor());
            for(int j=0;j<5;j++)assertEquals(1,((TextView)row.getChildAt(j)).getLineCount());
        }
        LinearLayout first=(LinearLayout)table.getChildAt(1);
        TextView gap=(TextView)first.getChildAt(4);
        assertEquals(SignalLevels.YELLOW,first.getChildAt(2).getTag());
        r.rsrp="-100";a.refresh();
        assertEquals("+4",gap.getText().toString());
        assertEquals(MainActivity.CARD,((android.graphics.drawable.ColorDrawable)first.getBackground()).getColor());
        r.rsrp="-101";a.refresh();
        assertEquals("+5",gap.getText().toString());
        assertEquals(NeighborSignal.HIGHLIGHT,((android.graphics.drawable.ColorDrawable)first.getBackground()).getColor());
        r.rsrp="-90";a.refresh();
        assertEquals("-6",gap.getText().toString());
        assertEquals(MainActivity.CARD,((android.graphics.drawable.ColorDrawable)first.getBackground()).getColor());
        r.rsrp="-105";a.refresh();
        assertEquals("+9",gap.getText().toString());
        r.measured=now-5001;a.refresh();
        assertEquals("—",gap.getText().toString());
        assertEquals(MainActivity.CARD,((android.graphics.drawable.ColorDrawable)first.getBackground()).getColor());
        r.measured=now;r.rsrp="";a.refresh();
        assertEquals("—",gap.getText().toString());
    }
    @Test public void gaugeIsHomeAndHasNoFakeScores()throws Exception{
        assertEquals(1,a.page);assertTrue(a.nav[1].isSelected());
        assertEquals("",a.ui.gauge.score);
        render("empty",320,604);
        a.survey.name="Bâtiment A · Niveau 1";
        a.voice.ready=true;a.voice.path="Écho ALE";a.voice.sdkCount=9;a.voice.mos="4.20";
        a.voice.rtt="42";a.voice.jitter="6";a.voice.pctLost="0.3";
        a.radio.rsrp="-91";a.radio.rsrq="-10";a.radio.snr="17";a.radio.band="B38";a.radio.pci="205";a.radio.measured=Voice.now();
        a.radio.route="Mobile";a.radio.status="LTE";
        a.refresh();assertEquals("4.20",a.ui.gauge.score);assertEquals("Bonne qualité",a.ui.gauge.caption);
        assertEquals("42 ms",a.fields.get("qRtt").getText().toString());
        render("mesure",384,816);
        a.nav[2].performClick();assertEquals(2,a.page);a.getOnBackPressedDispatcher().onBackPressed();assertEquals(1,a.page);
        assertEquals("4.20",a.ui.gauge.score);
        a.startStop();assertTrue(a.survey.running());assertEquals("",a.ui.gauge.score);
    }
    private Bitmap awaitHeat()throws Exception{
        for(int i=0;i<500&&a.plan.overlay==null;i++){
            Thread.sleep(10);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertNotNull(a.plan.overlay);
        return a.plan.overlay;
    }
    private CompoundButton showRadioPlan(int columns){
        a.image=TerrainTest.factory();
        a.selectLayer(Plot.RSRP);
        Radio radio=new Radio(a);
        radio.pci="15";radio.measured=Voice.now();radio.snr="0";radio.rsrq="-11";
        for(int row=0;row<5;row++)for(int col=0;col<columns;col++){
            float x=((row%2==0?col:columns-1-col)+.5f)/columns;
            radio.rsrp=Integer.toString(Math.round(-80-x*40+2*(row-2)));
            a.survey.point(x,.15f+.17f*row,radio);
        }
        a.show(2);
        var choices=new ArrayList<View>();
        a.root.findViewsWithText(choices,"Carte de chaleur",View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,choices.size());
        return (CompoundButton)choices.get(0);
    }
    @Test public void denseHeatRevealsNumbersOnZoom()throws Exception{
        showRadioPlan(20).performClick();
        Bitmap heat=awaitHeat();
        render("chaleur-100",360,800);
        assertTrue(Plot.compactMarkers(a.plan.area,100,a.plan.d));
        a.plan.zoomBy(2);a.refresh();
        render("chaleur-zoom",360,800);
        assertFalse(Plot.compactMarkers(a.plan.area,100,a.plan.d));
        assertSame(heat,a.plan.overlay);
    }
    @Test public void heatPreviewTracksLayerValuesAndZoom()throws Exception{
        var toggle=showRadioPlan(10);
        assertFalse(toggle.isChecked());
        toggle.performClick();
        Bitmap first=awaitHeat();
        render("chaleur",384,840);
        a.plan.zoomBy(1.7f);a.refresh();
        assertSame(first,a.plan.overlay);
        a.selectLayer(Plot.DOWN);a.refresh();
        assertNull(a.plan.overlay);
        assertTrue(a.fields.get("legend").getText().toString().contains("Aucune mesure"));
        a.survey.points.get(0)[3]=4.2f;a.refresh();
        Bitmap second=awaitHeat();
        a.survey.points.get(0)[3]=2.2f;a.refresh();
        assertNotSame(second,awaitHeat());
        a.selectLayer(7);a.refresh();
        assertTrue(a.fields.get("legend").getText().toString().contains("Jaune ≥ 0"));
        assertNotNull(awaitHeat());
        a.show(1);a.show(2);
        assertTrue(a.plan.heatEnabled);
        var choices=new ArrayList<View>();
        a.root.findViewsWithText(choices,"Carte de chaleur",View.FIND_VIEWS_WITH_TEXT);
        choices.get(0).performClick();
        assertFalse(a.plan.heatEnabled);assertNull(a.plan.overlay);
    }

    @Test public void selectionDoesNotStartMeasurement()throws Exception{
        a.survey.begin("Zone de test");a.image=TerrainTest.factory();a.show(2);
        PointUi p=a.ui.points;
        p.select(.4f,.7f);assertEquals(0,a.survey.points.size());assertFalse(a.voice.attempt);
        assertFalse(a.voice.trial.engaged);assertEquals(0,a.survey.sites.size());
        assertEquals("Enregistrer le repère",a.ui.action.getText().toString());
        a.ui.action.performClick();assertEquals(1,a.survey.points.size());
        assertTrue(a.survey.sites.isEmpty());assertFalse(a.voice.attempt);
        a.plan.zoomBy(1.5f);assertEquals(1.5,a.plan.zoom,0);a.plan.resetZoom();assertEquals(1,a.plan.zoom,0);
        a.voice.trial.startEcho(true,5,5,new short[]{0},Voice.now());
        p.select(.31f,.45f);assertEquals(1,a.survey.points.size());assertFalse(a.voice.attempt);
        assertEquals("Lancer le test",a.ui.action.getText().toString());a.voice.abort();
    }
    @Test public void retainNewSelectionWhenStartingOnSameMap()throws Exception{
        a.image=TerrainTest.factory();a.show(2);
        PointUi p=a.ui.points;p.select(.2f,.4f);
        a.survey=new Survey(a);a.survey.begin("Zone");a.show(2);
        assertArrayEquals(new float[]{.2f,.4f},p.pick,.0001f);
        assertTrue(a.survey.points.isEmpty());
        a.image=TerrainTest.factory();a.show(2);assertNull(p.pick);
    }
    @Test public void resultBoundToSelectedPoint()throws Exception{
        Survey s=a.survey;
        a.image=TerrainTest.factory();s.begin("Atelier A");
        a.radio.status="LTE";a.radio.route="Mobile";
        for(int i=1;i<=5;i++){
            SitePoint p=new SitePoint(i,i*.16f,.48f,Trial.id(),"00:00:15",1000);
            p.metrics.echo=true;p.ale=p.metrics.ale=i==3?"4.20":i==2?"3.60":"4.04";
            p.metrics.round="";p.metrics.reason="Retour audio incomplet";p.metrics.rtt="42";p.metrics.jitter="6";p.metrics.loss="0.3";p.metrics.cuts="0";p.metrics.gap="0";
            int[] level={-90,-89,-92,-90,-97,-102,-106,-100,-94,-96,-95,-92,-93,-94,-91};
            for(int j=0;j<level.length;j++){
                long tm=1000+j*1000;
                SitePoint.Reading r=new SitePoint.Reading(j<6?"207":"205","37900",""+(j<6?100:101),"00101","1","B38",""+level[j],"-10","17",tm);
                p.observe(r,List.of(),tm,"Mobile");p.observe(r,List.of(),tm,"Mobile");
            }
            assertEquals(15,p.timeline.size());assertEquals(2,p.transitions.size());
            p.connected=true;p.activeAt=2000;p.end(16000,false);p.state="ALE seul";p.updatePin();s.points.add(p.pin);s.sites.add(p);
        }
        a.show(2);render("carte",384,816);
        a.ui.points.select(.48f,.48f);assertEquals(3,a.ui.points.index);
        render("plan",384,816);
        a.ui.action.performClick();assertSame(s.sites.get(2),a.ui.points.result);
        assertEquals("4,20",a.fields.get("resultScore").getText().toString());
        render("resultat",384,816);
        a.ui.points.open(a.ui.points.result,true);assertTrue(a.ui.points.diagnostic);
        render("diagnostic",384,816);
        assertEquals("42 ms",a.fields.get("pointRtt").getText().toString());
        assertEquals("17,0 dB",a.fields.get("medS").getText().toString());
        assertNotNull(a.fields.get("pointRtt").getLayout());
        a.getOnBackPressedDispatcher().onBackPressed();assertFalse(a.ui.points.diagnostic);a.getOnBackPressedDispatcher().onBackPressed();assertNull(a.ui.points.result);
        assertNotNull(a.plan);assertEquals(5,s.points.size());
        a.survey=new Survey(a);a.show(2);assertNull(a.ui.points.pick);assertNull(a.ui.points.result);
        s.close();
    }
}
