package com.extantape.welcomewagon.session;

import java.io.IOException;
import java.util.UUID;

/**
 * Whether a player may keep a browser session: the whitelist is on, they're on it, they aren't banned, and they haven't
 * lost {@code welcomewagon.signin} (K1165). Anything that can't be answered refuses.
 *
 * <p>Bukkit can only read the permission while the player is online. For an offline player the answer comes from
 * LuckPerms' API through {@link OfflinePermissions} (K1222), asked again at the 30-second check and on every browser
 * visit. Where nothing can be asked (LuckPerms isn't installed, or didn't answer) the answer is UNKNOWN: a session is
 * kept, since the whitelist and bans still decide, but {@link #mayVisit a visit} is refused. There is no setting that
 * lets a visit through without an answer. The permission is also checked the moment a player joins or leaves.
 */
public final class SessionAccess {
    public static final String PERMISSION = "welcomewagon.signin";

    private SessionAccess() {}

    /** What the server can say about {@link #PERMISSION} for a player right now. */
    public enum Permission {
        HELD,
        NOT_HELD,
        /** The player is offline and nothing could say, so it can't be read. */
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

    /**
     * Whether a browser visit may go ahead. Stricter than {@link #mayKeep}: the permission has to be positively held,
     * so an offline player nothing could be asked about is refused (the session file stays).
     */
    public static boolean mayVisit(Facts facts, UUID uuid) {
        try {
            if (!facts.whitelistOn() || !facts.whitelisted(uuid) || facts.banned(uuid)) return false;
            Permission p = facts.signIn(uuid);
            return p == Permission.HELD;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Ends every session whose player {@link #mayKeep may not keep it}, deleting its file. Returns how many ended. */
    public static int endRefused(SessionStore store, Facts facts) throws IOException {
        return store.signOutWhere(uuid -> !mayKeep(facts, uuid));
    }
}
