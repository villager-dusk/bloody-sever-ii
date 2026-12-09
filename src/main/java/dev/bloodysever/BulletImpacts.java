package dev.bloodysever;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BloodySever.ID)
public final class BulletImpacts {
    private static final ResourceLocation TACZ_BULLET = new ResourceLocation("tacz", "bullet");

    static boolean reachesThreshold(net.minecraft.nbt.CompoundTag state, String ammo) {
        int required = switch (ammo.substring(ammo.lastIndexOf('/') + 1)) {
            case "556x45" -> 2;
            case "57x28", "58x42", "6x43", "68x51fury", "762x25", "762x39", "762x51",
                 "762x54", "762x54r", "300blk", "308", "30_06", "338", "9mm", "9x19",
                 "9x39", "357mag", "44mag", "45acp", "45_70", "50ae", "50bmg", "500mag",
                 "12g", "40mm" -> 1;
            default -> 4;
        };
        String key = "CaliberHits" + required;
        int hits = Math.min(required, state.getInt(key) + 1);
        state.putInt(key, hits);
        return hits >= required;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) return;
        var victim = event.getEntity();
        var bullet = event.getSource().getDirectEntity();
        if (victim.level().isClientSide || event.getAmount() <= 0
                || bullet == null || !TACZ_BULLET.equals(EntityType.getKey(bullet.getType()))) return;

        var stains = BloodStains.data(victim);
        if (stains.hasUUID("LastBullet") && stains.getUUID("LastBullet").equals(bullet.getUUID())) return;
        Vec3 start = bullet.position();
        Vec3 velocity = bullet.getDeltaMovement();
        if (velocity.lengthSqr() < 1e-8) return;
        Vec3 direction = velocity.normalize();
        Vec3 end = start.add(velocity);
        var entry = BloodStains.surface(victim, start, end);
        if (entry == null) {
            var contact = victim.getBoundingBox().clip(start, end)
                    .orElseGet(() -> victim.getBoundingBox().getCenter());
            burstOnce(victim, stains, bullet.getUUID(), contact, direction.scale(-1));
            return;
        }

