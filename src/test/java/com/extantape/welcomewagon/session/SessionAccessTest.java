package com.extantape.welcomewagon.session;

import com.extantape.welcomewagon.session.SessionAccess.Permission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** K1165: a player who loses welcomewagon.signin loses their browser sessions too. */
class SessionAccessTest {
    @TempDir Path dir;
    final AtomicLong now = new AtomicLong(1_800_000_000_000L);
    final UUID alex = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    final UUID sam = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    /** The server's answers, set by each test. Everyone is whitelisted and unbanned unless a test says otherwise. */
    class Server implements SessionAccess.Facts {
        boolean whitelistOn = true;
        final Set<UUID> notWhitelisted = new HashSet<>(), banned = new HashSet<>();
        /** Online players and whether they hold the permission. Anyone missing is offline. */
        final Map<UUID, Permission> online = new HashMap<>();
        RuntimeException permissionFails;

        public boolean whitelistOn() { return whitelistOn; }
        public boolean whitelisted(UUID u) { return !notWhitelisted.contains(u); }
        public boolean banned(UUID u) { return banned.contains(u); }
        public Permission signIn(UUID u) {
            if (permissionFails != null) throw permissionFails;
            return online.getOrDefault(u, Permission.UNKNOWN);
        }
    }

    SessionStore store() throws Exception { return new SessionStore(dir.resolve("sessions"), now::get); }

    long files() throws Exception { try (Stream<Path> s = Files.list(dir.resolve("sessions"))) { return s.count(); } }

    @Test void aPlayerWhoStillHoldsThePermissionKeepsTheirSession() throws Exception {
        var st = store();
        var c = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var server = new Server();
        server.online.put(alex, Permission.HELD);
        assertTrue(SessionAccess.mayKeep(server, alex));
        assertEquals(0, SessionAccess.endRefused(st, server));
        assertTrue(st.lookup(c.cookie()).isPresent());
    }

    @Test void losingThePermissionEndsEveryOneOfThatPlayersSessionsAndNobodyElses() throws Exception {
        var st = store();
        var a1 = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var a2 = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var s = st.signIn(sam, "Sam", SessionStore.DEFAULT_LIFETIME, null);
        var server = new Server();
        server.online.put(alex, Permission.NOT_HELD);
        server.online.put(sam, Permission.HELD);
        assertFalse(SessionAccess.mayKeep(server, alex));
        assertEquals(2, SessionAccess.endRefused(st, server));
        assertTrue(st.lookup(a1.cookie()).isEmpty());
        assertTrue(st.lookup(a2.cookie()).isEmpty());
        assertTrue(st.lookup(s.cookie()).isPresent());
        assertEquals(1, files(), "Alex's files are gone from disk, so programs reading the folder see no session either");
    }

    @Test void aPlayerOfflineWhenThePermissionGoesLosesTheSessionAtTheFirstCheckOnceItCanBeRead() throws Exception {
        var st = store();
        var c = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var server = new Server();
        // Offline: the server can't read a permission for a player who isn't on (no permission plugin API is used).
        // Whitelist and bans still decide, as before.
        assertTrue(SessionAccess.mayKeep(server, alex));
        assertEquals(0, SessionAccess.endRefused(st, server));
        // They come back on without it: the join check (or the next 30-second check) ends the session.
        server.online.put(alex, Permission.NOT_HELD);
        assertEquals(1, SessionAccess.endRefused(st, server));
        assertTrue(st.lookup(c.cookie()).isEmpty());
    }

    @Test void anOfflinePlayerTakenOffTheWhitelistOrBannedStillLosesTheSession() throws Exception {
        var server = new Server();
        server.notWhitelisted.add(alex);
        server.banned.add(sam);
        assertFalse(SessionAccess.mayKeep(server, alex));
        assertFalse(SessionAccess.mayKeep(server, sam));
        server.notWhitelisted.clear();
        server.banned.clear();
        server.whitelistOn = false;
        assertFalse(SessionAccess.mayKeep(server, alex), "with the whitelist off, nobody keeps a session");
    }

    @Test void sessionsSurviveARestartButARefusedPlayersDoNot() throws Exception {
        var before = store();
        var a = before.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var s = before.signIn(sam, "Sam", SessionStore.DEFAULT_LIFETIME, null);
        // The server restarts: a fresh store over the same folder, as onEnable makes.
        var after = store();
        var server = new Server();
        server.online.put(alex, Permission.NOT_HELD);
        server.online.put(sam, Permission.HELD);
        assertEquals(1, SessionAccess.endRefused(after, server));
        assertTrue(after.lookup(a.cookie()).isEmpty());
        assertTrue(after.lookup(s.cookie()).isPresent());
    }

    @Test void aPermissionCheckThatFailsRefusesAndEndsTheSession() throws Exception {
        var st = store();
        var c = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var server = new Server();
        server.online.put(alex, Permission.HELD);
        server.permissionFails = new IllegalStateException("the permission plugin broke");
        assertFalse(SessionAccess.mayKeep(server, alex), "a check that can't answer never allows");
        assertEquals(1, SessionAccess.endRefused(st, server));
        assertTrue(st.lookup(c.cookie()).isEmpty());
    }

    @Test void noAnswerAtAllIsARefusal() {
        var server = new Server() {
            @Override public Permission signIn(UUID u) { return null; }
        };
        assertFalse(SessionAccess.mayKeep(server, alex));
    }

    @Test void aWhitelistOrBanCheckThatFailsAlsoRefuses() {
        var server = new Server() {
            @Override public boolean banned(UUID u) { throw new IllegalStateException("ban list unreadable"); }
        };
        server.online.put(alex, Permission.HELD);
        assertFalse(SessionAccess.mayKeep(server, alex));
    }
}
