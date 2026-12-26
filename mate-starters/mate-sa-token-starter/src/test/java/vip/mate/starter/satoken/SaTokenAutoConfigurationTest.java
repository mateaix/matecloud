package vip.mate.starter.satoken;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDaoForRedisTemplate;
import cn.dev33.satoken.json.SaJsonTemplateForJackson3;
import cn.dev33.satoken.spring.SaBeanInject;
import cn.dev33.satoken.spring.SaBeanRegister;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SaTokenAutoConfigurationTest {

    @Test
    void boot4StarterWiresRedisTemplateDaoAndJackson3JsonTemplate() {
        new ApplicationContextRunner()
                .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
                .withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
                .withConfiguration(AutoConfigurations.of(
                        SaBeanRegister.class,
                        SaBeanInject.class,
                        SaTokenDaoForRedisTemplate.class,
                        SaTokenAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(StpUserUtil.class);
                    assertThat(context).hasSingleBean(RedisStpInterface.class);
                    assertThat(SaManager.getSaTokenDao()).isInstanceOf(SaTokenDaoForRedisTemplate.class);
                    assertThat(SaManager.getSaJsonTemplate()).isInstanceOf(SaJsonTemplateForJackson3.class);

                    String json = SaManager.getSaJsonTemplate().objectToJson(
                            Map.of("user", "rex", "id", 1001L));
                    Map<String, Object> parsed = SaManager.getSaJsonTemplate().jsonToMap(json);
                    assertThat(parsed).containsEntry("user", "rex");
                    assertThat(((Number) parsed.get("id")).longValue()).isEqualTo(1001L);
                });
    }
}
