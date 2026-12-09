package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.api.utils.math.*;

@GameTestHolder(BloodySever.ID) @PrefixGameTestTemplate(false)
public final class SegmentConnectionGameTests {
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void upperBodyCutKeepsPelvisAndFragmentsKeepTheirWorldCoordinates(GameTestHelper h){upperBody(h,false);}
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void upperBodyCutAfterLegCutDoesNotApplySupportOffsetTwice(GameTestHelper h){upperBody(h,true);}
    private static void upperBody(GameTestHelper h,boolean shortened){
        var z=h.spawn(EntityType.HUSK,3,3,3);z.setNoAi(true);z.setNoGravity(true);
        h.runAtTickTime(5,()->{boolean precise=SeverConfig.WEAPON_CUTS.get(),multi=SeverConfig.MULTI_CUTS.get();try{
            SeverConfig.WEAPON_CUTS.set(true);SeverConfig.MULTI_CUTS.set(true);
            if(shortened)h.assertTrue(SeverEvents.sever(z,Limb.LEFT_LEG,null,WeaponTrajectory.at(z,Limb.LEFT_LEG,z.position().add(0,.42,0),new Vec3(0,-1,0),.5)),"Leg setup failed");
            var previous=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(10),e->z.getUUID().equals(e.sourceUuid)).stream().map(Entity::getUUID).collect(java.util.stream.Collectors.toSet());
            double oldDrop=BodySupport.drop(z);var slice=WeaponTrajectory.at(z,Limb.TORSO,z.position().add(0,1.1-oldDrop,0),new Vec3(0,1,0),.5);var prepared=CutVolumes.prepare(z,Limb.TORSO,slice);h.assertTrue(prepared!=null,"Upper cut failed to prepare");
            var patch=Bones.patch(z);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(1),false);var planes=CutMesh.planes(prepared.operation(),arm,poses);var input=CutVolumes.remaining(z);
            var expected=new ArrayList<CutMesh.Face>(CutMesh.clip(input,planes,true,true));expected.addAll(CutMesh.clip(input,planes,false,true).stream().filter(f->(f.segment()&prepared.operation().detachedSegments())!=0).toList());
            var world=new ArrayList<Vec3>();var model=Bones.modelWorld(patch,1);for(var f:expected)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c()))world.add(z.position().add(0,-oldDrop,0).add(OpenMatrix4f.transform(model,v.point())));
            h.assertTrue(SeverEvents.sever(z,Limb.TORSO,null,slice),"Actual upper cut failed");
            h.assertTrue(CutVolumes.remaining(z).stream().anyMatch(f->f.segment()==BodySegments.bit(Limb.TORSO,0)),"Upper cut detached the pelvis instead of upper body");
            h.assertTrue(Math.abs(BodySupport.drop(z)-oldDrop)<1E-4,"Upper cut instantly changed body support height");
            var actual=new ArrayList<Vec3>();for(var part:h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(10),e->z.getUUID().equals(e.sourceUuid) && !previous.contains(e.getUUID())))for(var f:CorpseCuts.faces(part,arm))for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c()))actual.add(CorpseCuts.world(part,v.point()));
            h.assertTrue(!actual.isEmpty(),"No upper-body fragments spawned");
            for(int axis=0;axis<3;axis++){int a=axis;var expectedRange=world.stream().mapToDouble(v->a==0?v.x:a==1?v.y:v.z).summaryStatistics();var actualRange=actual.stream().mapToDouble(v->a==0?v.x:a==1?v.y:v.z).summaryStatistics();h.assertTrue(Math.abs(expectedRange.getMin()-actualRange.getMin())<1E-4 && Math.abs(expectedRange.getMax()-actualRange.getMax())<1E-4,"Fragment teleported while changing its pivot, axis="+axis);}
            h.succeed();
        }finally{SeverConfig.WEAPON_CUTS.set(precise);SeverConfig.MULTI_CUTS.set(multi);}});
    }
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void waistCutDropsWholeUncrossedHeadWhenItsSupportIsRemoved(GameTestHelper h){
        var z=h.spawn(EntityType.HUSK,3,3,3);h.runAtTickTime(5,()->{
            boolean multi=SeverConfig.MULTI_CUTS.get();try{
                SeverConfig.MULTI_CUTS.set(false);var arm=Bones.patch(z).getArmature();var poses=bind(arm);
                var input=CutVolumes.posed(arm,poses,0,new net.minecraft.nbt.CompoundTag());h.assertTrue(MaterialConnections.segmentGroups(input).size()==1,"Torso fixture is not connected");
                var inverse=OpenMatrix4f.invert(poses[arm.searchJointByName("Torso").getId()],null);
                var slice=new WeaponSlice("Torso",OpenMatrix4f.transform(inverse,new Vec3(0,1.4,0)),WeaponSlice.direction(inverse,new Vec3(0,1,0)),0);
                var split=CutBalance.choose(input,arm,poses,Limb.TORSO,slice,false,l->true);h.assertTrue(split!=null,"Waist cut rejected");
                h.assertTrue(!split.operation().planes().containsKey(Limb.HEAD) && (split.operation().detachedRemainders()&Limb.HEAD.bit())!=0,"Uncrossed head still floats after losing its torso support");
                var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.initializeCorpse(z,Bones.patch(z));body.frozen=poses;h.getLevel().addFreshEntity(body);
                var next=CorpseCuts.dissect(body,Limb.TORSO,new PlanarCut.Plane(new Vec3(0,1.4,0),new Vec3(0,1,0)),true);h.assertTrue(next!=null,"Actual corpse split failed");
                var parts=h.getLevel().getEntitiesOfClass(SeveredLimb.class,body.getBoundingBox().inflate(6),e->z.getUUID().equals(e.sourceUuid));
                double volume=parts.stream().mapToDouble(e->CutBalance.volume(CorpseCuts.faces(e,arm))).sum();h.assertTrue(Math.abs(volume-CutBalance.volume(input))<1E-5,"Whole orphan transfer duplicated or lost material");
                h.assertTrue(parts.stream().anyMatch(e->e.materialMask==Limb.HEAD.bit()),"Whole unsupported head did not get its own body");h.succeed();
            }finally{SeverConfig.MULTI_CUTS.set(multi);}
        });
    }
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void freshLivingFragmentsShareTheirSourcesSwingProtection(GameTestHelper h){
        var z=h.spawn(EntityType.HUSK,3,3,3);h.runAtTickTime(5,()->{
            boolean mode=SeverConfig.WEAPON_CUTS.get();try{
                SeverConfig.WEAPON_CUTS.set(false);var player=h.makeMockSurvivalPlayer();player.setPos(z.position().add(0,0,-1.5));CorpseCuts.begin(player);
                h.assertTrue(SeverEvents.sever(z,Limb.LEFT_ARM,player),"Actual living sever failed");
                var parts=h.getLevel().getEntitiesOfClass(SeveredLimb.class,z.getBoundingBox().inflate(6),e->z.getUUID().equals(e.sourceUuid));h.assertTrue(!parts.isEmpty(),"No fresh fragments");
                for(var part:parts)h.assertTrue(z.getUUID().equals(part.corpseKey) && CorpseCuts.cutInCurrentSwing(player,part.corpseKey),"Fresh fragment can be cut again by the swing that created it");
                CorpseCuts.begin(player);h.assertTrue(!CorpseCuts.cutInCurrentSwing(player,z.getUUID()),"A later attack cannot cut the fragment");h.succeed();
            }finally{SeverConfig.WEAPON_CUTS.set(mode);}
        });
    }
    private static OpenMatrix4f[] bind(yesman.epicfight.api.model.Armature arm){var p=new OpenMatrix4f[arm.getJointNumber()];for(int i=0;i<p.length;i++)p[i]=OpenMatrix4f.invert(arm.searchJointById(i).getToOrigin(),null);return p;}
    private static void folded(GameTestHelper h,Limb region,double jointY,double cutY){
        var z=h.spawn(EntityType.HUSK,3,3,3);z.setNoAi(true);
        h.runAtTickTime(5,()->{
            var arm=Bones.patch(z).getArmature();var poses=bind(arm);int lower=arm.searchJointByName(region.end).getId();
            poses[lower]=OpenMatrix4f.mulMatrices(OpenMatrix4f.createTranslation(0,(float)jointY,0),OpenMatrix4f.createRotatorDeg(130,new Vec3f(1,0,0)),OpenMatrix4f.createTranslation(0,(float)-jointY,0),poses[lower]);
            var input=CutVolumes.posed(arm,poses,0,new net.minecraft.nbt.CompoundTag());
            h.assertTrue(MaterialConnections.segmentGroups(input).size()==1,"Fixture must be connected before slicing");
            var driver=arm.searchJointByName(region.root);var inverse=OpenMatrix4f.invert(poses[driver.getId()],null);var slice=new WeaponSlice(region.root,OpenMatrix4f.transform(inverse,new Vec3(0,cutY,0)),WeaponSlice.direction(inverse,new Vec3(0,-1,0)),0);
            var split=CutBalance.choose(input,arm,poses,region,slice,false,l->true);h.assertTrue(split!=null,"Folded slice was rejected");
            int lowerBit=BodySegments.bit(region,1);
            h.assertTrue((split.operation().detachedSegments()&lowerBit)!=0,"Disconnected lower segment was retained on living body");
            h.assertTrue(split.kept().stream().noneMatch(f->(f.segment()&lowerBit)!=0),"Floating shin/forearm remains attached");
            var negative=CutMesh.clip(input,CutMesh.planes(split.operation(),arm,poses),false,true);
            var orphans=negative.stream().filter(f->(f.segment()&split.operation().detachedSegments())!=0).toList();
            h.assertTrue(Math.abs(CutBalance.volume(input)-CutBalance.volume(split.kept())-CutBalance.volume(split.removed())-CutBalance.volume(orphans))<1E-5,"Segment transfer lost or duplicated volume");
            var tag=CutHistory.appended(new net.minecraft.nbt.CompoundTag(),split.operation());h.assertTrue(CutHistory.read(tag).get(0).detachedSegments()==split.operation().detachedSegments(),"Saved cut lost lower-segment removal");h.succeed();
        });
    }
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void foldedShinFallsWhenThighConnectionIsCut(GameTestHelper h){folded(h,Limb.LEFT_LEG,.375,.68);}
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void foldedRightShinFallsWhenThighConnectionIsCut(GameTestHelper h){folded(h,Limb.RIGHT_LEG,.375,.68);}
    @GameTest(template="empty",batch="segment_connections",timeoutTicks=30)
    public static void disconnectedHalvesOfSameLimbGetDifferentBodies(GameTestHelper h){
        var z=h.spawn(EntityType.HUSK,3,3,3);h.runAtTickTime(5,()->{
            var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());var arm=Bones.patch(z).getArmature();body.initializeCorpse(z,Bones.patch(z));body.frozen=bind(arm);body.materialMask=Limb.LEFT_LEG.bit();
            int lower=arm.searchJointByName(Limb.LEFT_LEG.end).getId();body.frozen[lower]=OpenMatrix4f.mul(OpenMatrix4f.createTranslation(0,-.3F,0),body.frozen[lower],null);
            var parts=FragmentPieces.split(body,arm);h.assertTrue(parts.size()==2,"Disconnected thigh and shin still share a rigid body");h.assertTrue((parts.get(0).segmentMask&parts.get(1).segmentMask)==0,"Bodies duplicate segment material");
            for(var part:parts){var t=new net.minecraft.nbt.CompoundTag();part.saveWithoutId(t);var saved=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());saved.load(t);h.assertTrue(saved.segmentMask==part.segmentMask,"Save/load lost segment selection");}
            h.succeed();
        });
    }
}
