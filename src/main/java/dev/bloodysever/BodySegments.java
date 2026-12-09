package dev.bloodysever;

/** Stable bind-space identifiers shared by server proxies, skin, armor and saved fragments. */
public final class BodySegments {
    public static final int ALL=4095;
    public static int bit(Limb region,int half){return 1<<(region.ordinal()*2+half);}
    public static int regionMask(int segments){int mask=0;for(var l:Limb.values())if((segments&(3<<(l.ordinal()*2)))!=0)mask|=l.bit();return mask;}
    public static int half(Limb region,double bindY){return switch(region){case HEAD->0;case TORSO->bindY>1.125?1:0;case LEFT_ARM,RIGHT_ARM->bindY<1.125?1:0;case LEFT_LEG,RIGHT_LEG->bindY<.375?1:0;};}
    public static boolean adjacent(int a,int b){
        int ar=a/2,br=b/2,ah=a%2,bh=b%2;
        if(ar==br)return ah!=bh;
        Limb x=Limb.values()[ar],y=Limb.values()[br];
        if(x==Limb.TORSO)return attachment(y,bh,ah);
        return y==Limb.TORSO && attachment(x,ah,bh);
    }
    private static boolean attachment(Limb region,int half,int torsoHalf){return half==0 && torsoHalf==((region==Limb.LEFT_LEG || region==Limb.RIGHT_LEG)?0:1);}
}
