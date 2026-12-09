package dev.bloodysever;
import dev.bloodysever.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
/** Beams often filter LivingEntity targets; frozen remains are physical Entity targets instead. */
@Mod.EventBusSubscriber(modid=BloodySever.ID)
public final class PlayerProjectiles {
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !(e.level instanceof ServerLevel level))return;
        java.util.List<Projectile> shots=new java.util.ArrayList<>();for(var entity:level.getAllEntities())if(entity instanceof Projectile shot)shots.add(shot);
        for(var shot:shots)if(!shot.isRemoved() && shot.getOwner() instanceof Player player){
            Vec3 end=shot.position(),start=new Vec3(shot.xOld,shot.yOld,shot.zOld);if(start.distanceToSqr(end)<1E-6)start=end.subtract(shot.getDeltaMovement());double length=start.distanceTo(end);if(length<1E-6 || length>64)continue;
            var wall=level.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,shot));if(wall.getType()!=HitResult.Type.MISS)end=wall.getLocation();SeveredLimb nearest=null;double best=start.distanceTo(end);Vec3 hitPoint=null;
            for(var body:level.getEntitiesOfClass(SeveredLimb.class,new AABB(start,end).inflate(.15),b->!b.isRemoved() && !b.vanillaFallback)){
                var arm=CorpseCuts.armature(body);if(!(arm instanceof yesman.epicfight.model.armature.HumanoidArmature) && !ModelAnatomy.supports(arm))continue;Vec3 origin=CorpseCuts.local(body,start),finish=CorpseCuts.local(body,end),ray=finish.subtract(origin).normalize();
                for(var face:CorpseCuts.faces(body,arm)){var t=face.triangle();double distance=Bones.rayTriangle(origin,ray,t.a().point(),t.b().point(),t.c().point());if(distance>=0 && distance<best){nearest=body;best=distance;hitPoint=start.add(end.subtract(start).normalize().scale(distance));}}
            }
            if (nearest != null && BulletImpacts.isBullet(shot)) {
                if (BulletImpacts.corpseImpact(nearest, shot, start, end)) shot.discard();
                continue;
            }
            if(nearest!=null){shot.setPos(hitPoint);if(CorpseCuts.attack(nearest,player,false,level.damageSources().thrown(shot,player)))shot.discard();}
        }
    }
}
