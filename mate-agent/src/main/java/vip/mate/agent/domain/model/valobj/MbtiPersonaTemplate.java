package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record MbtiPersonaTemplate(
        String code,
        String name,
        String tagline,
        String stylePrompt,
        List<String> traits
) {
}
