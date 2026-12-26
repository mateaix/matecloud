package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.valobj.MemoryRecallHit;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java hybrid memory scorer: CJK/EN lexical match + importance + recency decay + pinned boost.
 */
public class MemoryRetrievalDomainService {

    private static final Pattern ASCII = Pattern.compile("[a-z0-9_.-]{2,}");
    private static final Pattern CJK = Pattern.compile("[\\u4e00-\\u9fff]{2,}");

    public List<MemoryRecallHit> recall(List<AgentMemoryAggregate> memories, String query, int topK) {
        if (memories == null || memories.isEmpty()) return List.of();
        int limit = Math.max(1, Math.min(topK, 30));
        Set<String> tokens = tokenize(query == null ? "" : query);
        LocalDateTime now = LocalDateTime.now();
        return memories.stream()
                .map(m -> score(m, tokens, now))
                .filter(h -> h.score() > 0.0 || h.pinned())
                .sorted(Comparator.comparingDouble(MemoryRecallHit::score).reversed())
                .limit(limit)
                .toList();
    }

    private MemoryRecallHit score(AgentMemoryAggregate m, Set<String> tokens, LocalDateTime now) {
        double lexical = 0.0;
        if (!tokens.isEmpty()) {
            String title = lower(m.getTitle());
            String tags = lower(m.getTags());
            String content = lower(m.getContent());
            for (String tok : tokens) {
                if (title.contains(tok)) lexical += 3.0;
                if (tags.contains(tok)) lexical += 2.0;
                if (content.contains(tok)) lexical += 1.0;
            }
            lexical = lexical / (tokens.size() * 3.0);
        }
        double importance = ((m.getImportance() == null ? 5 : m.getImportance()) / 10.0) * 0.35;
        double recency = 0.15;
        if (m.getLastRecalledAt() != null) {
            long days = Math.max(0, Duration.between(m.getLastRecalledAt(), now).toDays());
            recency = 0.15 / (1.0 + days * 0.1);
        }
        double pinnedBoost = m.isPinned() ? 0.5 : 0.0;
        double total = (tokens.isEmpty() ? 0.0 : lexical * 2.0) + importance + recency + pinnedBoost;
        if (!tokens.isEmpty() && lexical == 0.0 && !m.isPinned()) {
            total = 0.0;
        }
        return new MemoryRecallHit(m.getId(), m.getAgentCode(), m.getTier(), m.getTitle(),
                Math.round(total * 1000.0) / 1000.0, m.getContent(), m.isPinned());
    }

    private static Set<String> tokenize(String raw) {
        String text = raw.toLowerCase(Locale.ROOT);
        Set<String> out = new LinkedHashSet<>();
        Matcher a = ASCII.matcher(text);
        while (a.find()) out.add(a.group());
        Matcher c = CJK.matcher(text);
        while (c.find()) {
            String run = c.group();
            if (run.length() <= 3) out.add(run);
            for (int i = 0; i < run.length() - 1; i++) out.add(run.substring(i, i + 2));
        }
        return out;
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
