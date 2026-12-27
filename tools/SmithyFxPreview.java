import org.crebs.coreui.glyph.Glyph;
import org.crebs.coreui.menu.CoreMenu;
import org.crebs.coreui.menu.element.GlyphElement;
import org.crebs.coreui.menu.element.LabelElement;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.util.shaderc.Shaderc;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Runs the pack's real text shader on this computer's graphics card, without the game.
 *
 * check &lt;old include folder&gt; &lt;versions folder&gt; [&lt;server pack.zip&gt;]: compiles the text shaders of every overlay (and Kokonut_HUD's
 *     generated one) for OpenGL and Vulkan, then draws thousands of random ordinary and marked glyphs with the old and the new
 *     includes; they must not differ by a pixel. A broken text shader breaks every text in the game, so run this after each
 *     change to stretch_quads.glsl or quad_paint.glsl (git show HEAD:... &gt; old include folder).
 * play &lt;client jar&gt; &lt;output folder&gt; [kind...]: the blacksmith's hammer blow at 60 frames a second, exactly as the
 *     server sends it, as lossless video (&lt;kind&gt;.mkv; needs ffmpeg). -Dbackdrop=&lt;png&gt; sets the picture behind.
 *
 * wear &lt;client jar&gt; &lt;output folder&gt; [screen...]: the 꾸미기 screens with the moving character and the pet screens, as &lt;screen&gt;.gif and one
 *     still. -Dskin=&lt;folder/name&gt; picks one of the client's own skins, -Dticks the length.
 *
 * pets &lt;client jar&gt; &lt;output folder&gt;: every pet of the server as on the stage and as an icon, pets.gif and pets.png.
 *
 * gui &lt;old resource-pack folder&gt;: compiles the rectangle shader (gui) of every overlay and draws it: the grey bar beside chat
 *     messages must vanish at every GUI scale, chat size, line spacing and opacity, everything else must stay as with the old shader.
 *
 * Class path: as for MenuPreview, and the client's lwjgl, lwjgl-glfw, lwjgl-opengl and lwjgl-shaderc jars with their natives.
 */
public class SmithyFxPreview {
    static final Path PACK = Path.of("src/main/resources/resource-pack");
    static final int ATLAS = 256;
    static int vao, vbo, blocks[] = new int[3];

