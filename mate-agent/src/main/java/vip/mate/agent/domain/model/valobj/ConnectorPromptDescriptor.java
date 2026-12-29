package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record ConnectorPromptDescriptor(
        String name,
        String description,
        List<String> argumentNames
) {
    public ConnectorPromptDescriptor {
        description = description == null ? "" : description;
        argumentNames = argumentNames == null ? List.of() : List.copyOf(argumentNames);
    }
}
