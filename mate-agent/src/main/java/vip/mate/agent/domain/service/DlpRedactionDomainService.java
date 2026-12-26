package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.DlpRedactionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java DLP redaction engine for secrets, tokens, private keys, and PII.
 */
public class DlpRedactionDomainService {

    private record Rule(String name, Pattern pattern, String replacement) {}

    private static final List<Rule> RULES = List.of(
            new Rule("PEM_PRIVATE_KEY",
                    Pattern.compile("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----"),
                    "[REDACTED_PRIVATE_KEY]"),
            new Rule("BEARER_JWT",
                    Pattern.compile("(?i)(bearer\\s+)eyJ[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+"),
                    "$1[REDACTED_JWT]"),
            new Rule("OPENAI_OR_ANTHROPIC_KEY",
                    Pattern.compile("\\bsk-(?:ant-)?[a-zA-Z0-9_-]{16,}\\b"),
                    "[REDACTED_API_KEY]"),
            new Rule("GITHUB_TOKEN",
                    Pattern.compile("\\b(?:ghp_[a-zA-Z0-9]{20,}|github_pat_[a-zA-Z0-9_]{20,})\\b"),
                    "[REDACTED_GH_TOKEN]"),
            new Rule("AWS_ACCESS_KEY",
                    Pattern.compile("\\bAKIA[0-9A-Z]{16}\\b"),
                    "[REDACTED_AWS_KEY]"),
            new Rule("PASSWORD_KV",
                    Pattern.compile("(?i)(password|passwd|pwd)\\s*([:=])\\s*([^\\s,;\"']+)"),
                    "$1$2[REDACTED_SECRET]"),
            new Rule("CN_ID_CARD",
                    Pattern.compile("\\b[1-9]\\d{5}(?:19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx]\\b"),
                    "[REDACTED_CN_ID]"),
            new Rule("CN_MOBILE",
                    Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)"),
                    "[REDACTED_PHONE]")
    );

    public DlpRedactionResult redact(String input) {
        if (input == null || input.isEmpty()) {
            return new DlpRedactionResult("", 0, List.of());
        }
        String text = input;
        int totalHits = 0;
        List<String> matched = new ArrayList<>();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            int ruleHits = 0;
            StringBuffer sb = new StringBuffer();
            while (matcher.find()) {
                ruleHits++;
                matcher.appendReplacement(sb, rule.replacement());
            }
            if (ruleHits > 0) {
                matcher.appendTail(sb);
                text = sb.toString();
                totalHits += ruleHits;
                matched.add(rule.name());
            }
        }
        return new DlpRedactionResult(text, totalHits, matched);
    }
}
