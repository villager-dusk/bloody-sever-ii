package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class FragmentConnectionGameTests {
    private static net.minecraft.world.entity.monster.Zombie mob(GameTestHelper h){var z=h.spawn(EntityType.ZOMBIE,3,3,3);z.setNoAi(true);z.setNoGravity(true);z.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));return z;}
    @GameTest(template="empty",batch="fragment_connections",timeoutTicks=20)
    public static void incompatibleSavedSkeletonSkipsConnectivityRepairSafely(GameTestHelper h){var z=mob(h);h.runAtTickTime(5,()->{var part=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());part.frozen=new yesman.epicfight.api.utils.math.OpenMatrix4f[1];var result=FragmentPieces.split(part,Bones.patch(z).getArmature());h.assertTrue(result.size()==1 && result.get(0)==part && part.connectionsChecked,"Mismatched old skeleton was not skipped safely");h.succeed();});}
    @GameTest(template="empty",batch="fragment_connections",timeoutTicks=30)
    public static void oneSweepDetachesTwoLegsAsIndependentPhysicalEntities(GameTestHelper h){
        var z=mob(h);h.runAtTickTime(5,()->{boolean multi=SeverConfig.MULTI_CUTS.get();try{SeverConfig.MULTI_CUTS.set(true);
            var slice=WeaponTrajectory.at(z,Limb.LEFT_LEG,z.position().add(0,.42,0),new Vec3(0,-1,0),.5);
            var prepared=CutVolumes.prepare(z,Limb.LEFT_LEG,slice);h.assertTrue(prepared!=null,"Leg cut fixture failed");var patch=Bones.patch(z);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);
            double expected=CutBalance.volume(CutMesh.clip(CutVolumes.remaining(z),CutMesh.planes(prepared.operation(),arm,poses),true,true));
            h.assertTrue(SeverEvents.sever(z,Limb.LEFT_LEG,null,slice),"Actual living cut failed");
            var parts=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(7),p->z.getUUID().equals(p.sourceUuid));
            h.assertTrue(parts.size()==2,"Two separate lower legs still share one body: "+parts.size());int union=0;double volume=0;
            for(var part:parts){var material=CorpseCuts.faces(part,arm);h.assertTrue(MaterialConnections.groups(material).size()==1,"A detached body still contains disconnected regions");h.assertTrue((union&part.materialMask)==0,"Split duplicated a region");union|=part.materialMask;volume+=CutBalance.volume(material);h.assertTrue(part.armor.get(EquipmentSlot.FEET).is(Items.IRON_BOOTS),"Split lost visual boots");}
            h.assertTrue((union&(Limb.LEFT_LEG.bit()|Limb.RIGHT_LEG.bit()))==(Limb.LEFT_LEG.bit()|Limb.RIGHT_LEG.bit()),"Split lost a leg");
            h.assertTrue(Math.abs(volume-expected)<1E-5,"Split created or destroyed material: "+volume+" / "+expected);
            parts.get(0).setDeltaMovement(.2,0,0);parts.get(1).setDeltaMovement(Vec3.ZERO);h.assertTrue(parts.get(0).getDeltaMovement().x!=parts.get(1).getDeltaMovement().x,"Parts share physical velocity");h.succeed();
        }finally{SeverConfig.MULTI_CUTS.set(multi);}});
    }
    @GameTest(template="empty",batch="fragment_connections",timeoutTicks=30)
    public static void intactTorsoAttachmentsRemainTogether(GameTestHelper h){var z=mob(h);h.runAtTickTime(5,()->{var faces=CutVolumes.remaining(z);h.assertTrue(MaterialConnections.groups(faces).size()==1,"Intact shoulder/hip/neck connections were broken");h.succeed();});}
    @GameTest(template="empty",batch="fragment_connections",timeoutTicks=30)
    public static void recuttingCompoundFragmentSplitsDisconnectedRetainedMaterialToo(GameTestHelper h){var z=mob(h);h.runAtTickTime(5,()->{boolean multi=SeverConfig.MULTI_CUTS.get();try{SeverConfig.MULTI_CUTS.set(true);
        var cut=WeaponTrajectory.at(z,Limb.LEFT_LEG,z.position().add(0,.42,0),new Vec3(0,-1,0),.5);var result=CutVolumes.prepare(z,Limb.LEFT_LEG,cut);h.assertTrue(result!=null,"Compound fixture failed");
        var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.initializeFragment(z,Limb.LEFT_LEG,result.operation().planes().get(Limb.LEFT_LEG),result.operation(),Wounds.data(z).getCompound("Slices"),Wounds.mask(z),result.center());var arm=Bones.patch(z).getArmature();RigidBody.configure(body,arm);body.connectionsChecked=true;body.age=240;body.corpseCuts=2;h.getLevel().addFreshEntity(body);
        var material=CorpseCuts.faces(body,arm);double before=CutBalance.volume(material);var points=material.stream().filter(f->f.region()==Limb.LEFT_LEG).flatMap(f->java.util.stream.Stream.of(f.triangle().a().point(),f.triangle().b().point(),f.triangle().c().point())).toList();Vec3 center=points.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/points.size());
        SeverConfig.MULTI_CUTS.set(false);var next=CorpseCuts.dissect(body,Limb.LEFT_LEG,new PlanarCut.Plane(center,new Vec3(0,1,0)),true);h.assertTrue(next!=null && body.isRemoved(),"Compound recut failed");
        var pieces=h.getLevel().getEntitiesOfClass(SeveredLimb.class,body.getBoundingBox().inflate(7),p->z.getUUID().equals(p.sourceUuid));double after=0;
        h.assertTrue(pieces.size()==3,"Recut kept two unconnected regions together: "+pieces.size());
        for(var piece:pieces){var faces=CorpseCuts.faces(piece,arm);h.assertTrue(MaterialConnections.groups(faces).size()==1,"A replacement still contains unconnected regions");after+=CutBalance.volume(faces);h.assertTrue(piece.age==240 && piece.corpseCuts==3,"Recut lost age/count");}
        h.assertTrue(Math.abs(after-before)<1E-5,"Recut component split duplicated or lost material");h.succeed();
    }finally{SeverConfig.MULTI_CUTS.set(multi);}});}
    @GameTest(template="empty",batch="fragment_connections",timeoutTicks=30)
    public static void savedOldMultiLegFragmentsRepairOnceWithoutResettingAgeOrCuts(GameTestHelper h){var z=mob(h);h.runAtTickTime(5,()->{boolean multi=SeverConfig.MULTI_CUTS.get();try{SeverConfig.MULTI_CUTS.set(true);
        var slice=WeaponTrajectory.at(z,Limb.LEFT_LEG,z.position().add(0,.42,0),new Vec3(0,-1,0),.5);var result=CutVolumes.prepare(z,Limb.LEFT_LEG,slice);h.assertTrue(result!=null,"Saved fixture failed");
        var source=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());source.initializeFragment(z,Limb.LEFT_LEG,result.operation().planes().get(Limb.LEFT_LEG),result.operation(),Wounds.data(z).getCompound("Slices"),Wounds.mask(z),result.center());RigidBody.configure(source,Bones.patch(z).getArmature());source.age=240;source.corpseCuts=2;
        var tag=new net.minecraft.nbt.CompoundTag();source.saveWithoutId(tag);tag.remove("ConnectionsChecked");tag.remove("UUID");var old=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());old.load(tag);h.getLevel().addFreshEntity(old);old.tick();
        h.assertTrue(old.isRemoved(),"Old glued fragment was not repaired");var parts=h.getLevel().getEntitiesOfClass(SeveredLimb.class,old.getBoundingBox().inflate(6),p->z.getUUID().equals(p.sourceUuid));h.assertTrue(parts.size()==2,"Old fragment did not become two independent legs");
        for(var part:parts){h.assertTrue(part.connectionsChecked && part.age==241 && part.corpseCuts==2,"Repair reset age or cutting counter");var saved=new net.minecraft.nbt.CompoundTag();part.saveWithoutId(saved);var clone=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());clone.load(saved);h.assertTrue(clone.connectionsChecked && clone.materialMask==part.materialMask,"Component split not retained in save");}
        h.succeed();
    }finally{SeverConfig.MULTI_CUTS.set(multi);}});}
}
