package com.extantape.welcomewagon.session;

import com.extantape.welcomewagon.session.SessionAccess.Permission;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * What a permission plugin says about {@code welcomewagon.signin} for a player who is offline (K1222). Bukkit can only
 * answer for online players, so this asks the permission plugin's own API, through a {@link Reader}. Today that is
 * LuckPerms; when it isn't installed there is no reader, and nothing here can be answered.
 *
 * <p>Answers are kept in memory for {@link #MAX_AGE}, so a check that has to be quick (the plugin's server thread) reads
 * the last answer, and the 30-second check and every browser visit ask again first. An answer that can't be read, or that
 * is too old, is {@link Permission#UNKNOWN}, never a yes. Nothing is written anywhere.
 */
public final class OfflinePermissions {
    /** A kept answer older than this is ignored. Two missed 30-second checks. */
    public static final Duration MAX_AGE = Duration.ofSeconds(90);

    /** Reads the permission from the permission plugin. Completes with UNKNOWN when the plugin has no opinion at all. */
    public interface Reader {
        CompletableFuture<Permission> read(UUID uuid);
    }

    private record Answer(Permission permission, long at) {}

    private final Reader reader;
    private final LongSupplier clockMillis;
    private final Executor serverThread;
    private final Predicate<UUID> heldByDefault;
    private final Map<UUID, Answer> kept = new ConcurrentHashMap<>();

    /**
     * @param reader        the permission plugin, or null when there isn't one
     * @param serverThread  runs the callback that reads server state; the plugin passes its scheduler
     * @param heldByDefault what the plugin's default says when the permission plugin has no opinion: the permission is
     *                      {@code default: op}, so an operator holds it. Called on {@code serverThread}.
     */
    public OfflinePermissions(Reader reader, LongSupplier clockMillis, Executor serverThread, Predicate<UUID> heldByDefault) {
        this.reader = reader;
        this.clockMillis = clockMillis;
        this.serverThread = serverThread;
        this.heldByDefault = heldByDefault;
    }

    /** Whether a permission plugin can be asked at all. */
    public boolean available() { return reader != null; }

    /** The last answer for this player, or UNKNOWN when there is none, it's too old or nothing can be asked. */
    public Permission last(UUID uuid) {
        Answer a = kept.get(uuid);
        if (a == null || clockMillis.getAsLong() - a.at > MAX_AGE.toMillis()) return Permission.UNKNOWN;
        return a.permission;
    }

    /** Forgets a player, for when they're online and Bukkit answers directly. */
    public void forget(UUID uuid) { kept.remove(uuid); }

    /**
     * Asks the permission plugin now. Completes with HELD or NOT_HELD and keeps the answer; fails when nothing can be
     * asked or the plugin couldn't answer, which callers treat as no answer.
     */
    public CompletableFuture<Permission> refresh(UUID uuid) {
        if (reader == null) return CompletableFuture.failedFuture(new IllegalStateException("No permission plugin to ask"));
        CompletableFuture<Permission> asked;
        try {
            asked = reader.read(uuid);
        } catch (RuntimeException | LinkageError e) {
            return CompletableFuture.failedFuture(e);
        }
        CompletableFuture<Permission> out = new CompletableFuture<>();
        asked.whenComplete((p, err) -> {
            if (err != null || p == null) { out.completeExceptionally(err != null ? err : new IllegalStateException("No answer")); return; }
            try {
                serverThread.execute(() -> {
                    try {
                        Permission settled = p != Permission.UNKNOWN ? p : (heldByDefault.test(uuid) ? Permission.HELD : Permission.NOT_HELD);
                        kept.put(uuid, new Answer(settled, clockMillis.getAsLong()));
                        out.complete(settled);
                    } catch (RuntimeException e) {
                        out.completeExceptionally(e);
                    }
                });
            } catch (RuntimeException e) {
                out.completeExceptionally(e);
            }
        });
        return out;
    }
}
