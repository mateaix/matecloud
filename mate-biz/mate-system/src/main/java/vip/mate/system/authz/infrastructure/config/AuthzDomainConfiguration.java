package vip.mate.system.authz.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import vip.mate.system.admin.domain.permission.adapter.repository.AdminRepository;
import vip.mate.system.admin.domain.permission.adapter.repository.DeptRepository;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.application.command.AuthzOrgSyncService;
import vip.mate.system.authz.application.query.AuthzQueryService;
import vip.mate.system.authz.domain.adapter.port.BuiltinConditionEvaluator;
import vip.mate.system.authz.domain.adapter.port.ConditionEvaluator;
import vip.mate.system.authz.domain.adapter.port.TupleQueryPort;
import vip.mate.system.authz.domain.dsl.DslParser;
import vip.mate.system.authz.domain.dsl.DslValidator;
import vip.mate.system.authz.domain.dsl.SchemaCompatibilityChecker;
import vip.mate.system.authz.domain.evaluator.BatchCheckEvaluator;
import vip.mate.system.authz.domain.evaluator.CheckEvaluator;
import vip.mate.system.authz.domain.evaluator.ExpandEvaluator;
import vip.mate.system.authz.domain.evaluator.ListObjectsEvaluator;
import vip.mate.system.authz.infrastructure.adapter.AuthzModelCache;
import vip.mate.system.authz.infrastructure.adapter.MyBatisTupleQueryAdapter;
import vip.mate.system.authz.infrastructure.cache.AuthzCheckCache;
import vip.mate.system.authz.infrastructure.cache.AuthzWatermarkManager;
import vip.mate.system.authz.infrastructure.cache.LeopardClosureCache;
import vip.mate.system.authz.infrastructure.dao.AuthzChangelogDao;
import vip.mate.system.authz.infrastructure.dao.AuthzModelDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTenantSeqDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.infrastructure.metrics.AuthzMetrics;

/**
 * Wires the framework-free ReBAC domain services and infrastructure components
 * when {@code mate.rebac.enabled=true} (keeps default system startup untouched).
 */
@Configuration
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AuthzServerProperties.class)
public class AuthzDomainConfiguration {

    @Bean
    public ConditionEvaluator authzConditionEvaluator() {
        return new BuiltinConditionEvaluator();
    }

    @Bean
    public DslParser authzDslParser() {
        return new DslParser();
    }

    @Bean
    public DslValidator authzDslValidator(ConditionEvaluator conditionEvaluator) {
        return new DslValidator(conditionEvaluator);
    }

    @Bean
    public SchemaCompatibilityChecker authzSchemaCompatibilityChecker() {
        return new SchemaCompatibilityChecker();
    }

    @Bean
    public AuthzWatermarkManager authzWatermarkManager(AuthzServerProperties properties,
                                                       AuthzTenantSeqDao seqDao,
                                                       ObjectProvider<StringRedisTemplate> redisProvider,
                                                       ObjectProvider<RedissonClient> redissonProvider) {
        return new AuthzWatermarkManager(properties, seqDao, redisProvider, redissonProvider);
    }

    @Bean
    public AuthzCheckCache authzCheckCache(AuthzServerProperties properties,
                                           AuthzWatermarkManager watermarkManager,
                                           ObjectProvider<StringRedisTemplate> redisProvider) {
        return new AuthzCheckCache(properties, watermarkManager, redisProvider);
    }

    @Bean
    public LeopardClosureCache authzLeopardClosureCache(AuthzServerProperties properties,
                                                        AuthzWatermarkManager watermarkManager,
                                                        AuthzTupleDao tupleDao,
                                                        ObjectProvider<StringRedisTemplate> redisProvider) {
        return new LeopardClosureCache(properties, watermarkManager, tupleDao, redisProvider);
    }

    @Bean
    public TupleQueryPort authzTupleQueryPort(AuthzTupleDao tupleDao,
                                              LeopardClosureCache closureCache,
                                              ObjectMapper objectMapper) {
        return new MyBatisTupleQueryAdapter(tupleDao, closureCache, objectMapper);
    }

    @Bean
    public AuthzModelCache authzModelCache(AuthzModelDao modelDao,
                                           AuthzWatermarkManager watermarkManager,
                                           DslParser dslParser) {
        return new AuthzModelCache(modelDao, watermarkManager, dslParser);
    }

    @Bean
    public CheckEvaluator authzCheckEvaluator(TupleQueryPort tupleQueryPort,
                                              ConditionEvaluator conditionEvaluator) {
        return new CheckEvaluator(tupleQueryPort, conditionEvaluator);
    }

    @Bean
    public BatchCheckEvaluator authzBatchCheckEvaluator(CheckEvaluator checkEvaluator) {
        return new BatchCheckEvaluator(checkEvaluator);
    }

    @Bean
    public ExpandEvaluator authzExpandEvaluator(TupleQueryPort tupleQueryPort) {
        return new ExpandEvaluator(tupleQueryPort);
    }

    @Bean
    public ListObjectsEvaluator authzListObjectsEvaluator(TupleQueryPort tupleQueryPort,
                                                          CheckEvaluator checkEvaluator) {
        return new ListObjectsEvaluator(tupleQueryPort, checkEvaluator);
    }

    @Bean
    public AuthzMetrics authzMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        return new AuthzMetrics(registryProvider);
    }

    @Bean
    public AuthzCommandService authzCommandService(AuthzServerProperties properties,
                                                   AuthzTenantSeqDao seqDao,
                                                   AuthzModelDao modelDao,
                                                   AuthzTupleDao tupleDao,
                                                   AuthzChangelogDao changelogDao,
                                                   TupleQueryPort tupleQueryPort,
                                                   AuthzModelCache modelCache,
                                                   AuthzWatermarkManager watermarkManager,
                                                   DslParser dslParser,
                                                   DslValidator dslValidator,
                                                   SchemaCompatibilityChecker compatibilityChecker,
                                                   ObjectMapper objectMapper) {
        return new AuthzCommandService(properties, seqDao, modelDao, tupleDao, changelogDao,
                tupleQueryPort, modelCache, watermarkManager, dslParser, dslValidator,
                compatibilityChecker, objectMapper);
    }

    @Bean
    public AuthzQueryService authzQueryService(AuthzServerProperties properties,
                                               AuthzModelCache modelCache,
                                               AuthzWatermarkManager watermarkManager,
                                               AuthzCheckCache checkCache,
                                               CheckEvaluator checkEvaluator,
                                               BatchCheckEvaluator batchCheckEvaluator,
                                               ExpandEvaluator expandEvaluator,
                                               ListObjectsEvaluator listObjectsEvaluator,
                                               AuthzMetrics metrics) {
        return new AuthzQueryService(properties, modelCache, watermarkManager, checkCache,
                checkEvaluator, batchCheckEvaluator, expandEvaluator, listObjectsEvaluator, metrics);
    }

    @Bean
    public AuthzOrgSyncService authzOrgSyncService(AuthzCommandService authzCommandService,
                                                   ObjectProvider<DeptRepository> deptRepositoryProvider,
                                                   ObjectProvider<AdminRepository> adminRepositoryProvider) {
        return new AuthzOrgSyncService(
                authzCommandService,
                deptRepositoryProvider.getIfAvailable(),
                adminRepositoryProvider.getIfAvailable());
    }
}
