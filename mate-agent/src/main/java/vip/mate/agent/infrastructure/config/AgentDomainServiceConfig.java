package vip.mate.agent.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vip.mate.agent.domain.service.AcpProtocolDomainService;
import vip.mate.agent.domain.service.AttachmentPolicyDomainService;
import vip.mate.agent.domain.service.AutoScalingPolicyDomainService;
import vip.mate.agent.domain.service.BridgeFederationDomainService;
import vip.mate.agent.domain.service.BrowserScriptExportDomainService;
import vip.mate.agent.domain.service.ControlPlaneIntentDomainService;
import vip.mate.agent.domain.service.CronScheduleDomainService;
import vip.mate.agent.domain.service.DlpRedactionDomainService;
import vip.mate.agent.domain.service.ImRoutingDomainService;
import vip.mate.agent.domain.service.KnowledgeSearchDomainService;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.domain.service.MemoryMaintenanceDomainService;
import vip.mate.agent.domain.service.MemoryRetrievalDomainService;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.PluginManifestDomainService;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.domain.service.SkillDistillationDomainService;
import vip.mate.agent.domain.service.SloRollbackPolicyService;
import vip.mate.agent.domain.service.TerminalAssistantDomainService;
import vip.mate.agent.domain.service.ThemeManifestDomainService;
import vip.mate.agent.domain.service.UsageAnalyticsDomainService;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;

@Configuration
public class AgentDomainServiceConfig {

    @Bean
    public PayloadOffloadDomainService payloadOffloadDomainService() {
        return new PayloadOffloadDomainService();
    }

    @Bean
    public ToolGovernanceDomainService toolGovernanceDomainService() {
        return new ToolGovernanceDomainService();
    }

    @Bean
    public SandboxCommandPolicyService sandboxCommandPolicyService() {
        return new SandboxCommandPolicyService();
    }

    @Bean
    public SloRollbackPolicyService sloRollbackPolicyService() {
        return new SloRollbackPolicyService();
    }

    @Bean
    public KnowledgeSearchDomainService knowledgeSearchDomainService() {
        return new KnowledgeSearchDomainService();
    }

    @Bean
    public CronScheduleDomainService cronScheduleDomainService() {
        return new CronScheduleDomainService();
    }

    @Bean
    public MemoryRetrievalDomainService memoryRetrievalDomainService() {
        return new MemoryRetrievalDomainService();
    }

    @Bean
    public MemoryMaintenanceDomainService memoryMaintenanceDomainService() {
        return new MemoryMaintenanceDomainService();
    }

    @Bean
    public MbtiPersonaCatalogService mbtiPersonaCatalogService() {
        return new MbtiPersonaCatalogService();
    }

    @Bean
    public BridgeFederationDomainService bridgeFederationDomainService() {
        return new BridgeFederationDomainService();
    }

    @Bean
    public SkillDistillationDomainService skillDistillationDomainService() {
        return new SkillDistillationDomainService();
    }

    @Bean
    public BrowserScriptExportDomainService browserScriptExportDomainService() {
        return new BrowserScriptExportDomainService();
    }

    @Bean
    public TerminalAssistantDomainService terminalAssistantDomainService(SandboxCommandPolicyService policyService) {
        return new TerminalAssistantDomainService(policyService);
    }

    @Bean
    public PluginManifestDomainService pluginManifestDomainService() {
        return new PluginManifestDomainService();
    }

    @Bean
    public ThemeManifestDomainService themeManifestDomainService() {
        return new ThemeManifestDomainService();
    }

    @Bean
    public AcpProtocolDomainService acpProtocolDomainService() {
        return new AcpProtocolDomainService();
    }

    @Bean
    public AutoScalingPolicyDomainService autoScalingPolicyDomainService() {
        return new AutoScalingPolicyDomainService();
    }

    @Bean
    public ImRoutingDomainService imRoutingDomainService() {
        return new ImRoutingDomainService();
    }

    @Bean
    public UsageAnalyticsDomainService usageAnalyticsDomainService() {
        return new UsageAnalyticsDomainService();
    }

    @Bean
    public AttachmentPolicyDomainService attachmentPolicyDomainService() {
        return new AttachmentPolicyDomainService();
    }

    @Bean
    public ControlPlaneIntentDomainService controlPlaneIntentDomainService() {
        return new ControlPlaneIntentDomainService();
    }

    @Bean
    public DlpRedactionDomainService dlpRedactionDomainService() {
        return new DlpRedactionDomainService();
    }

    @Bean
    public LlmProviderCatalogDomainService llmProviderCatalogDomainService() {
        return new LlmProviderCatalogDomainService();
    }

    @Bean
    public LlmModelCapabilityClassifier llmModelCapabilityClassifier() {
        return new LlmModelCapabilityClassifier();
    }

    @Bean
    public LlmHealthRegistry llmHealthRegistry() {
        return new LlmHealthRegistry();
    }
}