        // Trace backward from beyond the body to find the far-side surface.
        double depth = victim.getBoundingBox().getSize() * 3 + 1;
        Vec3 beyond = entry.point().add(direction.scale(depth));
        var exit = BloodStains.surface(victim, beyond, entry.point().add(direction.scale(.005)));
        if (exit == null || exit.point().subtract(entry.point()).dot(direction) < .012) {
            burstOnce(victim, stains, bullet.getUUID(), entry.point(), entry.normal());
            return;
        }
        var level = (ServerLevel) victim.level();
        Blood.spray(level, victim, entry.point().add(entry.normal().scale(.025)), entry.normal(), 5, .24);
        boolean rupture = false;
        var attacker=AttackContact.owner(event.getSource());
        if (attacker != null
                && (!(victim instanceof net.minecraft.world.entity.player.Player) || SeverConfig.PLAYERS.get())) {
            rupture = reachesThreshold(Wounds.data(victim), ammoPath(bullet))
                    && victim.getRandom().nextDouble() < SeverConfig.CHANCE.get();
        }
        burstOnce(victim, stains, bullet.getUUID(), exit.point(), direction.scale(.75).add(exit.normal().scale(.25)).normalize());
        BloodStains.bullet(victim, exit, direction, exit.point().distanceTo(entry.point()), caliberScale(bullet) * (rupture ? 5F : 1F), bullet.getUUID());

    }

    private static void burstOnce(LivingEntity victim, net.minecraft.nbt.CompoundTag stains,
                                  java.util.UUID bulletId, Vec3 point, Vec3 normal) {
        stains.putUUID("LastBullet", bulletId);
        victim.getPersistentData().put(BloodStains.KEY, stains);
        var level = (ServerLevel) victim.level();
        Blood.bulletBurst(level, victim, point, normal);
        CutFeedback.gunHit(level, point, victim);
    }
    static boolean isGunDamage(DamageSource source) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("tacz")) return false;
        return isBullet(source.getDirectEntity()) || source.typeHolder().unwrapKey().map(key ->
                key.location().getNamespace().equals("tacz") && key.location().getPath().startsWith("bullet")).orElse(false);
    }

    static boolean isBullet(net.minecraft.world.entity.Entity entity) {
        return entity != null && net.minecraftforge.fml.ModList.get().isLoaded("tacz")
                && TACZ_BULLET.equals(EntityType.getKey(entity.getType()));
    }

    static boolean corpseImpact(SeveredLimb body, net.minecraft.world.entity.Entity bullet, Vec3 start, Vec3 end) {
        if (!(body.level() instanceof ServerLevel level) || !SeverConfig.ENTITY_BLOOD.get()
                || body.vanillaFallback || body.isRemoved()) return false;
        if (body.stains.hasUUID("LastBullet") && body.stains.getUUID("LastBullet").equals(bullet.getUUID())) return true;
        var arm = CorpseCuts.armature(body);
        if (arm == null) return false;
        Vec3 origin = CorpseCuts.local(body, start);
        Vec3 segment = CorpseCuts.local(body, end).subtract(origin);
        double length = segment.length();
        if (length < 1e-6) return false;
        Vec3 axis = segment.scale(1 / length);
        double entry = Double.POSITIVE_INFINITY;
        double exit = -1;
        Limb region = null;
        Vec3 normal = Vec3.ZERO;
        for (var face : CorpseCuts.faces(body, arm)) {
            var triangle = face.triangle();
            var a = triangle.a().point();
            var b = triangle.b().point();
            var c = triangle.c().point();
            double distance = Bones.rayTriangle(origin, axis, a, b, c);
            if (distance < 0) continue;
            if (distance <= length) entry = Math.min(entry, distance);
            if (distance > exit) {
                exit = distance;
                region = face.region();
                normal = b.subtract(a).cross(c.subtract(a)).normalize();
            }
        }
        if (region == null || !Double.isFinite(entry) || exit - entry < .012) return false;
        if (normal.dot(axis) < 0) normal = normal.scale(-1);
        String driver = ModelAnatomy.supports(arm) ? ModelAnatomy.root(arm, region) : region.root;
        var joint = arm.searchJointByName(driver);
        if (joint == null || joint.getId() >= body.frozen.length) return false;
        var inverse = yesman.epicfight.api.utils.math.OpenMatrix4f.invert(body.frozen[joint.getId()], null);
        if (inverse == null) return false;
        Vec3 point = origin.add(axis.scale(exit));
        Vec3 local = yesman.epicfight.api.utils.math.OpenMatrix4f.transform(inverse, point);
        Vec3 localAxis = WeaponSlice.direction(inverse, axis);
        var tag = new WeaponSlice(driver, local, WeaponSlice.direction(inverse, normal), 0).save();
        tag.putDouble("AX", localAxis.x);
        tag.putDouble("AY", localAxis.y);
        tag.putDouble("AZ", localAxis.z);
        tag.putDouble("Depth", exit - entry);
        tag.putBoolean("Bullet", true);
        tag.putFloat("Radius", (.045F + level.random.nextFloat() * .012F) * .5F * caliberScale(bullet));
        tag.putLong("Born", level.getGameTime());
        BloodStains.append(body.stains, tag, level.getGameTime());
        body.stains.putUUID("LastBullet", bullet.getUUID());
        var packet = new EffectPackets.Stains(body.getId(), body.getUUID(), body.stains.copy());
        for (var player : level.players()) if (player.distanceToSqr(body) < 4096) Network.effect(player, packet);
        body.bulletEntryBlood(CorpseCuts.world(body, origin.add(axis.scale(entry))),
                RigidBody.rotate(axis.scale(-1), body.getYRot(), body.getXRot(), body.roll()));
        body.bulletBlood(CorpseCuts.world(body, point), RigidBody.rotate(normal, body.getYRot(), body.getXRot(), body.roll()));
        return true;
    }

    private static float caliberScale(net.minecraft.world.entity.Entity bullet) {
        return caliberScale(ammoPath(bullet));
    }

    private static String ammoPath(net.minecraft.world.entity.Entity bullet) {
        try {
            if (bullet.getClass().getMethod("getAmmoId").invoke(bullet) instanceof ResourceLocation ammo) {
                return ammo.getPath();
            }
        } catch (ReflectiveOperationException ignored) {
            // Older TaCZ versions can omit the ammo accessor.
        }
        return "";
    }

    static float caliberScale(String ammo) {
        return switch (ammo.substring(ammo.lastIndexOf('/') + 1)) {
            case "46x30", "22wmr" -> .75F;
            case "545x39", "556x45", "57x28", "58x42", "6x43" -> .85F;
            case "9mm", "357mag", "9x19", "9x39" -> 1.15F;
            case "45acp", "45_70", "44mag" -> 1.25F;
            case "50ae", "50bmg", "500mag", "12g" -> 1.4F;
            case "40mm" -> 1.6F;
            default -> 1;
        };
    }
}
