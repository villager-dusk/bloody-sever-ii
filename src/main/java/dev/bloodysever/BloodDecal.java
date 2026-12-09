package dev.bloodysever;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
/** Surface-bound volume with bounded merging, drying, rain washing and gravity-fed drips. */
public final class BloodDecal extends Entity implements IEntityAdditionalSpawnData {
    private static final EntityDataAccessor<Float> VOLUME=SynchedEntityData.defineId(BloodDecal.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FRESH=SynchedEntityData.defineId(BloodDecal.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> SHAPE=SynchedEntityData.defineId(BloodDecal.class,EntityDataSerializers.COMPOUND_TAG);
    private static final Map<ServerLevel,ArrayDeque<BloodDecal>> ACTIVE=new WeakHashMap<>();
    public BlockPos support=BlockPos.ZERO;public Direction face=Direction.UP;public AABB surface=new AABB(0,0,0,1,1,1);public int age,seed;private int drips;private boolean registered;
    public BloodDecal(EntityType<? extends BloodDecal> type,Level level){super(type,level);}
    @Override protected void defineSynchedData(){entityData.define(VOLUME,.02F);entityData.define(FRESH,0);entityData.define(SHAPE,new CompoundTag());}
    public Vec3 tangent(){var s=entityData.get(SHAPE);return new Vec3(s.getDouble("X"),s.getDouble("Y"),s.getDouble("Z"));}
    public double stretch(){return Math.max(1,entityData.get(SHAPE).getFloat("Stretch"));}
    public int kind(){return entityData.get(SHAPE).getInt("Kind");}
    public void shape(Vec3 direction,double stretch,int kind){var s=new CompoundTag();s.putDouble("X",direction.x);s.putDouble("Y",direction.y);s.putDouble("Z",direction.z);s.putFloat("Stretch",(float)Math.max(1,Math.min(3,stretch)));s.putInt("Kind",kind);entityData.set(SHAPE,s);}
    public float take(float amount){float moved=Math.min(volume(),Math.max(0,amount));entityData.set(VOLUME,volume()-moved);return moved;}
    public float volume(){return entityData.get(VOLUME);}public int freshAge(){return Math.max(0,age-entityData.get(FRESH));}
    public double radius(){return Math.min(.58,.06+Math.sqrt(Math.max(.001,volume()))*.7)*Math.min(1,.65+age/80.0);}
    public double flow(){
        if(!face.getAxis().isHorizontal())return 0;
        if(!SeverConfig.WALL_FLOW.get() && !SeverConfig.EDGE_FLOW.get())return Math.min(.65,age*.0025)*Math.min(1,volume()*7);
        double desired=Math.min(1.45,age*.003)*Math.min(1,volume()*7),edge=Math.max(0,getY()-surface.minY);
        Vec3 n=Vec3.atLowerCornerOf(face.getNormal());
        for(double distance=edge+.025;distance<desired;distance+=.06){
            Vec3 tip=position().add(n.scale(.04)).add(0,-distance,0);
            var contact=level().clip(new net.minecraft.world.level.ClipContext(tip,tip.subtract(n.scale(.12)),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
            if(contact.getType()==HitResult.Type.MISS || contact.getDirection()!=face)return Math.max(edge,distance-.06);
        }
        return desired;
    }
    public static void unload(ServerLevel level){ACTIVE.remove(level);}
    public static BloodDecal impact(ServerLevel level,BlockHitResult hit,float amount,double speed,LivingEntity owner){
        return impact(level,hit,amount,Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(-speed),owner);
    }
    public static BloodDecal impact(ServerLevel level,BlockHitResult hit,float amount,Vec3 velocity,LivingEntity owner){
        return impact(level,hit,amount,velocity,owner,true);
    }
    public static BloodDecal mark(ServerLevel level,BlockHitResult hit,float amount,Vec3 direction,int kind){
        var decal=impact(level,hit,amount,direction,null,false);
        if(decal!=null)decal.shape(direction.normalize(),kind==1?2.3:2.8,kind);
        return decal;
    }
    private static BloodDecal impact(ServerLevel level,BlockHitResult hit,float amount,Vec3 velocity,LivingEntity owner,boolean merge){
        if(amount<=0 || SeverConfig.MAX_DECALS.get()==0)return null;Vec3 point=hit.getLocation();Direction normal=hit.getDirection();
        if(merge)for(var old:level.getEntitiesOfClass(BloodDecal.class,new AABB(point,point).inflate(.4)))if(old.kind()==0 && old.support.equals(hit.getBlockPos()) && old.face==normal && old.freshAge()<600 && old.position().distanceToSqr(point)<.045 && old.volume()+amount<=1.5F){old.entityData.set(VOLUME,old.volume()+amount);old.entityData.set(FRESH,old.age);BloodAudio.impact(level,point,amount,velocity.length(),normal==Direction.UP && old.volume()>=.08F);return old;}
        var decal=new BloodDecal(BloodySever.DECAL.get(),level);decal.support=hit.getBlockPos().immutable();decal.face=normal;decal.seed=level.random.nextInt();decal.entityData.set(VOLUME,amount);decal.setPos(point.add(Vec3.atLowerCornerOf(normal.getNormal()).scale(.002)));
        Vec3 n=Vec3.atLowerCornerOf(normal.getNormal()),t=velocity.subtract(n.scale(velocity.dot(n)));
        double incidence=Math.abs(velocity.normalize().dot(n));
        if(SeverConfig.DIRECTIONAL_BLOOD.get())decal.shape(t.lengthSqr()<1E-6?Vec3.ZERO:t.normalize(),1+Math.min(2,t.length()*3)*(1-incidence),0);
        decal.surface=new AABB(decal.support);for(var box:level.getBlockState(decal.support).getCollisionShape(level,decal.support).toAabbs()){var world=box.move(decal.support);if(world.inflate(.004).contains(point)){decal.surface=world;break;}}
        var list=ACTIVE.computeIfAbsent(level,k->new ArrayDeque<>());if(list.size()>=SeverConfig.MAX_DECALS.get())list.removeIf(Entity::isRemoved);while(list.size()>=SeverConfig.MAX_DECALS.get())list.removeFirst().discard();decal.registered=true;if(level.addFreshEntity(decal)){list.add(decal);if(merge)BloodAudio.impact(level,point,amount,velocity.length(),false);}return decal;
    }
    @Override public void tick(){super.tick();age++;if(level().isClientSide)return;
        if(kind()==1 && !SeverConfig.BLOOD_TRAILS.get() || kind()==2 && !SeverConfig.CORPSE_TRAILS.get()){discard();return;}
        if(SeverConfig.MAX_DECALS.get()==0){discard();return;}if(!registered){registered=true;var list=ACTIVE.computeIfAbsent((ServerLevel)level(),k->new ArrayDeque<>());if(list.size()>=SeverConfig.MAX_DECALS.get())list.removeIf(Entity::isRemoved);while(list.size()>=SeverConfig.MAX_DECALS.get())list.removeFirst().discard();list.add(this);}if(level().isRainingAt(blockPosition()))age+=30;
        if(age>=SeverConfig.DECAL_LIFETIME.get() || level().getBlockState(support).getCollisionShape(level(),support).isEmpty() || !level().getFluidState(blockPosition()).isEmpty()){discard();return;}
        if (SeverConfig.EDGE_FLOW.get() && face == Direction.UP && kind() == 0
                && age % 10 == 0 && freshAge() < 400 && volume() > .04F) flowOverEdge((ServerLevel) level());
        boolean detailedFlow=SeverConfig.WALL_FLOW.get() || SeverConfig.EDGE_FLOW.get();
        if(face!=Direction.UP && freshAge()<(detailedFlow?600:160) && volume()>(detailedFlow?.04:.06) && age%40==0 && drips<(detailedFlow?8:2)){
            drips++;float transfer=Math.min(.02F,volume()*.12F);
            Vec3 n=Vec3.atLowerCornerOf(face.getNormal()),tip=position().add(n.scale(.04)).add(0,-flow(),0);
            if(detailedFlow && face.getAxis().isHorizontal() && tip.y<surface.minY){
                var contact=level().clip(new net.minecraft.world.level.ClipContext(tip,tip.subtract(n.scale(.12)),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
                if(contact.getType()!=HitResult.Type.MISS && contact.getDirection()==face){
                    var next=impact((ServerLevel)level(),contact,transfer,new Vec3(0,-.08,0),null);
                    if(next!=null){take(transfer);return;}
                }
            }
            if(SeverConfig.MAX_BLOOD.get()>0){var drop=new BloodDrop(BloodySever.DROP.get(),level());drop.volume=transfer;drop.setPos(tip);drop.setDeltaMovement(0,-.06,0);if(Blood.add((ServerLevel)level(),drop))take(transfer);}
        }
    }
    private void flowOverEdge(ServerLevel level) {
        if (SeverConfig.MAX_DECALS.get() < 2) return;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Vec3 normal = Vec3.atLowerCornerOf(side.getNormal());
            double edge = switch (side) {
                case NORTH -> getZ() - surface.minZ;
                case SOUTH -> surface.maxZ - getZ();
                case WEST -> getX() - surface.minX;
                default -> surface.maxX - getX();
            };
            if (edge < 0 || edge > radius()) continue;
            Vec3 point = new Vec3(getX(), surface.maxY - .018, getZ()).add(normal.scale(edge));
            var hit = level.clip(new net.minecraft.world.level.ClipContext(
                    point.add(normal.scale(.035)), point.subtract(normal.scale(.035)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, this));
            if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != side
                    || !hit.getBlockPos().equals(support)) continue;
            float transfer = Math.min(.04F, volume() * .22F);
            if (impact(level, hit, transfer, new Vec3(0,-.22,0), null) != null) take(transfer);
            return;
        }
    }
    @Override protected void addAdditionalSaveData(CompoundTag t){t.put("Shape",entityData.get(SHAPE).copy());t.putLong("Support",support.asLong());t.putInt("Face",face.get3DDataValue());t.putInt("Age",age);t.putInt("Seed",seed);t.putInt("Drips",drips);t.putFloat("Volume",volume());t.putInt("Fresh",entityData.get(FRESH));double[] v={surface.minX,surface.minY,surface.minZ,surface.maxX,surface.maxY,surface.maxZ};for(int i=0;i<6;i++)t.putDouble("B"+i,v[i]);}
    @Override protected void readAdditionalSaveData(CompoundTag t){entityData.set(SHAPE,t.getCompound("Shape"));support=BlockPos.of(t.getLong("Support"));face=Direction.from3DDataValue(t.getInt("Face"));age=t.getInt("Age");seed=t.getInt("Seed");drips=t.getInt("Drips");entityData.set(VOLUME,t.getFloat("Volume"));entityData.set(FRESH,t.getInt("Fresh"));surface=new AABB(t.getDouble("B0"),t.getDouble("B1"),t.getDouble("B2"),t.getDouble("B3"),t.getDouble("B4"),t.getDouble("B5"));}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public void writeSpawnData(FriendlyByteBuf b){var tag=new CompoundTag();addAdditionalSaveData(tag);b.writeNbt(tag);}
    @Override public void readSpawnData(FriendlyByteBuf b){var tag=b.readNbt();if(tag!=null)readAdditionalSaveData(tag);}
}
