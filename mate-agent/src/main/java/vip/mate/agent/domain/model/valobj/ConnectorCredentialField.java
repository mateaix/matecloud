package vip.mate.agent.domain.model.valobj;

import java.util.List;

/**
 * Dynamic schema field descriptor rendered by connector configuration drawers.
 * Supported types: text, password, url, tags, select.
 */
public record ConnectorCredentialField(
        String key,
        String label,
        String labelZh,
        String type,
        boolean required,
        boolean secret,
        String placeholder,
        String defaultValue,
        String helpText,
        List<String> options
) {
    public ConnectorCredentialField(String key, String label, String labelZh, String type,
                                    boolean required, boolean secret, String placeholder,
                                    String defaultValue, String helpText) {
        this(key, label, labelZh, type, required, secret, placeholder, defaultValue, helpText, List.of());
    }
}
