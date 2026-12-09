package dev.bloodysever;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** A small, finite amount of surface blood can be carried away by feet or moving remains. */
public final class BloodTrails {
    private static final Map<Player,Feet> FEET=new WeakHashMap<>();
    private static final class Feet { Vec3 last; float carried; int side; long tick; }
    public static void tick(LivingEntity entity){
        if(!(entity instanceof Player player) || !(entity.level() instanceof ServerLevel level))return;
        if(!SeverConfig.BLOOD_TRAILS.get() || player.isSpectator() || player.isInWaterRainOrBubble()) {FEET.remove(player);return;}
        var feet=FEET.computeIfAbsent(player,p->new Feet());
        if(!player.onGround())return;
        if(feet.last==null){feet.last=player.position();return;}
        Vec3 delta=player.position().subtract(feet.last);
        if(delta.lengthSqr()>9){feet.last=player.position();feet.carried=0;return;}
        if(delta.horizontalDistanceSqr()<.26 || level.getGameTime()-feet.tick<5)return;
        feet.last=player.position();feet.tick=level.getGameTime();
        for(var patch:level.getEntitiesOfClass(BloodDecal.class,player.getBoundingBox().inflate(.15),d->d.face==net.minecraft.core.Direction.UP && d.kind()==0 && d.freshAge()<500 && Math.abs(d.getY()-player.getY())<.12)){
            if(patch.position().distanceToSqr(player.position())<patch.radius()*patch.radius()){
                feet.carried=Math.min(.018F,feet.carried+patch.take(Math.max(0,.018F-feet.carried)));break;
            }
        }
        if(feet.carried<.001F)return;
        Vec3 forward=new Vec3(delta.x,0,delta.z).normalize(),side=new Vec3(-forward.z,0,forward.x).scale((feet.side++%2==0?1:-1)*.11);
        var hit=floor(level,player.position().add(side),player);
        if(hit==null)return;
        float deposit=feet.carried*.22F;
        if(BloodDecal.mark(level,hit,deposit,forward,1)!=null)feet.carried-=deposit;
    }
    public static void corpse(SeveredLimb body,Vec3 previous){
        if(!(body.level() instanceof ServerLevel level) || !SeverConfig.CORPSE_TRAILS.get() || !body.isBleeding() || body.age%6!=0 || !body.onGround())return;
        Vec3 motion=body.position().subtract(previous);if(motion.horizontalDistanceSqr()<.0001 || motion.lengthSqr()>1)return;
        var hit=floor(level,new Vec3(body.getX(),body.getBoundingBox().minY,body.getZ()),body);
        if(hit!=null && body.getPersistentData().getInt("TrailMarks")<40){
            if(BloodDecal.mark(level,hit,.004F,motion,2)!=null)body.getPersistentData().putInt("TrailMarks",body.getPersistentData().getInt("TrailMarks")+1);
        }
    }
    private static BlockHitResult floor(ServerLevel level,Vec3 point,net.minecraft.world.entity.Entity entity){
        var hit=level.clip(new ClipContext(point.add(0,.15,0),point.add(0,-.35,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,entity));
        return hit.getType()!=HitResult.Type.MISS && hit.getDirection()==net.minecraft.core.Direction.UP?hit:null;
    }
}
