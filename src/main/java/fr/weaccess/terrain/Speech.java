package fr.weaccess.terrain;

import java.io.*;
import java.util.Arrays;
import static java.lang.Math.*;

/**
 * ViSQOL speech front end for the two fixed mono 16 kHz references.
 * Java adaptation of google/visqol and Shan Jiang's visqol-python 3.8.0
 * (Apache 2.0, see assets). VAD indices and ERB coefficients fixed at build
 * time. Radix-2 envelope FFT uses zero padding. Model inference is separate.
 */
final class Speech {
    static final int FS=16000, B=21, WIN=1280, STEP=320, PATCH=20;
    final double[][] coeff=new double[B][10];
    final double[] hann=new double[WIN],ref;
    final int[] vad;
    final double[][] referenceSpectrum;
    final double[] refEnvelope;
    final double refEnergy;

    Speech(short[] reference,InputStream filters,InputStream indices)throws IOException{
        ref=pcm(reference,reference.length);
        refEnergy=power(ref);
        try(DataInputStream d=new DataInputStream(filters);DataInputStream v=new DataInputStream(indices)){
            for(double[] row:coeff)for(int j=0;j<10;j++)row[j]=d.readDouble();
            int[] tmp=new int[32];int n=0;
            while(true){try{tmp[n]=v.readInt();n++;}catch(EOFException end){break;}}
            vad=Arrays.copyOf(tmp,n);
        }
        for(int i=0;i<WIN;i++)hann[i]=.5-.5*cos(2*PI*i/(WIN-1));
        referenceSpectrum=spectrum(ref);
        refEnvelope=envelope(ref);
    }
    static double[] pcm(short[] raw,int n){
        double[] a=new double[n];
        for(int i=0;i<n;i++)a[i]=raw[i]/32768.;
        return a;
    }
    static double power(double[] x){double e=0;for(double v:x)e+=v*v;return e;}
    static int pow2(int n){return Integer.highestOneBit(n-1)<<1;}
    static void fft(double[] a,double[] b,boolean inverse){
        int n=a.length;
        for(int i=1,j=0;i<n;i++){
            int h=n>>1;
            for(;j>=h;h>>=1)j-=h;
            j+=h;
            if(i<j){
                double t=a[i];a[i]=a[j];a[j]=t;
                t=b[i];b[i]=b[j];b[j]=t;
            }
        }
        for(int step=1;step<n;step*=2){
            double angle=(inverse?PI:-PI)/step,co=cos(angle),si=sin(angle);
            for(int start=0;start<n;start+=2*step){
                double c=1,s=0;
                for(int i=start;i<start+step;i++){
                    int j=i+step;
                    double re=c*a[j]-s*b[j],im=s*a[j]+c*b[j];
                    a[j]=a[i]-re;b[j]=b[i]-im;a[i]+=re;b[i]+=im;
                    double t=c*co-s*si;s=c*si+s*co;c=t;
                }
            }
        }
        if(inverse)for(int i=0;i<n;i++){a[i]/=n;b[i]/=n;}
    }
    static double[] cross(double[] a,double[] b,int n){
        double[] x=Arrays.copyOf(a,n),y=Arrays.copyOf(b,n),u=new double[n],v=new double[n];
        fft(x,u,false);fft(y,v,false);
        for(int j=0;j<n;j++){
            double t=x[j]*y[j]+u[j]*v[j];
            u[j]=u[j]*y[j]-x[j]*v[j];x[j]=t;
        }
        fft(x,u,true);return x;
    }
    static double[] envelope(double[] x){
        int n=pow2(x.length);
        double mean=0;for(double v:x)mean+=v;mean/=x.length;
        double[] a=new double[n],b=new double[n],out=new double[x.length];
        for(int i=0;i<x.length;i++)a[i]=x[i]-mean;
        fft(a,b,false);
        for(int i=1;i<n/2;i++){a[i]*=2;b[i]*=2;a[n-i]=b[n-i]=0;}
        fft(a,b,true);
        for(int i=0;i<out.length;i++)out[i]=sqrt(a[i]*a[i]+b[i]*b[i])+mean;
        return out;
    }
    static int lag(double[] a,double[] b){
        int n=pow2(a.length+b.length-1);
        double[] r=cross(a,b,n);
        double peak=-Double.MAX_VALUE;int at=0;
        for(int i=1-b.length;i<a.length;i++){
            double v=r[i<0?n+i:i];if(v>peak){peak=v;at=i;}
        }
        return abs(at)>a.length/2?0:at;
    }
    static double[] blocks(double[] x){
        double[] h=new double[x.length/160];double mean=0;
        for(int j=0;j<h.length;j++){
            double sum=0;
            for(int i=160*j;i<160*j+160;i++)sum+=x[i]*x[i];
            mean+=h[j]=sqrt(sum/160);
        }
        for(int j=0;j<h.length;j++)h[j]-=mean/h.length;
        return h;
    }
    static int locate(double[] x,double[] y,double minimum){
        if(x.length<y.length)return -1;
        double[] corr=cross(x,y,pow2(x.length));
        double den=power(y),sum=0,peak=minimum;
        int pos=-1;
        for(int i=0;i<x.length;i++){
            sum+=x[i]*x[i];
            if(i<y.length-1)continue;
            int k=i-y.length+1;
            if(k>0)sum-=x[k-1]*x[k-1];
            double c=abs(corr[k])/sqrt(max(0,sum)*den+1e-14);
            if(c>=peak){peak=c;pos=k;}
        }
        return pos;
    }
    static final class Result {
        String reason="OK";
        int start=-1;
        double[] features;
        double mos=Double.NaN;
    }
    Result analyse(double[] x,int seconds){
        Result r=new Result();
        int a=seconds*FS-28800,b=min(x.length,seconds*FS+ref.length+28800);
        if(b-a<ref.length){r.reason="incomplet";return r;}
        double[] piece=Arrays.copyOfRange(x,a,b);
        int k=locate(piece,ref,.18);
        if(k<0)k=160*locate(blocks(piece),blocks(ref),.50);
        if(k<0||k+ref.length>piece.length){r.reason="phrase absente";return r;}
        double[] y=Arrays.copyOfRange(piece,k,k+ref.length);
        if(power(y)<1e-8*y.length){r.reason="silence";return r;}
        r.start=a+k;r.features=features(y);return r;
    }

