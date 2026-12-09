package dev.bloodysever.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.*;

/** Render-thread scratch values, copied to scalar arguments before any consumer callback. */
final class VertexTransforms {
    private static final Vector4f POSITION=new Vector4f();
    private static final Vector3f NORMAL=new Vector3f();
    static VertexConsumer position(VertexConsumer out,Matrix4f matrix,float x,float y,float z){
        var p=POSITION.set(x,y,z,1).mul(matrix);return out.vertex(p.x,p.y,p.z);
    }
    static VertexConsumer normal(VertexConsumer out,Matrix3f matrix,float x,float y,float z){
        var n=NORMAL.set(x,y,z).mul(matrix);return out.normal(n.x,n.y,n.z);
    }
}
