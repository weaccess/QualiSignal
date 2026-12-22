package fr.weaccess.terrain;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Process;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.regex.Pattern;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.*;
import org.tensorflow.lite.Interpreter;

/** Local analysis after hang-up. Only the single consumer thread owns LiteRT. */
final class LocalScore {
    static final ExecutorService queue=Executors.newSingleThreadExecutor();
    static final AtomicInteger jobs=new AtomicInteger();
    static final String IDLE="En attente d’un test à deux terminaux";
    static volatile String status=IDLE, detail="", diagnostic="";
    static volatile boolean testing;
    static final String head="essai;sens;phrase;debut_s;mos_lqo;diagnostic\n";
    private static Interpreter interpreter;
    private static ByteBuffer model;
    private static Speech up,down;

    static Speech engine(Context app,boolean mobile)throws IOException{
        Speech s=mobile?down:up;
        if(s!=null)return s;
        AssetManager am=app.getAssets();
        // Receiver needs the phrase transmitted by the opposite role.
        s=new Speech(TestAudio.load(app,!mobile),am.open("filters.dat"),am.open(mobile?"desc.vad":"mont.vad"));
        if(mobile)down=s;else up=s;
        return s;
    }
    static void load(Context app)throws IOException{
        if(interpreter!=null)return;
        try(InputStream in=app.getAssets().open("speech.tflite")){
            ByteArrayOutputStream o=new ByteArrayOutputStream();
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))>0)o.write(buf,0,n);
            model=ByteBuffer.allocateDirect(o.size()).order(ByteOrder.nativeOrder());
            model.put(o.toByteArray());model.rewind();
        }
        Interpreter t=new Interpreter(model,new Interpreter.Options().setNumThreads(1));
        try{
            t.allocateTensors();
            if(t.getSignatureInputs("predict").length!=85)throw new IOException("model");
            interpreter=t;
        }catch(Exception e){t.close();throw e;}
    }
    static Map<String,Object> inputs(double[] vector){
        if(vector.length!=84)throw new IllegalArgumentException();
        String[] names={"fvnsim","fvnsim10_","fstdnsim","fvdegenergy"};
        Map<String,Object> args=new HashMap<>();
        for(int i=0;i<84;i++){
            if(!Double.isFinite(vector[i]))throw new IllegalArgumentException();
            args.put(names[i/21]+(i%21),new float[]{(float)vector[i]});
        }
        args.put("tau",new float[]{.5f});return args;
    }
    static double score(double[] vector){
        Map<String,Object> args=inputs(vector);
        double mean=0;for(int i=0;i<21;i++)mean+=vector[i];
        if(mean/21<.15)return 1;
        float[][] prediction={{Float.NaN}};
        Map<String,Object> out=new HashMap<>();out.put("predictions",prediction);
        interpreter.runSignature(args,out,"predict");
        double s=prediction[0][0];
        if(!(s>=1&&s<=5))throw new IllegalArgumentException("out of range");
        return s;
    }
    static String fmt(double v){return Double.isFinite(v)?String.format(Locale.FRANCE,"%.2f",v):"—";}
    static double median(List<Double> vals){
        if(vals.isEmpty())return Double.NaN;
        ArrayList<Double> x=new ArrayList<>(vals);Collections.sort(x);int n=x.size();
        return (x.get((n-1)/2)+x.get(n/2))/2;
    }
    static String label(boolean mobile){return mobile?"Descendant":"Montant";}
    static void afterCall(Context app,TestAudio a,int count){
        if(app==null)return;
        jobs.incrementAndGet();
        status="Calcul local · "+label(a.mobile);detail=a.key;
        queue.execute(()->{
            try{
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                load(app);
                Speech engine=engine(app,a.mobile);
                double[] x=Speech.pcm(a.incoming,count);
                StringBuilder csv=new StringBuilder(),notes=new StringBuilder();
                List<Double> values=new ArrayList<>();
                for(int i=0;i<3;i++){
                    int t=(a.mobile?4:13)+18*i;
                    Speech.Result r=engine.analyse(x,t);
                    if(r.features!=null){
                        r.mos=score(r.features);values.add(r.mos);
                    }
                    if(i>0)notes.append("   /   ");
                    notes.append(fmt(r.mos));
                    csv.append(row(a.key,a.dir,i+1,r));
                }
                String score=values.isEmpty()?"Aucune phrase exploitable":fmt(median(values))+" / 5";
                save(a.root,a.key,a.dir,csv.toString());
                detail=a.key+"   ·   "+values.size()+"/3 phrases\n"+notes;
                status=label(a.mobile)+"   ·   "+score;
            }catch(Exception|LinkageError|OutOfMemoryError problem){
                detail=a.key+" · "+problem.getClass().getSimpleName();
                status="Calcul indisponible · vérifier l’autotest";
            }finally{jobs.decrementAndGet();}
        });
    }
    // A round trip is never a substitute for either direction of a paired test.
    static Speech.Result matchEcho(TestAudio a,Speech engine){
        Speech.Result r=new Speech.Result();
        if(a.emitted<32000+a.phrase.length)r.reason="émission incomplète";
        else if(a.received==0)r.reason="aucun PCM reçu";
        else if(!a.accepted)r.reason="pilote absent ou piste muette";
        else if(a.invalid)r.reason="format audio variable";
        else if(a.received<32000+a.phrase.length)r.reason="retour trop court";
        else {
            double[] x=Speech.pcm(a.incoming,a.received);
            // Reject accidental envelope matches and incomplete fragments before inference.
            int k=Speech.locate(x,engine.ref,.24);
            if(k<24000||k>60800||k+engine.ref.length>x.length)r.reason="phrase non corrélée";
            else {
                double[] y=Arrays.copyOfRange(x,k,k+engine.ref.length);
                if(Speech.power(y)<1e-8*y.length)r.reason="silence";
                else if(Speech.locate(Speech.blocks(y),Speech.blocks(engine.ref),.55)!=0)
                    r.reason="enveloppe non corrélée";
                else {r.start=k;r.features=engine.features(y);}
            }
        }
        return r;
    }
    static void echo(Context app,TestAudio a,boolean keep){
        jobs.incrementAndGet();
        status="Analyse de l’écho";detail=a.key;TestAudio.last="Vérification du retour";
        queue.execute(()->{
            Speech.Result r=new Speech.Result();
            try{
                if(!keep)r.reason="essai interrompu";
                else {
                    r=matchEcho(a,engine(app,false)); // mont.pcm is sent AND received
                    if(r.features!=null){load(app);r.mos=score(r.features);}
                }
            }catch(Exception|LinkageError|OutOfMemoryError problem){r.reason="calcul indisponible";}
            try{
                String msg=Double.isFinite(r.mos)?fmt(r.mos)+" / 5":"non noté · "+r.reason;
                status="ViSQOL aller-retour · "+msg;TestAudio.last=status;
                detail=a.key+" · TX "+a.emitted+" / RX "+a.received+" échantillons";
                save(a.root,a.key,"echo",row(a.key,"echo",1,r));
            }catch(IOException e){detail="Écriture du résultat impossible";}
            finally{jobs.decrementAndGet();}
        });
    }
    static String row(String key,String dir,int i,Speech.Result r){
        return key+";"+dir+";"+i+";"+(r.start<0?"":String.format(Locale.US,"%.3f",r.start/16000.))+";"+
            (Double.isFinite(r.mos)?String.format(Locale.US,"%.3f",r.mos):"")+";"+r.reason+"\n";
    }
    static void save(File dir,String key,String side,String csv)throws IOException{
        File out=new File(dir,key+"_"+side+".scores");
        File tmp=new File(dir,out.getName()+".tmp");
        try(FileOutputStream s=new FileOutputStream(tmp)){s.write(csv.getBytes(StandardCharsets.UTF_8));}
        if(!tmp.renameTo(out))throw new IOException("rename");
    }
    static String uplink(String key,double[] scores,String source){
        StringBuilder rows=new StringBuilder();
        for(int i=0;i<3;i++)rows.append(key+";mont;"+(i+1)+";;"+Voice.num(scores[i],3)+";"+
                (Double.isFinite(scores[i])?source:"Indisponible")+"\n");
        return rows.toString();
    }
    private static final Pattern SCORE=Pattern.compile("[a-f0-9]{12}_(desc|mont|echo)[.]scores");
    private static File[] rawFiles(File dir)throws IOException{
        File[] list=dir.listFiles((d,n)->SCORE.matcher(n).matches());
        if(list==null&&dir.exists())throw new IOException("Lecture des notes impossible");
        return list==null?new File[0]:list;
    }
    // Imported scores belong to the same committed generation as the PDF.
    // An older or less complete Rainbow response cannot replace them on disk.
    static File[] files(File dir)throws IOException{
        Map<String,File> byName=new LinkedHashMap<>();
        for(File f:rawFiles(dir))byName.put(f.getName(),f);
        File tables=RasterPdf.tables(dir);
        if(!tables.equals(dir))for(File f:rawFiles(tables))byName.put(f.getName(),f);
        File[] list=byName.values().toArray(new File[0]);
        Arrays.sort(list,Comparator.comparingLong(File::lastModified).reversed());
        return list;
    }
    static File[] sessions(File root)throws IOException{
        List<File> dirs=new ArrayList<>();
        try(DirectoryStream<Path> entries=Files.newDirectoryStream(root.toPath(),"Terrain_*")){
            for(Path path:entries){
                if(!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))continue;
                File dir=path.toFile();
                // Stop at the first note. Sort and read the files only for the selected session.
                try(DirectoryStream<Path> notes=Files.newDirectoryStream(path,p->SCORE.matcher(p.getFileName().toString()).matches())){
                    if(notes.iterator().hasNext()||new File(RasterPdf.tables(dir),"visqol.csv").isFile())dirs.add(dir);
                }
            }
        }
        dirs.sort(Comparator.comparing(File::getName).reversed());
        return dirs.toArray(new File[0]);
    }
    // The main thread defers applying late Rainbow messages while generating a report.
    // Freeze mapped uplinks from that same model, even if a newer .scores file arrives.
    static void snapshot(Survey s,File tables)throws IOException{
        Map<String,File> raw=new LinkedHashMap<>();
        for(File f:rawFiles(s.directory()))raw.put(f.getName(),f);
        Map<String,String> mapped=new LinkedHashMap<>();
        for(SitePoint p:s.sites)if(!p.metrics.echo)
            mapUplink(tables,raw,mapped,p.key,p.up,p.source);
        for(Walk.Leg leg:s.walk.calls.values())if(!leg.metrics.echo)
            mapUplink(tables,raw,mapped,leg.key,leg.up,leg.source);
        if(raw.isEmpty()&&mapped.isEmpty())return;
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(new File(tables,"visqol.csv")))){
            out.write(("\ufeff"+head).getBytes(StandardCharsets.UTF_8));
            for(File f:raw.values())MainActivity.transfer(f,out);
            for(String rows:mapped.values())out.write(rows.getBytes(StandardCharsets.UTF_8));
        }
    }
    private static void mapUplink(File tables,Map<String,File> raw,Map<String,String> mapped,
                                  String key,double[] up,String source)throws IOException{
        if(source.isEmpty()&&SitePoint.count(up)>0)return; // Locally measured at the station.
        raw.remove(key+"_mont.scores");
        if(source.isEmpty())return;
        String rows=uplink(key,up,source);
        mapped.put(key,rows);
        if(source.equals("ZIP"))save(tables,key,"mont",rows);
    }
    static void export(File dir,ZipOutputStream zip)throws IOException{
        File[] entries=files(dir);if(entries.length==0)return;
        zip.putNextEntry(new ZipEntry("visqol.csv"));
        zip.write(("\ufeff"+head).getBytes(StandardCharsets.UTF_8));
        for(File f:entries)MainActivity.transfer(f,zip);
        zip.closeEntry();
    }
    static String history(File dir)throws IOException{
        List<Double> up=new ArrayList<>(),down=new ArrayList<>();
        StringBuilder text=new StringBuilder();
        int n=0;
        for(File f:files(dir)){
            boolean echo=f.getName().endsWith("_echo.scores");
            boolean mobile=f.getName().endsWith("_desc.scores");
            List<Double> values=new ArrayList<>();
            StringBuilder desc=new StringBuilder();
            try(BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
                String line;
                while((line=br.readLine())!=null){
                    String[] a=line.split(";",-1);if(a.length!=6)continue;
                    if(!a[4].isEmpty())values.add(Double.parseDouble(a[4]));
                    if(desc.length()>0)desc.append("   /   ");
                    desc.append(a[4].isEmpty()?a[5]:fmt(Double.parseDouble(a[4])));
                }
            }
            if(!echo)(mobile?down:up).addAll(values);n++;
            text.append("\n\n").append(f.getName(),0,12).append("  ·  ").append(echo?"Aller-retour":label(mobile))
              .append(f.getParentFile().equals(dir)?"":" · ZIP")
              .append("\nMédiane ").append(fmt(median(values))).append("   ·   ").append(values.size()).append(echo?"/1\n":"/3\n").append(desc);
        }
        if(n==0)return "Aucun calcul enregistré pour cette session.";
        return "Médianes des phrases évaluées"+(down.isEmpty()?"":"\nDescendant   "+fmt(median(down))+"   ·   "+down.size()+" phrases")
             +(up.isEmpty()?"":"\nMontant   "+fmt(median(up))+"   ·   "+up.size()+" phrases")+text;
    }

    static void check(Context context){
        Context app=context.getApplicationContext();
        if(testing||jobs.get()>0)return;
        testing=true;diagnostic="Autotest en cours…";
        queue.execute(()->{
            long t=System.nanoTime();
            try{
                load(app);
                Speech s=engine(app,true);
                double good=score(s.features(s.ref.clone()));
                double[] damaged=s.ref.clone();
                Arrays.fill(damaged,16000,32000,0.);
                double bad=score(s.features(damaged));
                boolean ok=Math.abs(good-4.505)<.04&&Math.abs(bad-3.238)<.04;
                diagnostic=(ok?"Autotest réussi":"Écart à vérifier")+" · "+fmt((System.nanoTime()-t)/1e9)+" s\nRéférence "+fmt(good)+"   ·   Coupure "+fmt(bad);
            }catch(Exception|LinkageError|OutOfMemoryError e){
                diagnostic="Autotest impossible · "+e.getClass().getSimpleName();
            }finally{testing=false;}
        });
    }
}
