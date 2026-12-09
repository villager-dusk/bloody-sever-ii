package dev.bloodysever;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.model.Armature;

/** Never let separated anatomical regions share a rigid body after a cut. */
public final class FragmentPieces {
    public static List<SeveredLimb> split(SeveredLimb source,Armature arm){
        source.connectionsChecked=true;
        if(ModelAnatomy.supports(arm))return modelPieces(source,arm);
        if(source.vanillaFallback || !(arm instanceof yesman.epicfight.model.armature.HumanoidArmature) || arm.getJointNumber()!=source.frozen.length)return List.of(source);
        var faces=CorpseCuts.faces(source,arm);var blocked=new MaterialConnections.Blocks(0,0);
        for(var operation:CutHistory.read(source.priorSlices))blocked=blocked.plus(MaterialConnections.blocked(CutMesh.planes(operation,arm,source.frozen),arm,source.frozen,false));
        if(!source.corpse){var operation=source.fragment!=null?source.fragment:source.slice==null?null:new CutHistory.Operation(Map.of(source.limb,source.slice));if(operation!=null)blocked=blocked.plus(MaterialConnections.blocked(CutMesh.planes(operation,arm,source.frozen),arm,source.frozen,source.fragmentPositive));}
        var groups=MaterialConnections.segmentGroups(faces,blocked.attachments(),blocked.bends());if(groups.size()<2){if(groups.size()==1)source.segmentMask&=groups.get(0);return List.of(source);}
        var result=new ArrayList<SeveredLimb>();
        for(int mask:groups){
            var saved=new net.minecraft.nbt.CompoundTag();source.saveWithoutId(saved);saved.remove("UUID");var part=new SeveredLimb(BloodySever.LIMB.get(),source.level());part.load(saved);part.materialMask&=BodySegments.regionMask(mask);part.segmentMask&=mask;
            var material=faces.stream().filter(face->(face.segment()&mask)!=0).toList();
            part.corpseCaps.removeIf(cap->material.stream().noneMatch(f->MaterialConnections.distance(cap.center(),f.triangle())<.0064));
            if(part.manualCutCap && material.stream().noneMatch(f->MaterialConnections.distance(part.cutOffset,f.triangle())<.0064))part.manualCutCap=false;
            Vec3 point=Vec3.ZERO;double area=0;
            for(var face:material)if(face.cap()){
                var t=face.triangle();var center=t.a().point().add(t.b().point()).add(t.c().point()).scale(1/3.0);
                if(Math.abs(center.subtract(source.cutOffset).dot(source.normal))>.02)continue;
                double weight=t.b().point().subtract(t.a().point()).cross(t.c().point().subtract(t.a().point())).length();point=point.add(center.scale(weight));area+=weight;
            }
            if(area>1E-9)part.cutOffset=point.scale(1/area);
            part.connectionsChecked=true;part.restTicks=0;RigidBody.configure(part,arm);
            part.setDeltaMovement(source.getDeltaMovement().add(source.angularVelocity.cross(part.position().subtract(source.position()))));part.angularVelocity=source.angularVelocity;
            part.xRotO=part.getXRot();part.yRotO=part.getYRot();result.add(part);
        }
        return result;
    }
    private static List<SeveredLimb> modelPieces(SeveredLimb source,Armature arm){
        if(source.corpse)return List.of(source);var faces=CorpseCuts.faces(source,arm);var segments=new LinkedHashSet<Integer>();for(var face:faces)segments.add(face.segment());if(segments.size()<2)return List.of(source);
        var result=new ArrayList<SeveredLimb>();for(int mask:segments){
            var tag=new net.minecraft.nbt.CompoundTag();source.saveWithoutId(tag);tag.remove("UUID");var part=new SeveredLimb(BloodySever.LIMB.get(),source.level());part.load(tag);part.segmentMask&=mask;part.materialMask&=BodySegments.regionMask(mask);part.connectionsChecked=true;RigidBody.configure(part,arm);part.setDeltaMovement(source.getDeltaMovement().add(source.angularVelocity.cross(part.position().subtract(source.position()))));part.angularVelocity=source.angularVelocity;part.xRotO=part.getXRot();part.yRotO=part.getYRot();result.add(part);
        }return result;
    }
    public static List<SeveredLimb> spawn(ServerLevel level,SeveredLimb source,Armature arm){
        var parts=split(source,arm);if(parts.size()>1)source.discard();for(var part:parts)level.addFreshEntity(part);return parts;
    }
    public static boolean repair(SeveredLimb source,Armature arm){
        var parts=split(source,arm);if(parts.size()<2)return false;source.discard();for(var part:parts)((ServerLevel)source.level()).addFreshEntity(part);return true;
    }
}
