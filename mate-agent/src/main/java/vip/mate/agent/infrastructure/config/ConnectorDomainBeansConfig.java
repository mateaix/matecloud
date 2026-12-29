package vip.mate.agent.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.domain.service.ConnectorSpecFingerprintService;

@Configuration
public class ConnectorDomainBeansConfig {

    @Bean
    public ConnectorCatalogDomainService connectorCatalogDomainService() {
        return new ConnectorCatalogDomainService();
    }

    @Bean
    public ConnectorSecurityPolicyService connectorSecurityPolicyService() {
        return new ConnectorSecurityPolicyService();
    }

    @Bean
    public ConnectorSpecFingerprintService connectorSpecFingerprintService() {
        return new ConnectorSpecFingerprintService();
    }
}
