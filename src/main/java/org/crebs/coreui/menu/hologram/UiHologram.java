package org.crebs.coreui.menu.hologram;

import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.hologram.HologramPanels.Spot;
import org.crebs.coreui.menu.kokonut.PlayerSettings;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 메뉴(CoreUi 다이얼로그)나 바닐라 창(상자·제작대 …)을 쓰는 사람 앞에 떠서 주변 사람에게만 보이는 작은 판.
 * 누른 자리는 오른손으로 짚고({@link HologramHand}) 하얗게 반짝인다. 설정은 {@code config.yml ui-hologram}.
 * <ul>
 *   <li>바닐라 창은 닫는 즉시 사라진다. 다이얼로그를 ESC 로 닫으면 서버가 모르므로, 화면이 열려 있으면 할 수 없는 일
 *       (이동 키, 시선 돌리기, 손 휘두르기, 핫바 바꾸기 …)을 하는 순간 사라진다.</li>
 *   <li>E 키 인벤토리는 서버에 신호가 오지 않아 뜨지 않는다.</li>
 *   <li>탈것·활공·수영·공중·웅크리기, 다른 모델 동작(연주·감정표현) 중에는 판만 뜨고 손 모션은 없다.</li>
 * </ul>
 */
public final class UiHologram implements Listener {
    /** 여는 클릭의 손 휘두르기나 누르고 있던 이동 키가 뒤늦게 오는 동안(틱)은 닫힌 것으로 보지 않는다. */
    private static final int GRACE = 10;
    /** 잠깐 열었다 닫을 때 몸 모델이 깜빡이지 않게 이만큼 뒤에 손을 든다. */
    private static final int HAND_DELAY = 5;
    /** 짚기 시작해서 닿을 때까지, 손을 떼고 판을 바꿀 때까지, 반짝임이 끝날 때까지(틱). */
    private static final int TOUCH = 3, RELEASE = 6, FLASH = 7;
    private static final float WIDTH = HandPose.PANEL_W / HandPose.PIXELS, HEIGHT = HandPose.PANEL_H / HandPose.PIXELS;
    private static final Spot READY = new Spot(38, 22, 0, 0);

    private static @Nullable UiHologram instance;

    private static final class View {
        final Player player;
        final ItemDisplay panel;
        String kind;
        /** 다이얼로그면 true, 바닐라 창이면 false. */
        volatile boolean dialog;
        int age, shownAt, pokedAt = -100, closedAt = -1;
        float yaw, pitch;
        Location at;
        Spot spot = READY;
        boolean flash;
        @Nullable String next;
        @Nullable ItemDisplay cell;
        @Nullable HologramHand hand;
        boolean handTried;
        final Vector3f reach = HandPose.rest();

        View(Player player, ItemDisplay panel, String kind, boolean dialog) {
            this.player = player;
            this.panel = panel;
            this.kind = kind;
            this.dialog = dialog;
            at = player.getLocation();
            yaw = at.getYaw();
            pitch = at.getPitch();
        }
    }

    private final CoreUi plugin;
    private final boolean hands;
    private final float range;
    private final Map<UUID, View> views = new HashMap<>();

    private UiHologram(CoreUi plugin) {
        this.plugin = plugin;
        hands = plugin.getConfig().getBoolean("ui-hologram.hand", true)
                && plugin.getServer().getPluginManager().isPluginEnabled(HologramHand.PLUGIN);
        range = (float) Math.clamp(plugin.getConfig().getDouble("ui-hologram.view-blocks", 24), 4, 64) / 64;
    }

    public static void enable(CoreUi plugin) {
        if (!plugin.getConfig().getBoolean("ui-hologram.enabled", true)) return;
        instance = new UiHologram(plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, instance::tick, 1, 1);
    }

    public static void disable() {
        if (instance != null) for (View view : new ArrayList<>(instance.views.values())) instance.remove(view);
        instance = null;
    }

    /** CoreUi 메뉴를 그릴 때마다 부른다. */
    public static void menu(Player player, String menuId) {
        if (instance == null) return;
        if (HologramPanels.shown(menuId)) instance.show(player, HologramPanels.ofMenu(menuId), true);
        else menuClosed(player);  // 앞서 열었던 메뉴의 판이 남아 있으면 접는다
    }

