package dev.bloodysever;

import java.util.List;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class CutPreviewGameTests {
    @GameTest(template="empty",batch="cut_preview",timeoutTicks=30)
    public static void currentContactThenNextComboAreReadWithoutAdvancingAnimation(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));player.setOnGround(true);
        h.runAtTickTime(5,()->{
            var patch=(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(player);patch.toMode(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.PlayerMode.EPICFIGHT,false);
            var current=yesman.epicfight.gameasset.Animations.SWORD_AUTO2.get();var phase=current.phases[0];var actor=patch.getAnimator().getPlayerFor(null);
            actor.setPlayAnimation(current.getAccessor());actor.setElapsedTime(phase.preDelay,phase.preDelay);
            h.assertTrue(CutPreview.nextAttack(player)==current,"Current contact animation ignored");
            actor.setElapsedTime(phase.contact+.1F,phase.contact+.1F);float time=actor.getElapsedTime();
            var next=CutPreview.nextAttack(player);h.assertTrue(next!=null && next!=current,"Recovery did not estimate next combo");
            h.assertTrue(actor.getElapsedTime()==time,"Estimating a combo advanced its animation");h.succeed();
        });
    }
    @GameTest(template="empty",batch="cut_preview",timeoutTicks=20)
    public static void previewIsLocalDefaultOffAndRejectsNonWeapons(GameTestHelper h){
        h.assertTrue(!PreviewConfig.CUT_TRAJECTORY.getDefault(),"Preview defaults to enabled");
        h.assertTrue(!ConfigValues.current().tag().contains("cutTrajectoryPreview"),"Local preference leaked into world config packets");
        var player=h.makeMockSurvivalPlayer();
        for(var item:List.of(Items.AIR,Items.DIRT,Items.BOW,Items.SHIELD)){
            player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));h.assertTrue(!CutPreview.weapon(player),"Invalid held item accepted: "+item);
        }
        for(var item:List.of(Items.IRON_SWORD,Items.DIAMOND_AXE)){
            player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(item));h.assertTrue(CutPreview.weapon(player),"Melee weapon rejected: "+item);
        }
        h.succeed();
    }
    @GameTest(template="empty",batch="cut_preview",timeoutTicks=30)
    public static void wholeLimbEstimateDoesNotSeverOrDamage(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setPos(h.absoluteVec(new Vec3(3,2,2)));player.setYRot(0);player.setXRot(0);
        player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        var victim=h.spawn(EntityType.HUSK,3,2,4);victim.setNoAi(true);victim.setNoGravity(true);
        h.runAtTickTime(5,()->{
            var original=ConfigValues.current();try{
                SeverConfig.WEAPON_CUTS.set(false);SeverConfig.CHANCE.set(1.0);
                var wound=Wounds.data(victim).copy();float health=victim.getHealth();var settings=ConfigValues.current().tag();
                for(int i=0;i<10;i++){
                    var plan=CutPreview.plan(player,victim);h.assertTrue(plan!=null && !plan.precise() && plan.primary()!=Limb.TORSO,"Whole-limb estimate missing");
                }
                h.assertTrue(victim.getHealth()==health && Wounds.data(victim).equals(wound),"Preview changed health or wounds");
                h.assertTrue(ConfigValues.current().tag().equals(settings),"Preview changed server settings");
                victim.setInvulnerable(true);h.assertTrue(CutPreview.plan(player,victim)==null,"Invulnerable target previewed");
                victim.setInvulnerable(false);SeverConfig.CHANCE.set(0.0);h.assertTrue(CutPreview.plan(player,victim)==null,"Zero cut chance still previewed");
                h.succeed();
            }finally{original.applyRuntime();}
        });
    }
    @GameTest(template="empty",batch="cut_preview",timeoutTicks=30)
    public static void previewAndActualSweepShareTheSamePlaneWithoutConsumingState(GameTestHelper h){
        var attacker=h.makeMockSurvivalPlayer();attacker.setPos(h.absoluteVec(new Vec3(3,2,4)));attacker.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
        var victim=h.spawn(EntityType.ZOMBIE,3,2,3);victim.setNoAi(true);victim.setNoGravity(true);
        h.runAtTickTime(5,()->{
            var original=ConfigValues.current();try{
                SeverConfig.WEAPON_CUTS.set(true);
                var attack=yesman.epicfight.gameasset.Animations.SWORD_AUTO1.get();var phase=attack.phases[0];var patch=Bones.patch(attacker);
                var actor=patch.getAnimator().getPlayerFor(null);actor.setPlayAnimation(attack.getAccessor());actor.setElapsedTime(phase.preDelay,phase.contact);
                var pose=attack.getPoseByTime(patch,(phase.preDelay+phase.contact)/2,1);
                var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),patch.getArmature().getBindedTransformFor(pose,patch.getArmature().searchJointByName("Tool_R")),null);
                Vec3 blade=attacker.position().add(OpenMatrix4f.transform(matrix,new Vec3(0,0,-.45))),arm=Bones.world(Bones.patch(victim),"Hand_L",1);
                victim.setPos(victim.position().add(blade.subtract(arm)));
                var before=Wounds.data(victim).copy();float time=actor.getElapsedTime();
                var estimate=WeaponTrajectory.preview(attacker,victim,Limb.LEFT_ARM,attack,phase);
                var actual=WeaponTrajectory.capture(attacker,victim,Limb.LEFT_ARM);
                h.assertTrue(estimate!=null && actual!=null,"Sword plane missing");
                h.assertTrue(estimate.point().distanceToSqr(actual.point())<1E-10 && estimate.normal().distanceToSqr(actual.normal())<1E-10,"Estimate used a different sampler");
                h.assertTrue(actor.getElapsedTime()==time && Wounds.data(victim).equals(before),"Estimation consumed animation or changed cuts");
                h.succeed();
            }finally{original.applyRuntime();}
        });
    }
}
