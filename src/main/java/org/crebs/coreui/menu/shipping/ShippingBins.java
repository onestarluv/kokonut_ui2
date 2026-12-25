package org.crebs.coreui.menu.shipping;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.Messages;
import org.crebs.coreui.StoredYaml;
import org.crebs.coreui.menu.kokonut.VisualEffects;
import org.crebs.coreui.menu.shop.SellPrices;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.jspecify.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Stardew Valley style shipping bins on the Nexo block {@value #NEXO_ID}: whatever goes in sells by itself at the
 * next sale time and the money goes to whoever put it in. Sales happen on the clock every {@link #intervalMillis}
 * (default 5 minutes, {@code shipping-bin.interval-seconds}): 6:00, 6:05, 6:10 … 6:55, so a stack put in at 6:03
 * sells at 6:05 together with everything else waiting ({@link #nextSale}). Anyone can use any bin; only the last stack a player put into a bin can be taken back before it sells.
 * <ul>
 *   <li>Prices: the base sell price from {@code shops.yml} ({@link SellPrices}).
 *       Fixed when the stack goes in.</li>
 *   <li>Storage: {@code plugins/Kokonut_UI/shipping-bins.yml} on this server (bins are blocks of this server). Every
 *       change is written by one worker thread; a sale is written before it is paid, so a crash never pays twice.
 *       A normal stop puts the stacks of a sale that were not paid yet back into the file ({@link OpenSales}).</li>
 *   <li>Over every bin with something waiting floats a text display: the time left until the next sale
 *       ({@code 4:12}, updated every second), then the waiting total ({@code $23,321}; gold
 *       {@code ₩5} and kokonut on their own lines, all white). It is not saved with the chunk and is spawned again while the chunk is
 *       loaded.</li>
 * </ul>
 * Everything here runs on the main thread except the file writes and the payouts.
 */
public final class ShippingBins {
    public static final String NEXO_ID = "sell_box";
    private static final String FILE = "shipping-bins.yml";
    /** A failed payout is tried again this much later. */
    private static final long RETRY_MILLIS = 60_000;
    /** Every line over the bin is white: a coloured "$" or "₩" would read like another currency. */
    private static final TextColor DISPLAY_TEXT = TextColor.color(0xFFFFFF);

    /** Pays one player what their sold stacks made; runs on the worker thread (Kokonut-Core currency API). */
    public interface Payout {
        void pay(UUID owner, ShippingTotals totals, String reason) throws Exception;
    }

    private static final Map<Long, ShippingEntry> ENTRIES = new LinkedHashMap<>();
    /** owner + bin → the id of the last stack that owner put in that bin (the one that can be taken back). */
    private static final Map<String, Long> LAST = new HashMap<>();
    /** Stacks being sold right now (no longer in {@link #ENTRIES}). */
    private static final OpenSales SELLING = new OpenSales();
    private static final Map<String, UUID> DISPLAYS = new HashMap<>();
    private static final Map<String, Component> SHOWN = new HashMap<>();

    private static @Nullable CoreUi plugin;
    private static @Nullable Payout payout;
    private static Predicate<Block> isBin = block -> true;
    private static @Nullable ExecutorService worker;
    private static @Nullable BukkitTask task;
    private static long nextId = 1;
    private static long intervalMillis = 300_000;
    /** Main thread: number of the newest snapshot. {@link #WRITE_LOCK}: number of the newest one in the file. */
    private static long snapshots, written;
    private static final Object WRITE_LOCK = new Object();
    /** False when the file is broken and could not be backed up: nothing goes in, sells or comes out then. */
    private static volatile boolean writable = true;

    private ShippingBins() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        // "delay-seconds" was the old key (a delay after putting in); it is read as the interval when the new one is missing.
        long seconds = coreUi.getConfig().getLong("shipping-bin.interval-seconds",
                coreUi.getConfig().getLong("shipping-bin.delay-seconds", 300));
        intervalMillis = Math.max(1, seconds) * 1000L;
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Kokonut_UI shipping bins");
            t.setDaemon(true);
            return t;
        });
        load(coreUi);
        task = Bukkit.getScheduler().runTaskTimer(coreUi, ShippingBins::tick, 20L, 20L);
    }

    public static void disable() {
        if (task != null) task.cancel();
        task = null;
        for (UUID id : DISPLAYS.values()) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) e.remove();
        }
        DISPLAYS.clear();
        SHOWN.clear();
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
        OpenSales.Left left = SELLING.close();
        for (ShippingEntry e : left.unpaid()) ENTRIES.put(e.id(), e);
        if (plugin != null) {
            if (!left.unknown().isEmpty()) plugin.getLogger().severe("The server stopped while these shipping bin stacks were being paid. "
                    + "They are not kept, check the owner's currency log: " + left.unknown());
            write(plugin, snapshot());
        }
        ENTRIES.clear();
        LAST.clear();
        payout = null;
        isBin = block -> true;
    }

    /** Set by the Kokonut-Core hook; without it bins do not open and nothing sells (stacks keep waiting). */
    public static void payout(@Nullable Payout value) {
        payout = value;
    }

    public static boolean canPay() {
        return payout != null;
    }

    /** Whether changes can be saved (see {@link StoredYaml}). */
    public static boolean canSave() {
        return writable;
    }

    /** Set by the Nexo hook: whether a block is still a {@value #NEXO_ID} (no display and no putting in otherwise). */
    public static void binCheck(Predicate<Block> value) {
        isBin = value;
    }

    /** Time between two sales (5 minutes by default). */
    public static long intervalMillis() {
        return intervalMillis;
    }

    /**
     * The first sale time strictly after {@code now}: the next multiple of {@code interval} since the epoch. With
     * 5 minutes that is the next :00, :05, :10 … of the hour (Korea is a whole number of hours from UTC), and a
     * stack put in exactly on a sale time waits for the next one.
     */
    static long nextSale(long now, long interval) {
        return (Math.floorDiv(now, interval) + 1) * interval;
    }

    /** The next sale time from now. */
    public static long nextSale() {
        return nextSale(System.currentTimeMillis(), intervalMillis);
    }

    public static String key(Block block) {
        return block.getWorld().getName() + ";" + block.getX() + ";" + block.getY() + ";" + block.getZ();
    }

    static @Nullable Block block(String bin) {
        String[] p = bin.split(";");
        if (p.length != 4) return null;
        World world = Bukkit.getWorld(p[0]);
        if (world == null) return null;
        try {
            return world.getBlockAt(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        } catch (NumberFormatException bad) {
            return null;
        }
    }

    /** What {@code stack} sells for here, or null when no sell shop takes it. */
    public static SellPrices.@Nullable Price price(ItemStack stack) {
        return SellPrices.find(stack);
    }

    /**
     * Puts {@code stack} (all of it) into the bin. False when it has no sell price; the caller keeps the item then.
     * The caller removes the item from where it was only when this returns true.
     */
    public static boolean ship(Player player, String bin, ItemStack stack) {
        SellPrices.Price price = price(stack);
        if (price == null || stack.getAmount() < 1) return false;
        Currency currency = price.product().currency();
        double total = ShippingEntry.round(currency, price.product().price() * stack.getAmount());
        long now = System.currentTimeMillis();
        ShippingEntry entry = new ShippingEntry(nextId++, bin, player.getUniqueId(),
                Base64.getEncoder().encodeToString(stack.serializeAsBytes()), name(stack, price.product().name()),
                stack.getAmount(), currency, total, now, nextSale(now, intervalMillis));
        ENTRIES.put(entry.id(), entry);
        LAST.put(lastKey(player.getUniqueId(), bin), entry.id());
        save();
        refreshDisplay(bin);
        return true;
    }

    /** The stack {@code owner} can still take back from {@code bin}, or null. */
    public static @Nullable ShippingEntry last(UUID owner, String bin) {
        Long id = LAST.get(lastKey(owner, bin));
        return id == null ? null : ENTRIES.get(id);
    }

    /** Takes the last stack back out of the bin; null when there is nothing to take back. */
    public static @Nullable ItemStack takeBack(Player player, String bin) {
        Long id = LAST.remove(lastKey(player.getUniqueId(), bin));
        ShippingEntry entry = id == null ? null : ENTRIES.remove(id);
        if (entry == null) return null;
        save();
        refreshDisplay(bin);
        return item(entry);
    }

    /**
     * The bin block is being broken: every stack still waiting in it (whoever put it in) is dropped where the bin
     * was instead of selling. Returns how many stacks came out.
     */
    public static int spill(Block block) {
        if (!writable) return 0; // they stay in the file; dropping them too would double them
        String bin = key(block);
        List<ShippingEntry> out = waiting(bin);
        if (out.isEmpty()) return 0;
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        for (ShippingEntry e : out) {
            ENTRIES.remove(e.id());
            try {
                block.getWorld().dropItemNaturally(at, item(e));
            } catch (RuntimeException broken) {
                if (plugin != null) plugin.getLogger().log(Level.SEVERE, "Could not drop a shipping bin stack " + e, broken);
            }
        }
        LAST.values().removeIf(id -> !ENTRIES.containsKey(id));
        save();
        refreshDisplay(bin);
        return out.size();
    }

    /** Whether the bin block at {@code bin} is still there (always true without the Nexo hook). */
    static boolean exists(String bin) {
        Block block = block(bin);
        return block != null && isBin.test(block);
    }

    public static ItemStack item(ShippingEntry entry) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(entry.item()));
    }

    /** Waiting stacks in {@code bin}, oldest first. */
    public static List<ShippingEntry> waiting(String bin) {
        List<ShippingEntry> list = new ArrayList<>();
        for (ShippingEntry e : ENTRIES.values()) if (e.bin().equals(bin)) list.add(e);
        return list;
    }

    private static String lastKey(UUID owner, String bin) {
        return owner + "|" + bin;
    }

    /** The item's own name when it has one (Nexo items, fish), else the Korean name from shops.yml. */
    private static String name(ItemStack stack, String fallback) {
        Component name = stack.effectiveName();
        if (name instanceof TranslatableComponent) return fallback;
        String plain = PlainTextComponentSerializer.plainText().serialize(name).strip();
        return plain.isEmpty() ? fallback : plain;
    }

    // ---- selling ----------------------------------------------------------------------------------------------

    private static void tick() {
        long now = System.currentTimeMillis();
        if (payout != null && writable) sellDue(now);
        Set<String> bins = new HashSet<>(DISPLAYS.keySet());
        for (ShippingEntry e : ENTRIES.values()) bins.add(e.bin());
        for (String bin : bins) refreshDisplay(bin);
    }

    private static void sellDue(long now) {
        Payout pay = payout;
        CoreUi coreUi = plugin;
        ExecutorService w = worker;
        if (pay == null || coreUi == null || w == null) return;
        Map<UUID, List<ShippingEntry>> sold = new LinkedHashMap<>();
        var it = ENTRIES.values().iterator();
        while (it.hasNext()) {
            ShippingEntry e = it.next();
            if (!e.due(now)) continue;
            it.remove();
            sold.computeIfAbsent(e.owner(), k -> new ArrayList<>()).add(e);
        }
        if (sold.isEmpty()) return;
        LAST.values().removeIf(id -> !ENTRIES.containsKey(id));
        for (List<ShippingEntry> entries : sold.values()) SELLING.open(entries);
        Snapshot after = snapshot();
        w.execute(() -> {
            write(coreUi, after); // written before paying: a crash in between loses a sale but never pays twice
            for (Map.Entry<UUID, List<ShippingEntry>> sale : sold.entrySet()) {
                // One payout per currency, so a failure retries only what was not paid.
                Map<Currency, List<ShippingEntry>> byCurrency = new LinkedHashMap<>();
                for (ShippingEntry e : sale.getValue()) byCurrency.computeIfAbsent(e.currency(), k -> new ArrayList<>()).add(e);
                List<ShippingEntry> paid = new ArrayList<>(), failed = new ArrayList<>();
                for (List<ShippingEntry> part : byCurrency.values()) {
                    if (!SELLING.paying(part)) continue; // the server stopped and kept these stacks for the next start
                    try {
                        pay.pay(sale.getKey(), ShippingTotals.of(part), "판매 상자 · " + summary(part));
                        SELLING.paid(part);
                        paid.addAll(part);
                    } catch (Throwable failure) {
                        SELLING.failed(part);
                        failed.addAll(part);
                        coreUi.getLogger().log(Level.SEVERE, "Shipping bin payout failed for " + sale.getKey() + "; trying again later", failure);
                    }
                }
                Runnable report = () -> {
                    if (!paid.isEmpty()) tellSold(sale.getKey(), paid, ShippingTotals.of(paid));
                    if (!failed.isEmpty()) retry(SELLING.takeBack(failed));
                };
                if (coreUi.isEnabled()) Bukkit.getScheduler().runTask(coreUi, report);
            }
        });
    }

    private static void retry(List<ShippingEntry> entries) {
        long at = System.currentTimeMillis() + RETRY_MILLIS;
        for (ShippingEntry e : entries) {
            ENTRIES.put(e.id(), new ShippingEntry(e.id(), e.bin(), e.owner(), e.item(), e.name(), e.amount(),
                    e.currency(), e.total(), e.shippedAt(), at));
        }
        save();
    }

    private static void tellSold(UUID owner, List<ShippingEntry> entries, ShippingTotals totals) {
        Player player = Bukkit.getPlayer(owner);
        if (player == null) return;
        Messages.send(player, Component.text("판매 상자에서 " + summary(entries) + "이(가) 팔렸습니다. (+")
                .append(ShippingTotals.coins(totals.text(), null)).append(Component.text(")")));
        player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.6f, 1.4f);
    }

    /** "양파 64개", or "양파 64개 외 2건" for several stacks. */
    static String summary(List<ShippingEntry> entries) {
        ShippingEntry first = entries.getFirst();
        String head = first.name() + " " + first.amount() + "개";
        return entries.size() == 1 ? head : head + " 외 " + (entries.size() - 1) + "건";
    }

    // ---- display over the bin -------------------------------------------------------------------------------

    private static void refreshDisplay(String bin) {
        Block block = block(bin);
        UUID id = DISPLAYS.get(bin);
        Entity existing = id == null ? null : Bukkit.getEntity(id);
        TextDisplay display = existing instanceof TextDisplay td && td.isValid() ? td : null;
        if (display == null && id != null) {
            DISPLAYS.remove(bin);
            SHOWN.remove(bin);
        }
        boolean loaded = block != null && block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
        List<ShippingEntry> waiting = waiting(bin);
        if (!loaded || waiting.isEmpty() || !isBin.test(block)) {
            if (display != null) display.remove();
            DISPLAYS.remove(bin);
            SHOWN.remove(bin);
            return;
        }
        long next = Long.MAX_VALUE;
        for (ShippingEntry e : waiting) next = Math.min(next, e.sellAt());
        Component text = displayText(next - System.currentTimeMillis(), ShippingTotals.of(waiting));
        if (display == null) {
            Location at = block.getLocation().add(0.5, 1.3, 0.5);
            display = block.getWorld().spawn(at, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.75f), new Quaternionf()));
                d.setBillboard(Display.Billboard.CENTER);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setShadowed(true);
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setViewRange(0.5f); // 0.5 x 64 = 32 blocks
                d.text(text);
                d.setVisibleByDefault(false); // 작업 블록 시각 효과 "판매 상자"를 켠 사람에게만 (아래 showTo)
            });
            DISPLAYS.put(bin, display.getUniqueId());
            SHOWN.put(bin, text);
        } else if (!text.equals(SHOWN.get(bin))) {
            display.text(text);
            SHOWN.put(bin, text);
        }
        if (plugin != null) VisualEffects.showTo(plugin, display, VisualEffects.SHIPPING_BIN);
    }

    /** Over the bin, top to bottom: time left until the next sale ("4:12"), silver ("$23,321"), gold ("₩5"). */
    static Component displayText(long leftMillis, ShippingTotals totals) {
        List<String> lines = new ArrayList<>();
        lines.add(ShippingMenu.clock(leftMillis));
        lines.addAll(totals.displayLines());
        Component text = Component.empty();
        boolean first = true;
        for (String line : lines) {
            if (!first) text = text.append(Component.newline());
            text = text.append(Component.text(line, DISPLAY_TEXT));
            first = false;
        }
        return text;
    }

    // ---- storage ----------------------------------------------------------------------------------------------

    /** The stacks waiting right now. An older snapshot never replaces a newer one in the file. */
    private record Snapshot(long number, List<Map<String, Object>> entries) {}

    private static Snapshot snapshot() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ShippingEntry e : ENTRIES.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("bin", e.bin());
            m.put("owner", e.owner().toString());
            m.put("name", e.name());
            m.put("amount", e.amount());
            m.put("currency", e.currency().name());
            m.put("total", e.total());
            m.put("shipped", e.shippedAt());
            m.put("sell", e.sellAt());
            m.put("item", e.item());
            list.add(m);
        }
        return new Snapshot(++snapshots, list);
    }

    private static void save() {
        CoreUi coreUi = plugin;
        ExecutorService w = worker;
        if (coreUi == null || w == null) return;
        Snapshot data = snapshot();
        w.execute(() -> write(coreUi, data));
    }

    private static void write(CoreUi coreUi, Snapshot data) {
        if (!writable) return;
        synchronized (WRITE_LOCK) {
            if (data.number() < written) return; // a late worker write after disable() wrote the final state
            written = data.number();
            writeFile(coreUi, data.entries());
        }
    }

    private static void writeFile(CoreUi coreUi, List<Map<String, Object>> data) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("판매 상자에 들어 있는 아이템 (Kokonut_UI 가 관리, 서버가 꺼져 있을 때만 고칠 것)"));
        yaml.set("entries", data);
        Path file = coreUi.getDataFolder().toPath().resolve(FILE);
        Path temp = file.resolveSibling(FILE + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            coreUi.getLogger().log(Level.SEVERE, "Could not save " + FILE, failure);
        }
    }

    private static void load(CoreUi coreUi) {
        ENTRIES.clear();
        LAST.clear();
        nextId = 1;
        Path file = coreUi.getDataFolder().toPath().resolve(FILE);
        StoredYaml stored = StoredYaml.read(file, coreUi.getLogger());
        writable = stored.writable();
        YamlConfiguration yaml = stored.yaml();
        boolean broken = false;
        for (Map<?, ?> raw : yaml.getMapList("entries")) {
            try {
                ConfigurationSection s = new YamlConfiguration().createSection("e", raw);
                ShippingEntry e = new ShippingEntry(s.getLong("id"), s.getString("bin", ""),
                        UUID.fromString(s.getString("owner", "")), s.getString("item", ""), s.getString("name", "?"),
                        s.getInt("amount"), Currency.valueOf(s.getString("currency", "SILVER")), s.getDouble("total"),
                        s.getLong("shipped"), s.getLong("sell"));
                ENTRIES.put(e.id(), e);
                nextId = Math.max(nextId, e.id() + 1);
            } catch (RuntimeException bad) {
                coreUi.getLogger().log(Level.SEVERE, FILE + ": skipped a broken entry " + raw, bad);
                broken = true;
            }
        }
        if (broken) writable = StoredYaml.backup(file, coreUi.getLogger()); // the next write drops the broken entries
        if (!ENTRIES.isEmpty()) coreUi.getLogger().info("Shipping bins: " + ENTRIES.size() + " stacks waiting to sell");
    }
}
