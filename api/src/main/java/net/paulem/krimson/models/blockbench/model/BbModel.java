package net.paulem.krimson.models.blockbench.model;

import net.paulem.krimson.models.blockbench.BlockbenchDisplayModel;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The skeleton, geometry, textures and animation library parsed out of a .bbmodel. */
public final class BbModel {
    public final BlockbenchDisplayModel parent;

    public final List<BbBone> roots = new ArrayList<>();
    public final Map<String, BbBone> bones = new LinkedHashMap<>();
    public final Map<String, BbAnimation> animations = new LinkedHashMap<>();

    /** Raw PNG textures embedded in the .bbmodel, in declaration order. */
    public final List<BbTexture> textures = new ArrayList<>();
    /** Named points authored in Blockbench, e.g. the tip of a sword or the inside of a mouth. */
    public final Map<String, Locator> locators = new LinkedHashMap<>();
    /** Things in the file that could not be honoured, worth telling the model's author about. */
    public final List<String> warnings = new ArrayList<>();

    public BbModel(BlockbenchDisplayModel parent) {
        this.parent = parent;
    }

    public BbAnimation animation(String name) {
        return animations.get(name);
    }

    /** One texture embedded in the .bbmodel as a base64 data URI. */
    public static final class BbTexture {
        public final String name;
        public final byte[] pngBytes;
        /** UV space faces using this texture are expressed in; each texture may have its own. */
        public final float uvWidth;
        public final float uvHeight;

        public BbTexture(String name, byte[] pngBytes, float uvWidth, float uvHeight) {
            this.name = name;
            this.pngBytes = pngBytes;
            this.uvWidth = uvWidth;
            this.uvHeight = uvHeight;
        }
    }

    /**
     * A Blockbench locator: a point that follows a bone.
     *
     * @param bone     the bone it is attached to
     * @param position rest position in the model's absolute space, in Blockbench units
     */
    public record Locator(String bone, float[] position) {
    }
}
