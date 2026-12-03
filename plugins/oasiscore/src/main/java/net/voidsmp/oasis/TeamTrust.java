package net.voidsmp.oasis;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import me.ryanhamshire.GriefPrevention.Claim;
import me.ryanhamshire.GriefPrevention.ClaimPermission;
import me.ryanhamshire.GriefPrevention.DataStore;
import me.ryanhamshire.GriefPrevention.GriefPrevention;

/**
 * Grants and revokes GriefPrevention build trust for teammates on the team leader's claims. Only loaded when
 * GriefPrevention is enabled, so the rest of OasisCore never touches its classes.
 * <p>
 * Every grant made here is recorded as "claimId:memberUuid". Only recorded grants are ever revoked, so trust the
 * leader gave by hand with /trust is left alone.
 */
final class TeamTrust {

    private static DataStore store() {
        GriefPrevention gp = GriefPrevention.instance;
        return gp == null ? null : gp.dataStore;
    }

    /**
     * Brings the leader's claims in line with the team: when {@code enabled}, every member other than the leader
     * has build trust on each claim; otherwise every grant recorded in {@code granted} is removed.
     * The {@code granted} set is updated in place.
     */
    static void sync(UUID leader, Set<UUID> members, boolean enabled, Set<String> granted) {
        DataStore store = store();
        if (store == null) {
            return;
        }
        Set<String> wanted = new HashSet<>();
        if (enabled) {
            for (Claim claim : store.getPlayerData(leader).getClaims()) {
                if (claim == null || !claim.inDataStore || !leader.equals(claim.getOwnerID())) {
                    continue;
                }
                boolean changed = false;
                for (UUID member : members) {
                    if (member.equals(leader)) {
                        continue;
                    }
                    String key = claim.getID() + ":" + member;
                    if (granted.contains(key)) {
                        wanted.add(key);
                        continue;
                    }
                    if (claim.getPermission(member.toString()) == null) {
                        claim.setPermission(member.toString(), ClaimPermission.Build);
                        granted.add(key);
                        wanted.add(key);
                        changed = true;
                    }
                }
                if (changed) {
                    store.saveClaim(claim);
                }
            }
        }
        for (String key : new HashSet<>(granted)) {
            if (wanted.contains(key)) {
                continue;
            }
            granted.remove(key);
            int split = key.indexOf(':');
            if (split <= 0) {
                continue;
            }
            Claim claim;
            try {
                claim = store.getClaim(Long.parseLong(key.substring(0, split)));
            } catch (NumberFormatException e) {
                continue;
            }
            String member = key.substring(split + 1);
            if (claim != null && claim.getPermission(member) == ClaimPermission.Build) {
                claim.dropPermission(member);
                store.saveClaim(claim);
            }
        }
    }
}
