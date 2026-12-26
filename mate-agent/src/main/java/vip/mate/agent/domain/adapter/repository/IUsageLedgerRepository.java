package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.entity.UsageLedgerEntry;

import java.util.List;

public interface IUsageLedgerRepository {
    List<UsageLedgerEntry> findByTenant(String tenantId, int limit);
    void save(UsageLedgerEntry entry);
}
