package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class BloodWater {
    private record Cloud(BlockPos origin,long born,long expires,int color,float amount){}
    private record Cell(int color,float amount){}
    private static final LinkedHashMap<BlockPos,Cloud> CLOUDS=new LinkedHashMap<>();
    private static volatile Map<BlockPos,Cell> CELLS=Map.of();
    private static volatile net.minecraft.client.multiplayer.ClientLevel activeLevel;
    private static long rebuilt=-100;
    private static int cloudVertices;
    private static final double[] SIN=new double[17],COS=new double[17];
    static{for(int i=0;i<=16;i++){double angle=i*Math.PI/8;SIN[i]=Math.sin(angle);COS[i]=Math.cos(angle);}}
    public static int cloudVertices(){return cloudVertices;}
    public static void receive(EffectPackets.WaterCloud packet){
        var mc=Minecraft.getInstance();if(mc.level==null || !Float.isFinite(packet.amount()) || packet.remaining()<=0)return;
        if(activeLevel!=mc.level)clear();activeLevel=mc.level;long now=mc.level.getGameTime();
        CLOUDS.put(packet.origin(),new Cloud(packet.origin(),now-Math.min(72000,Math.max(0,packet.age())),now+Math.min(BloodEffects.WATER_LIFETIME,packet.remaining()),packet.color(),Math.max(0,Math.min(1,packet.amount()))));
        while(CLOUDS.size()>128)CLOUDS.remove(CLOUDS.keySet().iterator().next());
        if(now-rebuilt>=10)rebuild();
    }
    private static void dirty(BlockPos pos){var mc=Minecraft.getInstance();if(mc.level!=null)mc.levelRenderer.setBlocksDirty(pos.getX()-1,pos.getY()-1,pos.getZ()-1,pos.getX()+1,pos.getY()+1,pos.getZ()+1);}
    public static void refreshColors(){
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        var sections=new HashSet<BlockPos>();for(var pos:CELLS.keySet())sections.add(new BlockPos(pos.getX()>>4,pos.getY()>>4,pos.getZ()>>4));
        for(var section:sections){int x=section.getX()<<4,y=section.getY()<<4,z=section.getZ()<<4;mc.levelRenderer.setBlocksDirty(x,y,z,x+15,y+15,z+15);}
    }
    public static void rebuild(){
        var mc=Minecraft.getInstance();if(mc.level==null)return;long now=mc.level.getGameTime();Map<BlockPos,Cell> previous=CELLS;Map<BlockPos,Cell> nextCells=new HashMap<>();
        CLOUDS.values().removeIf(c->c.expires<=now);
        for(var cloud:CLOUDS.values()){
            double radius=.8+Math.min(2.6,(now-cloud.born)*.025);float fade=Math.min(1,(cloud.expires-now)/100F);
            ArrayDeque<BlockPos> queue=new ArrayDeque<>();Set<BlockPos> visited=new HashSet<>();queue.add(cloud.origin);visited.add(cloud.origin);
            while(!queue.isEmpty() && visited.size()<384 && nextCells.size()<4096){
                var pos=queue.remove();if(!mc.level.hasChunkAt(pos) || !mc.level.getFluidState(pos).is(FluidTags.WATER) || pos.distSqr(cloud.origin)>radius*radius)continue;
                float amount=cloud.amount*fade*(float)Math.max(.08,1-Math.sqrt(pos.distSqr(cloud.origin))/(radius+.5));
                var old=nextCells.get(pos);if(old==null || amount>old.amount)nextCells.put(pos,new Cell(cloud.color,amount));
                for(var direction:Direction.values()){var next=pos.relative(direction);if(visited.add(next))queue.add(next);}
            }
        }
        CELLS=Map.copyOf(nextCells);Set<BlockPos> changed=new HashSet<>(previous.keySet());changed.addAll(CELLS.keySet());for(var pos:changed)if(!Objects.equals(previous.get(pos),CELLS.get(pos)))dirty(pos);rebuilt=now;
    }
    public static int tint(BlockAndTintGetter view,BlockPos pos,int vanilla){
        var mc=Minecraft.getInstance();if(mc.level==null || activeLevel!=mc.level)return vanilla;
        if(!SeverConfig.WATER_CLOUDS.get()){var cell=CELLS.get(pos);return cell==null?vanilla:blend(vanilla,cell.color,Math.min(.95F,.35F+cell.amount*.6F)*cell.amount);}
        float sum=0,weight=0;int color=0xA50916;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            float w=(x==0?2:1)*(z==0?2:1);weight+=w;
            var sample=pos.offset(x,0,z);var cell=CELLS.get(sample);if(cell!=null && view.getFluidState(sample).is(FluidTags.WATER)){sum+=cell.amount*w;color=cell.color;}
        }
        // Water keeps its base color. The soft moving cloud provides most of the visible blood.
        return blend(vanilla,color,.22F*sum/weight);
    }
    public static float concentration(BlockPos pos){var cell=CELLS.get(pos);return cell==null?0:cell.amount;}
    private static float smoothConcentration(Vec3 point){
        double x=point.x-.5,y=point.y-.5,z=point.z-.5;int bx=(int)Math.floor(x),by=(int)Math.floor(y),bz=(int)Math.floor(z);double fx=x-bx,fy=y-by,fz=z-bz,sum=0;
        for(int i=0;i<2;i++)for(int j=0;j<2;j++)for(int k=0;k<2;k++)sum+=concentration(new BlockPos(bx+i,by+j,bz+k))*(i==0?1-fx:fx)*(j==0?1-fy:fy)*(k==0?1-fz:fz);
        return (float)sum;
    }
    public static int blend(int original,int blood,float amount){int r=(int)(((original>>16)&255)*(1-amount)+((blood>>16)&255)*amount),g=(int)(((original>>8)&255)*(1-amount)+((blood>>8)&255)*amount),b=(int)((original&255)*(1-amount)+(blood&255)*amount);return (r<<16)|(g<<8)|b;}
    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor event){var mc=Minecraft.getInstance();if(mc.level==null || !mc.level.getFluidState(event.getCamera().getBlockPosition()).is(FluidTags.WATER))return;float a=SeverConfig.WATER_CLOUDS.get()?Math.min(.55F,smoothConcentration(event.getCamera().getPosition())*.55F):Math.min(.85F,concentration(event.getCamera().getBlockPosition())*.8F);event.setRed(event.getRed()*(1-a)+.38F*a);event.setGreen(event.getGreen()*(1-a)+.008F*a);event.setBlue(event.getBlue()*(1-a)+.012F*a);}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){if(event.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();if(mc.level==null || activeLevel!=null && mc.level!=activeLevel){clear();return;}if(mc.level.getGameTime()-rebuilt>=20)rebuild();}
    public static void clear(){var previous=new HashSet<>(CELLS.keySet());CLOUDS.clear();CELLS=Map.of();previous.forEach(BloodWater::dirty);activeLevel=null;rebuilt=-100;}
    public static int cells(){return CELLS.size();}
    /** Soft billboards inside actual water, with rolling lobes and local current drift. */
    @SubscribeEvent public static void render(net.minecraftforge.client.event.RenderLevelStageEvent event){
        if(event.getStage()!=net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES)return;
        cloudVertices=0;
        var mc=Minecraft.getInstance();if(mc.level==null || activeLevel!=mc.level || !SeverConfig.WATER_BLOOD.get() || !SeverConfig.WATER_CLOUDS.get())return;
        var camera=event.getCamera().getPosition();var stack=event.getPoseStack();var buffers=mc.renderBuffers().bufferSource();
        var type=BloodCloudRenderType.TYPE;
        var visible=CLOUDS.values().stream().filter(c->Vec3.atCenterOf(c.origin).distanceToSqr(camera)<24*24).sorted(Comparator.comparingDouble(c->Vec3.atCenterOf(c.origin).distanceToSqr(camera))).limit(24).toList();
        stack.pushPose();stack.translate(-camera.x,-camera.y,-camera.z);var out=buffers.getBuffer(type);
        for(var cloud:visible){
            double age=mc.level.getGameTime()+event.getPartialTick()-cloud.born;
            double spread=.18+Math.min(1.7,age*.009),fade=Math.min(1,Math.max(0,(cloud.expires-mc.level.getGameTime())/120.0));
            Vec3 origin=Vec3.atCenterOf(cloud.origin),flow=mc.level.getFluidState(cloud.origin).getFlow(mc.level,cloud.origin);
            long seed=cloud.origin.asLong();
            for(int lobe=0;lobe<7;lobe++){
                double phase=lobe*2.399+(seed&255)*.031,turn=age*.009;
                Vec3 center=origin.add(Math.cos(phase+turn)*spread*(lobe/7.0),Math.sin(phase*.7+turn)*spread*.45,Math.sin(phase+turn*.7)*spread*(lobe/7.0)).add(flow.scale(Math.min(1.6,age*.012)));
                if(!mc.level.getFluidState(BlockPos.containing(center)).is(FluidTags.WATER))continue;
                Vec3 n=camera.subtract(center).normalize(),u=n.cross(new Vec3(0,1,0)).normalize();if(u.lengthSqr()<.001)u=new Vec3(1,0,0);Vec3 v=n.cross(u).normalize();
                double radius=.16+spread*(.24+(lobe%3)*.07),alpha=cloud.amount*fade*.42/(1+age*.0015);
                // Keep the whole soft edge inside the water, rather than dropping fan sectors
                // where they cross its surface and leaving sharp triangular silhouettes.
                for(int attempt=0;attempt<9 && !circleInWater(mc.level,center,u,v,radius);attempt++)radius*=.75;
                if(radius<.04 || !circleInWater(mc.level,center,u,v,radius))continue;
                for(int ring=0;ring<3;ring++)for(int i=0;i<16;i++){
                    double a=i*Math.PI/8,b=(i+1)*Math.PI/8,r0=ring/3.0,r1=(ring+1)/3.0;
                    Vec3 p=center.add(u.scale(COS[i]*radius*r0)).add(v.scale(SIN[i]*radius*r0));
                    Vec3 q=center.add(u.scale(COS[i]*radius*r1)).add(v.scale(SIN[i]*radius*r1));
                    Vec3 r=center.add(u.scale(COS[i+1]*radius*r1)).add(v.scale(SIN[i+1]*radius*r1));
                    Vec3 s=center.add(u.scale(COS[i+1]*radius*r0)).add(v.scale(SIN[i+1]*radius*r0));
                    if(!mc.level.getFluidState(BlockPos.containing(q)).is(FluidTags.WATER) || !mc.level.getFluidState(BlockPos.containing(r)).is(FluidTags.WATER))continue;
                    vertex(out,stack,p,n,(float)(alpha*(1-r0*r0)));vertex(out,stack,q,n,(float)(alpha*(1-r1*r1)));vertex(out,stack,r,n,(float)(alpha*(1-r1*r1)));vertex(out,stack,s,n,(float)(alpha*(1-r0*r0)));
                }
            }
        }
        stack.popPose();buffers.endBatch(type);
    }
    private static boolean circleInWater(net.minecraft.client.multiplayer.ClientLevel level,Vec3 center,Vec3 u,Vec3 v,double radius){
        for(int i=0;i<16;i++){double angle=i*Math.PI/8;Vec3 p=center.add(u.scale(COS[i]*radius)).add(v.scale(SIN[i]*radius));if(!level.getFluidState(BlockPos.containing(p)).is(FluidTags.WATER))return false;}return true;
    }
    private static void vertex(VertexConsumer out,PoseStack stack,Vec3 p,Vec3 n,float alpha){cloudVertices++;var vertex=VertexTransforms.position(out,stack.last().pose(),(float)p.x,(float)p.y,(float)p.z).color(.36F,.008F,.018F,alpha).uv(.5F,.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0);VertexTransforms.normal(vertex,stack.last().normal(),(float)n.x,(float)n.y,(float)n.z).endVertex();}
}