    /** CoreUi 메뉴에서 누른 곳. {@code slot} 은 판의 자리 이름, 없으면 화면 안의 위치(0~1)를 짚는다. */
    public static void menuClick(Player player, String menuId, @Nullable String slot, float x, float y) {
        if (instance == null) return;
        View view = instance.views.get(player.getUniqueId());
        if (view == null || !view.dialog || view.closedAt >= 0) return;
        String kind = HologramPanels.ofMenu(menuId);
        if (slot == null) instance.poke(view, HologramPanels.scaled(x, y), true);
        else {
            Spot spot = HologramPanels.spot(kind, slot);
            // 판에 그려지지 않은 버튼: 엉뚱한 아이콘이 반짝이지 않게 짚기만 한다
            instance.poke(view, spot == null ? HologramPanels.BELOW : spot, spot != null);
        }
    }

    /** 메뉴가 닫혔다 (서버가 아는 경우). */
    public static void menuClosed(Player player) {
        if (instance == null) return;
        View view = instance.views.get(player.getUniqueId());
        if (view != null && view.dialog) instance.fold(view);
    }

    /** 같은 플레이어에게 다른 모델 동작을 틀기 직전에 부른다. */
    public static void releaseHand(Player player) {
        if (instance == null) return;
        View view = instance.views.get(player.getUniqueId());
        if (view == null) return;
        view.handTried = true;
        instance.dropHand(view);
    }

    private void show(Player player, String kind, boolean dialog) {
        View view = views.get(player.getUniqueId());
        if (hidden(player)) {
            if (view != null) remove(view);
            return;
        }
        if (view != null && view.closedAt >= 0) {
            remove(view);
            view = null;
        }
        if (view != null) {
            view.dialog = dialog;
            spare(view);
            view.shownAt = view.age;
            view.yaw = player.getYaw();
            view.pitch = player.getPitch();
            // 짚는 중이면 손이 닿은 뒤에 판을 바꾼다
            view.next = kind.equals(view.kind) ? null : kind;
            return;
        }
        ItemDisplay panel = display(player, "ui_hologram/" + kind, transform(player.getYaw(), HandPose.point(32, 22, 0), WIDTH * .04f, HEIGHT * .04f, 1));
        view = new View(player, panel, kind, dialog);
        views.put(player.getUniqueId(), view);
        spare(view);
    }

    /** 저사양 모드로 이 모습을 숨긴 사람인지 (메뉴와 상자·제작대 창은 따로). 모델 스레드에서도 부른다. */
    private static boolean spared(UUID viewer, View view) {
        return PlayerSettings.reduced(viewer, view.dialog ? Setting.LOW_MENU : Setting.LOW_CHEST);
    }

    /** 숨긴 사람에게는 판과 반짝임을 보내지 않는다. 손은 {@link HologramHand} 가 처음 보낼 때 거른다. */
    private void spare(View view) {
        for (Player viewer : view.panel.getWorld().getPlayers()) {
            if (viewer.equals(view.player)) continue;
            boolean show = !spared(viewer.getUniqueId(), view);
            see(viewer, view.panel, show);
            if (view.cell != null) see(viewer, view.cell, show);
        }
    }

    private void see(Player viewer, ItemDisplay display, boolean show) {
        if (viewer.canSee(display) == show) return;
        if (show) viewer.showEntity(plugin, display);
        else viewer.hideEntity(plugin, display);
    }

    private static boolean hidden(Player player) {
        return player.getGameMode() == GameMode.SPECTATOR || player.isDead() || player.isInvisible()
                || player.hasPotionEffect(PotionEffectType.INVISIBILITY)
                || player.getMetadata("vanished").stream().anyMatch(value -> value.asBoolean());
    }

