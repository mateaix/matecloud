package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Locale;

/**
 * Pure Java validator, sensitive-input masker, and Playwright/Skill exporter for Browser AI+.
 */
public class BrowserScriptExportDomainService {

    public void validateHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "URL must not be blank");
        }
        String lower = rawUrl.trim().toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Only http/https URLs are permitted in Browser AI+: " + rawUrl);
        }
        if (lower.contains("\r") || lower.contains("\n")) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Control characters are forbidden in URL");
        }
    }

    public String maskSensitiveInput(String selector, String note, String rawValue) {
        if (rawValue == null) return "";
        String hint = ((selector == null ? "" : selector) + " " + (note == null ? "" : note))
                .toLowerCase(Locale.ROOT);
        if (hint.contains("password") || hint.contains("passwd") || hint.contains("secret")
                || hint.contains("token") || hint.contains("apikey") || hint.contains("api_key")) {
            return "***REDACTED***";
        }
        return rawValue;
    }

    public String exportPlaywrightTypeScript(BrowserSessionAggregate session, List<BrowserActionEntity> actions) {
        StringBuilder sb = new StringBuilder();
        sb.append("import { test, expect } from '@playwright/test';\n\n");
        sb.append("test('").append(escapeTs(session.getTitle())).append("', async ({ page }) => {\n");
        sb.append("  await page.goto('").append(escapeTs(session.getStartUrl())).append("');\n");
        for (BrowserActionEntity a : actions) {
            String sel = escapeTs(a.getSelector() == null ? "" : a.getSelector());
            switch (a.getActionType()) {
                case NAVIGATE -> sb.append("  await page.goto('").append(escapeTs(a.getTargetUrl() == null ? "" : a.getTargetUrl())).append("');\n");
                case CLICK -> sb.append("  await page.locator('").append(sel).append("').click();\n");
                case TYPE -> sb.append("  await page.locator('").append(sel).append("').fill('")
                        .append(escapeTs(a.getInputValueMasked() == null ? "" : a.getInputValueMasked())).append("');\n");
                case WAIT -> sb.append("  await page.locator('").append(sel).append("').waitFor();\n");
                case ASSERT -> sb.append("  await expect(page.locator('").append(sel).append("')).toBeVisible();\n");
                case SCREENSHOT -> sb.append("  await page.screenshot({ path: 'step-").append(a.getSeqNo()).append(".png' });\n");
            }
        }
        sb.append("});\n");
        return sb.toString();
    }

    public String exportSkillMarkdown(BrowserSessionAggregate session, List<BrowserActionEntity> actions) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Browser Skill: ").append(session.getTitle()).append("\n\n");
        sb.append("- Start URL: `").append(session.getStartUrl()).append("`\n");
        sb.append("- Viewport: `").append(session.getViewport()).append("`\n\n## Recorded Steps\n");
        for (BrowserActionEntity a : actions) {
            sb.append(a.getSeqNo()).append(". **").append(a.getActionType()).append("**");
            if (a.getSelector() != null && !a.getSelector().isBlank()) {
                sb.append(" `").append(a.getSelector()).append("`");
            }
            if (a.getTargetUrl() != null && !a.getTargetUrl().isBlank()) {
                sb.append(" -> ").append(a.getTargetUrl());
            }
            if (a.getInputValueMasked() != null && !a.getInputValueMasked().isBlank()) {
                sb.append(" value=`").append(a.getInputValueMasked()).append("`");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String escapeTs(String s) {
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "\\n");
    }
}
