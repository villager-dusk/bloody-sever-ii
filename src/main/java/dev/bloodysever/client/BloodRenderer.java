package dev.bloodysever.client;
import java.util.*;
import dev.bloodysever.*;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
/** Thin liquid ribbons and surface-clipped patches, with dark drying and a restrained wet reflection. */
public final class BloodRenderer {
    public static final ResourceLocation DROP=BloodTextures.DROP;
    public static ResourceLocation splatter(int seed){return BloodTextures.splatter(seed);}
    public static final class Droplet extends EntityRenderer<BloodDrop>{
        public Droplet(EntityRendererProvider.Context c){super(c);}
        @Override public ResourceLocation getTextureLocation(BloodDrop d){return BloodTextures.style(DROP);}
        @Override public void render(BloodDrop d,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
            Vec3 velocity=d.getDeltaMovement(),view=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(d.getPosition(partial)).normalize();if(view.lengthSqr()<1E-8)view=new Vec3(0,0,1);
            Vec3 projected=velocity.subtract(view.scale(velocity.dot(view))),axis=projected;
            if(axis.lengthSqr()<1E-8){axis=new Vec3(0,1,0).subtract(view.scale(view.y));if(axis.lengthSqr()<1E-8)axis=new Vec3(1,0,0).subtract(view.scale(view.x));}axis=axis.normalize();
            Vec3 side=axis.cross(view).normalize();
            if(d.burstMist && !SeverConfig.PIXEL_BLOOD.get()){
                mist(d,partial,stack,buffers,light,view,side,axis);
                return;
            }
            double radius=.004+Math.sqrt(Math.max(.001,d.volume))*.085;
            double stretch=Math.min(3,1+projected.length()*3.6);
            Vec3 u=side.scale(radius/Math.sqrt(stretch)),v=axis.scale(radius*stretch);
            if(!SeverConfig.PIXEL_BLOOD.get() && d.burstStreak && d.age<12)liquid(d,partial,stack,buffers,light,view,side,axis,projected.length(),radius);
            var out=buffers.getBuffer(RenderType.entityTranslucent(BloodTextures.style(DROP)));
            quad(out,stack,List.of(new P(u.scale(-1).subtract(v),0,1),new P(u.subtract(v),1,1),new P(u.add(v),1,0),new P(v.subtract(u),0,0)),view,light,d.red/255F,d.green/255F,d.blue/255F,.95F);
        }
        private void liquid(BloodDrop drop,float partial,PoseStack stack,MultiBufferSource buffers,int light,
                            Vec3 view,Vec3 side,Vec3 axis,double speed,double radius){
            double age=drop.age+partial;
            float alpha=(float)Math.min(.97,(12-age)*.22);
            var out=buffers.getBuffer(BloodCloudRenderType.TYPE);
            var random=net.minecraft.util.RandomSource.create(0x5210E8B7L*drop.getId());
            if(speed>.12){
                double length=Math.min(.46,speed*(.39+.075*age));
                double bend=(random.nextDouble()-.5)*length*.95;
                Vec3 previous=Vec3.ZERO,previousWidth=side.scale(radius*.31);
                for(int i=1;i<=5;i++){
                    double t=i/5.0;
                    Vec3 point=axis.scale(-length*t).add(side.scale(bend*t*t));
                    Vec3 width=side.scale(radius*(.48-.37*t)*(.6+random.nextDouble()*.65));
                    quad(out,stack,List.of(sample(previous.subtract(previousWidth)),sample(point.subtract(width)),
                        sample(point.add(width)),sample(previous.add(previousWidth))),view,light,.72F,.033F,.065F,alpha);
                    previous=point;
                    previousWidth=width;
                }
            }
            // The fine spray is visual geometry attached to existing burst drops.
            random.setSeed(0x7B351C41L*drop.getId());
            double expansion=1-Math.exp(-age*.27);
            for(int i=0;i<9;i++){
                Vec3 spread=new Vec3(random.nextDouble()-.5,random.nextDouble()-.5,random.nextDouble()-.5);
                Vec3 point=spread.scale((.30+random.nextDouble()*1.18)*expansion).add(0,-.012*age*age,0);
                double size=.003+random.nextDouble()*.012;
                float shade=.38F+random.nextFloat()*.42F;
                if(i%4==0){
                    Vec3 u=side.scale(size*1.6),v=axis.scale(size*2.1);
                    quad(out,stack,List.of(sample(point.subtract(u).add(v.scale(.5))),sample(point.subtract(u.scale(.65)).subtract(v)),
                        sample(point.add(u.scale(.38)).subtract(v.scale(.72))),sample(point.add(u).subtract(v.scale(.15))),
                        sample(point.add(u.scale(.45)).add(v))),view,light,shade*.75F,.018F,.038F,alpha);
                    Vec3 glint=point.add(v.scale(.38)).subtract(u.scale(.24)).add(view.scale(.001));
                    quad(out,stack,List.of(sample(glint.subtract(u.scale(.3))),sample(glint.subtract(v.scale(.10))),
                        sample(glint.add(u.scale(.4))),sample(glint.add(v.scale(.18)))),view,light,.95F,.37F,.44F,alpha*.7F);
                }else{
                    Vec3 tip=axis.scale(size*(1.2+random.nextDouble()*2.5));
                    Vec3 width=side.scale(size*.65);
                    quad(out,stack,List.of(sample(point.subtract(width)),sample(point.subtract(tip)),
                        sample(point.add(width)),sample(point.add(tip))),view,light,shade,.027F,.057F,alpha);
                }
            }
        }
        private static P sample(Vec3 point){return new P(point,.5,.5);}
        private void mist(BloodDrop drop,float partial,PoseStack stack,MultiBufferSource buffers,int light,Vec3 view,Vec3 side,Vec3 axis){
            float progress=Math.max(0,(drop.age+partial)/drop.mistLifetimeTicks);
            if(progress>=1)return;
            Vec3 up=new Vec3(-view.x*view.y,1-view.y*view.y,-view.z*view.y).normalize();
            if(up.lengthSqr()>.1){axis=up;side=axis.cross(view).normalize();}
            double radius=(.23+.66*Math.sqrt(progress))*(.73+drop.volume*70);
            float alpha=.84F*(1-progress)*(1-progress);
            var out=buffers.getBuffer(BloodCloudRenderType.TYPE);
            double angle=(drop.getId()&31)*Math.PI/16;
            Vec3 lobe=side.scale(Math.cos(angle)*radius*.76).add(axis.scale(Math.sin(angle)*radius*.44));
            cloud(out,stack,light,view,side,axis,lobe,radius*.70,.33F,.015F,.045F,alpha*.63F,angle);
            cloud(out,stack,light,view,side,axis,lobe.scale(-.75),radius*.59,.30F,.012F,.035F,alpha*.54F,angle+2.1);
            cloud(out,stack,light,view,side,axis,Vec3.ZERO,radius,.28F,.010F,.034F,alpha,angle+.9);
        }
        private void cloud(VertexConsumer out,PoseStack stack,int light,Vec3 view,Vec3 side,Vec3 axis,
                           Vec3 offset,double radius,float red,float green,float blue,float alpha,double phase){
            var center=new P(offset,.5,.5);
            var previous=sample(offset.add(side.scale(radius*1.32*(1+.16*Math.sin(phase)))));
            for(int i=1;i<=20;i++){
                double angle=i*Math.PI/10;
                double edge=radius*(1+.16*Math.sin(angle*3+phase)+.10*Math.sin(angle*5));
                var next=sample(offset.add(side.scale(edge*1.32*Math.cos(angle))).add(axis.scale(edge*.83*Math.sin(angle))));
                vertex(out,stack,center,view,light,red,green,blue,alpha);
                vertex(out,stack,previous,view,light,red,green,blue,0);
                vertex(out,stack,next,view,light,red,green,blue,0);
                vertex(out,stack,next,view,light,red,green,blue,0);
                previous=next;
            }
        }
    }
    public static final class Surface extends EntityRenderer<BloodDecal>{
        private record Projection(long tick,List<net.minecraft.world.phys.AABB> boxes){}
        private final Map<BloodDecal,Projection> projections=new WeakHashMap<>();
        public Surface(EntityRendererProvider.Context c){super(c);}
        private List<net.minecraft.world.phys.AABB> surfaces(BloodDecal d){
            long bucket=d.level().getGameTime()/20;var cached=projections.get(d);if(cached!=null && cached.tick==bucket)return cached.boxes;
            var boxes=new ArrayList<net.minecraft.world.phys.AABB>();int axis=d.face.getAxis().ordinal();boolean positive=d.face.getAxisDirection()==net.minecraft.core.Direction.AxisDirection.POSITIVE;
            double plane=axis==0?(positive?d.surface.maxX:d.surface.minX):axis==1?(positive?d.surface.maxY:d.surface.minY):(positive?d.surface.maxZ:d.surface.minZ);
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){var pos=axis==0?d.support.offset(0,a,b):axis==1?d.support.offset(a,0,b):d.support.offset(a,b,0);if(!d.level().getFluidState(pos).isEmpty())continue;
                for(var box:d.level().getBlockState(pos).getCollisionShape(d.level(),pos).toAabbs()){var world=box.move(pos);double face=axis==0?(positive?world.maxX:world.minX):axis==1?(positive?world.maxY:world.minY):(positive?world.maxZ:world.minZ);if(Math.abs(face-plane)<.001)boxes.add(world.inflate(axis==0?.006:0,axis==1?.006:0,axis==2?.006:0));}}
            projections.put(d,new Projection(bucket,boxes));return boxes;
        }
        @Override public ResourceLocation getTextureLocation(BloodDecal d){return d.face==net.minecraft.core.Direction.UP && d.volume()>.08F?BloodTextures.pool(d.seed):splatter(d.seed);}
        @Override public boolean shouldRender(BloodDecal d,net.minecraft.client.renderer.culling.Frustum f,double x,double y,double z){return d.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())<64*64 && f.isVisible(d.getBoundingBox().inflate(2));}
        @Override public void render(BloodDecal d,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
            if(d.kind()==1 && !SeverConfig.BLOOD_TRAILS.get() || d.kind()==2 && !SeverConfig.CORPSE_TRAILS.get())return;
            if(d.kind()==1){renderFootprint(d,stack,buffers,light);return;}
            if(SeverConfig.POOL_FUSION.get() && BloodPoolMesh.pool(d) && BloodPoolMesh.render(d,stack,light))return;
            Vec3 n=Vec3.atLowerCornerOf(d.face.getNormal());Vec3 u=n.cross(Math.abs(n.y)>.9?new Vec3(0,0,1):new Vec3(0,1,0)).normalize(),v=n.cross(u).normalize();double r=d.radius(),flow=d.flow();boolean wall=Math.abs(n.y)<.1;if(wall){u=new Vec3(n.z,0,-n.x);v=new Vec3(0,1,0);}else{double angle=(d.seed&1023)*Math.PI/512;var old=u;u=u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));v=v.scale(Math.cos(angle)).subtract(old.scale(Math.sin(angle)));}
            boolean simpleWall=wall && !SeverConfig.WALL_FLOW.get();
            Vec3 tangent=SeverConfig.DIRECTIONAL_BLOOD.get() || d.kind()!=0?d.tangent():Vec3.ZERO;if(tangent.lengthSqr()>.01){u=tangent;v=n.cross(u).normalize();}
            double width=r*(SeverConfig.DIRECTIONAL_BLOOD.get()?d.stretch():1),height=r+(simpleWall?flow/2:0);
            if(d.kind()==1){width=.13;height=.052;}else if(d.kind()==2){width=.19;height=.075;}
            Vec3 center=d.position().add(0,simpleWall?-flow/2:0,0);List<P> poly=new ArrayList<>(List.of(new P(center.subtract(u.scale(width)).subtract(v.scale(height)),0,1),new P(center.add(u.scale(width)).subtract(v.scale(height)),1,1),new P(center.add(u.scale(width)).add(v.scale(height)),1,0),new P(center.subtract(u.scale(width)).add(v.scale(height)),0,0)));
            for(var bounds:surfaces(d)){var section=poly;for(int axis=0;axis<3;axis++){section=clip(section,axis,axis==0?bounds.minX:axis==1?bounds.minY:bounds.minZ,true);section=clip(section,axis,axis==0?bounds.maxX:axis==1?bounds.maxY:bounds.maxZ,false);}if(section.size()<3)continue;
            var local=new ArrayList<P>();for(var p:section)local.add(new P(p.point.subtract(d.position()),p.u,p.v));float wet=(float)Math.max(0,1-d.freshAge()/(300+1000*Math.min(.4,d.volume()))),fade=Math.max(0,Math.min(1,(SeverConfig.DECAL_LIFETIME.get()-d.age)/200F));var out=buffers.getBuffer(RenderType.entityTranslucent(getTextureLocation(d)));quad(out,stack,local,n,light,.16F+.43F*wet,.009F+.013F*wet,.015F+.017F*wet,.95F*fade);
            Vec3 eye=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(d.position()).normalize();double gleam=(.025+.1*Math.pow(1-Math.abs(n.dot(eye)),3))*wet;if(!SeverConfig.PIXEL_BLOOD.get() && gleam>.005){var shiny=new ArrayList<P>();for(var p:local)shiny.add(new P(p.point.add(n.scale(.0008)),p.u,p.v));quad(buffers.getBuffer(RenderType.entityTranslucent(BloodTextures.GLOSS)),stack,shiny,n,light,.95F,.45F,.48F,(float)gleam*fade);}
            }
            if(SeverConfig.WALL_FLOW.get() && wall && d.kind()==0 && d.volume()>.035F)renderRivulets(d,stack,buffers,light,r,flow);
        }
        private void renderFootprint(BloodDecal d,PoseStack stack,MultiBufferSource buffers,int light){
            Vec3 u=d.tangent().lengthSqr()>.01?d.tangent():new Vec3(0,0,1),v=new Vec3(-u.z,0,u.x),n=new Vec3(0,1,0);
            float fade=Math.max(0,Math.min(1,(SeverConfig.DECAL_LIFETIME.get()-d.age)/200F))*(float)Math.min(.85,d.volume()/.003);
            var out=buffers.getBuffer(RenderType.entityTranslucent(BloodTextures.style(BloodTextures.POOL)));
            for(int pad=0;pad<2;pad++){
                var polygon=new ArrayList<P>();double center=pad==0?-.07:.045,length=pad==0?.045:.082,width=pad==0?.038:.052;
                for(int i=0;i<16;i++){double a=-i*Math.PI/8;polygon.add(new P(d.position().add(u.scale(center+Math.cos(a)*length)).add(v.scale(Math.sin(a)*width)),.5,.5));}
                for(var bounds:surfaces(d)){var section=clipped(polygon,bounds);if(section.size()<3)continue;var local=new ArrayList<P>();for(var p:section)local.add(new P(p.point.subtract(d.position()),.5,.5));quad(out,stack,local,n,light,.36F,.014F,.024F,fade);}
            }
        }
        private List<P> clipped(List<P> poly,net.minecraft.world.phys.AABB bounds){
            var section=poly;for(int a=0;a<3;a++){section=clip(section,a,a==0?bounds.minX:a==1?bounds.minY:bounds.minZ,true);section=clip(section,a,a==0?bounds.maxX:a==1?bounds.maxY:bounds.maxZ,false);}return section;
        }
        private void renderRivulets(BloodDecal d,PoseStack stack,MultiBufferSource buffers,int light,double radius,double flow){
            Vec3 n=Vec3.atLowerCornerOf(d.face.getNormal()),side=new Vec3(n.z,0,-n.x);
            float wet=(float)Math.max(0,1-d.freshAge()/700.0),fade=Math.max(0,Math.min(1,(SeverConfig.DECAL_LIFETIME.get()-d.age)/200F));
            var out=buffers.getBuffer(RenderType.entityTranslucent(BloodTextures.style(BloodTextures.POOL)));
            var supports=surfaces(d);
            for(int branch=0;branch<3;branch++){
                double length=flow*(branch==1?1:.55+.1*((d.seed>>branch)&3)),offset=(branch-1)*radius*.36;
                int steps=Math.max(1,(int)Math.ceil(length/.055));
                for(int i=0;i<steps;i++){
                    double a=i/(double)steps,b=(i+1)/(double)steps;
                    double bendA=Math.sin(a*5+(d.seed&15))*.012*a,bendB=Math.sin(b*5+(d.seed&15))*.012*b;
                    Vec3 p=d.position().add(side.scale(offset*(1-a*.65)+bendA)).add(0,-length*a,0),q=d.position().add(side.scale(offset*(1-b*.65)+bendB)).add(0,-length*b,0);
                    double width=.005+Math.min(.018,d.volume()*.065)*(1-a*.5);
                    var poly=List.of(new P(p.subtract(side.scale(width)),.5,.5),new P(q.subtract(side.scale(width*.9)),.5,.5),new P(q.add(side.scale(width*.9)),.5,.5),new P(p.add(side.scale(width)),.5,.5));
                    for(var bounds:supports){var section=clipped(poly,bounds);if(section.size()<3)continue;var local=new ArrayList<P>();for(var vertex:section)local.add(new P(vertex.point.subtract(d.position()),.5,.5));quad(out,stack,local,n,light,.32F+.16F*wet,.008F,.018F,.85F*fade);}
                }
            }
        }
    }
    private record P(Vec3 point,double u,double v){}
    private static double axis(Vec3 p,int a){return a==0?p.x:a==1?p.y:p.z;}
    private static List<P> clip(List<P> input,int axis,double bound,boolean above){if(input.isEmpty())return input;boolean all=true,any=false;for(var p:input){double d=axis(p.point,axis)-bound;boolean inside=above?d>=0:d<=0;all&=inside;any|=inside;}if(all)return input;if(!any)return List.of();var result=new ArrayList<P>();for(int i=0;i<input.size();i++){var a=input.get((i+input.size()-1)%input.size());var b=input.get(i);double da=axis(a.point,axis)-bound,db=axis(b.point,axis)-bound;boolean ia=above?da>=0:da<=0,ib=above?db>=0:db<=0;if(ia!=ib){double t=da/(da-db);result.add(new P(a.point.lerp(b.point,t),a.u+(b.u-a.u)*t,a.v+(b.v-a.v)*t));}if(ib)result.add(b);}return result;}
    private static void quad(VertexConsumer out,PoseStack stack,List<P> poly,Vec3 normal,int light,float r,float g,float b,float a){
        for(int i=1;i+1<poly.size();i++){vertex(out,stack,poly.get(0),normal,light,r,g,b,a);vertex(out,stack,poly.get(i),normal,light,r,g,b,a);vertex(out,stack,poly.get(i+1),normal,light,r,g,b,a);vertex(out,stack,poly.get(i+1),normal,light,r,g,b,a);}
    }
    private static void vertex(VertexConsumer out,PoseStack stack,P p,Vec3 normal,int light,float r,float g,float b,float a){var vertex=VertexTransforms.position(out,stack.last().pose(),(float)p.point.x,(float)p.point.y,(float)p.point.z).color(r,g,b,a).uv((float)p.u,(float)p.v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light);VertexTransforms.normal(vertex,stack.last().normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();}
}