    private void tick() {
        if (views.isEmpty()) return;
        for (View view : new ArrayList<>(views.values())) {
            view.age++;
            Player player = view.player;
            Location now = player.getLocation();
            if (!player.isOnline() || hidden(player) || !view.panel.isValid() || now.getWorld() != view.at.getWorld()
                    || now.distanceSquared(view.at) > 16) {
                remove(view);
                continue;
            }
            if (view.closedAt >= 0) {
                closing(view, now);
                continue;
            }
            if (view.dialog && view.age - view.shownAt >= GRACE && leftDialog(view)) {
                dropHand(view);
                fold(view);
                continue;
            }
            if (view.age % 20 == 0) spare(view);  // 그사이 들어왔거나 설정을 바꾼 사람
            follow(view, now);
            if (view.age == 2) move(view.panel, transform(view.yaw, HandPose.point(32, 22, 0), WIDTH, HEIGHT * .04f, 1), 3);
            if (view.age == 5) move(view.panel, full(view), 4);
            if (view.next != null && view.age - view.pokedAt >= RELEASE) {
                view.kind = view.next;
                view.next = null;
                view.panel.setItemStack(item("ui_hologram/" + view.kind));
            }
            hand(view);
            int poke = view.age - view.pokedAt;
            if (poke == TOUCH && view.flash) flash(view);
            if (poke == FLASH) dropCell(view);
        }
    }

    /** 화면이 열려 있으면 클라이언트가 보낼 수 없는 것이 왔다 = ESC 로 닫았다. */
    private static boolean leftDialog(View view) {
        Player player = view.player;
        Input input = player.getCurrentInput();
        if (input.isForward() || input.isBackward() || input.isLeft() || input.isRight() || input.isJump() || input.isSneak()) return true;
        // 탈것은 탄 사람의 시선도 돌린다
        return !player.isInsideVehicle() && (turned(player.getYaw(), view.yaw) || turned(player.getPitch(), view.pitch));
    }

    static boolean turned(float a, float b) { return Math.abs(Location.normalizeYaw(a - b)) > .05f; }

    private void follow(View view, Location now) {
        if (view.player.isInsideVehicle() && turned(now.getYaw(), view.yaw) || !view.dialog && turned(now.getYaw(), view.yaw)) {
            view.yaw = now.getYaw();
            view.pitch = now.getPitch();
            if (view.age > 5) move(view.panel, full(view), 2);
        }
        if (now.distanceSquared(view.at) < 1e-4) return;
        view.at = now;
        view.panel.teleport(base(now));
        if (view.cell != null) view.cell.teleport(base(now));
    }

    private void hand(View view) {
        if (!hands) return;
        boolean able = able(view.player);
        if (view.hand != null) {
            if (!able || view.hand.broken()) {
                dropHand(view);
                view.handTried = true;
                return;
            }
            int poke = view.age - view.pokedAt;
            boolean pressing = poke >= 0 && poke <= TOUCH + 1;
            // 기다리는 동안에는 손이 조금씩 흔들린다
            float sway = (float) Math.sin(view.age / 11.0) * 1.2f;
            var goal = pressing ? HandPose.touch(view.spot.centerX(), view.spot.centerY())
                    : HandPose.point(view.spot.centerX() + sway, view.spot.centerY() + sway / 2, .18f);
            view.reach.lerp(goal, pressing ? .7f : .4f);
            view.hand.update(view.yaw, view.reach);
        } else if (!view.handTried && view.age >= HAND_DELAY && able) {
            view.handTried = true;
            view.reach.set(HandPose.rest());
            view.hand = HologramHand.create(view.player, view.yaw, view.reach, viewer -> spared(viewer, view));
        }
    }

    private static boolean able(Player player) {
        return ((org.bukkit.entity.Entity) player).isOnGround() && !player.isInsideVehicle() && !player.isGliding()
                && !player.isSwimming() && !player.isSneaking() && !player.isSleeping() && !player.isRiptiding();
    }

    private void poke(View view, Spot spot, boolean flash) {
        if (view.closedAt >= 0) return;
        dropCell(view);
        view.spot = spot;
        view.flash = flash;
        view.pokedAt = view.age;
    }

    private void flash(View view) {
        dropCell(view);
        Spot s = view.spot;
        view.cell = display(view.player, "ui_hologram/cell", transform(view.yaw, HandPose.point(s.centerX(), s.centerY(), 0),
                s.width() / HandPose.PIXELS, s.height() / HandPose.PIXELS, .02f));
        spare(view);
    }

    /** 접히는 애니메이션을 시작한다. */
    private void fold(View view) {
        if (view.closedAt >= 0) return;
        view.closedAt = view.age;
        dropCell(view);
        move(view.panel, transform(view.yaw, HandPose.point(32, 22, 0), WIDTH, HEIGHT * .04f, 1), 3);
    }

