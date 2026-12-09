package dev.bloodysever.qa;

import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class TaczScreenshot {
    private static int stage, age;
    private static volatile boolean fired;
    private static volatile Vec3 targetPosition;
    private static net.minecraft.world.entity.decoration.ArmorStand camera;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.taczScreenshot")) return;
        var mc=Minecraft.getInstance();
        if(stage==0 && mc.player!=null){stage=1;}else if(stage==0 && mc.screen instanceof TitleScreen){
            mc.options.renderDistance().set(3);
            mc.options.pauseOnLostFocus=false;
            var settings=new LevelSettings("TaCZ Screenshot",GameType.CREATIVE,false,net.minecraft.world.Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("TaczShot-"+System.currentTimeMillis(),settings,new net.minecraft.world.level.levelgen.WorldOptions(42,false,false),a->a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions());
            stage=1;
        }else if(stage==1 && mc.player!=null && ++age>50){
            mc.options.hideGui=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var level=server.overworld();
                level.setDayTime(6000);
                SeverConfig.CHANCE.set(1.0);
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
                var p=server.getPlayerList().getPlayers().get(0);
                var base=p.position();
                for (var old : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, p.getBoundingBox().inflate(32))) old.discard();
                p.teleportTo(level,base.x+6,base.y,base.z+6,153,7);
                var z=EntityType.ZOMBIE.create(level);
                z.setNoAi(true);z.setNoGravity(true);z.setInvulnerable(false);
                z.moveTo(base.x,base.y,base.z,0,0);
                var armor = java.util.Map.of(
                    net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.Items.DIAMOND_HELMET,
                    net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.item.Items.DIAMOND_CHESTPLATE,
                    net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.item.Items.DIAMOND_LEGGINGS,
                    net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.item.Items.DIAMOND_BOOTS);
                armor.forEach((slot,item)->{
                    var stack = new net.minecraft.world.item.ItemStack(item);
                    stack.enchant(net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION,4);
                    z.setItemSlot(slot,stack);
                });
                level.addFreshEntity(z);
                targetPosition=z.position();
                server.tell(new net.minecraft.server.TickTask(server.getTickCount()+15,()->fire(level,z)));
            });
            stage=2;age=0;
        }else if(stage==2 && targetPosition!=null){
            if(camera==null) {
                Vec3 eye=targetPosition.add(.85,1.28,-2.35);
                Vec3 aim=targetPosition.add(0,.87,0).subtract(eye);
                float yaw=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z));
                float pitch=(float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance()));
                camera=new net.minecraft.world.entity.decoration.ArmorStand(mc.level,0,0,0);
                camera.moveTo(eye.x,eye.y-camera.getEyeHeight(),eye.z,yaw,pitch);
                camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
                camera.yRotO=yaw;camera.xRotO=pitch;
                mc.setCameraEntity(camera);
            }
            if(!fired)return;
            if(mc.screen!=null) mc.setScreen(null);
            if(++age==5 || age==12 || age==32)net.minecraft.client.Screenshot.grab(mc.gameDirectory,String.format("tacz-burst-%02d.png",age),mc.getMainRenderTarget(),m->{});
            if(age==42)mc.stop();
        }
    }
    private static void fire(net.minecraft.server.level.ServerLevel level,net.minecraft.world.entity.LivingEntity victim){
        try{
            var type=net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(new net.minecraft.resources.ResourceLocation("tacz","bullet"));
            var bullet=type.create(level);
            ((net.minecraft.world.entity.projectile.Projectile)bullet).setOwner(level.players().get(0));
            var center = Bones.limbCenter(Bones.patch(victim),Limb.LEFT_LEG,1);
            var start=center.add(0,0,-2);
            var pair=Class.forName("com.tacz.guns.resource.pojo.data.gun.ExtraDamage$DistanceDamagePair").getDeclaredConstructor(float.class,float.class).newInstance(100f,6f);
            var damage=new java.util.LinkedList<>();damage.add(pair);
            for(var entry:java.util.Map.of("startPos",start,"distanceAmount",100f,"damageAmount",damage,"ammoId",new net.minecraft.resources.ResourceLocation("tacz","762x39")).entrySet()){
                var field=bullet.getClass().getDeclaredField(entry.getKey());field.setAccessible(true);field.set(bullet,entry.getValue());
            }
            bullet.setPos(start);bullet.setDeltaMovement(0,0,4);level.addFreshEntity(bullet);bullet.tick();
            System.out.println("TACZ_SCREENSHOT health="+victim.getHealth()+" marks="+BloodStains.read(BloodStains.data(victim)).size());
            var mark=BloodStains.read(BloodStains.data(victim)).stream().filter(BloodStains.Stain::bullet).findFirst().orElseThrow();
            if(mark.radius()<.10F || !CutHistory.get(victim).isEmpty()) throw new AssertionError("Expected local rupture without blade planes");
            if (Wounds.mask(victim)!=0 || !level.getEntitiesOfClass(SeveredLimb.class,
                    victim.getBoundingBox().inflate(3), d->victim.getUUID().equals(d.sourceUuid)).isEmpty())
                throw new AssertionError("Local gun damage removed a whole limb");
            var drops=level.getEntitiesOfClass(BloodDrop.class,victim.getBoundingBox().inflate(2));
            if (drops.stream().noneMatch(drop -> drop.getZ()<victim.getZ() && drop.getDeltaMovement().z<0)) throw new AssertionError("Missing entry spray");
            System.out.println("TACZ_RUPTURE_PASS radius="+mark.radius()+" entrySpray=true");
            fired=true;
        }catch(Exception ex){throw new RuntimeException(ex);}
    }
}
