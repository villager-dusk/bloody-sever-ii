package dev.bloodysever;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
public final class Blood {
    private static final Map<ServerLevel,ArrayDeque<BloodDrop>> ACTIVE=new WeakHashMap<>();
    public static boolean add(ServerLevel level,BloodDrop drop){
        int cap=SeverConfig.MAX_BLOOD.get();if(cap<=0)return false;
        var list=ACTIVE.computeIfAbsent(level,k->new ArrayDeque<>());if(list.size()>=cap)list.removeIf(e->e.isRemoved());
        while(list.size()>=cap)list.removeFirst().discard();
        if(!level.addFreshEntity(drop))return false;list.add(drop);return true;
    }
    public static void unload(ServerLevel level){ACTIVE.remove(level);BloodDecal.unload(level);BloodEffects.unload(level);BloodAudio.unload(level);Corpses.unload(level);}
    static String ownerKey(LivingEntity owner){return owner instanceof net.minecraft.world.entity.player.Player?"player":net.minecraft.world.entity.EntityType.getKey(owner.getType()).toString();}
    public static void wound(ServerLevel level,LivingEntity owner,Limb region,Vec3 point,Vec3 normal){
        int lifetime=SeverConfig.BLEED_TICKS.get();
        int elapsed=(int)(lifetime-Math.max(0,Wounds.until(owner,region)-level.getGameTime()));
        bleed(level,owner,point,normal,elapsed,owner.tickCount,false);
    }
    public static void bleed(ServerLevel level,LivingEntity owner,Vec3 point,Vec3 normal,int elapsed,int clock,boolean detached){
        if(!SeverConfig.PHASED_BLOOD.get()){
            if(elapsed>=SeverConfig.BLEED_TICKS.get())return;
            double left=Math.max(0,1-elapsed/(double)SeverConfig.BLEED_TICKS.get()),pulse=Math.pow(Math.max(0,Math.sin(clock*Math.PI/9)),5);
            spray(level,owner,point,normal,detached?1:pulse>.45?2:1,detached?.025+.17*Math.exp(-elapsed/100.0):.035+left*left*(.1+.52*pulse));return;
        }
        var phase=BloodPhase.sample(elapsed,SeverConfig.BLEED_TICKS.get(),clock,detached);
        if(phase.count()>0)spray(level,owner,point,normal,phase.count(),phase.speed());
    }
    public static void spray(ServerLevel level,LivingEntity owner,Vec3 pos,Vec3 direction,int count,double speed){
        emit(level,owner,pos,direction,count,speed,false,false);
    }
    public static void impact(ServerLevel level,LivingEntity victim,DamageSource source,float damage){
        if(SeverConfig.MAX_BLOOD.get()==0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))return;
        Vec3 center=victim.position().add(0,victim.getBbHeight()*.62,0);
        Vec3 origin=source.getSourcePosition();
        boolean fall=source.is(DamageTypeTags.IS_FALL), explosion=source.is(DamageTypeTags.IS_EXPLOSION);
        Vec3 direction=origin==null?new Vec3(0,.4,0):center.subtract(origin);
        var projectile=source.getDirectEntity();
        boolean ranged=source.is(DamageTypeTags.IS_PROJECTILE);
        if(ranged && projectile!=null && projectile.getDeltaMovement().lengthSqr()>1E-6)direction=projectile.getDeltaMovement();
        Vec3 normal=direction.normalize();
        if(fall)center=victim.position().add(0,.12,0);
        else if(origin!=null)center=center.subtract(normal.scale(victim.getBbWidth()*.35));
        int count=Math.min(7,2+(int)(damage*.35));
        emit(level,victim,center,fall?new Vec3(0,.25,0):normal,count,
                fall?.16:explosion?.32:ranged?.49:.25,fall||explosion,false);
    }
    /** One immediate broad fan at a newly exposed face, distinct from its later narrow bleeding jet. */
    public static void burst(ServerLevel level,LivingEntity owner,Vec3 pos,Vec3 normal){
        emit(level,owner,pos,normal,12,.48,true,true);
    }
    public static void bulletBurst(ServerLevel level, LivingEntity owner, Vec3 pos, Vec3 normal) {
        burst(level, owner, pos, normal);
    }
    private static void emit(ServerLevel level,LivingEntity owner,Vec3 pos,Vec3 direction,int count,double speed,boolean fan,boolean severBurst){
        int cap=SeverConfig.MAX_BLOOD.get();if(owner==null || cap==0)return;var list=ACTIVE.computeIfAbsent(level,k->new ArrayDeque<>());if(list.size()>=cap)list.removeIf(e->e.isRemoved());
        int amount=Math.min(cap,Math.min(24,count*SeverConfig.BLOOD_MULTIPLIER.get()));BloodEffects.spray(level,pos,direction,amount,speed,0xA50916);Vec3 normal=direction.lengthSqr()<1E-8?new Vec3(0,1,0):direction.normalize();
        int spawned=0;boolean detailed=SeverConfig.PHASED_BLOOD.get();
        Vec3 burstU=fan?normal.cross(Math.abs(normal.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize():Vec3.ZERO,burstV=fan?normal.cross(burstU).normalize():Vec3.ZERO;
        double rotation=severBurst?level.random.nextDouble()*Math.PI*2:0;
        for(int i=0;i<amount;i++){
            while(list.size()>=cap)list.removeFirst().discard();
            var blood=new BloodDrop(BloodySever.DROP.get(),owner,level);
            // Most of the mass stays in the narrow jet; only a few fine satellites disperse.
            boolean fine=speed>.12 && i%4==3;
            float mass=level.random.nextFloat();
            blood.volume=fine?.002F+mass*.004F:.011F+mass*mass*.032F;
            blood.setPos(fan?pos.add(normal.scale(.015)):pos);blood.previousPosition=blood.position();
            if(fan){
                double angle=rotation+i*2.399963229728653;
                double radius=(.35+.7*mass)*speed;
                double forward=normal.y>.95?.06:speed*(.45+level.random.nextDouble()*.75);
                if(severBurst){
                    blood.burstMist=i%3==2;
                    blood.burstStreak=!blood.burstMist;
                    if(blood.burstMist){
                        blood.mistLifetimeTicks=SeverConfig.BURST_MIST_LIFETIME.get();
                        radius=.10+mass*.15;
                        forward=.10+mass*.13;
                        blood.volume=.002F+mass*.003F;
                    }else{
                        radius=i%3==0?.07+mass*.12:.32+mass*.19;
                        forward=i%3==0?.48+mass*.25:.25+mass*.25;
                        blood.volume=.020F+mass*.037F;
                    }
                }
                blood.setDeltaMovement(normal.scale(forward).add(burstU.scale(Math.cos(angle)*radius)).add(burstV.scale(Math.sin(angle)*radius)));
            }else{
                double spread=speed<.04?.004:fine?.09:detailed?.015:.032;
                Vec3 jitter=new Vec3(level.random.nextGaussian(),level.random.nextGaussian(),level.random.nextGaussian()).scale(spread);
                blood.setDeltaMovement(normal.scale(speed*(.85+level.random.nextDouble()*.3)).add(jitter));
            }
            if(level.addFreshEntity(blood)){list.add(blood);spawned++;}
        }
        BloodAudio.spray(level,pos,spawned,speed);
    }
}
