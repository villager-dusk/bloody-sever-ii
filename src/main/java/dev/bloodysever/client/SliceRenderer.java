package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.client.model.*;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.EpicFightRenderTypes;

/** Software skinning lets skin, dye, trim and glint share an exact cutting plane. */
public final class SliceRenderer {
    private static final org.joml.Vector4f POSITION_SCRATCH=new org.joml.Vector4f();
    private static final org.joml.Vector3f NORMAL_SCRATCH=new org.joml.Vector3f();
    private static final Map<SkinnedMesh,Map<List<Limb>,Data>> CACHE=new IdentityHashMap<>();
    private static final Map<Armature,List<Limb>> JOINTS=new WeakHashMap<>();
    private static final Map<SeveredLimb,Map<SkinnedMesh,Frozen>> FROZEN=new WeakHashMap<>();
    private static final Map<SeveredLimb,Map<SkinnedMesh,Rough>> ROUGH=new WeakHashMap<>();
    private record Rough(List<CutMesh.Face> input,List<CutMesh.Face> output){}
    private record Frozen(OpenMatrix4f[] poses,Object history,Object fragment,int missing,int material,int segments,Limb only,int visibility,int skinSignature,boolean caps,List<CutMesh.Face> faces){}
    public static long frozenCacheHits;
    public static long roughCacheHits;

