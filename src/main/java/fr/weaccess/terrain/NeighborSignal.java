package fr.weaccess.terrain;

import fr.weaccess.terrain.SitePoint.Reading;

/** RSRP difference in dB. Positive means that the neighbour is stronger. */
final class NeighborSignal {
    static final int HIGHLIGHT=0xfffff1bf,INK=0xff794008;
    static final int HIGHLIGHT_DB=5;
    private static final long MAX_SKEW_MS=2000;

    static boolean highlighted(double gap){
        return Double.isFinite(gap)&&gap>=HIGHLIGHT_DB;
    }

    static double live(Reading service,Reading neighbor,long now){
        if(!service.valid(now)||!neighbor.valid(now)||Math.abs(service.time-neighbor.time)>MAX_SKEW_MS)
            return Double.NaN;
        return difference(service,service.p,neighbor,neighbor.p);
    }

    static double difference(Reading service,String reference,Reading neighbor,String power){
        if(reference.isEmpty()||power.isEmpty())return Double.NaN;
        // After a transition the main cell may also have been seen as a neighbour.
        if((service.plmn.isEmpty()||neighbor.plmn.isEmpty()||service.plmn.equals(neighbor.plmn))
            &&Walk.same(service,neighbor))return Double.NaN;
        double from=Double.parseDouble(reference),to=Double.parseDouble(power);
        SignalLevels.Metric rsrp=SignalLevels.Metric.RSRP;
        if(from<rsrp.min||from>rsrp.max||to<rsrp.min||to>rsrp.max)return Double.NaN;
        return to-from;
    }

    static String label(double gap){
        if(!Double.isFinite(gap))return "—";
        return (gap>0?"+":"")+(gap==(int)gap?Integer.toString((int)gap):Voice.num(gap,1));
    }

    /** Keep only the largest positive live difference, even on runs without a plan. */
    static final class Peak {
        Reading service,neighbor;
        double gap;
        long observedAt;

        void observe(Radio radio,long now){
            if(radio.cells.isEmpty())return;
            Reading current=radio.reading();
            for(Reading cell:radio.cells){
                double delta=live(current,cell,now);
                if(delta>gap){
                    service=current;
                    neighbor=cell;
                    gap=delta;
                    observedAt=now;
                }
            }
        }
    }
}
