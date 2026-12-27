package vip.mate.agent.application;

import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.SkillPackageCommandService;
import vip.mate.agent.application.command.SkillPackageCommandService.CreateSkillCommand;
import vip.mate.agent.application.command.SkillPackageCommandService.UpdateSkillCommand;
import vip.mate.agent.domain.adapter.repository.IAgentSkillBindingRepository;
import vip.mate.agent.domain.adapter.repository.ISkillPackageRepository;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkillPackageCommandServiceTest {

    @Test
    void createsBindsIdempotentlyAndProtectsBuiltInSkills() {
        List<SkillPackageAggregate> skills = new ArrayList<>();
        List<AgentSkillBindingEntity> bindings = new ArrayList<>();
        SkillPackageCommandService svc = new SkillPackageCommandService(
                new ISkillPackageRepository() {
                    @Override public Optional<SkillPackageAggregate> findById(String id) {
                        return skills.stream().filter(s -> id.equals(s.getId())).findFirst();
                    }
                    @Override public Optional<SkillPackageAggregate> findByCode(String c) {
                        return skills.stream().filter(s -> c.equals(s.getCode())).findFirst();
                    }
                    @Override public List<SkillPackageAggregate> findVisible(String t, String cat, ResourceShareScope sc) {
                        return skills;
                    }
                    @Override public void save(SkillPackageAggregate s) { skills.add(s); }
                    @Override public void update(SkillPackageAggregate s) {}
                    @Override public void deleteById(String id) { skills.removeIf(s -> id.equals(s.getId())); }
                },
                new IAgentSkillBindingRepository() {
                    @Override public Optional<AgentSkillBindingEntity> findBinding(String t, String a, String s) {
                        return bindings.stream().filter(b -> a.equals(b.getAgentCode()) && s.equals(b.getSkillCode())).findFirst();
                    }
                    @Override public List<AgentSkillBindingEntity> findByAgent(String t, String a) { return bindings; }
                    @Override public void save(AgentSkillBindingEntity b) { bindings.add(b); }
                    @Override public void deleteById(String id) { bindings.removeIf(b -> id.equals(b.getId())); }
                }
        );

        SkillPackageAggregate created = svc.createSkill(new CreateSkillCommand(
                "api-lint", "API Lint", "1.0.0", "qa", "desc", "prompt", "[]", ResourceShareScope.TENANT));
        assertThat(created.getCode()).isEqualTo("api-lint");

        assertThatThrownBy(() -> svc.createSkill(new CreateSkillCommand(
                "api-lint", "Dup", "1.0.0", "qa", "d", "p", "[]", ResourceShareScope.TENANT)))
                .isInstanceOf(BizException.class);

        svc.bindSkill("coder-ddd", "api-lint");
        svc.bindSkill("coder-ddd", "api-lint"); // idempotent
        assertThat(bindings).hasSize(1);
        assertThat(created.getInstallCount()).isEqualTo(1);

        SkillPackageAggregate updated = svc.updateSkill(created.getId(), new UpdateSkillCommand(
                "API Lint v2", "2.0.0", "qa", "updated desc", "new prompt", null, ResourceShareScope.GLOBAL));
        assertThat(updated.getName()).isEqualTo("API Lint v2");
        assertThat(updated.getVersion()).isEqualTo("2.0.0");
        assertThat(updated.getShareScope()).isEqualTo(ResourceShareScope.GLOBAL);

        svc.toggleEnabled(created.getId(), false);
        assertThat(updated.getEnabled()).isZero();

        created.setBuiltIn(1);
        assertThatThrownBy(() -> svc.deleteSkill(created.getId())).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> svc.toggleEnabled(created.getId(), true)).isInstanceOf(BizException.class);
    }
}
