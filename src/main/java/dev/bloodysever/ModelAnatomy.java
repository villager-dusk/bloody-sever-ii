package dev.bloodysever;

import java.util.*;
import com.google.gson.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.*;
import yesman.epicfight.api.utils.math.*;

/** Non-humanoid EF anatomy uses its own weighted model, never humanoid boxes or bone names. */
public final class ModelAnatomy {
    private ModelAnatomy(){}
    public static String kind(Armature arm){String name=arm.getClass().getSimpleName();return switch(name){case "IronGolemArmature"->"iron_golem";case "SpiderArmature"->"spider";case "WitherArmature"->"wither";case "DragonArmature"->"dragon";default->null;};}
    public static boolean supports(Armature arm){return arm!=null && kind(arm)!=null;}
    public static boolean supports(LivingEntity e){var p=Bones.patch(e);return p!=null && supports(p.getArmature());}
    public static Limb region(Armature arm,Joint joint){
        if(!supports(arm))return null;String n=joint.getName();String k=kind(arm);
        if(k.equals("iron_golem")){if(n.equals("Head"))return Limb.HEAD;if(n.startsWith("LA"))return Limb.LEFT_ARM;if(n.startsWith("RA"))return Limb.RIGHT_ARM;if(n.startsWith("LR"))return Limb.LEFT_LEG;if(n.startsWith("RR"))return Limb.RIGHT_LEG;}
        if(k.equals("spider")){if(n.equals("Head"))return Limb.HEAD;if(n.startsWith("LL"))return n.endsWith("1") || n.endsWith("2")?Limb.LEFT_ARM:Limb.LEFT_LEG;if(n.startsWith("RL"))return n.endsWith("1") || n.endsWith("2")?Limb.RIGHT_ARM:Limb.RIGHT_LEG;}
        if(k.equals("wither")){if(n.equals("Head_M"))return Limb.HEAD;if(n.equals("Head_L"))return Limb.LEFT_ARM;if(n.equals("Head_R"))return Limb.RIGHT_ARM;}
        if(k.equals("dragon")){if(n.equals("Head") || n.startsWith("Mouth"))return Limb.HEAD;if(n.startsWith("Wing_L"))return Limb.LEFT_ARM;if(n.startsWith("Wing_R"))return Limb.RIGHT_ARM;if(n.startsWith("Leg_") && n.contains("_L"))return Limb.LEFT_LEG;if(n.startsWith("Leg_") && n.contains("_R"))return Limb.RIGHT_LEG;}
        return Limb.TORSO;
    }
    public static int segment(Armature arm,Joint joint){
        var region=region(arm,joint);if(region==null)return 0;String n=joint.getName();int half=0;
        if(kind(arm).equals("spider"))half=n.endsWith("2") || n.endsWith("4")?1:0;
        if(kind(arm).equals("dragon") && n.startsWith("Leg_Back"))half=1;
        return BodySegments.bit(region,half);
    }
    public static String root(Armature arm,Limb l){return switch(kind(arm)){
        case "iron_golem"->switch(l){case HEAD->"Head";case LEFT_ARM->"LA1";case RIGHT_ARM->"RA1";case LEFT_LEG->"LR1";case RIGHT_LEG->"RR1";default->"Root";};
        case "spider"->switch(l){case HEAD->"Head";case LEFT_ARM->"LL1";case RIGHT_ARM->"RL1";case LEFT_LEG->"LL3";case RIGHT_LEG->"RL3";default->"Root";};
        case "wither"->switch(l){case HEAD->"Head_M";case LEFT_ARM->"Head_L";case RIGHT_ARM->"Head_R";default->"Torso";};
        default->switch(l){case HEAD->"Head";case LEFT_ARM->"Wing_L1";case RIGHT_ARM->"Wing_R1";case LEFT_LEG->"Leg_Front_L1";case RIGHT_LEG->"Leg_Front_R1";default->"Torso";};
    };}
    public static CutGeometry.Frame frame(LivingEntity e,Limb limb,float partial,boolean detached){
        var patch=Bones.patch(e);var arm=patch.getArmature();var poses=arm.getPoseAsTransformMatrix(patch.getAnimator().getPose(partial),false);var joint=arm.searchJointByName(root(arm,limb));
        Vec3 attachment=OpenMatrix4f.transform(poses[joint.getId()],Vec3.ZERO),center=Vec3.ZERO;int count=0;
        for(var f:posed(arm,poses,0,new net.minecraft.nbt.CompoundTag()))if(f.region()==limb)for(var v:List.of(f.triangle().a(),f.triangle().b(),f.triangle().c())){center=center.add(v.point());count++;}
        Vec3 n=count==0?new Vec3(0,1,0):center.scale(1.0/count).subtract(attachment).normalize();if(n.lengthSqr()<.5)n=new Vec3(0,1,0);if(detached)n=n.scale(-1);
        Vec3 u=n.cross(Math.abs(n.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize().scale(.12),v=n.cross(u).normalize().scale(.12);
        return new CutGeometry.Frame(attachment,u,v,n).transform(Bones.modelWorld(patch,partial)).translated(e.position());
    }
    private record Definition(int[] indices,Limb region,int segment){}
    private record Data(float[] positions,float[] normals,float[] uv,float[] weights,int[][] joints,int[][] weightIds,List<Definition> triangles){}
    private static final Map<String,Data> DATA=new HashMap<>();
    private static float[] floats(JsonObject root,String name){var a=root.getAsJsonObject(name).getAsJsonArray("array");float[] f=new float[a.size()];for(int i=0;i<f.length;i++)f[i]=a.get(i).getAsFloat();return f;}
    private static int[] ints(JsonObject root,String name){var a=root.getAsJsonObject(name).getAsJsonArray("array");int[] f=new int[a.size()];for(int i=0;i<f.length;i++)f[i]=a.get(i).getAsInt();return f;}
    private static void convert(float[] a){for(int i=0;i<a.length;i+=3){var v=new Vec4f(a[i],a[i+1],a[i+2],1);OpenMatrix4f.transform(yesman.epicfight.api.asset.JsonAssetLoader.BLENDER_TO_MINECRAFT_COORD,v,v);a[i]=v.x;a[i+1]=v.y;a[i+2]=v.z;}}
    private static synchronized Data data(Armature arm){return DATA.computeIfAbsent(kind(arm),key->{
        var file=net.minecraftforge.fml.ModList.get().getModFileById("epicfight").getFile().findResource("assets","epicfight","animmodels","entity",key+".json");
        try(var reader=java.nio.file.Files.newBufferedReader(file)){
            var root=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("vertices");var p=floats(root,"positions");var n=floats(root,"normals");convert(p);convert(n);var uv=floats(root,"uvs");var weights=floats(root,"weights");var counts=ints(root,"vcounts");var ids=ints(root,"vindices");int[][] joints=new int[counts.length][],weightIds=new int[counts.length][];int at=0;
            for(int i=0;i<counts.length;i++){joints[i]=new int[counts[i]];weightIds[i]=new int[counts[i]];for(int j=0;j<counts[i];j++){joints[i][j]=ids[at++];weightIds[i][j]=ids[at++];}}
            var triangles=new ArrayList<Definition>();for(var part:root.getAsJsonObject("parts").entrySet()){
                var a=part.getValue().getAsJsonObject().getAsJsonArray("array");for(int i=0;i+8<a.size();i+=9){int[] indices=new int[9];double[] score=new double[arm.getJointNumber()];for(int j=0;j<9;j++)indices[j]=a.get(i+j).getAsInt();
                    for(int j=0;j<9;j+=3){int vertex=indices[j];for(int w=0;w<joints[vertex].length;w++)score[joints[vertex][w]]+=weights[weightIds[vertex][w]];}
                    int best=0;for(int j=1;j<score.length;j++)if(score[j]>score[best])best=j;var joint=arm.searchJointById(best);triangles.add(new Definition(indices,region(arm,joint),segment(arm,joint)));
                }
            }return new Data(p,n,uv,weights,joints,weightIds,triangles);
        }catch(java.io.IOException ex){throw new IllegalStateException("Cannot read Epic Fight model "+key,ex);}
    });}
    public static List<CutMesh.Face> posed(Armature arm,OpenMatrix4f[] poses,int missing,net.minecraft.nbt.CompoundTag slices){
        var d=data(arm);OpenMatrix4f[] skin=new OpenMatrix4f[poses.length];for(int i=0;i<skin.length;i++)skin[i]=OpenMatrix4f.mul(poses[i],arm.searchJointById(i).getToOrigin(),null);
        var faces=new ArrayList<CutMesh.Face>();int partial=0;var history=CutHistory.read(slices);for(var op:history)partial|=op.mask();
        for(var definition:d.triangles){if((missing&~partial&definition.region.bit())!=0)continue;var vertices=new PlanarCut.Vertex[3];for(int j=0;j<3;j++){
            int p=definition.indices[j*3],uv=definition.indices[j*3+1]*2,n=definition.indices[j*3+2]*3;var bind=new Vec3(d.positions[p*3],d.positions[p*3+1],d.positions[p*3+2]);var bn=new Vec3(d.normals[n],d.normals[n+1],d.normals[n+2]);Vec3 point=Vec3.ZERO,normal=Vec3.ZERO;
            for(int w=0;w<d.joints[p].length;w++){var matrix=skin[d.joints[p][w]];double weight=d.weights[d.weightIds[p][w]];point=point.add(OpenMatrix4f.transform(matrix,bind).scale(weight));normal=normal.add(OpenMatrix4f.transform(matrix,bn).subtract(OpenMatrix4f.transform(matrix,Vec3.ZERO)).scale(weight));}
            vertices[j]=new PlanarCut.Vertex(point,normal.normalize(),d.uv[uv],d.uv[uv+1]);
        }faces.add(new CutMesh.Face(new PlanarCut.Triangle(vertices[0],vertices[1],vertices[2]),definition.region,false,definition.segment));}
        for(var op:history)faces= new ArrayList<>(CutMesh.retain(faces,op,arm,poses,true));return faces;
    }
}
