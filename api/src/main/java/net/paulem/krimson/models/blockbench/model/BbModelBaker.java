package net.paulem.krimson.models.blockbench.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.paulem.krimson.models.blockbench.rig.RigPart;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bakes a {@link BbModel}'s geometry and textures into vanilla item models. Doing this at
 * runtime, when the model is loaded, is what lets the resource pack be generated and served
 * to players without anyone needing to build or install one by hand beforehand.
 *
 * <h2>Parts</h2>
 * A cube can't be individually animated by the client — only a whole {@code ItemDisplay}
 * can be moved — so cubes are grouped into rigid "parts" that each become one item model
 * and one display entity. Every cube of a bone that is unrotated, or rotated in a way the
 * vanilla element format can express (one axis, by 22.5 or 45 degrees), shares one part.
 * Any other rotation needs a part of its own, turned by the display's transformation.
 *
 * <h2>Coordinates</h2>
 * A part's cubes are recentred so the geometry's bounding-box centre lands on model
 * coordinate (8,8,8) — where an {@code ItemDisplay}'s origin renders. {@link RigPart}
 * then carries that original centre (in the model's absolute Blockbench-unit space) so
 * {@code ModelInstance} can place the display correctly at runtime.
 *
 * <h2>Size</h2>
 * Vanilla refuses to load a model with a coordinate outside [-16, 32]. A part larger than
 * that is baked smaller, and {@link BakedPart#scale()} tells the display how much to grow it.
 */
public final class BbModelBaker {
    private static final String[] FACE_NAMES = {"north", "east", "south", "west", "up", "down"};
    private static final float ROUND_EPSILON = 1.0E-4F;
    /** Furthest a coordinate may be from the centre: vanilla's [-16, 32] range around 8. */
    private static final float MAX_EXTENT = 24.0F;

    private BbModelBaker() {
    }

    /** One rigid group of cubes, ready to become one item model and one display entity. */
    public record BakedPart(String id, String bone, JsonObject itemModelJson,
                            float[] center, float[] rotation, float[] pivot,
                            float scale, boolean visibleByDefault) {
    }

    /** Everything {@code ResourcePack.kt} needs to fold this model into the pack. */
    public record BakeResult(List<BakedPart> parts, Map<String, byte[]> textures,
                             List<String> warnings) {
    }

    public static BakeResult bake(BbModel model, String modelBaseName) {
        List<String> textureKeys = new ArrayList<>();
        Map<String, byte[]> textures = new LinkedHashMap<>();
        for (int i = 0; i < model.textures.size(); i++) {
            String key = modelBaseName + "_tex" + i;
            textureKeys.add(key);
            byte[] png = model.textures.get(i).pngBytes;
            if (png != null) {
                textures.put(key, png);
            }
        }

        Map<String, PartAccumulator> bySignature = new LinkedHashMap<>();
        for (BbBone root : model.roots) {
            collectParts(root, bySignature);
        }

        List<BakedPart> parts = new ArrayList<>();
        List<String> warnings = new ArrayList<>(model.warnings);
        int ordinal = 0;
        for (PartAccumulator accumulator : bySignature.values()) {
            BakedPart part = bakePart(accumulator, modelBaseName, ordinal, textureKeys, model);
            if (part != null) {
                parts.add(part);
                ordinal++;
            }
        }
        return new BakeResult(parts, textures, warnings);
    }

    // ------------------------------------------------------------------ grouping

    private static final class PartAccumulator {
        final String bone;
        final float[] rotation;
        final float[] pivot;
        final List<BbCube> cubes = new ArrayList<>();

        PartAccumulator(String bone, float[] rotation, float[] pivot) {
            this.bone = bone;
            this.rotation = rotation;
            this.pivot = pivot;
        }
    }

    private static void collectParts(BbBone bone, Map<String, PartAccumulator> bySignature) {
        for (BbCube cube : bone.cubes) {
            boolean ownPart = hasRotation(cube.rotation) && elementAxis(cube.rotation) < 0;
            float[] rotation = ownPart ? cube.rotation : new float[3];
            float[] pivot = ownPart ? cube.origin : new float[3];
            String signature = bone.name + "|" + key(rotation) + "|" + key(pivot) + "|" + cube.visible;

            PartAccumulator accumulator = bySignature.computeIfAbsent(signature,
                    ignored -> new PartAccumulator(bone.name, rotation, pivot));
            accumulator.cubes.add(cube);
        }
        for (BbBone child : bone.children) {
            collectParts(child, bySignature);
        }
    }

    private static boolean hasRotation(float[] rotation) {
        return Math.abs(rotation[0]) > ROUND_EPSILON || Math.abs(rotation[1]) > ROUND_EPSILON
                || Math.abs(rotation[2]) > ROUND_EPSILON;
    }

    /** The axis (0-2) of a rotation the vanilla element format can hold, or -1 if it cannot. */
    private static int elementAxis(float[] rotation) {
        int axis = -1;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(rotation[i]) <= ROUND_EPSILON) {
                continue;
            }
            float steps = Math.abs(rotation[i]) / 22.5F;
            if (axis >= 0 || (Math.abs(steps - 1.0F) > ROUND_EPSILON && Math.abs(steps - 2.0F) > ROUND_EPSILON)) {
                return -1;
            }
            axis = i;
        }
        return axis;
    }

    private static String key(float[] v) {
        return Math.round(v[0] * 1000.0F) + "," + Math.round(v[1] * 1000.0F) + ","
                + Math.round(v[2] * 1000.0F);
    }

    // ------------------------------------------------------------------ per-part bake

    private static BakedPart bakePart(PartAccumulator accumulator, String modelBaseName, int ordinal,
                                      List<String> textureKeys, BbModel model) {
        float[] minimum = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] maximum = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (BbCube cube : accumulator.cubes) {
            float[] low = new float[3];
            float[] high = new float[3];
            bounds(cube, low, high);
            for (int axis = 0; axis < 3; axis++) {
                minimum[axis] = Math.min(minimum[axis], low[axis]);
                maximum[axis] = Math.max(maximum[axis], high[axis]);
            }
        }
        float[] center = {
                (minimum[0] + maximum[0]) / 2.0F,
                (minimum[1] + maximum[1]) / 2.0F,
                (minimum[2] + maximum[2]) / 2.0F,
        };

        float extent = 0.0F;
        for (int axis = 0; axis < 3; axis++) {
            extent = Math.max(extent, (maximum[axis] - minimum[axis]) / 2.0F);
        }
        float bakedScale = extent > MAX_EXTENT ? MAX_EXTENT / extent : 1.0F;

        JsonArray elements = new JsonArray();
        for (BbCube cube : accumulator.cubes) {
            JsonObject elementJson = cubeToJson(cube, center, bakedScale, model);
            if (elementJson != null) {
                elements.add(elementJson);
            }
        }
        if (elements.isEmpty()) {
            return null; // every face was hidden/untextured: nothing to render.
        }

        String id = modelBaseName + "_p" + String.format("%02d", ordinal);

        JsonObject itemModel = new JsonObject();
        JsonObject texturesJson = new JsonObject();
        for (int i = 0; i < textureKeys.size(); i++) {
            texturesJson.addProperty("tex" + i, "krimson:block/" + textureKeys.get(i));
        }
        if (!textureKeys.isEmpty()) {
            texturesJson.addProperty("particle", "krimson:block/" + textureKeys.get(0));
        }
        itemModel.add("textures", texturesJson);
        itemModel.add("elements", elements);

        boolean visibleByDefault = accumulator.cubes.stream().anyMatch(cube -> cube.visible);

        return new BakedPart(id, accumulator.bone, itemModel, center, accumulator.rotation,
                accumulator.pivot, 1.0F / bakedScale, visibleByDefault);
    }

    private static void bounds(BbCube cube, float[] outLow, float[] outHigh) {
        for (int axis = 0; axis < 3; axis++) {
            float min = Math.min(cube.from[axis], cube.to[axis]);
            float max = Math.max(cube.from[axis], cube.to[axis]);
            outLow[axis] = min - cube.inflate;
            outHigh[axis] = max + cube.inflate;
        }
    }

    private static JsonObject cubeToJson(BbCube cube, float[] center, float bakedScale, BbModel model) {
        JsonObject faces = new JsonObject();
        for (String faceName : FACE_NAMES) {
            BbCube.Face face = cube.faces.get(faceName);
            if (face == null || face.uvPixels == null || face.textureIndex < 0 || model.textures.isEmpty()) {
                continue;
            }
            int index = Math.min(model.textures.size() - 1, face.textureIndex);
            BbModel.BbTexture texture = model.textures.get(index);
            JsonObject faceJson = new JsonObject();
            JsonArray uv = new JsonArray();
            uv.add(round(face.uvPixels[0] * 16.0F / texture.uvWidth));
            uv.add(round(face.uvPixels[1] * 16.0F / texture.uvHeight));
            uv.add(round(face.uvPixels[2] * 16.0F / texture.uvWidth));
            uv.add(round(face.uvPixels[3] * 16.0F / texture.uvHeight));
            faceJson.add("uv", uv);
            faceJson.addProperty("texture", "#tex" + index);
            // Lets the rig tint the whole model at runtime, e.g. the red flash of a hurt mob.
            faceJson.addProperty("tintindex", 0);
            if (face.rotation != 0) {
                faceJson.addProperty("rotation", face.rotation);
            }
            faces.add(faceName, faceJson);
        }
        if (faces.size() == 0) {
            return null;
        }

        float[] low = new float[3];
        float[] high = new float[3];
        bounds(cube, low, high);

        JsonObject elementJson = new JsonObject();
        elementJson.add("from", vec3(toModelSpace(low, center, bakedScale)));
        elementJson.add("to", vec3(toModelSpace(high, center, bakedScale)));
        int axis = elementAxis(cube.rotation);
        if (axis >= 0) {
            JsonObject rotation = new JsonObject();
            rotation.add("origin", vec3(toModelSpace(cube.origin, center, bakedScale)));
            rotation.addProperty("axis", String.valueOf("xyz".charAt(axis)));
            rotation.addProperty("angle", cube.rotation[axis]);
            elementJson.add("rotation", rotation);
        }
        if (cube.lightEmission > 0) {
            elementJson.addProperty("light_emission", cube.lightEmission);
            elementJson.addProperty("shade", false);
        }
        elementJson.add("faces", faces);
        return elementJson;
    }

    private static float[] toModelSpace(float[] point, float[] center, float bakedScale) {
        float[] out = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            out[axis] = (point[axis] - center[axis]) * bakedScale + 8.0F;
        }
        return out;
    }

    private static JsonArray vec3(float[] v) {
        JsonArray array = new JsonArray();
        array.add(round(v[0]));
        array.add(round(v[1]));
        array.add(round(v[2]));
        return array;
    }

    private static float round(float value) {
        return Math.round(value * 100000.0F) / 100000.0F;
    }
}
