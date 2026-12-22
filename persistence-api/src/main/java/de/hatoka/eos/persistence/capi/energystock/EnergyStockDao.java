package de.hatoka.eos.persistence.capi.energystock;

import de.hatoka.eos.persistence.capi.Dao;

import java.time.Instant;
import java.util.Optional;

public interface EnergyStockDao extends Dao<EnergyStockKey, EnergyStockPO>
{
    /**
     * @return time of the latest stored price, empty if nothing is stored
     */
    Optional<Instant> getLastTime();
}
