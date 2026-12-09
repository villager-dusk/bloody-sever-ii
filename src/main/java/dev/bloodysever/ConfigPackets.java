package dev.bloodysever;

import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ConfigPackets {
    private static SimpleChannel channel;
    public static void register(SimpleChannel network){
        channel=network;
        network.messageBuilder(Request.class,1,NetworkDirection.PLAY_TO_SERVER).encoder((message,buffer)->{}).decoder(buffer->new Request()).consumerMainThread(Request::handle).add();
        network.messageBuilder(Snapshot.class,2,NetworkDirection.PLAY_TO_CLIENT).encoder(Snapshot::encode).decoder(Snapshot::decode).consumerMainThread(Snapshot::handle).add();
        network.messageBuilder(Update.class,3,NetworkDirection.PLAY_TO_SERVER).encoder((message,buffer)->buffer.writeNbt(message.values)).decoder(buffer->new Update(buffer.readNbt())).consumerMainThread(Update::handle).add();
    }
    public static boolean canEdit(ServerPlayer player){return player!=null && player.hasPermissions(2);}
    public static boolean apply(ServerPlayer player,CompoundTag tag){var values=ConfigValues.parse(tag);if(!canEdit(player) || values==null)return false;values.apply();return true;}
    public static void request(){channel.sendToServer(new Request());}
    public static void update(ConfigValues values){channel.sendToServer(new Update(values.tag()));}
    private static void reply(ServerPlayer player,String message){channel.send(PacketDistributor.PLAYER.with(()->player),new Snapshot(ConfigValues.current().tag(),canEdit(player),message));}
    public record Request(){static void handle(Request message,Supplier<NetworkEvent.Context> context){var sender=context.get().getSender();if(sender!=null)reply(sender,canEdit(sender)?"ready":"readonly");context.get().setPacketHandled(true);}}
    public record Update(CompoundTag values){
        static void handle(Update message,Supplier<NetworkEvent.Context> context){
            var sender=context.get().getSender();if(sender!=null){String result;
                if(!canEdit(sender))result="readonly";
                else if(ConfigValues.parse(message.values)==null)result="invalid";
                else{try{apply(sender,message.values);result="saved";}catch(RuntimeException ex){com.mojang.logging.LogUtils.getLogger().error("Could not save Bloody Sever configuration",ex);result="failed";}}
                reply(sender,result);
                if(result.equals("saved"))for(var player:sender.serverLevel().getServer().getPlayerList().getPlayers())if(player!=sender)reply(player,"ready");
            }context.get().setPacketHandled(true);
        }
    }
    public record Snapshot(CompoundTag values,boolean editable,String message){
        static void encode(Snapshot message,FriendlyByteBuf buffer){buffer.writeNbt(message.values);buffer.writeBoolean(message.editable);buffer.writeUtf(message.message,32);}
        static Snapshot decode(FriendlyByteBuf buffer){return new Snapshot(buffer.readNbt(),buffer.readBoolean(),buffer.readUtf(32));}
        static void handle(Snapshot message,Supplier<NetworkEvent.Context> context){var values=ConfigValues.parse(message.values);if(values!=null){values.applyRuntime();dev.bloodysever.client.BloodWater.refreshColors();}dev.bloodysever.client.SeverConfigScreen.receive(message);context.get().setPacketHandled(true);}
    }
}
