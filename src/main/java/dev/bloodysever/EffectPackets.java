package dev.bloodysever;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public final class EffectPackets {
    public record Splatter(Vec3 origin,float strength,int color,long seed){}
    public record WaterCloud(BlockPos origin,int age,int remaining,int color,float amount){}
    public record Impact(Vec3 origin,int attacker,boolean shake,boolean hitStop,long seed){}
    public record Stains(int id,java.util.UUID uuid,net.minecraft.nbt.CompoundTag data){}
    public static void register(SimpleChannel channel){
        channel.messageBuilder(Stains.class,7,NetworkDirection.PLAY_TO_CLIENT).encoder((p,b)->{b.writeVarInt(p.id);b.writeUUID(p.uuid);b.writeNbt(p.data);}).decoder(b->{int id=b.readVarInt();var uuid=b.readUUID();var tag=b.readNbt();return new Stains(id,uuid,tag==null?new net.minecraft.nbt.CompoundTag():tag);}).consumerMainThread((p,c)->{dev.bloodysever.client.StainRenderer.receive(p);c.get().setPacketHandled(true);}).add();
        channel.messageBuilder(Impact.class,6,NetworkDirection.PLAY_TO_CLIENT).encoder((p,b)->{b.writeDouble(p.origin.x);b.writeDouble(p.origin.y);b.writeDouble(p.origin.z);b.writeVarInt(p.attacker);b.writeBoolean(p.shake);b.writeBoolean(p.hitStop);b.writeLong(p.seed);}).decoder(b->new Impact(new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readVarInt(),b.readBoolean(),b.readBoolean(),b.readLong())).consumerMainThread((p,c)->{dev.bloodysever.client.CutCamera.receive(p);c.get().setPacketHandled(true);}).add();
        channel.messageBuilder(Splatter.class,4,NetworkDirection.PLAY_TO_CLIENT).encoder((p,b)->{b.writeDouble(p.origin.x);b.writeDouble(p.origin.y);b.writeDouble(p.origin.z);b.writeFloat(p.strength);b.writeInt(p.color);b.writeLong(p.seed);}).decoder(b->new Splatter(new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readFloat(),b.readInt(),b.readLong())).consumerMainThread((p,c)->{dev.bloodysever.client.ScreenBlood.receive(p);c.get().setPacketHandled(true);}).add();
        channel.messageBuilder(WaterCloud.class,5,NetworkDirection.PLAY_TO_CLIENT).encoder((p,b)->{b.writeBlockPos(p.origin);b.writeVarInt(p.age);b.writeVarInt(p.remaining);b.writeInt(p.color);b.writeFloat(p.amount);}).decoder(b->new WaterCloud(b.readBlockPos(),b.readVarInt(),b.readVarInt(),b.readInt(),b.readFloat())).consumerMainThread((p,c)->{dev.bloodysever.client.BloodWater.receive(p);c.get().setPacketHandled(true);}).add();
    }
}
