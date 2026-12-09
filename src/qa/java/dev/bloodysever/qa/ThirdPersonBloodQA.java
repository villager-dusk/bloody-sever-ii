package dev.bloodysever.qa;
import dev.bloodysever.*;
import dev.bloodysever.client.BloodRenderer;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class ThirdPersonBloodQA {
    static int stage,age;static net.minecraft.world.entity.monster.Husk owner;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.jetQA"))return;
        var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(60);mc.options.setCameraType(CameraType.FIRST_PERSON);
            var settings=new LevelSettings("Blood camera regression",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("BloodCamera-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.level!=null && mc.player!=null && age>60){
            mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->scene(mc));stage=2;age=0;
        }else if(stage==2){
            if(age%2==0)mc.getSingleplayerServer().execute(()->{if(owner!=null && !owner.isRemoved()){var f=BodySupport.cut(owner,Limb.LEFT_ARM,1,false);Blood.spray(mc.getSingleplayerServer().overworld(),owner,f.center(),f.normal(),3,.45);}});
            if(age==60){check(mc,"first");shot(mc,"jet-first-person.png");mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);}
            if(age==120){check(mc,"third-back");shot(mc,"jet-third-back.png");mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),0,-60,0,180,0));}
            if(age==180){check(mc,"third-front");shot(mc,"jet-third-front.png");System.out.println("THIRD_PERSON_BLOOD_QA_PASS first+back+front range+head_on_geometry");}
            if(age==200)mc.stop();
        }
    }
    static void scene(Minecraft mc){var server=mc.getSingleplayerServer();var level=server.overworld();level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);SeverConfig.WEAPON_CUTS.set(false);SeverConfig.SCREEN_BLOOD.set(false);SeverConfig.DAMAGE.set(0.0);
        for(int x=-5;x<=5;x++)for(int z=-6;z<=5;z++)level.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for(int x=-5;x<=5;x++)for(int y=-60;y<=-56;y++)level.setBlockAndUpdate(new BlockPos(x,y,5),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        owner=EntityType.HUSK.create(level);owner.setPos(0,-60,1.6);owner.setNoAi(true);owner.setSilent(true);level.addFreshEntity(owner);SeverEvents.sever(owner,Limb.LEFT_ARM,null);level.players().get(0).teleportTo(level,0,-60,0,0,0);
    }
    static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    static void check(Minecraft mc,String name){
        var camera=mc.gameRenderer.getMainCamera().getPosition();var drops=mc.level.getEntitiesOfClass(BloodDrop.class,mc.player.getBoundingBox().inflate(12));int eligible=0,previouslyHidden=0;
        for(var drop:drops){double distance=drop.distanceToSqr(camera);if(drop.shouldRenderAtSqrDistance(distance))eligible++;double oldRange=drop.getBoundingBox().getSize()*64*net.minecraft.world.entity.Entity.getViewScale();if(distance>=oldRange*oldRange)previouslyHidden++;}
        if(eligible<3)throw new AssertionError("No visible airborne blood in "+name);if(!name.equals("first") && previouslyHidden<3)throw new AssertionError("Fixture did not exercise size-scaled distance culling");
        var drop=drops.get(0);var saved=drop.getDeltaMovement();var view=camera.subtract(drop.position()).normalize();drop.setDeltaMovement(view.scale(.4));var geometry=new Points();((BloodRenderer.Droplet)mc.getEntityRenderDispatcher().getRenderer(drop)).render(drop,0,1,new PoseStack(),t->geometry,0xF000F0);drop.setDeltaMovement(saved);
        if(geometry.points.size()<3 || Math.abs(geometry.points.get(1).subtract(geometry.points.get(0)).cross(geometry.points.get(2).subtract(geometry.points.get(0))).dot(view))<1E-6)throw new AssertionError("Head-on drop collapsed into an edge");
        System.out.println("BLOOD_CAMERA_PASS mode="+name+" live_drops="+drops.size()+" eligible="+eligible+" old_culling_hidden="+previouslyHidden+" camera="+camera);
    }
    static final class Points implements VertexConsumer {
        final java.util.List<Vec3> points=new java.util.ArrayList<>();public VertexConsumer vertex(double x,double y,double z){points.add(new Vec3(x,y,z));return this;}public VertexConsumer color(int r,int g,int b,int a){return this;}public VertexConsumer uv(float u,float v){return this;}public VertexConsumer overlayCoords(int u,int v){return this;}public VertexConsumer uv2(int u,int v){return this;}public VertexConsumer normal(float x,float y,float z){return this;}public void endVertex(){}public void defaultColor(int r,int g,int b,int a){}public void unsetDefaultColor(){}
    }
}
