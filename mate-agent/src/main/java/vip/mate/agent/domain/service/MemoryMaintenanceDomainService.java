package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryStatsView;
import vip.mate.agent.types.enums.MemoryTier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java domain service for memory statistics and safe duplicate detection.
 * Survivor priority within each duplicate group:
 *   built-in > pinned > highest importance > highest recallCount.
 */
public class MemoryMaintenanceDomainService {

    public MemoryStatsView computeStats(List<AgentMemoryAggregate> items) {
        if (items == null || items.isEmpty()) {
            return new MemoryStatsView(0, 0, 0, 0, 0, 0, 0);
        }
        int pinned = 0;
        int episodic = 0;
        int semantic = 0;
        int procedural = 0;
        int recalls = 0;
        for (AgentMemoryAggregate m : items) {
            if (m.isPinned()) pinned++;
            if (m.getTier() == MemoryTier.EPISODIC) episodic++;
            else if (m.getTier() == MemoryTier.PROCEDURAL) procedural++;
            else semantic++;
            recalls += m.getRecallCount() == null ? 0 : m.getRecallCount();
        }
        int dupCount = findDuplicateMemoriesToRemove(items).size();
        return new MemoryStatsView(items.size(), pinned, episodic, semantic, procedural, recalls, dupCount);
    }

    public List<AgentMemoryAggregate> findDuplicateMemoriesToRemove(List<AgentMemoryAggregate> items) {
        if (items == null || items.size() < 2) {
            return List.of();
        }
        Map<String, List<AgentMemoryAggregate>> groups = new LinkedHashMap<>();
        for (AgentMemoryAggregate m : items) {
            String key = dedupKey(m);
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
        }
        Comparator<AgentMemoryAggregate> survivorOrder = (a, b) -> {
            int cmp = Boolean.compare("0".equals(b.getTenantId()), "0".equals(a.getTenantId()));
            if (cmp != 0) return cmp;
            cmp = Boolean.compare(b.isPinned(), a.isPinned());
            if (cmp != 0) return cmp;
            cmp = Integer.compare(b.getImportance() == null ? 0 : b.getImportance(), a.getImportance() == null ? 0 : a.getImportance());
            if (cmp != 0) return cmp;
            return Integer.compare(b.getRecallCount() == null ? 0 : b.getRecallCount(), a.getRecallCount() == null ? 0 : a.getRecallCount());
        };

        List<AgentMemoryAggregate> removable = new ArrayList<>();
        for (List<AgentMemoryAggregate> group : groups.values()) {
            if (group.size() < 2) continue;
            List<AgentMemoryAggregate> sorted = new ArrayList<>(group);
            sorted.sort(survivorOrder);
            for (int i = 1; i < sorted.size(); i++) {
                AgentMemoryAggregate candidate = sorted.get(i);
                if (!"0".equals(candidate.getTenantId())) {
                    removable.add(candidate);
                }
            }
        }
        return removable;
    }

    private String dedupKey(AgentMemoryAggregate m) {
        String agent = m.getAgentCode() == null ? "*" : m.getAgentCode().trim().toLowerCase(Locale.ROOT);
        String title = m.getTitle() == null ? "" : m.getTitle().trim().toLowerCase(Locale.ROOT);
        String content = m.getContent() == null ? "" : m.getContent().trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return agent + "\n" + title + "\n" + content;
    }
}
