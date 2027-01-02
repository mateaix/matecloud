package vip.mate.starter.rebac.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import vip.mate.api.authz.service.IRpcAuthzService;
import vip.mate.starter.rebac.aspect.RebacCheckAspect;
import vip.mate.starter.rebac.client.DubboRebacClientAdapter;
import vip.mate.starter.rebac.client.LocalRebacClientAdapter;
import vip.mate.starter.rebac.client.RebacClientPort;
import vip.mate.starter.rebac.context.DefaultRebacSubjectResolver;
import vip.mate.starter.rebac.context.RebacSubjectResolver;
import vip.mate.starter.rebac.core.RebacTemplate;
import vip.mate.starter.rebac.datascope.RebacListFilterAspect;
import vip.mate.starter.rebac.datascope.RebacListFilterInterceptor;
import vip.mate.starter.rebac.datascope.RebacPageFetcher;

/**
 * Plug-and-play auto-configuration for {@code mate-rebac-starter} (RFC-065 v2).
 *
 * <p>Disabled by default ({@code mate.rebac.enabled=false}). Supports both microservice
 * ({@code mate.rpc.mode=dubbo}) and monolith ({@code mate.rpc.mode=local}) topologies.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(RebacProperties.class)
public class RebacAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RebacClientPort.class)
    @ConditionalOnProperty(name = "mate.rpc.mode", havingValue = "dubbo", matchIfMissing = true)
    public RebacClientPort dubboRebacClientAdapter() {
        return new DubboRebacClientAdapter();
    }

    @Bean
    @ConditionalOnMissingBean(RebacClientPort.class)
    @ConditionalOnProperty(name = "mate.rpc.mode", havingValue = "local")
    public RebacClientPort localRebacClientAdapter(IRpcAuthzService localAuthzService) {
        return new LocalRebacClientAdapter(localAuthzService);
    }

    @Bean
    @ConditionalOnMissingBean(RebacSubjectResolver.class)
    public RebacSubjectResolver rebacSubjectResolver() {
        return new DefaultRebacSubjectResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public RebacTemplate rebacTemplate(RebacClientPort clientPort, RebacProperties properties) {
        return new RebacTemplate(clientPort, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public RebacCheckAspect rebacCheckAspect(RebacTemplate rebacTemplate, RebacSubjectResolver subjectResolver) {
        return new RebacCheckAspect(rebacTemplate, subjectResolver);
    }

    @Bean
    @ConditionalOnMissingBean
    public RebacListFilterAspect rebacListFilterAspect(RebacTemplate rebacTemplate,
                                                       RebacSubjectResolver subjectResolver) {
        return new RebacListFilterAspect(rebacTemplate, subjectResolver);
    }

    @Bean
    @ConditionalOnMissingBean
    public RebacPageFetcher rebacPageFetcher(RebacTemplate rebacTemplate) {
        return new RebacPageFetcher(rebacTemplate);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MybatisPlusInterceptor.class)
    static class MybatisPlusRebacFilterConfig {
        /**
         * Ordered at 25: after TenantLineInterceptor (10) and DataScopeInterceptor (20),
         * before BlockAttack / Pagination interceptors.
         */
        @Bean
        @Order(25)
        @ConditionalOnMissingBean
        public RebacListFilterInterceptor rebacListFilterInterceptor() {
            return new RebacListFilterInterceptor();
        }
    }
}
