package dev.bloodysever;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class RigidBodyGameTests {
    private static void check(GameTestHelper h,boolean ok,String message){if(!ok)h.fail(message);}
    public static List<Vec3> strip(){List<Vec3> p=new ArrayList<>();for(int x=0;x<=16;x++)for(int y=0;y<=2;y++)for(int z=0;z<=4;z++)if(y==0 || y==2 || z==0 || z==4 || x==0 || x==16)p.add(new Vec3(-1+x*.125,-.08+y*.08,-.2+z*.1));return p;}
    @GameTest(template="empty",batch="rigid_body",timeoutTicks=35)
    public static void voxelContactsRespectFencePostAndItsEmptySideSpace(GameTestHelper h){
        h.setBlock(3,2,3,Blocks.OAK_FENCE);List<Vec3> points=new ArrayList<>();for(int i=0;i<8;i++)points.add(new Vec3((i&1)==0?-.04:.04,(i&2)==0?-.08:.08,(i&4)==0?-.04:.04));
        var gap=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());gap.setPos(h.absoluteVec(new Vec3(3.1,2.5,2)));RigidBody.configure(gap,points);gap.setNoGravity(true);gap.setDeltaMovement(0,0,.2);h.getLevel().addFreshEntity(gap);
        var post=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());post.setPos(h.absoluteVec(new Vec3(3.5,2.5,2)));RigidBody.configure(post,points);post.setNoGravity(true);post.setDeltaMovement(0,0,.2);h.getLevel().addFreshEntity(post);
        h.runAtTickTime(20,()->{double z=h.absoluteVec(new Vec3(0,0,3)).z;check(h,gap.getZ()>z+1,"Fence was treated as a full solid cube");check(h,post.getZ()<z+.5,"Rigid fragment passed through the actual fence post");h.succeed();});
    }
    @GameTest(template="empty",batch="rigid_body",timeoutTicks=220)
    public static void longThinFragmentTipsOverAndRestsAtItsActualSurface(GameTestHelper h){
        for(int x=0;x<8;x++)for(int z=0;z<8;z++)h.setBlock(x,1,z,Blocks.STONE);
        var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.setPos(h.absoluteVec(new Vec3(3.5,4,3.5)));RigidBody.configure(body,strip());body.roll(55);h.getLevel().addFreshEntity(body);
        h.runAtTickTime(180,()->{double floor=h.absoluteVec(new Vec3(3.5,2,3.5)).y;var box=RigidBody.bounds(body);System.out.println("RIGID_STRIP_SETTLED roll="+body.roll()+" pitch="+body.getXRot()+" bounds="+box+" v="+body.getDeltaMovement()+" w="+body.angularVelocity);
            check(h,Math.abs(box.minY-floor)<.07,"Long strip penetrated or hovered above the floor");check(h,box.getYsize()<.65,"Long strip remained standing on an oversized cube");check(h,body.getDeltaMovement().length()<.03 && body.angularVelocity.length()<.02,"Settled fragment continued jittering");h.succeed();});
    }
    @GameTest(template="empty",batch="rigid_body",timeoutTicks=30)
    public static void corpsesReceivePlayerMomentumAndRotationAndSaveTheirShape(GameTestHelper h){
        var body=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());body.corpse=true;body.setPos(h.absoluteVec(new Vec3(3.5,2.2,3.5)));RigidBody.configure(body,strip());body.setNoGravity(true);h.getLevel().addFreshEntity(body);
        var player=h.makeMockPlayer();h.runAtTickTime(5,()->{
            player.setPos(body.position().add(-1.1,-.2,0));body.interactWithPlayer(player);player.setPos(player.position().add(.12,0,0));body.interactWithPlayer(player);
            check(h,body.getDeltaMovement().x>.03,"Corpse ignored walking player");check(h,body.angularVelocity.lengthSqr()>1E-6,"Off-center corpse push produced no rotation");
            var tag=new net.minecraft.nbt.CompoundTag();body.roll(23);body.saveWithoutId(tag);var copy=new SeveredLimb(BloodySever.LIMB.get(),h.getLevel());copy.load(tag);check(h,copy.bodyPoints.equals(body.bodyPoints) && copy.roll()==body.roll() && copy.angularVelocity.equals(body.angularVelocity),"Rigid shape or rotation lost in save");h.succeed();});
    }
}
