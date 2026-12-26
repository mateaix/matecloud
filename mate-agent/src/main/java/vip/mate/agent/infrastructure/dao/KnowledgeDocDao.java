package vip.mate.agent.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import vip.mate.agent.infrastructure.dao.po.KnowledgeDocPO;

@Mapper
public interface KnowledgeDocDao extends BaseMapper<KnowledgeDocPO> {
}
