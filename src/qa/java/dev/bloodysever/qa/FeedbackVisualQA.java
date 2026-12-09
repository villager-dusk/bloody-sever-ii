package dev.bloodysever.qa;
import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class FeedbackVisualQA {
    private static int stage,age,blade,wet,shake;private static volatile LivingEntity z,cow;private static volatile SeveredLimb body;
    @SubscribeEvent public static void sound(net.minecraftforge.client.event.sound.PlaySoundEvent e){if(!Boolean.getBoolean("bloodysever.womVisualQA") || e.getSound()==null)return;String id=e.getSound().getLocation().toString();if(id.equals("epicfight:entity.hit.blade"))blade++;if(id.equals("minecraft:block.slime_block.break"))wet++;}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void camera(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles e){if(stage>=2 && Math.abs(e.getRoll())>.001)shake++;}
    private static Vec3 verticesCenter(java.util.List<CutMesh.Face> faces,Limb region){var v=faces.stream().filter(f->f.region()==region).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();return v.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/v.size());}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),m->{});}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END || !Boolean.getBoolean("bloodysever.womVisualQA") || !WomVisualQA.done)return;var mc=Minecraft.getInstance();age++;
        if(stage==0){mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);int before=Integer.parseInt(mc.particleEngine.countParticles());EntityType.ZOMBIE.create(mc.level).handleEntityEvent((byte)60);if(Integer.parseInt(mc.particleEngine.countParticles())!=before)throw new AssertionError("White death particles still emitted");System.out.println("FEEDBACK_QA_DEATH_POOF_PASS");
            mc.getSingleplayerServer().execute(()->{var level=mc.getSingleplayerServer().overworld();SeverConfig.WEAPON_CUTS.set(true);SeverConfig.CHANCE.set(1.0);SeverConfig.ENTITY_BLOOD.set(true);SeverConfig.CUT_SOUND.set(true);SeverConfig.CUT_SHAKE.set(true);SeverConfig.CUT_HITSTOP.set(true);
                for(var p:level.players()){p.teleportTo(level,0,-60,3,180,8);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));}
                z=EntityType.HUSK.create(level);z.setPos(-.5,-60,0);((net.minecraft.world.entity.Mob)z).setNoAi(true);level.addFreshEntity(z);
                cow=EntityType.COW.create(level);cow.setPos(1,-60,.1);((net.minecraft.world.entity.Mob)cow).setNoAi(true);cow.setYRot(0);cow.yBodyRot=0;level.addFreshEntity(cow);
                for(int i=0;i<4;i++){z.getPersistentData().remove(BloodStains.KEY);BloodStains.add(z,z.position().add(.08,1.12+i*.07,.16),new Vec3(0,0,1));}
                BloodStains.add(cow,cow.position().add(0,1.25,.86),new Vec3(0,0,1));
            });stage=1;age=0;
        }else if(stage==1 && age>60){if(BloodStains.read(BloodStains.data((LivingEntity)mc.level.getEntity(z.getId()))).isEmpty())throw new AssertionError("Native stains not synchronized");shot(mc,"feedback-stains.png");stage=2;age=0;
            mc.getSingleplayerServer().execute(()->{var p=mc.getSingleplayerServer().overworld().players().get(0);var point=Bones.world(Bones.patch(z),"Hand_L",1);var slice=WeaponTrajectory.at(z,Limb.LEFT_ARM,point,new Vec3(.2,-1,.15),.5);if(!SeverEvents.sever(z,Limb.LEFT_ARM,p,slice))throw new AssertionError("Live cut did not succeed");System.out.println("FEEDBACK_QA_LIVE_CUT_PASS");});
        }else if(stage==2 && age>25){if(blade<1 || wet<1 || shake<1)throw new AssertionError("Live feedback missing "+blade+"/"+wet+"/"+shake);shot(mc,"feedback-live-cut.png");blade=wet=shake=0;stage=3;age=0;
            mc.getSingleplayerServer().execute(()->{var level=mc.getSingleplayerServer().overworld();var p=level.players().get(0);((yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(p)).toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.VANILLA,true);var source=EntityType.HUSK.create(level);source.setPos(0,-56,0);level.addFreshEntity(source);body=Corpses.create(source,Bones.patch(source),Map.of(),0);level.addFreshEntity(body);body.setNoGravity(true);source.discard();var arm=CorpseCuts.armature(body);var vertices=CorpseCuts.faces(body,arm).stream().filter(f->f.region()==Limb.HEAD).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();Vec3 head=CorpseCuts.world(body,vertices.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/vertices.size()));Vec3 torso=CorpseCuts.world(body,verticesCenter(CorpseCuts.faces(body,arm),Limb.TORSO));Vec3 outward=head.subtract(torso).normalize();Vec3 eye=head.add(outward.scale(1.6));Vec3 look=outward.scale(-1);p.teleportTo(level,eye.x,eye.y-p.getEyeHeight(),eye.z,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),(float)-Math.toDegrees(Math.asin(look.y)));SeverConfig.WEAPON_CUTS.set(false);p.attack(body);if(!body.isRemoved())throw new AssertionError("Actual player attack failed to cut corpse; mode="+((yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(p)).getPlayerMode()+" hit="+CorpseCuts.hit(body,p,false));System.out.println("FEEDBACK_QA_CORPSE_CUT_PASS");});
        }else if(stage==3 && age>25){if(blade<1 || wet<1 || shake<1)throw new AssertionError("Corpse feedback missing "+blade+"/"+wet+"/"+shake);shot(mc,"feedback-corpse-cut.png");System.out.println("FEEDBACK_QA_CLIENT_PASS sound=live+corpse camera=live+corpse stains=native+vanilla");stage=4;age=0;
        }else if(stage==4 && age>40)mc.stop();
    }
}
