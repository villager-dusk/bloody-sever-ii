package dev.bloodysever.qa;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Inspect the actual generated tile vertices against a hole and a half slab. */
final class PoolSurfaceChecks {
    static void run(Minecraft mc){
        try{
            Class<?> type=Class.forName("dev.bloodysever.client.BloodPoolMesh");
            Class<?> key=Arrays.stream(type.getDeclaredClasses()).filter(c->c.getSimpleName().equals("Key")).findFirst().orElseThrow();
            var constructor=key.getDeclaredConstructor(int.class,int.class,int.class);constructor.setAccessible(true);var build=type.getDeclaredMethod("build",key);build.setAccessible(true);
            BlockPos pos=new BlockPos(2,-61,2);var original=mc.level.getBlockState(pos);var moved=new LinkedHashMap<BloodDecal,Vec3>();
            try{
                mc.level.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                float[] hole=(float[])build.invoke(null,constructor.newInstance(1,1,(int)Math.round(-59.998*1024)));
                if(hole.length==0)throw new AssertionError("Hole check lost all surrounding blood");
                for(int i=0;i<hole.length;i+=7)if(hole[i]>.00001 && hole[i]<.99999 && hole[i+1]>.00001 && hole[i+1]<.99999)throw new AssertionError("Pool bridged an unsupported hole");
                mc.level.setBlock(pos,Blocks.STONE_SLAB.defaultBlockState(),2);
                for(var d:mc.level.getEntitiesOfClass(BloodDecal.class,new net.minecraft.world.phys.AABB(2,-60.1,2,3,-59.8,3))){moved.put(d,d.position());d.setPos(d.getX(),-60.498,d.getZ());}
                float[] slab=(float[])build.invoke(null,constructor.newInstance(1,1,(int)Math.round(-60.498*1024)));
                if(slab.length==0)throw new AssertionError("Pool vanished from half slab");
                for(int i=0;i<slab.length;i+=7)if(slab[i]<-.0001 || slab[i]>1.0001 || slab[i+1]<-.0001 || slab[i+1]>1.0001)throw new AssertionError("Slab pool projected onto the wrong height");
            }finally{mc.level.setBlock(pos,original,2);moved.forEach((d,p)->d.setPos(p));}
            float[] left=(float[])build.invoke(null,constructor.newInstance(1,1,(int)Math.round(-59.998*1024)));
            float[] right=(float[])build.invoke(null,constructor.newInstance(2,1,(int)Math.round(-59.998*1024)));
            var a=new TreeSet<Integer>();var b=new TreeSet<Integer>();
            for(int i=0;i<left.length;i+=7)if(Math.abs(left[i]-2)<.0001)a.add(Math.round(left[i+1]*10000));
            for(int i=0;i<right.length;i+=7)if(Math.abs(right[i])<.0001)b.add(Math.round(right[i+1]*10000));
            if(a.isEmpty() || !a.equals(b))throw new AssertionError("Neighbor tile contours did not match: "+a+" / "+b);
            System.out.println("POOL_SURFACE_CHECKS_PASS hole+half_slab+shared_tile_edge");
        }catch(ReflectiveOperationException error){throw new RuntimeException(error);}
    }
}
