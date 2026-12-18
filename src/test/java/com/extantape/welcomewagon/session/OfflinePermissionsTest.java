package com.extantape.welcomewagon.session;

import com.extantape.welcomewagon.session.SessionAccess.Permission;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** K1222: LuckPerms' answer for a player who is offline ends their browser sessions within a check or two. */
class OfflinePermissionsTest {
    @TempDir Path dir;
    final AtomicLong now = new AtomicLong(1_800_000_000_000L);
    final UUID alex = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    final UUID sam = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    /** A stand-in for LuckPerms: answers what each test sets, or fails. */
    static class FakeLuckPerms implements OfflinePermissions.Reader {
        final Map<UUID, Permission> says = new HashMap<>();
        boolean fails;
        int asked;
        public CompletableFuture<Permission> read(UUID u) {
            asked++;
            if (fails) return CompletableFuture.failedFuture(new IllegalStateException("storage unreachable"));
            return CompletableFuture.completedFuture(says.getOrDefault(u, Permission.UNKNOWN));
        }
    }

    /** The server: everyone is offline, whitelisted and unbanned unless a test says otherwise. */
    class Server implements SessionAccess.Facts {
        final OfflinePermissions offline;
        final Set<UUID> banned = new HashSet<>();
        Server(OfflinePermissions offline) { this.offline = offline; }
        public boolean whitelistOn() { return true; }
        public boolean whitelisted(UUID u) { return true; }
        public boolean banned(UUID u) { return banned.contains(u); }
        public Permission signIn(UUID u) { return offline.last(u); }
    }

    OfflinePermissions with(OfflinePermissions.Reader r, java.util.function.Predicate<UUID> op) {
        return new OfflinePermissions(r, now::get, Runnable::run, op);
    }

    SessionStore store() throws Exception { return new SessionStore(dir.resolve("sessions"), now::get); }

    @Test void anOfflinePlayerWhoLosesThePermissionLosesTheirSessionsAtTheNextCheck() throws Exception {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.HELD);
        lp.says.put(sam, Permission.HELD);
        var offline = with(lp, u -> false);
        var server = new Server(offline);
        var st = store();
        var a = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        var s = st.signIn(sam, "Sam", SessionStore.DEFAULT_LIFETIME, null);

        for (UUID u : st.players()) offline.refresh(u).join();
        assertEquals(0, SessionAccess.endRefused(st, server));

        lp.says.put(alex, Permission.NOT_HELD);   // taken away while Alex is offline
        now.addAndGet(30_000);
        for (UUID u : st.players()) offline.refresh(u).join();
        assertEquals(1, SessionAccess.endRefused(st, server));
        assertTrue(st.lookup(a.cookie()).isEmpty(), "Alex's session is gone");
        assertTrue(st.lookup(s.cookie()).isPresent(), "Sam, who still holds it, keeps theirs");
    }

    @Test void anAnswerOfNoOpinionMeansTheDefault_whichIsOpOnly() {
        var lp = new FakeLuckPerms();   // says nothing about anyone
        var offline = with(lp, u -> u.equals(alex));   // Alex is an operator
        assertEquals(Permission.HELD, offline.refresh(alex).join());
        assertEquals(Permission.NOT_HELD, offline.refresh(sam).join());
        assertEquals(Permission.NOT_HELD, offline.last(sam));
    }

    @Test void anAnswerGoesStaleAndThenCountsAsNoAnswer() {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.NOT_HELD);
        var offline = with(lp, u -> false);
        offline.refresh(alex).join();
        assertEquals(Permission.NOT_HELD, offline.last(alex));
        now.addAndGet(OfflinePermissions.MAX_AGE.toMillis() + 1);
        assertEquals(Permission.UNKNOWN, offline.last(alex), "an old answer is never used");
    }

    @Test void luckPermsFailingIsNoAnswerAndNeverAYes() throws Exception {
        var lp = new FakeLuckPerms();
        lp.fails = true;
        var offline = with(lp, u -> true);
        assertTrue(assertThrows(java.util.concurrent.CompletionException.class, () -> offline.refresh(alex).join()).getCause() instanceof IllegalStateException);
        var server = new Server(offline);
        var st = store();
        var c = st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        assertFalse(SessionAccess.mayVisit(server, alex), "a visit with no answer is refused");
        assertEquals(0, SessionAccess.endRefused(st, server), "a hiccup doesn't sign anyone out");
        assertTrue(st.lookup(c.cookie()).isPresent());
    }

    @Test void withoutLuckPermsNothingCanBeAskedAndAnOfflineVisitIsRefused() throws Exception {
        var offline = with(null, u -> true);
        assertFalse(offline.available());
        assertThrows(java.util.concurrent.CompletionException.class, () -> offline.refresh(alex).join());
        var server = new Server(offline);
        assertEquals(Permission.UNKNOWN, offline.last(alex));
        assertFalse(SessionAccess.mayVisit(server, alex), "LuckPerms missing: the visit is refused");
        assertTrue(SessionAccess.mayKeep(server, alex), "the session file isn't deleted for that alone");
    }

    @Test void aBanStillEndsTheSessionWhateverLuckPermsSays() throws Exception {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.HELD);
        var offline = with(lp, u -> false);
        var server = new Server(offline);
        var st = store();
        st.signIn(alex, "Alex", SessionStore.DEFAULT_LIFETIME, null);
        offline.refresh(alex).join();
        server.banned.add(alex);
        assertFalse(SessionAccess.mayVisit(server, alex));
        assertEquals(1, SessionAccess.endRefused(st, server));
    }

    @Test void aVisitIsAllowedOnlyOnAFreshYes() {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.HELD);
        var offline = with(lp, u -> false);
        var server = new Server(offline);
        assertFalse(SessionAccess.mayVisit(server, alex), "no answer yet");
        offline.refresh(alex).join();
        assertTrue(SessionAccess.mayVisit(server, alex));
        now.addAndGet(OfflinePermissions.MAX_AGE.toMillis() + 1);
        assertFalse(SessionAccess.mayVisit(server, alex), "the yes went stale");
    }

    @Test void forgettingAPlayerDropsTheirAnswer() {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.HELD);
        var offline = with(lp, u -> false);
        offline.refresh(alex).join();
        offline.forget(alex);
        assertEquals(Permission.UNKNOWN, offline.last(alex));
    }

    @Test void theWorkIsDoneOnTheServerThread() {
        var lp = new FakeLuckPerms();
        lp.says.put(alex, Permission.HELD);
        var queued = new java.util.ArrayList<Runnable>();
        var offline = new OfflinePermissions(lp, now::get, queued::add, u -> false);
        var f = offline.refresh(alex);
        assertFalse(f.isDone(), "the answer is recorded when the server thread gets to it");
        assertEquals(Permission.UNKNOWN, offline.last(alex));
        queued.forEach(Runnable::run);
        assertEquals(Permission.HELD, f.join());
    }
}
