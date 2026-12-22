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
            ok &= same(before, after, t[1]);
        }
        System.out.println(ok ? "ALL GOOD" : "PROBLEMS, see above");
        return ok;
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
        // The blocks' members moved between versions, so by name.
        Map<String, float[]> values = Map.of("ModelViewMat", IDENTITY, "TextureMat", IDENTITY, "ColorModulator", new float[]{1, 1, 1, 1},
                "ProjMat", new float[]{2f / w, 0, 0, 0, 0, -2f / h, 0, 0, 0, 0, -0.001f, 0, -1, 1, 0, 1},
                "GameTime", new float[]{gameTime}, "ScreenSize", new float[]{w, h});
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
        boolean big = img.getWidth() > ATLAS - 8;
        Texture t = big ? texture(img, 0, 0, scale, img.getWidth(), img.getHeight()) : texture(img, 5, 3, scale, ATLAS, ATLAS);
        TEXTURES.put(g.id(), t);
        return t;
    }

    static Texture textTexture(String text, int rgb) throws Exception {
        String key = "text " + rgb + text;
        Texture known = TEXTURES.get(key);
        if (known != null) return known;
        int s = MenuPreview.SCALE;
        BufferedImage img = new BufferedImage(430 * s, 12 * s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setFont(MenuPreview.font);
        g.setColor(new Color(rgb));
        MenuPreview.drawText(g, text, 0, 0);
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
                var c = le.properties().label();
                String text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c);
                all.add(new Drawn(Math.floorDiv(b.y(), 9), List.of(new Quad(textTexture(text, c.color() == null ? 0x3B2A1A : c.color().value()), b.x(), b.y(), -1))));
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

    static void play(String clientJar, Path out, List<String> only) throws Exception {
        MenuPreview.client = new ZipFile(clientJar);
        MenuPreview.readYaml();
        try (InputStream in = Files.newInputStream(PACK.resolve("assets/coreui/font/galmuri11.ttf"))) {
            MenuPreview.font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(7.5f * MenuPreview.SCALE);
        }
        Map<String, Glyph> glyphs = new HashMap<>() {
            @Override public Glyph get(Object key) { return MenuPreview.glyph((String) key); }
            @Override public boolean containsKey(Object key) { return MenuPreview.glyph((String) key) != null; }
        };
        Source ours = folder(PACK), vanilla = zip(MenuPreview.client, ""), overlay = folder(PACK.resolve("coreui_26_3"));
        String base = "assets/minecraft/shaders/core/text";
        int program = program(define(expand(overlay.read(base + ".vsh"), ours, vanilla), "IS_GUI"),
                define(expand(overlay.read(base + ".fsh"), ours, vanilla), "IS_GUI"), "text", false);
        if (program < 0) throw new IllegalStateException("the shader does not compile");
        Files.createDirectories(out);
        var blacksmith = new MenuPreview.Blacksmith(glyphs);
        long start = 23_990;  // the clock wraps in the middle of the blow
        int s = MenuPreview.SCALE, last = Integer.getInteger("ticks", 46);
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
                for (Quad q : quads.get(tick < 6 ? 0 : tick < 38 ? 1 : 2)) draw(program, q, w, h, time);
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
