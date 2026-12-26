package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java CJK-aware keyword & bigram RAG scorer.
 *
 * <p>Weights matches in title (3x), tags (2x), and content (1x) so runbooks
 * rank accurately for both English identifiers ({@code gateway}, {@code Flyway})
 * and Chinese queries ({@code 灰度回滚}, {@code 连接池}).</p>
 */
public class KnowledgeSearchDomainService {

    private static final Pattern ASCII_TOKEN = Pattern.compile("[a-z0-9_.-]{2,}");
    private static final Pattern CJK_RUN = Pattern.compile("[\\u4e00-\\u9fff]{2,}");

    public List<KnowledgeSearchHit> search(List<KnowledgeDocEntity> docs, String query, int topK) {
        if (docs == null || docs.isEmpty() || query == null || query.isBlank()) {
            return List.of();
        }
        Set<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return List.of();
        }
        int limit = Math.max(1, Math.min(topK, 20));
        return docs.stream()
                .filter(KnowledgeDocEntity::isEnabled)
                .map(doc -> scoreDoc(doc, tokens))
                .filter(hit -> hit.score() > 0.0)
                .sorted(Comparator.comparingDouble(KnowledgeSearchHit::score).reversed())
                .limit(limit)
                .toList();
    }

    private KnowledgeSearchHit scoreDoc(KnowledgeDocEntity doc, Set<String> tokens) {
        String title = lower(doc.getTitle());
        String tags = lower(doc.getTags());
        String content = lower(doc.getContent());
        double score = 0.0;
        String firstMatch = null;
        for (String tok : tokens) {
            if (title.contains(tok)) {
                score += 3.0;
                if (firstMatch == null) firstMatch = tok;
            }
            if (tags.contains(tok)) {
                score += 2.0;
                if (firstMatch == null) firstMatch = tok;
            }
            if (content.contains(tok)) {
                score += 1.0;
                if (firstMatch == null) firstMatch = tok;
            }
        }
        double normalized = Math.round((score / (tokens.size() * 3.0)) * 1000.0) / 1000.0;
        String snippet = buildSnippet(doc.getContent(), firstMatch);
        return new KnowledgeSearchHit(doc.getId(), doc.getTitle(), doc.getCategory(), normalized, snippet);
    }

    private static Set<String> tokenize(String raw) {
        String text = raw.toLowerCase(Locale.ROOT);
        Set<String> tokens = new LinkedHashSet<>();
        Matcher ascii = ASCII_TOKEN.matcher(text);
        while (ascii.find()) {
            tokens.add(ascii.group());
        }
        Matcher cjk = CJK_RUN.matcher(text);
        while (cjk.find()) {
            String run = cjk.group();
            if (run.length() <= 3) {
                tokens.add(run);
            }
            for (int i = 0; i < run.length() - 1; i++) {
                tokens.add(run.substring(i, i + 2));
            }
        }
        return tokens;
    }

    private static String buildSnippet(String content, String match) {
        if (content == null || content.isBlank()) return "";
        String flat = content.replace('\n', ' ').trim();
        if (flat.length() <= 180) return flat;
        int pos = match == null ? 0 : flat.toLowerCase(Locale.ROOT).indexOf(match);
        int start = pos < 0 ? 0 : Math.max(0, pos - 40);
        int end = Math.min(flat.length(), start + 180);
        return (start > 0 ? "…" : "") + flat.substring(start, end) + (end < flat.length() ? "…" : "");
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
