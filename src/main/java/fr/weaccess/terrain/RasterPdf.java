package fr.weaccess.terrain;
import android.graphics.*;
import java.util.*;
import java.io.*;

/** A4 pages at 144 dpi. Only the current page needs to be in memory. */
final class RasterPdf implements Closeable {
    enum Page {
        PORTRAIT(595,842),LANDSCAPE(842,595);
        final int width,height;
        Page(int width,int height){this.width=width;this.height=height;}
        String dimensions(){return "/Width "+(2*width)+" /Height "+(2*height)+" ";}
    }
    private final DataOutputStream out;
    private final int[] offsets;
    private Bitmap sheet;
    private Page orientation;
    private int id=3;

    // The local master contains the summary, one page per map, then the common pages.
    // Keep page numbers outside the JPEG so a subset can be exported losslessly.
    RasterPdf(OutputStream stream,int pages,List<String> maps)throws IOException{
        this(stream,pages,maps,null);
    }
    RasterPdf(OutputStream stream,int pages,List<String> maps,String tables)throws IOException{
        offsets=new int[3+3*pages];
        out=new DataOutputStream(new BufferedOutputStream(stream));
        out.writeBytes("%PDF-1.4\n%âãÏÓ\n");
        out.writeBytes("%QualiSignal1 "+pages+" "+String.join(" ",maps)+"\n");
        if(tables!=null)out.writeBytes("%Tables "+tables+"\n");
        obj(1);out.writeBytes("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
        obj(2);out.writeBytes("<< /Type /Pages /Count "+pages+" /Kids [");
        for(int j=0;j<pages;j++)out.writeBytes((3+3*j)+" 0 R ");
        out.writeBytes("] >>\nendobj\n");
    }
    private void obj(int n)throws IOException{offsets[n]=out.size();out.writeBytes(n+" 0 obj\n");}
    Canvas page(){return page(Page.PORTRAIT);}
    Canvas page(Page format){
        if(orientation!=format){
            if(sheet!=null)sheet.recycle();
            orientation=format;
            sheet=Bitmap.createBitmap(format.width*2,format.height*2,Bitmap.Config.ARGB_8888);
        }
        Canvas c=new Canvas(sheet);c.scale(2,2);return c;
    }
    void finishPage() throws IOException{
        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        if(!sheet.compress(Bitmap.CompressFormat.JPEG,90,jpeg))throw new IOException("Compression PDF impossible");
        writePage(jpeg.size());
        jpeg.writeTo(out);
        endPage();
    }
    // Alternate pages share the same atomic publication and lifetime as the CSV tables.
    // Only the chosen JPEG is included in the exported PDF, with the original orientation.
    private static File heatFile(File folder,ReportMap layer){
        return new File(folder,"heat-"+layer.name()+".jpg");
    }
    void saveHeatPage(File folder,ReportMap layer)throws IOException{
        try(OutputStream target=new BufferedOutputStream(new FileOutputStream(heatFile(folder,layer)))){
            if(!sheet.compress(Bitmap.CompressFormat.JPEG,90,target))throw new IOException("Compression de la carte impossible");
        }
    }
    private static File heatFolder(File pdf)throws IOException{
        String name=pdf.getName();
        File session=new File(pdf.getParentFile(),name.substring(0,name.length()-4));
        File folder=tables(session);
        return folder.equals(session)?null:folder;
    }
    static boolean hasHeat(File pdf,List<String> maps){
        // A missing archive must not block export of the standard, self-contained PDF.
        File folder;
        try{folder=heatFolder(pdf);}catch(IOException unavailable){return false;}
        if(folder==null)return false;
        boolean found=false;
        for(String name:maps){
            ReportMap layer=ReportMap.valueOf(name);
            if(!layer.supportsHeat())continue;
            File page=heatFile(folder,layer);
            if(!page.isFile()||page.length()==0)return false;
            found=true;
        }
        return found;
    }
    private void writePage(int size)throws IOException{
        obj(id);
        int w=orientation.width,h=orientation.height;
        out.writeBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+w+" "+h+"] /Resources << /Font << /F1 << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> >> /XObject << /Im0 "+(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>\nendobj\n");
        String commands="q\n"+w+" 0 0 "+h+" 0 0 cm\n/Im0 Do\nQ\nBT /F1 10 Tf 0.28 0.38 0.46 rg "+(w-78)+" 33 Td ("+
            (id/3)+" / "+(offsets.length/3-1)+") Tj ET\n";
        obj(id+1);
        out.writeBytes("<< /Length "+commands.length()+" >>\nstream\n"+commands+"endstream\nendobj\n");
        obj(id+2);
        out.writeBytes("<< /Type /XObject /Subtype /Image "+orientation.dimensions()+"/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+size+" >>\nstream\n");
    }
    private void endPage()throws IOException{
        out.writeBytes("\nendstream\nendobj\n");
        id+=3;
    }
    public void close()throws IOException {
        try{
            if(id!=offsets.length)throw new IOException("Rapport incomplet");
            int xref=out.size();
            out.writeBytes("xref\n0 "+id+"\n0000000000 65535 f \n");
            for(int j=1;j<id;j++)out.writeBytes(String.format(Locale.US,"%010d 00000 n \n",offsets[j]));
            out.writeBytes("trailer\n<< /Size "+id+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
            out.flush();
        } finally {if(sheet!=null)sheet.recycle();}
    }

    // Only read the private format above, from the app's own session directory.
    private static String[] header(RandomAccessFile file)throws IOException{
        file.readLine();
        file.readLine();
        String line=file.readLine();
        return line!=null&&line.startsWith("%QualiSignal1 ")?line.split(" "):null;
    }
    static List<String> maps(File pdf)throws IOException{
        if(!pdf.isFile())return Collections.emptyList();
        try(RandomAccessFile file=new RandomAccessFile(pdf,"r")){
            String[] fields=header(file);
            return fields==null?Collections.emptyList():Arrays.asList(fields).subList(2,fields.length);
        }
    }
    // The local master is also the commit record for its immutable CSV directory.
    // Legacy PDFs have no such comment. Filtered copies never need the private index.
    static File tables(File session)throws IOException{
        File pdf=new File(session.getParentFile(),session.getName()+".pdf");
        if(!pdf.isFile())return session;
        try(RandomAccessFile file=new RandomAccessFile(pdf,"r")){
            if(header(file)==null)return session;
            String line=file.readLine();
            if(line==null||!line.startsWith("%Tables "))return session;
            String name=line.substring(8);
            if(!name.matches("tables-[a-f0-9]{32}"))throw new IOException("Index de rapport incorrect");
            File dir=new File(session,name);
            if(!dir.isDirectory())throw new IOException("Tableaux du rapport absents");
            return dir;
        }
    }
    private int nextImage(RandomAccessFile file)throws IOException{
        String line;
        while((line=file.readLine())!=null){
            if(!line.startsWith("<< /Type /XObject /Subtype /Image "))continue;
            // A filtered export copies the original JPEG verbatim, including older portrait pages.
            if(line.contains(Page.LANDSCAPE.dimensions()))orientation=Page.LANDSCAPE;
            else if(line.contains(Page.PORTRAIT.dimensions()))orientation=Page.PORTRAIT;
            else throw new IOException("Format de page inconnu");
            int size=Integer.parseInt(line.substring(line.lastIndexOf("/Length ")+8,line.length()-3));
            if(!"stream".equals(file.readLine())||size<=0||size>file.length()-file.getFilePointer())
                throw new IOException("Image PDF incomplète");
            return size;
        }
        throw new IOException("Page PDF absente");
    }
    static void export(File pdf,OutputStream dest,Set<String> selected)throws IOException{
        export(pdf,dest,selected,false);
    }
    static void export(File pdf,OutputStream dest,Set<String> selected,boolean heat)throws IOException{
        if(selected==null){MainActivity.transfer(pdf,dest);return;}
        File folder=heat?heatFolder(pdf):null;
        try(RandomAccessFile file=new RandomAccessFile(pdf,"r")){
            String[] fields=header(file);
            if(fields==null)throw new IOException("Format de rapport incompatible");
            int pages=Integer.parseInt(fields[1]);
            List<String> maps=Arrays.asList(fields).subList(2,fields.length);
            List<String> kept=new ArrayList<>(maps);
            kept.retainAll(selected);
            byte[] buffer=new byte[32768];
            try(RasterPdf copy=new RasterPdf(dest,pages-maps.size()+kept.size(),kept)){
                for(int i=0;i<pages;i++){
                    int bytes=copy.nextImage(file);
                    if(i>0&&i<=maps.size()){
                        String name=maps.get(i-1);
                        if(!selected.contains(name)){
                            file.seek(file.getFilePointer()+bytes);
                            continue;
                        }
                        if(heat&&ReportMap.valueOf(name).supportsHeat()){
                            if(folder==null)throw new IOException("Carte de chaleur indisponible");
                            File alternate=heatFile(folder,ReportMap.valueOf(name));
                            long size=alternate.length();
                            if(size<=0||size>Integer.MAX_VALUE)throw new IOException("Carte de chaleur absente");
                            file.seek(file.getFilePointer()+bytes);
                            copy.writePage((int)size);
                            MainActivity.transfer(alternate,copy.out);
                            copy.endPage();
                            continue;
                        }
                    }
                    copy.writePage(bytes);
                    while(bytes>0){
                        int n=Math.min(bytes,buffer.length);
                        file.readFully(buffer,0,n);
                        copy.out.write(buffer,0,n);
                        bytes-=n;
                    }
                    copy.endPage();
                }
            }
        }
    }
}
