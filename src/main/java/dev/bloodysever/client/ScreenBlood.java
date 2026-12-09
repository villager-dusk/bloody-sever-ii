package dev.bloodysever.client;

import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.bloodysever.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=BloodySever.ID,value=Dist.CLIENT)
public final class ScreenBlood {
    private record Drop(float x,float y,float size,float opacity,float drip,int texture,int color,long born,int life,boolean streak,float vx,float vy){}
    private record Mist(float x,float y,float strength,long born){}
    private static final Deque<Mist> MIST=new ArrayDeque<>();
    private static final ResourceLocation MIST_TEXTURE=new ResourceLocation(BloodySever.ID,"textures/blood/lens_mist.png");
    private static final List<Drop> DROPS=new ArrayList<>();
    private static net.minecraft.client.multiplayer.ClientLevel level;
    private static final ResourceLocation[] TEXTURES=new ResourceLocation[dev.bloodysever.BloodLooks.SPLATTERS];
    static {for(int i=0;i<dev.bloodysever.BloodLooks.SPLATTERS;i++)TEXTURES[i]=new ResourceLocation(BloodySever.ID,"textures/blood/splatter_"+i+".png");}
    private static final ResourceLocation[] FACE_DROPS = new ResourceLocation[4];
    static {
        for (int i=0;i<FACE_DROPS.length;i++)
            FACE_DROPS[i]=new ResourceLocation(BloodySever.ID,"textures/blood/face_drop_"+i+".png");
    }
    public static void receive(EffectPackets.Splatter packet){
        var mc=Minecraft.getInstance();if(mc.level==null || mc.player==null || !Float.isFinite(packet.strength()))return;
        if(level!=mc.level)clear();level=mc.level;
        float strength=Math.max(0,Math.min(1,packet.strength()));var random=new Random(packet.seed());
        Vec3 to=packet.origin().subtract(mc.gameRenderer.getMainCamera().getPosition()).normalize(),look=mc.player.getLookAngle(),right=look.cross(new Vec3(0,1,0)).normalize(),up=right.cross(look).normalize();
        float heading=(float)Math.atan2(-to.dot(up),to.dot(right));
        long now=mc.level.getGameTime();
        boolean pixel=SeverConfig.PIXEL_BLOOD.get();
        if (!pixel && strength >= .12F) {
            if (MIST.size()>=5) MIST.removeFirst();
            MIST.addLast(new Mist(.5F+(float)to.dot(right)*.29F,.5F-(float)to.dot(up)*.26F,strength,now));
        }
        int mainDrops=3+(int)(strength*8);
        int flecks=pixel?0:4+(int)(strength*7);
        int streaks=pixel?0:1+(int)(strength*3);
        for(int i=0;i<mainDrops+flecks+streaks;i++){
            if(DROPS.size()>=48)DROPS.remove(0);
            double angle=heading+random.nextGaussian()*1.05;
            double reach=.47+random.nextDouble()*.6;
            float x=(float)(.5+Math.cos(angle)*.49*reach);
            float y=(float)(.5+Math.sin(angle)*.49*reach);
            float size=.027F+random.nextFloat()*(.09F+strength*.17F);
            boolean streak=i>=mainDrops+flecks;
            if (streak) size*=.63F;
            else if (i>=mainDrops) size*=.24F;
            float speed=.05F+random.nextFloat()*.11F;
            float vx=(float)Math.cos(angle)*speed,vy=(float)Math.sin(angle)*speed;
            DROPS.add(new Drop(x,y,size,.35F+strength*.48F,
                    random.nextFloat()*.14F,random.nextInt(TEXTURES.length),packet.color(),now,
                    64+random.nextInt(74),streak,vx,vy));
        }
    }

