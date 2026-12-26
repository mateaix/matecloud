package vip.mate.agent.infrastructure.dao;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import vip.mate.agent.infrastructure.dao.po.ImInboundMessagePO;

@Mapper
public interface ImInboundMessageDao extends BaseMapper<ImInboundMessagePO> {
}
