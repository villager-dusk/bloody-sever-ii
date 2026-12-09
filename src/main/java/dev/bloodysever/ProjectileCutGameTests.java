package dev.bloodysever;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class ProjectileCutGameTests {
    @GameTest(template="empty",batch="v2_projectile_flight",timeoutTicks=30)
    public static void actualArrowFlightCutsCorpseAndDetachedMaterial(GameTestHelper h){
        var player=h.makeMockSurvivalPlayer();player.setPos(h.absoluteVec(new Vec3(3,3,-8)));
        var bodies=new ArrayList<SeveredLimb>();boolean mode=SeverConfig.WEAPON_CUTS.get();double chance=SeverConfig.CHANCE.get();
        h.runAtTickTime(5,()->{SeverConfig.CHANCE.set(1.0);SeverConfig.WEAPON_CUTS.set(false);
            for(int i=0;i<2;i++){var z=h.spawn(EntityType.ZOMBIE,3+i*5,3,3);z.setNoAi(true);z.setNoGravity(true);SeveredLimb body;
                if(i==0){body=Corpses.create(z,Bones.patch(z),Map.of(),0);body.setNoGravity(true);h.getLevel().addFreshEntity(body);}else{h.assertTrue(SeverEvents.sever(z,Limb.LEFT_ARM,null),"Detached setup failed");body=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(3),b->!b.corpse && z.getUUID().equals(b.sourceUuid)).get(0);body.setNoGravity(true);body.setDeltaMovement(Vec3.ZERO);body.angularVelocity=Vec3.ZERO;}
                z.discard();bodies.add(body);var faces=CorpseCuts.faces(body,CorpseCuts.armature(body));var points=faces.stream().filter(f->iRegion(body,f)).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();Vec3 center=points.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/points.size());var point=CorpseCuts.world(body,center);
                var arrow=new Arrow(h.getLevel(),player);arrow.setPos(point.add(0,0,-.8));arrow.setDeltaMovement(0,0,1.3);arrow.setNoGravity(true);h.getLevel().addFreshEntity(arrow);
            }
        });
        h.runAtTickTime(12,()->{try{h.assertTrue(AttackContact.owner(h.getLevel().damageSources().generic())==null,"Projectile context leaked into unrelated damage");for(var b:bodies)h.assertTrue(b.isRemoved(),"Actual arrow flight did not split "+(b.corpse?"corpse":"detached fragment"));h.succeed();}finally{SeverConfig.CHANCE.set(chance);SeverConfig.WEAPON_CUTS.set(mode);}});
    }
    private static boolean iRegion(SeveredLimb body,CutMesh.Face face){return face.region()==(body.corpse?Limb.TORSO:body.limb);}
}
