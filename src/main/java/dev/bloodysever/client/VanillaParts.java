package dev.bloodysever.client;

import java.util.*;
import java.lang.reflect.*;
import dev.bloodysever.*;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Ordinary ModelPart adapters. Child names survive Minecraft obfuscation. */
public final class VanillaParts {
    public record Root(String name,ModelPart part){}
    public record Entry(ModelPart part,Matrix4f parent){}
    private static final Field CHILDREN=field(ModelPart.class,Map.class),CUBES=field(ModelPart.class,List.class);
    private static Field field(Class<?> owner,Class<?> type){
        for(Field f:owner.getDeclaredFields())if(type.isAssignableFrom(f.getType())){f.setAccessible(true);return f;}
        throw new IllegalStateException("Missing ModelPart "+type.getSimpleName());
    }
    @SuppressWarnings("unchecked") public static Map<String,ModelPart> children(ModelPart p){try{return (Map<String,ModelPart>)CHILDREN.get(p);}catch(IllegalAccessException e){throw new IllegalStateException(e);}}
    @SuppressWarnings("unchecked") public static List<ModelPart.Cube> cubes(ModelPart p){try{return (List<ModelPart.Cube>)CUBES.get(p);}catch(IllegalAccessException e){throw new IllegalStateException(e);}}
    public static List<Root> roots(EntityModel<?> model){
        if(model instanceof HumanoidModel<?> m)return List.of(new Root("head",m.head),new Root("hat",m.hat),new Root("body",m.body),new Root("left_arm",m.leftArm),new Root("right_arm",m.rightArm),new Root("left_leg",m.leftLeg),new Root("right_leg",m.rightLeg));
        if(model instanceof HierarchicalModel<?> m)return List.of(new Root("root",m.root()));
        List<Root> found=new ArrayList<>();Set<ModelPart> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Class<?> c=model.getClass();c!=null && c!=Object.class;c=c.getSuperclass())for(Field f:c.getDeclaredFields())if(f.getType()==ModelPart.class){
            try{f.setAccessible(true);var p=(ModelPart)f.get(model);if(p!=null && seen.add(p))found.add(new Root(f.getName(),p));}catch(ReflectiveOperationException ignored){}
        }
        Set<ModelPart> descendants=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Root r:found)for(ModelPart child:children(r.part).values())child.getAllParts().forEach(descendants::add);
        found.removeIf(r->descendants.contains(r.part));
        // Quadruped fields are protected and renamed in production. Rest-pose
        // positions identify all four legs without relying on field ordering.
        List<Root> lateral=new ArrayList<>(found.stream().filter(r->Math.abs(r.part.getInitialPose().x)>.1).toList());
        lateral.sort(Comparator.comparingDouble((Root r)->r.part.getInitialPose().y).reversed());
        if((model instanceof QuadrupedModel<?> || lateral.size()>=4 && lateral.get(0).part.getInitialPose().y-lateral.get(3).part.getInitialPose().y<3) && found.size()>=6){
            List<Root> byY=new ArrayList<>(lateral);if(byY.size()<4)byY=new ArrayList<>(found);byY.sort(Comparator.comparingDouble((Root r)->r.part.getInitialPose().y).reversed());
            Set<ModelPart> legs=Collections.newSetFromMap(new IdentityHashMap<>());for(int i=0;i<4;i++)legs.add(byY.get(i).part);
            double midZ=byY.subList(0,4).stream().mapToDouble(r->r.part.getInitialPose().z).average().orElse(0);
            Root head=found.stream().filter(r->!legs.contains(r.part)).min(Comparator.comparingDouble(r->r.part.getInitialPose().z)).orElse(found.get(0));
            List<Root> result=new ArrayList<>();
            for(Root r:found){var p=r.part.getInitialPose();String name=legs.contains(r.part)?(p.x>0?"left_":"right_")+(p.z<midZ?"front_leg":"hind_leg"):r.part==head.part?"head":"body";result.add(new Root(name,r.part));}
            return result;
        }
        if(model instanceof AgeableListModel<?> && found.size()>=5 && lateral.size()>=2){
            Set<ModelPart> legs=Collections.newSetFromMap(new IdentityHashMap<>());legs.add(lateral.get(0).part);legs.add(lateral.get(1).part);
            Root body=found.stream().max(Comparator.comparingDouble(r->cubes(r.part).stream().mapToDouble(c->(c.maxX-c.minX)*(c.maxY-c.minY)*(c.maxZ-c.minZ)).sum())).orElse(found.get(0));
            List<Root> result=new ArrayList<>();for(Root r:found){var p=r.part.getInitialPose();String name=r.part==body.part?"body":legs.contains(r.part)?(p.x>0?"left_leg":"right_leg"):Math.abs(p.x)>1?(p.x>0?"left_wing":"right_wing"):"head";result.add(new Root(name,r.part));}return result;
        }
        return found;
    }
    private static Limb limb(String name){
        String n=name.toLowerCase(Locale.ROOT).replace("_","").replace("-","");
        if(n.contains("head") || n.equals("hat") || n.contains("beak"))return Limb.HEAD;
        boolean left=n.contains("left"),right=n.contains("right");
        if(!left && !right)return null;
        if(n.contains("arm") || n.contains("wing") || n.contains("frontleg") || n.contains("foreleg"))return left?Limb.LEFT_ARM:Limb.RIGHT_ARM;
        if(n.contains("leg") || n.contains("foot") || n.contains("feet") || n.contains("haunch"))return left?Limb.LEFT_LEG:Limb.RIGHT_LEG;
        return null;
    }
    public static Map<Limb,List<Entry>> groups(EntityModel<?> model){
        Map<Limb,List<Entry>> groups=new EnumMap<>(Limb.class);
        for(Root root:roots(model))collect(root.name,root.part,new PoseStack(),groups);
        return groups;
    }
    private static void collect(String name,ModelPart part,PoseStack stack,Map<Limb,List<Entry>> groups){
        Limb l=limb(name);
        if(l!=null){groups.computeIfAbsent(l,k->new ArrayList<>()).add(new Entry(part,new Matrix4f(stack.last().pose())));return;}
        stack.pushPose();part.translateAndRotate(stack);
        children(part).forEach((childName,child)->collect(childName,child,stack,groups));stack.popPose();
    }
    public static ModelPart copy(ModelPart part){
        Map<String,ModelPart> children=new LinkedHashMap<>();children(part).forEach((name,p)->children.put(name,copy(p)));
        var clone=new ModelPart(cubes(part),children);clone.copyFrom(part);clone.visible=part.visible;clone.skipDraw=part.skipDraw;return clone;
    }
    public static double remainingBottom(EntityModel<?> model,int missing){
        Map<ModelPart,Limb> assigned=new IdentityHashMap<>();groups(model).forEach((l,list)->list.forEach(entry->assigned.put(entry.part,l)));
        double[] max={Double.NEGATIVE_INFINITY};
        for(Root root:roots(model))bounds(root.part,new Matrix4f(),assigned,missing,max);
        return Double.isFinite(max[0])?Math.max(0,1.501-max[0]):0;
    }
    private static void bounds(ModelPart p,Matrix4f parent,Map<ModelPart,Limb> assigned,int missing,double[] max){
        Limb l=assigned.get(p);if(l!=null && (missing&l.bit())!=0)return;
        var rest=p.getInitialPose();
        Matrix4f m=new Matrix4f(parent).translate(rest.x/16,rest.y/16,rest.z/16).rotate(new Quaternionf().rotationZYX(rest.zRot,rest.yRot,rest.xRot));
        for(var cube:cubes(p))for(int i=0;i<8;i++){
            var v=new Vector3f((i&1)==0?cube.minX/16:cube.maxX/16,(i&2)==0?cube.minY/16:cube.maxY/16,(i&4)==0?cube.minZ/16:cube.maxZ/16);
            m.transformPosition(v);max[0]=Math.max(max[0],v.y);
        }
        children(p).values().forEach(child->bounds(child,m,assigned,missing,max));
    }
}