    // Four second-order sections of the ERB gammatone filter in each band.
    double[][] spectrum(double[] x){
        int frames=1+(x.length-WIN)/STEP;
        double[][] spec=new double[B][frames];
        double[] frame=new double[WIN];
        for(int i=0;i<frames;i++){
            for(int j=0;j<WIN;j++)frame[j]=x[i*STEP+j]*hann[j];
            for(int band=0;band<B;band++){
                double[] p=coeff[band];
                double f=p[0],g=f/p[9],h=p[1]/p[9],k=p[2],m=p[3],n=p[4],a=p[7],b=p[8];
                double u=0,v=0,w=0,z=0,q=0,r=0,s=0,t=0,power=0;
                for(double sample:frame){
                    double x0=g*sample+u;u=h*sample-a*x0+v;v=-b*x0;
                    double x1=f*x0+w;w=k*x0-a*x1+z;z=-b*x1;
                    double x2=f*x1+q;q=m*x1-a*x2+r;r=-b*x2;
                    double x3=f*x2+s;s=n*x2-a*x3+t;t=-b*x3;
                    power+=x3*x3;
                }
                spec[band][i]=max(-45,5*log10(power/WIN));
            }
        }
        return spec;
    }
    static void floors(double[][] x,double[][] y){
        int len=min(x[0].length,y[0].length);
        for(int i=0;i<len;i++){
            double mx=-45;
            for(int b=0;b<B;b++)mx=max(mx,max(x[b][i],y[b][i]));
            for(int b=0;b<B;b++){
                x[b][i]=max(mx-45,x[b][i]);y[b][i]=max(mx-45,y[b][i]);
            }
        }
        double lowest=Double.MAX_VALUE;
        for(int b=0;b<B;b++){
            for(double v:x[b])lowest=min(lowest,v);
            for(double v:y[b])lowest=min(lowest,v);
        }
        for(int b=0;b<B;b++){
            for(int i=0;i<x[b].length;i++)x[b][i]-=lowest;
            for(int i=0;i<y[b].length;i++)y[b][i]-=lowest;
        }
    }
    static final double A=.0113033910173052,H=.0838251475442633,C=.619485845753726;
    static final double[] WT={A,H,A,H,C,H,A,H,A};
    static class Patch {
        double[] mean=new double[B],var=new double[B],energy=new double[B];
        double similarity;
        int frames;
    }
    // Local neural spectrogram similarity using a replicated 3x3 boundary.
    static double compare(double[][] x,int i,double[][] y,int j,int size,Patch out){
        double total=0;
        for(int b=0;b<B;b++){
            double sum=0,sq=0,energy=0;
            for(int t=0;t<size;t++){
                double mx=0,my=0,xx=0,yy=0,xy=0;
                int idx=0;
                for(int v=b-1;v<=b+1;v++){
                    int band=max(0,min(B-1,v));
                    double[] row=x[band],recv=y[band];
                    for(int u=t-1;u<=t+1;u++){
                        int f=max(0,min(size-1,u));
                        double a=row[i+f],d=recv[j+f],w=WT[idx++];
                        mx+=w*a;my+=w*d;xx+=w*a*a;yy+=w*d*d;xy+=w*a*d;
                    }
                }
                double lum=(2*mx*my+.0001)/(mx*mx+my*my+.0001);
                double prod=(xx-mx*mx)*(yy-my*my);
                double val=lum*(xy-mx*my+.00045)/(sqrt(max(0,prod))+.00045);
                sum+=val;sq+=val*val;energy+=y[b][j+t];
            }
            total+=sum/size;
            if(out!=null){
                out.mean[b]=sum/size;
                out.var[b]=size>1?max(0,(sq-sum*sum/size)/(size-1)):0;
                out.energy[b]=energy/size;
            }
        }
        if(out!=null)out.similarity=total/B;
        return total/B;
    }
    static double[] slice(double[] data,int pos){
        int start=(int)(pos*.02*FS),end=(int)((pos*.02+.4)*FS);
        int pad=max(0,end-data.length),len=max(0,min(end,data.length-1)-start);
        double[] clip=new double[pad+len];
        if(len>0)System.arraycopy(data,start,clip,pad,len);
        return clip;
    }
    Patch refine(Patch first,int i,int j,double[] y){
        double[] a=slice(ref,i),d=slice(y,j);
        if(a.length<=WIN||d.length<=WIN)return first;
        int delay=lag(envelope(a),envelope(d));
        int left=max(0,delay),right=max(0,-delay);
        int n=min(a.length-left,d.length-right);
        if(n<=WIN+STEP)return first;
        double[][] x1=spectrum(Arrays.copyOfRange(a,left,left+n));
        double[][] y1=spectrum(Arrays.copyOfRange(d,right,right+n));
        floors(x1,y1);
        Patch other=new Patch();
        compare(x1,0,y1,0,x1[0].length,other);
        double start=i*.02+left/(double)FS;
        other.frames=(int)ceil(((start+n/(double)FS)-start)/.02);
        return other.similarity>=first.similarity?other:first;
    }
    double[] features(double[] y){
        int lag=lag(refEnvelope,envelope(y));
        if(lag<0)y=Arrays.copyOfRange(y,-lag,y.length);
        if(lag>0){double[] v=new double[lag+y.length];System.arraycopy(y,0,v,lag,y.length);y=v;}
        double scale=sqrt(refEnergy*y.length/(power(y)*ref.length));
        if(!Double.isFinite(scale))throw new IllegalArgumentException("silent");
        for(int i=0;i<y.length;i++)y[i]*=scale;
        double[][] x=new double[B][],d=spectrum(y);
        for(int b=0;b<B;b++)x[b]=referenceSpectrum[b].clone();
        floors(x,d);
        int cols=d[0].length,n=vad.length;
        while(n>0&&vad[n-1]-PATCH/2>cols)n--;
        if(n<1)throw new IllegalArgumentException("short");
        for(int b=0;b<B;b++)d[b]=Arrays.copyOf(d[b],cols+PATCH);
        double[][] dp=new double[n][cols];int[][] prev=new int[n][cols];
        for(int i=0;i<n;i++){
            double best=-Double.MAX_VALUE;int from=-1;
            for(int j=0;j<cols;j++){
                double v=compare(x,vad[i],d,j,PATCH,null);
                if(i==0){dp[i][j]=v;prev[i][j]=-1;continue;}
                dp[i][j]=best+v;prev[i][j]=from;
                if(dp[i-1][j]>dp[i][j]){dp[i][j]=dp[i-1][j];prev[i][j]=j;}
                if(dp[i-1][j]>=best){best=dp[i-1][j];from=j;}
            }
        }
        int j=0;
        for(int k=1;k<cols;k++)if(dp[n-1][k]>dp[n-1][j])j=k;
        Patch[] parts=new Patch[n];int frames=0;
        for(int i=n-1;i>=0;i--){
            Patch p=new Patch();int pos=vad[i];
            compare(x,pos,d,j,PATCH,p);
            double begin=pos*.02;
            p.frames=(int)ceil(((begin+.4)-begin)/.02);
            if(prev[i][j]==j)Arrays.fill(p.mean,0);
            else p=refine(p,pos,j,y);
            parts[i]=p;frames+=p.frames;j=prev[i][j];
        }
        double[] vector=new double[4*B];
        for(int b=0;b<B;b++){
            double avg=0,low=Double.MAX_VALUE,v=0,e=0;
            for(Patch p:parts){
                double m=p.mean[b];avg+=m;low=min(low,m);e+=p.energy[b];
                v+=(p.frames-1)*p.var[b]+p.frames*m*m;
            }
            avg/=n;
            // Each supplied reference contains 13 or 14 patches, so floor(0.1*n) = 1.
            vector[b]=avg;vector[B+b]=low;
            vector[2*B+b]=sqrt(max(0,(v-frames*avg*avg)/(frames-1)));
            vector[3*B+b]=e/n;
        }
        return vector;
    }
}
