package fr.weaccess.terrain;
import android.graphics.*;
import java.util.Locale;
import java.io.*;

/** Small A4 PDF writer. Bounds memory to one 144 dpi page, including for large journals. */
final class RasterPdf implements Closeable {
    private final DataOutputStream out;
    private final int[] offsets;
    private final Bitmap sheet=Bitmap.createBitmap(1190,1684,Bitmap.Config.ARGB_8888);
    private int id=3;
    RasterPdf(File file,int pages) throws IOException {
        offsets=new int[3+3*pages];
        out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)));
        try{
            out.writeBytes("%PDF-1.4\n%âãÏÓ\n");
            obj(1);out.writeBytes("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
            obj(2);out.writeBytes("<< /Type /Pages /Count "+pages+" /Kids [");
            for(int j=0;j<pages;j++)out.writeBytes((3+3*j)+" 0 R ");
            out.writeBytes("] >>\nendobj\n");
        }catch(IOException e){out.close();throw e;}
    }
    private void obj(int n)throws IOException{offsets[n]=out.size();out.writeBytes(n+" 0 obj\n");}
    Canvas page(){
        Canvas c=new Canvas(sheet);c.scale(2,2);return c;
    }
    void finishPage() throws IOException{
        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        if(!sheet.compress(Bitmap.CompressFormat.JPEG,93,jpeg))throw new IOException("Compression PDF impossible");
        obj(id);
        out.writeBytes("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 "+(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>\nendobj\n");
        String commands="q\n595 0 0 842 0 0 cm\n/Im0 Do\nQ\n";
        obj(id+1);
        out.writeBytes("<< /Length "+commands.length()+" >>\nstream\n"+commands+"endstream\nendobj\n");
        obj(id+2);
        out.writeBytes("<< /Type /XObject /Subtype /Image /Width 1190 /Height 1684 /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+jpeg.size()+" >>\nstream\n");
        jpeg.writeTo(out);out.writeBytes("\nendstream\nendobj\n");
        id+=3;
    }
    public void close()throws IOException {
        try{
            if(id!=offsets.length)throw new IOException("Rapport incomplet");
            int xref=out.size();
            out.writeBytes("xref\n0 "+id+"\n0000000000 65535 f \n");
            for(int j=1;j<id;j++)out.writeBytes(String.format(Locale.US,"%010d 00000 n \n",offsets[j]));
            out.writeBytes("trailer\n<< /Size "+id+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
        } finally {sheet.recycle();out.close();}
    }
}
