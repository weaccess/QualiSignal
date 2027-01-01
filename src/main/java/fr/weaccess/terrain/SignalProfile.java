package fr.weaccess.terrain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Snapshot in report order. Point numbers start at 1, just like the plan and CSV. */
final class SignalProfile {
    static final int SUMMARY_LIMIT=5;
    static final class Zone {
        final int first;
        int last,lowest;
        Zone(int point){first=last=lowest=point;}
        String label(){return first==last?"P"+first:"P"+first+" à P"+last;}
    }

    final int threshold;
    final List<Zone> ranked=new ArrayList<>();
    private final float[] powers;
    private final Zone[] zones;
    int measured,weak;
    float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;

    SignalProfile(Survey survey){
        threshold=survey.levels.rsrp.yellow;
        powers=new float[survey.points.size()+1];
        zones=new Zone[powers.length];
        SignalLevels.Metric range=SignalLevels.Metric.RSRP;
        for(int i=1;i<powers.length;i++){
            float[] pin=survey.points.get(i-1);
            float value=pin.length>2?ReportMap.RSRP.value(pin,null):Float.NaN;
            if(!Float.isFinite(value)||value<range.min||value>range.max){
                // No interpolating across a missing reading, even if both neighbours are weak.
                powers[i]=Float.NaN;
                continue;
            }
            powers[i]=value;
            min=Math.min(min,value);
            max=Math.max(max,value);
            measured++;
            if(value>=threshold)continue;
            weak++;
            Zone zone=zones[i-1];
            if(zone==null){
                zone=new Zone(i);
                ranked.add(zone);
            }
            zone.last=i;
            if(value<powers[zone.lowest])zone.lowest=i;
            zones[i]=zone;
        }
        // Stable sort keeps the route order for equal minima.
        ranked.sort(Comparator.comparingDouble(z->powers[z.lowest]));
    }

    int size(){return powers.length-1;}
    float power(int number){return powers[number];}
    Zone zone(int number){return number>0&&number<zones.length?zones[number]:null;}
}
