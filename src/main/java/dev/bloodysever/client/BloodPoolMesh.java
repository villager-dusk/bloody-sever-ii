package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One cached, surface-clipped mesh per two-block tile, not one field per blood entity. */
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class BloodPoolMesh {
    private static final int CELLS=16,MAX_TILES=512,MAX_BUILDS=2,STRIDE=7;
    private static final double SIZE=2,STEP=SIZE/CELLS,ISO=.28;
    private static final long BUILD_BUDGET=2_000_000L;
    private static final ResourceLocation POOL=new ResourceLocation(BloodySever.ID,"textures/blood/pool.png");
    private static final RenderType BASE=RenderType.entityTranslucent(POOL);
    private static final RenderType GLOSS=RenderType.entityTranslucent(new ResourceLocation(BloodySever.ID,"textures/blood/gloss.png"));
    private record Key(int x,int z,int plane) {}
    private record Stamp(int radius,int volume,int stretch,boolean directional) {}
    private record Sample(double x,double z,double density,double wet,double fade,double tone) {
        Sample lerp(Sample b,double t){return new Sample(x+(b.x-x)*t,z+(b.z-z)*t,density+(b.density-density)*t,wet+(b.wet-wet)*t,fade+(b.fade-fade)*t,tone+(b.tone-tone)*t);}
    }
    private record Lobe(double x,double z,double invRadius,double ux,double uz,double stretch,double wet,double fade,double tone) {
        double field(double px,double pz){
            double dx=px-x,dz=pz-z,a=dx*ux+dz*uz,b=-dx*uz+dz*ux;
            double q=(a*a/stretch+b*b*stretch)*invRadius;if(q>=2)return 0;
            double weight=1-q*.5;return weight*weight*weight;
        }
    }
    private static final class Tile {
        float[] vertices=new float[0];boolean built,dirty=true;long nextTick,drawn=-1;
    }
    private static final Map<Key,Tile> TILES=new LinkedHashMap<>(32,.75F,true);
    private static final Map<BloodDecal,Stamp> STAMPS=new WeakHashMap<>();
    private static ClientLevel active;
    private static MultiBufferSource.BufferSource buffers;
    private static long frame,buildNanos,totalBuilds,maxBuildNanos;
    private static int builds,vertices;
    private static boolean queued;

    public static int buildsThisFrame(){return builds;}
    public static int cachedTiles(){return TILES.size();}
    public static long totalBuilds(){return totalBuilds;}
    public static long maxBuildNanos(){return maxBuildNanos;}
    public static int verticesThisFrame(){return vertices;}
    static boolean pool(BloodDecal d){return d.kind()==0 && d.face==Direction.UP && d.volume()>.045F;}

    @SubscribeEvent public static void frame(RenderLevelStageEvent event){
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY){frame++;builds=0;buildNanos=0;vertices=0;}
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES && queued){buffers.endBatch(BASE);buffers.endBatch(GLOSS);queued=false;}
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event){
        if(event.getLevel().isClientSide && event.getEntity() instanceof BloodDecal d){invalidate(d);STAMPS.remove(d);}
    }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){clear();}
    private static void clear(){TILES.clear();STAMPS.clear();active=null;builds=0;buildNanos=0;totalBuilds=0;maxBuildNanos=0;}
    private static Key key(BloodDecal d,int x,int z){return new Key(x,z,(int)Math.round(d.getY()*1024));}
    private static int tile(double coordinate){return (int)Math.floor(coordinate/SIZE);}
    private static double reach(BloodDecal d){return d.radius()*Math.sqrt(SeverConfig.DIRECTIONAL_BLOOD.get()?d.stretch():1)*1.42;}
    private static void invalidate(BloodDecal d){
        for(int x=tile(d.getX()-1.45);x<=tile(d.getX()+1.45);x++)for(int z=tile(d.getZ()-1.45);z<=tile(d.getZ()+1.45);z++){
            var cached=TILES.get(key(d,x,z));if(cached!=null)cached.dirty=true;
        }
    }
    private static void observe(BloodDecal d){
        boolean directional=SeverConfig.DIRECTIONAL_BLOOD.get();
        var now=new Stamp((int)(d.radius()*64),(int)(d.volume()*64),directional?(int)(d.stretch()*16):16,directional);
        var old=STAMPS.put(d,now);if(!now.equals(old))invalidate(d);
    }
    /** Refine nearby pools; distant blood keeps its ordinary surface renderer. */
    static boolean render(BloodDecal d,PoseStack stack,int light){
        if(active!=d.level()){clear();active=(ClientLevel)d.level();}
        if(d.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>24*24)return false;
        observe(d);int ox=tile(d.getX()),oz=tile(d.getZ());
        boolean ownReady=draw(key(d,ox,oz),d,stack,light);double radius=reach(d);
        for(int x=tile(d.getX()-radius);x<=tile(d.getX()+radius);x++)for(int z=tile(d.getZ()-radius);z<=tile(d.getZ()+radius);z++)if(x!=ox || z!=oz)draw(key(d,x,z),d,stack,light);
        if(!ownReady)fallback(d,stack,light);
        return true;
    }
    private static void ensureBuffers(){
        if(buffers==null){var fixed=new LinkedHashMap<RenderType,BufferBuilder>();fixed.put(BASE,new BufferBuilder(262144));fixed.put(GLOSS,new BufferBuilder(262144));buffers=MultiBufferSource.immediateWithBuffers(fixed,new BufferBuilder(256));}
    }
    private static void fallback(BloodDecal d,PoseStack stack,int light){
        // A bounded fan on the original support, while the shared tile waits its turn.
        // This must use the same two batches: hundreds of immediate fallback draws can hitch too.
        ensureBuffers();var base=buffers.getBuffer(BASE);var gloss=buffers.getBuffer(GLOSS);
        double radius=d.radius();float wet=(float)Math.max(0,1-d.freshAge()/700.0),fade=Math.max(0,Math.min(1,(SeverConfig.DECAL_LIFETIME.get()-d.age)/200F));
        for(int i=0;i<12;i++)for(int corner=0;corner<4;corner++){
            double angle=(corner==1?i+1:i)*Math.PI/6;
            double dx=corner==0?0:Math.cos(angle)*radius,dz=corner==0?0:Math.sin(angle)*radius;
            float x=(float)(Math.max(d.surface.minX,Math.min(d.surface.maxX,d.getX()+dx))-d.getX());
            float z=(float)(Math.max(d.surface.minZ,Math.min(d.surface.maxZ,d.getZ()+dz))-d.getZ());
            emit(base,stack,x,z,.5F,.5F,light,(.28F+.12F*wet)*BloodLooks.shade(d.seed),.016F,.025F,fade,0);
            emit(gloss,stack,x,z,(float)(.5+dx/(2*radius)),(float)(.5+dz/(2*radius)),light,.7F,.3F,.32F,.1F*wet*fade,.0007F);
        }
        vertices+=48;queued=true;
    }
    private static boolean draw(Key key,BloodDecal d,PoseStack stack,int light){
        var cached=TILES.get(key);
        if(cached==null){cached=new Tile();TILES.put(key,cached);while(TILES.size()>MAX_TILES)TILES.remove(TILES.keySet().iterator().next());}
        if(cached.drawn==frame)return cached.built;cached.drawn=frame;
        long now=active.getGameTime();
        if((cached.dirty || now>=cached.nextTick) && builds<MAX_BUILDS && buildNanos<BUILD_BUDGET){
            long started=System.nanoTime();cached.vertices=build(key);long elapsed=System.nanoTime()-started;
            builds++;totalBuilds++;buildNanos+=elapsed;maxBuildNanos=Math.max(maxBuildNanos,elapsed);
            cached.built=true;cached.dirty=false;cached.nextTick=now+20+Math.floorMod(key.hashCode(),20);
        }
        if(!cached.built)return false;if(cached.vertices.length==0)return true;
        vertices+=cached.vertices.length/STRIDE;
        ensureBuffers();
        stack.pushPose();stack.translate(key.x*SIZE-d.getX(),key.plane/1024.0-d.getY(),key.z*SIZE-d.getZ());
        var base=buffers.getBuffer(BASE);var gloss=buffers.getBuffer(GLOSS);var data=cached.vertices;
        for(int i=0;i<data.length;i+=STRIDE){
            float x=data[i],z=data[i+1];
            emit(base,stack,x,z,.5F,.5F,light,data[i+2],data[i+3],data[i+4],data[i+5],0);
            emit(gloss,stack,x,z,x*.5F,z*.5F,light,.7F,.3F,.32F,data[i+6],.0007F);
        }
        stack.popPose();queued=true;return true;
    }
    private static void emit(VertexConsumer out,PoseStack stack,float x,float z,float u,float v,int light,float r,float g,float b,float a,float height){
        var vertex=VertexTransforms.position(out,stack.last().pose(),x,height,z).color(r,g,b,a).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light);VertexTransforms.normal(vertex,stack.last().normal(),0,1,0).endVertex();
    }
    private static float[] build(Key key){
        double x0=key.x*SIZE,z0=key.z*SIZE,y=key.plane/1024.0;
        var patches=active.getEntitiesOfClass(BloodDecal.class,new AABB(x0-1.5,y-.01,z0-1.5,x0+SIZE+1.5,y+.01,z0+SIZE+1.5),p->pool(p) && Math.abs(p.getY()-y)<.004);
        var lobes=new ArrayList<Lobe>(patches.size());boolean directional=SeverConfig.DIRECTIONAL_BLOOD.get();
        for(var patch:patches){
            double stretch=directional?1+(patch.stretch()-1)*Math.max(0,1-patch.freshAge()/140.0):1;
            var tangent=directional?patch.tangent():net.minecraft.world.phys.Vec3.ZERO;
            double length=tangent.horizontalDistance(),ux=length>.001?tangent.x/length:1,uz=length>.001?tangent.z/length:0;
            double r=patch.radius()*(1+.025*Math.sin(patch.seed));
            lobes.add(new Lobe(patch.getX()-x0,patch.getZ()-z0,1/(r*r),ux,uz,stretch,Math.max(0,1-patch.freshAge()/700.0),Math.max(0,Math.min(1,(SeverConfig.DECAL_LIFETIME.get()-patch.age)/200.0)),BloodLooks.shade(patch.seed)));
        }
        if(lobes.isEmpty())return new float[0];
        var supports=new ArrayList<AABB>();int blockY=(int)Math.floor(y-.004);
        for(int x=0;x<2;x++)for(int z=0;z<2;z++){
            var pos=new BlockPos((int)x0+x,blockY,(int)z0+z);if(!active.getFluidState(pos).isEmpty())continue;
            for(var box:active.getBlockState(pos).getCollisionShape(active,pos).toAabbs())if(Math.abs(box.maxY+blockY-(y-.002))<.004)supports.add(box.move(x,0,z));
        }
        if(supports.isEmpty())return new float[0];
        Sample[] grid=new Sample[(CELLS+1)*(CELLS+1)];
        for(int x=0;x<=CELLS;x++)for(int z=0;z<=CELLS;z++){
            double px=x*STEP,pz=z*STEP,density=0,best=-1,wet=0,fade=0,tone=1;
            for(var lobe:lobes){double value=lobe.field(px,pz);density+=value;if(value>best){best=value;wet=lobe.wet;fade=lobe.fade;tone=lobe.tone;}}
            grid[x*(CELLS+1)+z]=new Sample(px,pz,density,wet,fade,tone);
        }
        var data=new Floats();
        for(int x=0;x<CELLS;x++)for(int z=0;z<CELLS;z++){
            var a=grid[x*(CELLS+1)+z];var b=grid[(x+1)*(CELLS+1)+z];var c=grid[(x+1)*(CELLS+1)+z+1];var e=grid[x*(CELLS+1)+z+1];
            polygon(data,List.of(a,c,b),supports);polygon(data,List.of(a,e,c),supports);
        }
        return Arrays.copyOf(data.values,data.size);
    }
    private static void polygon(Floats out,List<Sample> triangle,List<AABB> supports){
        var filled=new ArrayList<Sample>(4);
        for(int i=0;i<3;i++){var a=triangle.get((i+2)%3);var b=triangle.get(i);boolean ia=a.density>=ISO,ib=b.density>=ISO;if(ia!=ib)filled.add(a.lerp(b,(ISO-a.density)/(b.density-a.density)));if(ib)filled.add(b);}
        if(filled.size()<3)return;
        for(var support:supports){
            var section=clip(filled,0,support.minX,true);section=clip(section,0,support.maxX,false);section=clip(section,1,support.minZ,true);section=clip(section,1,support.maxZ,false);
            for(int i=1;i+1<section.size();i++){out.add(section.get(0));out.add(section.get(i));out.add(section.get(i+1));out.add(section.get(i+1));}
        }
    }
    private static List<Sample> clip(List<Sample> input,int axis,double bound,boolean above){
        if(input.isEmpty())return input;
        boolean all=true,any=false;for(var p:input){double d=(axis==0?p.x:p.z)-bound;boolean inside=above?d>=0:d<=0;all&=inside;any|=inside;}if(all)return input;if(!any)return List.of();
        var result=new ArrayList<Sample>(input.size()+1);
        for(int i=0;i<input.size();i++){var a=input.get((i+input.size()-1)%input.size());var b=input.get(i);double da=(axis==0?a.x:a.z)-bound,db=(axis==0?b.x:b.z)-bound;boolean ia=above?da>=0:da<=0,ib=above?db>=0:db<=0;if(ia!=ib)result.add(a.lerp(b,da/(da-db)));if(ib)result.add(b);}return result;
    }
    private static final class Floats {
        float[] values=new float[4096];int size;
        void add(Sample v){
            if(size+STRIDE>values.length)values=Arrays.copyOf(values,values.length*2);
            double core=Math.max(0,Math.min(1,(v.density-ISO)/.9)),wet=v.wet*(.25+.75*core);
            values[size++]=(float)v.x;values[size++]=(float)v.z;values[size++]=(float)((.28+.2*wet-.18*core)*v.tone);values[size++]=(float)(.009+.012*(1-v.wet));values[size++]=(float)(.015+.008*(1-v.wet));values[size++]=(float)v.fade;values[size++]=(float)(.14*wet*v.fade);
        }
    }
}
