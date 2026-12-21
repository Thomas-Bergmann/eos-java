package de.hatoka.eos.persistence.capi.usage;

import de.hatoka.eos.persistence.capi.Dao;

import java.time.Instant;
import java.util.Optional;

public interface UsageDao extends Dao<UsageKey, UsagePO>
{
    /**
     * @return time of the latest stored usage, empty if nothing is stored
     */
    Optional<Instant> getLastTime();
}
