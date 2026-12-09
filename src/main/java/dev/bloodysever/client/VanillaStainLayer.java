package dev.bloodysever.client;
import java.util.*;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
/** Reuse the actual vanilla model surfaces instead of painting floating bounding-box planes. */
public final class VanillaStainLayer<T extends LivingEntity,M extends EntityModel<T>> extends RenderLayer<T,M> {
    private VanillaStainArmor armor;
    private final RenderLayerParent<T,M> parent;
    public VanillaStainLayer(RenderLayerParent<T,M> parent){super(parent);this.parent=parent;}
    @Override public void render(PoseStack stack,MultiBufferSource buffers,int light,T entity,float walk,float amount,float partial,float age,float yaw,float pitch){
        if(entity.isInvisible())return;boolean nativeSkin=Bones.nativeSkeleton(entity);
        if(ModelAnatomy.supports(entity))return;
        if(nativeSkin && (RenderContext.current()!=null || !(getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?>)))return;
        var spots=StainRenderer.read(entity,BloodStains.data(entity));if(spots.isEmpty())return;
        var collector=new Surface(stack.last().pose());getParentModel().renderToBuffer(stack,collector,light,OverlayTexture.NO_OVERLAY,1,1,1,1);
        if(getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?>){if(armor==null)armor=new VanillaStainArmor(parent);armor.capture(entity,stack,collector,light);}
        for(var spot:spots){Vec3 center,normal,tangent;
            if(nativeSkin){var arm=Bones.patch(entity).getArmature();var joint=arm.searchJointByName(spot.joint());if(joint==null)continue;var bind=yesman.epicfight.api.utils.math.OpenMatrix4f.invert(joint.getToOrigin(),null);if(bind==null)continue;
                var p=yesman.epicfight.api.utils.math.OpenMatrix4f.transform(bind,spot.point());var n=WeaponSlice.direction(bind,spot.normal());var t=WeaponSlice.direction(bind,spot.tangent());center=new Vec3(-p.x,1.5-p.y,p.z);normal=new Vec3(-n.x,-n.y,n.z);tangent=new Vec3(-t.x,-t.y,t.z);
                var model=(net.minecraft.client.model.HumanoidModel<?>)getParentModel();var limb=Limb.forJoint(arm,joint);var part=limb==null?model.body:switch(limb){case HEAD->model.head;case LEFT_ARM->model.leftArm;case RIGHT_ARM->model.rightArm;case LEFT_LEG->model.leftLeg;case RIGHT_LEG->model.rightLeg;default->model.body;};
                var initial=part.getInitialPose();var pose=new PoseStack();part.translateAndRotate(pose);var q=new org.joml.Vector3f((float)(center.x-initial.x/16),(float)(center.y-initial.y/16),(float)(center.z-initial.z/16)).mulPosition(pose.last().pose());var v=new org.joml.Vector3f((float)normal.x,(float)normal.y,(float)normal.z).mul(pose.last().normal());center=new Vec3(q.x,q.y,q.z);normal=new Vec3(v.x,v.y,v.z).normalize();
                var direction=new org.joml.Vector3f((float)tangent.x,(float)tangent.y,(float)tangent.z).mul(pose.last().normal());tangent=new Vec3(direction.x,direction.y,direction.z).normalize();
            }else{var p=spot.point();var n=spot.normal();var t=spot.tangent();center=new Vec3(p.x,1.501-p.y,-p.z);normal=new Vec3(n.x,-n.y,-n.z);tangent=new Vec3(t.x,-t.y,-t.z);}
            StainRenderer.drawVanillaAt(collector.faces,stack,buffers,light,spot,center,normal,entity.level().getGameTime()-spot.born(),tangent);}
    }
    private static final class Surface implements VertexConsumer {
        final org.joml.Matrix4f inverse;final List<CutMesh.Face> faces=new ArrayList<>();final List<Vec3> quad=new ArrayList<>();Vec3 point;
        Surface(org.joml.Matrix4f pose){inverse=new org.joml.Matrix4f(pose).invert();}
        public VertexConsumer vertex(double x,double y,double z){var p=new org.joml.Vector3f((float)x,(float)y,(float)z).mulPosition(inverse);point=new Vec3(p.x,p.y,p.z);return this;}
        public VertexConsumer color(int r,int g,int b,int a){return this;}public VertexConsumer uv(float u,float v){return this;}public VertexConsumer overlayCoords(int u,int v){return this;}public VertexConsumer uv2(int u,int v){return this;}public VertexConsumer normal(float x,float y,float z){return this;}
        public void endVertex(){quad.add(point);if(quad.size()==4){var n=quad.get(1).subtract(quad.get(0)).cross(quad.get(2).subtract(quad.get(0))).normalize();var vertices=quad.stream().map(p->new PlanarCut.Vertex(p,n,0,0)).toList();for(var t:PlanarCut.triangles(vertices))faces.add(new CutMesh.Face(t,Limb.TORSO,false));quad.clear();}}
        public void defaultColor(int r,int g,int b,int a){}public void unsetDefaultColor(){}
    }
}