    public static void main(String[] args) throws Exception {
        if (!GLFW.glfwInit()) throw new IllegalStateException("no window system");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, 1);
        long window = GLFW.glfwCreateWindow(64, 64, "", 0, 0);
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        System.out.println("graphics: " + glGetString(GL_RENDERER));
        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        vbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, 0);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, 24, 12);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 24, 16);
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
        for (int i = 0; i < 3; i++) blocks[i] = glGenBuffers();
        boolean ok = true;
        if (args[0].equals("check")) ok = check(Path.of(args[1]), Path.of(args[2]), args.length > 3 ? args[3] : null);
        else if (args[0].equals("gui")) ok = gui(Path.of(args[1]));
        else if (args[0].equals("wear")) wear(args[1], Path.of(args[2]), Arrays.asList(args).subList(3, args.length));
        else if (args[0].equals("pets")) pets(args[1], Path.of(args[2]));
        else play(args[1], Path.of(args[2]), Arrays.asList(args).subList(3, args.length));
        GLFW.glfwTerminate();
        System.exit(ok ? 0 : 1);
    }

    // ---- shaders

    interface Source { String read(String path) throws IOException; }

    static Source folder(Path root) {
        return path -> Files.exists(root.resolve(path)) ? Files.readString(root.resolve(path)) : null;
    }

    static Source zip(ZipFile zip, String prefix) {
        return path -> {
            var entry = zip.getEntry(prefix + path);
            if (entry == null) return null;
            try (InputStream in = zip.getInputStream(entry)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        };
    }

    static final Pattern INCLUDE = Pattern.compile("(?m)^[ \\t]*#(?:moj_import|include)\\s+<([a-z0-9_]+):([^>]+)>.*$");

    static String expand(String text, Source... sources) {
        return INCLUDE.matcher(text).replaceAll(m -> {
            String path = "assets/" + m.group(1) + "/shaders/include/" + m.group(2);
            try {
                for (Source s : sources) {
                    String found = s.read(path);
                    if (found != null) return java.util.regex.Matcher.quoteReplacement(expand(found.replaceAll("(?m)^#version.*$", ""), sources));
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
            throw new IllegalStateException("missing include " + path);
        });
    }

    static String define(String text, String... names) {
        StringBuilder d = new StringBuilder();
        for (String n : names) if (!n.isEmpty()) d.append("#define ").append(n).append('\n');
        // Definitions go below #version and the extension lines.
        int at = 0;
        var m = Pattern.compile("(?m)^#(version|extension).*\\R").matcher(text);
        while (m.find()) at = m.end();
        return text.substring(0, at) + d + text.substring(at);
    }

    /** The linked program, or a negative number after printing why not (quiet: only the number). */
    static int program(String vertex, String fragment, String name, boolean quiet) {
        int p = glCreateProgram();
        for (int type : new int[]{GL_VERTEX_SHADER, GL_FRAGMENT_SHADER}) {
            int s = glCreateShader(type);
            glShaderSource(s, type == GL_VERTEX_SHADER ? vertex : fragment);
            glCompileShader(s);
            if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) {
                if (!quiet) System.out.println(name + (type == GL_VERTEX_SHADER ? " vertex: " : " fragment: ") + glGetShaderInfoLog(s));
                return -1;
            }
            glAttachShader(p, s);
        }
        glBindAttribLocation(p, 0, "Position");
        glBindAttribLocation(p, 1, "Color");
        glBindAttribLocation(p, 2, "UV0");
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) {
            if (!quiet) System.out.println(name + " link: " + glGetProgramInfoLog(p));
            return -1;
        }
        String[] names = {"DynamicTransforms", "Projection", "Globals"};
        for (int i = 0; i < 3; i++) {
            int block = glGetUniformBlockIndex(p, names[i]);
            if (block != GL_INVALID_INDEX) glUniformBlockBinding(p, block, i);
        }
        return p;
    }

    /** Compiles for Vulkan like the 26.x client does; the error, or null. */
    static String vulkan(String text, boolean vertex) {
        long compiler = Shaderc.shaderc_compiler_initialize(), options = Shaderc.shaderc_compile_options_initialize();
        Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
        Shaderc.shaderc_compile_options_set_auto_map_locations(options, true);
        Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2);
        long result = Shaderc.shaderc_compile_into_spv(compiler, text, vertex ? Shaderc.shaderc_glsl_vertex_shader : Shaderc.shaderc_glsl_fragment_shader,
                "text", "main", options);
        String error = Shaderc.shaderc_result_get_compilation_status(result) == 0 ? null : Shaderc.shaderc_result_get_error_message(result);
        Shaderc.shaderc_result_release(result);
        Shaderc.shaderc_compile_options_release(options);
        Shaderc.shaderc_compiler_release(compiler);
        return error;
    }

    static boolean check(Path oldIncludes, Path versions, String serverPack) throws Exception {
        Source ours = folder(PACK), old = path -> path.startsWith("assets/coreui/shaders/include/")
                ? Files.readString(oldIncludes.resolve(path.substring(path.lastIndexOf('/') + 1))) : null;
        String[][] targets = {{"1.21.11", "coreui_1_21_11", "rendertype_text"}, {"26.1.2", "coreui_26_1", "rendertype_text"},
                {"26.2", "coreui_26_2", "text"}, {"26.3", "coreui_26_3", "text"}, {"26.3", "betterhud_26_3", "text"}};
        String[][] variants = {{"IS_GUI"}, {"IS_GUI", "IS_GRAYSCALE"}, {}, {"IS_SEE_THROUGH"}, {"IS_GRAYSCALE"}, {"OIT", "OIT_ALPHA_ONLY", "OIT_DEPTH_BOUNDS"},
                {"OIT", "OIT_ALPHA_ONLY", "OIT_TRANSMITTANCE"}, {"OIT", "OIT_ACCUMULATE"}, {"IS_GUI", "OIT", "OIT_ALPHA_ONLY", "OIT_DEPTH_BOUNDS"},
                {"IS_GUI", "OIT", "OIT_ALPHA_ONLY", "OIT_TRANSMITTANCE"}, {"IS_GUI", "OIT", "OIT_ACCUMULATE"}};
        boolean ok = true;
        for (String[] t : targets) {
            boolean hud = t[1].startsWith("betterhud");
            if (hud && serverPack == null) continue;
            Source vanilla = zip(new ZipFile(versions.resolve(t[0]).resolve(t[0] + ".jar").toFile()), "");
            Source shaders = hud ? zip(new ZipFile(serverPack), t[1] + "/") : folder(PACK.resolve(t[1]));
            String base = "assets/minecraft/shaders/core/" + t[2];
            String vsh = shaders.read(base + ".vsh"), fsh = shaders.read(base + ".fsh");
            StringBuilder line = new StringBuilder(t[1] + ":");
            for (String[] v : variants) {
                String label = v.length == 0 ? "WORLD" : String.join("+", v);
                String[] now = {define(expand(vsh, ours, vanilla), v), define(expand(fsh, ours, vanilla), v)};
                String[] was = {define(expand(vsh, old, vanilla), v), define(expand(fsh, old, vanilla), v)};
                boolean could = program(was[0], was[1], label, true) > 0, can = program(now[0], now[1], t[1] + " " + label, !could) > 0;
                String spv = "";
                if (t[0].startsWith("26.")) {
                    boolean couldSpv = vulkan(was[0], true) == null && vulkan(was[1], false) == null;
                    String a = vulkan(now[0], true), b = vulkan(now[1], false);
                    boolean canSpv = a == null && b == null;
                    if (couldSpv && !canSpv) System.out.println(t[1] + " " + label + " Vulkan: " + a + b);
                    ok &= canSpv == couldSpv;
                    spv = canSpv ? "/vk" : "/vk n.a.";
                }
                ok &= can == could;
                if (!could && Boolean.getBoolean("why")) program(was[0], was[1], "old " + t[1] + " " + label, false);
                line.append(' ').append(label).append(can ? "=gl" : could ? "=GL BROKEN" : "=gl n.a.").append(spv);
            }
            System.out.println(line);
            int before = program(define(expand(vsh, old, vanilla), "IS_GUI"), define(expand(fsh, old, vanilla), "IS_GUI"), "old", false);
            int after = program(define(expand(vsh, ours, vanilla), "IS_GUI"), define(expand(fsh, ours, vanilla), "IS_GUI"), "new", false);
            ok &= same(before, after, t[1]) & rim(after) & hover(after);
        }
        System.out.println(ok ? "ALL GOOD" : "PROBLEMS, see above");
        return ok;
    }

    // ---- rectangles

    static boolean gui(Path oldPack) throws Exception {
        boolean ok = true;
        for (String overlay : new String[]{"coreui_1_21_11", "coreui_26_1", "coreui_26_2", "coreui_26_3"}) {
            String base = overlay + "/assets/minecraft/shaders/core/gui";
            String vsh = Files.readString(PACK.resolve(base + ".vsh")), fsh = Files.readString(PACK.resolve(base + ".fsh"));
            // The newest one is written for Vulkan; OpenGL calls the vertex number by another name.
            String index = "gl_VertexIndex";
            int now = program(vsh.replace(index, "gl_VertexID"), fsh, overlay, false);
            int was = program(Files.readString(oldPack.resolve(base + ".vsh")).replace(index, "gl_VertexID"),
                    Files.readString(oldPack.resolve(base + ".fsh")), "old " + overlay, false);
            if (now < 0 || was < 0) { ok = false; continue; }
            if (vsh.contains(index)) {
                String a = vulkan(vsh, true), b = vulkan(fsh, false);
                System.out.println(overlay + " Vulkan: " + (a == null && b == null ? "compiles" : a + " " + b));
                ok &= a == null && b == null;
            }
            int hidden = 0, covered = 0, kept = 0, wrong = 0, w = 400, h = 240;
            for (int zoom = 1; zoom <= 4; zoom++) {
                int target = target(w * zoom, h * zoom);
                for (float size : new float[]{0.5f, 0.75f, 0.9f, 1}) for (int line : new int[]{9, 13, 18}) for (int alpha : new int[]{255, 140, 51, 26}) {
                    List<Box> chat = new ArrayList<>(), tagged = new ArrayList<>();
                    int bottom = (int) Math.floor((h - 40) / size);
                    for (int i = 3; i >= 0; i--) {
                        float y1 = (bottom - i * line) * size, y0 = y1 - line * size;
                        for (List<Box> to : List.of(chat, tagged)) {
                            to.add(new Box(0, y0, 300 * size, y1, alpha / 2 << 24));
                            to.add(new Box(0, y0, 2 * size, y1, alpha << 24 | 0x8FD3FF));
                        }
                        tagged.add(new Box(0, y0, 2 * size, y1, alpha << 24 | 0xD0D0D0));
                    }
                    byte[] clean = shot(now, chat, target, w, h, zoom);
                    if (Arrays.equals(clean, shot(now, tagged, target, w, h, zoom))) hidden++; else { wrong++; System.out.println("bar left: " + zoom + " " + size + " " + line + " " + alpha); }
                    if (!Arrays.equals(clean, shot(was, tagged, target, w, h, zoom))) covered++;
                }
                // The same grey elsewhere or in another shape, and its neighbours in the same place.
                float[][] others = {{5, 60, 7, 69}, {1, 60, 3, 69}, {398, 60, 400, 69}, {0, 60, 4, 69}, {0, 60, 100, 69}, {0, 60, 2, 62}, {0, 60, 2, 100}, {0, 60, 400, 61}};
                for (float[] o : others) if (visible(now, new Box(o[0], o[1], o[2], o[3], 0xFFD0D0D0), target, w, h, zoom)) kept++; else { wrong++; System.out.println("lost " + Arrays.toString(o) + " at " + zoom); }
                for (int c : new int[]{0xFFD1D0D0, 0xFFD0CFD0, 0xFFD0D0D1, 0xFF606060, 0xFFFF5555, 0xFFFFFFFF, 0xFF8FD3FF})
                    if (visible(now, new Box(0, 60, 2, 69, c), target, w, h, zoom)) kept++; else { wrong++; System.out.println("lost colour " + Integer.toHexString(c)); }
            }
            // Random rectangles, and the white dialog frames the shader has always hidden.
            Random r = new Random(5);
            int target = target(1000 * 2, 400 * 2), different = 0;
            for (int round = 0; round < 60; round++) {
                List<Box> quads = new ArrayList<>();
                for (int i = 0; i < 40; i++) {
                    float x = r.nextInt(5) == 0 ? 0 : r.nextInt(900), y = r.nextInt(380), dx = 1 + r.nextInt(r.nextBoolean() ? 6 : 300), dy = 1 + r.nextInt(r.nextBoolean() ? 20 : 200);
                    int c = r.nextInt();
                    if (i % 8 == 0) { dx = 511; dy = 1; x = 244.5f + r.nextInt(10); c = -1; }
                    if (i % 8 == 1) { dx = 1; dy = 6 + 9 * (4 + r.nextInt(20)); x = r.nextBoolean() ? 244.5f : 754.5f; c = -1; }
                    quads.add(new Box(x, y, x + dx, y + dy, c));
                }
                if (!Arrays.equals(shot(was, quads, target, 1000, 400, 2), shot(now, quads, target, 1000, 400, 2))) different++;
            }
            ok &= wrong == 0 && different == 0 && covered == hidden;
            System.out.println(overlay + ": grey bar gone in " + hidden + " chats (old shader showed it in " + covered + "), " + kept
                    + " other rectangles kept, " + wrong + " wrong, " + different + " of 60 random pictures differ from the old shader");
        }
        System.out.println(ok ? "ALL GOOD" : "PROBLEMS, see above");
        return ok;
    }

    record Box(float x0, float y0, float x1, float y1, int argb) { }

    static boolean visible(int program, Box box, int target, int w, int h, int zoom) {
        return !Arrays.equals(shot(program, List.of(), target, w, h, zoom), shot(program, List.of(box), target, w, h, zoom));
    }

    /** Draws like the client's GUI: four numbered corners a rectangle (top left, bottom left, bottom right, top right), two triangles. */
    static byte[] shot(int program, List<Box> boxes, int target, int w, int h, int zoom) {
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glViewport(0, 0, w * zoom, h * zoom);
        glClearColor(0.35f, 0.55f, 0.35f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        Map<String, float[]> values = Map.of("ModelViewMat", IDENTITY, "TextureMat", IDENTITY, "ColorModulator", new float[]{1, 1, 1, 1},
                "ProjMat", new float[]{2f / w, 0, 0, 0, 0, -2f / h, 0, 0, 0, 0, -0.001f, 0, -1, 1, 0, 1});
        ByteBuffer[] contents = {BufferUtils.createByteBuffer(256), BufferUtils.createByteBuffer(256)};
        for (int[] member : LAYOUTS.computeIfAbsent(program, SmithyFxPreview::layout)) {
            float[] value = values.get(MEMBERS[member[0]]);
            for (int i = 0; i < value.length; i++) contents[member[1]].putFloat(member[2] + i * 4, value[i]);
        }
        for (int i = 0; i < 2; i++) {
            glBindBuffer(GL_UNIFORM_BUFFER, blocks[i]);
            glBufferData(GL_UNIFORM_BUFFER, contents[i], GL_STREAM_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, i, blocks[i]);
        }
        ByteBuffer data = BufferUtils.createByteBuffer(Math.max(1, boxes.size()) * 96);
        int[] order = new int[boxes.size() * 6];
        for (int i = 0; i < boxes.size(); i++) {
            Box b = boxes.get(i);
            for (float[] c : new float[][]{{b.x0, b.y0}, {b.x0, b.y1}, {b.x1, b.y1}, {b.x1, b.y0}})
                data.putFloat(c[0]).putFloat(c[1]).putFloat(0).put((byte) (b.argb >> 16)).put((byte) (b.argb >> 8)).put((byte) b.argb)
                        .put((byte) (b.argb >>> 24)).putFloat(0).putFloat(0);
            for (int k = 0; k < 6; k++) order[i * 6 + k] = i * 4 + new int[]{0, 1, 2, 2, 3, 0}[k];
        }
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, data.flip(), GL_STREAM_DRAW);
        int indices = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, indices);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, order, GL_STREAM_DRAW);
        glUseProgram(program);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glDrawElements(GL_TRIANGLES, order.length, GL_UNSIGNED_INT, 0);
        glDeleteBuffers(indices);
        ByteBuffer pixels = BufferUtils.createByteBuffer(w * zoom * h * zoom * 4);
        glReadPixels(0, 0, w * zoom, h * zoom, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        byte[] out = new byte[pixels.capacity()];
        pixels.get(out);
        return out;
    }

    /** Random glyphs of every kind the old shader knows, at random times: both programs must draw the same picture. */
    static boolean same(int before, int after, String name) {
        Random random = new Random(7);
        int w = 480, h = 270, different = 0, drawn = 0, rounds = 240;
        int target = target(w, h);
        int[] kinds = new int[10];
        for (int round = 0; round < rounds; round++) {
            float time = random.nextFloat();
            List<Quad> quads = new ArrayList<>();
            for (int i = 0; i < 14; i++) {
                int kind = random.nextInt(9);
                quads.add(sample(random, kind, w, h, time));
            }
            byte[][] shots = new byte[2][];
            for (int k = 0; k < 2; k++) {
                glBindFramebuffer(GL_FRAMEBUFFER, target);
                glViewport(0, 0, w, h);
                glClearColor(0.2f, 0.3f, 0.4f, 1);
                glClear(GL_COLOR_BUFFER_BIT);
                for (Quad q : quads) {
                    draw(k == 0 ? before : after, q, w, h, time);
                }
                ByteBuffer pixels = BufferUtils.createByteBuffer(w * h * 4);
                glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                shots[k] = new byte[w * h * 4];
                pixels.get(shots[k]);
            }
            for (int i = 0; i < shots[0].length; i += 4) {
                if (shots[0][i] != 51 || shots[0][i + 1] != 77 && shots[0][i + 1] != 76) drawn++;
                if (shots[0][i] != shots[1][i] || shots[0][i + 1] != shots[1][i + 1] || shots[0][i + 2] != shots[1][i + 2]) different++;
            }
            for (Quad q : quads) glDeleteTextures(q.texture);
        }
        System.out.println("  " + name + ": " + rounds * 14 + " random glyphs, " + drawn + " px drawn, " + different + " px differ from the old shader");
        return different == 0 && drawn > 100_000;
    }

    /** kind 0-4 the marked glyphs of stretch_quads.glsl, 5 popup text, 6 position marker, 7-8 ordinary text. */
    static Quad sample(Random r, int kind, int w, int h, float time) {
        int gw = kind == 4 ? 12 + r.nextInt(40) : kind == 3 ? 216 : kind == 2 ? 22 : kind < 2 ? 18 : 6 + r.nextInt(12);
        int gh = kind == 4 ? 12 + r.nextInt(40) : kind == 3 ? 44 : kind == 2 ? 22 : kind < 2 ? 18 : 8 + r.nextInt(8);
        BufferedImage img = new BufferedImage(gw, gh, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < gh; y++) for (int x = 0; x < gw; x++)
            img.setRGB(x, y, r.nextInt(4) == 0 ? 0 : (r.nextBoolean() ? 255 : 90 + r.nextInt(100)) << 24 | r.nextInt(0x1000000) & 0x7F7F7F);
        int green = kind == 0 ? 195 + r.nextInt(45) : r.nextInt(256), extra = r.nextInt(2) * 4;
        for (int c = 0; c < 4; c++) {
            int cx = c & 1, cy = c >> 1, x = cx * (gw - 1), y = cy * (gh - 1);
            int corner = cx + cy * 2, bit = 1 << corner;
            int argb = switch (kind) {
                case 0 -> 1 << 24 | 253 << 16 | green << 8 | bit;
                case 1 -> 1 << 24 | 254 << 16 | green << 8 | corner | extra;
                case 2 -> 1 << 24 | 252 << 16 | 239 << 8 | bit;
                case 3 -> 1 << 24 | 251 << 16 | 239 << 8 | bit;
                case 4 -> 1 << 24 | 250 << 16 | (gw - 1) << 8 | gh - 1;
                case 5 -> 1 << 24 | (r.nextBoolean() ? 167 : 165) << 16 | 239 << 8;
                case 6 -> 1 << 24 | 166 << 16 | 239 << 8 | r.nextInt(5);
                default -> img.getRGB(x, y);
            };
            img.setRGB(x, y, argb);
        }
        int alpha = switch (kind) {
            case 0 -> 1 + r.nextInt(16);
            case 1 -> 26 + r.nextInt(224);
            case 2 -> 17 + r.nextInt(72);
            case 3 -> 250;
            case 4 -> 247;
            case 5 -> r.nextInt(3) == 0 ? 25 : 58 + r.nextInt(64);
            case 6 -> r.nextBoolean() ? 255 : 128 + r.nextInt(9);
            default -> r.nextInt(3) == 0 ? 25 + r.nextInt(231) : 255;
        };
        int rgb = kind >= 7 && r.nextBoolean() ? 0xFFFFFF : r.nextInt(0x1000000);
        if (kind < 3 || kind == 5) {  // started within the last 12 ticks, small sizes so that it lands on the picture
            int start = Math.floorMod((int) (time * 24000) - r.nextInt(12), 24000);
            if (kind == 2) rgb = (start & 255) << 16 | (start >> 8 | r.nextInt(2) << 7) << 8 | 90 + r.nextInt(80);
            else if (kind == 0) rgb = 20 + r.nextInt(180) << 16 | (20 + r.nextInt(60)) << 1 << 8 | r.nextInt(16) << 4;
            else rgb = 20 + r.nextInt(180) << 16 | (start & 127) << 1 << 8 | start >> 7;
        }
        if (kind == 4) rgb = rgb & ~(63 << 1) | r.nextInt(Math.min(63, (h - 56) / 9) + 1) << 1;  // a menu that fits (else hidden, see hover)
        if (kind == 3) rgb = 200 << 16 | 120 << 8 | r.nextInt(10);
        return new Quad(texture(img, r.nextInt(ATLAS - gw), r.nextInt(ATLAS - gh)), 30 + r.nextInt(w - 120), 40 + r.nextInt(h - 100), alpha << 24 | rgb);
    }

    // ---- drawing

    record Texture(int id, int x, int y, int w, int h, float scale, int atlasW, int atlasH) { }

    /** One glyph: {@code argb} is its vertex colour. */
    static final class Quad {
        final int texture;
        final Texture t;
        final float x, y;
        final int argb;

        Quad(Texture t, float x, float y, int argb) {
            this.t = t;
            texture = t.id;
            this.x = x;
            this.y = y;
            this.argb = argb;
        }
    }

    /** A font atlas with the glyph at (x, y); a larger picture (scale != 1) is its own atlas. */
    static Texture texture(BufferedImage img, int x, int y) {
        return texture(img, x, y, 1, ATLAS, ATLAS);
    }

    static Texture texture(BufferedImage img, int x, int y, float scale, int atlasW, int atlasH) {
        ByteBuffer data = BufferUtils.createByteBuffer(atlasW * atlasH * 4);
        for (int j = 0; j < img.getHeight(); j++) for (int i = 0; i < img.getWidth(); i++) {
            int p = img.getRGB(i, j), at = ((y + j) * atlasW + x + i) * 4;
            data.put(at, (byte) (p >> 16)).put(at + 1, (byte) (p >> 8)).put(at + 2, (byte) p).put(at + 3, (byte) (p >>> 24));
        }
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, atlasW, atlasH, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
        return new Texture(id, x, y, img.getWidth(), img.getHeight(), scale, atlasW, atlasH);
    }

    static int target(int w, int h) {
        int t = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, t);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        int f = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, f);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t, 0);
        return f;
    }

    static final float[] IDENTITY = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    static final String[] MEMBERS = {"ModelViewMat", "TextureMat", "ColorModulator", "ProjMat", "GameTime", "ScreenSize"};
    static final Map<Integer, List<int[]>> LAYOUTS = new HashMap<>();

    /** {member, block, byte offset} of every member the program uses. */
    static List<int[]> layout(int program) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < MEMBERS.length; i++) {
            int index = glGetUniformIndices(program, MEMBERS[i]);
            if (index == GL_INVALID_INDEX) continue;
            int block = glGetActiveUniformsi(program, index, GL_UNIFORM_BLOCK_INDEX);
            if (block >= 0) out.add(new int[]{i, glGetActiveUniformBlocki(program, block, GL_UNIFORM_BLOCK_BINDING), glGetActiveUniformsi(program, index, GL_UNIFORM_OFFSET)});
        }
        return out;
    }

    /** Draws like the client's glyph quads: top left, bottom left, bottom right, top right; w x h is the GUI-scaled screen. */
    /** The sixteen colours of coreRim move a letter by half a pixel or a whole one, in whole screen pixels, to each side. */
    static boolean rim(int program) {
        boolean ok = true;
        BufferedImage dot = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 64; i++) dot.setRGB(i % 8, i / 8, -1);
        Texture t = texture(dot, 0, 0, 1, 8, 8);
        for (int zoom = 1; zoom <= 4; zoom++) {
            int side = 32 * zoom, target = target(side, side);
            for (int code = 0; code < 16; code++) {
                glBindFramebuffer(GL_FRAMEBUFFER, target);
                glViewport(0, 0, side, side);
                glClearColor(0, 0, 0, 1);
                glClear(GL_COLOR_BUFFER_BIT);
                draw(program, new Quad(t, 12, 12, 0xFFB4C0C0 + code), 32, 32, 0.3f);
                ByteBuffer pixels = BufferUtils.createByteBuffer(side * side * 4);
                glReadPixels(0, 0, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                int left = side, top = side, count = 0;
                for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) if (pixels.get(((side - 1 - y) * side + x) * 4) != 0) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    count++;
                }
                int way = (code & 7) + ((code & 7) > 3 ? 1 : 0), reach = code > 7 ? zoom : Math.max(1, zoom / 2);
                if (left != 12 * zoom + (way % 3 - 1) * reach || top != 12 * zoom + (way / 3 - 1) * reach || count != 64 * zoom * zoom) {
                    System.out.println("rim " + code + " at " + zoom + ": " + left + "," + top + " " + count);
                    ok = false;
                }
            }
        }
        System.out.println("  edge of dark names: " + (ok ? "as meant" : "WRONG"));
        return ok;
    }

    /** Hover pictures show while the whole menu fits into the dialog's scroll area and not when it can be scrolled. */
    static boolean hover(int program) {
        boolean ok = true;
        // 33 rows (292 px): QHD at 3, FHD at 2, the smallest that fits, one pixel less, FHD at 4. 53 rows: the skill screen.
        int[][] cases = {{33, 853, 480, 1}, {33, 960, 540, 1}, {33, 600, 353, 1}, {33, 600, 352, 0}, {33, 539, 334, 0}, {53, 853, 480, 0}, {53, 960, 540, 1}};
        for (int[] c : cases) {
            int target = target(c[1], c[2]);
            glBindFramebuffer(GL_FRAMEBUFFER, target);
            glViewport(0, 0, c[1], c[2]);
            glClearColor(0, 0, 0, 1);
            glClear(GL_COLOR_BUFFER_BIT);
            Quad marked = sample(new Random(3), 4, c[1], c[2], 0.3f);
            draw(program, new Quad(marked.t, 300, 200, 247 << 24 | 100 << 16 | 100 << 8 | c[0] << 1), c[1], c[2], 0.3f);
            ByteBuffer pixels = BufferUtils.createByteBuffer(c[1] * c[2] * 4);
            glReadPixels(0, 0, c[1], c[2], GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            int count = 0;
            for (int i = 0; i < pixels.capacity(); i += 4) if ((pixels.get(i) | pixels.get(i + 1) | pixels.get(i + 2)) != 0) count++;
            if (count > 0 != (c[3] == 1)) {
                System.out.println("hover " + c[0] + " rows on " + c[1] + "x" + c[2] + ": " + count + " px");
                ok = false;
            }
        }
        System.out.println("  hover pictures on small screens: " + (ok ? "hidden" : "WRONG"));
        return ok;
    }

    static void draw(int program, Quad q, int w, int h, float gameTime) {
        Texture t = q.t;
        float x1 = q.x + t.w * t.scale, y1 = q.y + t.h * t.scale;
        float u0 = (t.x + 0.01f) / t.atlasW, u1 = (t.x + t.w - 0.01f) / t.atlasW, v0 = (t.y + 0.01f) / t.atlasH, v1 = (t.y + t.h - 0.01f) / t.atlasH;
        float[][] corners = {{q.x, q.y, u0, v0}, {q.x, y1, u0, v1}, {x1, y1, u1, v1}, {x1, y1, u1, v1}, {x1, q.y, u1, v0}, {q.x, q.y, u0, v0}};
        ByteBuffer data = BufferUtils.createByteBuffer(6 * 24);
        for (float[] c : corners) {
            data.putFloat(c[0]).putFloat(c[1]).putFloat(0).put((byte) (q.argb >> 16)).put((byte) (q.argb >> 8)).put((byte) q.argb)
                    .put((byte) (q.argb >>> 24)).putFloat(c[2]).putFloat(c[3]);
        }
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, data.flip(), GL_STREAM_DRAW);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        // The blocks' members moved between versions, so by name.
        Map<String, float[]> values = Map.of("ModelViewMat", IDENTITY, "TextureMat", IDENTITY, "ColorModulator", new float[]{1, 1, 1, 1},
                "ProjMat", new float[]{2f / w, 0, 0, 0, 0, -2f / h, 0, 0, 0, 0, -0.001f, 0, -1, 1, 0, 1},
                "GameTime", new float[]{gameTime}, "ScreenSize", new float[]{viewport[2], viewport[3]});
        ByteBuffer[] contents = {BufferUtils.createByteBuffer(256), BufferUtils.createByteBuffer(256), BufferUtils.createByteBuffer(256)};
        for (int[] member : LAYOUTS.computeIfAbsent(program, SmithyFxPreview::layout)) {
            float[] value = values.get(MEMBERS[member[0]]);
            for (int i = 0; i < value.length; i++) contents[member[1]].putFloat(member[2] + i * 4, value[i]);
        }
        for (int i = 0; i < 3; i++) {
            glBindBuffer(GL_UNIFORM_BUFFER, blocks[i]);
            glBufferData(GL_UNIFORM_BUFFER, contents[i], GL_STREAM_DRAW);
            glBindBufferBase(GL_UNIFORM_BUFFER, i, blocks[i]);
        }
        glUseProgram(program);
        glBindTexture(GL_TEXTURE_2D, t.id);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glDrawArrays(GL_TRIANGLES, 0, 6);
    }

    // ---- the hammer blow

    static final Map<Object, Texture> TEXTURES = new HashMap<>();

    static Texture glyphTexture(Glyph g) throws Exception {
        Texture known = TEXTURES.get(g.id());
        if (known != null) return known;
        BufferedImage img = MenuPreview.texture(g.id());
        float scale = (float) g.height() / img.getHeight();
        boolean big = img.getWidth() > ATLAS - 8 || img.getHeight() > ATLAS - 8;
        Texture t = big ? texture(img, 0, 0, scale, img.getWidth(), img.getHeight()) : texture(img, 5, 3, scale, ATLAS, ATLAS);
        TEXTURES.put(g.id(), t);
        return t;
    }

    static Texture textTexture(net.kyori.adventure.text.Component text) throws Exception {
        String key = "text " + text;
        Texture known = TEXTURES.get(key);
        if (known != null) return known;
        int s = MenuPreview.SCALE;
        BufferedImage img = new BufferedImage(430 * s, 20 * s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setFont(MenuPreview.font);
        MenuPreview.drawRich(g, text, 0x3B2A1A, false, false, 0, 0);
        g.dispose();
        Texture t = texture(img, 0, 0, 1f / s, img.getWidth(), img.getHeight());
        TEXTURES.put(key, t);
        return t;
    }

    /** What the client draws for a page, in its order: by text line, then as built; a glyph's shadow goes under it. */
    static List<Quad> quads(CoreMenu menu) throws Exception {
        record Drawn(int line, List<Quad> quads) { }
        List<Drawn> all = new ArrayList<>();
        for (var e : menu.getElements()) {
            var b = e.bounds();
            if (e instanceof GlyphElement ge) {
                Glyph g = ge.glyph();
                int y = b.y() + g.ascent() - 8;
                if (!g.supportsOffset(Math.floorMod(y, 9))) throw new IllegalStateException(g.id() + " has no offset " + Math.floorMod(y, 9));
                Texture t = glyphTexture(g);
                List<Quad> q = new ArrayList<>();
                if (ge.effect() != null) q.add(new Quad(t, b.x() + 1, b.y() + 1, ge.effect()));
                q.add(new Quad(t, b.x(), b.y(), 0xFF000000 | (ge.tint() == null ? 0xFFFFFF : ge.tint().value())));
                all.add(new Drawn(Math.floorDiv(y, 9), q));
            } else if (e instanceof LabelElement le) {
                all.add(new Drawn(Math.floorDiv(b.y(), 9), List.of(new Quad(textTexture(le.properties().label()), b.x(), b.y(), -1))));
            }
        }
        all.sort(Comparator.comparingInt(Drawn::line));
        return all.stream().flatMap(d -> d.quads().stream()).toList();
    }

    /** Microseconds for one quad: the average of many in a row. */
    static double cost(int program, Quad q, int w, int h, int s, int target, long tick) {
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glViewport(0, 0, w * s, h * s);
        int query = glGenQueries(), times = 400;
        for (int warm = 0; warm < 2; warm++) {
            glBeginQuery(GL_TIME_ELAPSED, query);
            for (int i = 0; i < times; i++) draw(program, q, w, h, (tick % 24000) / 24000f);
            glEndQuery(GL_TIME_ELAPSED);
            glGetQueryObjecti64(query, GL_QUERY_RESULT);
        }
        return glGetQueryObjecti64(query, GL_QUERY_RESULT) / 1000.0 / times;
    }

    /** Loads the font and the pack's pictures; what the menus get as their glyphs. */
    static Map<String, Glyph> pack(String clientJar) throws Exception {
        MenuPreview.client = new ZipFile(clientJar);
        MenuPreview.readYaml();
        try (InputStream in = Files.newInputStream(PACK.resolve("assets/coreui/font/galmuri11.ttf"))) {
            MenuPreview.font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(7.5f * MenuPreview.SCALE);
        }
        try (InputStream in = Files.newInputStream(PACK.resolve("assets/coreui/font/galmuri11_bold.ttf"))) {
            MenuPreview.boldFont = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(7.5f * MenuPreview.SCALE);
        }
        return new HashMap<>() {
            @Override public Glyph get(Object key) { return MenuPreview.glyph((String) key); }
            @Override public boolean containsKey(Object key) { return MenuPreview.glyph((String) key) != null; }
        };
    }

    /** The 26.3 text shader as compiled for menus. */
    static int textProgram() throws Exception {
        Source ours = folder(PACK), vanilla = zip(MenuPreview.client, ""), overlay = folder(PACK.resolve("coreui_26_3"));
        String base = "assets/minecraft/shaders/core/text";
        int program = program(define(expand(overlay.read(base + ".vsh"), ours, vanilla), "IS_GUI"),
                define(expand(overlay.read(base + ".fsh"), ours, vanilla), "IS_GUI"), "text", false);
        if (program < 0) throw new IllegalStateException("the shader does not compile");
        return program;
    }

    /** A page in the client's order: what the shader draws itself between pictures of everything that lies under and over it. */
    static List<Quad> layers(CoreMenu menu, Texture skin) throws Exception {
        List<Quad> quads = new ArrayList<>();
        List<org.crebs.coreui.menu.element.MenuElement> plain = new ArrayList<>();
        for (var e : MenuPreview.clientOrder(menu)) {
            if (!MenuPreview.shaderDraws(e)) {
                plain.add(e);
                continue;
            }
            flush(menu, plain, quads);
            var b = e.bounds();
            if (b.y() % 9 != 0) throw new IllegalStateException(e + " is only drawn at the top of a text line");
            Texture t = e instanceof GlyphElement ge ? glyphTexture(ge.glyph()) : skin;
            int effect = e instanceof GlyphElement ge ? ge.effect() : ((org.crebs.coreui.menu.element.PlayerHeadElement) e).effect();
            quads.add(new Quad(t, b.x() + 1, b.y() + 1, effect));
            quads.add(new Quad(t, b.x(), b.y(), e instanceof GlyphElement ? -1 : 0xFF010203));
        }
        flush(menu, plain, quads);
        return quads;
    }

    private static void flush(CoreMenu menu, List<org.crebs.coreui.menu.element.MenuElement> plain, List<Quad> quads) throws Exception {
        if (plain.isEmpty()) return;
        int s = MenuPreview.SCALE, w = menu.getWidth() * s, h = menu.getHeight() * s;
        BufferedImage layer = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = layer.createGraphics();
        MenuPreview.paintAll(g, plain);
        g.dispose();
        quads.add(new Quad(texture(layer, 0, 0, 1f / s, w, h), 0, 0, -1));
        plain.clear();
    }

    static void wear(String clientJar, Path out, List<String> only) throws Exception {
        Map<String, Glyph> glyphs = pack(clientJar);
        int program = textProgram(), s = MenuPreview.SCALE;
        BufferedImage img;
        try (InputStream in = MenuPreview.client.getInputStream(MenuPreview.client.getEntry("assets/minecraft/textures/entity/player/" + System.getProperty("skin", "wide/noor") + ".png"))) {
            img = ImageIO.read(in);
        }
        int id = texture(img, 0, 0, 1, 64, 64).id();
        Texture skin = new Texture(id, 8, 8, 8, 8, 1, 64, 64);  // the face, as the client asks for it
        Files.createDirectories(out);
        Map<String, CoreMenu> screens = new LinkedHashMap<>(MenuPreview.wear(glyphs));
        MenuPreview.petScreens(glyphs).forEach((name, screen) -> screens.put("pet-" + name, screen));
        for (var e : screens.entrySet()) {
            if (!only.isEmpty() && !only.contains(e.getKey())) continue;
            CoreMenu menu = e.getValue();
            int w = menu.getWidth(), h = menu.getHeight(), W = w * s, H = h * s, ticks = Integer.getInteger("ticks", 120);
            MenuPreview.check(menu, e.getKey());
            BufferedImage game = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = game.createGraphics();
            g.setColor(new Color(0x2B2B2B));
            g.fillRect(0, 0, W, H);
            if (System.getProperty("backdrop") != null) g.drawImage(ImageIO.read(new File(System.getProperty("backdrop"))), 0, 0, W, H, null);
            g.dispose();
            Quad page = new Quad(texture(game, 0, 0, 1f / s, W, H), 0, 0, -1);
            List<Quad> quads = layers(menu, skin);
            int target = target(W, H);
            Process ffmpeg = new ProcessBuilder("ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", W + "x" + H, "-r", "20", "-i", "-",
                    "-vf", "split[a][b];[a]palettegen=stats_mode=full[p];[b][p]paletteuse=dither=none", out.resolve(e.getKey() + ".gif").toString()).inheritIO()
                    .redirectInput(ProcessBuilder.Redirect.PIPE).start();
            try (OutputStream video = new BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20)) {
                for (int tick = 0; tick < ticks; tick++) {
                    float time = (12_000 + tick) / 24_000f;
                    glBindFramebuffer(GL_FRAMEBUFFER, target);
                    glViewport(0, 0, W, H);
                    draw(program, page, w, h, time);
                    for (Quad q : quads) draw(program, q, w, h, time);
                    ByteBuffer pixels = BufferUtils.createByteBuffer(W * H * 4);
                    glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                    byte[] frame = new byte[W * H * 3];
                    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) for (int k = 0; k < 3; k++)
                        frame[(y * W + x) * 3 + k] = pixels.get(((H - 1 - y) * W + x) * 4 + k);
                    video.write(frame);
                    if (tick == Integer.getInteger("still", 14)) {
                        BufferedImage shot = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                        for (int i = 0; i < W * H; i++) shot.setRGB(i % W, i / W, (frame[i * 3] & 255) << 16 | (frame[i * 3 + 1] & 255) << 8 | frame[i * 3 + 2] & 255);
                        ImageIO.write(shot, "png", out.resolve(e.getKey() + ".png").toFile());
                    }
                }
            }
            if (ffmpeg.waitFor() != 0) throw new IOException("ffmpeg failed");
            Quad body = quads.stream().filter(q -> q.t == skin).findFirst().orElse(null);
            System.out.println(e.getKey() + (body == null ? "" : ": body %.0f us".formatted(cost(program, body, w, h, s, target, 12_000))));
        }
        if (glGetError() != 0) throw new IllegalStateException("OpenGL error");
    }

    static void pets(String clientJar, Path out) throws Exception {
        pack(clientJar);
        MenuPreview.digit("");
        int program = textProgram(), s = MenuPreview.SCALE, columns = 4, cellW = 170, cellH = 140;
        List<String> ids = MenuPreview.DIGITS.keySet().stream().filter(id -> id.startsWith("pet/model/")).sorted().toList();
        int w = columns * cellW, h = (ids.size() + columns - 1) / columns * cellH;
        List<Quad> quads = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            int x = i % columns * cellW, y = i / columns * cellH;
            Texture stage = glyphTexture(MenuPreview.digit(ids.get(i))), icon = glyphTexture(MenuPreview.digit(ids.get(i).replace("model", "icon")));
            quads.add(new Quad(stage, x + (cellW - MenuPreview.digit(ids.get(i)).width()) / 2 + 1, y + 11, 245 << 24 | 3));
            quads.add(new Quad(icon, x + 5, y + 5, 245 << 24 | 1 << 6 | 3));
        }
        int target = target(w * s, h * s);
        for (Quad q : quads.stream().filter(q -> q.argb == (245 << 24 | 3)).toList())
            System.out.printf("%s: %.0f us%n", ids.get(quads.indexOf(q) / 2), cost(program, q, w, h, s, target, 12_000));
        Files.createDirectories(out);
        Process ffmpeg = new ProcessBuilder("ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w * s + "x" + h * s, "-r", "20", "-i", "-",
                "-vf", "vflip,scale=iw/2:-1,split[a][b];[a]palettegen[p];[b][p]paletteuse=dither=none", out.resolve("pets.gif").toString()).inheritIO()
                .redirectInput(ProcessBuilder.Redirect.PIPE).start();
        try (OutputStream video = new BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20)) {
            for (int tick = 0; tick < 120; tick++) {
                glBindFramebuffer(GL_FRAMEBUFFER, target);
                glViewport(0, 0, w * s, h * s);
                glClearColor(0.13f, 0.15f, 0.17f, 1);
                glClear(GL_COLOR_BUFFER_BIT);
                for (Quad q : quads) draw(program, q, w, h, (12_000 + tick) / 24_000f);
                ByteBuffer pixels = BufferUtils.createByteBuffer(w * s * h * s * 4);
                glReadPixels(0, 0, w * s, h * s, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                byte[] frame = new byte[pixels.remaining()];
                pixels.get(frame);
                video.write(frame);
                if (tick != 40) continue;
                BufferedImage shot = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < h * s; y++) for (int x = 0; x < w * s; x++) {
                    int at = ((h * s - 1 - y) * w * s + x) * 4;
                    shot.setRGB(x, y, (frame[at] & 255) << 16 | (frame[at + 1] & 255) << 8 | frame[at + 2] & 255);
                }
                ImageIO.write(shot, "png", out.resolve("pets.png").toFile());
            }
        }
        if (ffmpeg.waitFor() != 0 || glGetError() != 0) throw new IOException("drawing failed");
    }

    static void play(String clientJar, Path out, List<String> only) throws Exception {
        Map<String, Glyph> glyphs = pack(clientJar);
        int program = textProgram();
        Files.createDirectories(out);
        var blacksmith = new MenuPreview.Blacksmith(glyphs);
        long start = 23_990;  // the clock wraps in the middle of the blow
        int s = MenuPreview.SCALE, last = Integer.getInteger("ticks", 66);
        String picture = System.getProperty("backdrop");
        for (String kind : List.of("success", "failure", "destroyed", "break", "core")) {
            if (!only.isEmpty() && !only.contains(kind)) continue;
            CoreMenu[] pages = {MenuPreview.blow(blacksmith, kind, start, false, true), MenuPreview.blow(blacksmith, kind, start, true, true),
                    MenuPreview.blow(blacksmith, kind, start, true, false)};
            List<List<Quad>> quads = new ArrayList<>();
            for (CoreMenu page : pages) quads.add(quads(page));
            int w = pages[0].getWidth(), h = pages[0].getHeight();
            int target = target(w * s, h * s);
            Quad behind = null;
            if (picture != null) {
                BufferedImage img = ImageIO.read(new File(picture));
                behind = new Quad(texture(img, 0, 0, (float) w / img.getWidth(), img.getWidth(), img.getHeight()), 0, 0, -1);
            }
            Process ffmpeg = new ProcessBuilder("ffmpeg", "-loglevel", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", w * s + "x" + h * s,
                    "-r", "60", "-i", "-", "-c:v", "libx264rgb", "-qp", "0", "-preset", "ultrafast", out.resolve(kind + ".mkv").toString()).inheritIO()
                    .redirectInput(ProcessBuilder.Redirect.PIPE).start();
            OutputStream video = new BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20);
            // What the sparks (the dearest part: every pixel asks for every particle) cost at this size, on a card that is awake.
            Quad sparks = quads.get(1).stream().filter(q -> q.argb >>> 24 == 246 && (q.argb >> 15 & 7) == 2).findFirst().orElseThrow();
            Quad plain = quads.get(1).stream().filter(q -> q.t.w == 165 && q.argb >>> 24 == 255).findFirst().orElseThrow();
            double[] cost = {cost(program, plain, w, h, s, target, start + 8), cost(program, sparks, w, h, s, target, start + 5),
                    cost(program, sparks, w, h, s, target, start + 8), cost(program, sparks, w, h, s, target, start + 14)};
            for (int frame = 0; frame <= last * 3; frame++) {
                double tick = frame / 3.0;
                float time = (float) (((start + tick) % 24000) / 24000);
                glBindFramebuffer(GL_FRAMEBUFFER, target);
                glViewport(0, 0, w * s, h * s);
                glClearColor(0.17f, 0.17f, 0.17f, 1);
                glClear(GL_COLOR_BUFFER_BIT);
                if (behind != null) draw(program, behind, w, h, time);
                for (Quad q : quads.get(tick < 6 ? 0 : tick < 58 ? 1 : 2)) draw(program, q, w, h, time);
                ByteBuffer pixels = BufferUtils.createByteBuffer(w * s * h * s * 4);
                glReadPixels(0, 0, w * s, h * s, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
                byte[] row = new byte[w * s * 3];
                for (int y = h * s - 1; y >= 0; y--) {
                    for (int x = 0; x < w * s; x++) for (int k = 0; k < 3; k++) row[x * 3 + k] = pixels.get((y * w * s + x) * 4 + k);
                    video.write(row);
                }
            }
            video.close();
            if (ffmpeg.waitFor() != 0) throw new IOException("ffmpeg failed");
            System.out.println(kind + ": " + (last * 3 + 1) + " frames, " + w * s + " x " + h * s + "; graphics card: ring image %.0f us, sparks at 1 / 4 / 10 ticks %.0f / %.0f / %.0f us".formatted(cost[0], cost[1], cost[2], cost[3]));
        }
        if (glGetError() != 0) throw new IllegalStateException("OpenGL error");
    }
}