    private void closing(View view, Location now) {
        int past = view.age - view.closedAt;
        if (past == 3) move(view.panel, transform(view.yaw, HandPose.point(32, 22, 0), WIDTH * .02f, HEIGHT * .04f, 1), 2);
        if (view.hand != null) {
            // 걸어 나가면 모델 다리가 굳은 채 미끄러지므로 바로 뗀다
            if (now.distanceSquared(view.at) > .0025 || !able(view.player) || view.hand.broken()) dropHand(view);
            else {
                view.reach.lerp(HandPose.rest(), .5f);
                view.hand.update(view.yaw, view.reach);
            }
        }
        if (past >= 6) remove(view);
    }

    private void dropHand(View view) {
        if (view.hand != null) view.hand.close();
        view.hand = null;
    }

    private static void dropCell(View view) {
        if (view.cell != null) view.cell.remove();
        view.cell = null;
    }

    private void remove(View view) {
        views.remove(view.player.getUniqueId(), view);
        dropHand(view);
        dropCell(view);
        view.panel.remove();
    }

    // ---- 디스플레이

    private static Location base(Location at) {
        Location base = at.clone();
        base.setRotation(0, 0);
        return base;
    }

    private ItemDisplay display(Player owner, String model, Transformation transform) {
        return owner.getWorld().spawn(base(owner.getLocation()), ItemDisplay.class, display -> {
            owner.hideEntity(plugin, display);      // 본인 화면에는 메뉴 뒤로 겹쳐 보이므로 보내지 않는다
            display.setPersistent(false);
            display.setItemStack(item(model));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(range);
            display.setShadowRadius(0);
            display.setTeleportDuration(1);
            display.setTransformation(transform);
        });
    }

    private static ItemStack item(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(new NamespacedKey("coreui", model)));
        return item;
    }

    private static Transformation full(View view) { return transform(view.yaw, HandPose.point(32, 22, 0), WIDTH, HEIGHT, 1); }

    static Transformation transform(float yaw, Vector3f center, float width, float height, float depth) {
        var turn = new Quaternionf().rotateY(HandPose.rad(-yaw));
        return new Transformation(new Vector3f(center).rotate(turn), new Quaternionf(turn).rotateX(HandPose.LEAN),
                new Vector3f(width, height, depth), new Quaternionf());
    }

    private static void move(ItemDisplay display, Transformation to, int ticks) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(to);
    }

    // ---- 바닐라 창

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        String kind = HologramPanels.ofInventory(event.getInventory().getType().name(), event.getInventory().getSize());
        if (kind != null) show(player, kind, false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        View view = views.get(event.getPlayer().getUniqueId());
        // 다른 창으로 바뀌는 중이면 곧 열기 이벤트가 온다
        if (view != null && !view.dialog && event.getReason() != InventoryCloseEvent.Reason.OPEN_NEW) fold(view);
    }

    /** 플러그인 화면은 클릭을 취소하므로 취소된 클릭도 본다. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClick(InventoryClickEvent event) {
        clicked(event.getWhoClicked().getUniqueId(), event.getRawSlot(), event.getView().getTopInventory().getSize());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryDrag(InventoryDragEvent event) {
        int slot = event.getRawSlots().stream().min(Integer::compare).orElse(-1);
        clicked(event.getWhoClicked().getUniqueId(), slot, event.getView().getTopInventory().getSize());
    }

    private void clicked(UUID id, int slot, int size) {
        View view = views.get(id);
        if (view == null || view.closedAt >= 0) return;
        if (view.dialog) {
            // 다이얼로그를 닫고 E 인벤토리를 쓰는 중
            if (view.age - view.shownAt >= GRACE) fold(view);
            return;
        }
        if (slot < 0) return;
        Spot spot = slot < size ? HologramPanels.spot(view.kind, String.valueOf(slot)) : null;
        poke(view, spot == null ? HologramPanels.BELOW : spot, spot != null);
    }

    // ---- 다이얼로그를 ESC 로 닫았다는 표시

    private void acted(Player player) {
        View view = views.get(player.getUniqueId());
        if (view == null || !view.dialog || view.age - view.shownAt < GRACE) return;
        dropHand(view);
        fold(view);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.PHYSICAL) acted(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwing(PlayerAnimationEvent event) { acted(event.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHeld(PlayerItemHeldEvent event) { acted(event.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) { acted(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        View view = views.get(event.getPlayer().getUniqueId());
        if (view != null) remove(view);
    }
}