    public static void render(GuiGraphics graphics,float partial,int width,int height){
        var mc=Minecraft.getInstance();if(mc.level==null || !mc.options.getCameraType().isFirstPerson() || mc.options.hideGui || mc.player==null || mc.player.isSpectator())return;
        long now=mc.level.getGameTime();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        try{
            if (!SeverConfig.PIXEL_BLOOD.get()) {
                for (var mist:MIST) {
                    float age=now-mist.born+partial;
                    if (age<0 || age>=22) continue;
                    float t=age/22;
                    float opacity=mist.strength*1.25F*(1-t)*(1-t);
                    int w=(int)(width*(.52F+t*.34F));
                    int h=(int)(height*(.59F+t*.38F));
                    RenderSystem.setShaderColor(1,1,1,opacity);
                    graphics.blit(MIST_TEXTURE,(int)(mist.x*width-w*.5F),
                            (int)((mist.y+t*.04F)*height-h*.5F),w,h,0,0,256,256,256,256);
                }
            }
            for(var drop:DROPS){
            float age=now-drop.born+partial;if(age<0 || age>drop.life)continue;
            float fade=Math.min(1,(drop.life-age)/42F);
            float slide=slide(age);
            float travel=drop.drip*slide*slide;
            float impact=1-(float)Math.exp(-age/3);
            float screenY=drop.y+travel+drop.vy*impact;
            if (screenY>1.3F) continue;
            float scale=drop.size*Math.min(width,height)/32F;
            if (drop.streak) drawTrail(graphics, drop, age, width, height, scale, fade);
            var pose=graphics.pose();
            pose.pushPose();
            pose.translate((drop.x+drop.vx*impact)*width,screenY*height,0);
            pose.scale(scale,scale*(1+7F*slide*drop.drip),1);
            pose.translate(-16,-16,0);
            int color=drop.color;
            boolean pixel=SeverConfig.PIXEL_BLOOD.get();
            var texture=pixel?BloodTextures.splatter(drop.texture):FACE_DROPS[drop.texture % FACE_DROPS.length];
            RenderSystem.setShaderColor(pixel?((color>>16)&255)/255F:1,pixel?((color>>8)&255)/255F:1,
                    pixel?(color&255)/255F:1,drop.opacity*fade*fade);
            graphics.blit(texture,0,0,32,32,0,0,32,32,32,32);
            pose.popPose();
        }}finally{RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableBlend();}
    }
    private static float slide(float age) {
        return Math.min(1, Math.max(0,age-5)/56F);
    }

    private static void drawTrail(GuiGraphics graphics, Drop drop, float age, int width, int height,
                                  float scale, float fade) {
        // Follow the bead's own path so the tail curves from impact into gravity.
        for (int i=8; i>=1; i--) {
            float tail=i/9F;
            float t=Math.max(0,age-i*1.1F);
            float slide=slide(t);
            float impact=1-(float)Math.exp(-t/3);
            float x=(drop.x+drop.vx*impact)*width;
            float y=(drop.y+drop.vy*impact+drop.drip*slide*slide)*height;
            float dx=drop.vx*(float)Math.exp(-t/3)*width/3;
            float dy=(drop.vy*(float)Math.exp(-t/3)/3+(t>5 && t<61?drop.drip*2*slide/56:0))*height;
            float breadth=scale*(.30F-.23F*tail);
            float length=Math.max(breadth,(float)Math.hypot(dx,dy)*1.4F/32);
            var pose=graphics.pose();
            pose.pushPose();
            pose.translate(x,y,0);
            pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(-dx,dy)));
            pose.scale(breadth,length,1);
            RenderSystem.setShaderColor(.78F,.65F,.67F,drop.opacity*fade*fade*(1-tail)*.66F);
            graphics.blit(FACE_DROPS[drop.texture % FACE_DROPS.length],-16,-16,32,32,0,0,32,32,32,32);
            pose.popPose();
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){if(event.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();if(mc.level==null || level!=null && mc.level!=level){clear();return;}long now=mc.level.getGameTime();DROPS.removeIf(d->now-d.born>d.life);MIST.removeIf(m->now-m.born>=22);}
    public static int count(){return DROPS.size();}
    public static void clear(){DROPS.clear();MIST.clear();level=null;}
}
