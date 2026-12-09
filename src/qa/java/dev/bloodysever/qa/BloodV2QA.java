package dev.bloodysever.qa;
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
public final class BloodV2QA {
    static int stage,age;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.v2QA") || Boolean.getBoolean("bloodysever.jetQA"))return;var mc=Minecraft.getInstance();age++;mc.options.pauseOnLostFocus=false;
        if(stage==0 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen){
            mc.options.renderDistance().set(4);mc.options.framerateLimit().set(60);
            var settings=new LevelSettings("Independent blood II",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("BloodII-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());stage=1;age=0;
        }else if(stage==1 && mc.player!=null && age>60){
            mc.options.hideGui=true;mc.getSingleplayerServer().execute(()->scene(mc));stage=2;age=0;
        }else if(stage==2){
            if(Boolean.getBoolean("bloodysever.detailsQA")){
                if(age==100){if(SeverConfig.detailOptions().stream().anyMatch(option->option.get()) || dev.bloodysever.client.BloodWater.cloudVertices()!=0)throw new AssertionError("New details were enabled by default");System.out.println("DETAIL_SWITCHES_DEFAULT_OFF_PASS count=8 cloud_vertices=0");}
                if(age==115)sendDetails(true);
                if(age==145){if(SeverConfig.detailOptions().stream().anyMatch(option->!option.get()))throw new AssertionError("Server save did not enable detail switches");System.out.println("DETAIL_SWITCHES_ENABLE_PACKET_PASS");}
                if(age==450)sendDetails(false);
                if(age==475){if(SeverConfig.detailOptions().stream().anyMatch(option->option.get()) || dev.bloodysever.client.BloodWater.cloudVertices()!=0)throw new AssertionError("Disabling detail switches failed");System.out.println("DETAIL_SWITCHES_DISABLE_PACKET_PASS count=8 cloud_vertices=0");}
            }
            if(age>=295 && age<=340){mc.player.setPos(7,-62.3,4.4);mc.player.xo=7;mc.player.yo=-62.3;mc.player.zo=4.4;mc.player.setYRot(0);mc.player.yRotO=0;mc.player.setXRot(-5);mc.player.xRotO=-5;mc.player.setDeltaMovement(Vec3.ZERO);}
            if(age==110){if(!Boolean.getBoolean("bloodysever.detailsQA"))checkPools(mc);shot(mc,Boolean.getBoolean("bloodysever.detailsQA")?"v211-default-details-off.png":"v21-blood-surfaces.png");}
            if(age==150)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),1.5,-60,2.5,0,7));
            if(age==190)shot(mc,"v21-blood-wall.png");
            if(age==230)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),5,-60,1,-20,35));
            if(age==270)shot(mc,"v21-blood-water.png");
            if(age==290)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),7,-62.3,4.4,0,-5));
            if(age==335){float concentration=dev.bloodysever.client.BloodWater.concentration(new BlockPos(7,-61,6));if(concentration<.75F)throw new AssertionError("Same-tick water concentration was not delivered: "+concentration);int vertices=dev.bloodysever.client.BloodWater.cloudVertices();if(vertices<12)throw new AssertionError("No underwater cloud geometry: "+vertices);System.out.println("BLOOD_WATER_CONCENTRATION_PASS amount="+concentration+" vertices="+vertices);shot(mc,"v21-blood-underwater.png");}
            if(age==360)mc.getSingleplayerServer().execute(()->mc.getSingleplayerServer().overworld().players().get(0).teleportTo(mc.getSingleplayerServer().overworld(),-.8,-60,1,0,9));
            if(age==405)shot(mc,"v21-body-stains.png");
            if(age==430){mc.options.hideGui=false;mc.getSingleplayerServer().execute(()->{var level=mc.getSingleplayerServer().overworld();var p=level.players().get(0);var owner=level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,p.getBoundingBox().inflate(20)).get(0);SeverConfig.SCREEN_BLOOD.set(true);Blood.spray(level,owner,p.getEyePosition().add(p.getLookAngle()),p.getLookAngle().scale(-1),8,.45);});}
            if(age==445)shot(mc,"v21-blood-screen.png");
            if(age==480){System.out.println("BLOOD_V21_VISUAL_PASS no_external_blood_mod="+!net.minecraftforge.fml.ModList.get().isLoaded("bloodybits"));mc.stop();}
        }
    }
    static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    static void scene(Minecraft mc){var server=mc.getSingleplayerServer();var level=server.overworld();level.setDayTime(6000);level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);SeverConfig.SCREEN_BLOOD.set(false);SeverConfig.DAMAGE.set(0.0);
        if(!Boolean.getBoolean("bloodysever.detailsQA"))SeverConfig.detailOptions().forEach(option->option.set(true));
        for(int x=-5;x<=8;x++)for(int z=-3;z<=8;z++)level.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for(int x=-3;x<=5;x++)for(int y=-60;y<=-57;y++)level.setBlockAndUpdate(new BlockPos(x,y,6),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for(int x=5;x<=7;x++)for(int z=3;z<=5;z++)level.setBlockAndUpdate(new BlockPos(x,-61,z),Blocks.WATER.defaultBlockState());
        for(int x=5;x<=7;x++)for(int z=3;z<=5;z++)for(int y=-63;y<=-62;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());
        for(int x=5;x<=9;x++)for(int z=3;z<=8;z++)for(int y=-63;y<=-61;y++)level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());
        for(int x=5;x<=9;x++)for(int z=3;z<=8;z++)level.setBlockAndUpdate(new BlockPos(x,-64,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for(int j=0;j<12;j++)BloodEffects.touch(level,new BlockPos(7,-61,6),0xA50916,1);
        var owner=EntityType.HUSK.create(level);owner.setPos(-1,-60,3);owner.setNoAi(true);owner.setSilent(true);level.addFreshEntity(owner);SeverEvents.sever(owner,Limb.LEFT_ARM,null);
        owner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        BloodStains.add(owner,owner.position().add(0,1.25,-.22),new Vec3(0,0,-1),new Vec3(.6,-.1,.1));
        for(int j=0;j<7;j++){Vec3 point=new Vec3(.3+j*.29,-60,2+.13*Math.sin(j));var block=BlockPos.containing(point.add(0,-.1,0));BloodDecal.impact(level,new BlockHitResult(point,Direction.UP,block,false),.22F,new Vec3(.3,-.2,.1),owner);}
        for(int j=0;j<8;j++){Vec3 point=new Vec3(.1+j*.25,-60,.4+(j%2)*.18);var block=BlockPos.containing(point.add(0,-.1,0));BloodDecal.mark(level,new BlockHitResult(point,Direction.UP,block,false),.004F*(float)Math.pow(.78,j),new Vec3(1,0,0),1);}
        for(int j=0;j<7;j++){Vec3 point=new Vec3(2+j*.15,-60,3.8);var block=BlockPos.containing(point.add(0,-.1,0));BloodDecal.mark(level,new BlockHitResult(point,Direction.UP,block,false),.004F,new Vec3(1,0,0),2);}
        for(int j=0;j<3;j++){Vec3 point=new Vec3(.3+j*.7,-58.8,6);BloodDecal.impact(level,new BlockHitResult(point,Direction.NORTH,BlockPos.containing(point),false),.23F,new Vec3(.7,-.12,.1),owner);}
        for(int i=0;i<110;i++){var b=new BloodDrop(BloodySever.DROP.get(),owner,level);b.setPos(-.5,-58.7,3);b.setDeltaMovement((level.random.nextDouble()-.5)*.5,level.random.nextDouble()*.22,(level.random.nextDouble()-.5)*.5);level.addFreshEntity(b);}
        for(int i=0;i<60;i++){var b=new BloodDrop(BloodySever.DROP.get(),owner,level);b.setPos(-1+level.random.nextDouble()*4,-58.3+level.random.nextDouble(),4);b.setDeltaMovement(0,.03,.4);level.addFreshEntity(b);}
        for(int i=0;i<24;i++){var b=new BloodDrop(BloodySever.DROP.get(),owner,level);b.setPos(5.2+level.random.nextDouble()*2,-60,3.2+level.random.nextDouble()*2);b.setDeltaMovement(0,-.1,0);level.addFreshEntity(b);}
        level.players().get(0).teleportTo(level,3.8,-59.5,-1.5,24,27);
    }
    static void checkPools(Minecraft mc){
        var nearby=mc.level.getEntitiesOfClass(BloodDecal.class,mc.player.getBoundingBox().inflate(16));
        long pools=nearby.stream().filter(d->d.face==Direction.UP && d.kind()==0 && d.volume()>.045).count(),prints=nearby.stream().filter(d->d.kind()==1).count();
        if(pools<3 || prints<6)throw new AssertionError("Missing pool or footprint fixtures: "+pools+" / "+prints);
        System.out.println("BLOOD_V21_SCENE pools="+pools+" footprints="+prints+" patches="+nearby.size());
    }
    static void sendDetails(boolean enabled){var tag=ConfigValues.current().tag();for(var option:ConfigValues.Option.values())if(SeverConfig.detailOptions().contains(option.config))tag.putBoolean(option.key,enabled);ConfigPackets.update(ConfigValues.parse(tag));}
}
