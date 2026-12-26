package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record DlpRedactionResult(String redactedText, int hitCount, List<String> matchedRules) {
}
