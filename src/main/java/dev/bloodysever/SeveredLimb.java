package dev.bloodysever;

import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.nio.FloatBuffer;
import net.minecraft.nbt.*;
import net.minecraft.network.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

public class SeveredLimb extends Entity implements IEntityAdditionalSpawnData {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Float> ROLL=net.minecraft.network.syncher.SynchedEntityData.defineId(SeveredLimb.class,net.minecraft.network.syncher.EntityDataSerializers.FLOAT);
    public final java.util.List<Vec3> bodyPoints=new java.util.ArrayList<>();
    public Vec3 angularVelocity=Vec3.ZERO;
    public double bodyMass=1,bodyInertia=.1;
    public int restTicks;
    private float previousRoll;
    public Limb limb=Limb.LEFT_ARM;
    public ResourceLocation sourceType=new ResourceLocation("minecraft","zombie");
    public UUID sourceUuid;
    public boolean baby;
    public boolean corpse;
    public boolean manualCutCap;
    public boolean connectionsChecked;
    public int corpseCuts,bleedFromAge;
    public long lastCorpseHit=-100;
    public UUID corpseKey;
    public final java.util.List<CutGeometry.Frame> corpseCaps=new java.util.ArrayList<>();
    public WeaponSlice slice;
    public CompoundTag priorSlices=new CompoundTag();
    public CompoundTag stains=new CompoundTag();
    public CutHistory.Operation fragment;
    public int sourceMissing;
    public int materialMask=63;
    public int segmentMask=BodySegments.ALL;
    public boolean fragmentPositive=true;
    public float fragmentSize=.3F;
    /** Visual equipment at the instant of severing; never creates item drops. */
    public final Map<EquipmentSlot,net.minecraft.world.item.ItemStack> armor=new java.util.EnumMap<>(EquipmentSlot.class);
    public OpenMatrix4f[] frozen=new OpenMatrix4f[0];
    public Vec3 cutOffset=Vec3.ZERO, normal=new Vec3(0,1,0);
    public Vec3 cutU=new Vec3(.123,0,0),cutV=new Vec3(0,0,.123);
    public int age;
    public boolean vanillaFallback;
    public Vec3 fallbackSourceOffset=Vec3.ZERO;
    public float fallbackYaw;
    public double fallbackBodyDrop;
    public double pivotHeight;
    private float spinYaw=7,spinPitch=9;
    private int interpolationSteps;
    private double targetX,targetY,targetZ;
    private float targetYaw,targetPitch;
    private final Map<UUID,Vec3> previousPlayerPositions=new HashMap<>();
    private LivingEntity bloodOwner;
    public SeveredLimb(EntityType<? extends SeveredLimb> type,Level level) { super(type,level); }
    public void initialize(LivingEntity source,Limb limb,Vec3 cut,Vec3 outward) {
        ProgressiveCuts.copy(source,this);
        stains=BloodStains.data(source).copy();
        this.limb=limb; sourceType=EntityType.getKey(source.getType());sourceUuid=source.getUUID();corpseKey=sourceUuid;baby=source.isBaby();bloodOwner=source;
        armor.clear();
        for(EquipmentSlot slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR)
            armor.put(slot,source.getItemBySlot(slot).copy());
        var p=Bones.patch(source);
        slice=WeaponSlice.get(source,limb);
        vanillaFallback=!Bones.nativeSkeleton(source);
        Vec3 center=vanillaFallback?FallbackAnatomy.center(source,limb):Bones.limbCenter(p,limb,1);
        if(slice!=null){
            Vec3 tip=limb==Limb.HEAD?Bones.world(p,"Head",1).add(0,.35*(source.isBaby()?.5:1),0):limb==Limb.LEFT_ARM || limb==Limb.RIGHT_ARM?Bones.world(p,limb==Limb.LEFT_ARM?"Tool_L":"Tool_R",1):Bones.world(p,limb.end,1).add(Bones.world(p,limb.end,1).subtract(Bones.world(p,limb.root,1)));
            center=cut.add(tip).scale(.5);
        }
        pivotHeight=.15;
        setPos(center.add(0,-pivotHeight,0));
        normal=outward.scale(-1);cutOffset=cut.subtract(center);
        var frame=BodySupport.cut(source,limb,1,true);
        cutU=frame.u();cutV=frame.v();
        if(vanillaFallback){fallbackSourceOffset=source.position().subtract(center);fallbackYaw=source.yBodyRot;fallbackBodyDrop=BodySupport.drop(source);RigidBody.fallback(this,source);return;}
        var pose=p.getArmature().getPoseAsTransformMatrix(p.getAnimator().getPose(1),false);
        var model=Bones.modelWorld(p,1);
        Vec3 offset=source.position().add(0,-BodySupport.drop(source),0).subtract(center);
        var translate=OpenMatrix4f.createTranslation((float)offset.x,(float)offset.y,(float)offset.z);
        frozen=new OpenMatrix4f[pose.length];
        for(int i=0;i<pose.length;i++) frozen[i]=OpenMatrix4f.mulMatrices(translate,model,pose[i]);
    }
    public void initializeFragment(LivingEntity source,Limb primary,WeaponSlice cut,CutHistory.Operation operation,CompoundTag previous,int missing,Vec3 center){
        var frame=cut.worldFrame(source,primary,1,false);
        initialize(source,primary,frame.center(),frame.normal());
        Vec3 oldCenter=position().add(0,pivotHeight,0),delta=oldCenter.subtract(center);
        var translation=OpenMatrix4f.createTranslation((float)delta.x,(float)delta.y,(float)delta.z);
        for(int i=0;i<frozen.length;i++)frozen[i]=OpenMatrix4f.mul(translation,frozen[i],null);
        setPos(center.add(0,-pivotHeight,0));cutOffset=frame.center().subtract(center);normal=frame.normal().scale(-1);cutU=frame.u();cutV=frame.v();
        slice=cut;fragment=operation;priorSlices=previous.copy();sourceMissing=missing;
    }
    public void initializeModel(LivingEntity source,Limb limb,Vec3 center){
        ProgressiveCuts.copy(source,this);stains=BloodStains.data(source).copy();this.limb=limb;sourceType=EntityType.getKey(source.getType());sourceUuid=source.getUUID();corpseKey=sourceUuid;baby=source.isBaby();bloodOwner=source;vanillaFallback=false;pivotHeight=0;setPos(center);
        var patch=Bones.patch(source);var poses=patch.getArmature().getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);var model=Bones.modelWorld(patch,1);Vec3 offset=source.position().subtract(center);
        var translate=OpenMatrix4f.createTranslation((float)offset.x,(float)offset.y,(float)offset.z);frozen=new OpenMatrix4f[poses.length];for(int i=0;i<poses.length;i++)frozen[i]=OpenMatrix4f.mulMatrices(translate,model,poses[i]);
    }
    public void initializeCorpse(LivingEntity source,yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch<?> patch){
        ProgressiveCuts.copy(source,this);
        stains=BloodStains.data(source).copy();
        corpse=true;corpseKey=source.getUUID();limb=Limb.TORSO;sourceType=EntityType.getKey(source.getType());sourceUuid=source.getUUID();baby=source.isBaby();priorSlices=Wounds.data(source).getCompound("Slices").copy();sourceMissing=Wounds.mask(source);
        setPos(source.position());setNoGravity(false);pivotHeight=0;spinYaw=spinPitch=0;
        // ServerAnimator switches to DUMMY when death ends; sample the authored final death pose explicitly.
        var death=patch.getAnimator().getLivingAnimation(yesman.epicfight.api.animation.LivingMotions.DEATH,yesman.epicfight.gameasset.Animations.BIPED_DEATH).get();
        var deathPose=death.getPoseByTime(patch,Math.max(0,death.getTotalTime()-.001F),1);
        var poses=patch.getArmature().getPoseAsTransformMatrix(deathPose,false);var model=Bones.modelWorld(patch,1);
        double support=patch.getArmature() instanceof yesman.epicfight.model.armature.HumanoidArmature?BodySupport.nativeDrop(source):0;
        var translate=OpenMatrix4f.createTranslation(0,(float)-support,0);frozen=new OpenMatrix4f[poses.length];for(int i=0;i<frozen.length;i++)frozen[i]=OpenMatrix4f.mulMatrices(translate,model,poses[i]);
        corpseCaps.clear();if(patch.getArmature() instanceof yesman.epicfight.model.armature.HumanoidArmature)for(var l:Limb.values())if((sourceMissing&l.bit())!=0 && WeaponSlice.get(source,l)==null)corpseCaps.add(CutGeometry.frame(patch.getArmature(),deathPose,l,false).transform(model).translated(new Vec3(0,-support,0)));
        for(var slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR)armor.put(slot,source.getItemBySlot(slot).copy());
    }
    public void fragmentSize(double size){Vec3 center=position().add(0,pivotHeight,0);fragmentSize=(float)Math.max(.1,Math.min(3,size));pivotHeight=fragmentSize/2;setPos(center.add(0,-pivotHeight,0));refreshDimensions();}
    @Override public EntityDimensions getDimensions(Pose pose){return fragment==null?super.getDimensions(pose):EntityDimensions.fixed(Math.max(.1F,fragmentSize),Math.max(.1F,fragmentSize));}
    @Override protected net.minecraft.world.phys.AABB makeBoundingBox(){return bodyPoints!=null && !bodyPoints.isEmpty()?RigidBody.bounds(this):super.makeBoundingBox();}
    public float roll(){return entityData.get(ROLL);}
    public void roll(float value){entityData.set(ROLL,net.minecraft.util.Mth.wrapDegrees(value));}
    public float rollAt(float partial){return net.minecraft.util.Mth.rotLerp(partial,previousRoll,roll());}
    public void retainPlayerSamples(java.util.Set<UUID> present){previousPlayerPositions.keySet().retainAll(present);}
    @Override protected void defineSynchedData() {entityData.define(ROLL,0F);}
    @Override public void tick() {
        previousRoll=roll();super.tick();age++;
        if(level().isClientSide){
            // Physics is server-owned; interpolate tracked movement instead of
            // applying a second, divergent simulation on every client.
            if(interpolationSteps>0){
                double f=1.0/interpolationSteps;
                setPos(getX()+(targetX-getX())*f,getY()+(targetY-getY())*f,getZ()+(targetZ-getZ())*f);
                setYRot(net.minecraft.util.Mth.rotLerp((float)f,getYRot(),targetYaw));
                setXRot(net.minecraft.util.Mth.rotLerp((float)f,getXRot(),targetPitch));
                interpolationSteps--;
            }
            if(!bodyPoints.isEmpty())setBoundingBox(RigidBody.bounds(this));return;
        }
        if(!connectionsChecked && !vanillaFallback && frozen.length>0 && (!corpse || corpseCuts>0)){
            connectionsChecked=true;
            var arm=CorpseCuts.armature(this);if(arm!=null && FragmentPieces.repair(this,arm))return;
        }
        if(bodyPoints.isEmpty() && (frozen.length>0 || vanillaFallback)){
            Entity preview=EntityType.byString(sourceType.toString()).map(t->t.create(level())).orElse(null);
            if(preview==null && sourceType.equals(new ResourceLocation("minecraft","player")) && level() instanceof ServerLevel server)preview=new net.minecraft.server.level.ServerPlayer(server.getServer(),server,new com.mojang.authlib.GameProfile(sourceUuid==null?new UUID(0,0):sourceUuid,"PhysicsPreview"));
            if(preview instanceof LivingEntity living){if(living instanceof net.minecraft.world.entity.Mob mob)mob.setBaby(baby);var patch=Bones.patch(living);if(vanillaFallback)RigidBody.fallback(this,living);else if(patch!=null && patch.getArmature().getJointNumber()==frozen.length)RigidBody.configure(this,patch.getArmature());}
        }
        if(!bodyPoints.isEmpty()){
            if(age>=SeverConfig.LIMB_LIFETIME.get()){discard();return;}
            Vec3 before=position();RigidBody.tick(this);BloodTrails.corpse(this,before);if(!corpse || corpseCuts>0)bleed();return;
        }
        if(corpse){
            if(age>=SeverConfig.LIMB_LIFETIME.get()){discard();return;}
            Vec3 velocity=getDeltaMovement();if(!isNoGravity())velocity=velocity.add(0,-.04,0);
            move(MoverType.SELF,velocity);setDeltaMovement(onGround()?Vec3.ZERO:new Vec3(0,velocity.y*.98,0));return;
        }
        {
            var nearby=level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,getBoundingBox().inflate(1.2));
            var present=new HashSet<UUID>();
            for(var player:nearby){present.add(player.getUUID());interactWithPlayer(player);}
            previousPlayerPositions.keySet().retainAll(present);
            Vec3 velocity=getDeltaMovement();
            if(!isNoGravity())velocity=velocity.add(0,isInWater()?.015:-.04,0);
            move(MoverType.SELF,velocity);
            double vx=velocity.x,vy=velocity.y,vz=velocity.z;
            if(horizontalCollision){
                Vec3 actual=getDeltaMovement();
                if(Math.abs(actual.x)<1.0E-7 && Math.abs(vx)>1.0E-7)vx=-vx*.28;
                if(Math.abs(actual.z)<1.0E-7 && Math.abs(vz)>1.0E-7)vz=-vz*.28;
                spinYaw=-spinYaw*.6F;
            }
            if(onGround()){
                vy=Math.abs(vy)>.12?-vy*.22:0;
                vx*=.76;vz*=.76;spinYaw*=.76F;spinPitch*=.76F;
            }else{vx*=.985;vz*=.985;spinYaw*=.995F;spinPitch*=.995F;}
            if(isInWater()){vx*=.8;vy*=.8;vz*=.8;spinPitch*=.8F;spinYaw*=.8F;}
            if(vx*vx+vz*vz<.000004 && onGround()){vx=0;vz=0;}
            setDeltaMovement(vx,vy,vz);
            setYRot(getYRot()+spinYaw);setXRot(getXRot()+spinPitch);
            if(age>=SeverConfig.LIMB_LIFETIME.get()){discard();return;}
            bleed();
        }
    }
    private void bleed(){
            if(isBleeding() && age%4==0 && sourceUuid!=null) {
                LivingEntity owner=sourceUuid!=null && ((ServerLevel)level()).getEntity(sourceUuid) instanceof LivingEntity e?e:bloodOwner;
                if(owner==null){Entity preview=EntityType.byString(sourceType.toString()).map(t->t.create(level())).orElse(null);if(preview instanceof LivingEntity living)owner=bloodOwner=living;}
                if(owner==null && sourceType.equals(new ResourceLocation("minecraft","player")) && level() instanceof ServerLevel server)owner=bloodOwner=new net.minecraft.server.level.ServerPlayer(server.getServer(),server,new com.mojang.authlib.GameProfile(sourceUuid==null?new UUID(0,0):sourceUuid,"CorpseBlood"));
                if(owner!=null) Blood.bleed((ServerLevel)level(),owner,position().add(0,pivotHeight,0).add(rotated(cutOffset,1)),rotated(normal,1),age-bleedFromAge,age,true);
            }
    }
    public boolean isBleeding(){return age-bleedFromAge<SeverConfig.BLEED_TICKS.get();}
    @Override public boolean isPickable(){return !isRemoved();}
    @Override public boolean isAttackable(){return !isRemoved();}
    void bulletEntryBlood(Vec3 point, Vec3 normal) {
        if (bloodOwner != null) Blood.spray((ServerLevel) level(), bloodOwner,
                point.add(normal.scale(.025)), normal, 5, .24);
    }

    void bulletBlood(Vec3 point, Vec3 normal) {
        if (bloodOwner == null) {
            var source = EntityType.byString(sourceType.toString()).map(type -> type.create(level())).orElse(null);
            if (source instanceof LivingEntity living) bloodOwner = living;
        }
        if (bloodOwner != null) Blood.bulletBurst((ServerLevel) level(), bloodOwner, point, normal);
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource damage,float amount){
        var bullet = damage.getDirectEntity();
        if (BulletImpacts.isBullet(bullet)) {
            return amount > 0 && BulletImpacts.corpseImpact(this, bullet, bullet.position(),
                    bullet.position().add(bullet.getDeltaMovement()));
        }
        var player=AttackContact.owner(damage);if(isRemoved() || amount<=0 || player==null)return false;
        return level().isClientSide || CorpseCuts.attack(this,player,false,damage);
    }
    /** Sample actual player displacement: server player velocity may be zero. */
    public void interactWithPlayer(net.minecraft.world.entity.player.Player player){
        Vec3 old=previousPlayerPositions.put(player.getUUID(),player.position());
        if(old==null || player.isSpectator() || !player.isAlive() || !player.getBoundingBox().intersects(getBoundingBox().inflate(.18,.05,.18)))return;
        Vec3 movement=player.position().subtract(old).multiply(1,0,1);
        // Teleports are not physical kicks.
        if(movement.lengthSqr()<1.0E-6 || movement.lengthSqr()>1)return;
        Vec3 away=position().subtract(player.position()).multiply(1,0,1);
        if(away.lengthSqr()<.0001)away=movement;
        away=away.normalize();double closing=movement.dot(away);
        if(closing<=.0001)return;
        if(!bodyPoints.isEmpty()){RigidBody.push(this,player,movement,away,closing);return;}
        Vec3 impulse=away.scale(closing*.85).add(movement.scale(.35));
        Vec3 result=getDeltaMovement().add(impulse.x,onGround()?.035:0,impulse.z);
        double speed=Math.sqrt(result.x*result.x+result.z*result.z);
        if(speed>.65)result=new Vec3(result.x*.65/speed,result.y,result.z*.65/speed);
        setDeltaMovement(result);
        spinYaw+=(float)(impulse.x*80+impulse.z*45);
        spinPitch+=(float)(impulse.length()*75);
        spinYaw=net.minecraft.util.Mth.clamp(spinYaw,-24,24);spinPitch=net.minecraft.util.Mth.clamp(spinPitch,-24,24);
        hurtMarked=true;
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport){
        targetX=x;targetY=y;targetZ=z;targetYaw=yaw;targetPitch=pitch;
        interpolationSteps=teleport?1:Math.max(1,Math.min(steps,5));
    }
    public Vec3 rotated(Vec3 v,float partial) {
        float yaw=(float)Math.toRadians(net.minecraft.util.Mth.rotLerp(partial,yRotO,getYRot()));
        float pitch=(float)Math.toRadians(net.minecraft.util.Mth.rotLerp(partial,xRotO,getXRot()));
        org.joml.Vector3f out=new org.joml.Vector3f((float)v.x,(float)v.y,(float)v.z)
            .rotateZ((float)Math.toRadians(rollAt(partial))).rotateX(pitch).rotateY(yaw);
        return new Vec3(out.x,out.y,out.z);
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    private static void vec(CompoundTag t,String key,Vec3 v){var a=new ListTag();a.add(DoubleTag.valueOf(v.x));a.add(DoubleTag.valueOf(v.y));a.add(DoubleTag.valueOf(v.z));t.put(key,a);}
    private static Vec3 vec(CompoundTag t,String key){var a=t.getList(key,Tag.TAG_DOUBLE);return a.size()==3?new Vec3(a.getDouble(0),a.getDouble(1),a.getDouble(2)):Vec3.ZERO;}
    @Override protected void addAdditionalSaveData(CompoundTag t){
        t.putBoolean("ConnectionsChecked",connectionsChecked);t.putInt("ConnectionVersion",2);
        t.put("BloodStains",stains.copy());
        t.putInt("CorpseCuts",corpseCuts);t.putInt("BleedFromAge",bleedFromAge);t.putLong("LastCorpseHit",lastCorpseHit);if(corpseKey!=null)t.putUUID("CorpseKey",corpseKey);
        t.putBoolean("ManualCutCap",manualCutCap);
        var points=new ListTag();for(var point:bodyPoints){var item=new CompoundTag();vec(item,"P",point);points.add(item);}t.put("BodyPoints",points);t.putDouble("BodyMass",bodyMass);t.putDouble("BodyInertia",bodyInertia);vec(t,"AngularVelocity",angularVelocity);t.putFloat("Roll",roll());
        t.putInt("SegmentMask",segmentMask);t.putInt("MaterialMask",materialMask);t.putBoolean("Corpse",corpse);var caps=new ListTag();for(var cap:corpseCaps){var tag=new CompoundTag();vec(tag,"Center",cap.center());vec(tag,"U",cap.u());vec(tag,"V",cap.v());vec(tag,"Normal",cap.normal());caps.add(tag);}t.put("CorpseCaps",caps);
        if(slice!=null)t.put("WeaponSlice",slice.save());
        if(fragment!=null)t.put("Fragment",fragment.save());t.put("PriorSlices",priorSlices.copy());t.putInt("SourceMissing",sourceMissing);
        t.putBoolean("FragmentPositive",fragmentPositive);
        t.putFloat("FragmentSize",fragmentSize);
        var equipment=new CompoundTag();
        armor.forEach((slot,stack)->{if(!stack.isEmpty())equipment.put(slot.getName(),stack.save(new CompoundTag()));});
        t.put("Armor",equipment);
        t.putInt("Limb",limb.ordinal());t.putString("SourceType",sourceType.toString());if(sourceUuid!=null)t.putUUID("Source",sourceUuid);
        t.putBoolean("Baby",baby);t.putInt("Age",age);vec(t,"Cut",cutOffset);vec(t,"Normal",normal);vec(t,"CutU",cutU);vec(t,"CutV",cutV);
        t.putDouble("PivotHeight",pivotHeight);t.putFloat("SpinYaw",spinYaw);t.putFloat("SpinPitch",spinPitch);
        t.putBoolean("VanillaFallback",vanillaFallback);
        vec(t,"FallbackOffset",fallbackSourceOffset);t.putFloat("FallbackYaw",fallbackYaw);t.putDouble("FallbackDrop",fallbackBodyDrop);
        ListTag matrices=new ListTag();
        for(var m:frozen){ListTag a=new ListTag();for(float f:m.toList())a.add(FloatTag.valueOf(f));matrices.add(a);}t.put("Matrices",matrices);
    }
    @Override protected void readAdditionalSaveData(CompoundTag t){
        connectionsChecked=t.getBoolean("ConnectionsChecked") && t.getInt("ConnectionVersion")>=2;
        stains=t.getCompound("BloodStains").copy();
        corpseCuts=Math.max(0,Math.min(64,t.getInt("CorpseCuts")));bleedFromAge=t.getInt("BleedFromAge");lastCorpseHit=t.contains("LastCorpseHit")?t.getLong("LastCorpseHit"):-100;corpseKey=t.hasUUID("CorpseKey")?t.getUUID("CorpseKey"):getUUID();
        manualCutCap=t.getBoolean("ManualCutCap");
        bodyPoints.clear();var points=t.getList("BodyPoints",Tag.TAG_COMPOUND);for(int i=0;i<Math.min(96,points.size());i++){var p=vec(points.getCompound(i),"P");if(Double.isFinite(p.lengthSqr()) && p.lengthSqr()<256)bodyPoints.add(p);}bodyMass=Math.max(.15,t.getDouble("BodyMass"));bodyInertia=Math.max(.008,t.getDouble("BodyInertia"));angularVelocity=vec(t,"AngularVelocity");roll(t.getFloat("Roll"));previousRoll=roll();
        segmentMask=t.contains("SegmentMask")?t.getInt("SegmentMask")&BodySegments.ALL:BodySegments.ALL;materialMask=t.contains("MaterialMask")?t.getInt("MaterialMask")&63:63;corpse=t.getBoolean("Corpse");corpseCaps.clear();var caps=t.getList("CorpseCaps",Tag.TAG_COMPOUND);for(int i=0;i<Math.min(32,caps.size());i++){var tag=caps.getCompound(i);corpseCaps.add(new CutGeometry.Frame(vec(tag,"Center"),vec(tag,"U"),vec(tag,"V"),vec(tag,"Normal")));}
        slice=WeaponSlice.read(t.getCompound("WeaponSlice"));
        fragment=null;if(t.contains("Fragment",Tag.TAG_COMPOUND)){var wrapper=new CompoundTag();var ops=new ListTag();ops.add(t.getCompound("Fragment"));wrapper.put("Operations",ops);var parsed=CutHistory.read(wrapper);if(!parsed.isEmpty())fragment=parsed.get(0);}
        priorSlices=t.getCompound("PriorSlices").copy();sourceMissing=t.getInt("SourceMissing")&63;
        fragmentPositive=!t.contains("FragmentPositive") || t.getBoolean("FragmentPositive");
        fragmentSize=t.contains("FragmentSize")?net.minecraft.util.Mth.clamp(t.getFloat("FragmentSize"),.1F,3F):.3F;
        armor.clear();var equipment=t.getCompound("Armor");
        for(EquipmentSlot slot:EquipmentSlot.values())if(slot.getType()==EquipmentSlot.Type.ARMOR && equipment.contains(slot.getName(),Tag.TAG_COMPOUND))
            armor.put(slot,net.minecraft.world.item.ItemStack.of(equipment.getCompound(slot.getName())));
        limb=Limb.values()[Math.max(0,Math.min(Limb.values().length-1,t.getInt("Limb")))];
        var id=ResourceLocation.tryParse(t.getString("SourceType"));if(id!=null)sourceType=id;
        sourceUuid=t.hasUUID("Source")?t.getUUID("Source"):null;baby=t.getBoolean("Baby");age=t.getInt("Age");
        pivotHeight=t.getDouble("PivotHeight");spinYaw=t.getFloat("SpinYaw");spinPitch=t.getFloat("SpinPitch");
        vanillaFallback=t.getBoolean("VanillaFallback");
        fallbackSourceOffset=vec(t,"FallbackOffset");fallbackYaw=t.getFloat("FallbackYaw");fallbackBodyDrop=t.getDouble("FallbackDrop");
        cutOffset=vec(t,"Cut");normal=vec(t,"Normal");var a=t.getList("Matrices",Tag.TAG_LIST);
        if(t.contains("CutU"))cutU=vec(t,"CutU");if(t.contains("CutV"))cutV=vec(t,"CutV");
        frozen=new OpenMatrix4f[Math.min(256,a.size())];
        for(int i=0;i<frozen.length;i++){var row=(ListTag)a.get(i);float[] f=new float[16];for(int j=0;j<16 && j<row.size();j++)f[j]=row.getFloat(j);frozen[i]=new OpenMatrix4f().load(FloatBuffer.wrap(f));}
        refreshDimensions();
        if(!bodyPoints.isEmpty())setBoundingBox(RigidBody.bounds(this));
    }
    @Override public void writeSpawnData(FriendlyByteBuf b){CompoundTag t=new CompoundTag();addAdditionalSaveData(t);b.writeNbt(t);}
    @Override public void readSpawnData(FriendlyByteBuf b){var t=b.readNbt();if(t!=null)readAdditionalSaveData(t);}
}

