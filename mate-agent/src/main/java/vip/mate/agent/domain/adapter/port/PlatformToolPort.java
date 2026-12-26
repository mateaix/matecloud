package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PlatformToolPort {
    List<ToolDescriptor> listTools();
    Optional<ToolDescriptor> findTool(String name);
    ToolExecutionResult invoke(String toolName, Map<String, Object> arguments);
}
