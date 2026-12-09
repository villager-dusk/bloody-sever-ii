package dev.bloodysever;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
/** Universal physical/skill contact. Only damage attributable to a player is accepted. */
public final class AttackContact {
    private record Contact(Projectile projectile,Vec3 point){}
    private static final ThreadLocal<java.util.ArrayDeque<Contact>> CONTACTS=ThreadLocal.withInitial(java.util.ArrayDeque::new);
    public static void begin(Projectile shot,HitResult hit){CONTACTS.get().push(new Contact(shot,hit.getLocation()));}
    public static void end(){var contacts=CONTACTS.get();if(!contacts.isEmpty())contacts.pop();if(contacts.isEmpty())CONTACTS.remove();}
    public static Entity direct(DamageSource damage){if(damage==null)return null;var contact=CONTACTS.get().peek();if(contact!=null && contact.projectile.getOwner() instanceof Player p && (damage.getEntity()==p || damage.getDirectEntity()==p || damage.getEntity()==null))return contact.projectile;return damage.getDirectEntity();}
    public static Player owner(DamageSource damage){if(damage.getEntity() instanceof Player p)return p;if(direct(damage) instanceof Projectile projectile && projectile.getOwner() instanceof Player p)return p;return damage.getDirectEntity() instanceof Player p?p:null;}
    public static boolean remote(DamageSource damage,Player p){return damage!=null && direct(damage)!=p;}
    public static Vec3 point(DamageSource damage,Vec3 fallback){var contact=CONTACTS.get().peek();var direct=direct(damage);return contact!=null && direct==contact.projectile?contact.point:direct!=null?direct.position():fallback;}
    public static Vec3 direction(DamageSource damage,Player p,Vec3 target){
        var direct=direct(damage);if(direct!=null && direct!=p && direct.getDeltaMovement().lengthSqr()>.0001)return direct.getDeltaMovement().normalize();var origin=damage==null?null:damage.getSourcePosition();if(origin!=null && direct!=p)return target.subtract(origin).normalize();return p.getLookAngle();
    }
    public static Vec3 normal(DamageSource damage,Player p,Vec3 point){var direction=direction(damage,p,point);if(remote(damage,p))return direction.lengthSqr()>1E-8?direction:new Vec3(0,1,0);var right=direction.cross(new Vec3(0,1,0));return right.lengthSqr()<.001?new Vec3(1,0,0):right.cross(direction).normalize();}
    public static Limb nearest(LivingEntity victim,DamageSource damage,Player p){if(!remote(damage,p)){var hit=Bones.selectHit(p,victim,CutHistory.selectionMask(victim));return hit==null?null:hit.limb();}Vec3 point=point(damage,victim.getBoundingBox().getCenter());Limb best=null;double distance=Double.MAX_VALUE;for(var l:Limb.values())if(CutHistory.available(victim,l)){Vec3 center=Bones.nativeSkeleton(victim)?Bones.limbCenter(Bones.patch(victim),l,1):FallbackAnatomy.center(victim,l);double d=center.distanceToSqr(point);if(d<distance){distance=d;best=l;}}return best;}
    public static BloodStains.SurfaceHit projectileHit(LivingEntity victim, DamageSource damage) {
        if (!(direct(damage) instanceof Projectile projectile)) return null;
        Vec3 motion = projectile.getDeltaMovement();
        if (motion.lengthSqr() < 1e-8) return null;
        Vec3 axis = motion.normalize();
        Vec3 contact = point(damage, projectile.position());
        Vec3 start = contact.subtract(axis.scale(.24));
        Vec3 end = contact.add(axis.scale(Math.max(.85, motion.length())));
        return BloodStains.surface(victim, start, end);
    }
    public static boolean cut(LivingEntity victim,Limb limb,Player p,DamageSource damage){
        if(ModelAnatomy.supports(victim))return ModelCuts.sever(victim,limb,p);
        if(!Bones.nativeSkeleton(victim) || !CutHistory.available(victim,limb))return false;var patch=Bones.patch(victim);var vertices=CutVolumes.remaining(victim).stream().filter(f->f.region()==limb).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();if(vertices.isEmpty())return false;
        Vec3 center=vertices.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/vertices.size());center=victim.position().add(0,-BodySupport.drop(victim),0).add(yesman.epicfight.api.utils.math.OpenMatrix4f.transform(Bones.modelWorld(patch,1),center));
        for(var n:remote(damage,p)?java.util.List.of(normal(damage,p,center)):java.util.List.of(normal(damage,p,center),new Vec3(0,1,0),new Vec3(1,0,0),new Vec3(0,0,1))){var slice=WeaponTrajectory.at(victim,limb,center,n,.5);if(slice!=null && SeverEvents.sever(victim,limb,p,slice))return true;}return false;
    }
}
