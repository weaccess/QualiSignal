package fr.weaccess.terrain;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Serialize report generation, export and removal, even across Activity recreation. */
final class ReportStore {
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private static final AtomicInteger tasks=new AtomicInteger();

    static boolean busy(){return tasks.get()!=0;}
    static void execute(Runnable task){
        tasks.incrementAndGet();
        queue.execute(()->{
            try{task.run();}
            finally{tasks.decrementAndGet();}
        });
    }

    enum Result { EMPTY, DELETED, INCOMPLETE, UNAVAILABLE }

    // ReportStore's single worker is the only publisher and exporter. A crash
    // before the rename leaves the last master and all its tables untouched.
    static void publish(Survey survey,android.graphics.Bitmap plan)throws IOException{
        File session=survey.directory();
        File tables=new File(session,"tables-"+UUID.randomUUID().toString().replace("-",""));
        File pdf=new File(survey.root,survey.base+".pdf");
        File temp=new File(survey.root,survey.base+".pdf.part");
        if(!tables.mkdirs())throw new IOException("Création des tableaux impossible");
        boolean committed=false;
        try{
            survey.writeReport(plan,tables,temp);
            Files.move(temp.toPath(),pdf.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            committed=true;
        }finally{
            if(!committed){
                if(temp.isFile())temp.delete();
                discardTables(tables);
            }
        }
        File[] obsolete=session.listFiles(f->!f.equals(tables)&&f.getName().matches("tables-[a-f0-9]{32}"));
        if(obsolete!=null)for(File old:obsolete)discardTables(old);
    }
    private static void discardTables(File tables){
        if(!Files.isDirectory(tables.toPath(),LinkOption.NOFOLLOW_LINKS))return;
        File[] files=tables.listFiles();
        if(files!=null)for(File f:files)f.delete();
        tables.delete();
    }

    // The top-level CSV and PDF may predate the per-session audio directories.
    // Never follow a symbolic link to another directory or remove the sessions root.
    static Result deleteAll(File root){
        File[] entries;
        try{
            if(Files.isSymbolicLink(root.toPath()))return Result.UNAVAILABLE;
            entries=root.listFiles();
        }catch(SecurityException e){return Result.UNAVAILABLE;}
        if(entries==null)return Result.UNAVAILABLE;
        boolean found=false,failed=false;
        for(File entry:entries){
            String name=entry.getName();
            Path path=entry.toPath();
            try{
                BasicFileAttributes attrs=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                if(attrs.isDirectory()){
                    if(!name.startsWith("Terrain_"))continue;
                    found=true;
                    Files.walkFileTree(path,new SimpleFileVisitor<Path>(){
                        @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs)throws IOException{
                            Files.delete(file);
                            return FileVisitResult.CONTINUE;
                        }
                        @Override public FileVisitResult postVisitDirectory(Path dir,IOException error)throws IOException{
                            if(error!=null)throw error;
                            Files.delete(dir);
                            return FileVisitResult.CONTINUE;
                        }
                    });
                }else if(name.endsWith(".csv")||name.endsWith(".pdf")||name.endsWith(".pdf.part")||
                         attrs.isSymbolicLink()&&name.startsWith("Terrain_")){
                    found=true;
                    Files.delete(path);
                }
            }catch(IOException|SecurityException e){failed=true;}
        }
        return failed?Result.INCOMPLETE:found?Result.DELETED:Result.EMPTY;
    }
}
