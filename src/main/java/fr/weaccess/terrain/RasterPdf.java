package fr.weaccess.terrain;
import android.graphics.*;
import java.util.*;
import java.io.*;

/** A4 pages at 144 dpi. Only the current page needs to be in memory. */
final class RasterPdf implements Closeable {
    private final DataOutputStream out;
    private final int[] offsets;
    private Bitmap sheet;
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
    Canvas page(){
        if(sheet==null)sheet=Bitmap.createBitmap(1190,1684,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(sheet);c.scale(2,2);return c;
    }
    void finishPage() throws IOException{
        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        if(!sheet.compress(Bitmap.CompressFormat.JPEG,90,jpeg))throw new IOException("Compression PDF impossible");
        writePage(jpeg.size());
        jpeg.writeTo(out);
        endPage();
    }
    private void writePage(int size)throws IOException{
        obj(id);
        out.writeBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> >> /XObject << /Im0 "+(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>\nendobj\n");
        String commands="q\n595 0 0 842 0 0 cm\n/Im0 Do\nQ\nBT /F1 10 Tf 0.28 0.38 0.46 rg 517 33 Td ("+
            (id/3)+" / "+(offsets.length/3-1)+") Tj ET\n";
        obj(id+1);
        out.writeBytes("<< /Length "+commands.length()+" >>\nstream\n"+commands+"endstream\nendobj\n");
        obj(id+2);
        out.writeBytes("<< /Type /XObject /Subtype /Image /Width 1190 /Height 1684 /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+size+" >>\nstream\n");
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
    private static int nextImage(RandomAccessFile file)throws IOException{
        String line;
        while((line=file.readLine())!=null){
            if(!line.startsWith("<< /Type /XObject /Subtype /Image "))continue;
            int size=Integer.parseInt(line.substring(line.lastIndexOf("/Length ")+8,line.length()-3));
            if(!"stream".equals(file.readLine())||size<=0||size>file.length()-file.getFilePointer())
                throw new IOException("Image PDF incomplète");
            return size;
        }
        throw new IOException("Page PDF absente");
    }
    static void export(File pdf,OutputStream dest,Set<String> selected)throws IOException{
        if(selected==null){MainActivity.transfer(pdf,dest);return;}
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
                    int bytes=nextImage(file);
                    if(i>0&&i<=maps.size()&&!selected.contains(maps.get(i-1))){
                        file.seek(file.getFilePointer()+bytes);
                        continue;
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
