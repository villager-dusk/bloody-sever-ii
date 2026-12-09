package dev.bloodysever.client;

import dev.bloodysever.CutMesh;
import dev.bloodysever.Limb;
import dev.bloodysever.PlanarCut;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Projects the joint-driven bone cores onto an exposed cut surface. */
final class BoneSections {
    static List<PlanarCut.Triangle> exposed(List<CutMesh.Face> faces, Armature arm, OpenMatrix4f[] poses) {
        var result = new ArrayList<PlanarCut.Triangle>();
        for (var face : faces) {
            if (!face.cap()) continue;
            var region = face.region();
            var start = origin(arm, poses, region.root);
            var end = origin(arm, poses, region.end);
            if (start == null || end == null) continue;
            var triangle = face.triangle();
            Vec3 normal = triangle.a().normal().normalize();
            Vec3 anchor = triangle.a().point();
            double a = start.subtract(anchor).dot(normal);
            double b = end.subtract(anchor).dot(normal);
            double radius = region == Limb.HEAD ? .075 : region == Limb.TORSO ? .038 : .033;
            double fraction = Math.abs(a-b) < 1e-6 ? .5 : Math.max(0,Math.min(1,a/(a-b)));
            Vec3 core = start.lerp(end,fraction);
            double distance = core.subtract(anchor).dot(normal);
            if (Math.abs(distance) > radius) continue;
            Vec3 center = core.subtract(normal.scale(distance));
            double width = Math.sqrt(radius*radius-distance*distance);
            Vec3 u = normal.cross(Math.abs(normal.y)>.9 ? new Vec3(1,0,0) : new Vec3(0,1,0)).normalize();
            Vec3 v = normal.cross(u);
            List<PlanarCut.Triangle> pieces = List.of(triangle);
            for (int i=0; i<8 && !pieces.isEmpty(); i++) {
                double angle=i*Math.PI/4;
                Vec3 edge=u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
                var plane=new PlanarCut.Plane(center.add(edge.scale(width)),edge.scale(-1));
                var next=new ArrayList<PlanarCut.Triangle>();
                for(var piece:pieces) next.addAll(PlanarCut.triangles(PlanarCut.clip(piece.a(),piece.b(),piece.c(),plane,true)));
                pieces=next;
            }
            for(var piece:pieces) result.add(new PlanarCut.Triangle(lift(piece.a(),normal),lift(piece.b(),normal),lift(piece.c(),normal)));
        }
        return result;
    }

    private static PlanarCut.Vertex lift(PlanarCut.Vertex v, Vec3 normal) {
        return new PlanarCut.Vertex(v.point().add(normal.scale(.003)),normal,.5,.5);
    }

    private static Vec3 origin(Armature arm, OpenMatrix4f[] poses, String name) {
        var joint=arm.searchJointByName(name);
        return joint==null || joint.getId()>=poses.length ? null : OpenMatrix4f.transform(poses[joint.getId()],Vec3.ZERO);
    }
}
