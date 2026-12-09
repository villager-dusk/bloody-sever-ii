package dev.bloodysever;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder(BloodySever.ID)
@PrefixGameTestTemplate(false)
public final class EdgeFlowGameTest {
    @GameTest(template="empty",batch="edge_flow",timeoutTicks=25)
    public static void spillsOnlyWhenEnabled(GameTestHelper h) {
        boolean previous = SeverConfig.EDGE_FLOW.get();
        try {
            var blocks = h.absolutePos(new net.minecraft.core.BlockPos(3,2,3));
            var level = h.getLevel();
            level.setBlockAndUpdate(blocks, Blocks.STONE.defaultBlockState());
            var point = Vec3.atLowerCornerOf(blocks).add(.96,1,.5);
            var pool = BloodDecal.impact(level,new BlockHitResult(point,Direction.UP,blocks,false),.25F,0,null);
            SeverConfig.EDGE_FLOW.set(false);
            pool.age=9;pool.tick();
            h.assertTrue(pool.volume()==.25F,"Disabled pool spilled");
            SeverConfig.EDGE_FLOW.set(true);
            pool.age=19;pool.tick();
            var side = level.getEntitiesOfClass(BloodDecal.class,new AABB(blocks).inflate(1),
                    d->d.support.equals(blocks) && d.face==Direction.EAST);
            h.assertTrue(side.size()==1 && pool.volume()<.25F &&
                    Math.abs(pool.volume()+side.get(0).volume()-.25F)<.0001,"Edge flow missed wall or changed volume");
            System.out.println("BLOOD_EDGE_FLOW_PASS");
        } finally { SeverConfig.EDGE_FLOW.set(previous); }
        h.succeed();
    }
}
