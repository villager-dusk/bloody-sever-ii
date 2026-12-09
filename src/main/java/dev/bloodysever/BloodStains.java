package dev.bloodysever;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import dev.bloodysever.BloodDrop;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
public final class BloodStains {
    public static final String KEY="BloodySeverStains";
    public record Stain(String joint,Vec3 point,Vec3 normal,float radius,long born,int texture,Vec3 tangent,float stretch,int material,boolean wound,boolean bullet,Vec3 axis,double depth){
        public Stain(String joint, Vec3 point, Vec3 normal, float radius, long born, int texture,
                     Vec3 tangent, float stretch, int material, boolean wound) {
            this(joint, point, normal, radius, born, texture, tangent, stretch, material, wound, false, Vec3.ZERO, 0);
        }
    }
    public record SurfaceHit(Vec3 point,Vec3 normal,Limb region){
        public SurfaceHit(Vec3 point,Vec3 normal){this(point,normal,null);}
    }
    /** A real incomplete cut leaves a narrow groove, independent of optional droplet staining. */
    public static void wound(net.minecraft.world.entity.Entity target,LivingEntity attacker,Limb region,Vec3 inside,Vec3 cutNormal){
        if(!(target.level() instanceof ServerLevel level) || attacker==null)return;
        Vec3 start=attacker.getEyePosition(),ray=inside.subtract(start).normalize();if(ray.lengthSqr()<.5)return;
        SurfaceHit hit=null;yesman.epicfight.api.model.Armature arm=null;OpenMatrix4f matrix=null;
        if(target instanceof LivingEntity living){
            hit=surface(living,start,inside.add(ray.scale(.75)));
            if(hit==null)hit=surface(living,start,start.add(attacker.getLookAngle().scale(8)));
            if(hit==null)return;
            if(Bones.nativeSkeleton(living) || ModelAnatomy.supports(living)){
                var patch=Bones.patch(living);arm=patch.getArmature();
                matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,ModelAnatomy.supports(arm)?ModelAnatomy.root(arm,region):region.root,1),null);
            }
        }else if(target instanceof SeveredLimb body){
            arm=CorpseCuts.armature(body);if(arm==null)return;
            Vec3 a=CorpseCuts.local(body,start),b=CorpseCuts.local(body,inside.add(ray.scale(.75))),d=b.subtract(a).normalize();double nearest=a.distanceTo(b);
            for(var face:CorpseCuts.faces(body,arm)){
                if(face.cap())continue;var t=face.triangle();double distance=Bones.rayTriangle(a,d,t.a().point(),t.b().point(),t.c().point());
                if(distance<0 || distance>nearest)continue;nearest=distance;
                Vec3 n=t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).normalize();if(n.dot(d)>0)n=n.scale(-1);
                hit=new SurfaceHit(CorpseCuts.world(body,a.add(d.scale(distance))),RigidBody.rotate(n,body.getYRot(),body.getXRot(),body.roll()));region=face.region();
            }
            if(hit==null)return;var joint=arm.searchJointByName(ModelAnatomy.supports(arm)?ModelAnatomy.root(arm,region):region.root);if(joint==null)return;matrix=body.frozen[joint.getId()];
        }
        if(hit==null)return;
        Vec3 point=hit.point(),normal=hit.normal(),tangent=cutNormal.cross(normal).normalize();
        if(tangent.lengthSqr()<.5)tangent=normal.cross(new Vec3(0,1,0)).normalize();
        if(tangent.lengthSqr()<.5)tangent=new Vec3(1,0,0);
        String driver="";Vec3 local=point.subtract(target.position());
        if(matrix!=null){
            var inverse=OpenMatrix4f.invert(matrix,null);if(inverse==null)return;driver=ModelAnatomy.supports(arm)?ModelAnatomy.root(arm,region):region.root;
            if(target instanceof LivingEntity living)local=OpenMatrix4f.transform(inverse,local.add(0,BodySupport.drop(living),0));
            else local=OpenMatrix4f.transform(inverse,CorpseCuts.local((SeveredLimb)target,point));
            normal=WeaponSlice.direction(inverse,target instanceof SeveredLimb body?CorpseCuts.localDirection(body,normal):normal);
            tangent=WeaponSlice.direction(inverse,target instanceof SeveredLimb body?CorpseCuts.localDirection(body,tangent):tangent);
        }else if(target instanceof LivingEntity living){float yaw=(float)Math.toRadians(living.yBodyRot);local=local.yRot(yaw);normal=normal.yRot(yaw);tangent=tangent.yRot(yaw);}
        var tag=new WeaponSlice(driver,local,normal,0).save();long now=level.getGameTime();
        tag.putDouble("TX",tangent.x);tag.putDouble("TY",tangent.y);tag.putDouble("TZ",tangent.z);tag.putFloat("Radius",.20F);tag.putFloat("Stretch",1);tag.putBoolean("Wound",true);tag.putLong("Born",now);tag.putInt("Texture",(int)(now%BloodLooks.SPLATTERS));
        CompoundTag data=target instanceof LivingEntity living?data(living):((SeveredLimb)target).stains;
        append(data,tag,now);
        if(target instanceof LivingEntity living){living.getPersistentData().put(KEY,data);sync(living);}
        else for(var player:level.players())if(player.distanceToSqr(target)<64*64)Network.effect(player,new EffectPackets.Stains(target.getId(),target.getUUID(),data.copy()));
    }
    /** The gameplay box is wider than skin, especially on players. Anchor decals to posed material. */
    public static SurfaceHit surface(LivingEntity entity,Vec3 start,Vec3 end){
        if(!Bones.nativeSkeleton(entity) && !ModelAnatomy.supports(entity)){var hit=entity.getBoundingBox().clip(start,end);return hit.map(p->new SurfaceHit(p,start.subtract(end).normalize())).orElse(null);}
        var patch=Bones.patch(entity);var world=Bones.modelWorld(patch,1);var inverse=OpenMatrix4f.invert(world,null);if(inverse==null)return null;
        Vec3 origin=entity.position().add(0,-BodySupport.drop(entity),0),a=OpenMatrix4f.transform(inverse,start.subtract(origin)),b=OpenMatrix4f.transform(inverse,end.subtract(origin));
        Vec3 ray=b.subtract(a);double length=ray.length();if(length<1E-7)return null;Vec3 direction=ray.scale(1/length);double nearest=length+1E-6;SurfaceHit result=null;
        for(var face:CutVolumes.remaining(entity)){var t=face.triangle();double d=Bones.rayTriangle(a,direction,t.a().point(),t.b().point(),t.c().point());if(d<0 || d>nearest)continue;
            Vec3 n=t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).normalize();if(n.dot(direction)>0)n=n.scale(-1);nearest=d;result=new SurfaceHit(origin.add(OpenMatrix4f.transform(world,a.add(direction.scale(d)))),WeaponSlice.direction(world,n),face.region());}
        return result;
    }
    static void append(CompoundTag data, CompoundTag mark, long now) {
        var old = data.getList("Spots", Tag.TAG_COMPOUND);
        var next = new ListTag();
        boolean bullet = mark.getBoolean("Bullet");
        int bullets = bullet ? 63 : 64;
        int stains = bullet ? 12 : 11;
        for (int i = old.size() - 1; i >= 0; i--) {
            var spot = old.getCompound(i);
            boolean hole = spot.getBoolean("Bullet");
            int lifetime = hole ? Math.max(1200, SeverConfig.BLEED_TICKS.get()) : 1200;
            if (now - spot.getLong("Born") >= lifetime) continue;
            if (hole ? bullets-- > 0 : stains-- > 0) next.add(0, spot);
        }
        next.add(mark);
        data.put("Spots", next);
    }

    public static List<Stain> read(CompoundTag tag){List<Stain> result=new ArrayList<>();var list=tag.getList("Spots",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(76,list.size());i++){var t=list.getCompound(i);var p=WeaponSlice.read(t);if(p!=null)result.add(new Stain(p.driver(),p.point(),p.normal(),Math.max(t.getBoolean("Bullet")?.01F:.06F,Math.min(.4F,t.getFloat("Radius"))),t.getLong("Born"),BloodLooks.splatter(t.getInt("Texture")),new Vec3(t.getDouble("TX"),t.getDouble("TY"),t.getDouble("TZ")),Math.max(1,Math.min(2.4F,t.getFloat("Stretch"))),t.getInt("Material"),t.getBoolean("Wound"),t.getBoolean("Bullet"),new Vec3(t.getDouble("AX"),t.getDouble("AY"),t.getDouble("AZ")),t.getDouble("Depth")));}return result;}
    public static CompoundTag data(LivingEntity e){return e.getPersistentData().getCompound(KEY);}
    public static void add(LivingEntity e,Vec3 point,Vec3 normal){
        add(e,point,normal,Vec3.ZERO);
    }
    public static void add(LivingEntity e,Vec3 point,Vec3 normal,Vec3 velocity){
        add(e,point,normal,velocity,0,1,null,null);
    }
    static void bullet(LivingEntity entity, SurfaceHit hit, Vec3 direction, double depth, float caliberScale, UUID bulletId) {
        add(entity,hit.point(),hit.normal(),direction,depth,caliberScale,bulletId,hit.region());
    }
    private static void add(LivingEntity e,Vec3 point,Vec3 normal,Vec3 velocity,double depth,float caliberScale,UUID bulletId,Limb hitRegion){
        if(!(e.level() instanceof ServerLevel level) || !SeverConfig.ENTITY_BLOOD.get())return;
        var data=data(e);long now=level.getGameTime();
        boolean bullet=bulletId!=null;
        if(!bullet && data.contains("Last") && now-data.getLong("Last")<4)return;
        if(!bullet && !SeverConfig.BODY_DETAILS.get())velocity=Vec3.ZERO;
        Vec3 axis=velocity;
        String driver="";Vec3 p=point.subtract(e.position()),n=normal,tangent=velocity.subtract(normal.scale(velocity.dot(normal)));
        float stretch=(float)(1+Math.min(1.4,tangent.length()*3));
        if(Bones.nativeSkeleton(e) || ModelAnatomy.supports(e)){var patch=Bones.patch(e);double distance=Double.MAX_VALUE;for(var region:Limb.values()){String root=ModelAnatomy.supports(patch.getArmature())?ModelAnatomy.root(patch.getArmature(),region):region.root;var joint=patch.getArmature().searchJointByName(root);if(joint==null)continue;double d=Bones.world(patch,root,1).distanceToSqr(point);if(region==hitRegion){driver=root;break;}if(d<distance){distance=d;driver=root;}}
            var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,driver,1),null);var inverse=OpenMatrix4f.invert(matrix,null);if(inverse==null)return;p=OpenMatrix4f.transform(inverse,p.add(0,BodySupport.drop(e),0));n=WeaponSlice.direction(inverse,n);tangent=WeaponSlice.direction(inverse,tangent);axis=WeaponSlice.direction(inverse,axis);
        }else{p=p.yRot((float)Math.toRadians(e.yBodyRot));n=n.yRot((float)Math.toRadians(e.yBodyRot));tangent=tangent.yRot((float)Math.toRadians(e.yBodyRot));axis=axis.yRot((float)Math.toRadians(e.yBodyRot));}

        double height=(point.y-e.getY())/Math.max(.1,e.getBbHeight());var slot=height>.8?net.minecraft.world.entity.EquipmentSlot.HEAD:height>.5?net.minecraft.world.entity.EquipmentSlot.CHEST:height>.18?net.minecraft.world.entity.EquipmentSlot.LEGS:net.minecraft.world.entity.EquipmentSlot.FEET;
        int material=SeverConfig.BODY_DETAILS.get() && e.getItemBySlot(slot).getItem() instanceof net.minecraft.world.item.ArmorItem armor?(armor.getMaterial()==net.minecraft.world.item.ArmorMaterials.LEATHER?1:2):0;
        var tag=new WeaponSlice(driver,p,n,0).save();tag.putDouble("TX",tangent.x);tag.putDouble("TY",tangent.y);tag.putDouble("TZ",tangent.z);tag.putFloat("Stretch",bullet?(float)(1+1.2*tangentLength(velocity,normal)):stretch);tag.putInt("Material",material);tag.putFloat("Radius",bullet?(.045F+level.random.nextFloat()*.012F)*.5F*caliberScale:.13F+level.random.nextFloat()*.12F);tag.putLong("Born",now);tag.putInt("Texture",level.random.nextInt(BloodLooks.SPLATTERS));if(bullet){tag.putBoolean("Bullet",true);tag.putDouble("AX",axis.x);tag.putDouble("AY",axis.y);tag.putDouble("AZ",axis.z);tag.putDouble("Depth",depth);data.putUUID("LastBullet",bulletId);}else data.putLong("Last",now);append(data,tag,now);e.getPersistentData().put(KEY,data);sync(e);
    }
    private static double tangentLength(Vec3 direction, Vec3 normal) {
        return Math.min(1, direction.subtract(normal.scale(direction.dot(normal))).length());
    }
    public static void sync(LivingEntity e){if(e.level() instanceof ServerLevel level){var p=new EffectPackets.Stains(e.getId(),e.getUUID(),data(e).copy());for(var player:level.players())if(player.distanceToSqr(e)<64*64)Network.effect(player,p);}}
    public static int lifetime(Stain stain) {
        return stain.bullet() ? Math.max(1200, SeverConfig.BLEED_TICKS.get()) : 1200;
    }
    static Vec3 worldPoint(LivingEntity e,Stain s){
        if(Bones.nativeSkeleton(e) || ModelAnatomy.supports(e)){var patch=Bones.patch(e);var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),Bones.joint(patch,s.joint(),1),null);return e.position().add(0,-BodySupport.drop(e),0).add(OpenMatrix4f.transform(matrix,s.point()));}
        return e.position().add(s.point().yRot((float)-Math.toRadians(e.yBodyRot)));
    }
    public static void tick(LivingEntity e){if(e.level().isClientSide || !e.getPersistentData().contains(KEY))return;
        long now=e.level().getGameTime();
        var spots=read(data(e));
        if (e.isAlive() && SeverConfig.ENTITY_BLOOD.get() && e.tickCount % 4 == 0) {
            int lifetime = SeverConfig.BLEED_TICKS.get();
            var patch = Bones.nativeSkeleton(e) || ModelAnatomy.supports(e) ? Bones.patch(e) : null;
            OpenMatrix4f model = patch == null ? null : Bones.modelWorld(patch,1);
            var joints = new HashMap<String,OpenMatrix4f>();
            Vec3 origin = e.position().add(0,patch == null ? 0 : -BodySupport.drop(e),0);
            float yaw = (float)-Math.toRadians(e.yBodyRot);
            for (var stain : spots) {
                long elapsed = now - stain.born();
                if (!stain.bullet() || elapsed < 0 || elapsed >= lifetime) continue;
                Vec3 point,normal;
                if (patch == null) {
                    point=stain.point().yRot(yaw);
                    normal=stain.normal().yRot(yaw);
                } else {
                    var matrix=joints.computeIfAbsent(stain.joint(),name -> {
                        var joint=Bones.joint(patch,name,1);
                        return joint==null?null:OpenMatrix4f.mul(model,joint,null);
                    });
                    if(matrix==null) continue;
                    point=OpenMatrix4f.transform(matrix,stain.point());
                    normal=WeaponSlice.direction(matrix,stain.normal());
                }
                double remaining=1-elapsed/(double)lifetime;
                Blood.spray((ServerLevel)e.level(),e,origin.add(point).add(normal.scale(.006)),normal,
                        1,.045+.19*remaining*remaining);
            }
        }
        if(SeverConfig.BODY_DETAILS.get() && SeverConfig.ENTITY_BLOOD.get() && e.tickCount%16==0
                && e.getDeltaMovement().horizontalDistanceSqr()>.035 && !e.isInWaterRainOrBubble() && !spots.isEmpty()){
            var newest=spots.get(spots.size()-1);
            if(!newest.bullet() && now-newest.born()<200){
                var drop=new BloodDrop(BloodySever.DROP.get(),e,e.level());drop.volume=.0015F;drop.setPos(worldPoint(e,newest));drop.setDeltaMovement(e.getDeltaMovement().scale(-.25).add(0,-.04,0));Blood.add((ServerLevel)e.level(),drop);
            }
        }
        if(e.isInWaterRainOrBubble() || spots.stream().noneMatch(stain->now-stain.born()<lifetime(stain))){
            e.getPersistentData().remove(KEY);sync(e);
        }
    }
    /** Trace the actual distance traveled in this tick, stopping at the first surface. */
    public static void droplet(BloodDrop blood){
        Vec3 start=blood.position(),end=start.add(blood.getDeltaMovement());
        var wall=blood.level().clip(new net.minecraft.world.level.ClipContext(start,end,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,blood));
        droplet(blood,wall.getType()==HitResult.Type.MISS?end:wall.getLocation());
    }
    static void droplet(BloodDrop blood,Vec3 end){
        if(!(blood.level() instanceof ServerLevel level) || !SeverConfig.ENTITY_BLOOD.get() || blood.getPersistentData().getBoolean("BloodySeverEntityHit"))return;
        Vec3 start=blood.position();if(start.distanceToSqr(end)<.0001)return;
        LivingEntity nearest=null;SurfaceHit contact=null;double distance=Double.MAX_VALUE;
        var bloodOwner=blood.getOwner();
        for(var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(.12),e->e!=bloodOwner && !e.isSpectator())){
            var hit=surface(e,start,end);if(hit!=null && hit.point.distanceToSqr(start)<distance){nearest=e;contact=hit;distance=hit.point.distanceToSqr(start);}}
        if(nearest!=null){add(nearest,contact.point,contact.normal,blood.getDeltaMovement());blood.getPersistentData().putBoolean("BloodySeverEntityHit",true);}
    }
}
