package com.extantape.welcomewagon.web;

import com.extantape.welcomewagon.invite.Invite;
import com.extantape.welcomewagon.setup.SafeSetup;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** What the web page needs from the server. The plugin does these on the server thread; tests use a fake. */
public interface Gate {
    /** Whitelists a redeemed invite's player and tells other plugins. True once done. */
    CompletableFuture<Boolean> admit(Invite invite);

    /**
     * Whether this player may have a browser session right now: whitelisted, not banned, and still holding
     * {@code welcomewagon.signin} where the server can read it (see {@code SessionAccess}). Asked on every use of a session.
     * False is a clear no; a future that fails or doesn't finish in time is no answer, and the page refuses either way.
     */
    CompletableFuture<Boolean> mayHaveSession(UUID uuid);

    /** Whether a part may run right now. Rechecked on every request, so turning the whitelist off takes effect at once. */
    boolean allowed(SafeSetup.Part part);
}
