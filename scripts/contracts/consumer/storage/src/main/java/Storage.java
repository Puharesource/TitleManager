import dev.tarkan.titlemanager.minecraft.storage.PlayerData;
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence;
import dev.tarkan.titlemanager.minecraft.storage.PlayerStore;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@dev.tarkan.titlemanager.ExperimentalTitleManagerApi
class Storage {
    record Preferences(boolean sidebar) {}

    static class Memory implements PlayerStore<Preferences, String> {
        final Map<String, Preferences> saved = new HashMap<>();
        final Map<String, Map<String, String>> history = new HashMap<>();

        public PlayerData<Preferences, String> load(String id) {
            return new PlayerData<>(
                saved.getOrDefault(id, new Preferences(true)),
                Map.copyOf(history.getOrDefault(id, Map.of()))
            );
        }

        public void savePreferences(String id, Preferences value) {
            saved.put(id, value);
        }

        public void saveWelcome(String id, String context, String variant) {
            history.computeIfAbsent(id, ignored -> new HashMap<>()).put(context, variant);
        }

        public void close() {}
    }

    public static void main(String[] args) throws Exception {
        ownership();
        interruptedClose();
        workerClose();
        orderedBurst();
        var store = new Memory();
        try (var players = PlayerPersistence.borrowed(store, Throwable::printStackTrace)) {
            players.savePreferences("Alice", new Preferences(false));
            assert !players.load("Alice").get().getPreferences().sidebar();
            assert players.load("Bob").get().getPreferences().sidebar();
        }
    }

    static class PendingRead extends Memory {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        int closes;

        public PlayerData<Preferences, String> load(String id) {
            started.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Blocked read");
            } catch (InterruptedException error) {
                throw new AssertionError("Interrupted the storage worker", error);
            }
            return super.load(id);
        }

        public void close() { closes++; }
    }

    static void interruptedClose() throws Exception {
        var store = new PendingRead();
        var players = PlayerPersistence.owned(() -> store, Throwable::printStackTrace);
        var reading = players.load("Alice");
        assert store.started.await(5, TimeUnit.SECONDS);
        players.savePreferences("Alice", new Preferences(false));
        var interrupted = CompletableFuture.supplyAsync(() -> {
            Thread.currentThread().interrupt();
            players.close();
            return Thread.interrupted();
        });
        var concurrent = CompletableFuture.runAsync(players::close);
        try {
            CompletableFuture.anyOf(interrupted, concurrent).get(200, TimeUnit.MILLISECONDS);
            throw new AssertionError("Closed before the read finished");
        } catch (TimeoutException expected) {
            // Both callers must wait for the pending write, even on interruption.
        } finally {
            store.release.countDown();
        }
        assert interrupted.get(5, TimeUnit.SECONDS) : "Lost the caller's interrupt";
        concurrent.get(5, TimeUnit.SECONDS);
        assert reading.get().getPreferences().sidebar();
        assert !store.saved.get("Alice").sidebar();
        assert store.closes == 1;
    }

    static void workerClose() throws Exception {
        var store = new PendingRead();
        var players = PlayerPersistence.owned(() -> store, Throwable::printStackTrace);
        var checked = players.load("Alice").thenRun(() -> {
            try {
                players.close();
                throw new AssertionError("Worker must not wait for itself");
            } catch (IllegalStateException expected) {
                players.savePreferences("Alice", new Preferences(false));
            }
        });
        store.release.countDown();
        checked.get(5, TimeUnit.SECONDS);
        players.close();
        assert !store.saved.get("Alice").sidebar();
        assert store.closes == 1;
    }

    static void orderedBurst() throws Exception {
        var started = new CountDownLatch(1);
        var ready = new CountDownLatch(1);
        var store = new Memory() {
            int writes;

            public void saveWelcome(String id, String context, String variant) {
                started.countDown();
                try {
                    if (!ready.await(5, TimeUnit.SECONDS)) throw new AssertionError("Blocked producer");
                } catch (InterruptedException error) {
                    throw new AssertionError(error);
                }
                writes++;
                super.saveWelcome(id, context, variant);
            }
        };
        try (var players = PlayerPersistence.borrowed(store, Throwable::printStackTrace)) {
            players.saveWelcome("Alice", "home", "first");
            assert started.await(5, TimeUnit.SECONDS);
            try {
                for (int i = 0; i < 10_000; i++) players.saveWelcome("Alice", "home", "v" + i);
                players.saveWelcome("Alice", "arena", "guide");
                var before = players.load("Alice");
                players.saveWelcome("Alice", "home", "last");
                for (int i = 0; i < 4092; i++) players.savePreferences("visitor" + i, new Preferences(false));
                try {
                    players.savePreferences("overflow", new Preferences(false));
                    throw new AssertionError("Unbounded queue");
                } catch (RejectedExecutionException expected) {
                    assert !store.saved.containsKey("overflow");
                }
                players.savePreferences("visitor0", new Preferences(true));
                ready.countDown();
                assert before.get().getWelcomes().equals(Map.of("home", "v9999", "arena", "guide"));
            } finally {
                ready.countDown();
            }
        }
        assert store.saved.size() == 4092 && store.saved.get("visitor0").sidebar();
        assert store.writes == 4 : store.writes;
        assert store.load("Alice").getWelcomes().get("home").equals("last");
    }

    static void ownership() throws Exception {
        var host = Thread.currentThread();
        var store = new Memory() {
            int closes;
            Thread opener;
            Thread reader;
            Thread writer;
            Thread closer;

            public PlayerData<Preferences, String> load(String id) {
                reader = Thread.currentThread();
                return super.load(id);
            }

            public void savePreferences(String id, Preferences value) {
                writer = Thread.currentThread();
                super.savePreferences(id, value);
            }

            public void close() {
                closer = Thread.currentThread();
                closes++;
            }
        };
        try (var borrowed = PlayerPersistence.borrowed(store, Throwable::printStackTrace)) {
            borrowed.savePreferences("Alice", new Preferences(false));
        }
        assert store.closes == 0;
        var owned = PlayerPersistence.owned(() -> {
            store.opener = Thread.currentThread();
            return store;
        }, Throwable::printStackTrace);
        try (owned) {
            assert !owned.load("Alice").get().getPreferences().sidebar();
        }
        owned.close();
        assert store.closes == 1;
        for (var thread : new Thread[]{store.opener, store.reader, store.writer, store.closer}) {
            thread.join(5000);
            assert thread != host && !thread.isAlive();
        }
    }
}
