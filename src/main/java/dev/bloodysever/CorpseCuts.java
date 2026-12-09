package dev.bloodysever;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Postmortem cuts operate on the frozen, already-cut corpse; never on a new living preview pose. */
public final class CorpseCuts {
    private static final Map<SeveredLimb,LivingEntity> PREVIEWS=new WeakHashMap<>();
    private static final Map<LivingEntity,Set<UUID>> SWINGS=new WeakHashMap<>();
    public record Hit(Limb region,Vec3 point){}
    public static void begin(LivingEntity player){SWINGS.remove(player);}
    public static void livingCut(LivingEntity attacker,LivingEntity source){if(attacker!=null)SWINGS.computeIfAbsent(attacker,k->new HashSet<>()).add(source.getUUID());}
    public static boolean cutInCurrentSwing(LivingEntity attacker,UUID family){return SWINGS.getOrDefault(attacker,Set.of()).contains(family);}
    public static LivingEntity preview(SeveredLimb body){return PREVIEWS.computeIfAbsent(body,e->{
        Entity source=EntityType.byString(e.sourceType.toString()).map(t->t.create(e.level())).orElse(null);
        if(source==null && e.sourceType.toString().equals("minecraft:player") && e.level() instanceof ServerLevel level)source=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,new com.mojang.authlib.GameProfile(e.sourceUuid==null?new UUID(0,0):e.sourceUuid,"CorpsePreview"));
        if(source instanceof LivingEntity living){if(living instanceof net.minecraft.world.entity.Mob mob)mob.setBaby(e.baby);return living;}return null;
    });}
    public static Armature armature(SeveredLimb body){var source=preview(body);var patch=source==null?null:Bones.patch(source);return patch==null?null:patch.getArmature();}
    public static Vec3 localDirection(SeveredLimb e,Vec3 vector){var v=new org.joml.Vector3f((float)vector.x,(float)vector.y,(float)vector.z).rotateY((float)-Math.toRadians(e.getYRot())).rotateX((float)-Math.toRadians(e.getXRot())).rotateZ((float)-Math.toRadians(e.roll()));return new Vec3(v.x,v.y,v.z);}
    public static Vec3 local(SeveredLimb e,Vec3 world){return localDirection(e,world.subtract(e.position().add(0,e.pivotHeight,0)));}
    public static Vec3 world(SeveredLimb e,Vec3 point){return e.position().add(0,e.pivotHeight,0).add(RigidBody.rotate(point,e.getYRot(),e.getXRot(),e.roll()));}
    public static List<CutMesh.Face> faces(SeveredLimb body,Armature arm){var faces=CutVolumes.posed(arm,body.frozen,body.sourceMissing,body.priorSlices);faces.removeIf(f->(body.materialMask&f.region().bit())==0 || (body.segmentMask&f.segment())==0);if(!body.corpse){var op=body.fragment!=null?body.fragment:body.slice==null?null:new CutHistory.Operation(Map.of(body.limb,body.slice));if(op==null)faces.removeIf(f->f.region()!=body.limb);else{if(!body.fragmentPositive)faces.removeIf(f->!op.planes().containsKey(f.region()));faces=CutMesh.clip(faces,CutMesh.planes(op,arm,body.frozen),body.fragmentPositive,true);}}return faces;}
    public static Hit hit(SeveredLimb body,Player attacker,boolean epic){
        var arm=armature(body);if((!(arm instanceof yesman.epicfight.model.armature.HumanoidArmature) && !ModelAnatomy.supports(arm)) || arm.getJointNumber()!=body.frozen.length)return null;
        Vec3 eye=local(body,attacker.getEyePosition()),direction=localDirection(body,attacker.getLookAngle()).normalize();double nearest=Double.POSITIVE_INFINITY;Hit hit=null;
        double reach=Math.min(8,attacker.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get())+.5);
        var faces=faces(body,arm);
        if(epic){double best=Double.POSITIVE_INFINITY;for(var l:Limb.values()){if(faces.stream().noneMatch(f->f.region()==l))continue;Vec3 p=center(faces,l),w=world(body,p);if(w.distanceToSqr(attacker.getEyePosition())>reach*reach)continue;var sweep=WeaponTrajectory.captureAt(attacker,w,body);if(sweep!=null && sweep.distance()<best){best=sweep.distance();hit=new Hit(l,p);}}}
        if(hit==null && epic && WeaponTrajectory.contacted(attacker,body))for(var l:Limb.values())if(faces.stream().anyMatch(f->f.region()==l)){var p=center(faces,l);double d=world(body,p).distanceToSqr(attacker.getEyePosition());if(d<nearest && d<reach*reach){nearest=d;hit=new Hit(l,p);}}
        if(hit==null)for(var face:faces){var t=face.triangle();double depth=Bones.rayTriangle(eye,direction,t.a().point(),t.b().point(),t.c().point());if(depth>=0 && depth<=reach && depth<nearest){nearest=depth;hit=new Hit(face.region(),eye.add(direction.scale(depth)));}}
        if(hit!=null && body.level().clip(new ClipContext(attacker.getEyePosition(),world(body,hit.point),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,attacker)).getType()!=HitResult.Type.MISS)return null;
        return hit;
    }
    public static boolean attack(SeveredLimb body,Player attacker,boolean epic){
        return attack(body,attacker,epic,null);
    }
    public static boolean attack(SeveredLimb body,Player attacker,boolean epic,net.minecraft.world.damagesource.DamageSource damage){
        if(!(body.level() instanceof ServerLevel level) || body.isRemoved() || attacker.isSpectator() || !attacker.isAlive() || body.vanillaFallback)return false;
        if(level.getGameTime()-body.lastCorpseHit<6)return false;
        Hit hit;if(damage!=null && AttackContact.remote(damage,attacker)){var arm=armature(body);if((!(arm instanceof yesman.epicfight.model.armature.HumanoidArmature) && !ModelAnatomy.supports(arm)))return false;var material=faces(body,arm);Vec3 source=AttackContact.point(damage,body.position());double best=Double.POSITIVE_INFINITY;hit=null;for(var l:Limb.values())if(material.stream().anyMatch(f->f.region()==l)){var point=center(material,l);double d=world(body,point).distanceToSqr(source);if(d<best){best=d;hit=new Hit(l,point);}}}else hit=hit(body,attacker,epic);if(hit==null)return false;
        UUID key=body.corpseKey==null?body.getUUID():body.corpseKey;
        if(epic && !SWINGS.computeIfAbsent(attacker,k->new HashSet<>()).add(key))return false;
        body.lastCorpseHit=level.getGameTime();Vec3 point=world(body,hit.point),out=attacker.getEyePosition().subtract(point).normalize();
        var owner=preview(body);if(owner!=null)Blood.spray(level,owner,point,out,5,.4);
        Vec3 push=point.subtract(attacker.position()).normalize().scale(.08);body.setDeltaMovement(body.getDeltaMovement().add(push));body.angularVelocity=body.angularVelocity.add(point.subtract(body.position()).cross(push).scale(.04/body.bodyInertia));body.restTicks=0;
        if(body.corpseCuts>=SeverConfig.MAX_CORPSE_CUTS.get() || body.sourceType.toString().equals("minecraft:player") && !SeverConfig.PLAYERS.get() || SeverConfig.CHANCE.get()<=0 || !SeverConfig.PROGRESSIVE_CUTS.get() && level.random.nextDouble()>=SeverConfig.CHANCE.get())return true;
        var region=hit.region;var arm=armature(body);var remaining=faces(body,arm);Vec3 center=center(remaining,region);
        PlanarCut.Plane plane;
        boolean precise=SeverConfig.WEAPON_CUTS.get() || !body.corpse || damage!=null && AttackContact.remote(damage,attacker);
        if(precise){
            var sweep=AttackContact.remote(damage,attacker)?null:WeaponTrajectory.captureAt(attacker,world(body,center),body);if(sweep==null)sweep=new WeaponTrajectory.Sweep(world(body,center),AttackContact.normal(damage,attacker,world(body,center)),0);
            Vec3 n=localDirection(body,sweep.normal()).normalize(),towards=center.subtract(center(remaining,Limb.TORSO));if(n.dot(towards)<0)n=n.scale(-1);
            plane=new PlanarCut.Plane(local(body,sweep.point()),n);
        }else{if(hit.region==Limb.TORSO)return true;double bottom=remaining.stream().filter(f->f.region()==region).flatMap(f->java.util.stream.Stream.of(f.triangle().a(),f.triangle().b(),f.triangle().c())).mapToDouble(v->v.point().y).min().orElse(0);plane=new PlanarCut.Plane(new Vec3(center.x,bottom-1,center.z),new Vec3(0,1,0));}
        try(var progress=ProgressiveCuts.hit(attacker,attacker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE),epic)){
            var next=dissect(body,hit.region,plane,precise);if(next==null && precise)for(var axis:List.of(new Vec3(0,1,0),new Vec3(1,0,0),new Vec3(0,0,1))){next=dissect(body,hit.region,new PlanarCut.Plane(center,axis),true);if(next!=null)break;}if(next!=null && !ProgressiveCuts.pending())CutFeedback.success(level,point,attacker,null);return true;
        }
    }
    private static Vec3 center(List<CutMesh.Face> faces,Limb region){Vec3 sum=Vec3.ZERO;int count=0;for(var f:faces)if(f.region()==region)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){sum=sum.add(v.point());count++;}return count==0?Vec3.ZERO:sum.scale(1.0/count);}
    private static CutGeometry.Frame attachment(SeveredLimb body,Armature arm,Limb limb,boolean detached){
        if(ModelAnatomy.supports(arm)){
            String root=ModelAnatomy.root(arm,limb);var joint=arm.searchJointByName(root);var point=OpenMatrix4f.transform(body.frozen[joint.getId()],Vec3.ZERO);Vec3 n=center(faces(body,arm),limb).subtract(point).normalize();if(n.lengthSqr()<.5)n=new Vec3(0,1,0);if(detached)n=n.scale(-1);var u=n.cross(Math.abs(n.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize().scale(.12);var v=n.cross(u).normalize().scale(.12);return new CutGeometry.Frame(point,u,v,n);
        }
        Vec3 point,u,v,n;String driver;
        if(limb==Limb.HEAD){point=new Vec3(0,1.5,0);u=new Vec3(.245,0,0);v=new Vec3(0,0,detached?.245:.123);n=new Vec3(0,1,0);driver=detached?"Head":"Chest";}
        else if(limb==Limb.LEFT_ARM || limb==Limb.RIGHT_ARM){double side=limb==Limb.RIGHT_ARM?1:-1;point=new Vec3(side*.25,1.375,0);u=new Vec3(0,0,.123);v=new Vec3(0,.123,0);n=new Vec3(side,0,0);driver=detached?limb.root:"Chest";}
        else{point=new Vec3(limb==Limb.RIGHT_LEG?.125:-.125,.75,0);u=new Vec3(.123,0,0);v=new Vec3(0,0,.123);n=new Vec3(0,-1,0);driver=detached?limb.root:"Torso";}
        var joint=arm.searchJointByName(driver);return new CutGeometry.Frame(point,u,v,detached?n.scale(-1):n).transform(OpenMatrix4f.mul(body.frozen[joint.getId()],joint.getToOrigin(),null));
    }
    private static SeveredLimb copy(SeveredLimb source){var tag=new CompoundTag();source.saveWithoutId(tag);tag.remove("UUID");var result=new SeveredLimb(BloodySever.LIMB.get(),source.level());result.load(tag);result.xRotO=result.getXRot();result.yRotO=result.getYRot();return result;}
    private static SeveredLimb normalize(SeveredLimb source){if(source.corpse)return source;var body=copy(source);var op=body.fragment!=null?body.fragment:body.slice==null?null:new CutHistory.Operation(Map.of(body.limb,body.slice));
        if(op==null)body.materialMask&=body.limb.bit();else{body.materialMask&=op.mask();Map<Limb,WeaponSlice> constraints=new EnumMap<>(Limb.class);for(var e:op.planes().entrySet())constraints.put(e.getKey(),body.fragmentPositive?CutBalance.flip(e.getValue()):e.getValue());body.priorSlices=CutHistory.appended(body.priorSlices,new CutHistory.Operation(constraints));}
        if(body.manualCutCap)body.corpseCaps.add(new CutGeometry.Frame(body.cutOffset,body.cutU,body.cutV,body.normal));body.corpse=true;body.fragment=null;body.slice=null;body.manualCutCap=false;return body;
    }
    public static SeveredLimb dissect(SeveredLimb body,Limb primary,PlanarCut.Plane plane,boolean precise){
        if(!(body.level() instanceof ServerLevel level) || body.isRemoved() || body.vanillaFallback || body.corpseCuts>=SeverConfig.MAX_CORPSE_CUTS.get() || !Double.isFinite(plane.normal().lengthSqr()) || plane.normal().lengthSqr()<.5)return null;
        var original=body;body=normalize(body);
        var arm=armature(body);if((!(arm instanceof yesman.epicfight.model.armature.HumanoidArmature) && !ModelAnatomy.supports(arm)) || arm.getJointNumber()!=body.frozen.length || !Double.isFinite(plane.point().lengthSqr()))return null;
        var remaining=faces(body,arm);var joint=arm.searchJointByName(ModelAnatomy.supports(arm)?ModelAnatomy.root(arm,primary):primary.root);if(joint==null)return null;var inverse=OpenMatrix4f.invert(body.frozen[joint.getId()],null);
        var slice=new WeaponSlice(ModelAnatomy.supports(arm)?ModelAnatomy.root(arm,primary):primary.root,OpenMatrix4f.transform(inverse,plane.point()),WeaponSlice.direction(inverse,plane.normal()),0);
        Map<Limb,WeaponSlice> planes;CutHistory.Operation op;int disconnected;
        if(precise){var balanced=ModelAnatomy.supports(arm)?ModelCuts.partition(remaining,arm,body.frozen,primary,slice):CutBalance.choose(remaining,arm,body.frozen,primary,slice,SeverConfig.MULTI_CUTS.get(),l->true);if(balanced==null)return null;op=balanced.operation();planes=new EnumMap<>(op.planes());plane=balanced.plane();disconnected=op.detachedRemainders();}
        else{planes=new EnumMap<>(Limb.class);planes.put(primary,slice);op=new CutHistory.Operation(planes);disconnected=0;var localPlanes=CutMesh.planes(op,arm,body.frozen);if(CutMesh.clip(remaining,localPlanes,true,true).isEmpty() || CutMesh.clip(remaining,localPlanes,false,true).isEmpty())return null;}
        if(!ProgressiveCuts.allowCorpse(original,primary,slice,arm))return original;
        if(body!=original)ProgressiveCuts.copy(original,body);
        var next=copy(body);next.corpseCuts=body.corpseCuts+1;next.priorSlices=CutHistory.appended(body.priorSlices,op);next.sourceMissing|=op.mask();next.bleedFromAge=next.age;next.cutOffset=plane.point();next.normal=plane.normal();next.restTicks=0;
        if(!precise){var cap=attachment(body,arm,primary,false);next.corpseCaps.add(cap);next.cutOffset=cap.center();next.normal=cap.normal();}RigidBody.configure(next,arm);
        var piece=copy(body);piece.corpse=false;piece.limb=primary;piece.slice=planes.get(primary);piece.fragment=op;piece.fragmentPositive=true;piece.bleedFromAge=piece.age;piece.cutOffset=plane.point();piece.normal=plane.normal().scale(-1);piece.corpseCuts=next.corpseCuts;
        if(!precise){var cap=attachment(body,arm,primary,true);piece.manualCutCap=true;piece.cutOffset=cap.center();piece.cutU=cap.u();piece.cutV=cap.v();piece.normal=cap.normal();}RigidBody.configure(piece,arm);
        List<SeveredLimb> pieces=new ArrayList<>();pieces.add(piece);
        for(var l:Limb.values())if((disconnected&l.bit())!=0 || (BodySegments.regionMask(op.detachedSegments())&l.bit())!=0){
            var extra=copy(body);extra.limb=l;extra.materialMask&=l.bit();extra.segmentMask&=op.detachedSegments()==0?BodySegments.ALL:op.detachedSegments();
            if(planes.containsKey(l)){extra.corpse=false;extra.slice=planes.get(l);extra.fragment=new CutHistory.Operation(Map.of(l,planes.get(l)));extra.fragmentPositive=false;}
            else{extra.corpse=true;extra.slice=null;extra.fragment=null;if(CutHistory.read(body.priorSlices).stream().noneMatch(old->old.planes().containsKey(l)))extra.corpseCaps.add(attachment(body,arm,l,true));}
            extra.bleedFromAge=extra.age;extra.cutOffset=plane.point();extra.normal=plane.normal();RigidBody.configure(extra,arm);pieces.add(extra);
        }
        next.angularVelocity=body.angularVelocity;next.setDeltaMovement(body.getDeltaMovement().add(body.angularVelocity.cross(next.position().subtract(body.position()))));
        Vec3 direction=RigidBody.rotate(plane.normal(),body.getYRot(),body.getXRot(),body.roll());for(var part:pieces){part.angularVelocity=body.angularVelocity;part.setDeltaMovement(body.getDeltaMovement().add(body.angularVelocity.cross(part.position().subtract(body.position()))).add(direction.scale(part.fragmentPositive?.09:-.04)).add(0,.025,0));}
        original.discard();next=FragmentPieces.spawn(level,next,arm).get(0);for(var part:pieces){var spawned=FragmentPieces.spawn(level,part,arm);if(part==piece)piece=spawned.get(0);}
        var owner=preview(next);if(owner!=null){Blood.burst(level,owner,world(next,next.cutOffset),RigidBody.rotate(next.normal,next.getYRot(),next.getXRot(),next.roll()));Blood.burst(level,owner,world(piece,piece.cutOffset),RigidBody.rotate(piece.normal,piece.getYRot(),piece.getXRot(),piece.roll()));}return next;
    }
}

