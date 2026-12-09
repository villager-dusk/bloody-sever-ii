package dev.bloodysever;

/** Time in ticks since the cut. Detached tissue loses pressure much faster. */
public final class BloodPhase {
    public record Sample(int count,double speed) {}
    public static Sample sample(int elapsed,int lifetime,int clock,boolean detached) {
        if(elapsed<0 || elapsed>=lifetime)return new Sample(0,0);
        double pulse=Math.pow(Math.max(0,Math.sin(clock*Math.PI/9)),5);
        if(elapsed<24)return new Sample(detached?1:2,(detached?.24:.42)*(1-elapsed/48.0));
        int pressureEnd=detached?100:Math.min(400,lifetime/2);
        if(elapsed<pressureEnd) {
            if(pulse<.18)return new Sample(0,0);
            return new Sample(1,(detached?.10:.28)*pulse*(1-elapsed/(double)(pressureEnd+60)));
        }
        return new Sample(clock%20<4?1:0,.012);
    }
}
