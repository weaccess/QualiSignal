package fr.weaccess.terrain;
import java.net.*;
import java.util.*;
import java.nio.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.LockSupport;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** One ordinary iperf3 stream. Rates are measured at the receiver. */
final class PerfClient implements Closeable {
    static final int BLOCK=32768, DATAGRAM=1200;
    static final ScheduledExecutorService timers=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"borne-iperf");t.setDaemon(true);return t;});
    final Socket control=new Socket(),tcp=new Socket();
    volatile DatagramSocket udp;
    volatile boolean cancelled,timeout;
    DataInputStream in;
    DataOutputStream out;
    public void close(){
        cancelled=true;
        try{control.close();}catch(IOException ignored){}
        try{tcp.close();}catch(IOException ignored){}
        DatagramSocket u=udp;if(u!=null)u.close();
    }
    void expect(int want)throws IOException{
        int got=in.readByte();
        if(got==-1)throw new IOException("Serveur occupé ou accès refusé");
        if(got==-2)throw new IOException("Refus iPerf3 ("+in.readInt()+")");
        if(got!=want)throw new IOException("Réponse iPerf3 inattendue ("+got+")");
    }
    void send(JSONObject obj)throws IOException{
        byte[] raw=obj.toString().getBytes(StandardCharsets.UTF_8);
        out.writeInt(raw.length);out.write(raw);
    }
    JSONObject reply()throws Exception{
        int size=in.readInt();
        if(size<2||size>262144)throw new IOException("Rapport iPerf3 incorrect");
        byte[] raw=new byte[size];in.readFully(raw);
        return new JSONObject(new String(raw,StandardCharsets.UTF_8));
    }
    static final class Result {
        final double mbps,jitterMs,loss;
        Result(double speed,double jitter,double pct){mbps=speed;jitterMs=jitter;loss=pct;}
        public String toString(){return mbps+" Mbps, jitter="+jitterMs+", loss="+loss;}
    }
    static final class Received {
        final BitSet seen=new BitSet();
        long bytes;int highest,received;double jitter,previous;
        void add(int seq,int size,double transit){
            if(seq<1||seq>1000000||seen.get(seq))return;
            if(received>0)jitter+=(Math.abs(transit-previous)-jitter)/16;
            previous=transit;received++;highest=Math.max(seq,highest);bytes+=size;seen.set(seq);
        }
        int errors(){return highest-received;}
    }
    Result run(InetAddress addr,int port,boolean datagrams,boolean down,int seconds,int rateK)throws Exception{
        if(port<1||port>65535||seconds<1||seconds>15||rateK<64||rateK>20000||addr.isMulticastAddress()||addr.isAnyLocalAddress())throw new IllegalArgumentException();
        ScheduledFuture<?> deadline=timers.schedule(()->{timeout=true;close();},seconds+12,TimeUnit.SECONDS);
        try{
            InetSocketAddress target=new InetSocketAddress(addr,port);
            byte[] cookie=Arrays.copyOf(UUID.randomUUID().toString().getBytes(StandardCharsets.US_ASCII),37);
            control.connect(target,3000);control.setSoTimeout(3500);control.setTcpNoDelay(true);
            in=new DataInputStream(control.getInputStream());out=new DataOutputStream(control.getOutputStream());
            out.write(cookie);expect(9);
            JSONObject cfg=new JSONObject().put(datagrams?"udp":"tcp",true).put("time",seconds).put("omit",0)
                .put("parallel",1).put("len",datagrams?DATAGRAM:BLOCK).put("client_version","3.19.1-compatible");
            if(down)cfg.put("reverse",true);
            if(datagrams)cfg.put("bandwidth",1000L*rateK);
            send(cfg);expect(10);
            if(datagrams){
                udp=new DatagramSocket();
                if(cancelled)throw new InterruptedIOException();
                udp.setReceiveBufferSize(512*1024);udp.connect(target);udp.setSoTimeout(3000);
                byte[] hello={57,56,55,54};
                udp.send(new DatagramPacket(hello,4));
                DatagramPacket ack=new DatagramPacket(new byte[1500],1500);
                for(int i=0;;i++){
                    udp.receive(ack);
                    if(ack.getLength()==4){
                        int val=ByteBuffer.wrap(ack.getData()).order(ByteOrder.LITTLE_ENDIAN).getInt();
                        if(val==0x39383736||val==987654321||val==0x36373839||val==0xb168de3a)break;
                    }
                    if(i>=8)throw new IOException("Confirmation UDP absente");
                    ack.setLength(1500);
                }
                udp.setSoTimeout(150);
            }else{
                tcp.connect(target,3000);tcp.setSoTimeout(180);tcp.getOutputStream().write(cookie);
            }
            expect(1);expect(2);
            byte[] buf=new byte[datagrams?DATAGRAM:BLOCK];
            new Random().nextBytes(buf);
            ByteBuffer header=ByteBuffer.wrap(buf);
            DatagramPacket packet=new DatagramPacket(buf,buf.length);
            InputStream rx=datagrams?null:tcp.getInputStream();
            OutputStream tx=datagrams?null:tcp.getOutputStream();
            Received r=new Received();
            long start=System.nanoTime(),stop=start+seconds*1000000000L,bytes=0;
            long wall=System.currentTimeMillis()*1000L;
            int sent=0;
            ScheduledFuture<?> limit=null;
            if(!down&&!datagrams)limit=timers.schedule(()->{try{tcp.shutdownOutput();}catch(Exception ignored){}},seconds*1000L+200,TimeUnit.MILLISECONDS);
            try{
                while(!cancelled&&System.nanoTime()<stop){
                    if(!datagrams){
                        if(down){
                            int n;
                            try{n=rx.read(buf);}catch(SocketTimeoutException e){continue;}
                            if(n<0)throw new EOFException();
                            bytes+=n;
                        }else{
                            try{tx.write(buf);}catch(IOException e){if(System.nanoTime()>=stop)break;throw e;}
                            bytes+=buf.length;
                        }
                    }else if(down){
                        packet.setLength(buf.length);
                        try{udp.receive(packet);}catch(SocketTimeoutException e){continue;}
                        if(packet.getLength()<12)continue;
                        long now=(System.nanoTime()-start)/1000;
                        long stamp=1000000L*Integer.toUnsignedLong(header.getInt(0))+Integer.toUnsignedLong(header.getInt(4));
                        r.add(header.getInt(8),packet.getLength(),(now+wall-stamp)/1e6);
                    }else{
                        long due=start+(long)sent*DATAGRAM*8000000L/rateK;
                        long wait=Math.min(stop,due)-System.nanoTime();
                        if(wait>0){LockSupport.parkNanos(wait);continue;}
                        long t=wall+(System.nanoTime()-start)/1000;
                        header.putInt(0,(int)(t/1000000));header.putInt(4,(int)(t%1000000));header.putInt(8,++sent);
                        udp.send(packet);bytes+=buf.length;
                    }
                }
            }finally{if(limit!=null)limit.cancel(false);}
            if(cancelled)throw new InterruptedIOException();
            double elapsed=(System.nanoTime()-start)/1e9;
            if(datagrams&&down)bytes=r.bytes;
            out.writeByte(4);expect(13);
            JSONObject stream=new JSONObject().put("id",1).put("bytes",bytes).put("start_time",0).put("end_time",elapsed)
                .put("retransmits",-1).put("jitter",r.jitter).put("packets",down?r.highest:sent).put("errors",r.errors())
                .put("omitted_packets",0).put("omitted_errors",0);
            send(new JSONObject().put("cpu_util_total",0).put("cpu_util_user",0).put("cpu_util_system",0)
                .put("sender_has_retransmits",-1).put("streams",new JSONArray().put(stream)));
            JSONObject remote=reply().getJSONArray("streams").getJSONObject(0);
            expect(14);out.writeByte(16);
            long count=down?bytes:remote.getLong("bytes");
            double duration=down?elapsed:remote.optDouble("end_time",elapsed)-remote.optDouble("start_time",0);
            if(duration<=0)duration=elapsed;
            double jitter=Double.NaN,loss=Double.NaN;
            if(datagrams){
                long n=down?r.highest:remote.getLong("packets"),lost=down?r.errors():remote.getLong("errors");
                if(n<=0||lost<0||lost>n)throw new IOException("Aucun résultat UDP exploitable");
                jitter=(down?r.jitter:remote.getDouble("jitter"))*1000;
                loss=100d*lost/n;
            }
            if(count<=0||!Double.isFinite(duration))throw new IOException("Réception nulle");
            return new Result(count*8e-6/duration,jitter,loss);
        }finally{deadline.cancel(false);close();}
    }
}
