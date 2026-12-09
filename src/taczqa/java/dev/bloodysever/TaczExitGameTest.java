package dev.bloodysever;

import java.util.LinkedList;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class TaczExitGameTest {
    @GameTest(template="empty", batch="tacz_exit", timeoutTicks=30)
    public static void bulletHoleCapacity(GameTestHelper h) {
        var data = new net.minecraft.nbt.CompoundTag();
        long now = h.getLevel().getGameTime();
        for (int i = 0; i < 65; i++) {
            var hole = new WeaponSlice("", new Vec3(i, 1, 0), new Vec3(0, 0, 1), 0).save();
            hole.putBoolean("Bullet", true);
            hole.putLong("Born", now);
            BloodStains.append(data, hole, now);
            var stain = new WeaponSlice("", Vec3.ZERO, new Vec3(0, 0, 1), 0).save();
            stain.putLong("Born", now);
            BloodStains.append(data, stain, now);
        }
        var marks = BloodStains.read(data);
        var holes = marks.stream().filter(BloodStains.Stain::bullet).toList();
        h.assertTrue(holes.size()==64 && marks.size()==76 && holes.get(0).point().x==1,
                "Bullet capacity, separate stain budget, or oldest-hole eviction failed");
        System.out.println("TACZ_HOLE_CAP_PASS holes=64 stains=12");
        h.succeed();
    }

    @GameTest(template="empty", batch="tacz_exit", timeoutTicks=30)
    public static void caliberDismembermentThreshold(GameTestHelper h) {
        for (var test : java.util.Map.of("545x39", 4, "556x45", 2, "762x39", 1).entrySet()) {
            var victim = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
            for (int i = 1; i <= test.getValue(); i++) {
                h.assertTrue(BulletImpacts.reachesThreshold(Wounds.data(victim), test.getKey()) == (i == test.getValue()),
                        "Wrong dismemberment threshold: " + test.getKey() + " shot " + i);
            }
            victim.discard();
        }
        System.out.println("TACZ_THRESHOLD_PASS 545x39=4 556x45=2 762x39=1");
        h.succeed();
    }

    @GameTest(template="empty", batch="tacz_exit", timeoutTicks=30)
    public static void smallAndLargeCaliber(GameTestHelper h) {
        checkCaliber(h, "556x45", .85F);
        checkCaliber(h, "50bmg", 1.4F);
        h.succeed();
    }

    private static void checkCaliber(GameTestHelper h, String ammo, float scale) {
        var victim = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
        var point = victim.position().add(0, 1, .125);
        var direction = new Vec3(0, 0, 1);
        h.assertTrue(BulletImpacts.caliberScale(ammo)==scale, "Wrong caliber scale: "+ammo);
        BloodStains.bullet(victim, new BloodStains.SurfaceHit(point, direction), direction, .25,
                scale, java.util.UUID.randomUUID());
        var mark = BloodStains.read(BloodStains.data(victim)).get(0);
        h.assertTrue(mark.radius() >= .0225F*scale && mark.radius() <= .0285F*scale,
                "Wrong scaled radius for "+ammo+": "+mark.radius());
        System.out.println("TACZ_CALIBER_PASS ammo="+ammo+" radius="+mark.radius());
        victim.discard();
    }

    @GameTest(template="empty", batch="tacz_exit", timeoutTicks=30)
    public static void bulletExitCoordinates(GameTestHelper h) { runShot(h, false); }

    @GameTest(template="empty", batch="tacz_exit", timeoutTicks=30)
    public static void corpseReceivesBulletBore(GameTestHelper h) { runShot(h, true); }

    private static void runShot(GameTestHelper h, boolean corpse) {
        var victim = h.spawn(EntityType.ZOMBIE, 3, 2, 3);
        victim.setNoAi(true);
        victim.setNoGravity(true);
        h.runAfterDelay(3, () -> {
            try {
                var level = h.getLevel();
                var body = corpse ? Corpses.create(victim, Bones.patch(victim), java.util.Map.of(), 0) : null;
                if (body != null) {
                    body.setNoGravity(true);
                    level.addFreshEntity(body);
                    victim.discard();
                }
                var type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("tacz", "bullet"));
                var bullet = type.create(level);
                var field = bullet.getClass().getDeclaredField("damageAmount");
                field.setAccessible(true);
                var pairType = Class.forName("com.tacz.guns.resource.pojo.data.gun.ExtraDamage$DistanceDamagePair");
                var pair = pairType.getDeclaredConstructor(float.class, float.class).newInstance(100f, 6f);
                var damage = new LinkedList<>();
                damage.add(pair);
                field.set(bullet, damage);
                Vec3 start = victim.position().add(0, 1.25, -2);
                if (body != null) {
                    var torso = CorpseCuts.faces(body, CorpseCuts.armature(body)).stream()
                            .filter(face -> face.region() == Limb.TORSO).flatMap(face -> java.util.stream.Stream.of(
                                    face.triangle().a().point(), face.triangle().b().point(), face.triangle().c().point())).toList();
                    start = CorpseCuts.world(body, torso.stream().reduce(Vec3.ZERO, Vec3::add).scale(1.0 / torso.size())).add(0,0,-2);
                    ((net.minecraft.world.entity.projectile.Projectile)bullet).setOwner(h.makeMockSurvivalPlayer());
                }
                for (var setting : java.util.Map.of("startPos", start, "distanceAmount", 100f).entrySet()) {
                    var member = bullet.getClass().getDeclaredField(setting.getKey());
                    member.setAccessible(true);
                    member.set(bullet, setting.getValue());
                }
                bullet.setPos(start);
                bullet.setDeltaMovement(0, 0, 4);
                level.addFreshEntity(bullet);
                if (body != null) h.assertTrue(body.hurt(level.damageSources().thrown(bullet, null), 6), "Corpse damage callback rejected the projectile");
                else bullet.tick();
                if (body != null) PlayerProjectiles.tick(new net.minecraftforge.event.TickEvent.LevelTickEvent(
                        net.minecraftforge.fml.LogicalSide.SERVER, net.minecraftforge.event.TickEvent.Phase.END, level, () -> true));
                var spots = BloodStains.read(body == null ? BloodStains.data(victim) : body.stains);
                var wound = spots.stream().filter(BloodStains.Stain::bullet).findFirst().orElseThrow();
                Vec3 exit;
                if (body == null) exit = BloodStains.worldPoint(victim, wound);
                else {
                    var joint = CorpseCuts.armature(body).searchJointByName(wound.joint());
                    exit = CorpseCuts.world(body, yesman.epicfight.api.utils.math.OpenMatrix4f.transform(body.frozen[joint.getId()], wound.point()));
                    h.assertTrue(wound.depth() > .012 && !body.isRemoved(), "Missing corpse bore");
                }
                var drops = level.getEntitiesOfClass(BloodDrop.class, victim.getBoundingBox().inflate(3));
                long burstDrops = drops.stream().filter(d -> d.burstMist || d.burstStreak).count();
                h.assertTrue(burstDrops >= 12, "Missing full-sized hit burst: " + burstDrops);
                double error = drops.stream().mapToDouble(d -> d.position().distanceTo(exit)).min().orElseThrow();
                h.assertTrue(exit.z > victim.getZ() && Math.abs(exit.x-start.x)<.002 && Math.abs(exit.y-start.y)<.002,
                        "Exit off the projectile line or on the wrong side: " + exit);
                h.assertTrue(Math.abs(error-.015)<.002, "Unexpected burst spawn offset: " + error);
                System.out.println("TACZ_EXIT_PASS corpse="+corpse+" exit="+exit+" burstOffset="+error+" depth="+wound.depth()+" burstDrops="+burstDrops);
                h.succeed();
            } catch (Exception ex) {
                h.fail(ex.toString());
            }
        });
    }
}





