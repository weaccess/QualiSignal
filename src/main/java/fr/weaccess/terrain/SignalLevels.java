package fr.weaccess.terrain;

import android.content.SharedPreferences;
import java.util.EnumMap;

/** Lower bounds are inclusive. Zero is a valid RSSNR, but an empty RSRP pin. */
final class SignalLevels {
    enum Metric {
        RSRP("dBm",-140,-43,-95,-105,-115),
        RSRQ("dB",-34,3,-10,-15,-20),
        RSSNR("dB",-20,30,13,0,-5);

        final String unit;
        final int min,max;
        final Scale defaults;
        Metric(String unit,int min,int max,int green,int yellow,int orange){
            this.unit=unit;this.min=min;this.max=max;
            defaults=new Scale(green,yellow,orange);
        }
        boolean valid(Scale s){
            return s.green<=max&&s.green>s.yellow&&s.yellow>s.orange&&s.orange>min;
        }
        String key(){return "signal."+name()+".";}
    }

    static final int GREEN=0xff32c888,YELLOW=0xffffd747,ORANGE=0xffff9134,RED=0xffcd343b,GRAY=0xffa4afbc;
    static final class Scale {
        final int green,yellow,orange;
        Scale(int green,int yellow,int orange){
            this.green=green;this.yellow=yellow;this.orange=orange;
        }
        int color(float v){
            if(!Float.isFinite(v))return GRAY;
            return v>=green?GREEN:v>=yellow?YELLOW:v>=orange?ORANGE:RED;
        }
        int powerColor(float dbm){return dbm==0?GRAY:color(dbm);}
        String[] labels(){
            return new String[]{"≥ "+green,yellow+" à < "+green,orange+" à < "+yellow,"< "+orange,"Indisponible"};
        }
        String legend(String unit){
            return "Vert ≥ "+green+"   ·   Jaune ≥ "+yellow+"   ·   Orange ≥ "+orange+
                "\nRouge < "+orange+" "+unit+"   ·   Gris sans mesure";
        }
    }

    private final EnumMap<Metric,Scale> values=new EnumMap<>(Metric.class);
    final Scale rsrp;
    SignalLevels(SharedPreferences prefs){
        for(Metric m:Metric.values()){
            String k=m.key();
            Scale s=new Scale(prefs.getInt(k+"green",m.defaults.green),prefs.getInt(k+"yellow",m.defaults.yellow),
                prefs.getInt(k+"orange",m.defaults.orange));
            values.put(m,m.valid(s)?s:m.defaults);
        }
        rsrp=get(Metric.RSRP);
    }
    Scale get(Metric metric){return values.get(metric);}
    static void save(SharedPreferences.Editor editor,Metric metric,Scale scale){
        if(!metric.valid(scale))throw new IllegalArgumentException(metric.name());
        String k=metric.key();
        editor.putInt(k+"green",scale.green).putInt(k+"yellow",scale.yellow).putInt(k+"orange",scale.orange);
    }
}
