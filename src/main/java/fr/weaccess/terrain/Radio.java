package fr.weaccess.terrain;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.*;
import android.os.*;
import android.telephony.*;
import java.util.*;

final class Radio {
    final Context ctx;
    final ConnectivityManager cm;
    TelephonyManager tm;
    String rsrp="",rsrq="",snr="",pci="",freq="",ci="",tac="",plmn="",band="",route="",neighbors="",status="",key="";
    String rssi="",cqi="",ta="";
    long measured,latest;
    int dataId=-2;
    boolean pending;
    final ArrayList<SitePoint.Reading> cells=new ArrayList<>();
    SitePoint.Reading reading(){return new SitePoint.Reading(pci,freq,ci,plmn,tac,band,rsrp,rsrq,snr,measured);}
    static long stamp(CellInfo c){return Build.VERSION.SDK_INT>=30?c.getTimestampMillis():c.getTimeStamp()/1000000;}
    int generation;
    Radio(Context c){ctx=c;cm=c.getSystemService(ConnectivityManager.class);}
    static String v(int n){return n==Integer.MAX_VALUE||n==Integer.MIN_VALUE?"":Integer.toString(n);}
    static String rssnr(int raw,int sdk){
        if(v(raw).isEmpty())return "";
        return sdk==29?Voice.num(raw/10.0,1):v(raw);
    }
    long age(){return measured>0?Math.max(0,SystemClock.elapsedRealtime()-measured):-1;}
    void clear(){cells.clear();rssi=cqi=ta=rsrp=rsrq=snr=pci=freq=ci=tac=plmn=band=neighbors=key="";measured=0;}
    void read(){
        try{
            NetworkCapabilities nc=cm.getNetworkCapabilities(cm.getActiveNetwork());
            route=nc==null?"Hors ligne":nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile":"Autre";
            if(ctx.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")!=PackageManager.PERMISSION_GRANTED){clear();status="Autoriser la position précise";return;}
            LocationManager lm=ctx.getSystemService(LocationManager.class);
            if(lm!=null&&!lm.isLocationEnabled()){clear();status="Activer la localisation du téléphone";return;}
            int sid=SubscriptionManager.getDefaultDataSubscriptionId();
            if(sid!=dataId||tm==null){
                clear();dataId=sid;generation++;pending=false;
                tm=ctx.getSystemService(TelephonyManager.class);
                if(tm!=null&&sid>=0)tm=tm.createForSubscriptionId(sid);
            }
            if(tm==null){status="Modem indisponible";return;}
            parse(tm.getAllCellInfo());
            long t=SystemClock.elapsedRealtime();
            if(t-latest>2500&&(!pending||t-latest>10000)){
                latest=t;pending=true;int id=generation;
                tm.requestCellInfoUpdate(ctx.getMainExecutor(),new TelephonyManager.CellInfoCallback(){
                    public void onCellInfo(List<CellInfo> cells){if(id==generation){pending=false;if(cells!=null&&!cells.isEmpty())parse(cells);}}
                    public void onError(int code,Throwable details){if(id==generation)pending=false;}
                });
            }
        }catch(SecurityException e){clear();status="Vérifier Téléphone et Position précise";}
        catch(Exception e){status="Mesure radio indisponible";}
    }
    void parse(List<CellInfo> published){
        if(published==null||published.isEmpty()){clear();status="Aucune cellule publiée";return;}
        cells.clear();CellInfoLte best=null;StringJoiner nearby=new StringJoiner("   •   ");
        for(CellInfo cell:published){
            if(cell instanceof CellInfoLte lte){
                if(lte.isRegistered()&&(best==null||lte.getCellConnectionStatus()==CellInfo.CONNECTION_PRIMARY_SERVING))best=lte;
                if(!lte.isRegistered()){
                    var id=lte.getCellIdentity();var sig=lte.getCellSignalStrength();
                    String f=v(id.getEarfcn()),pc=v(id.getPci()),rp=v(sig.getRsrp()),rq=v(sig.getRsrq());
                    if(!pc.isEmpty()){
                        String network=id.getMccString()!=null&&id.getMncString()!=null?id.getMccString()+id.getMncString():"";
                        cells.add(new SitePoint.Reading(pc,f,v(id.getCi()),network,v(id.getTac()),id.getEarfcn()>=37750&&id.getEarfcn()<=38249?"B38":"LTE",rp,rq,rssnr(sig.getRssnr(),Build.VERSION.SDK_INT),stamp(lte)));
                        nearby.add("PCI "+pc+" / "+Survey.val(f,"")+" / "+Survey.val(rp," dBm")+" / "+Survey.val(rq," dB"));
                    }
                }
            }
        }
        if(best==null){rssi=cqi=ta=rsrp=rsrq=snr=pci=freq=ci=tac=plmn=band=key="";measured=0;neighbors=nearby.toString();status="Aucune cellule LTE enregistrée";return;}
        var id=best.getCellIdentity();var signal=best.getCellSignalStrength();
        measured=Build.VERSION.SDK_INT>=30?best.getTimestampMillis():best.getTimeStamp()/1000000;
        rssi=v(signal.getRssi());cqi=v(signal.getCqi());ta=v(signal.getTimingAdvance());
        rsrp=v(signal.getRsrp());rsrq=v(signal.getRsrq());snr=rssnr(signal.getRssnr(),Build.VERSION.SDK_INT);
        pci=v(id.getPci());ci=v(id.getCi());freq=v(id.getEarfcn());tac=v(id.getTac());
        plmn=id.getMccString()!=null&&id.getMncString()!=null?id.getMccString()+id.getMncString():"";
        band=id.getEarfcn()>=37750&&id.getEarfcn()<=38249?"B38":"LTE";
        if(Build.VERSION.SDK_INT>=30&&id.getBands().length>0)band="B"+id.getBands()[0];
        neighbors=nearby.toString();key=!ci.isEmpty()?plmn+"/"+ci:!pci.isEmpty()?freq+"/"+pci:"";
        status=age()>5000?"Dernier relevé ancien":"LTE · "+band;
    }
}
