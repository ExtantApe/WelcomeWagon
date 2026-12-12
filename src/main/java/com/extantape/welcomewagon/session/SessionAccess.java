package com.extantape.welcomewagon.session;

import java.io.IOException;
import java.util.UUID;

/**
 * Whether a player may keep a browser session: the whitelist is on, they're on it, they aren't banned, and they haven't
 * lost {@code welcomewagon.signin} (K1165). Anything that can't be answered refuses.
 *
 * <p>The permission can only be read while the player is online, since WelcomeWagon uses no permission plugin's API.
 * For an offline player the whitelist and bans decide, as before, and the permission is checked the moment they're
 * back: on joining, on leaving, at the 30-second check and whenever the browser uses the session.
 */
public final class SessionAccess {
    public static final String PERMISSION = "welcomewagon.signin";

    private SessionAccess() {}

    /** What the server can say about {@link #PERMISSION} for a player right now. */
    public enum Permission {
        HELD,
        NOT_HELD,
        /** The player is offline, so the server can't read it. */
        UNKNOWN
    }

    /** The server's answers. The plugin reads them from Bukkit on the server thread; tests use a fake. */
    public interface Facts {
        boolean whitelistOn();
        boolean whitelisted(UUID uuid);
        boolean banned(UUID uuid);
        Permission signIn(UUID uuid);
    }

    /** True only when every answer says yes. A check that throws, or gives no answer, is a no. */
    public static boolean mayKeep(Facts facts, UUID uuid) {
        try {
            if (!facts.whitelistOn() || !facts.whitelisted(uuid) || facts.banned(uuid)) return false;
            Permission p = facts.signIn(uuid);
            return p == Permission.HELD || p == Permission.UNKNOWN;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Ends every session whose player {@link #mayKeep may not keep it}, deleting its file. Returns how many ended. */
    public static int endRefused(SessionStore store, Facts facts) throws IOException {
        return store.signOutWhere(uuid -> !mayKeep(facts, uuid));
    }
}
