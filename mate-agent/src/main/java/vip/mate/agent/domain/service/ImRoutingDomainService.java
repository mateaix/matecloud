package vip.mate.agent.domain.service;

import vip.mate.agent.types.enums.ImInboundChannel;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java routing & deduplication helper for the unified 7-channel IM inbound gateway.
 */
public class ImRoutingDomainService {

    public static final String DEFAULT_AGENT = "dev-delivery-team";
    private static final Pattern MENTION = Pattern.compile("(?:^|\\s)@([a-z0-9][a-z0-9_-]{1,62})");
    private static final Pattern SLASH = Pattern.compile("^/([a-z0-9][a-z0-9_-]{1,62})(?:\\s|$)");

    public String resolveTargetAgent(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return DEFAULT_AGENT;
        }
        String trimmed = rawText.trim();
        Matcher sm = SLASH.matcher(trimmed);
        if (sm.find()) {
            return sm.group(1);
        }
        Matcher mm = MENTION.matcher(trimmed);
        if (mm.find()) {
            return mm.group(1);
        }
        return DEFAULT_AGENT;
    }

    public String dedupKey(ImInboundChannel channel, String externalMsgId) {
        return (channel == null ? "UNKNOWN" : channel.name()) + ":" + (externalMsgId == null ? "" : externalMsgId.trim());
    }
}
