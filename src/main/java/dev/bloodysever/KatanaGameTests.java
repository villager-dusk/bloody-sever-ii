package dev.bloodysever;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.gameasset.Animations;
@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class KatanaGameTests {
    @GameTest(template="empty",batch="katana",timeoutTicks=20)
    public static void rootColliderUsesNewEpicFightBoxDimensions(GameTestHelper h){
        var box=new yesman.epicfight.api.collider.OBBCollider(.8,.15,1.4,0,0,0);
        h.assertTrue(new Vec3(0,1,0).equals(WeaponTrajectory.colliderCutAxis(box)),"Root collider did not use the shortest local box axis");
        h.succeed();
    }
    @GameTest(template="empty",batch="katana",timeoutTicks=30)
    public static void vanillaPlayerDamageWrapperRetainsTheActiveEpicAnimationAndWeapon(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,5);z.setNoAi(true);z.setNoGravity(true);
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get(),stop=SeverConfig.CUT_HITSTOP.get();double chance=SeverConfig.CHANCE.get();try{
            SeverConfig.WEAPON_CUTS.set(true);SeverConfig.CHANCE.set(1.0);SeverConfig.CUT_HITSTOP.set(false);
            var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"KatanaWrappedQA"));p.setPos(z.position().add(0,0,-1.5));var patch=Bones.patch(p);
            var attack=Animations.BATTOJUTSU.get();var phase=attack.phases[0];var hits=phase.getCollidingEntities(patch,attack,phase.preDelay,phase.contact-.001F,1);h.assertTrue(hits.contains(z),"Wrapped attack did not really contact target");
            var wrapper=z.damageSources().playerAttack(p);var active=new yesman.epicfight.world.damagesource.EpicFightDamageSource(wrapper).setAnimation(attack.getAccessor()).setUsedItem(new ItemStack(Items.IRON_SWORD));var field=yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class.getDeclaredField("epicFightDamageSource");field.setAccessible(true);field.set(patch,active);
            try{SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(z,wrapper,2));}finally{field.set(patch,null);}
            h.assertTrue(!CutHistory.get(z).isEmpty(),"Vanilla wrapper discarded active skill animation or original hurt item");h.succeed();
        }catch(ReflectiveOperationException ex){throw new RuntimeException(ex);}finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.CHANCE.set(chance);SeverConfig.CUT_HITSTOP.set(stop);}});
    }
    @GameTest(template="empty",batch="katana",timeoutTicks=30)
    public static void dashBattojutsuUsesTheSweptContactRatherThanOnlyTheEndPosition(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,5);z.setNoAi(true);z.setNoGravity(true);
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get(),stop=SeverConfig.CUT_HITSTOP.get();double chance=SeverConfig.CHANCE.get();try{
            SeverConfig.WEAPON_CUTS.set(true);SeverConfig.CHANCE.set(1.0);SeverConfig.CUT_HITSTOP.set(false);
            var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"KatanaDashQA"));p.setPos(z.position().add(0,0,3));p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("epicfight","uchigatana"))));
            var patch=Bones.patch(p);for(String axis:new String[]{"xo","yo","zo"}){var field=yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.class.getDeclaredField(axis);field.setAccessible(true);field.setDouble(patch,axis.equals("xo")?p.getX():axis.equals("yo")?p.getY():z.getZ()-1.5);}
            var attack=Animations.BATTOJUTSU_DASH.get();var phase=attack.phases[0];var player=patch.getAnimator().getPlayerFor(null);player.setPlayAnimation(attack.getAccessor());player.setElapsedTime(phase.preDelay,phase.contact-.001F);
            var hits=phase.getCollidingEntities(patch,attack,phase.preDelay,phase.contact-.001F,1);h.assertTrue(hits.contains(z),"Dash swept collider did not contact target");
            var source=new yesman.epicfight.world.damagesource.EpicFightDamageSource(z.damageSources().playerAttack(p)).setAnimation(attack.getAccessor());SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(z,source,2));h.assertTrue(!CutHistory.get(z).isEmpty(),"Dash contact was lost after the player passed the target");h.succeed();
        }catch(ReflectiveOperationException ex){throw new RuntimeException(ex);}finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.CHANCE.set(chance);SeverConfig.CUT_HITSTOP.set(stop);}});
    }
    @GameTest(template="empty",batch="katana",timeoutTicks=30)
    public static void battojutsuCutsAtFirstContactEvenWithZeroSampleInterval(GameTestHelper h){
        var z=h.spawn(EntityType.ZOMBIE,3,2,5);z.setNoAi(true);z.setNoGravity(true);
        h.runAtTickTime(5,()->{boolean mode=SeverConfig.WEAPON_CUTS.get(),stop=SeverConfig.CUT_HITSTOP.get();double chance=SeverConfig.CHANCE.get();try{
            SeverConfig.WEAPON_CUTS.set(true);SeverConfig.CHANCE.set(1.0);SeverConfig.CUT_HITSTOP.set(false);
            var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"KatanaQA"));p.setPos(z.position().add(0,0,-1.5));p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("epicfight","uchigatana"))));
            var patch=Bones.patch(p);var attack=Animations.BATTOJUTSU.get();var phase=attack.phases[0];var player=patch.getAnimator().getPlayerFor(null);player.setPlayAnimation(attack.getAccessor());player.setElapsedTime(phase.preDelay-.05F,phase.preDelay);
            var hits=phase.getCollidingEntities(patch,attack,phase.preDelay,phase.preDelay,1);h.assertTrue(hits.contains(z),"Battojutsu did not actually contact target");
            var source=new yesman.epicfight.world.damagesource.EpicFightDamageSource(z.damageSources().playerAttack(p)).setAnimation(attack.getAccessor());SeverEvents.damage(new net.minecraftforge.event.entity.living.LivingDamageEvent(z,source,2));
            h.assertTrue(!CutHistory.get(z).isEmpty(),"Battojutsu first contact damaged the target but skipped cutting");h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.CHANCE.set(chance);SeverConfig.CUT_HITSTOP.set(stop);}});
    }
}
