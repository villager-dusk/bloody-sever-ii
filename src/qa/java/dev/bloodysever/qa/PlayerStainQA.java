package dev.bloodysever.qa;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
/** Real integrated player, independent ballistic droplet, real packet and both player renderers. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class PlayerStainQA {
    static int stage,age;static boolean filter;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.playerStainQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            mc.options.renderDistance().set(4);mc.options.simulationDistance().set(5);mc.options.framerateLimit().set(60);
            var settings=new net.minecraft.world.level.LevelSettings("Player blood QA",net.minecraft.world.level.GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("PlayerBlood-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && mc.level!=null && age>60){
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);mc.options.hideGui=true;
            ((yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch)Bones.patch(mc.player)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.VANILLA,true);
            mc.getSingleplayerServer().execute(()->{var level=mc.getSingleplayerServer().overworld();level.setDayTime(6000);level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,mc.getSingleplayerServer());SeverConfig.ENTITY_BLOOD.set(true);
                var p=level.players().get(0);p.teleportTo(level,0,-60,0,0,8);((yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(p)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.VANILLA,true);
                var owner=EntityType.HUSK.create(level);owner.setPos(8,-60,0);owner.setNoAi(true);level.addFreshEntity(owner);
                var blood=new dev.bloodysever.BloodDrop(dev.bloodysever.BloodySever.DROP.get(),owner,level);blood.setPos(p.position().add(0,1.1,1));blood.previousPosition=blood.position();blood.setDeltaMovement(0,0,-.32);blood.tickCount=Math.floorMod(-blood.getId()-1,4);level.addFreshEntity(blood);
            });stage=2;age=0;
        }else if(stage==2 && age>60){check(mc,"vanilla");shot(mc,"player-blood-vanilla.png");((yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch)Bones.patch(mc.player)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,true);stage=3;age=0;
        }else if(stage==3 && age>40){check(mc,"epicfight");shot(mc,"player-blood-epicfight.png");mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE)));stage=4;age=0;
        }else if(stage==4 && age>30){check(mc,"epicfight");shot(mc,"player-blood-epicfight-armor.png");((yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch)Bones.patch(mc.player)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.VANILLA,true);stage=5;age=0;
        }else if(stage==5 && age>30){check(mc,"vanilla");shot(mc,"player-blood-vanilla-armor.png");System.out.println("PLAYER_BLOOD_QA_PASS droplet=real sync=self render=vanilla+epicfight armor=both");stage=6;age=0;
        }else if(stage==6 && age>20){mc.stop();}
    }
    static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    @SuppressWarnings({"unchecked","rawtypes"}) static void check(Minecraft mc,String mode){
        var spots=BloodStains.read(BloodStains.data(mc.player));if(spots.isEmpty())throw new AssertionError("Real blood failed to reach player or sync to client");
        var patch=Bones.patch(mc.player);if(patch.overrideRender()!=mode.equals("epicfight"))throw new AssertionError("Wrong player rendering mode "+mode);
        var counts=new java.util.HashMap<RenderType,Count>();MultiBufferSource buffers=t->counts.computeIfAbsent(t,k->new Count());var renderer=mc.getEntityRenderDispatcher().getRenderer(mc.player);renderer.render(mc.player,0,1,new PoseStack(),buffers,0xF000F0);
        int vertices=counts.entrySet().stream().filter(e->e.getKey().toString().contains("textures/blood/splatter_")).mapToInt(e->e.getValue().vertices).sum();if(vertices<3)throw new AssertionError("Player has stain data but no visible blood geometry in "+mode);System.out.println("PLAYER_BLOOD_RENDER_PASS "+mode+" stains="+spots.size()+" vertices="+vertices);
    }
    static final class Count implements VertexConsumer {
        int vertices;public VertexConsumer vertex(double x,double y,double z){return this;}public VertexConsumer color(int r,int g,int b,int a){return this;}public VertexConsumer uv(float u,float v){return this;}public VertexConsumer overlayCoords(int u,int v){return this;}public VertexConsumer uv2(int u,int v){return this;}public VertexConsumer normal(float x,float y,float z){return this;}public void endVertex(){vertices++;}public void defaultColor(int r,int g,int b,int a){}public void unsetDefaultColor(){}
    }
}
