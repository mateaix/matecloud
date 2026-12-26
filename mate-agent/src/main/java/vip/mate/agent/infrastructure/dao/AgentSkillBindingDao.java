package vip.mate.agent.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import vip.mate.agent.infrastructure.dao.po.AgentSkillBindingPO;

@Mapper
public interface AgentSkillBindingDao extends BaseMapper<AgentSkillBindingPO> {
}
