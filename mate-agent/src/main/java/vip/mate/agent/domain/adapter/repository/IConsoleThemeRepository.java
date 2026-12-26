package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ConsoleThemeAggregate;

import java.util.List;
import java.util.Optional;

public interface IConsoleThemeRepository {
    Optional<ConsoleThemeAggregate> findById(String id);
    Optional<ConsoleThemeAggregate> findByCode(String themeCode);
    List<ConsoleThemeAggregate> findVisible(String tenantId);
    void save(ConsoleThemeAggregate theme);
    void update(ConsoleThemeAggregate theme);
    void deleteById(String id);
}
