package dev.bloodysever;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {
    private static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(new ResourceLocation(BloodySever.ID,"main"),()->"19","19"::equals,"19"::equals);
    public static void init() {
        CHANNEL.messageBuilder(State.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        ConfigPackets.register(CHANNEL);
        EffectPackets.register(CHANNEL);
    }
    public static void effect(ServerPlayer player,Object effect){CHANNEL.send(PacketDistributor.PLAYER.with(()->player),effect);}
    private static State state(LivingEntity e){return new State(e.getId(),e.getUUID(),Wounds.mask(e),Wounds.data(e).getCompound("Slices").copy());}
    public static void sync(LivingEntity e) { CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(()->e),state(e)); }
    public static void syncTo(LivingEntity e,ServerPlayer p) { CHANNEL.send(PacketDistributor.PLAYER.with(()->p),state(e)); }
    public record State(int id,java.util.UUID uuid,int mask,net.minecraft.nbt.CompoundTag slices) {
        public State(int id,java.util.UUID uuid,int mask){this(id,uuid,mask,new net.minecraft.nbt.CompoundTag());}
        static void encode(State s,FriendlyByteBuf b) { b.writeVarInt(s.id);b.writeUUID(s.uuid);b.writeVarInt(s.mask);b.writeNbt(s.slices); }
        static State decode(FriendlyByteBuf b) {int id=b.readVarInt();var uuid=b.readUUID();int mask=b.readVarInt()&63;var tag=b.readNbt();return new State(id,uuid,mask,tag==null?new net.minecraft.nbt.CompoundTag():tag); }
        static void handle(State s,Supplier<NetworkEvent.Context> ctx) {
            // This packet is registered PLAY_TO_CLIENT only; the client class is
            // resolved only when handling it, keeping dedicated servers clean.
            dev.bloodysever.client.ClientState.receive(s);
            ctx.get().setPacketHandled(true);
        }
    }
}



