package de.hatoka.eos.persistence.capi.usage;

import de.hatoka.eos.persistence.capi.Dao;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

public interface UsageDao extends Dao<UsageKey, UsagePO>
{
    /**
     * @return time of the latest stored usage, empty if nothing is stored
     */
    Optional<Instant> getLastTime();

    /**
     * @return stored usages in the period [from, to) by their time
     */
    Map<Instant, UsagePO> get(Instant from, Instant to);
}
