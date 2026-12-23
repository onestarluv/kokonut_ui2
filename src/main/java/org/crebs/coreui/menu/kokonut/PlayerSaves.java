package org.crebs.coreui.menu.kokonut;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * 플레이어마다 문자열 하나로 저장하는 값의 캐시와 저장 ({@link PlayerSettings}, 감정표현 칸 {@code EmoteSlots}).
 * <p>
 * 읽기와 쓰기는 한 줄로 선 작업자 스레드가 하므로 방금 바꾼 값을 놓치지 않는다. 저장된 값을 아직 읽지 못한 플레이어의 변경은
 * 바로 저장하지 않는다. 화면에는 바로 반영하고 변경만 모아 두었다가, 읽기에 성공하면 저장된 값 위에 다시 적용해서 저장한다
 * (DB 가 잠깐 끊겼을 때 기본값이 저장된 값을 덮어쓰지 않게).
 *
 * @param <V> 값. 바꾸지 않고 새로 만들어 돌려준다 ({@link #edit}).
 */
public final class PlayerSaves<V> {
    /** 저장소. 작업자 스레드에서만 부른다. */
    public interface Store {
        /** 저장된 문자열, 저장한 적이 없으면 null. 읽지 못했으면 반드시 예외. */
        @Nullable String load(UUID player) throws Exception;

        void save(UUID player, String text) throws Exception;
    }

    private static final class Entry<V> {
        volatile V value;
        /** 아래는 이 객체를 잠그고 읽고 쓴다. */
        boolean loaded, reading, warned;
        int edits;
        final List<UnaryOperator<V>> pending = new ArrayList<>();
        /** 접속해 있거나 값을 바꾼 플레이어 (캐시의 compute 안에서만). 접속 전에 읽지 못한 것만 지우려고 본다. */
        boolean wanted;

        Entry(V value) {
            this.value = value;
        }
    }

    private final Map<UUID, Entry<V>> cache = new ConcurrentHashMap<>();
    private final @Nullable Store store;
    private final V defaults;
    private final Function<String, V> parse;
    private final Function<V, String> format;
    private final BiConsumer<String, Throwable> warn;
    private final Consumer<UUID> lateLoad;
    private final long retryMillis;
    private final @Nullable ScheduledThreadPoolExecutor worker;

    /**
     * @param store    null 이면 이 서버 메모리에만 둔다
     * @param lateLoad 접속한 뒤에야 값을 읽었을 때 (작업자 스레드에서)
     */
    public PlayerSaves(String thread, @Nullable Store store, V defaults, Function<String, V> parse, Function<V, String> format,
                       BiConsumer<String, Throwable> warn, Consumer<UUID> lateLoad, long retryMillis) {
        this.store = store;
        this.defaults = defaults;
        this.parse = parse;
        this.format = format;
        this.warn = warn;
        this.lateLoad = lateLoad;
        this.retryMillis = retryMillis;
        if (store == null) {
            worker = null;
            return;
        }
        worker = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, thread);
            t.setDaemon(true);
            return t;
        });
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false); // 끌 때 다시 읽기를 기다리지 않는다
    }

    /** 지금 값, 읽은 적이 없으면 기본값. 어느 스레드에서나. */
    public V get(UUID player) {
        Entry<V> entry = cache.get(player);
        return entry == null ? defaults : entry.value;
    }

    /** 접속 직전에 읽고 기다린다 (메인 스레드 금지). 실패하면 접속한 뒤 {@link #ensure} 가 다시 읽는다. */
    public void login(UUID player) {
        ScheduledThreadPoolExecutor w = worker;
        if (w == null || w.isShutdown()) return;
        Entry<V> entry = cache.computeIfAbsent(player, id -> new Entry<>(defaults));
        try {
            w.submit(() -> {
                if (!read(player, entry)) cache.computeIfPresent(player, (id, now) -> now == entry && !now.wanted ? null : now);
            }).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception failure) {
            warn.accept("접속 전에 저장된 값을 읽지 못했습니다: " + player, failure);
        }
    }

    /** 접속한 플레이어의 값을 아직 읽지 못했으면 뒤에서 읽는다. 읽을 때까지 다시 시도한다. */
    public void ensure(UUID player) {
        if (worker != null) request(player, want(player));
    }

    /** 값을 바로 바꾸고 뒤에서 저장한다. {@code change} 는 받은 값을 고치지 말고 새 값을 돌려준다 (두 번 불릴 수 있다). */
    public void edit(UUID player, UnaryOperator<V> change) {
        Entry<V> entry = want(player);
        synchronized (entry) {
            entry.value = change.apply(entry.value);
            entry.edits++;
            if (worker == null) return;
            if (entry.loaded) {
                String text = format.apply(entry.value);
                run(() -> save(player, text));
                return;
            }
            entry.pending.add(change);
        }
        request(player, entry);
    }

    /** 접속이 끝난 플레이어를 잊는다. 저장하지 못한 변경이 있으면 마지막으로 한 번 더 시도한다. */
    public void forget(UUID player) {
        Entry<V> entry = cache.remove(player);
        if (entry != null && worker != null) finish(player, entry);
    }

    public void close() {
        ScheduledThreadPoolExecutor w = worker;
        if (w == null) return;
        cache.forEach(this::finish);
        w.shutdown();
        try {
            w.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private Entry<V> want(UUID player) {
        return cache.compute(player, (id, now) -> {
            Entry<V> entry = now == null ? new Entry<>(defaults) : now;
            entry.wanted = true;
            return entry;
        });
    }

    private void request(UUID player, Entry<V> entry) {
        synchronized (entry) {
            if (entry.loaded || entry.reading) return;
            entry.reading = true;
        }
        run(() -> attempt(player, entry));
    }

    private void attempt(UUID player, Entry<V> entry) {
        boolean done = cache.get(player) != entry;
        if (!done) {
            boolean loaded;
            synchronized (entry) {
                loaded = entry.loaded; // 늦게 끝난 접속 전 읽기가 채웠을 수 있다
            }
            done = loaded || read(player, entry);
            if (done) lateLoad.accept(player);
        }
        if (done) {
            synchronized (entry) {
                entry.reading = false;
            }
            return;
        }
        try {
            worker.schedule(() -> attempt(player, entry), retryMillis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException closing) {
            // 끄는 중: close() 가 남은 변경을 마지막으로 시도한다
        }
    }

    private void finish(UUID player, Entry<V> entry) {
        run(() -> {
            synchronized (entry) {
                if (entry.loaded || entry.pending.isEmpty()) return;
            }
            if (!read(player, entry)) warn.accept("저장하지 못한 변경을 버립니다: " + player, null);
        });
    }

    /** 저장된 값을 읽고 모아 둔 변경을 그 위에 적용한다 (작업자 스레드). 읽었으면 true. */
    private boolean read(UUID player, Entry<V> entry) {
        int before;
        synchronized (entry) {
            before = entry.edits;
        }
        V stored;
        try {
            String text = store.load(player);
            stored = text == null ? defaults : parse.apply(text);
        } catch (Exception failure) {
            boolean first;
            synchronized (entry) {
                first = !entry.warned;
                entry.warned = true;
            }
            if (first) warn.accept("저장된 값을 읽지 못했습니다: " + player, failure);
            return false;
        }
        String text = null;
        synchronized (entry) {
            if (entry.loaded && entry.edits != before) return true; // 읽는 사이에 바꾼 값이 더 새것이다
            for (UnaryOperator<V> change : entry.pending) stored = change.apply(stored);
            if (!entry.pending.isEmpty()) text = format.apply(stored);
            entry.pending.clear();
            entry.value = stored;
            entry.loaded = true;
        }
        if (text != null) save(player, text);
        return true;
    }

    private void save(UUID player, String text) {
        try {
            store.save(player, text);
        } catch (Exception failure) {
            warn.accept("값을 저장하지 못했습니다: " + player, failure);
        }
    }

    private void run(Runnable task) {
        try {
            worker.execute(task);
        } catch (RejectedExecutionException closed) {
            // 플러그인이 꺼진 뒤
        }
    }
}
