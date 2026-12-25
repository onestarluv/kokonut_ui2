package org.crebs.coreui.menu.waystone;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.StoredYaml;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Waystones of this server (Nexo furniture {@value #NEXO_ID}) and which of them each player has activated.
 * <ul>
 *   <li>A waystone is keyed by the block its furniture stands on ({@code world:x:y:z}). Its name is the placed item's
 *       anvil name, or 웨이스톤 N.</li>
 *   <li>Who may use it depends on its {@link Access}: 일반 (anyone who right-clicks it to activate it), 프라이빗
 *       (the owner and the players the owner allowed, after activating it), 마을 (members of its village, without
 *       activating; free) and 퍼블릭 (everyone, without activating; free; set by ops only).</li>
 *   <li>A usable waystone shows its runes to that player only ({@link NexoWaystones}: the furniture is sent as
 *       {@value #ACTIVE_ID}) and is listed in that player's waystone screen ({@link WaystoneMenu}).</li>
 *   <li>Its name floats over it for everyone ({@link WaystoneLabels}, bold font).</li>
 *   <li>Saved per server in {@code plugins/Kokonut_UI/}{@value #FILE} (not shared between servers).</li>
 * </ul>
 * Everything runs on the main thread except the file writes.
 */
public final class Waystones {
    public static final String NEXO_ID = "decor_waystone";
    /** What an activated waystone looks like (runes carved), for the players who activated it. */
    public static final String ACTIVE_ID = "decor_waystone_active";
    static final String FILE = "waystones.yml";
    /** False when the file is broken and could not be backed up: changes last until the restart only. */
    private static volatile boolean writable = true;

    /** Longest waystone name (characters). */
    public static final int NAME_MAX = 16;

    /** Who may use a waystone. Travelling to a 마을 or 퍼블릭 waystone is free. */
    public enum Access {
        NORMAL("일반", "누구나 우클릭으로 활성화해서 씁니다"),
        PRIVATE("프라이빗", "주인과 허용한 플레이어만 씁니다"),
        VILLAGE("마을", "같은 마을 사람은 활성화 없이 무료로 씁니다"),
        PUBLIC("퍼블릭", "모두가 활성화 없이 무료로 씁니다");

        public final String label, description;

        Access(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public boolean free() {
            return this == VILLAGE || this == PUBLIC;
        }
    }

    /**
     * One placed waystone. {@code yaw} is the furniture's facing; players arrive in front of it. {@code village} is
     * the village of a 마을 waystone (0 otherwise); {@code allowed} the players a 프라이빗 one lets in (UUID to the
     * name shown in settings).
     */
    public record Waystone(String key, String name, String world, int x, int y, int z, float yaw, @Nullable UUID owner,
                           Access access, long village, Map<UUID, String> allowed) {
        public Waystone {
            allowed = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(allowed));
        }

        public @Nullable Location block() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z);
        }

        /** Free to travel to (마을 · 퍼블릭). */
        public boolean free() {
            return access.free();
        }

        Waystone named(String newName) {
            return new Waystone(key, newName, world, x, y, z, yaw, owner, access, village, allowed);
        }

        Waystone access(Access value, long villageId) {
            return new Waystone(key, name, world, x, y, z, yaw, owner, value, value == Access.VILLAGE ? villageId : 0, allowed);
        }

        Waystone allowing(Map<UUID, String> value) {
            return new Waystone(key, name, world, x, y, z, yaw, owner, access, village, value);
        }
    }

    /** Players' village ids (0 = none or unknown); Kokonut-Core's cached membership when it is there. */
    private static java.util.function.ToLongFunction<UUID> villageOf = id -> 0L;
    /** Runs after a waystone's access changed (re-sends the furniture so runes appear or vanish). */
    private static java.util.function.Consumer<Waystone> changed = w -> { };

    public static void villages(java.util.function.ToLongFunction<UUID> lookup) {
        villageOf = lookup;
    }

    /**
     * Name of a player who is online right now (Kokonut-Core's cached nickname when it is there); null otherwise. Must
     * not touch the disk: the labels ask every second.
     */
    private static java.util.function.Function<UUID, @Nullable String> ownerName = id -> {
        org.bukkit.entity.Player online = Bukkit.getPlayer(id);
        return online == null ? null : online.getName();
    };
    /** Asks for the village name of an online player (filled in later through {@link #nameVillage}). */
    private static java.util.function.Consumer<org.bukkit.entity.Player> villageLearner = p -> { };
    /** Village id to its name, kept in the file so labels show it before Core answers. */
    private static final Map<Long, String> VILLAGE_NAMES = new HashMap<>();
    /**
     * Last name seen while the player was online, kept in the file (only for owners and allowed players) so labels
     * show the nickname while they are offline, also after a restart.
     */
    private static final Map<UUID, String> OWNER_NAMES = new HashMap<>();
    /** Account names looked up once for players with no remembered name (memory only). */
    private static final Map<UUID, String> ACCOUNT_NAMES = new HashMap<>();
    /** When to look up an account name that was not found again. */
    private static final Map<UUID, Long> ACCOUNT_RETRY = new HashMap<>();
    private static final long ACCOUNT_RETRY_MILLIS = 5 * 60_000L;

    public static void ownerNames(java.util.function.Function<UUID, @Nullable String> lookup) {
        ownerName = lookup;
    }

    /** Typed name to an online player (Kokonut-Core: nickname or account name); null when not found. */
    private static java.util.function.Function<String, org.bukkit.entity.@Nullable Player> playerFinder = name -> Bukkit.getPlayerExact(name);

    public static void playerFinder(java.util.function.Function<String, org.bukkit.entity.@Nullable Player> finder) {
        playerFinder = finder;
    }

    /** An online player by nickname or account name (see {@link #playerFinder}). */
    public static org.bukkit.entity.@Nullable Player findOnline(String name) {
        try {
            return playerFinder.apply(name);
        } catch (RuntimeException | LinkageError unavailable) {
            return Bukkit.getPlayerExact(name);
        }
    }

    public static void villageNames(java.util.function.Consumer<org.bukkit.entity.Player> learner) {
        villageLearner = learner;
    }

    /**
     * Name shown for a player: the live name while online (remembered, saved when it changed), else the remembered
     * one, else the account name looked up once. Null while unknown.
     */
    public static @Nullable String ownerName(UUID player) {
        String live;
        try {
            live = ownerName.apply(player);
        } catch (RuntimeException | LinkageError unavailable) {
            live = null;
        }
        if (live != null && !live.isBlank()) {
            if (!live.equals(OWNER_NAMES.put(player, live))) save();
            return live;
        }
        String saved = OWNER_NAMES.get(player);
        return saved != null ? saved : accountName(player);
    }

    /** {@link Bukkit#getOfflinePlayer(UUID)} may read the player's file, so once per player (retried after 5 min). */
    private static @Nullable String accountName(UUID player) {
        String known = ACCOUNT_NAMES.get(player);
        if (known != null) return known;
        long now = System.currentTimeMillis();
        Long retry = ACCOUNT_RETRY.get(player);
        if (retry != null && now < retry) return null;
        String name = Bukkit.getOfflinePlayer(player).getName();
        if (name == null || name.isBlank()) {
            ACCOUNT_RETRY.put(player, now + ACCOUNT_RETRY_MILLIS);
            return null;
        }
        ACCOUNT_RETRY.remove(player);
        ACCOUNT_NAMES.put(player, name);
        return name;
    }

    public static @Nullable String villageName(long village) {
        return VILLAGE_NAMES.get(village);
    }

    /** Remembers a village's name (from Core); saved when it changed. */
    public static void nameVillage(long village, @Nullable String name) {
        if (village == 0 || name == null || name.isBlank()) return;
        if (!name.equals(VILLAGE_NAMES.put(village, name))) save();
    }

    /** Asks Core for {@code player}'s village name (when they are in one). */
    public static void learnVillage(org.bukkit.entity.Player player) {
        try {
            villageLearner.accept(player);
        } catch (RuntimeException | LinkageError unavailable) {
            // keeps the last known name
        }
    }

    static void onChange(java.util.function.Consumer<Waystone> listener) {
        changed = listener;
    }

    public static long villageOf(UUID player) {
        try {
            return villageOf.applyAsLong(player);
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
    }

    private static final Map<String, Waystone> WAYSTONES = new LinkedHashMap<>();
    private static final Map<UUID, Set<String>> ACTIVATED = new HashMap<>();
    private static @Nullable CoreUi plugin;
    private static @Nullable ExecutorService worker;
    private static Fares fares = Fares.DEFAULT;

    /**
     * Travel fares in silver ({@code config.yml} {@code waystone}). Same world: the flat (x, z) distance between the
     * two waystones rounded up to {@code stepBlocks}, times {@code perStep}; another world: {@code otherWorld}.
     * Free on the servers in {@code freeServers} (proxy names) or when {@code free}.
     */
    public record Fares(boolean free, List<String> freeServers, int stepBlocks, long perStep, long otherWorld) {
        static final Fares DEFAULT = new Fares(false, List.of("spawn"), 100, 100, 1000);

        /** Silver from {@code from} to {@code to}; 0 when the server is free or both are the same. */
        public long between(Waystone from, Waystone to, boolean freeHere) {
            if (freeHere || free || to.free() || from.key().equals(to.key())) return 0;
            if (!from.world().equals(to.world())) return otherWorld;
            double dx = to.x() - from.x(), dz = to.z() - from.z();
            long steps = Math.max(1, (long) Math.ceil(Math.sqrt(dx * dx + dz * dz) / Math.max(1, stepBlocks)));
            return steps * perStep;
        }

        /** True on a server that is free by name ({@code null} = not known yet). */
        public boolean freeOn(@Nullable String server) {
            return free || (server != null && freeServers.stream().anyMatch(server::equalsIgnoreCase));
        }
    }

    public static Fares fares() {
        return fares;
    }

    private Waystones() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Kokonut_UI waystones");
            t.setDaemon(true);
            return t;
        });
        var c = coreUi.getConfig();
        fares = new Fares(c.getBoolean("waystone.free", false), c.getStringList("waystone.free-servers"),
                c.getInt("waystone.step-blocks", 100), c.getLong("waystone.silver-per-step", 100),
                c.getLong("waystone.other-world", 1000));
        load(coreUi);
        WaystoneLabels.enable(coreUi);
    }

    public static void disable() {
        WaystoneLabels.disable();
        ExecutorService w = worker;
        worker = null;
        if (w != null) {
            w.shutdown();
            try {
                w.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        plugin = null;
    }

    public static String key(Location at) {
        return at.getWorld().getName() + ":" + at.getBlockX() + ":" + at.getBlockY() + ":" + at.getBlockZ();
    }

    public static @Nullable Waystone get(String key) {
        return WAYSTONES.get(key);
    }

    /** Every waystone on this server. */
    public static List<Waystone> all() {
        return List.copyOf(WAYSTONES.values());
    }

    /**
     * The waystone standing at {@code at}, registered now if it is not known yet (placed while Kokonut_UI was off, or
     * the file was lost). {@code name} is used only for a new one ({@code null} = 웨이스톤 N).
     */
    public static Waystone register(Location at, float yaw, @Nullable String name, @Nullable UUID owner) {
        String key = key(at);
        Waystone known = WAYSTONES.get(key);
        if (known != null) return known;
        String shown = name == null || nameProblem(name) != null ? defaultName() : name.strip();
        Waystone w = new Waystone(key, shown, at.getWorld().getName(), at.getBlockX(), at.getBlockY(), at.getBlockZ(), yaw, owner,
                Access.NORMAL, 0, Map.of());
        WAYSTONES.put(key, w);
        save();
        WaystoneLabels.refresh(key);
        return w;
    }

    private static String defaultName() {
        Set<String> names = new HashSet<>();
        for (Waystone w : WAYSTONES.values()) names.add(w.name());
        for (int n = WAYSTONES.size() + 1; ; n++) {
            if (!names.contains("웨이스톤 " + n)) return "웨이스톤 " + n;
        }
    }

    /** Why {@code name} cannot be a waystone name, or null when it can. */
    public static @Nullable String nameProblem(String name) {
        String n = name.strip();
        if (n.isEmpty()) return "이름을 적어 주세요.";
        if (n.codePointCount(0, n.length()) > NAME_MAX) return "이름은 " + NAME_MAX + "자까지 쓸 수 있어요.";
        if (n.codePoints().anyMatch(cp -> Character.isISOControl(cp) || cp == '$' || cp == 0x20A9 || cp == 0xA7)) {
            return "쓸 수 없는 글자가 들어 있어요.";
        }
        return null;
    }

    /** Renames the waystone; false when it is gone or the name is not allowed. */
    public static boolean rename(String key, String name) {
        Waystone w = WAYSTONES.get(key);
        if (w == null || nameProblem(name) != null) return false;
        WAYSTONES.put(key, w.named(name.strip()));
        save();
        WaystoneLabels.refresh(key);
        return true;
    }

    /** Sets who may use the waystone ({@code village}: the village of a 마을 one); false when it is gone. */
    public static boolean setAccess(String key, Access access, long village) {
        Waystone w = WAYSTONES.get(key);
        if (w == null) return false;
        Waystone next = w.access(access, village);
        WAYSTONES.put(key, next);
        save();
        changed.accept(next);
        return true;
    }

    /** Lets {@code player} use a 프라이빗 waystone; false when it is gone or they already may. */
    public static boolean allow(String key, UUID player, String name) {
        Waystone w = WAYSTONES.get(key);
        if (w == null || w.allowed().containsKey(player) || player.equals(w.owner())) return false;
        Map<UUID, String> next = new LinkedHashMap<>(w.allowed());
        next.put(player, name);
        WAYSTONES.put(key, w.allowing(next));
        save();
        changed.accept(WAYSTONES.get(key));
        return true;
    }

    /** Takes {@code player} off a 프라이빗 waystone's list; false when they were not on it. */
    public static boolean disallow(String key, UUID player) {
        Waystone w = WAYSTONES.get(key);
        if (w == null || !w.allowed().containsKey(player)) return false;
        Map<UUID, String> next = new LinkedHashMap<>(w.allowed());
        next.remove(player);
        WAYSTONES.put(key, w.allowing(next));
        save();
        changed.accept(WAYSTONES.get(key));
        return true;
    }

    /** May {@code player} activate it by right-clicking (일반 anyone, 프라이빗 the owner and allowed players)? */
    public static boolean mayActivate(UUID player, Waystone w) {
        return switch (w.access()) {
            case NORMAL, PUBLIC -> true;
            case PRIVATE -> player.equals(w.owner()) || w.allowed().containsKey(player);
            case VILLAGE -> member(player, w);
        };
    }

    /** May {@code player} travel to it (and see its runes)? 마을 and 퍼블릭 need no activation. */
    public static boolean canUse(UUID player, Waystone w) {
        return switch (w.access()) {
            case NORMAL -> activated(player, w.key());
            case PRIVATE -> mayActivate(player, w) && activated(player, w.key());
            case VILLAGE -> member(player, w);
            case PUBLIC -> true;
        };
    }

    private static boolean member(UUID player, Waystone w) {
        return w.village() != 0 && villageOf(player) == w.village();
    }

    /** Why {@code w} turns {@code player} away, for a right-click that may not activate it. */
    public static String refusal(Waystone w) {
        return switch (w.access()) {
            case PRIVATE -> "주인이 허용한 사람만 쓸 수 있는 프라이빗 웨이스톤입니다.";
            case VILLAGE -> "마을 사람만 쓸 수 있는 마을 웨이스톤입니다.";
            default -> "이 웨이스톤은 쓸 수 없습니다.";
        };
    }

    /** The waystones {@code player} may travel to, by name. */
    public static List<Waystone> usable(UUID player) {
        List<Waystone> list = new ArrayList<>();
        for (Waystone w : WAYSTONES.values()) if (canUse(player, w)) list.add(w);
        list.sort(Comparator.comparing(Waystone::name).thenComparing(Waystone::key));
        return list;
    }

    /** The owner (who placed it) and ops may change a waystone's settings. */
    public static boolean canEdit(org.bukkit.entity.Player player, Waystone w) {
        return isOp(player) || player.getUniqueId().equals(w.owner());
    }

    /** Only ops may make a waystone public (or change a public one). */
    public static boolean isOp(org.bukkit.entity.Player player) {
        return player.isOp() || player.hasPermission("op.op");
    }

    /** The waystone is gone: it leaves every player's list. */
    public static void remove(String key) {
        if (WAYSTONES.remove(key) == null) return;
        for (Set<String> keys : ACTIVATED.values()) keys.remove(key);
        save();
        WaystoneLabels.refresh(key);
    }

    public static boolean activated(UUID player, String key) {
        Set<String> keys = ACTIVATED.get(player);
        return keys != null && keys.contains(key);
    }

    /** True when this activated it now (false when it already was, or the waystone is unknown). */
    public static boolean activate(UUID player, String key) {
        if (!WAYSTONES.containsKey(key)) return false;
        boolean added = ACTIVATED.computeIfAbsent(player, id -> new LinkedHashSet<>()).add(key);
        if (added) save();
        return added;
    }

    /** The player's activated waystones on this server, by name. */
    public static List<Waystone> activated(UUID player) {
        List<Waystone> list = new ArrayList<>();
        for (String key : ACTIVATED.getOrDefault(player, Set.of())) {
            Waystone w = WAYSTONES.get(key);
            if (w != null) list.add(w);
        }
        list.sort(Comparator.comparing(Waystone::name).thenComparing(Waystone::key));
        return list;
    }

    /**
     * Where a player travelling to {@code w} lands: the block in front of it (its facing first, then the other
     * sides), standing on solid ground with two free blocks; on top of it when every side is blocked. Null when its
     * world is not loaded.
     */
    public static @Nullable Location arrival(Waystone w) {
        Location base = w.block();
        if (base == null) return null;
        BlockFace front = facing(w.yaw());
        List<BlockFace> order = List.of(front, rotate(front), rotate(rotate(rotate(front))), front.getOppositeFace());
        Block stone = base.getBlock();
        for (BlockFace face : order) {
            Block feet = stone.getRelative(face);
            for (int dy : new int[]{0, 1, -1}) {
                Block at = feet.getRelative(0, dy, 0);
                if (standable(at)) return stand(at, face);
            }
        }
        return stand(stone.getRelative(0, 2, 0), front);
    }

    private static boolean standable(Block feet) {
        return feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
                && feet.getType() != Material.LAVA && feet.getType() != Material.WATER
                && feet.getRelative(BlockFace.DOWN).getType().isSolid();
    }

    /** Standing in the middle of {@code feet}, looking at the waystone (away from {@code face}). */
    private static Location stand(Block feet, BlockFace face) {
        Location at = feet.getLocation().add(0.5, 0, 0.5);
        at.setDirection(face.getOppositeFace().getDirection());
        return at;
    }

    /**
     * The side tried first for arriving (the model's -z side under the furniture's yaw). The waystone looks the same
     * from all four sides, so this only decides which free side wins.
     */
    static BlockFace facing(float yaw) {
        int quarter = Math.floorMod(Math.round(yaw / 90f), 4);
        return switch (quarter) {
            case 0 -> BlockFace.NORTH;
            case 1 -> BlockFace.EAST;
            case 2 -> BlockFace.SOUTH;
            default -> BlockFace.WEST;
        };
    }

    private static BlockFace rotate(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    // ---- file -----------------------------------------------------------------------------------

    private static void save() {
        CoreUi coreUi = plugin;
        ExecutorService w = worker;
        if (coreUi == null || w == null) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("웨이스톤과 플레이어별 활성화 목록 (Kokonut_UI 가 관리, 서버가 꺼져 있을 때만 고칠 것)"));
        Set<UUID> named = new HashSet<>();
        for (Waystone s : WAYSTONES.values()) {
            if (s.owner() != null) named.add(s.owner());
            named.addAll(s.allowed().keySet());
            ConfigurationSection c = yaml.createSection("waystones." + s.key().replace(':', '|'));
            c.set("name", s.name());
            c.set("world", s.world());
            c.set("x", s.x());
            c.set("y", s.y());
            c.set("z", s.z());
            c.set("yaw", (double) s.yaw());
            if (s.owner() != null) c.set("owner", s.owner().toString());
            if (s.access() != Access.NORMAL) c.set("access", s.access().name());
            if (s.village() != 0) c.set("village", s.village());
            for (Map.Entry<UUID, String> a : s.allowed().entrySet()) c.set("allowed." + a.getKey(), a.getValue());
        }
        for (Map.Entry<Long, String> v : VILLAGE_NAMES.entrySet()) yaml.set("village-names." + v.getKey(), v.getValue());
        for (Map.Entry<UUID, String> o : OWNER_NAMES.entrySet()) {
            if (named.contains(o.getKey())) yaml.set("owner-names." + o.getKey(), o.getValue());
        }
        for (Map.Entry<UUID, Set<String>> e : ACTIVATED.entrySet()) {
            if (!e.getValue().isEmpty()) yaml.set("activated." + e.getKey(), new ArrayList<>(e.getValue()));
        }
        String text = yaml.saveToString();
        w.execute(() -> write(coreUi, text));
    }

    private static void write(CoreUi coreUi, String text) {
        if (!writable) return;
        Path file = coreUi.getDataFolder().toPath().resolve(FILE);
        Path temp = file.resolveSibling(FILE + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            coreUi.getLogger().log(Level.SEVERE, "Could not save " + FILE, failure);
        }
    }

    private static void load(CoreUi coreUi) {
        WAYSTONES.clear();
        ACTIVATED.clear();
        VILLAGE_NAMES.clear();
        OWNER_NAMES.clear();
        ACCOUNT_NAMES.clear();
        ACCOUNT_RETRY.clear();
        Path file = coreUi.getDataFolder().toPath().resolve(FILE);
        if (!Files.exists(file)) {
            writable = true;
            return;
        }
        StoredYaml stored = StoredYaml.read(file, coreUi.getLogger());
        writable = stored.writable();
        YamlConfiguration yaml = stored.yaml();
        boolean broken = false;
        ConfigurationSection stones = yaml.getConfigurationSection("waystones");
        if (stones != null) {
            for (String id : stones.getKeys(false)) {
                ConfigurationSection c = stones.getConfigurationSection(id);
                if (c == null) continue;
                UUID owner = null;
                try {
                    if (c.getString("owner") != null) owner = UUID.fromString(c.getString("owner"));
                } catch (IllegalArgumentException bad) {
                    coreUi.getLogger().severe(FILE + ": waystone " + id + " has a broken owner " + c.getString("owner") + "; it has no owner now");
                    broken = true;
                }
                Access access;
                try {
                    // "public: true" was the only setting before the access modes.
                    access = Access.valueOf(c.getString("access", c.getBoolean("public", false) ? "PUBLIC" : "NORMAL"));
                } catch (IllegalArgumentException bad) {
                    access = Access.NORMAL;
                }
                Map<UUID, String> allowed = new LinkedHashMap<>();
                ConfigurationSection a = c.getConfigurationSection("allowed");
                if (a != null) {
                    for (String player : a.getKeys(false)) {
                        try {
                            allowed.put(UUID.fromString(player), a.getString(player, "?"));
                        } catch (IllegalArgumentException bad) {
                            coreUi.getLogger().warning(FILE + ": skipped allowed player " + player + " of " + id);
                        }
                    }
                }
                Waystone w = new Waystone(id.replace('|', ':'), c.getString("name", "웨이스톤"), c.getString("world", ""),
                        c.getInt("x"), c.getInt("y"), c.getInt("z"), (float) c.getDouble("yaw"),
                        owner, access, c.getLong("village", 0), allowed);
                WAYSTONES.put(w.key(), w);
            }
        }
        ConfigurationSection villages = yaml.getConfigurationSection("village-names");
        if (villages != null) {
            for (String id : villages.getKeys(false)) {
                try {
                    VILLAGE_NAMES.put(Long.parseLong(id), villages.getString(id, ""));
                } catch (NumberFormatException bad) {
                    coreUi.getLogger().warning(FILE + ": skipped village name " + id);
                }
            }
        }
        ConfigurationSection owners = yaml.getConfigurationSection("owner-names");
        if (owners != null) {
            for (String id : owners.getKeys(false)) {
                String name = owners.getString(id);
                if (name == null || name.isBlank()) continue;
                try {
                    OWNER_NAMES.put(UUID.fromString(id), name);
                } catch (IllegalArgumentException bad) {
                    coreUi.getLogger().warning(FILE + ": skipped owner name " + id);
                }
            }
        }
        ConfigurationSection players = yaml.getConfigurationSection("activated");
        if (players != null) {
            for (String id : players.getKeys(false)) {
                try {
                    ACTIVATED.put(UUID.fromString(id), new LinkedHashSet<>(players.getStringList(id)));
                } catch (IllegalArgumentException bad) {
                    coreUi.getLogger().warning(FILE + ": skipped activations of " + id);
                }
            }
        }
        if (broken) writable = StoredYaml.backup(file, coreUi.getLogger()); // the next save drops the broken owner
        coreUi.getLogger().info("Waystones: " + WAYSTONES.size() + " on this server");
    }
}
