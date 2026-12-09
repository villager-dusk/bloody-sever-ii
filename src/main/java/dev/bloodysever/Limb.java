package dev.bloodysever;

import java.util.*;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;

public enum Limb {
    HEAD("Head", "Head", "head", "hat"),
    LEFT_ARM("Arm_L", "Hand_L", "leftArm", "leftSleeve"),
    RIGHT_ARM("Arm_R", "Hand_R", "rightArm", "rightSleeve"),
    LEFT_LEG("Thigh_L", "Leg_L", "leftLeg", "leftPants"),
    RIGHT_LEG("Thigh_R", "Leg_R", "rightLeg", "rightPants"),
    TORSO("Torso", "Chest", "body", "jacket");
    public final String root, end;
    public final List<String> parts;
    Limb(String root, String end, String... parts) { this.root=root; this.end=end; this.parts=List.of(parts); }
    public int bit() { return 1 << ordinal(); }
    public boolean contains(Armature a, Joint j) {
        if(this==TORSO)return j.getName().equals("Torso") || j.getName().equals("Chest");
        Joint rootJoint = a.searchJointByName(root);
        return rootJoint != null && descendants(rootJoint, j);
    }
    private static boolean descendants(Joint a, Joint b) {
        if(a == b || a.getId() == b.getId()) return true;
        for (Joint child : a.getSubJoints()) if(descendants(child,b)) return true;
        return false;
    }
    public static Limb forJoint(Armature a, Joint j) {
        if(ModelAnatomy.supports(a))return ModelAnatomy.region(a,j);
        for(Limb limb:values()) if(limb.contains(a,j)) return limb;
        return null;
    }
}
