package vip.mate.agent.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class AgentWebConfig implements WebMvcConfigurer {

    @Value("${mate.agent.auth.secret:}")
    private String secret;

    @Value("${mate.agent.auth.skew-ms:300000}")
    private long skewMs;

    @Value("${mate.agent.auth.signature-required:true}")
    private boolean signatureRequired;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AgentAuthInterceptor(secret, skewMs, signatureRequired))
                .addPathPatterns("/api/v1/agent/**")
                .excludePathPatterns(
                        "/api/v1/agent/approvals/im-callback/**",
                        "/api/v1/agent/incidents/webhook/**",
                        "/api/v1/agent/im/inbound/webhook/**",
                        "/api/v1/agent/connectors/oauth/callback",
                        "/api/v1/agent/public/shares/**");
    }
}
