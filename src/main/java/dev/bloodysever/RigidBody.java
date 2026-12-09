package dev.bloodysever;

import java.util.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.entity.*;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Server-owned rigid motion with a sampled compound surface and voxel-shape contacts. */
public final class RigidBody {
    public static final double SKIN=.025;
    private record Contact(Vec3 radius,Vec3 normal,double depth){}
    public static Vec3 rotate(Vec3 p,float yaw,float pitch,float roll){
        var v=new org.joml.Vector3f((float)p.x,(float)p.y,(float)p.z).rotateZ((float)Math.toRadians(roll)).rotateX((float)Math.toRadians(pitch)).rotateY((float)Math.toRadians(yaw));return new Vec3(v.x,v.y,v.z);
    }
    private static Vec3[] rotatedPoints(SeveredLimb e){
        Vec3[] points=new Vec3[e.bodyPoints.size()];for(int i=0;i<points.length;i++)points[i]=rotate(e.bodyPoints.get(i),e.getYRot(),e.getXRot(),e.roll());return points;
    }
    public static AABB bounds(SeveredLimb e){return bounds(e,null);}
    private static AABB bounds(SeveredLimb e,Vec3[] points){
        if(e.bodyPoints.isEmpty())return new AABB(e.getX()-.15,e.getY(),e.getZ()-.15,e.getX()+.15,e.getY()+.3,e.getZ()+.15);
        double x0=1E9,y0=1E9,z0=1E9,x1=-1E9,y1=-1E9,z1=-1E9;
        for(int i=0;i<e.bodyPoints.size();i++){var r=points==null?rotate(e.bodyPoints.get(i),e.getYRot(),e.getXRot(),e.roll()):points[i];x0=Math.min(x0,r.x);y0=Math.min(y0,r.y);z0=Math.min(z0,r.z);x1=Math.max(x1,r.x);y1=Math.max(y1,r.y);z1=Math.max(z1,r.z);}
        return new AABB(x0+e.getX()-SKIN,y0+e.getY()-SKIN,z0+e.getZ()-SKIN,x1+e.getX()+SKIN,y1+e.getY()+SKIN,z1+e.getZ()+SKIN);
    }
    public static void configure(SeveredLimb e,Armature arm){
        List<Vec3> candidates=new ArrayList<>();
        if(arm instanceof yesman.epicfight.model.armature.HumanoidArmature || ModelAnatomy.supports(arm)){
            var faces=CorpseCuts.faces(e,arm);
            Set<String> seen=new HashSet<>();
            for(var face:faces){var t=face.triangle();double length=Math.max(t.a().point().distanceTo(t.b().point()),Math.max(t.a().point().distanceTo(t.c().point()),t.b().point().distanceTo(t.c().point())));int n=Math.max(1,Math.min(16,(int)Math.ceil(length/.12)));
                for(int i=0;i<=n;i++)for(int j=0;j<=n-i;j++){Vec3 p=t.a().point().add(t.b().point().subtract(t.a().point()).scale((double)i/n)).add(t.c().point().subtract(t.a().point()).scale((double)j/n));String key=Math.round(p.x*30)+":"+Math.round(p.y*30)+":"+Math.round(p.z*30);if(seen.add(key))candidates.add(p);}
            }
        }else for(int i=0;i<e.frozen.length;i++){var joint=arm.searchJointById(i);if(joint.getName().contains("Tool"))continue;var point=OpenMatrix4f.transform(e.frozen[i],Vec3.ZERO);for(int c=0;c<8;c++)candidates.add(point.add((c&1)==0?-.1:.1,(c&2)==0?-.1:.1,(c&4)==0?-.1:.1));}
        configure(e,candidates);
    }
    public static void fallback(SeveredLimb e,LivingEntity source){
        double width=FallbackAnatomy.width(source),height=FallbackAnatomy.height(source),x=width*(e.limb==Limb.HEAD?.3:.18),y=height*(e.limb==Limb.HEAD?.15:.2),z=x;
        List<Vec3> points=new ArrayList<>();for(int i=0;i<8;i++)points.add(new Vec3((i&1)==0?-x:x,(i&2)==0?-y:y,(i&4)==0?-z:z).yRot((float)-Math.toRadians(e.fallbackYaw)));configure(e,points);
    }
    public static void configure(SeveredLimb e,List<Vec3> candidates){
        if(candidates.isEmpty())return;
        double x0=1E9,y0=1E9,z0=1E9,x1=-1E9,y1=-1E9,z1=-1E9;for(var p:candidates){if(!Double.isFinite(p.lengthSqr()) || p.lengthSqr()>256)continue;x0=Math.min(x0,p.x);y0=Math.min(y0,p.y);z0=Math.min(z0,p.z);x1=Math.max(x1,p.x);y1=Math.max(y1,p.y);z1=Math.max(z1,p.z);}
        if(x0>x1)return;Vec3 center=new Vec3((x0+x1)/2,(y0+y1)/2,(z0+z1)/2);
        // Preserve world geometry while moving the entity origin to its visual center.
        Vec3 world=e.position().add(0,e.pivotHeight,0).add(rotate(center,e.getYRot(),e.getXRot(),e.roll()));
        var translation=OpenMatrix4f.createTranslation((float)-center.x,(float)-center.y,(float)-center.z);for(int i=0;i<e.frozen.length;i++)e.frozen[i]=OpenMatrix4f.mul(translation,e.frozen[i],null);
        e.cutOffset=e.cutOffset.subtract(center);e.fallbackSourceOffset=e.fallbackSourceOffset.subtract(center);
        for(int i=0;i<e.corpseCaps.size();i++)e.corpseCaps.set(i,e.corpseCaps.get(i).translated(center.scale(-1)));
        e.bodyPoints.clear();List<Vec3> points=new ArrayList<>();for(var p:candidates)if(Double.isFinite(p.lengthSqr()) && p.lengthSqr()<256)points.add(p.subtract(center));
        // Farthest-point sampling preserves extremes without transmitting a full mesh.
        double[] distances=new double[points.size()];Arrays.fill(distances,Double.POSITIVE_INFINITY);int next=0;
        for(int i=0;i<Math.min(96,points.size());i++){Vec3 chosen=points.get(next);e.bodyPoints.add(chosen);double farthest=-1;for(int j=0;j<points.size();j++){distances[j]=Math.min(distances[j],chosen.distanceToSqr(points.get(j)));if(distances[j]>farthest){farthest=distances[j];next=j;}}if(farthest<1E-8)break;}
        double dx=x1-x0,dy=y1-y0,dz=z1-z0;e.bodyMass=Math.max(.15,Math.min(8,dx*dy*dz*5));e.bodyInertia=Math.max(.008,e.bodyMass*(dx*dx+dy*dy+dz*dz)/18);
        e.pivotHeight=0;e.angularVelocity=Vec3.ZERO;e.setPos(world);e.setBoundingBox(bounds(e));
    }
    private static Contact contact(SeveredLimb e,it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<List<AABB>> blocks,Vec3[] points){
        Contact deepest=null;
        for(var radius:points){Vec3 p=e.position().add(radius);
            var nearby=blocks.get(net.minecraft.core.BlockPos.asLong(net.minecraft.util.Mth.floor(p.x),net.minecraft.util.Mth.floor(p.y),net.minecraft.util.Mth.floor(p.z)));if(nearby==null)continue;
            for(var block:nearby){if(p.x<block.minX-SKIN || p.x>=block.maxX+SKIN || p.y<block.minY-SKIN || p.y>=block.maxY+SKIN || p.z<block.minZ-SKIN || p.z>=block.maxZ+SKIN)continue;
                double[] d={p.x-block.minX+SKIN,block.maxX-p.x+SKIN,p.y-block.minY+SKIN,block.maxY-p.y+SKIN,p.z-block.minZ+SKIN,block.maxZ-p.z+SKIN};
                int axis=0;for(int i=1;i<6;i++)if(d[i]<d[axis])axis=i;
                Vec3 normal=switch(axis){case 0->new Vec3(-1,0,0);case 1->new Vec3(1,0,0);case 2->new Vec3(0,-1,0);case 3->new Vec3(0,1,0);case 4->new Vec3(0,0,-1);default->new Vec3(0,0,1);};
                if(deepest==null || d[axis]>deepest.depth)deepest=new Contact(radius,normal,d[axis]);
            }
        }return deepest;
    }
    public static void tick(SeveredLimb e){
        var initialPoints=rotatedPoints(e);var initialBounds=bounds(e,initialPoints);
        var nearby=e.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,initialBounds.inflate(.7));var present=new HashSet<UUID>();for(var p:nearby){present.add(p.getUUID());e.interactWithPlayer(p);}e.retainPlayerSamples(present);
        if(e.restTicks>12 && e.getDeltaMovement().lengthSqr()<1E-10 && e.angularVelocity.lengthSqr()<1E-10 && e.age%10!=0){e.setBoundingBox(bounds(e,initialPoints));return;}
        var blocks=new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<List<AABB>>();
        for(var shape:e.level().getBlockCollisions(e,initialBounds.inflate(.9)))for(var box:shape.toAabbs())for(int x=net.minecraft.util.Mth.floor(box.minX-SKIN);x<=net.minecraft.util.Mth.floor(box.maxX+SKIN);x++)for(int y=net.minecraft.util.Mth.floor(box.minY-SKIN);y<=net.minecraft.util.Mth.floor(box.maxY+SKIN);y++)for(int z=net.minecraft.util.Mth.floor(box.minZ-SKIN);z<=net.minecraft.util.Mth.floor(box.maxZ+SKIN);z++)blocks.computeIfAbsent(net.minecraft.core.BlockPos.asLong(x,y,z),k->new ArrayList<>()).add(box);
        Vec3 velocity=e.getDeltaMovement();if(!e.isNoGravity())velocity=velocity.add(0,e.isInWater()?-.008:-.04,0);
        Vec3[] lastPoints=initialPoints;
        int steps=Math.max(4,Math.min(12,(int)Math.ceil((velocity.length()+e.angularVelocity.length()*2)/.08)));double dt=1.0/steps;boolean grounded=false,horizontal=false;
        for(int step=0;step<steps;step++){
            e.setPos(e.position().add(velocity.scale(dt)));Vec3 angular=e.angularVelocity;
            e.setXRot(net.minecraft.util.Mth.wrapDegrees(e.getXRot()+(float)Math.toDegrees(angular.x*dt)));e.setYRot(net.minecraft.util.Mth.wrapDegrees(e.getYRot()+(float)Math.toDegrees(angular.y*dt)));e.roll(e.roll()+(float)Math.toDegrees(angular.z*dt));
            var points=rotatedPoints(e);lastPoints=points;
            for(int iteration=0;iteration<6;iteration++){
                var c=contact(e,blocks,points);if(c==null)break;
                e.setPos(e.position().add(c.normal.scale(Math.min(.25,c.depth+.0001))));grounded|=c.normal.y>.5;horizontal|=Math.abs(c.normal.y)<.5;
                Vec3 pointVelocity=velocity.add(e.angularVelocity.cross(c.radius));double speed=pointVelocity.dot(c.normal);
                if(speed<0){Vec3 rn=c.radius.cross(c.normal);double inverse=1/e.bodyMass+rn.lengthSqr()/e.bodyInertia;double impulse=-(1+(speed<-.12?.12:0))*speed/inverse;Vec3 force=c.normal.scale(impulse);velocity=velocity.add(force.scale(1/e.bodyMass));e.angularVelocity=e.angularVelocity.add(c.radius.cross(force).scale(1/e.bodyInertia));
                    Vec3 tangent=pointVelocity.subtract(c.normal.scale(speed));if(tangent.lengthSqr()>1E-10){Vec3 friction=tangent.normalize().scale(-Math.min(impulse*.65,tangent.length()*e.bodyMass*.25));velocity=velocity.add(friction.scale(1/e.bodyMass));e.angularVelocity=e.angularVelocity.add(c.radius.cross(friction).scale(1/e.bodyInertia));}
                }
            }
            if(e.angularVelocity.length()>.22)e.angularVelocity=e.angularVelocity.normalize().scale(.22);
        }
        velocity=velocity.multiply(grounded?.8:.99,e.isInWater()?.8:.99,grounded?.8:.99);e.angularVelocity=e.angularVelocity.scale(e.isInWater()?.8:grounded?.8:.99);
        if(grounded && velocity.lengthSqr()<.0016 && e.angularVelocity.lengthSqr()<.000625){e.restTicks++;if(e.restTicks>12){velocity=Vec3.ZERO;e.angularVelocity=Vec3.ZERO;}}else e.restTicks=0;
        e.setDeltaMovement(velocity);e.setOnGround(grounded);e.horizontalCollision=horizontal;e.verticalCollision=grounded;e.setBoundingBox(bounds(e,lastPoints));
    }
    public static void push(SeveredLimb e,net.minecraft.world.entity.player.Player player,Vec3 movement,Vec3 away,double closing){
        boolean touching=false;var contactBox=player.getBoundingBox().inflate(.2);
        for(var p:e.bodyPoints)if(contactBox.contains(e.position().add(rotate(p,e.getYRot(),e.getXRot(),e.roll())))){touching=true;break;}
        if(!touching)return;
        e.restTicks=0;
        Vec3 impulse=away.scale(closing*.85).add(movement.scale(.35)).scale(1/Math.max(1,Math.sqrt(e.bodyMass)));Vec3 velocity=e.getDeltaMovement().add(impulse);if(velocity.horizontalDistanceSqr()>.36){double scale=.6/Math.sqrt(velocity.horizontalDistanceSqr());velocity=velocity.multiply(scale,1,scale);}e.setDeltaMovement(velocity);
        Vec3 r=new Vec3(player.getX()-e.getX(),Math.max(-.4,Math.min(.4,player.getY()+.35-e.getY())),player.getZ()-e.getZ());if(r.length()>1)r=r.normalize();e.angularVelocity=e.angularVelocity.add(r.cross(impulse.scale(e.bodyMass)).scale(.25/e.bodyInertia));e.hurtMarked=true;
    }
}
