package dev.bloodysever;

/** Keep original texture IDs stable; new styles occupy indices 8 through 23. */
public final class BloodLooks {
    public static final int SPLATTERS=24,POOLS=6;
    public static int splatter(int value){return Math.floorMod(value,SPLATTERS);}
    public static int pool(int seed){return Math.floorMod(seed,POOLS);}
    public static float shade(int seed){return .55F+.09F*Math.floorMod(seed,POOLS);}
}
