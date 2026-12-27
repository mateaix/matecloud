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
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    @SuppressWarnings("unchecked")
    void superAdminReceivesWildcardPermissionWhileRegularUserDoesNot() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        SetOperations<String, String> setOps = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(setOps);
        when(setOps.members("mate:user:perm:1")).thenReturn(Set.of("agent:chat:view"));
        when(setOps.members("mate:user:role:1")).thenReturn(Set.of("ROLE_ADMIN"));
        when(setOps.members("mate:user:perm:2")).thenReturn(Set.of("agent:chat:view"));
        when(setOps.members("mate:user:role:2")).thenReturn(Set.of("ROLE_USER"));

        RedisStpInterface stp = new RedisStpInterface(redis);
        assertThat(stp.getPermissionList("1", "login")).contains("agent:chat:view", "*");
        assertThat(stp.getPermissionList("2", "login")).containsExactly("agent:chat:view");
    }
}
