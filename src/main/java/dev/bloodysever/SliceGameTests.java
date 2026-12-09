package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class SliceGameTests {
    private static void check(GameTestHelper h,boolean value,String message){if(!value)h.fail(message);}
    private static PlanarCut.Vertex v(Vec3 p){return new PlanarCut.Vertex(p,new Vec3(0,1,0),(p.x+1)/2,(p.z+1)/2);}
    private static List<PlanarCut.Triangle> cube(Vec3 center){
        Vec3[] p=new Vec3[8];for(int i=0;i<8;i++)p[i]=center.add((i&1)==0?-1:1,(i&2)==0?-1:1,(i&4)==0?-1:1);
        int[][] faces={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
        List<PlanarCut.Triangle> output=new ArrayList<>();for(int[] face:faces){output.add(new PlanarCut.Triangle(v(p[face[0]]),v(p[face[1]]),v(p[face[2]])));output.add(new PlanarCut.Triangle(v(p[face[0]]),v(p[face[2]]),v(p[face[3]])));}return output;
    }
    private static double area(PlanarCut.Triangle t){return t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length()/2;}
    @GameTest(template="empty",timeoutTicks=20)
    public static void complementarySlantedCutsHaveClosedCapsAndInterpolatedUvs(GameTestHelper h){
        var mesh=cube(Vec3.ZERO);var random=new Random(71925);
        for(int i=0;i<24;i++){
            Vec3 n=new Vec3(random.nextDouble()-.5,random.nextDouble()-.5,random.nextDouble()-.5).normalize();
            var plane=new PlanarCut.Plane(new Vec3(0,(i-12)*.025,0),n);List<PlanarCut.Segment> edges=new ArrayList<>();double total=0;
            for(var t:mesh){
                for(boolean positive:new boolean[]{false,true})for(var piece:PlanarCut.triangles(PlanarCut.clip(t.a(),t.b(),t.c(),plane,positive))){
                    total+=area(piece);
                    for(var point:List.of(piece.a(),piece.b(),piece.c())){check(h,(positive?1:-1)*plane.distance(point.point())>=-1E-6,"Clipped triangle crosses cut plane");check(h,Math.abs(point.u()-(point.point().x+1)/2)<1E-7,"UV not interpolated at cut");}
                }
                var edge=PlanarCut.intersection(t.a(),t.b(),t.c(),plane);if(edge!=null)edges.add(edge);
            }
            check(h,Math.abs(total-24)<1E-6,"Complementary cuts lost or duplicated surface area");
            for(Vec3 outward:List.of(n,n.scale(-1))){var caps=PlanarCut.caps(edges,outward);check(h,!caps.isEmpty(),"Open cross section at angle "+i);for(var cap:caps)check(h,cap.b().point().subtract(cap.a().point()).cross(cap.c().point().subtract(cap.a().point())).dot(outward)>0,"Cap winding faces inward");}
        }
        List<PlanarCut.Segment> edges=new ArrayList<>();
        for(Vec3 center:List.of(new Vec3(-3,0,0),new Vec3(3,0,0)))for(var t:cube(center)){var edge=PlanarCut.intersection(t.a(),t.b(),t.c(),new PlanarCut.Plane(Vec3.ZERO,new Vec3(0,1,0)));if(edge!=null)edges.add(edge);}
        check(h,Math.abs(PlanarCut.caps(edges,new Vec3(0,1,0)).stream().mapToDouble(SliceGameTests::area).sum()-8)<1E-6,"Separate loops incorrectly bridged");h.succeed();
    }
    private static net.minecraft.world.entity.monster.Zombie zombie(GameTestHelper h,int x){var z=h.spawn(EntityType.ZOMBIE,x,2,2);z.setNoAi(true);z.setNoGravity(true);z.setBaby(false);z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);z.setHealth(200);return z;}
    @GameTest(template="empty",timeoutTicks=30)
    public static void partialCutKeepsJointFrameAndSurvivesSaveSpawnAndNetwork(GameTestHelper h){
        var target=zombie(h,2);
        h.runAtTickTime(5,()->{
            var patch=Bones.patch(target);Vec3 elbow=Bones.world(patch,"Hand_L",1),wrist=Bones.world(patch,"Tool_L",1),point=elbow.lerp(wrist,.45);
            var cut=WeaponTrajectory.at(target,Limb.LEFT_ARM,point,new Vec3(.5,-1,.2),.75);
            check(h,cut!=null && "Hand_L".equals(cut.driver()),"Forearm cut must follow lower arm");
            check(h,SeverEvents.sever(target,Limb.LEFT_ARM,null,cut),"Partial sever failed");
            var frame=BodySupport.cut(target,Limb.LEFT_ARM,1,false);check(h,frame.center().distanceToSqr(point.add(0,-BodySupport.drop(target),0))<1E-8,"Slice plane moved to shoulder");
            var drop=h.getLevel().getEntitiesOfClass(SeveredLimb.class,target.getBoundingBox().inflate(5),d->target.getUUID().equals(d.sourceUuid)).get(0);
            check(h,drop.slice!=null && drop.normal.dot(frame.normal())<-.999,"Opposite side does not spray outward");
            var tag=new CompoundTag();drop.saveWithoutId(tag);var restored=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());restored.load(tag);
            check(h,restored.slice.save().equals(cut.save()),"Slice lost in limb save");
            var data=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try{drop.writeSpawnData(data);restored.readSpawnData(data);check(h,restored.slice.save().equals(cut.save()),"Slice lost in limb spawn");
                data.clear();var state=new Network.State(target.getId(),target.getUUID(),Wounds.mask(target),Wounds.data(target).getCompound("Slices"));Network.State.encode(state,data);var decoded=Network.State.decode(data);check(h,decoded.slices().equals(state.slices()),"Body plane missing from network");
            }finally{data.release();}
            Vec3 before=frame.center();target.setPos(target.position().add(0,1,0));check(h,BodySupport.cut(target,Limb.LEFT_ARM,1,false).center().distanceToSqr(before.add(0,1,0))<1E-8,"Bleeding plane does not follow entity");
            Wounds.clear(target);check(h,WeaponSlice.get(target,Limb.LEFT_ARM)==null,"Heal retained clipping plane");h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void animatedWeaponSweepControlsNewCutsOnlyWhenEnabled(GameTestHelper h){
        var attacker=h.makeMockSurvivalPlayer();attacker.setPos(h.absoluteVec(new Vec3(3,2,4)));attacker.setItemSlot(EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        var target=zombie(h,3);var oldTarget=zombie(h,6);
        h.runAtTickTime(5,()->{
            boolean previous=SeverConfig.WEAPON_CUTS.get();
            try{
                var attack=yesman.epicfight.gameasset.Animations.SWORD_AUTO1.get();var phase=attack.phases[0];float a=phase.preDelay,b=phase.contact;
                var patch=Bones.patch(attacker);var player=patch.getAnimator().getPlayerFor(null);player.setPlayAnimation(attack.getAccessor());player.setElapsedTime(a,b);
                var pose=attack.getPoseByTime(patch,(a+b)/2,1);var matrix=OpenMatrix4f.mul(Bones.modelWorld(patch,1),patch.getArmature().getBindedTransformFor(pose,patch.getArmature().searchJointByName("Tool_R")),null);
                Vec3 blade=attacker.position().add(OpenMatrix4f.transform(matrix,new Vec3(0,0,-.45))),arm=Bones.world(Bones.patch(target),"Hand_L",1);
                target.setPos(target.position().add(blade.subtract(arm)));
                check(h,WeaponTrajectory.capture(attacker,target,Limb.LEFT_ARM)!=null,"Real sword animation produced no sweep plane");
                SeverConfig.WEAPON_CUTS.set(false);check(h,SeverEvents.sever(oldTarget,Limb.LEFT_ARM,attacker),"Legacy cut failed");check(h,WeaponSlice.get(oldTarget,Limb.LEFT_ARM)==null,"Disabled mode still cut mesh");
                SeverConfig.WEAPON_CUTS.set(true);check(h,SeverEvents.sever(target,Limb.LEFT_ARM,attacker),"Enabled cut failed");check(h,WeaponSlice.get(target,Limb.LEFT_ARM)!=null,"Enabled mode ignored actual animation");
                SeverConfig.WEAPON_CUTS.set(false);check(h,WeaponSlice.get(target,Limb.LEFT_ARM)!=null,"Config toggle erased existing wound geometry");h.succeed();
            }finally{SeverConfig.WEAPON_CUTS.set(previous);}
        });
    }
    @GameTest(template="empty",timeoutTicks=30)
    public static void midLegCutsLowerBodyOnlyByRemainingSupportHeight(GameTestHelper h){
        var target=zombie(h,2);
        h.runAtTickTime(5,()->{
            Limb limb=Limb.LEFT_LEG;
            var patch=Bones.patch(target);Vec3 knee=Bones.world(patch,limb.end,1),root=Bones.world(patch,limb.root,1),foot=knee.add(knee.subtract(root));Vec3 point=knee.lerp(foot,.35);
            var cut=WeaponTrajectory.at(target,limb,point,new Vec3(.2,-1,.1),.75);
            check(h,SeverEvents.sever(target,limb,null,cut),"Mid-leg linked cut failed");
            check(h,CutHistory.get(target).get(0).planes().containsKey(Limb.RIGHT_LEG),"Sweep through both legs missed the adjacent leg");
            check(h,BodySupport.drop(target)>0 && BodySupport.drop(target)<.7,"Partial legs treated as completely removed thighs");h.succeed();
        });
    }
}

