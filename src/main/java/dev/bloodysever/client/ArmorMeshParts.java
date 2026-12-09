package dev.bloodysever.client;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Supplier;
import dev.bloodysever.*;
import yesman.epicfight.api.client.model.*;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Some EF armor meshes store both legs in a single "noGroups" part. */
public final class ArmorMeshParts {
    private static final Field TRACER=field(MeshPart.class,"vanillaPartTracer"), PART_RENDER=field(MeshPart.class,"renderProperties");
    private static final Map<SkinnedMesh,Map<List<Limb>,SkinnedMesh>> CACHE=new IdentityHashMap<>();
    private static final Map<Armature,List<Limb>> JOINTS=new WeakHashMap<>();
    private static final Map<SkinnedMesh,Map<Limb,List<MeshPart>>> PARTS=new IdentityHashMap<>();
    private static Field field(Class<?> owner,String name){try{var f=owner.getDeclaredField(name);f.setAccessible(true);return f;}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}}
    public static void clear(){CACHE.values().forEach(models->models.values().forEach(SkinnedMesh::destroy));CACHE.clear();JOINTS.clear();PARTS.clear();}
    public static List<MeshPart> parts(SkinnedMesh mesh,Limb limb){
        var assigned=PARTS.get(mesh);if(assigned!=null)return assigned.getOrDefault(limb,List.of());
        List<MeshPart> result=new ArrayList<>();for(String name:limb.parts){var part=mesh.hasPart(name)?mesh.getPart(name):null;if(part!=null)result.add(part);}return result;
    }
    public static SkinnedMesh get(SkinnedMesh original,Armature armature){
        if(original==null)return null;
        List<Limb> joints=JOINTS.computeIfAbsent(armature,a->{List<Limb> result=new ArrayList<>();for(int i=0;i<a.getJointNumber();i++)result.add(Limb.forJoint(a,a.searchJointById(i)));return result;});
        return CACHE.computeIfAbsent(original,k->new HashMap<>()).computeIfAbsent(joints,k->split(original,joints));
    }
    private record Part(String partName,Supplier<OpenMatrix4f> getModelPartAnimationProvider,Limb limb, Mesh.RenderProperties renderProperties) implements MeshPartDefinition{}
    private record Group(Limb limb,Supplier<OpenMatrix4f> tracer,Mesh.RenderProperties renderProperties){}
    @SuppressWarnings("unchecked")
    private static SkinnedMesh split(SkinnedMesh original,List<Limb> joints){
        try{
            float[] weights=original.weights();
            Map<MeshPartDefinition,List<VertexBuilder>> builders=new LinkedHashMap<>();
            Map<Group,Part> definitions=new HashMap<>();Set<String> names=new HashSet<>();
            for(var part:original.getAllParts()){
                Limb named=null;
                for(Limb limb:Limb.values())for(String name:limb.parts)if(original.hasPart(name) && original.getPart(name)==part)named=limb;
                var tracer=(Supplier<OpenMatrix4f>)TRACER.get(part);
                var renderProperties=(Mesh.RenderProperties)PART_RENDER.get(part);
                var vertices=part.getVertices();
                for(int i=0;i+2<vertices.size();i+=3){
                    Limb assigned=named;
                    if(assigned==null){
                        double[] score=new double[6];
                        for(int v=0;v<3;v++){
                            var vertex=vertices.get(i+v);
                            for(int w=0;w<original.affectingJointCounts()[vertex.position];w++){
                                int joint=original.affectingJointIndices()[vertex.position][w],weight=original.affectingWeightIndices()[vertex.position][w];
                                Limb limb=joint>=0 && joint<joints.size()?joints.get(joint):null;
                                if(weight>=0 && weight<weights.length)score[limb==null?5:limb.ordinal()]+=weights[weight];
                            }
                        }
                        int best=5;for(int l=0;l<5;l++)if(score[l]>score[best])best=l;
                        if(best<5)assigned=Limb.values()[best];
                    }
                    var group=new Group(assigned,tracer,renderProperties);
                    var definition=definitions.get(group);
                    if(definition==null){String base=assigned==null?"torso":assigned.parts.get(0);String name=names.add(base)?base:base+"$"+definitions.size();definition=new Part(name,tracer,assigned,renderProperties);definitions.put(group,definition);}
                    builders.computeIfAbsent(definition,k->new ArrayList<>()).addAll(vertices.subList(i,i+3));
                }
            }
            var result=new SkinnedMesh(vertexArrays(original),builders,null,original.getRenderProperties());
            Map<Limb,List<MeshPart>> parts=new EnumMap<>(Limb.class);
            for(var definition:definitions.values())if(definition.limb()!=null)parts.computeIfAbsent(definition.limb(),k->new ArrayList<>()).add(result.getPart(definition.partName()));
            PARTS.put(result,parts);return result;
        }catch(IllegalAccessException ex){throw new IllegalStateException("Cannot split armor mesh",ex);}
    }
    private static Map<String,Number[]> vertexArrays(SkinnedMesh mesh){
        int[] counts=mesh.affectingJointCounts();
        Integer[] indices=new Integer[Arrays.stream(counts).sum()*2];
        int cursor=0;
        for(int vertex=0;vertex<counts.length;vertex++){
            for(int influence=0;influence<counts[vertex];influence++){
                indices[cursor++]=mesh.affectingJointIndices()[vertex][influence];
                indices[cursor++]=mesh.affectingWeightIndices()[vertex][influence];
            }
        }
        return Map.of("positions",boxed(mesh.positions()),"normals",boxed(mesh.normals()),"uvs",boxed(mesh.uvs()),
            "weights",boxed(mesh.weights()),"vcounts",Arrays.stream(counts).boxed().toArray(Integer[]::new),"vindices",indices);
    }
    private static Float[] boxed(float[] values){
        Float[] result=new Float[values.length];
        for(int index=0;index<values.length;index++)result[index]=values[index];
        return result;
    }
}
