package org.crebs.coreui.menu.emote;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.kyori.adventure.key.Key;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.crebs.coreui.CoreUi;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * G 키 감정표현 휠을 플레이어마다 다르게: 접속(설정 단계)에서 서버가 보내는 다이로그 레지스트리 패킷
 * ({@code ClientboundRegistryDataPacket}, minecraft:dialog) 의 {@code kokonut:emote_wheel} 항목을 그 플레이어 칸으로 그린
 * 다이로그로 바꿔 보낸다. 클라이언트는 그 다이로그를 G 키로 스스로 열기 때문에 접속 중에는 바꿀 수 없다: 칸을 바꾸면
 * 다시 접속하거나 서버를 옮길 때(Velocity 가 설정 단계를 다시 거친다) 반영된다.
 * <ol>
 *   <li>{@code AsyncPlayerPreLoginEvent}: DB 에서 칸을 읽고({@link EmoteSlots#load}) 다이로그 NBT 를 미리 만든다.</li>
 *   <li>모든 새 연결의 Netty 파이프라인에 나가는 패킷 처리기를 넣고(Paper {@code ChannelInitializeListenerHolder}),
 *       레지스트리 패킷이면 그 연결 주인(GameProfile) 의 NBT 로 항목을 바꾼다.</li>
 * </ol>
 * Paper·마인크래프트 내부 클래스를 리플렉션으로 쓰므로 서버 버전이 바뀌면 깨질 수 있다. 실패하면 경고를 한 번 남기고
 * 데이터팩의 기본 휠이 그대로 간다.
 */
public final class EmoteDialogSwap implements Listener {
    private static final Key LISTENER = Key.key("kokonut_ui", "emote_wheel");
    private static final String HANDLER = "kokonut_emote_wheel";
    private static final String ENTRY = "kokonut:" + EmoteQuickAction.DIALOG;
    /** 접속 중인 플레이어 → 보낼 다이로그 NBT (한 번 쓰면 지운다). */
    private static final Map<UUID, Object> PENDING = new ConcurrentHashMap<>();
    private static volatile boolean active;
    private static volatile boolean warned;
    private static volatile CoreUi plugin;

    private static Class<?> packetType;
    private static Method registryOf, entriesOf, entryId, getListener, getOwner;
    private static Constructor<?> packetNew, entryNew;

    private EmoteDialogSwap() {
    }

    public static void enable(CoreUi coreUi) {
        plugin = coreUi;
        // 칸 읽기·정리는 바꿔 보내기가 안 돼도 해야 하므로 먼저 등록한다
        coreUi.getServer().getPluginManager().registerEvents(new EmoteDialogSwap(), coreUi);
        try {
            packetType = Class.forName("net.minecraft.network.protocol.configuration.ClientboundRegistryDataPacket");
            Class<?> entryType = Class.forName("net.minecraft.core.RegistrySynchronization$PackedRegistryEntry");
            Class<?> resourceKey = Class.forName("net.minecraft.resources.ResourceKey");
            registryOf = packetType.getMethod("registry");
            entriesOf = packetType.getMethod("entries");
            entryId = entryType.getMethod("id");
            packetNew = packetType.getConstructor(resourceKey, List.class);
            entryNew = entryType.getConstructor(Class.forName("net.minecraft.resources.Identifier"), Optional.class);
            getListener = Class.forName("net.minecraft.network.Connection").getMethod("getPacketListener");
            getOwner = Class.forName("net.minecraft.server.network.ServerCommonPacketListenerImpl").getMethod("getOwner");

            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            Class<?> listenerType = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
            Object listener = Proxy.newProxyInstance(EmoteDialogSwap.class.getClassLoader(), new Class<?>[]{listenerType},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "afterInitChannel" -> {
                            inject((Channel) args[0]);
                            yield null;
                        }
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "toString" -> "Kokonut_UI emote wheel swap";
                        default -> null;
                    });
            if ((boolean) holder.getMethod("hasListener", Key.class).invoke(null, LISTENER)) {
                holder.getMethod("removeListener", Key.class).invoke(null, LISTENER);
            }
            holder.getMethod("addListener", Key.class, listenerType).invoke(null, LISTENER, listener);
            active = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            coreUi.getLogger().log(Level.WARNING, "G 키 감정표현 휠을 플레이어별로 바꾸지 못합니다 (모두 기본 휠)", failure);
        }
    }

    public static void disable() {
        active = false;
        PENDING.clear();
        try {
            Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder")
                    .getMethod("removeListener", Key.class).invoke(null, LISTENER);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // nothing to remove
        }
    }

    private static void inject(Channel channel) {
        if (!active || channel.pipeline().get("packet_handler") == null || channel.pipeline().get(HANDLER) != null) return;
        channel.pipeline().addBefore("packet_handler", HANDLER, new Handler());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        UUID id = event.getUniqueId();
        String[] slots = EmoteSlots.load(id);
        if (!active) return;
        try {
            Object tag = EmoteQuickAction.playerDialog(plugin, slots);
            if (tag != null) PENDING.put(id, tag);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            warnOnce("G 키 감정표현 휠(플레이어별)을 만들지 못했습니다", failure);
        }
    }

    /** 접속 직전에 읽지 못했으면 (DB 끊김, 같은 계정 겹친 접속) 뒤에서 다시 읽는다. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        EmoteSlots.ensure(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        PENDING.remove(id);
        EmoteSlots.forget(id);
        if (plugin.getServer().getPluginManager().isPluginEnabled(EmotePlayer.PLUGIN)) EmotePlayer.stop(id);
    }

    private static void warnOnce(String message, Throwable failure) {
        if (warned) return;
        warned = true;
        plugin.getLogger().log(Level.WARNING, message, failure);
    }

    /** 레지스트리 패킷이면 그 연결 주인 휠로 바꾼 새 패킷, 아니면 그대로. */
    private static Object swap(Channel channel, Object msg) throws ReflectiveOperationException {
        if (!active || msg.getClass() != packetType) return msg;
        if (!String.valueOf(registryOf.invoke(msg)).contains("minecraft:dialog")) return msg;
        UUID owner = owner(channel);
        Object tag = owner == null ? null : PENDING.remove(owner);
        if (tag == null) return msg;
        List<?> entries = (List<?>) entriesOf.invoke(msg);
        List<Object> out = new ArrayList<>(entries.size());
        boolean found = false;
        for (Object entry : entries) {
            Object id = entryId.invoke(entry);
            if (String.valueOf(id).equals(ENTRY)) {
                out.add(entryNew.newInstance(id, Optional.of(tag)));
                found = true;
            } else {
                out.add(entry);
            }
        }
        return found ? packetNew.newInstance(registryOf.invoke(msg), out) : msg;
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

    private static final class Handler extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            Object out = msg;
            try {
                out = swap(ctx.channel(), msg);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                warnOnce("G 키 감정표현 휠을 바꿔 보내지 못했습니다 (기본 휠)", failure);
            }
            super.write(ctx, out, promise);
        }
    }
}
