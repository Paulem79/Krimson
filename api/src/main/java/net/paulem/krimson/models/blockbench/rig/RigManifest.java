package net.paulem.krimson.models.blockbench.rig;

import java.io.IOException;
import java.util.List;

/**
 * Every part a model was baked into: the contract between {@code BbModelBaker}, which decides
 * how cubes are grouped and where each part's geometry was centred, and {@link ModelInstance},
 * which places one display per part.
 */
public record RigManifest(List<RigPart> parts) {
    public RigManifest {
        parts = List.copyOf(parts);
    }

    public int size() {
        return parts.size();
    }

    public static RigManifest of(List<RigPart> parts) throws IOException {
        if (parts.isEmpty()) {
            throw new IOException("no rig parts were baked from the model");
        }
        return new RigManifest(parts);
    }
}
