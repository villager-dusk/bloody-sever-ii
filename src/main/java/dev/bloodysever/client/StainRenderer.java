package dev.bloodysever.client;
import java.util.*;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class StainRenderer {
    public static long woundTriangles;
    public static long projectionBuilds,projectionCacheHits;
    private record FaceIdentity(List<CutMesh.Face> faces){
        @Override public int hashCode(){return System.identityHashCode(faces);}
        @Override public boolean equals(Object o){return o instanceof FaceIdentity k && k.faces==faces;}
    }
    private record PatchKey(FaceIdentity faces,Vec3 center,Vec3 normal,Vec3 u,Vec3 v,double ru,double rv,boolean stream){}
    private static final Map<SeveredLimb,LinkedHashMap<PatchKey,List<PlanarCut.Triangle>>> PROJECTIONS=new WeakHashMap<>();
    private record Parsed(CompoundTag snapshot,List<BloodStains.Stain> stains){}
    private static final Map<net.minecraft.world.entity.Entity,Parsed> PARSED=new WeakHashMap<>();
    public static List<BloodStains.Stain> read(net.minecraft.world.entity.Entity entity,CompoundTag tag){
        if(entity==null)return BloodStains.read(tag);var cached=PARSED.get(entity);
        if(cached==null || !cached.snapshot.equals(tag)){cached=new Parsed(tag.copy(),BloodStains.read(tag));PARSED.put(entity,cached);}return cached.stains;
    }
    public static void clearCaches(){PROJECTIONS.clear();PARSED.clear();}
    private static final Map<UUID,EffectPackets.Stains> PENDING=new LinkedHashMap<>();
    public static void receive(EffectPackets.Stains p){var level=Minecraft.getInstance().level;if(level==null)return;var e=level.getEntity(p.id());if(e instanceof LivingEntity v && v.getUUID().equals(p.uuid()))v.getPersistentData().put(BloodStains.KEY,p.data().copy());else if(e instanceof SeveredLimb body && body.getUUID().equals(p.uuid()))body.stains=p.data().copy();else{if(PENDING.size()>256)PENDING.clear();PENDING.put(p.uuid(),p);}}
    @SubscribeEvent public static void join(net.minecraftforge.event.entity.EntityJoinLevelEvent e){if(e.getLevel().isClientSide){var p=PENDING.remove(e.getEntity().getUUID());if(p!=null){if(e.getEntity() instanceof LivingEntity v)v.getPersistentData().put(BloodStains.KEY,p.data().copy());else if(e.getEntity() instanceof SeveredLimb body)body.stains=p.data().copy();}}}
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){PENDING.clear();clearCaches();}
    public static void draw(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,boolean quads,int light,Armature arm,OpenMatrix4f[] poses,CompoundTag tag){
        var level=Minecraft.getInstance().level;if(level==null || tag.isEmpty())return;
        var selection=RenderContext.current();var entity=selection==null?null:selection.drop!=null?selection.drop:selection.entity;
        for(var s:read(entity,tag)){
            long age=level.getGameTime()-s.born();if(age>=BloodStains.lifetime(s) || age<0)continue;var joint=arm.searchJointByName(s.joint());if(joint==null || joint.getId()>=poses.length)continue;
            Vec3 center=OpenMatrix4f.transform(poses[joint.getId()],s.point()),n=WeaponSlice.direction(poses[joint.getId()],s.normal());
            Vec3 tangent = WeaponSlice.direction(poses[joint.getId()], s.tangent());
            drawAt(faces,stack,buffers,quads,light,s,center,n,age,tangent);
            if (s.bullet() && s.depth() > 0 && Double.isFinite(s.depth()) && s.axis().lengthSqr() > .5) {
                Vec3 axis = WeaponSlice.direction(poses[joint.getId()], s.axis());
                Vec3 entrance = center.subtract(axis.scale(s.depth()));
                drawAt(faces,stack,buffers,quads,light,s,entrance,axis.scale(-1),age,tangent);
            }
        }
    }
    public static void drawAt(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,boolean quads,int light,BloodStains.Stain s,Vec3 center,Vec3 n,long age){
        drawAt(faces,stack,buffers,quads,light,s,center,n,age,s.tangent(),new Vec3(0,1,0));
    }
    public static void drawVanillaAt(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,int light,BloodStains.Stain s,Vec3 center,Vec3 normal,long age,Vec3 tangent){drawAt(faces,stack,buffers,true,light,s,center,normal,age,tangent,new Vec3(0,1,0));}
    public static void drawAt(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,boolean quads,int light,BloodStains.Stain s,Vec3 center,Vec3 n,long age,Vec3 tangent){
        drawAt(faces,stack,buffers,quads,light,s,center,n,age,tangent,new Vec3(0,-1,0));
    }
    private static void drawAt(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,boolean quads,int light,BloodStains.Stain s,Vec3 center,Vec3 n,long age,Vec3 tangent,Vec3 gravity){
        if(s.bullet()){
            drawPatch(faces,stack,buffers,quads,light,s,center,n,age,tangent,s.radius()*s.stretch()*1.28,s.radius()*1.28,false);
            return;
        }
        if(s.wound()){
            drawPatch(faces,stack,buffers,quads,light,s,center,n,age,tangent,s.radius(),.035,false);
            drawPatch(faces,stack,buffers,quads,light,s,center,n,age,tangent,s.radius()*.95,.014,true);return;
        }
        if(!SeverConfig.BODY_DETAILS.get()){drawPatch(faces,stack,buffers,quads,light,s,center,n,age,Vec3.ZERO,s.radius(),s.radius(),false);return;}
        drawPatch(faces,stack,buffers,quads,light,s,center,n,age,tangent,s.radius()*s.stretch(),s.radius(),false);
        Vec3 down=gravity.subtract(n.scale(gravity.dot(n)));
        if(down.lengthSqr()>.05 && age>12){down=down.normalize();double length=Math.min(.18,age*.0015)*(s.material()==1?.5:1);
            for(int i=0;i<2;i++){Vec3 side=n.cross(down).normalize();Vec3 origin=center.add(side.scale((i==0?-.32:.27)*s.radius())).add(down.scale(length*.4));
                drawPatch(faces,stack,buffers,quads,light,s,origin,n,age,down,Math.max(.015,length),.009+(s.texture()%3)*.003,true);}
        }
    }
    private static void drawPatch(List<CutMesh.Face> faces,PoseStack stack,MultiBufferSource buffers,boolean quads,int light,BloodStains.Stain s,Vec3 center,Vec3 n,long age,Vec3 tangent,double ru,double rv,boolean stream){
            int lifetime=BloodStains.lifetime(s);
            if(age>=lifetime || age<0)return;
            Vec3 u=n.cross(Math.abs(n.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize(),v=n.cross(u).normalize();
            tangent=tangent.subtract(n.scale(tangent.dot(n)));if(tangent.lengthSqr()>.001){u=tangent.normalize();v=n.cross(u).normalize();}
            if(SeverConfig.BODY_DETAILS.get() && s.material()==1){double spread=1+Math.min(.18,age*.001);ru*=spread;rv*=spread;}
            var texture=(s.bullet()?BloodTextures.style(BloodTextures.BULLET):stream?BloodTextures.style(BloodTextures.DROP):BloodTextures.splatter(s.texture()));var type=RenderType.entityTranslucent(texture);if(!quads)type=yesman.epicfight.client.renderer.EpicFightRenderTypes.getTriangulated(type);var out=buffers.getBuffer(type);
            var selection=RenderContext.current();var body=selection==null?null:selection.drop;
            var cache=body==null?null:PROJECTIONS.computeIfAbsent(body,k->new LinkedHashMap<>(32,.75F,true));
            var key=cache==null?null:new PatchKey(new FaceIdentity(faces),center,n,u,v,ru,rv,stream);
            var triangles=cache==null?null:cache.get(key);
            if(triangles==null){triangles=project(faces,center,n,u,v,ru,rv,stream);projectionBuilds++;if(cache!=null){cache.put(key,triangles);while(cache.size()>64)cache.remove(cache.keySet().iterator().next());}}else projectionCacheHits++;
            boolean details=SeverConfig.BODY_DETAILS.get();float fade=(age<lifetime-200?1:(lifetime-age)/200F)*(details && s.material()==1?.8F:1);float wet=(float)Math.max(0,1-age/600.0);
            float metal=details && s.material()==2?wet*(float)Math.pow(Math.abs(n.dot(new Vec3(.2,.6,.77))),12)*.18F:0;
            if(s.wound())woundTriangles+=triangles.size();
            if(s.bullet()){
                for(var triangle:triangles)SliceRenderer.emitStain(out,stack,triangle,quads,light,fade,1,1,1);
                return;
            }
            for(var triangle:triangles)SliceRenderer.emitStain(out,stack,triangle,quads,light,fade,s.wound()?(stream?.7F:.25F):details?.28F+.32F*wet+metal:.65F,s.wound()?.012F:details?.025F+metal*.5F:.18F,s.wound()?.025F:details?.035F+metal*.5F:.18F);
    }
    private static List<PlanarCut.Triangle> project(List<CutMesh.Face> faces,Vec3 center,Vec3 n,Vec3 u,Vec3 v,double ru,double rv,boolean stream){
            var result=new ArrayList<PlanarCut.Triangle>();
            Vec3[] axes={u,u.scale(-1),v,v.scale(-1),n,n.scale(-1)};
            PlanarCut.Plane[] planes=new PlanarCut.Plane[6];for(int i=0;i<6;i++){var axis=axes[i];double depth=Math.abs(axis.dot(n))>.9?.18:Math.abs(axis.dot(u))>.9?ru:rv;planes[i]=new PlanarCut.Plane(center.add(axis.scale(depth)),axis.scale(-1));}
            for(var face:faces){if(face.cap())continue;var t=face.triangle();if(t.a().normal().add(t.b().normal()).add(t.c().normal()).dot(n)<.15)continue;
                List<PlanarCut.Vertex> polygon=new ArrayList<>(List.of(t.a(),t.b(),t.c()));
                for(var plane:planes){polygon=clip(polygon,plane);if(polygon.size()<3)break;}
                if(polygon.size()<3)continue;List<PlanarCut.Vertex> projected=new ArrayList<>();for(var vertex:polygon){Vec3 d=vertex.point().subtract(center);projected.add(new PlanarCut.Vertex(vertex.point().add(vertex.normal().scale(stream?.003:.0025)),vertex.normal(),.5+d.dot(u)/(2*ru),.5-d.dot(v)/(2*rv)));}
                result.addAll(PlanarCut.triangles(projected));
            }return result;
    }
    private static List<PlanarCut.Vertex> clip(List<PlanarCut.Vertex> input,PlanarCut.Plane plane){if(input.isEmpty())return input;
        boolean all=true,any=false;for(var v:input){boolean inside=plane.distance(v.point())>=0;all&=inside;any|=inside;}if(all)return input;if(!any)return List.of();
        List<PlanarCut.Vertex> result=new ArrayList<>();
        for(int i=0;i<input.size();i++){var a=input.get((i+input.size()-1)%input.size());var b=input.get(i);double da=plane.distance(a.point()),db=plane.distance(b.point());if((da>=0)!=(db>=0))result.add(a.lerp(b,da/(da-db)));if(db>=0)result.add(b);}return result;}
}
