package dev.bloodysever;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class WomProjectileTests {
    @GameTest(template="empty",batch="wom_v2_beams",timeoutTicks=30)
    public static void realWomBeamsCutLivingAndFrozenBodies(GameTestHelper h){
        boolean mode=SeverConfig.WEAPON_CUTS.get();double chance=SeverConfig.CHANCE.get();var targets=new ArrayList<net.minecraft.world.entity.monster.Zombie>();var bodies=new ArrayList<SeveredLimb>();
        h.runAtTickTime(5,()->{SeverConfig.CHANCE.set(1.0);SeverConfig.WEAPON_CUTS.set(true);int x=0;
            for(var name:List.of("enderblast","antitheus_darkness"))for(boolean dead:new boolean[]{false,true}){
                var p=new net.minecraftforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"BeamQA"));var z=h.spawn(EntityType.ZOMBIE,3+x*5,3,3);z.setNoAi(true);z.setNoGravity(true);z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);z.setHealth(1000);Vec3 point=z.position().add(0,1.2,0);p.setPos(point.add(0,0,-8));
                if(dead){var body=Corpses.create(z,Bones.patch(z),Map.of(),0);body.setNoGravity(true);h.getLevel().addFreshEntity(body);bodies.add(body);z.discard();var faces=CorpseCuts.faces(body,CorpseCuts.armature(body));var pts=faces.stream().filter(f->f.region()==Limb.TORSO).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();point=CorpseCuts.world(body,pts.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/pts.size()));}else targets.add(z);
                var patch=(yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?>)Bones.patch(p);patch.getSkill(yesman.epicfight.skill.SkillSlots.BASIC_ATTACK).getDataManager().registerData(yesman.epicfight.skill.SkillDataKeys.BASIC_ATTACK_ACTIVATE.get());
                var type=ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("wom",name));var shot=(Projectile)type.create(h.getLevel());shot.setOwner(p);shot.setPos(point.add(0,0,-.8));shot.setDeltaMovement(0,0,1.3);shot.setNoGravity(true);h.getLevel().addFreshEntity(shot);x++;
            }
        });
        h.runAtTickTime(15,()->{try{for(var z:targets)System.out.println("WOM_BEAM_DIAGNOSTIC position="+z.position()+" health="+z.getHealth()+" mask="+Wounds.mask(z)+" cuts="+CutHistory.get(z).size());for(var b:bodies)System.out.println("WOM_BEAM_CORPSE removed="+b.isRemoved()+" cuts="+b.corpseCuts);for(var z:targets)h.assertTrue(!CutHistory.get(z).isEmpty(),"Actual WOM beam did not cut a living target");for(var b:bodies)h.assertTrue(b.isRemoved(),"Actual WOM beam passed through corpse without cutting");System.out.println("WOM_V2_BEAM_PASS types=enderblast,antitheus_darkness targets=living,corpse");h.succeed();}finally{SeverConfig.WEAPON_CUTS.set(mode);SeverConfig.CHANCE.set(chance);}});
    }
}
