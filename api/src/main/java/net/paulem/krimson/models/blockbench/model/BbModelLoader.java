package net.paulem.krimson.models.blockbench.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.paulem.krimson.models.blockbench.BlockbenchDisplayModel;
import net.paulem.krimson.models.blockbench.anim.AnimationEvent;
import net.paulem.krimson.models.blockbench.anim.BbAnimation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public final class BbModelLoader {
    private BbModelLoader() {
    }

    public static BbModel load(InputStream input, BlockbenchDisplayModel parent) throws IOException {
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            return parse(root, parent);
        }
    }

    public static BbModel parse(JsonObject root, BlockbenchDisplayModel parent) {
        return new Parser(root, new BbModel(parent)).parse();
    }

    /** Everything one parse needs to share between its steps. */
    private static final class Parser {
        private static final String ROOT_BONE = "__root";

        private final JsonObject root;
        private final BbModel model;
        private final Map<String, Integer> textureIndexByUuid = new HashMap<>();
        private final Map<String, JsonObject> groups = new HashMap<>();
        private final Map<String, JsonObject> elements = new HashMap<>();
        /** Animations refer to bones by uuid, which stays right even when names repeat. */
        private final Map<String, String> boneNameByUuid = new HashMap<>();

        Parser(JsonObject root, BbModel model) {
            this.root = root;
            this.model = model;
        }

        BbModel parse() {
            parseTextures();
            index("groups", groups);
            index("elements", elements);

            BbBone rootBone = new BbBone(ROOT_BONE);
            for (JsonElement node : array(root, "outliner")) {
                addNode(node, rootBone);
            }
            model.roots.addAll(rootBone.children);
            boolean holdsLocator = model.locators.values().stream()
                    .anyMatch(locator -> locator.bone().equals(ROOT_BONE));
            if (!rootBone.cubes.isEmpty() || holdsLocator) {
                // Whatever sits outside any group still belongs to the model.
                rootBone.children.clear();
                model.bones.put(ROOT_BONE, rootBone);
                model.roots.add(rootBone);
            }

            parseAnimations();
            return model;
        }

        // -------------------------------------------------------------- outliner

        private void index(String key, Map<String, JsonObject> byUuid) {
            for (JsonElement element : array(root, key)) {
                if (element.isJsonObject() && element.getAsJsonObject().has("uuid")) {
                    JsonObject json = element.getAsJsonObject();
                    byUuid.put(json.get("uuid").getAsString(), json);
                }
            }
        }

        /** An outliner node is an element's uuid, a group's uuid, or a (possibly partial) group. */
        private void addNode(JsonElement node, BbBone parent) {
            if (node.isJsonPrimitive()) {
                String uuid = node.getAsString();
                if (elements.containsKey(uuid)) {
                    addElement(elements.get(uuid), parent);
                } else if (groups.containsKey(uuid)) {
                    parent.children.add(buildBone(groups.get(uuid), groups.get(uuid)));
                }
            } else if (node.isJsonObject()) {
                JsonObject json = node.getAsJsonObject();
                // Since format 5.0 the outliner only holds the tree; the data is in "groups".
                JsonObject data = groups.getOrDefault(string(json, "uuid", ""), json);
                parent.children.add(buildBone(json, data));
            }
        }

        private BbBone buildBone(JsonObject node, JsonObject data) {
            String uuid = string(node, "uuid", "");
            String wanted = string(data, "name", string(node, "name", uuid));
            String name = wanted;
            for (int copy = 2; model.bones.containsKey(name); copy++) {
                name = wanted + "_" + copy;
            }
            if (!name.equals(wanted)) {
                model.warnings.add("two groups are named \"" + wanted + "\"; one is now \"" + name + "\"");
            }

            BbBone bone = new BbBone(name);
            readVec3(node, "origin", bone.origin);
            readVec3(node, "rotation", bone.rotation);
            readVec3(data, "origin", bone.origin);
            readVec3(data, "rotation", bone.rotation);
            model.bones.put(name, bone);
            boneNameByUuid.put(uuid, name);

            for (JsonElement child : array(node.has("children") ? node : data, "children")) {
                addNode(child, bone);
            }
            return bone;
        }

        private void addElement(JsonObject json, BbBone bone) {
            switch (string(json, "type", "cube")) {
                case "cube" -> {
                    if (!json.has("export") || json.get("export").getAsBoolean()) {
                        bone.cubes.add(buildCube(json));
                    }
                }
                case "locator", "null_object" -> {
                    float[] position = new float[3];
                    readVec3(json, json.has("position") ? "position" : "from", position);
                    model.locators.put(string(json, "name", "locator"),
                            new BbModel.Locator(bone.name, position));
                }
                default -> model.warnings.add("\"" + string(json, "name", "?") + "\" is a "
                        + string(json, "type", "?") + ", only cubes can be displayed");
            }
        }

        private BbCube buildCube(JsonObject json) {
            BbCube cube = new BbCube();
            readVec3(json, "from", cube.from);
            readVec3(json, "to", cube.to);
            readVec3(json, "origin", cube.origin);
            readVec3(json, "rotation", cube.rotation);
            if (json.has("inflate")) {
                cube.inflate = json.get("inflate").getAsFloat();
            }
            if (json.has("visibility")) {
                cube.visible = json.get("visibility").getAsBoolean();
            }
            if (json.has("light_emission")) {
                cube.lightEmission = json.get("light_emission").getAsInt();
            }
            if (json.has("faces")) {
                for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("faces").entrySet()) {
                    JsonObject faceJson = entry.getValue().getAsJsonObject();
                    BbCube.Face face = new BbCube.Face();
                    JsonArray uv = array(faceJson, "uv");
                    if (uv.size() == 4) {
                        face.uvPixels = new float[]{
                                uv.get(0).getAsFloat(), uv.get(1).getAsFloat(),
                                uv.get(2).getAsFloat(), uv.get(3).getAsFloat()
                        };
                    }
                    if (faceJson.has("rotation")) {
                        face.rotation = faceJson.get("rotation").getAsInt();
                    }
                    face.textureIndex = textureIndex(faceJson.get("texture"));
                    cube.faces.put(entry.getKey(), face);
                }
            }
            return cube;
        }

        // -------------------------------------------------------------- textures

        private void parseTextures() {
            float width = 16.0F;
            float height = 16.0F;
            if (root.has("resolution")) {
                JsonObject resolution = root.getAsJsonObject("resolution");
                width = number(resolution, "width", width);
                height = number(resolution, "height", height);
            }

            int index = 0;
            for (JsonElement element : array(root, "textures")) {
                JsonObject json = element.getAsJsonObject();
                byte[] pngBytes = null;
                String source = string(json, "source", "");
                int comma = source.indexOf(',');
                if (source.startsWith("data:") && comma >= 0) {
                    pngBytes = Base64.getDecoder().decode(source.substring(comma + 1));
                }
                model.textures.add(new BbModel.BbTexture(
                        string(json, "name", "texture_" + index), pngBytes,
                        number(json, "uv_width", width), number(json, "uv_height", height)));
                if (json.has("uuid")) {
                    textureIndexByUuid.put(json.get("uuid").getAsString(), index);
                }
                index++;
            }
        }

        private int textureIndex(JsonElement texture) {
            if (texture == null || !texture.isJsonPrimitive()) {
                return -1;
            }
            Integer index = textureIndexByUuid.get(texture.getAsString());
            if (index != null) {
                return index;
            }
            try {
                return Integer.parseInt(texture.getAsString());
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }

        // -------------------------------------------------------------- animations

        private void parseAnimations() {
            // Before format 5.0, Blockbench stored X/Y rotations and X positions inverted.
            JsonObject meta = root.has("meta") ? root.getAsJsonObject("meta") : new JsonObject();
            boolean inverted = Float.parseFloat(string(meta, "format_version", "5.0")
                    .replaceAll("^(\\d+)(\\.\\d+)?.*$", "$1$2")) < 5.0F;

            for (JsonElement element : array(root, "animations")) {
                JsonObject json = element.getAsJsonObject();
                String name = string(json, "name", "animation");
                BbAnimation animation = new BbAnimation(name, number(json, "length", 0.0F),
                        BbAnimation.LoopMode.parse(string(json, "loop", null)));

                JsonObject animators = json.has("animators") ? json.getAsJsonObject("animators") : new JsonObject();
                for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
                    JsonObject animator = entry.getValue().getAsJsonObject();
                    JsonArray keyframes = array(animator, "keyframes");
                    if (entry.getKey().equals("effects")) {
                        keyframes.forEach(keyframe -> parseEvents(keyframe.getAsJsonObject(), animation));
                        continue;
                    }
                    if (!"bone".equals(string(animator, "type", "bone"))) {
                        continue;
                    }
                    String bone = boneNameByUuid.getOrDefault(entry.getKey(), string(animator, "name", null));
                    if (bone == null || !model.bones.containsKey(bone)) {
                        continue;
                    }
                    for (JsonElement keyframe : keyframes) {
                        parseKeyframe(keyframe.getAsJsonObject(), animation, bone, inverted);
                    }
                }
                animation.finishLoading();
                model.animations.put(name, animation);
            }
        }

        private void parseKeyframe(JsonObject json, BbAnimation animation, String bone, boolean inverted) {
            BbAnimation.BoneTrack track = animation.track(bone);
            String channelName = string(json, "channel", "");
            BbAnimation.Channel channel = switch (channelName) {
                case "position" -> track.position;
                case "rotation" -> track.rotation;
                case "scale" -> track.scale;
                default -> null;
            };
            JsonArray points = array(json, "data_points");
            if (channel == null || points.isEmpty()) {
                return;
            }

            float[] signs = {1.0F, 1.0F, 1.0F};
            if (inverted && !channelName.equals("scale")) {
                signs[0] = -1.0F;
                signs[1] = channelName.equals("rotation") ? -1.0F : 1.0F;
            }
            float rest = channelName.equals("scale") ? 1.0F : 0.0F;
            String where = animation.name + "/" + bone;
            float[] pre = point(points.get(0).getAsJsonObject(), rest, signs, where);
            float[] post = points.size() < 2 ? pre
                    : point(points.get(1).getAsJsonObject(), rest, signs, where);

            BbAnimation.Keyframe keyframe = new BbAnimation.Keyframe(number(json, "time", 0.0F),
                    BbAnimation.Interpolation.parse(string(json, "interpolation", null)), pre, post);
            if (keyframe.interpolation == BbAnimation.Interpolation.BEZIER) {
                float[] same = {1.0F, 1.0F, 1.0F};
                keyframe.leftTime = handle(json, "bezier_left_time", same);
                keyframe.leftValue = handle(json, "bezier_left_value", signs);
                keyframe.rightTime = handle(json, "bezier_right_time", same);
                keyframe.rightValue = handle(json, "bezier_right_value", signs);
            }
            channel.keyframes.add(keyframe);
        }

        private float[] point(JsonObject json, float rest, float[] signs, String where) {
            String[] axes = {"x", "y", "z"};
            float[] out = new float[3];
            for (int axis = 0; axis < 3; axis++) {
                String raw = string(json, axes[axis], "").trim();
                float value = rest;
                if (!raw.isEmpty()) {
                    try {
                        value = Float.parseFloat(raw);
                    } catch (NumberFormatException exception) {
                        String warning = "animation " + where + " uses a Molang expression (\"" + raw
                                + "\"), which is not supported; bake it to plain keyframes";
                        if (!model.warnings.contains(warning)) {
                            model.warnings.add(warning);
                        }
                    }
                }
                out[axis] = value * signs[axis];
            }
            return out;
        }

        private static float[] handle(JsonObject json, String key, float[] signs) {
            float[] out = new float[3];
            readVec3(json, key, out);
            for (int axis = 0; axis < 3; axis++) {
                out[axis] *= signs[axis];
            }
            return out;
        }

        private static void parseEvents(JsonObject json, BbAnimation animation) {
            float time = number(json, "time", 0.0F);
            String channel = string(json, "channel", "");
            for (JsonElement element : array(json, "data_points")) {
                JsonObject point = element.getAsJsonObject();
                switch (channel) {
                    case "sound" -> addEvent(animation, time, AnimationEvent.Type.SOUND,
                            string(point, "effect", ""), point);
                    case "particle" -> addEvent(animation, time, AnimationEvent.Type.PARTICLE,
                            string(point, "effect", ""), point);
                    case "timeline" -> {
                        // One instruction per line; the ";" is Molang habit, not part of the name.
                        for (String line : string(point, "script", "").split("[;\\n]")) {
                            addEvent(animation, time, AnimationEvent.Type.INSTRUCTION, line.trim(), point);
                        }
                    }
                    default -> { }
                }
            }
        }

        private static void addEvent(BbAnimation animation, float time, AnimationEvent.Type type,
                                     String value, JsonObject point) {
            if (!value.isEmpty()) {
                animation.events.add(new AnimationEvent(time, type, value,
                        string(point, "locator", ""), string(point, "script", "")));
            }
        }

        // -------------------------------------------------------------- json helpers

        private static JsonArray array(JsonObject json, String key) {
            return json.has(key) && json.get(key).isJsonArray() ? json.getAsJsonArray(key) : new JsonArray();
        }

        private static String string(JsonObject json, String key, String fallback) {
            return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
        }

        private static float number(JsonObject json, String key, float fallback) {
            return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsFloat() : fallback;
        }

        private static void readVec3(JsonObject json, String key, float[] dst) {
            JsonArray array = array(json, key);
            for (int i = 0; i < 3 && i < array.size(); i++) {
                dst[i] = array.get(i).getAsFloat();
            }
        }
    }
}
