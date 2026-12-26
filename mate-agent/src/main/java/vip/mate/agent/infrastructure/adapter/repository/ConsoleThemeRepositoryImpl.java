package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IConsoleThemeRepository;
import vip.mate.agent.domain.model.aggregate.ConsoleThemeAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ConsoleThemeDao;
import vip.mate.agent.infrastructure.dao.po.ConsoleThemePO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ConsoleThemeRepositoryImpl implements IConsoleThemeRepository {

    private final ConsoleThemeDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ConsoleThemeAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toThemeDomain);
    }

    @Override
    public Optional<ConsoleThemeAggregate> findByCode(String themeCode) {
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<ConsoleThemePO>()
                        .eq(ConsoleThemePO::getThemeCode, themeCode)))
                .map(convertor::toThemeDomain);
    }

    @Override
    public List<ConsoleThemeAggregate> findVisible(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<ConsoleThemePO>()
                        .and(w -> w.eq(ConsoleThemePO::getTenantId, resolved).or().eq(ConsoleThemePO::getTenantId, "0"))
                        .orderByDesc(ConsoleThemePO::getActive)
                        .orderByDesc(ConsoleThemePO::getBuiltin))
                .stream().map(convertor::toThemeDomain).toList();
    }

    @Override
    public void save(ConsoleThemeAggregate theme) {
        ConsoleThemePO po = convertor.toThemePO(theme);
        dao.insert(po);
        theme.setId(po.getId());
    }

    @Override
    public void update(ConsoleThemeAggregate theme) {
        dao.updateById(convertor.toThemePO(theme));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
