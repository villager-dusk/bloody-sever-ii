package dev.bloodysever;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.network.NetworkHooks;
/** Ballistic liquid: gravity, surface collision and transfer into persistent surface blood. */
public final class BloodDrop extends Entity implements IEntityAdditionalSpawnData {
    private static final int DEFAULT_MIST_TICKS=SeverConfig.BURST_MIST_LIFETIME.getDefault();
    private static final int BURST_MIST_FLAG=1<<24; // The upper byte of the packed spawn color was unused.
    private static final int BURST_STREAK_FLAG=1<<25;
    private static final int MIST_LIFETIME_SHIFT=26;
    public boolean burstMist,burstStreak;
    public int mistLifetimeTicks=DEFAULT_MIST_TICKS;
    private UUID owner;public int age,red=150,green=4,blue=12;public float volume=.02F;public Vec3 previousPosition=Vec3.ZERO;
    public BloodDrop(EntityType<? extends BloodDrop> type,Level level){super(type,level);}
    public BloodDrop(EntityType<? extends BloodDrop> type,LivingEntity owner,Level level){this(type,level);setOwner(owner);}
    public void setOwner(LivingEntity entity){owner=entity==null?null:entity.getUUID();}
    public LivingEntity getOwner(){return level() instanceof ServerLevel server && owner!=null && server.getEntity(owner) instanceof LivingEntity e?e:null;}
    // The physical box is tiny; vanilla's size-scaled range would hide drops beyond 1.92 blocks.
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<64*64;}
    @Override protected void defineSynchedData(){}
    @Override public void tick(){super.tick();previousPosition=position();age++;
        double drag=burstMist?.79:.985, gravity=burstMist?.007:.035;
        if(level().isClientSide){setPos(position().add(getDeltaMovement()));setDeltaMovement(getDeltaMovement().scale(drag).add(0,-gravity,0));return;}
        BloodEffects.waterTick(this);if(getPersistentData().getBoolean("BloodySeverWater")){discard();return;}
        if(age>(burstMist?mistLifetimeTicks:100) || getY()<level().getMinBuildHeight()-4){discard();return;}
        var end=position().add(getDeltaMovement());var wall=level().clip(new ClipContext(position(),end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        Vec3 contact=wall.getType()==HitResult.Type.MISS?end:wall.getLocation();
        BlockHitResult water=null;
        if(SeverConfig.WATER_BLOOD.get()){
            var hit=level().clip(new ClipContext(position(),contact,ClipContext.Block.COLLIDER,ClipContext.Fluid.WATER,this));
            if(hit.getType()!=HitResult.Type.MISS && level().getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER)){
                water=hit;
                contact=hit.getLocation();
            }
        }
        BloodStains.droplet(this,contact);
        if(getPersistentData().getBoolean("BloodySeverEntityHit")){discard();return;}
        if(water!=null){BloodEffects.dissolve(this,water.getBlockPos());discard();return;}
        if(wall.getType()!=HitResult.Type.MISS){BloodDecal.impact((ServerLevel)level(),wall,volume,getDeltaMovement(),getOwner());discard();return;}
        setPos(end);setDeltaMovement(getDeltaMovement().scale(drag).add(0,-gravity,0));
    }
    @Override protected void readAdditionalSaveData(CompoundTag t){age=t.getInt("Age");volume=t.getFloat("Volume");burstMist=t.getBoolean("BurstMist");burstStreak=t.getBoolean("BurstStreak");mistLifetimeTicks=mistLifetime(t.getInt("MistTicks"));if(t.hasUUID("Owner"))owner=t.getUUID("Owner");}
    @Override protected void addAdditionalSaveData(CompoundTag t){t.putInt("Age",age);t.putFloat("Volume",volume);if(burstMist){t.putBoolean("BurstMist",true);t.putInt("MistTicks",mistLifetimeTicks);}if(burstStreak)t.putBoolean("BurstStreak",true);if(owner!=null)t.putUUID("Owner",owner);}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    // The top six bits carry the lifetime without changing the spawn packet layout.
    @Override public void writeSpawnData(FriendlyByteBuf b){b.writeFloat(volume);b.writeInt(age);b.writeInt((burstMist?BURST_MIST_FLAG|(mistLifetimeTicks<<MIST_LIFETIME_SHIFT):0)|(burstStreak?BURST_STREAK_FLAG:0)|(red<<16)|(green<<8)|blue);}
    @Override public void readSpawnData(FriendlyByteBuf b){volume=b.readFloat();age=b.readInt();int c=b.readInt();burstMist=(c&BURST_MIST_FLAG)!=0;burstStreak=(c&BURST_STREAK_FLAG)!=0;mistLifetimeTicks=mistLifetime(c>>>MIST_LIFETIME_SHIFT);red=c>>16&255;green=c>>8&255;blue=c&255;}
    private static int mistLifetime(int ticks){return ticks>=1 && ticks<=60?ticks:DEFAULT_MIST_TICKS;}
}
