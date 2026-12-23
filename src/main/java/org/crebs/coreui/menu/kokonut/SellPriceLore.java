package org.crebs.coreui.menu.kokonut;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import kr.gomsv.kokonutCore.api.util.TextTypography;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.crebs.coreui.CoreUi;
import org.crebs.coreui.menu.kokonut.PlayerSettings.Setting;
import org.crebs.coreui.menu.shop.SellPrices;
import org.crebs.coreui.menu.shop.ShopCatalog.Currency;
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 인벤토리 아이템 설명(로어)에 판매 상자 판매가를 붙여 보여준다. 실제 아이템에는 아무것도 쓰지 않고, 클라이언트로 나가는
 * 인벤토리 패킷(창 전체 · 칸 하나 · 커서 · 플레이어 인벤토리 칸)의 아이템 복사본에만 줄을 더한다. 툴팁 테두리가
 * 없던 아이템에는 리소스팩 테두리 {@code minecraft:common} 도 붙인다. 같은 복사본에서 이름·설명의 굵은 글씨도 볼드 폰트로
 * 바꾼다 ({@link TextTypography#boldFont}, 판매가 설정과 상관없음). 다른 패킷은 Core 의 BoldFontPackets 가 바꾼다.
 * <ul>
 *   <li>가격: {@link SellPrices} (shops.yml 을 불러올 때 만든 표).</li>
 *   <li>갱신: 시세표 다시 불러오기, 접속, 설정을 바꿀 때 {@code updateInventory()} 로 다시 보낸다.</li>
 *   <li>크리에이티브 모드에는 붙이지 않는다. 크리에이티브 클라이언트는 보이는 아이템을 그대로 서버로 보내므로, 들어오는
 *       크리에이티브 칸 패킷에서 붙인 줄을 지운다 ({@link #MARK} 에 붙인 줄 수를 적어 둔다).</li>
 *   <li>플레이어 설정 {@link Setting#SELL_PRICE} 로 끌 수 있다.</li>
 * </ul>
 * Netty 파이프라인 연결 방식은 {@link org.crebs.coreui.menu.emote.EmoteDialogSwap} 과 같다.
 */
public final class SellPriceLore implements Listener {
    private static final Key LISTENER = Key.key("kokonut_ui", "sell_price_lore");
    private static final String HANDLER = "kokonut_sell_price";
    private static final AttributeKey<UUID> OWNER = AttributeKey.valueOf("kokonut_ui_sell_price_owner");
    /** 이 연결 플레이어의 아이템 해시 생성기 (서버가 클라이언트 해시와 비교할 때 쓰는 것과 같은 것). */
    private static final AttributeKey<Hashing> HASHER = AttributeKey.valueOf("kokonut_ui_sell_price_hasher");
    /** 로어를 붙인 아이템의 해시 → 원래 아이템의 해시 ({@code HashedPatchMap}). 그 연결의 Netty 스레드에서만 읽고 쓴다. */
    private static final AttributeKey<Map<Object, Object>> HASHES = AttributeKey.valueOf("kokonut_ui_sell_price_hashes");
    private static final int MAX_HASHES = 512;
    /** 붙인 로어 줄 수 (클라이언트로 나가는 복사본에만 있다). */
    private static final NamespacedKey MARK = new NamespacedKey("kokonut_ui", "sell_lore");
    /** 툴팁 테두리를 붙였다는 표시 (원래 테두리가 없던 아이템에만 {@link #STYLE} 를 붙인다). */
    private static final NamespacedKey MARK_STYLE = new NamespacedKey("kokonut_ui", "sell_style");
    /** 리소스팩 툴팁 테두리 {@code gui/sprites/tooltip/common_background|frame}. */
    private static final Key STYLE = Key.key("minecraft", "common");
    private static final TextColor AMOUNT = TextColor.color(0xFFE08A),
            ICON = TextColor.color(0xFFFFFF);

    private static volatile boolean active;
    private static volatile boolean warned;
    private static volatile boolean wireDiffLogged;
    private static volatile CoreUi plugin;

    private static Class<?> contentType, slotType, cursorType, inventoryType, creativeType;
    private static MethodHandle toBukkit, toNms;
    private static MethodHandle contentId, contentState, contentItems, contentCarried, contentNew;
    private static MethodHandle slotId, slotState, slotSlot, slotItem, slotNew;
    private static MethodHandle cursorItem, cursorNew, inventorySlot, inventoryItem, inventoryNew;
    private static MethodHandle creativeSlot, creativeItem, creativeNew;
    private static Method getListener, getOwner;
    private static Class<?> clickType, actualItemType, fastIntMap, hashedType;
    private static MethodHandle actualMatches, stackIs, stackCount, holderValue;
    private static MethodHandle clickId, clickState, clickSlot, clickButton, clickInput, clickChanged, clickCarried, clickNew;
    private static MethodHandle actualItem, actualCount, actualComponents, actualNew, patchOf, patchMapOf;
    private static MethodHandle playerHandle, playerSynchronizer, createSlot, slotHasher;
    private static MethodHandle registriesOf, newBuffer, wireBuf, wireEncode, wireDecode;
    private static @Nullable MethodHandle menuOf, menuState;
    private static Object itemCodec;

    private SellPriceLore() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        coreUi.getServer().getPluginManager().registerEvents(new SellPriceLore(), coreUi);
        try {
            lookup();
            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            Class<?> listenerType = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
            Object listener = Proxy.newProxyInstance(SellPriceLore.class.getClassLoader(), new Class<?>[]{listenerType},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "afterInitChannel" -> {
                            inject((Channel) args[0]);
                            yield null;
                        }
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "toString" -> "Kokonut_UI sell price lore";
                        default -> null;
                    });
            if ((boolean) holder.getMethod("hasListener", Key.class).invoke(null, LISTENER)) {
                holder.getMethod("removeListener", Key.class).invoke(null, LISTENER);
            }
            holder.getMethod("addListener", Key.class, listenerType).invoke(null, LISTENER, listener);
            active = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            coreUi.getLogger().log(Level.WARNING, "판매가 로어를 붙일 수 없습니다 (패킷 연결 실패)", failure);
        }
    }

    public static void disable() {
        active = false;
        try {
            Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder")
                    .getMethod("removeListener", Key.class).invoke(null, LISTENER);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // nothing to remove
        }
    }

    /** {@code player} 의 인벤토리를 다시 보내 판매가 줄을 새로 그린다 (메인 스레드). */
    public static void refresh(Player player) {
        if (active && player.isOnline()) player.updateInventory();
    }

    public static void refreshAll() {
        if (!active) return;
        for (Player player : Bukkit.getOnlinePlayers()) player.updateInventory();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // 접속하면서 나간 첫 인벤토리에는 줄이 빠졌을 수 있어 한 번 더 보낸다
        if (active) plugin.getServer().getScheduler().runTaskLater(plugin, () -> refresh(player), 5L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        // 모드가 실제로 바뀐 다음 틱에 다시 보내 붙이거나 뗀다
        if (active) plugin.getServer().getScheduler().runTask(plugin, () -> refresh(player));
    }

    // ---------------------------------------------------------------- 패킷

    private static void lookup() throws ReflectiveOperationException {
        MethodHandles.Lookup l = MethodHandles.publicLookup();
        Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack");
        Class<?> craft = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
        toBukkit = l.unreflect(craft.getMethod("asBukkitCopy", Class.forName("net.minecraft.world.item.ItemInstance")));
        toNms = l.unreflect(craft.getMethod("asNMSCopy", ItemStack.class));

        String game = "net.minecraft.network.protocol.game.";
        contentType = Class.forName(game + "ClientboundContainerSetContentPacket");
        contentId = l.findVirtual(contentType, "containerId", MethodType.methodType(int.class));
        contentState = l.findVirtual(contentType, "stateId", MethodType.methodType(int.class));
        contentItems = l.findVirtual(contentType, "items", MethodType.methodType(List.class));
        contentCarried = l.findVirtual(contentType, "carriedItem", MethodType.methodType(stack));
        contentNew = l.findConstructor(contentType, MethodType.methodType(void.class, int.class, int.class, List.class, stack));

        slotType = Class.forName(game + "ClientboundContainerSetSlotPacket");
        slotId = l.findVirtual(slotType, "getContainerId", MethodType.methodType(int.class));
        slotState = l.findVirtual(slotType, "getStateId", MethodType.methodType(int.class));
        slotSlot = l.findVirtual(slotType, "getSlot", MethodType.methodType(int.class));
        slotItem = l.findVirtual(slotType, "getItem", MethodType.methodType(stack));
        slotNew = l.findConstructor(slotType, MethodType.methodType(void.class, int.class, int.class, int.class, stack));

        cursorType = Class.forName(game + "ClientboundSetCursorItemPacket");
        cursorItem = l.findVirtual(cursorType, "contents", MethodType.methodType(stack));
        cursorNew = l.findConstructor(cursorType, MethodType.methodType(void.class, stack));

        inventoryType = Class.forName(game + "ClientboundSetPlayerInventoryPacket");
        inventorySlot = l.findVirtual(inventoryType, "slot", MethodType.methodType(int.class));
        inventoryItem = l.findVirtual(inventoryType, "contents", MethodType.methodType(stack));
        inventoryNew = l.findConstructor(inventoryType, MethodType.methodType(void.class, int.class, stack));

        creativeType = Class.forName(game + "ServerboundSetCreativeModeSlotPacket");
        creativeSlot = l.findVirtual(creativeType, "slotNum", MethodType.methodType(short.class));
        creativeItem = l.findVirtual(creativeType, "itemStack", MethodType.methodType(stack));
        creativeNew = l.findConstructor(creativeType, MethodType.methodType(void.class, short.class, stack));

        getListener = Class.forName("net.minecraft.network.Connection").getMethod("getPacketListener");
        getOwner = Class.forName("net.minecraft.server.network.ServerCommonPacketListenerImpl").getMethod("getOwner");
        try {
            lookupClick(l, game, stack);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            clickType = null;
            plugin.getLogger().log(Level.WARNING, "클릭 패킷 해시를 고칠 수 없습니다 (옮길 때 깜빡일 수 있음)", failure);
        }
    }

    private static void lookupClick(MethodHandles.Lookup l, String game, Class<?> stack) throws ReflectiveOperationException {
        // 클릭 패킷의 아이템 해시 되돌리기 (HashedStack · HashedPatchMap)
        Class<?> hashed = Class.forName("net.minecraft.network.HashedStack");
        Class<?> patchMap = Class.forName("net.minecraft.network.HashedPatchMap");
        Class<?> generator = Class.forName("net.minecraft.network.HashedPatchMap$HashGenerator");
        Class<?> patch = Class.forName("net.minecraft.core.component.DataComponentPatch");
        Class<?> input = Class.forName("net.minecraft.world.inventory.ContainerInput");
        Class<?> intMap = Class.forName("it.unimi.dsi.fastutil.ints.Int2ObjectMap");
        fastIntMap = Class.forName("it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap");
        clickType = Class.forName(game + "ServerboundContainerClickPacket");
        clickId = l.findVirtual(clickType, "containerId", MethodType.methodType(int.class));
        clickState = l.findVirtual(clickType, "stateId", MethodType.methodType(int.class));
        clickSlot = l.findVirtual(clickType, "slotNum", MethodType.methodType(short.class));
        clickButton = l.findVirtual(clickType, "buttonNum", MethodType.methodType(byte.class));
        clickInput = l.findVirtual(clickType, "containerInput", MethodType.methodType(input));
        clickChanged = l.findVirtual(clickType, "changedSlots", MethodType.methodType(intMap));
        clickCarried = l.findVirtual(clickType, "carriedItem", MethodType.methodType(hashed));
        clickNew = l.findConstructor(clickType, MethodType.methodType(void.class, int.class, int.class, short.class, byte.class, input, intMap, hashed));
        actualItemType = Class.forName("net.minecraft.network.HashedStack$ActualItem");
        Class<?> holder = Class.forName("net.minecraft.core.Holder");
        actualItem = l.findVirtual(actualItemType, "item", MethodType.methodType(holder));
        actualCount = l.findVirtual(actualItemType, "count", MethodType.methodType(int.class));
        actualComponents = l.findVirtual(actualItemType, "components", MethodType.methodType(patchMap));
        actualNew = l.findConstructor(actualItemType, MethodType.methodType(void.class, holder, int.class, patchMap));
        hashedType = hashed;
        actualMatches = l.findVirtual(actualItemType, "matches", MethodType.methodType(boolean.class, stack, generator));
        stackIs = l.findVirtual(stack, "getItem", MethodType.methodType(Class.forName("net.minecraft.world.item.Item")));
        holderValue = l.findVirtual(holder, "value", MethodType.methodType(Object.class));
        stackCount = l.findVirtual(stack, "getCount", MethodType.methodType(int.class));
        patchOf = l.findVirtual(stack, "getComponentsPatch", MethodType.methodType(patch));
        patchMapOf = l.findStatic(patchMap, "create", MethodType.methodType(patchMap, patch, generator));

        // 플레이어의 해시 생성기: ServerPlayer.containerSynchronizer.createSlot() 의 hasher
        Class<?> serverPlayer = Class.forName("net.minecraft.server.level.ServerPlayer");
        Class<?> synchronizer = Class.forName("net.minecraft.world.inventory.ContainerSynchronizer");
        Class<?> remoteSlot = Class.forName("net.minecraft.world.inventory.RemoteSlot$Synchronized");
        playerHandle = l.unreflect(Class.forName("org.bukkit.craftbukkit.entity.CraftPlayer").getMethod("getHandle"));
        playerSynchronizer = l.unreflectGetter(serverPlayer.getField("containerSynchronizer"));
        createSlot = l.unreflect(synchronizer.getMethod("createSlot"));
        java.lang.reflect.Field hasher = remoteSlot.getDeclaredField("hasher");
        hasher.setAccessible(true);
        slotHasher = MethodHandles.lookup().unreflectGetter(hasher);

        // 진단용: 플레이어가 연 메뉴의 상태 번호
        try {
            Class<?> menu = Class.forName("net.minecraft.world.inventory.AbstractContainerMenu");
            menuOf = l.unreflectGetter(Class.forName("net.minecraft.world.entity.player.Player").getField("containerMenu"));
            menuState = l.findVirtual(menu, "getStateId", MethodType.methodType(int.class));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            menuOf = null;
        }

        // 클라이언트가 받는 모양으로 한 번 보내 보기: RegistryFriendlyByteBuf + ItemStack.OPTIONAL_STREAM_CODEC
        Class<?> registryAccess = Class.forName("net.minecraft.core.RegistryAccess");
        registriesOf = l.findVirtual(serverPlayer, "registryAccess", MethodType.methodType(registryAccess));
        Class<?> byteBuf = Class.forName("io.netty.buffer.ByteBuf");
        newBuffer = l.findStatic(Class.forName("io.netty.buffer.Unpooled"), "buffer", MethodType.methodType(byteBuf));
        wireBuf = l.findConstructor(Class.forName("net.minecraft.network.RegistryFriendlyByteBuf"),
                MethodType.methodType(void.class, byteBuf, registryAccess));
        itemCodec = stack.getField("OPTIONAL_STREAM_CODEC").get(null);
        wireEncode = l.findVirtual(Class.forName("net.minecraft.network.codec.StreamEncoder"), "encode",
                MethodType.methodType(void.class, Object.class, Object.class));
        wireDecode = l.findVirtual(Class.forName("net.minecraft.network.codec.StreamDecoder"), "decode",
                MethodType.methodType(Object.class, Object.class));
    }

    private static void inject(Channel channel) {
        if (!active || channel.pipeline().get("packet_handler") == null || channel.pipeline().get(HANDLER) != null) return;
        channel.pipeline().addBefore("packet_handler", HANDLER, new Handler());
    }

    /** 나가는 인벤토리 패킷이면 판매가를 붙인 새 패킷, 아니면 그대로. */
    private static Object outgoing(Channel channel, Object msg) throws Throwable {
        Class<?> type = msg.getClass();
        if (type != contentType && type != slotType && type != cursorType && type != inventoryType) return msg;
        if (debugOwner(channel) != null) debugOut(msg);
        Viewer viewer = viewer(channel);
        if (viewer == null) return msg;
        if (type == contentType) {
            List<?> items = (List<?>) contentItems.invoke(msg);
            List<Object> out = new ArrayList<>(items.size());
            boolean changed = false;
            for (Object item : items) {
                Object shown = decorate(item, viewer);
                changed |= shown != item;
                out.add(shown);
            }
            Object carried = contentCarried.invoke(msg);
            Object carriedShown = decorate(carried, viewer);
            if (!changed && carriedShown == carried) return msg;
            return contentNew.invoke((int) contentId.invoke(msg), (int) contentState.invoke(msg), out, carriedShown);
        }
        if (type == slotType) {
            Object item = slotItem.invoke(msg), shown = decorate(item, viewer);
            return shown == item ? msg : slotNew.invoke((int) slotId.invoke(msg), (int) slotState.invoke(msg), (int) slotSlot.invoke(msg), shown);
        }
        if (type == cursorType) {
            Object item = cursorItem.invoke(msg), shown = decorate(item, viewer);
            return shown == item ? msg : cursorNew.invoke(shown);
        }
        Object item = inventoryItem.invoke(msg), shown = decorate(item, viewer);
        return shown == item ? msg : inventoryNew.invoke((int) inventorySlot.invoke(msg), shown);
    }

    /** 들어오는 크리에이티브 칸 패킷이면 붙였던 줄을 지운 새 패킷, 아니면 그대로. */
    private static Object incoming(Channel channel, Object msg) throws Throwable {
        if (msg.getClass() == clickType) return click(channel, msg);
        if (msg.getClass() != creativeType) return msg;
        Object item = creativeItem.invoke(msg), clean = strip(item);
        return clean == item ? msg : creativeNew.invoke((short) creativeSlot.invoke(msg), clean);
    }

    /**
     * 클릭 패킷에는 클라이언트가 보고 있는 아이템의 해시가 들어 있다. 로어를 붙인 아이템의 해시는 서버 아이템과 달라서
     * 서버가 클릭마다 그 칸을 다시 보내고 상태 번호를 올린다. 빠르게 클릭하면 다음 클릭이 옛 번호로 가서 전체
     * 재동기화가 일어나고, 그때 아이템이 잠깐 복사돼 보였다가 사라진다. 그래서 붙인 아이템의 해시를 원래 해시로 바꿔 넘긴다.
     */
    @SuppressWarnings("unchecked")
    private static Object click(Channel channel, Object msg) throws Throwable {
        Map<Object, Object> hashes = channel.attr(HASHES).get();
        UUID debug = debugOwner(channel);
        if (debug != null) debugClick(debug, msg, hashes);
        if (hashes == null) hashes = Map.of();
        Player player = changedItems(channel);
        if (player == null) return msg;
        boolean prices = PlayerSettings.on(player.getUniqueId(), Setting.SELL_PRICE);
        Map<Integer, Object> changed = (Map<Integer, Object>) clickChanged.invoke(msg);
        Object carried = clickCarried.invoke(msg), carriedOut = original(hashes, carried, prices);
        boolean any = carriedOut != carried;
        Map<Integer, Object> out = (Map<Integer, Object>) fastIntMap.getConstructor().newInstance();
        for (Map.Entry<Integer, Object> e : changed.entrySet()) {
            Object fixed = original(hashes, e.getValue(), prices);
            any |= fixed != e.getValue();
            out.put(e.getKey(), fixed);
        }
        if (!any) return msg;
        return clickNew.invoke((int) clickId.invoke(msg), (int) clickState.invoke(msg), (short) clickSlot.invoke(msg),
                (byte) clickButton.invoke(msg), clickInput.invoke(msg), out, carriedOut);
    }

    // ---------------------------------------------------------------- 진단 (/coreui sellore-debug)

    /** 진단 로그를 켠 플레이어. 켜면 그 플레이어의 클릭 패킷과 나가는 인벤토리 패킷을 콘솔에 적는다. */
    private static final java.util.Set<UUID> DEBUG = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 진단 로그를 켜고 끈다. 켜졌으면 true. */
    public static boolean toggleDebug(UUID player) {
        if (DEBUG.remove(player)) return false;
        DEBUG.add(player);
        return true;
    }

    private static @Nullable UUID debugOwner(Channel channel) {
        if (DEBUG.isEmpty()) return null;
        UUID id = channel.attr(OWNER).get();
        return id != null && DEBUG.contains(id) ? id : null;
    }

    /** 클릭 한 번: 상태 번호 (패킷 · 서버 메뉴), 바뀐 칸마다 해시를 대응표에서 찾았는지. */
    @SuppressWarnings("unchecked")
    private static void debugClick(UUID id, Object msg, @Nullable Map<Object, Object> hashes) {
        try {
            StringBuilder line = new StringBuilder("[판매가 진단] 클릭 menu=").append((int) clickId.invoke(msg))
                    .append(" slot=").append((short) clickSlot.invoke(msg)).append(" button=").append((byte) clickButton.invoke(msg))
                    .append(" input=").append(clickInput.invoke(msg)).append(" state(패킷)=").append((int) clickState.invoke(msg));
            Player player = Bukkit.getPlayer(id);
            if (player != null && menuOf != null) {
                Object menu = menuOf.invoke(playerHandle.invoke(player));
                line.append(" state(서버)=").append((int) menuState.invoke(menu));
            }
            line.append(" 표=").append(hashes == null ? 0 : hashes.size());
            Map<Integer, Object> changed = (Map<Integer, Object>) clickChanged.invoke(msg);
            for (Map.Entry<Integer, Object> e : changed.entrySet()) {
                line.append(" | ").append(e.getKey()).append(" ").append(describe(hashes, e.getValue()));
            }
            line.append(" | 커서 ").append(describe(hashes, clickCarried.invoke(msg)));
            plugin.getLogger().info(line.toString());
        } catch (Throwable failure) {
            plugin.getLogger().log(Level.INFO, "[판매가 진단] 클릭을 적지 못했습니다", failure);
        }
    }

    private static String describe(@Nullable Map<Object, Object> hashes, Object hashed) throws Throwable {
        if (hashed == null || hashed.getClass() != actualItemType) return "빈칸";
        String item = String.valueOf(actualItem.invoke(hashed));
        int cut = item.lastIndexOf(':');
        if (cut >= 0) item = item.substring(cut + 1);
        item = item.replace("]", "").replace("}", "");
        Object components = actualComponents.invoke(hashed);
        boolean found = hashes != null && hashes.containsKey(components);
        boolean plain = hashes != null && hashes.containsValue(components);
        return item + "x" + (int) actualCount.invoke(hashed) + (found ? "(로어->원래)" : plain ? "(원래)" : "(종류·개수만 비교)");
    }

    /** 나가는 인벤토리 패킷 하나. */
    private static void debugOut(Object msg) {
        try {
            Class<?> type = msg.getClass();
            String what = type == contentType ? "전체 menu=" + (int) contentId.invoke(msg) + " state=" + (int) contentState.invoke(msg)
                    : type == slotType ? "칸 menu=" + (int) slotId.invoke(msg) + " state=" + (int) slotState.invoke(msg) + " slot=" + (int) slotSlot.invoke(msg)
                    : type == cursorType ? "커서" : "인벤 slot=" + (int) inventorySlot.invoke(msg);
            plugin.getLogger().info("[판매가 진단] 보냄 " + what);
        } catch (Throwable failure) {
            plugin.getLogger().log(Level.INFO, "[판매가 진단] 보낸 패킷을 적지 못했습니다", failure);
        }
    }

    /**
     * 로어를 붙인 아이템의 해시면 원래 아이템의 해시로 바꾼 HashedStack. 대응표에 없으면 (다른 플러그인이 우리 다음에
     * 아이템을 또 바꿔 보내면 클라이언트 해시를 미리 알 수 없다) {@link #lenient} 로 감싼다.
     */
    private static Object original(Map<Object, Object> hashes, Object hashed, boolean prices) throws Throwable {
        if (hashed == null || hashed.getClass() != actualItemType) return hashed;
        Object plain = hashes.get(actualComponents.invoke(hashed));
        return plain == null ? lenient(hashed, prices) : actualNew.invoke(actualItem.invoke(hashed), (int) actualCount.invoke(hashed), plain);
    }

    /**
     * 서버가 클라이언트 칸과 자기 아이템을 비교할 때 ({@code RemoteSlot.matches}, 메인 스레드) 쓰는 HashedStack.
     * 서버 아이템이 판매가 로어가 붙거나 굵은 글씨가 바뀌는 아이템이면 아이템 종류와 개수만 비교한다 (클라이언트는 바뀐
     * 모양을 보고 있으니 부품 해시는 어차피 다르다). 그 밖의 아이템은 원래 해시로 그대로 비교한다.
     */
    private static Object lenient(Object hashed, boolean prices) {
        return java.lang.reflect.Proxy.newProxyInstance(hashedType.getClassLoader(), new Class<?>[]{hashedType}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "matches" -> {
                    Object server = args[0];
                    if (decorated(server, prices)) {
                        return stackIs.invoke(server) == holderValue.invoke(actualItem.invoke(hashed))
                                && (int) stackCount.invoke(server) == (int) actualCount.invoke(hashed);
                    }
                    return (boolean) actualMatches.invoke(hashed, server, args[1]);
                }
                case "toString" -> { return "SellPriceLenient[" + hashed + "]"; }
                case "hashCode" -> { return System.identityHashCode(proxy); }
                case "equals" -> { return proxy == args[0]; }
                default -> { return method.invoke(hashed, args); }
            }
        });
    }

    /** 이 서버 아이템이 다르게 보이는지: 판매가 로어가 붙거나 굵은 글씨가 바뀐다 (메인 스레드). */
    private static boolean decorated(Object nms, boolean prices) {
        try {
            ItemStack item = (ItemStack) toBukkit.invoke(nms);
            return !item.getType().isAir() && (prices && SellPrices.find(item) != null || boldFont(item));
        } catch (Throwable failure) {
            return false;
        }
    }

    /** 바뀐 아이템을 보는 이 연결의 플레이어, 크리에이티브이거나 아직 모르면 null. */
    private static @Nullable Player changedItems(Channel channel) {
        UUID id = channel.attr(OWNER).get();
        Player player = id == null ? null : Bukkit.getPlayer(id);
        return player == null || player.getGameMode() == GameMode.CREATIVE ? null : player;
    }

    /** 이 연결의 해시 생성기와 레지스트리 (처음 한 번 플레이어에게서 꺼내 둔다), 못 꺼내면 null. */
    private static @Nullable Hashing hasher(Channel channel, Player player) {
        Hashing hashing = channel.attr(HASHER).get();
        if (hashing != null) return hashing;
        if (clickType == null) return null;
        try {
            Object handle = playerHandle.invoke(player);
            hashing = new Hashing(slotHasher.invoke(createSlot.invoke(playerSynchronizer.invoke(handle))), registriesOf.invoke(handle));
        } catch (Throwable failure) {
            warnOnce("아이템 해시 생성기를 찾지 못했습니다 (옮길 때 깜빡일 수 있음)", failure);
            return null;
        }
        channel.attr(HASHER).set(hashing);
        return hashing;
    }

    /** 서버 해시 생성기와 아이템을 네트워크 형식으로 한 번 보내 볼 때 쓰는 레지스트리. */
    private record Hashing(Object hasher, Object registries) {}

    /**
     * 붙인 아이템 해시 → 원래 아이템 해시를 기억한다 (오래 안 쓴 것부터 지운다). 클라이언트는 네트워크로 받은 모양
     * (로어가 바닐라 텍스트 구조로 풀린 것) 으로 해시를 내므로, 붙인 아이템을 같은 코덱으로 한 번 인코딩·디코딩한 것의
     * 해시도 함께 기억한다 (서버 쪽 Adventure 로어 그대로의 해시와 다를 수 있다).
     */
    private static void remember(Viewer viewer, Object original, Object decorated) throws Throwable {
        Hashing h = viewer.hashing();
        if (h == null) return;
        Object plain = patchMapOf.invoke(patchOf.invoke(original), h.hasher());
        Object shown = patchMapOf.invoke(patchOf.invoke(decorated), h.hasher());
        if (!plain.equals(shown)) viewer.hashes().put(shown, plain);
        try {
            Object wire = patchMapOf.invoke(patchOf.invoke(overWire(decorated, h.registries())), h.hasher());
            if (!plain.equals(wire) && !wire.equals(shown)) {
                viewer.hashes().put(wire, plain);
                if (!wireDiffLogged) {
                    wireDiffLogged = true;
                    plugin.getLogger().info("판매가 로어: 서버 쪽 해시와 클라이언트가 받는 아이템의 해시가 달라서 둘 다 기억합니다 (한 번만 알림)");
                }
            }
        } catch (Throwable failure) {
            warnOnce("판매가 로어 아이템의 네트워크 해시를 구하지 못했습니다 (옮길 때 깜빡일 수 있음)", failure);
        }
    }

    /** 클라이언트가 받는 아이템: {@code ItemStack.OPTIONAL_STREAM_CODEC} 으로 인코딩했다가 디코딩한 것. */
    private static Object overWire(Object nms, Object registries) throws Throwable {
        Object raw = newBuffer.invoke();
        try {
            Object buf = wireBuf.invoke(raw, registries);
            wireEncode.invoke(itemCodec, buf, nms);
            return wireDecode.invoke(itemCodec, buf);
        } finally {
            ((io.netty.util.ReferenceCounted) raw).release();
        }
    }

    private static Map<Object, Object> hashes(Channel channel) {
        Map<Object, Object> hashes = channel.attr(HASHES).get();
        if (hashes == null) {
            hashes = new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Object, Object> eldest) {
                    return size() > MAX_HASHES;
                }
            };
            channel.attr(HASHES).set(hashes);
        }
        return hashes;
    }

    /** {@code prices}: 판매가를 보는 설정인지. */
    private record Viewer(@Nullable Hashing hashing, Map<Object, Object> hashes, boolean prices) {}

    /** 바뀐 아이템을 보여줄 플레이어, 크리에이티브이면 null. */
    private static @Nullable Viewer viewer(Channel channel) throws ReflectiveOperationException {
        UUID id = channel.attr(OWNER).get();
        if (id == null) {
            id = owner(channel);
            if (id == null) return null;
            channel.attr(OWNER).set(id);
        }
        Player player = changedItems(channel);
        return player == null ? null : new Viewer(hasher(channel, player), hashes(channel), PlayerSettings.on(id, Setting.SELL_PRICE));
    }

    /** 판매가 줄을 붙이고 굵은 글씨를 볼드 폰트로 바꾼 NMS 아이템 복사본, 바꿀 것이 없으면 {@code nms} 그대로. */
    private static Object decorate(Object nms, Viewer viewer) throws Throwable {
        ItemStack item = (ItemStack) toBukkit.invoke(nms);
        if (item.getType().isAir()) return nms;
        boolean priced = viewer.prices() && addPrice(item);
        if (!boldFont(item) && !priced) return nms;
        Object shown = toNms.invoke(item);
        remember(viewer, nms, shown);
        return shown;
    }

    /** 이름과 설명의 굵은 글씨를 볼드 폰트로 바꾼다. 바꾼 것이 있으면 true. */
    private static boolean boldFont(ItemStack item) {
        boolean changed = false;
        for (var type : List.of(DataComponentTypes.CUSTOM_NAME, DataComponentTypes.ITEM_NAME)) {
            Component name = item.getData(type), shown = name == null ? null : TextTypography.boldFont(name);
            if (shown == name) continue;
            item.setData(type, shown);
            changed = true;
        }
        ItemLore lore = item.getData(DataComponentTypes.LORE);
        if (lore == null || lore.lines().isEmpty()) return changed;
        List<Component> lines = new ArrayList<>(lore.lines());
        boolean bold = false;
        for (int i = 0; i < lines.size(); i++) {
            Component shown = TextTypography.boldFont(lines.get(i));
            bold |= shown != lines.get(i);
            lines.set(i, shown);
        }
        if (bold) item.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        return changed || bold;
    }

    /** 판매가 줄을 붙인다. 팔 수 없는 아이템이면 그대로 두고 false. */
    private static boolean addPrice(ItemStack item) {
        SellPrices.Price price = SellPrices.find(item);
        if (price == null || price.product().price() <= 0) return false;
        List<Component> lore = new ArrayList<>();
        ItemLore old = item.getData(DataComponentTypes.LORE);
        if (old != null) lore.addAll(old.lines());
        int added = 1;
        if (!lore.isEmpty()) {
            lore.add(Component.empty());
            added++;
        }
        lore.add(line(price.product().currency(), price.product().price()));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        boolean style = !item.hasData(DataComponentTypes.TOOLTIP_STYLE);
        if (style) item.setData(DataComponentTypes.TOOLTIP_STYLE, STYLE);
        int lines = added;
        item.editPersistentDataContainer(pdc -> {
            pdc.set(MARK, PersistentDataType.INTEGER, lines);
            if (style) pdc.set(MARK_STYLE, PersistentDataType.BOOLEAN, true);
        });
        return true;
    }

    /**
     * 은화·금화 아이콘 글자. Nexo 팩 {@code assets/minecraft/font/default.json} 의 비트맵이 기본 글꼴에서 그 글자를
     * 아이콘으로 그린다: '$' = 은화 ({@code kokonut:font/silver.png}), U+20A9 (₩) = 금화 ({@code kokonut:font/gold.png}).
     */
    static final String SILVER_ICON = "$", GOLD_ICON = "₩";

    /** "$1.2" (은화·금화는 아이콘 글자 + 금액). */
    static Component line(Currency currency, double amount) {
        double rounded = currency.whole() ? Math.round(amount) : Math.round(amount * 100) / 100.0;
        var text = Component.text().decoration(TextDecoration.ITALIC, false);
        String icon = switch (currency) {
            case SILVER -> SILVER_ICON;
            case GOLD -> GOLD_ICON;
            default -> null;
        };
        if (icon != null) {
            // 아이콘은 그림 색 그대로: 흰색(곱해도 그대로) + 그림자 없음
            text.append(Component.text(icon, ICON).shadowColor(ShadowColor.none()))
                    .append(Component.text(currency.format(rounded), AMOUNT));
        } else {
            text.append(Component.text(currency.format(rounded) + " " + currency.label, AMOUNT));
        }
        return text.build();
    }

    /** 붙였던 줄을 지운 복사본, 표시가 없으면 {@code nms} 그대로. */
    private static Object strip(Object nms) throws Throwable {
        ItemStack item = (ItemStack) toBukkit.invoke(nms);
        if (item.getType().isAir() || !item.hasItemMeta()) return nms;
        Integer added = item.getPersistentDataContainer().get(MARK, PersistentDataType.INTEGER);
        if (added == null) return nms;
        ItemLore old = item.getData(DataComponentTypes.LORE);
        List<Component> lore = old == null ? List.of() : old.lines();
        lore = new ArrayList<>(lore.subList(0, Math.max(0, lore.size() - added)));
        if (lore.isEmpty()) item.unsetData(DataComponentTypes.LORE);
        else item.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        if (item.getPersistentDataContainer().has(MARK_STYLE)) item.unsetData(DataComponentTypes.TOOLTIP_STYLE);
        item.editPersistentDataContainer(pdc -> {
            pdc.remove(MARK);
            pdc.remove(MARK_STYLE);
        });
        return toNms.invoke(item);
    }

    private static @Nullable UUID owner(Channel channel) throws ReflectiveOperationException {
        Object connection = channel.pipeline().get("packet_handler");
        if (connection == null) return null;
        Object listener = getListener.invoke(connection);
        if (listener == null || !getOwner.getDeclaringClass().isInstance(listener)) return null;
        Object profile = getOwner.invoke(listener);
        if (profile == null) return null;
        for (String name : new String[]{"id", "getId"}) {
            try {
                return (UUID) profile.getClass().getMethod(name).invoke(profile);
            } catch (NoSuchMethodException next) {
                // other authlib version
            }
        }
        return null;
    }

    private static void warnOnce(String message, Throwable failure) {
        if (warned) return;
        warned = true;
        plugin.getLogger().log(Level.WARNING, message, failure);
    }

    private static final class Handler extends ChannelDuplexHandler {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            Object out = msg;
            if (active) {
                try {
                    out = outgoing(ctx.channel(), msg);
                } catch (Throwable failure) {
                    warnOnce("판매가 로어를 붙이지 못했습니다 (원래 아이템으로 보냄)", failure);
                }
            }
            super.write(ctx, out, promise);
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            Object in = msg;
            try {
                in = incoming(ctx.channel(), msg);
            } catch (Throwable failure) {
                warnOnce("크리에이티브 칸에서 판매가 줄을 지우지 못했습니다", failure);
            }
            super.channelRead(ctx, in);
        }
    }
}
