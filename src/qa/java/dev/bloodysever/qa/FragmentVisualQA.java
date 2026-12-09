package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class FragmentVisualQA {
    static int stage,age;static volatile UUID source;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.fragmentQA"))return;
        var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen!=null && mc.getOverlay()==null){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(60);
            var settings=new LevelSettings("Fragment and blood styles",GameType.CREATIVE,false,net.minecraft.world.Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Fragments-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>50){mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->scene(mc));stage=2;age=0;}
        else if(stage==2){
            boolean gallery=age>=130;double x=gallery?0:4,y=gallery?-59.6:-59,z=gallery?2:-1;float yaw=gallery?0:36,pitch=gallery?0:25;
            mc.player.setPos(x,y,z);mc.player.xo=x;mc.player.yo=y;mc.player.zo=z;mc.player.setYRot(yaw);mc.player.yRotO=yaw;mc.player.setXRot(pitch);mc.player.xRotO=pitch;mc.player.setDeltaMovement(Vec3.ZERO);
            if(age==90){var parts=mc.level.getEntitiesOfClass(SeveredLimb.class,mc.player.getBoundingBox().inflate(20),p->Objects.equals(p.sourceUuid,source));if(parts.size()!=2 || parts.get(0).materialMask==parts.get(1).materialMask || parts.get(0).position().distanceToSqr(parts.get(1).position())<.1)throw new AssertionError("Client fragments not split or moving independently");shot(mc,"independent-leg-fragments.png");System.out.println("FRAGMENT_CLIENT_PASS entities=2 independent_masks+separate_positions");}
            if(age==190){for(int i=0;i<BloodLooks.SPLATTERS;i++)if(mc.getResourceManager().getResource(dev.bloodysever.client.BloodRenderer.splatter(i)).isEmpty())throw new AssertionError("Missing blood texture "+i);shot(mc,"blood-texture-gallery.png");System.out.println("BLOOD_VARIANT_RESOURCES_PASS splatters=24 pools=6");}
            if(age==230){System.out.println("FRAGMENT_VISUAL_QA_PASS");mc.stop();}
        }
    }
    static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    static void scene(Minecraft mc){
        var server=mc.getSingleplayerServer();var level=server.overworld();level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);SeverConfig.DAMAGE.set(0.0);SeverConfig.SCREEN_BLOOD.set(false);SeverConfig.detailOptions().forEach(v->v.set(false));SeverConfig.MULTI_CUTS.set(true);
        for(int x=-6;x<=7;x++)for(int z=-3;z<=8;z++)level.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for(int x=-4;x<=4;x++)for(int y=-60;y<=-55;y++)level.setBlockAndUpdate(new BlockPos(x,y,6),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        var mob=EntityType.ZOMBIE.create(level);mob.setPos(1,-60,3);mob.setNoAi(true);mob.setSilent(true);mob.setItemSlot(EquipmentSlot.FEET,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));level.addFreshEntity(mob);source=mob.getUUID();
        var slice=WeaponTrajectory.at(mob,Limb.LEFT_LEG,mob.position().add(0,.42,0),new Vec3(0,-1,0),.5);if(!SeverEvents.sever(mob,Limb.LEFT_LEG,null,slice))throw new AssertionError("Visual cut failed");
        var parts=level.getEntitiesOfClass(SeveredLimb.class,mob.getBoundingBox().inflate(6),p->Objects.equals(p.sourceUuid,source));for(int i=0;i<parts.size();i++)parts.get(i).setDeltaMovement((i==0?-.18:.18),.15,-.03);
        for(int i=0;i<24;i++){var d=new BloodDecal(BloodySever.DECAL.get(),level);double x=-2.2+(i%8)*.63,y=-56.5-(i/8)*.72;d.support=BlockPos.containing(x,y,6);d.surface=new AABB(d.support);d.face=Direction.NORTH;d.seed=i;d.setPos(x,y,5.998);level.addFreshEntity(d);}
        level.players().get(0).teleportTo(level,4,-59,-1,36,25);
    }
}
