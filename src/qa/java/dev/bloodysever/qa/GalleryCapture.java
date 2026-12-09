package dev.bloodysever.qa;

import dev.bloodysever.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Scripted stills in an isolated world. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class GalleryCapture {
    private static final String[] NAMES={"burst","precision","armor","golem","blood"};
    private static int scene,stage,age;
    private static ArmorStand camera;
    private static CompletableFuture<Void> action;
    private static LivingEntity subject;
    private static final boolean VIDEO=Boolean.getBoolean("bloodysever.galleryVideo");
    private static PromoCapture.Recorder recorder;
    private static long startRecording;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.galleryQA"))return;
        var mc=Minecraft.getInstance();
        mc.options.pauseOnLostFocus=false;
        age++;
        if(stage==0 && mc.screen!=null && mc.getOverlay()==null){
            mc.options.renderDistance().set(7);
            mc.options.simulationDistance().set(5);
            mc.options.fov().set(52);
            mc.options.framerateLimit().set(60);
            var settings=new LevelSettings("Bloody Sever Gallery",GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Gallery-"+System.currentTimeMillis(),settings,
                new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),
                access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());
            transition(1);
        }else if(stage==1 && mc.player!=null && age>45){
            mc.options.hideGui=true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            camera=new ArmorStand(mc.level,0,0,0);
            mc.setCameraEntity(camera);
            action=mc.getSingleplayerServer().submit(()->{build(mc.getSingleplayerServer().overworld());prepare(mc.getSingleplayerServer().overworld());});
            transition(2);
        }else if(stage==2 && age>32 && action.isDone()){
            action.join();
            view(0);
            if(VIDEO && startRecording==0)startRecording=System.nanoTime();
            if(VIDEO && age<60)return;
            action=mc.getSingleplayerServer().submit(()->perform(mc.getSingleplayerServer().overworld()));
            transition(3);
        }else if(stage==3){
            if(!action.isDone())return;
            action.join();
            view(age);
            if(age==3 || age==5 || age==7 || age==10 || age==15 || age==25 || age==34)
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,NAMES[scene]+"-"+age+".png",mc.getMainRenderTarget(),m->{});
            if(age>=(VIDEO?155:44)){
                if(VIDEO){
                    try{if(recorder!=null)recorder.finish();}
                    catch(Exception e){throw new IllegalStateException("Video encoding failed",e);}
                    finally{recorder=null;startRecording=0;}
                }
                System.out.println("GALLERY_CAPTURED "+NAMES[scene]);
                if(++scene==NAMES.length){transition(4);}
                else{
                    action=mc.getSingleplayerServer().submit(()->prepare(mc.getSingleplayerServer().overworld()));
                    transition(2);
                }
            }
        }else if(stage==4 && age>20){System.out.println("GALLERY_COMPLETE");mc.stop();}
    }
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event){
        if(!VIDEO || event.phase!=TickEvent.Phase.END || startRecording==0)return;
        var target=Minecraft.getInstance().getMainRenderTarget();
        try{
            if(recorder==null)recorder=new PromoCapture.Recorder(target.width,target.height,scene,
                java.nio.file.Path.of("E:/workspace/outputs/bloody-sever2-youtube-2.3.8/work/capture"));
            int frame=(int)((System.nanoTime()-startRecording)*30/1_000_000_000L);
            if(frame<=recorder.lastSample || recorder.queue.remainingCapacity()==0)return;
            recorder.queue.add(new PromoCapture.Frame(frame,net.minecraft.client.Screenshot.takeScreenshot(target)));
            recorder.lastSample=frame;
        }catch(Exception e){throw new IllegalStateException("Video capture failed",e);}
    }
    private static void transition(int next){stage=next;age=0;}

    private static void build(ServerLevel level){
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
        level.setWeatherParameters(100000,0,false,false);
        Random random=new Random(37);
        for(int x=-18;x<=18;x++)for(int z=-12;z<=20;z++){
            var tile=random.nextInt(6)==0?Blocks.CRACKED_STONE_BRICKS:random.nextInt(7)==0?Blocks.MOSSY_STONE_BRICKS:Blocks.STONE_BRICKS;
            if(Math.abs(x)>9)tile=Blocks.COARSE_DIRT;
            level.setBlockAndUpdate(new BlockPos(x,-61,z),tile.defaultBlockState());
        }
        for(int x=-15;x<=15;x++)for(int y=-60;y<=-52;y++){
            int bay=Math.floorMod(x+2,5)-2;
            boolean arch=y< -54 && Math.abs(bay)<=1 && (y<-55 || bay==0);
            if(!arch && (y<-53 || random.nextBoolean()))level.setBlockAndUpdate(new BlockPos(x,y,9),
                (random.nextInt(6)==0?Blocks.MOSSY_STONE_BRICKS:Blocks.STONE_BRICKS).defaultBlockState());
        }
        for(int x:new int[]{-8,-4,4,8})for(int z:new int[]{2,7}){
            for(int y=-60;y<-54;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x,-56,z-1),Blocks.SEA_LANTERN.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x,-60,z-1),Blocks.LANTERN.defaultBlockState());
        }
        for(int x=-9;x<=9;x++)for(int z=4;z<=10;z++)if(random.nextInt(16)==0)
            level.setBlockAndUpdate(new BlockPos(x,-60,z),Blocks.MOSS_CARPET.defaultBlockState());
        for(int x=3;x<=7;x++)for(int z=-1;z<=4;z++){
            boolean rim=x==3||x==7||z==-1||z==4;
            level.setBlockAndUpdate(new BlockPos(x,-62,z),Blocks.DEEPSLATE_TILES.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x,-61,z),(rim?Blocks.POLISHED_ANDESITE:Blocks.WATER).defaultBlockState());
        }
        for(int x=-2;x<=2;x++)for(int y=-60;y<=-56;y++)
            level.setBlockAndUpdate(new BlockPos(x,y,4),(y==-56?Blocks.POLISHED_ANDESITE:Blocks.DEEPSLATE_BRICKS).defaultBlockState());
    }

    private static void prepare(ServerLevel level){
        List<Entity> old=new ArrayList<>();
        level.getAllEntities().forEach(old::add);
        for(var entity:old)if(!(entity instanceof net.minecraft.world.entity.player.Player))entity.discard();
        level.setDayTime(scene==4?11900:scene==3?9600:4500);
        SeverConfig.CHANCE.set(1.0);
        SeverConfig.DAMAGE.set(0.0);
        SeverConfig.MAX_BLOOD.set(240);
        SeverConfig.MAX_DECALS.set(350);
        SeverConfig.SCREEN_BLOOD.set(false);
        SeverConfig.ROUGH_CUTS.set(scene==1);
        SeverConfig.PROGRESSIVE_CUTS.set(false);
        SeverConfig.detailOptions().forEach(option->option.set(scene==4));
        SeverConfig.WATER_CLOUDS.set(false);
        SeverConfig.BURST_MIST_LIFETIME.set(16);
        SeverConfig.WEAPON_CUTS.set(scene==1 || scene==2);
        var player=level.players().get(0);
        player.teleportTo(level,-1.4,-60,-.15,-40,0);
        player.setItemSlot(EquipmentSlot.MAINHAND,scene==0?new ItemStack(Items.DIAMOND_SWORD):scene==3?new ItemStack(Items.IRON_AXE):ItemStack.EMPTY);
        player.setInvisible(scene!=0 && scene!=3);
        var patch=(yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(player);
        patch.toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,true);
        subject=(scene==3?EntityType.IRON_GOLEM:EntityType.HUSK).create(level);
        subject.setPos(scene==4?1:0,-60,scene==4?3:1.3);
        subject.setYRot(160);
        subject.yBodyRot=160;
        subject.yHeadRot=160;
        if(subject instanceof Mob mob){mob.setNoAi(true);mob.setPersistenceRequired();}
        subject.setSilent(true);
        if(scene==2){
            var helmet=new ItemStack(Items.DIAMOND_HELMET);
            helmet.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION,1);
            subject.setItemSlot(EquipmentSlot.HEAD,helmet);
            subject.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
        }
        level.addFreshEntity(subject);
    }

    private static void perform(ServerLevel level){
        var player=level.players().get(0);
        if(scene==0 || scene==3){
            var patch=(yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch)Bones.patch(player);
            patch.playAnimationSynchronized(scene==0?yesman.epicfight.gameasset.Animations.SWORD_AUTO1:yesman.epicfight.gameasset.Animations.AXE_AUTO1,0);
            if(!SeverEvents.sever(subject,scene==0?Limb.HEAD:Limb.LEFT_ARM,player))throw new IllegalStateException("Whole cut did not trigger");
        }else if(scene==1 || scene==2){
            var patch=Bones.patch(subject);
            Vec3 head=Bones.world(patch,"Head",1);
            boolean cut=false;
            for(double height:new double[]{.22,.16,.28,.34,.10}){
                var plane=WeaponTrajectory.at(subject,Limb.HEAD,head.add(0,height,0),new Vec3(.28,1,.23),.5);
                if(SeverEvents.sever(subject,Limb.HEAD,null,plane)){cut=true;break;}
            }
            if(!cut)throw new IllegalStateException("Precision cut did not trigger");
            for(var piece:level.getEntitiesOfClass(SeveredLimb.class,subject.getBoundingBox().inflate(4))){
                piece.setPos(piece.position().add(scene==1?.62:-.63,.28,-.16));
                piece.setNoGravity(true);
                piece.setDeltaMovement(Vec3.ZERO);
                piece.angularVelocity=Vec3.ZERO;
            }
        }else{
            SeverEvents.sever(subject,Limb.RIGHT_ARM,null);
            for(int i=0;i<17;i++){
                Vec3 point=new Vec3(-1.5+i*.19,-60,2.4+(i%4)*.29);
                BloodDecal.impact(level,new BlockHitResult(point,Direction.UP,BlockPos.containing(point.add(0,-.1,0)),false),.09F+(i%3)*.07F,new Vec3(.22,-.3,.15),subject);
            }
            for(int i=0;i<8;i++){
                Vec3 point=new Vec3(-1.75+i*.44,-59.7+(i%3)*.46,4);
                BloodDecal.impact(level,new BlockHitResult(point,Direction.NORTH,BlockPos.containing(point),false),.19F,new Vec3(.18,-.25,.45),subject);
            }
            for(int x=4;x<=6;x++)for(int z=0;z<=3;z++)for(int n=0;n<6;n++)BloodEffects.touch(level,new BlockPos(x,-61,z),0xAB101C,x==4?3:1);
        }
    }

    private static void view(int tick){
        Vec3 eye,focus;
        switch(scene){
            case 0 -> {eye=new Vec3(2.28,-58.65,-1.83);focus=new Vec3(-.50,-58.65,.92);}
            case 1 -> {eye=new Vec3(1.55,-57.85,-.83);focus=new Vec3(.25,-58.38,1.3);}
            case 2 -> {eye=new Vec3(-1.9,-57.85,-.95);focus=new Vec3(-.21,-58.52,1.23);}
            case 3 -> {eye=new Vec3(2.8,-58.45,-2.8);focus=new Vec3(-.43,-58.45,1.0);}
            default -> {eye=new Vec3(5.1,-56.3,-2.0);focus=new Vec3(2.85,-59.4,2.43);}
        }
        // Later stills include a slightly shifted angle for selecting the clearest frame.
        eye=eye.add(Math.min(tick,34)*.009,0,0);
        Vec3 look=focus.subtract(eye);
        float yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(look.y,Math.hypot(look.x,look.z)));
        camera.setPos(eye.x,eye.y-camera.getEyeHeight(),eye.z);
        camera.xo=eye.x;camera.yo=camera.getY();camera.zo=eye.z;
        camera.setYRot(yaw);camera.yRotO=yaw;camera.yHeadRot=yaw;camera.yHeadRotO=yaw;camera.yBodyRot=yaw;camera.yBodyRotO=yaw;
        camera.setXRot(pitch);camera.xRotO=pitch;
    }
}
