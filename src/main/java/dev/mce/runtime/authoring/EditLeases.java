package dev.mce.runtime.authoring;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * One editor per project (D3): a lease that lasts 2 minutes and is renewed by the editor every
 * 30 s. In memory: a restart frees all leases, which matches their short life anyway.
 */
public final class EditLeases {
    public static final long LEASE_MS = 120_000;

    public record Lease(UUID owner, String ownerName, long expires) {}

    private final Map<String, Lease> leases = new HashMap<>();
    private final LongSupplier clock;

    public EditLeases(LongSupplier clock) {
        this.clock = clock;
    }

    /** Takes or renews the lease; empty on success, otherwise the current holder. */
    public Optional<Lease> acquire(String project, UUID player, String name) {
        long now = clock.getAsLong();
        Lease cur = leases.get(project);
        if (cur != null && cur.expires() > now && !cur.owner().equals(player)) return Optional.of(cur);
        leases.put(project, new Lease(player, name, now + LEASE_MS));
        return Optional.empty();
    }

    public boolean holds(String project, UUID player) {
        Lease cur = leases.get(project);
        return cur != null && cur.owner().equals(player) && cur.expires() > clock.getAsLong();
    }

    public void release(String project, UUID player) {
        Lease cur = leases.get(project);
        if (cur != null && cur.owner().equals(player)) leases.remove(project);
    }

    public void force(String project) {
        leases.remove(project);
    }

    public Optional<Lease> holder(String project) {
        Lease cur = leases.get(project);
        return cur != null && cur.expires() > clock.getAsLong() ? Optional.of(cur) : Optional.empty();
    }
}
