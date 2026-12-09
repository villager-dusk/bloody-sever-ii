package dev.bloodysever.client;

import java.util.*;
import dev.bloodysever.*;
import net.minecraft.world.entity.LivingEntity;
import yesman.epicfight.api.client.model.*;

public final class RenderContext {
    public static final class Selection {
        public final LivingEntity entity;
        public final int missing,materialMask,segmentMask;public final Limb only;public final Map<Limb,WeaponSlice> cuts=new EnumMap<>(Limb.class);
        public final List<CutHistory.Operation> previous=new ArrayList<>();public CutHistory.Operation fragment;public boolean fragmentPositive=true;
        public final net.minecraft.client.renderer.MultiBufferSource buffers;public SkinnedMesh skin;
        public final SeveredLimb drop;
        public List<CutMesh.Face> skinCaps=List.of();
        public final net.minecraft.nbt.CompoundTag stains;
        private Selection(int missing,Limb only,LivingEntity entity,SeveredLimb drop,net.minecraft.client.renderer.MultiBufferSource buffers){
            this.entity=entity;
            this.missing=missing;this.only=only;this.buffers=buffers;this.materialMask=drop==null?63:drop.materialMask;
            this.drop=drop;
            this.segmentMask=drop==null?BodySegments.ALL:drop.segmentMask;
            stains=drop!=null?drop.stains:entity!=null?BloodStains.data(entity):new net.minecraft.nbt.CompoundTag();
            if(drop!=null && drop.corpse){previous.addAll(CutHistory.read(drop.priorSlices));}
            else if(drop!=null && drop.slice!=null){
                fragmentPositive=drop.fragmentPositive;
                if(drop.fragment!=null){fragment=drop.fragment;previous.addAll(CutHistory.read(drop.priorSlices));cuts.putAll(fragment.planes());}
                else{fragment=new CutHistory.Operation(Map.of(drop.limb,drop.slice));cuts.put(drop.limb,drop.slice);}
            }else if(entity!=null){previous.addAll(CutHistory.get(entity));for(var op:previous)cuts.putAll(op.planes());}
            for(var op:previous)op.planes().forEach(cuts::putIfAbsent);
        }
        public int missing(){int mask=missing;for(var limb:cuts.keySet())mask&=~limb.bit();return mask;}
        public Limb only(){return only;}
    }
    private static final ThreadLocal<Deque<Selection>> MASK=ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<Map<MeshPart,Boolean>>> SAVED=ThreadLocal.withInitial(ArrayDeque::new);
    public static void begin(LivingEntity e){begin(e,null);}
    public static void begin(LivingEntity e,net.minecraft.client.renderer.MultiBufferSource buffers){MASK.get().push(new Selection(Wounds.mask(e),null,e,null,buffers));}
    public static void only(Limb limb){MASK.get().push(new Selection(0,limb,null,null,null));}
    public static void only(SeveredLimb drop,net.minecraft.client.renderer.MultiBufferSource buffers,SkinnedMesh skin){var selection=new Selection(drop.sourceMissing,drop.corpse?null:drop.limb,null,drop,buffers);selection.skin=skin;MASK.get().push(selection);}
    public static Selection current(){return MASK.get().peek();}
    public static void skin(SkinnedMesh mesh){var selection=current();if(selection!=null)selection.skin=mesh;}
    public static boolean active(){return !MASK.get().isEmpty() && (MASK.get().peek().only()!=null || MASK.get().peek().missing!=0 || MASK.get().peek().materialMask!=63 || MASK.get().peek().segmentMask!=BodySegments.ALL);}
    public static void end(){if(!MASK.get().isEmpty())MASK.get().pop();}
    public static void before(SkinnedMesh mesh){
        Map<MeshPart,Boolean> old=new IdentityHashMap<>();SAVED.get().push(old);
        if(MASK.get().isEmpty())return;
        var selection=MASK.get().peek();
        // A precise fragment can span several regions. Software clipping owns
        // its visibility; hiding all but the primary region opens its contour.
        if(selection.fragment!=null)return;
        if(selection.only()!=null){
            Set<MeshPart> show=Collections.newSetFromMap(new IdentityHashMap<>());
            show.addAll(ArmorMeshParts.parts(mesh,selection.only()));
            for(var part:mesh.getAllParts()){old.put(part,part.isHidden());part.setHidden(!show.contains(part));}
            return;
        }
        int mask=selection.missing();
        for(Limb l:Limb.values())if((mask&l.bit())!=0)for(var part:ArmorMeshParts.parts(mesh,l)){old.put(part,part.isHidden());part.setHidden(true);}
    }
    public static void after(){if(!SAVED.get().isEmpty())SAVED.get().pop().forEach(MeshPart::setHidden);}
}
