package com.extantape.welcomewagon.session;

import com.extantape.welcomewagon.session.SessionAccess.Permission;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.util.Tristate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Reads {@code welcomewagon.signin} from LuckPerms for any player, online or not (K1222). This is the only class that
 * touches LuckPerms' classes, and the plugin loads it only after finding LuckPerms is installed, so a server without
 * LuckPerms never needs them.
 */
public final class LuckPermsReader implements OfflinePermissions.Reader {
    private final LuckPerms api;

    public LuckPermsReader(LuckPerms api) { this.api = api; }

    @Override
    public CompletableFuture<Permission> read(UUID uuid) {
        // loadUser answers from LuckPerms' own cache for a loaded user and from its storage otherwise, off the server thread.
        return api.getUserManager().loadUser(uuid).thenApply(user -> {
            Tristate t = user.getCachedData().getPermissionData(api.getContextManager().getStaticQueryOptions())
                    .checkPermission(SessionAccess.PERMISSION);
            return switch (t) {
                case TRUE -> Permission.HELD;
                case FALSE -> Permission.NOT_HELD;
                case UNDEFINED -> Permission.UNKNOWN;
            };
        });
    }
}