    private static final ResourceLocation CUT=new ResourceLocation(BloodySever.ID,"textures/entity/cut.png");
    private static final MultiBufferSource.BufferSource IMMEDIATE=MultiBufferSource.immediate(new BufferBuilder(8192));
    private record Facet(MeshPart part,Limb limb,int a,int b,int c){}
    private record Data(float[] positions,float[] normals,float[] uvs,float[] weights,List<VertexBuilder> vertices,List<Facet> facets){}
    public static void clear(){CACHE.clear();JOINTS.clear();FROZEN.clear();ROUGH.clear();}
    public static boolean handles(){var selection=RenderContext.current();return selection!=null && selection.buffers!=null && (selection.drop!=null && ModelAnatomy.supports(CorpseCuts.armature(selection.drop)) || selection.entity!=null && ModelAnatomy.supports(selection.entity) && selection.missing!=0 || !selection.cuts.isEmpty() || !selection.stains.isEmpty() || selection.materialMask!=63 || selection.segmentMask!=BodySegments.ALL);}
    private static Data data(SkinnedMesh mesh,Armature armature){
        var joints=JOINTS.computeIfAbsent(armature,a->{List<Limb> values=new ArrayList<>();for(int i=0;i<a.getJointNumber();i++)values.add(Limb.forJoint(a,a.searchJointById(i)));return values;});
        return CACHE.computeIfAbsent(mesh,k->new HashMap<>()).computeIfAbsent(joints,k->{
            {
                float[] weights=mesh.weights();List<VertexBuilder> vertices=new ArrayList<>();Map<VertexBuilder,Integer> indices=new HashMap<>();List<Facet> facets=new ArrayList<>();
                Map<MeshPart,Limb> named=new IdentityHashMap<>();for(var limb:Limb.values())for(var part:ArmorMeshParts.parts(mesh,limb))named.put(part,limb);
                for(var part:mesh.getAllParts()){
                    var list=part.getVertices();
                    for(int i=0;i+2<list.size();i+=3){
                        int[] ids=new int[3];double[] scores=new double[6];
                        for(int j=0;j<3;j++){
                            var vertex=list.get(i+j);ids[j]=indices.computeIfAbsent(vertex,v->{vertices.add(v);return vertices.size()-1;});
                            for(int w=0;w<mesh.affectingJointCounts()[vertex.position];w++){int joint=mesh.affectingJointIndices()[vertex.position][w],weight=mesh.affectingWeightIndices()[vertex.position][w];Limb limb=joint>=0 && joint<joints.size()?joints.get(joint):null;if(weight>=0 && weight<weights.length)scores[limb==null?5:limb.ordinal()]+=weights[weight];}
                        }
                        Limb limb=named.get(part);if(limb==null){int best=5;for(int j=0;j<5;j++)if(scores[j]>scores[best])best=j;if(best<5)limb=Limb.values()[best];}
                        facets.add(new Facet(part,limb,ids[0],ids[1],ids[2]));
                    }
                }
                return new Data(mesh.positions(),mesh.normals(),mesh.uvs(),weights,vertices,facets);
            }
        });
    }
    public static void draw(SkinnedMesh mesh,PoseStack stack,MultiBufferSource buffers,RenderType type,int light,float r,float g,float b,float alpha,int overlay,Armature armature,OpenMatrix4f[] poses){
        // EF draws the surrounding meshes immediately. Do not leave software-
        // skinned armor queued across its shader/model-view state changes.
        if(buffers instanceof MultiBufferSource.BufferSource){
            try{draw(mesh,stack,IMMEDIATE.getBuffer(type),IMMEDIATE,true,light,r,g,b,alpha,overlay,armature,poses);}
            finally{IMMEDIATE.endBatch();}
        }else draw(mesh,stack,buffers.getBuffer(type),buffers,true,light,r,g,b,alpha,overlay,armature,poses);
    }
    public static void draw(SkinnedMesh mesh,PoseStack stack,VertexConsumer out,int light,float r,float g,float b,float alpha,int overlay,Armature armature,OpenMatrix4f[] poses){
        draw(mesh,stack,out,RenderContext.current().buffers,false,light,r,g,b,alpha,overlay,armature,poses);
    }
    private static void draw(SkinnedMesh mesh,PoseStack stack,VertexConsumer out,MultiBufferSource capBuffers,boolean quads,int light,float r,float g,float b,float alpha,int overlay,Armature armature,OpenMatrix4f[] poses){
        CutPreviewRenderer.capture(mesh,armature,poses);
        var selection=RenderContext.current();if(selection.skin==null)selection.skin=mesh;
        List<CutMesh.Face> faces=clipped(mesh,armature,poses,selection);
        if(mesh==selection.skin)selection.skinCaps=faces.stream().filter(CutMesh.Face::cap).toList();
        if(SeverConfig.ROUGH_CUTS.get()){
            if(selection.drop!=null){
                var cache=ROUGH.computeIfAbsent(selection.drop,key->new IdentityHashMap<>());var saved=cache.get(mesh);
                if(saved==null || saved.input()!=faces){saved=new Rough(faces,RoughCutGeometry.sculpt(faces));cache.put(mesh,saved);}else roughCacheHits++;
                faces=saved.output();
            }else faces=RoughCutGeometry.sculpt(faces);
        }else if(!ROUGH.isEmpty())ROUGH.clear();
        if (!selection.stains.isEmpty()) {
            var owner = selection.drop == null ? selection.entity : selection.drop;
            if (owner != null) faces = BulletBore.cut(faces, armature, poses,
                    StainRenderer.read(owner, selection.stains), owner.level().getGameTime());
        }
        for(var face:faces)if(!face.cap())emit(out,stack,face.triangle(),quads,light,r,g,b,alpha,overlay);
        if(!selection.stains.isEmpty())StainRenderer.draw(faces,stack,capBuffers,quads,light,armature,poses,selection.stains);
        if(faces.stream().anyMatch(CutMesh.Face::cap)){
            var cap=capBuffers.getBuffer(quads?RenderType.entityCutoutNoCull(CUT):EpicFightRenderTypes.getTriangulated(RenderType.entityCutoutNoCull(CUT)));
            for(var face:faces)if(face.cap())emit(cap,stack,face.triangle(),quads,light,1,1,1,alpha,OverlayTexture.NO_OVERLAY);
            if (mesh == selection.skin && (selection.entity instanceof net.minecraft.world.entity.monster.Zombie
                    || selection.drop != null && selection.drop.sourceType.getPath().equals("zombie"))) {
                var sections = BoneSections.exposed(faces,armature,poses);
                if (!sections.isEmpty()) {
                    var type = RenderType.entityCutoutNoCull(new ResourceLocation(BloodySever.ID,"textures/entity/bone_section.png"));
                    var bone = capBuffers.getBuffer(quads ? type : EpicFightRenderTypes.getTriangulated(type));
                    for (var section : sections) emit(bone,stack,section,quads,light,1,1,1,alpha,OverlayTexture.NO_OVERLAY);
                }
            }
        }
    }
    /** Actual skinned triangles, also used by the in-engine cap regression fixture. */
    public static List<CutMesh.Face> geometry(SkinnedMesh mesh,Armature armature,OpenMatrix4f[] poses){
        Data data=data(mesh,armature);OpenMatrix4f[] skin=new OpenMatrix4f[poses.length];
        Vec3[] origins=new Vec3[skin.length];
        for(int i=0;i<skin.length;i++){skin[i]=OpenMatrix4f.mul(poses[i],armature.searchJointById(i).getToOrigin(),null);origins[i]=OpenMatrix4f.transform(skin[i],Vec3.ZERO);}
        PlanarCut.Vertex[] vertices=new PlanarCut.Vertex[data.vertices.size()];
        for(int i=0;i<vertices.length;i++){
            var source=data.vertices.get(i);int p=source.position*3,n=source.normal*3,uv=source.uv*2;
            Vec3 point=Vec3.ZERO,normal=Vec3.ZERO,bind=new Vec3(data.positions[p],data.positions[p+1],data.positions[p+2]),bindNormal=new Vec3(data.normals[n],data.normals[n+1],data.normals[n+2]);
            for(int w=0;w<mesh.affectingJointCounts()[source.position];w++){int joint=mesh.affectingJointIndices()[source.position][w],weight=mesh.affectingWeightIndices()[source.position][w];if(joint<0 || joint>=skin.length || weight<0 || weight>=data.weights.length)continue;var matrix=skin[joint];double value=data.weights[weight];point=point.add(OpenMatrix4f.transform(matrix,bind).scale(value));normal=normal.add(OpenMatrix4f.transform(matrix,bindNormal).subtract(origins[joint]).scale(value));}
            vertices[i]=new PlanarCut.Vertex(point,normal.normalize(),data.uvs[uv],data.uvs[uv+1]);
        }
        List<CutMesh.Face> faces=new ArrayList<>();
        for(var face:data.facets){
            Limb region=face.limb==null?Limb.TORSO:face.limb;
            if(face.part.isHidden())continue;
            double bindY=(data.positions[data.vertices.get(face.a).position*3+1]+data.positions[data.vertices.get(face.b).position*3+1]+data.positions[data.vertices.get(face.c).position*3+1])/3.0;
            int segment=BodySegments.bit(region,BodySegments.half(region,bindY));
            if(ModelAnatomy.supports(armature)){
                double[] scores=new double[armature.getJointNumber()];for(int id:new int[]{face.a,face.b,face.c}){var source=data.vertices.get(id);for(int w=0;w<mesh.affectingJointCounts()[source.position];w++)scores[mesh.affectingJointIndices()[source.position][w]]+=data.weights[mesh.affectingWeightIndices()[source.position][w]];}
                int best=0;for(int j=1;j<scores.length;j++)if(scores[j]>scores[best])best=j;segment=ModelAnatomy.segment(armature,armature.searchJointById(best));region=ModelAnatomy.region(armature,armature.searchJointById(best));
            }
            faces.add(new CutMesh.Face(new PlanarCut.Triangle(vertices[face.a],vertices[face.b],vertices[face.c]),region,false,segment));
        }
        return faces;
    }
    static List<CutMesh.Face> clipped(SkinnedMesh mesh,Armature armature,OpenMatrix4f[] poses,RenderContext.Selection selection){
        int visibility=1;for(var part:mesh.getAllParts())visibility=31*visibility+(part.isHidden()?1:0);
        var drop=selection.drop;boolean caps=true;int skinSignature=mesh==selection.skin?0:selection.skinCaps.hashCode();
        var saved=drop==null?null:FROZEN.computeIfAbsent(drop,k->new IdentityHashMap<>());var cached=saved==null?null:saved.get(mesh);
        if(cached!=null && cached.poses==poses && cached.history==drop.priorSlices && cached.fragment==selection.fragment && cached.missing==selection.missing() && cached.material==selection.materialMask && cached.segments==selection.segmentMask && cached.only==selection.only() && cached.visibility==visibility && cached.skinSignature==skinSignature && cached.caps==caps){frozenCacheHits++;return cached.faces;}
        List<CutMesh.Face> faces=geometry(mesh,armature,poses);
        faces.removeIf(f->(selection.materialMask&f.region().bit())==0 || (selection.segmentMask&f.segment())==0 || (selection.missing()&f.region().bit())!=0 || selection.only()!=null && selection.fragment==null && selection.only()!=f.region());
        for(var operation:selection.previous)faces=CutMesh.retainForRender(faces,operation,armature,poses,true);
        if(selection.fragment!=null){
            if(!selection.fragmentPositive)faces.removeIf(f->!selection.fragment.planes().containsKey(f.region()));
            faces=CutMesh.clipForRender(faces,CutMesh.planes(selection.fragment,armature,poses),selection.fragmentPositive,true);
        }
        if(mesh!=selection.skin && !selection.skinCaps.isEmpty()){
            var sealed=new ArrayList<CutMesh.Face>();for(var face:faces){if(!face.cap()){sealed.add(face);continue;}var n=face.triangle().a().normal();var pieces=new ArrayList<PlanarCut.Triangle>();pieces.add(face.triangle());
                for(var skin:selection.skinCaps){var t=skin.triangle();if(Math.abs(n.dot(t.a().normal()))<.9999 || Math.abs(t.a().point().subtract(face.triangle().a().point()).dot(n))>1E-4)continue;var remaining=new ArrayList<PlanarCut.Triangle>();for(var piece:pieces)remaining.addAll(PlanarCut.subtract(piece,t,n));pieces=remaining;if(pieces.isEmpty())break;}
                for(var piece:pieces)sealed.add(new CutMesh.Face(piece,face.region(),true,face.segment()));
            }faces=sealed;
        }
        if(saved!=null)saved.put(mesh,new Frozen(poses,drop.priorSlices,selection.fragment,selection.missing(),selection.materialMask,selection.segmentMask,selection.only(),visibility,skinSignature,caps,faces));
        return faces;
    }
    public static void corpseCaps(SeveredLimb body,PoseStack stack,MultiBufferSource buffers,Armature arm,int light){
        List<CutMesh.Face> faces=new ArrayList<>();
        for(var frame:body.corpseCaps){Vec3 c=frame.center(),u=frame.u(),v=frame.v(),n=frame.normal();var a=new PlanarCut.Vertex(c.subtract(u).subtract(v),n,0,0);var b=new PlanarCut.Vertex(c.add(u).subtract(v),n,1,0);var cc=new PlanarCut.Vertex(c.add(u).add(v),n,1,1);var d=new PlanarCut.Vertex(c.subtract(u).add(v),n,0,1);faces.add(new CutMesh.Face(new PlanarCut.Triangle(a,b,cc),Limb.TORSO,true));faces.add(new CutMesh.Face(new PlanarCut.Triangle(a,cc,d),Limb.TORSO,true));}
        for(var operation:CutHistory.read(body.priorSlices))faces=CutMesh.retainForRender(faces,operation,arm,body.frozen,false);
        if(!body.corpse && body.fragment!=null)faces=CutMesh.clipForRender(faces,CutMesh.planes(body.fragment,arm,body.frozen),body.fragmentPositive,false);
        faces=RoughCutGeometry.apply(faces);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(CUT));for(var face:faces)emit(out,stack,face.triangle(),true,light,1,1,1,1,OverlayTexture.NO_OVERLAY);
    }
    private static void emit(VertexConsumer out,PoseStack stack,PlanarCut.Triangle triangle,boolean quads,int light,float r,float g,float b,float a,int overlay){emit(out,stack,triangle.a(),light,r,g,b,a,overlay);emit(out,stack,triangle.b(),light,r,g,b,a,overlay);emit(out,stack,triangle.c(),light,r,g,b,a,overlay);if(quads)emit(out,stack,triangle.c(),light,r,g,b,a,overlay);}
    public static void emitStain(VertexConsumer out,PoseStack stack,PlanarCut.Triangle triangle,boolean quads,int light,float alpha){emit(out,stack,triangle,quads,light,.65F,.18F,.18F,alpha,OverlayTexture.NO_OVERLAY);}
    public static void emitStain(VertexConsumer out,PoseStack stack,PlanarCut.Triangle triangle,boolean quads,int light,float alpha,float red,float green,float blue){emit(out,stack,triangle,quads,light,red,green,blue,alpha,OverlayTexture.NO_OVERLAY);}
    private static void emit(VertexConsumer out,PoseStack stack,PlanarCut.Vertex vertex,int light,float r,float g,float b,float a,int overlay){
        var p=vertex.point();var n=vertex.normal();
        var position=POSITION_SCRATCH.set((float)p.x,(float)p.y,(float)p.z,1).mul(stack.last().pose());
        var normal=NORMAL_SCRATCH.set((float)n.x,(float)n.y,(float)n.z).mul(stack.last().normal());
        Mesh.DrawingFunction.NEW_ENTITY.draw(out,position.x,position.y,position.z,normal.x,normal.y,normal.z,light,r,g,b,a,(float)vertex.u(),(float)vertex.v(),overlay);
    }
}


