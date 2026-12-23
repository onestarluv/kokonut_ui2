package org.crebs.coreui.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * The pets of the 펫 screen as the game shows them, made on every pack build from the server's own models (nothing is copied
 * into the plugin: they are bought): Kokonut_Pets' {@code Pets/**.yml} name the pets, Kokonut_Model's {@code models/**.bbmodel}
 * hold their boxes, texture and idle animation.
 * <ul>
 *   <li>{@code pet/model/<id>}: the pet moving on the stage</li>
 *   <li>{@code pet/icon/<id>}: its face, still, {@value #ICON} px high in a list</li>
 * </ul>
 * Neither is a picture: both are sheets of numbers written as colours, from which the text shader draws the boxes in 3D
 * (quad_paint.glsl corePet, told to by {@code DressingRoom.pet}). A sheet is {@value #WIDTH} pixels wide inside its marked
 * border, read row by row:
 * <pre>
 *   0        boxes, frames, first row of the texture      1  loop length in ticks (16 bit)
 *   2, 3, 4  GUI px per model px; where the model's origin is in the drawing's box, x and y
 *   5        half of the left, right and upper edge of what is drawn, px in the box
 *   128 ..   18 per box: its six faces (north, east, south, west, up, down) as u0 v0 u1 v1 (16 bit, 1/256 px) and a flag
 *   then     8 per frame and box: a sphere round the box until the next frame, centre, rotation, half its size
 *   then     the texture
 * </pre>
 * A PNG with the same id in Glyphs/ wins, and a pet whose model cannot be read keeps its spawn egg.
 */
public final class PetGlyphs {
    static final int WIDTH = 128, HEADER = 128, STATIC = 18, MOVING = 8, FRAMES = 32;
    /** The stage's box and the room under the ground in it (CORE_PET_SIZE and CORE_PET_GROUND), and the size of an icon. */
    public static final int STAGE_WIDTH = 200, STAGE_HEIGHT = 124, GROUND = 14, ICON = 24;
    /**
     * The upper corners of the stage's box PetMenu writes in, which a pet (painted over the texts) keeps out of: width and
     * height at the left (what kind it is) and at the right (grade, level and state).
     */
    public static final int LEFT_TEXT = 72, LEFT_LINES = 18, RIGHT_TEXT = 46, RIGHT_LINES = 27;
    /** Where the pet looks: on the stage it turns between the two ends, in a list it keeps {@link #ICON_YAW}. As in corePet. */
    static final double TURN_MIDDLE = -0.30, TURN = 0.62, ICON_YAW = -0.42, PITCH = 0.24;
    private static final Logger LOG = Logger.getLogger("CoreUi");
    private static final List<String> FACES = List.of("north", "east", "south", "west", "up", "down");

    /** One box: the corner coordinates with its inflation, its own turn, its faces and the groups it hangs in, outermost first. */
    private record Cube(double[] from, double[] to, double[] origin, double[] rotation, double[][] uv, int[] flags, List<Group> groups) { }

    private record Group(String id, double[] origin, double[] rotation, boolean head) { }

    /** A box as it stands in one frame: the middle, the rotation as a quaternion and half its size. */
    private record Placed(double[] centre, double[] turn, double[] half) {
        boolean gone() {
            return half[0] + half[1] + half[2] < 0.05;
        }

        /** How high its highest corner is over the ground. */
        double top() {
            double top = -1e9;
            for (int corner = 0; corner < 8; corner++) top = Math.max(top, corner(corner)[1]);
            return top;
        }

        double[] corner(int which) {
            return add(centre, turned(turn, new double[]{(which & 1) == 0 ? -half[0] : half[0], (which & 2) == 0 ? -half[1] : half[1],
                    (which & 4) == 0 ? -half[2] : half[2]}));
        }

        double radius() {
            return Math.sqrt(half[0] * half[0] + half[1] * half[1] + half[2] * half[2]);
        }
    }

    private PetGlyphs() {
    }

    /** What the glyph of a pet is called: its id in the letters a glyph may have. */
    public static String key(String pet) {
        return pet.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
    }

    static List<DamageSkinGlyphs.Entry> collect(Path plugins) throws IOException {
        List<DamageSkinGlyphs.Entry> out = new ArrayList<>();
        Map<String, Path> models = new HashMap<>();
        for (Path file : files(plugins.resolve("Kokonut_Model/models"), ".bbmodel")) {
            String name = file.getFileName().toString();
            models.putIfAbsent(name.substring(0, name.length() - 8).toLowerCase(Locale.ROOT), file);
        }
        for (Path file : files(plugins.resolve("Kokonut_Pets/Pets"), ".yml")) {
            var pet = YamlConfiguration.loadConfiguration(file.toFile());
            String id = pet.getString("Id");
            if (id == null) continue;
            Path model = models.get(id.toLowerCase(Locale.ROOT));
            if (model == null) model = models.get(pet.getString("MythicMob", "").toLowerCase(Locale.ROOT));
            if (model == null) {
                LOG.warning("No model for the pet " + id + ": its spawn egg is shown instead");
                continue;
            }
            try {
                out.addAll(entries(key(id), JsonParser.parseString(Files.readString(model)).getAsJsonObject()));
            } catch (IOException | RuntimeException unreadable) {
                LOG.warning("Cannot draw the pet " + id + " from " + model.getFileName() + ": " + unreadable);
            }
        }
        return out;
    }

    static List<DamageSkinGlyphs.Entry> entries(String id, JsonObject model) throws IOException {
        List<Cube> cubes = cubes(model);
        BufferedImage texture = texture(model);
        JsonObject idle = null;
        for (JsonElement animation : array(model, "animations"))
            if (idle == null || animation.getAsJsonObject().get("name").getAsString().equals("idle")
                    && !idle.get("name").getAsString().equals("idle")) idle = animation.getAsJsonObject();
        // What another animation lets appear out of nothing is that skill's effect, unless the idle animation says how it stands.
        java.util.Set<String> effects = new java.util.HashSet<>();
        for (JsonElement animation : array(model, "animations")) {
            for (var animator : animation.getAsJsonObject().getAsJsonObject("animators").entrySet()) {
                for (JsonElement key : array(animator.getValue().getAsJsonObject(), "keyframes")) {
                    if (!string(key.getAsJsonObject(), "channel").equals("scale")) continue;
                    double[] scale = value(key.getAsJsonObject(), false);
                    if (scale[0] * scale[1] * scale[2] == 0) effects.add(animator.getKey());
                }
            }
        }
        JsonObject idles = idle == null ? new JsonObject() : idle.getAsJsonObject("animators");
        effects.removeIf(group -> idles.has(group) && channel(array(idles.getAsJsonObject(group), "keyframes"), "scale", 0) != null);
        cubes.removeIf(cube -> cube.groups().stream().anyMatch(group -> effects.contains(group.id())));
        double length = idle == null ? 0 : idle.get("length").getAsDouble();
        int ticks = Math.max(1, (int) Math.round(length * 20));
        int room = 254 - 1 - texture.getHeight() - (cubes.size() * STATIC + WIDTH - 1) / WIDTH;
        int frames = Math.min(Math.min(FRAMES, ticks), room * WIDTH / Math.max(1, cubes.size() * MOVING));
        if (cubes.isEmpty() || cubes.size() > 255 || frames < 1) throw new IOException(cubes.size() + " boxes do not fit");
        List<List<Placed>> moving = new ArrayList<>();
        for (int frame = 0; frame < frames; frame++) moving.add(pose(cubes, idle, length * frame / frames));
        return List.of(entry("pet/model/" + id, sheet(cubes, moving, texture, ticks, false), STAGE_HEIGHT),
                entry("pet/icon/" + id, sheet(cubes, moving.subList(0, 1), texture, ticks, true), ICON));
    }

    private static DamageSkinGlyphs.Entry entry(String id, BufferedImage sheet, int height) throws IOException {
        return new DamageSkinGlyphs.Entry(id, DamageSkinGlyphs.png(sheet), Math.round((float) sheet.getWidth() * height / sheet.getHeight()), height);
    }

    // ---- the sheet

    private static BufferedImage sheet(List<Cube> all, List<List<Placed>> poses, BufferedImage texture, int ticks, boolean icon) {
        // Boxes that never show (scaled to nothing or under the ground) are left out, the rest stands over the origin with the
        // middle of its weight, and everything is brought within the numbers' range.
        List<Integer> shown = new ArrayList<>();
        double far = 0, weight = 0, midX = 0, midZ = 0;
        for (int i = 0; i < all.size(); i++) {
            int box = i;
            if (poses.stream().allMatch(frame -> frame.get(box).gone() || frame.get(box).top() < 0.2)) continue;
            shown.add(i);
            Placed p = poses.getFirst().get(i);
            double volume = 8 * p.half()[0] * p.half()[1] * p.half()[2];
            weight += volume;
            midX += volume * p.centre()[0];
            midZ += volume * p.centre()[2];
        }
        if (weight > 0) {
            midX /= weight;
            midZ /= weight;
        }
        for (List<Placed> frame : poses) for (int i : shown)
            far = Math.max(far, frame.get(i).radius() + Math.max(Math.max(Math.abs(frame.get(i).centre()[0] - midX), Math.abs(frame.get(i).centre()[1])), Math.abs(frame.get(i).centre()[2] - midZ)));
        double shrink = far > 62 ? 62 / far : 1;
        List<List<Placed>> frames = new ArrayList<>();
        for (List<Placed> frame : poses) {
            List<Placed> row = new ArrayList<>();
            for (int i : shown) row.add(new Placed(times(add(frame.get(i).centre(), new double[]{-midX, 0, -midZ}), shrink), frame.get(i).turn(), times(frame.get(i).half(), shrink)));
            frames.add(row);
        }
        int count = shown.size(), rows = 1 + (count * STATIC + count * MOVING * frames.size() + WIDTH - 1) / WIDTH;
        // High enough that the glyph is not wider than what it draws: an icon 24 px, the stage 200.
        BufferedImage out = new BufferedImage(WIDTH, Math.max(rows + texture.getHeight(), icon ? WIDTH : 96), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < WIDTH; x++) out.setRGB(x, y, 0xFF000000);
        double[] fit;
        if (icon) {  // the face; a pet without a head of its own is shown whole
            List<Placed> face = new ArrayList<>();
            for (int i = 0; i < count; i++)
                if (all.get(shown.get(i)).groups().stream().anyMatch(Group::head)) face.add(frames.getFirst().get(i));
            fit = fit(List.of(face.isEmpty() ? frames.getFirst() : face), true);
        } else fit = fit(frames, false);
        put(out, 0, count, frames.size(), rows);
        put16(out, 1, ticks);
        put16(out, 2, (int) Math.round(fit[0] * 256));
        put16(out, 3, (int) Math.round((fit[1] + 64) * 128));
        put16(out, 4, (int) Math.round((fit[2] + 64) * 128));
        put(out, 5, clamp((int) Math.floor(fit[3] / 2)), clamp((int) Math.ceil(fit[4] / 2)), clamp((int) Math.floor(fit[5] / 2)));
        int at = HEADER;
        for (int i : shown) {
            Cube cube = all.get(i);
            for (int face = 0; face < 6; face++, at += 3) {
                int[] v = new int[4];
                for (int n = 0; n < 4; n++) v[n] = (int) Math.round(cube.uv()[face][n] * 256);
                put(out, at, v[0] >> 8, v[0] & 255, v[1] >> 8);
                put(out, at + 1, v[1] & 255, v[2] >> 8, v[2] & 255);
                put(out, at + 2, v[3] >> 8, v[3] & 255, cube.flags()[face]);
            }
        }
        for (int f = 0; f < frames.size(); f++) {
            for (int i = 0; i < count; i++, at += MOVING) {
                Placed now = frames.get(f).get(i), next = frames.get((f + 1) % frames.size()).get(i);
                double[] middle = new double[3];
                double away = 0;
                for (int n = 0; n < 3; n++) {
                    middle[n] = (now.centre()[n] + next.centre()[n]) / 2;
                    away += Math.pow(now.centre()[n] - next.centre()[n], 2) / 4;
                }
                double radius = Math.sqrt(away) + Math.max(now.radius(), next.radius());
                long sphere = 0;
                for (double c : middle) sphere = sphere << 13 | Math.clamp(Math.round((c + 64) * 64), 0, 8191);
                put48(out, at, sphere << 9 | Math.clamp((long) Math.ceil(radius * 4) + 1, 0, 511));
                long centre = 0, turn = 0, half = 0;
                for (double c : now.centre()) centre = centre << 16 | Math.clamp(Math.round((c + 64) * 512), 0, 65535);
                for (double q : now.turn()) turn = turn << 12 | Math.clamp(Math.round((q + 1) * 2047), 0, 4095);
                for (double h : now.half()) half = half << 16 | Math.clamp(Math.round(h * 512), 0, 65535);
                put48(out, at + 2, centre);
                put48(out, at + 4, turn);
                put48(out, at + 6, half);
            }
        }
        for (int y = 0; y < texture.getHeight(); y++) for (int x = 0; x < texture.getWidth(); x++) out.setRGB(x, rows + y, texture.getRGB(x, y));
        return DamageSkinGlyphs.marked(out);
    }

    /** GUI px per model px, where the model's origin goes in the box, and the left, right and upper edge of what is drawn. */
    private static double[] fit(List<List<Placed>> frames, boolean icon) {
        double[] edge = {1e9, -1e9, 1e9, -1e9};  // left, right, bottom, top in model px
        double clear = 1e9;
        for (int step = 0; step <= (icon ? 0 : 8); step++) {
            double yaw = icon ? ICON_YAW : TURN_MIDDLE + TURN * (step / 4.0 - 1), s = Math.sin(yaw), c = Math.cos(yaw);
            for (List<Placed> frame : frames) for (Placed box : frame) {
                if (box.gone()) continue;
                for (int corner = 0; corner < 8; corner++) {
                    double[] p = box.corner(corner);
                    // coreTurnX(PITCH) * coreTurnY(yaw)
                    double x = c * p[0] + s * p[2], z = c * p[2] - s * p[0], y = Math.cos(PITCH) * p[1] - Math.sin(PITCH) * z;
                    edge[0] = Math.min(edge[0], x);
                    edge[1] = Math.max(edge[1], x);
                    edge[2] = Math.min(edge[2], y);
                    edge[3] = Math.max(edge[3], y);
                    clear = Math.min(clear, clear(x, y));
                }
            }
        }
        if (icon) {
            double middle = (edge[0] + edge[1]) / 2;
            double scale = (ICON - 0.7) / Math.max(edge[1] - edge[0], edge[3] - edge[2]);
            return new double[]{scale, ICON / 2.0 - middle * scale, ICON / 2.0 + (edge[2] + edge[3]) / 2 * scale, 0, ICON, 0};
        }
        // On the stage the origin lies in the middle of the ground; feet and a tail may reach a little below that line.
        double scale = Math.min((STAGE_WIDTH / 2.0 - 2) / Math.max(-edge[0], edge[1]), (STAGE_HEIGHT - GROUND - 2) / Math.max(1, edge[3]));
        if (edge[2] < 0) scale = Math.min(scale, (GROUND - 1) / -edge[2]);
        scale = Math.min(scale, clear);
        double x = STAGE_WIDTH / 2.0, y = STAGE_HEIGHT - GROUND;
        return new double[]{scale, x, y, x + edge[0] * scale - 1, x + edge[1] * scale + 1, y - edge[3] * scale - 1};
    }

    /** The largest scale at which a point, in model px from the middle of the ground, stays beside or under the texts. */
    static double clear(double x, double y) {
        if (y <= 0 || x == 0) return 1e9;
        double beside = x < 0 ? (STAGE_WIDTH / 2.0 - LEFT_TEXT) / -x : (STAGE_WIDTH / 2.0 - RIGHT_TEXT) / x;
        return Math.max(beside, (STAGE_HEIGHT - GROUND - (x < 0 ? LEFT_LINES : RIGHT_LINES)) / y);
    }

    private static int clamp(int value) {
        return Math.clamp(value, 0, 255);
    }

    private static void put(BufferedImage out, int index, int r, int g, int b) {
        out.setRGB(index % WIDTH, index / WIDTH, 0xFF << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255);
    }

    private static void put16(BufferedImage out, int index, int value) {
        put(out, index, value >> 8, value, 0);
    }

    private static void put48(BufferedImage out, int index, long value) {
        put(out, index, (int) (value >> 40), (int) (value >> 32), (int) (value >> 24));
        put(out, index + 1, (int) (value >> 16), (int) (value >> 8), (int) value);
    }

    // ---- the model

    private static List<Cube> cubes(JsonObject model) {
        Map<String, JsonObject> groups = new HashMap<>(), elements = new HashMap<>();
        for (JsonElement group : array(model, "groups")) groups.put(string(group.getAsJsonObject(), "uuid"), group.getAsJsonObject());
        for (JsonElement element : array(model, "elements")) elements.put(string(element.getAsJsonObject(), "uuid"), element.getAsJsonObject());
        JsonObject texture = array(model, "textures").get(0).getAsJsonObject();
        JsonObject resolution = model.getAsJsonObject("resolution");
        double[] unit = {number(texture, "width", 16) / number(texture, "uv_width", number(resolution, "width", 16)),
                number(texture, "height", 16) / number(texture, "uv_height", number(resolution, "height", 16))};
        List<Cube> out = new ArrayList<>();
        walk(array(model, "outliner"), List.of(), groups, elements, unit, new int[]{(int) number(texture, "width", 16), (int) number(texture, "height", 16)}, out);
        return out;
    }

    private static void walk(JsonArray nodes, List<Group> path, Map<String, JsonObject> groups, Map<String, JsonObject> elements,
                             double[] unit, int[] size, List<Cube> out) {
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                Cube cube = cube(elements.get(node.getAsString()), path, unit, size);
                if (cube != null) out.add(cube);
                continue;
            }
            // Blockbench 4 keeps a group's values in the tree, 5 in a list of their own.
            JsonObject here = node.getAsJsonObject(), group = groups.getOrDefault(string(here, "uuid"), here);
            String name = string(group, "name");
            if (hidden(here) || hidden(group) || name.equals("hitbox") || name.equals("tag_name") || name.equals("shadow")) continue;
            List<Group> inner = new ArrayList<>(path);
            inner.add(new Group(string(here, "uuid"), vector(group, "origin"), vector(group, "rotation"), name.matches("(hi?_)?head")));
            walk(array(here, "children"), inner, groups, elements, unit, size, out);
        }
    }

    private static Cube cube(JsonObject element, List<Group> groups, double[] unit, int[] size) {
        if (element == null || hidden(element) || element.has("type") && !string(element, "type").equals("cube")) return null;
        double inflate = number(element, "inflate", 0);
        double[] from = vector(element, "from"), to = vector(element, "to");
        for (int n = 0; n < 3; n++) {
            from[n] -= inflate;
            to[n] += inflate;
        }
        double[][] uv = new double[6][4];
        int[] flags = new int[6];
        boolean any = false;
        for (int face = 0; face < 6; face++) {
            JsonObject side = element.getAsJsonObject("faces").getAsJsonObject(FACES.get(face));
            // The four narrow sides of a flat box have no surface.
            int across = face == 1 || face == 3 ? 0 : face > 3 ? 1 : 2;
            if (to[(across + 1) % 3] - from[(across + 1) % 3] < 1e-3 || to[(across + 2) % 3] - from[(across + 2) % 3] < 1e-3) continue;
            if (side == null || !side.has("texture") || side.get("texture").isJsonNull() || !side.has("uv")) continue;
            JsonArray corners = side.getAsJsonArray("uv");
            for (int n = 0; n < 4; n++) uv[face][n] = Math.clamp(corners.get(n).getAsDouble() * unit[n & 1], 0, size[n & 1] - 1 / 256.0);
            flags[face] = 4 | (int) number(side, "rotation", 0) / 90 & 3;
            any = true;
        }
        return any ? new Cube(from, to, vector(element, "origin"), vector(element, "rotation"), uv, flags, groups) : null;
    }

    /** The first texture, not larger than the sheet is wide. */
    private static BufferedImage texture(JsonObject model) throws IOException {
        String source = string(array(model, "textures").get(0).getAsJsonObject(), "source");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1))));
        if (image == null || image.getWidth() > WIDTH || image.getHeight() > WIDTH) throw new IOException("its texture is larger than " + WIDTH + " px");
        return image;
    }

    /** Every box as it stands {@code time} seconds into the animation, turned to look at the viewer (z, as coreBody does). */
    private static List<Placed> pose(List<Cube> cubes, JsonObject animation, double time) {
        Map<String, double[][]> keys = new HashMap<>();
        JsonObject animators = animation == null ? new JsonObject() : animation.getAsJsonObject("animators");
        for (var animator : animators.entrySet()) {
            JsonArray frames = array(animator.getValue().getAsJsonObject(), "keyframes");
            keys.put(animator.getKey(), new double[][]{channel(frames, "rotation", time), channel(frames, "position", time), channel(frames, "scale", time)});
        }
        List<Placed> out = new ArrayList<>();
        for (Cube cube : cubes) {
            double[] centre = new double[3];
            for (int n = 0; n < 3; n++) centre[n] = (cube.from()[n] + cube.to()[n]) / 2 - cube.origin()[n];
            double[][] axes = matrix(cube.rotation());
            centre = add(apply(axes, centre), cube.origin());
            for (Group group : cube.groups().reversed()) {
                double[][] key = keys.getOrDefault(group.id(), new double[3][]);
                double[] scale = key[2] == null ? new double[]{1, 1, 1} : key[2];
                double[][] turn = matrix(key[0] == null ? group.rotation() : add(group.rotation(), key[0]));
                for (int row = 0; row < 3; row++) {
                    centre[row] = (centre[row] - group.origin()[row]) * scale[row];
                    for (int column = 0; column < 3; column++) axes[row][column] *= scale[row];
                }
                centre = add(apply(turn, centre), group.origin());
                if (key[1] != null) centre = add(centre, key[1]);
                axes = times(turn, axes);
            }
            double[] half = new double[3];
            for (int n = 0; n < 3; n++) {
                double size = Math.sqrt(axes[0][n] * axes[0][n] + axes[1][n] * axes[1][n] + axes[2][n] * axes[2][n]);
                half[n] = (cube.to()[n] - cube.from()[n]) / 2 * size;
                for (int row = 0; row < 3; row++) axes[row][n] = size < 1e-6 ? (row == n ? 1 : 0) : axes[row][n] / size;
            }
            // Half a turn, since models look to -z.
            for (int n = 0; n < 3; n++) {
                axes[0][n] = -axes[0][n];
                axes[2][n] = -axes[2][n];
            }
            out.add(new Placed(new double[]{-centre[0], centre[1], -centre[2]}, quaternion(axes),
                    new double[]{Math.max(half[0], 0.004), Math.max(half[1], 0.004), Math.max(half[2], 0.004)}));
        }
        return out;
    }

    /** A channel's value at a time, or null when it has no keyframes. */
    static double[] channel(JsonArray keyframes, String channel, double time) {
        List<JsonObject> keys = new ArrayList<>();
        for (JsonElement key : keyframes) if (string(key.getAsJsonObject(), "channel").equals(channel)) keys.add(key.getAsJsonObject());
        if (keys.isEmpty()) return null;
        keys.sort(Comparator.comparingDouble(key -> number(key, "time", 0)));
        if (time <= number(keys.getFirst(), "time", 0)) return value(keys.getFirst(), false);
        for (int i = 0; i + 1 < keys.size(); i++) {
            JsonObject from = keys.get(i), to = keys.get(i + 1);
            double start = number(from, "time", 0), span = number(to, "time", 0) - start;
            if (time > start + span + 1e-9) continue;
            double u = span <= 0 ? 0 : (time - start) / span;
            double[] a = value(from, true), b = value(to, false);
            String way = string(from, "interpolation");
            if (way.equals("step")) return a;
            boolean smooth = way.equals("catmullrom") || string(to, "interpolation").equals("catmullrom");
            double[] before = smooth && i > 0 ? value(keys.get(i - 1), true) : a;
            double[] after = smooth && i + 2 < keys.size() ? value(keys.get(i + 2), false) : b;
            double[] out = new double[3];
            for (int n = 0; n < 3; n++)
                out[n] = !smooth ? a[n] + (b[n] - a[n]) * u : 0.5 * (2 * a[n] + (b[n] - before[n]) * u
                        + (2 * before[n] - 5 * a[n] + 4 * b[n] - after[n]) * u * u + (3 * a[n] - before[n] - 3 * b[n] + after[n]) * u * u * u);
            return out;
        }
        return value(keys.getLast(), true);
    }

    /** A keyframe has a second value when it jumps; formulas count as 0. */
    private static double[] value(JsonObject key, boolean leaving) {
        JsonArray points = array(key, "data_points");
        JsonObject point = points.get(leaving ? points.size() - 1 : 0).getAsJsonObject();
        return new double[]{number(point, "x", 0), number(point, "y", 0), number(point, "z", 0)};
    }

    // ---- small helpers

    /** Turned by x, then y, then z degrees. */
    private static double[][] matrix(double[] degrees) {
        double a = Math.toRadians(degrees[0]), b = Math.toRadians(degrees[1]), c = Math.toRadians(degrees[2]);
        double[][] x = {{1, 0, 0}, {0, Math.cos(a), -Math.sin(a)}, {0, Math.sin(a), Math.cos(a)}};
        double[][] y = {{Math.cos(b), 0, Math.sin(b)}, {0, 1, 0}, {-Math.sin(b), 0, Math.cos(b)}};
        double[][] z = {{Math.cos(c), -Math.sin(c), 0}, {Math.sin(c), Math.cos(c), 0}, {0, 0, 1}};
        return times(times(z, y), x);
    }

    private static double[][] times(double[][] a, double[][] b) {
        double[][] out = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int n = 0; n < 3; n++) out[i][j] += a[i][n] * b[n][j];
        return out;
    }

    private static double[] apply(double[][] m, double[] v) {
        double[] out = new double[3];
        for (int i = 0; i < 3; i++) for (int n = 0; n < 3; n++) out[i] += m[i][n] * v[n];
        return out;
    }

    private static double[] add(double[] a, double[] b) {
        return new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static double[] times(double[] a, double factor) {
        return new double[]{a[0] * factor, a[1] * factor, a[2] * factor};
    }

    /** x, y, z, w of a rotation matrix. */
    static double[] quaternion(double[][] m) {
        double[] q = new double[4];
        double trace = m[0][0] + m[1][1] + m[2][2];
        if (trace > 0) {
            double s = Math.sqrt(trace + 1) * 2;
            q = new double[]{(m[2][1] - m[1][2]) / s, (m[0][2] - m[2][0]) / s, (m[1][0] - m[0][1]) / s, s / 4};
        } else {
            int i = m[0][0] > m[1][1] && m[0][0] > m[2][2] ? 0 : m[1][1] > m[2][2] ? 1 : 2, j = (i + 1) % 3, k = (i + 2) % 3;
            double s = Math.sqrt(Math.max(1e-12, 1 + m[i][i] - m[j][j] - m[k][k])) * 2;
            q[i] = s / 4;
            q[j] = (m[j][i] + m[i][j]) / s;
            q[k] = (m[k][i] + m[i][k]) / s;
            q[3] = (m[k][j] - m[j][k]) / s;
        }
        double size = Math.sqrt(Arrays.stream(q).map(v -> v * v).sum());
        return Arrays.stream(q).map(v -> v / size).toArray();
    }

    /** {@code v} turned by the quaternion. */
    static double[] turned(double[] q, double[] v) {
        double x = 2 * (q[1] * v[2] - q[2] * v[1]), y = 2 * (q[2] * v[0] - q[0] * v[2]), z = 2 * (q[0] * v[1] - q[1] * v[0]);
        return new double[]{v[0] + q[3] * x + q[1] * z - q[2] * y, v[1] + q[3] * y + q[2] * x - q[0] * z, v[2] + q[3] * z + q[0] * y - q[1] * x};
    }

    private static boolean hidden(JsonObject object) {
        return object.has("visibility") && !object.get("visibility").getAsBoolean();
    }

    private static String string(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static JsonArray array(JsonObject object, String name) {
        return object.get(name) instanceof JsonArray array ? array : new JsonArray();
    }

    private static double[] vector(JsonObject object, String name) {
        JsonArray values = array(object, name);
        return values.size() < 3 ? new double[3] : new double[]{values.get(0).getAsDouble(), values.get(1).getAsDouble(), values.get(2).getAsDouble()};
    }

    private static double number(JsonObject object, String name, double otherwise) {
        try {
            String value = object == null ? "" : string(object, name).strip();
            return value.isEmpty() ? otherwise : Double.parseDouble(value);
        } catch (NumberFormatException formula) {
            return otherwise;
        }
    }

    private static List<Path> files(Path directory, String ending) throws IOException {
        if (!Files.isDirectory(directory)) return List.of();
        try (var files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(ending)).sorted().toList();
        }
    }
}
