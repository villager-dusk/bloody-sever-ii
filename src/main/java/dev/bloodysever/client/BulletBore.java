package dev.bloodysever.client;

import dev.bloodysever.BloodStains;
import dev.bloodysever.CutMesh;
import dev.bloodysever.PlanarCut;
import dev.bloodysever.WeaponSlice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;

/** Subtracts a bounded octagonal bore from the posed triangles. */
final class BulletBore {
    static List<CutMesh.Face> cut(List<CutMesh.Face> faces, Armature arm, OpenMatrix4f[] poses,
                                 List<BloodStains.Stain> stains, long now) {
        for (var stain : stains) {
            long age = now - stain.born();
            if (!stain.bullet() || age < 0 || age >= BloodStains.lifetime(stain)
                    || stain.depth() <= 0 || !Double.isFinite(stain.depth())
                    || stain.axis().lengthSqr() < .5 || !Double.isFinite(stain.axis().lengthSqr())) continue;
            var joint = arm.searchJointByName(stain.joint());
            if (joint == null || joint.getId() >= poses.length) continue;
            var pose = poses[joint.getId()];
            Vec3 exit = OpenMatrix4f.transform(pose, stain.point());
            Vec3 axis = WeaponSlice.direction(pose, stain.axis());
            double radius = stain.radius() * .62;
            if (radius > .045) {
                // Keep the central channel narrow. Flare only the two mouths.
                faces = cutOne(faces, exit, axis, stain.depth(), radius / 5, .09);
                double pocket = Math.min(.035, stain.depth() * .17);
                Vec3 entry = exit.subtract(axis.scale(stain.depth()));
                faces = cutOne(faces, exit, axis, pocket, radius, .012);
                faces = cutOne(faces, entry, axis.scale(-1), pocket, radius * .78, .012);
            } else faces = cutOne(faces, exit, axis, stain.depth(), radius, .09);
        }
        return faces;
    }

    private static List<CutMesh.Face> cutOne(List<CutMesh.Face> faces, Vec3 exit,
                                             Vec3 axis, double depth, double radius, double margin) {
        var planes = new ArrayList<PlanarCut.Plane>(10);
        Vec3 u = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = axis.cross(u);
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * i / 4;
            Vec3 outward = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            double variation = radius > .045 ? 1 + .22 * Math.sin(i * 2.4 + exit.x * 11) : 1;
            planes.add(new PlanarCut.Plane(exit.add(outward.scale(radius * variation)), outward));
        }
        planes.add(new PlanarCut.Plane(exit.add(axis.scale(.09)), axis));
        planes.add(new PlanarCut.Plane(exit.subtract(axis.scale(depth + margin)), axis.scale(-1)));
        var result = new ArrayList<CutMesh.Face>(faces.size());
        // The octagon uses an apothem, so its vertices extend past radius.
        Vec3 front = exit.add(axis.scale(.09));
        Vec3 back = exit.subtract(axis.scale(depth + margin));
        double padding = radius * 1.22 / Math.cos(Math.PI / 8) + 1e-7;
        for (var face : faces) {
            var triangle = face.triangle();
            if (outside(triangle, front, back, padding) || separated(triangle, planes)) {
                result.add(face);
                continue;
            }
            List<PlanarCut.Vertex> inside = List.of(triangle.a(), triangle.b(), triangle.c());
            var pieces = new ArrayList<CutMesh.Face>();
            for (var plane : planes) {
                for (var piece : PlanarCut.triangles(clip(inside, plane, 1))) {
                    pieces.add(new CutMesh.Face(piece, face.region(), face.cap(), face.segment()));
                }
                inside = clip(inside, plane, -1);
                if (inside.size() < 3) break;
            }
            if (inside.size() < 3) result.add(face);
            else result.addAll(pieces);
        }
        return result;
    }

    private static boolean separated(PlanarCut.Triangle triangle, List<PlanarCut.Plane> planes) {
        for (var plane : planes) {
            if (plane.distance(triangle.a().point()) >= 0 && plane.distance(triangle.b().point()) >= 0
                    && plane.distance(triangle.c().point()) >= 0) return true;
        }
        return false;
    }

    private static boolean outside(PlanarCut.Triangle triangle, Vec3 front, Vec3 back, double padding) {
        var a = triangle.a().point();
        var b = triangle.b().point();
        var c = triangle.c().point();
        return outsideAxis(a.x,b.x,c.x,front.x,back.x,padding)
                || outsideAxis(a.y,b.y,c.y,front.y,back.y,padding)
                || outsideAxis(a.z,b.z,c.z,front.z,back.z,padding);
    }

    private static boolean outsideAxis(double a, double b, double c, double front, double back, double padding) {
        double min = Math.min(front,back) - padding;
        double max = Math.max(front,back) + padding;
        return a < min && b < min && c < min || a > max && b > max && c > max;
    }

    private static List<PlanarCut.Vertex> clip(List<PlanarCut.Vertex> polygon, PlanarCut.Plane plane, int side) {
        var result = new ArrayList<PlanarCut.Vertex>();
        var previous = polygon.get(polygon.size() - 1);
        double a = plane.distance(previous.point()) * side;
        for (var vertex : polygon) {
            double b = plane.distance(vertex.point()) * side;
            if ((a >= 0) != (b >= 0)) result.add(previous.lerp(vertex, a / (a - b)));
            if (b >= 0) result.add(vertex);
            previous = vertex;
            a = b;
        }
        return result;
    }
}
