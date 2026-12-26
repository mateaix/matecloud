package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IBridgePeerRepository;
import vip.mate.agent.domain.model.aggregate.BridgePeerAggregate;
import vip.mate.agent.domain.model.valobj.BridgeAgentRef;
import vip.mate.agent.domain.service.BridgeFederationDomainService;
import vip.mate.agent.infrastructure.adapter.port.ImApprovalNotifierAdapter;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BridgeFederationCommandService {

    private final IBridgePeerRepository repository;
    private final BridgeFederationDomainService domainService;
    private final ConnectorCryptoService cryptoService;

    public record CreatePeerCommand(String peerCode, String displayName, String endpointUrl, String rawToken) {}

    public record BridgePeerView(String id, String peerCode, String displayName, String endpointUrl,
                                 String status, boolean hasToken, String tokenMasked,
                                 String remoteAgentsJson, LocalDateTime lastProbeAt, String lastError) {}

    public record FederatedRouteView(String federatedId, String peerId, String peerCode,
                                     String endpointUrl, String peerStatus, String remoteAgentId) {}

    public List<BridgePeerView> listPeers() {
        return repository.findByTenant(AgentAuthContext.currentTenantId()).stream()
                .map(this::toMaskedView).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public BridgePeerView createPeer(CreatePeerCommand cmd) {
        if (cmd.endpointUrl() == null || !ImApprovalNotifierAdapter.isSafeHttpsWebhook(cmd.endpointUrl())) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Bridge peer endpoint must be a public HTTPS URL");
        }
        String tenantId = AgentAuthContext.currentTenantId();
        repository.findByTenantAndCode(tenantId, cmd.peerCode()).ifPresent(existing -> {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Duplicate bridge peerCode: " + cmd.peerCode());
        });
        String encrypted = (cmd.rawToken() == null || cmd.rawToken().isBlank())
                ? "" : cryptoService.encrypt(cmd.rawToken());
        BridgePeerAggregate agg = BridgePeerAggregate.create(
                SnowflakeUtil.newSnowflakeId(), tenantId,
                cmd.peerCode(), cmd.displayName(), cmd.endpointUrl(), encrypted);
        repository.save(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public BridgePeerView pairPeer(String id, String rawToken) {
        BridgePeerAggregate agg = mustOwn(id);
        agg.markPaired(cryptoService.encrypt(rawToken));
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public BridgePeerView probePeer(String id) {
        BridgePeerAggregate agg = mustOwn(id);
        if (!ImApprovalNotifierAdapter.isSafeHttpsWebhook(agg.getEndpointUrl())) {
            agg.markFailed("SSRF 拦截：对端地址必须是公网 HTTPS");
        } else {
            agg.recordProbeSuccess(agg.getRemoteAgentsJson());
        }
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public BridgePeerView connectPeer(String id) {
        BridgePeerAggregate agg = mustOwn(id);
        if (!ImApprovalNotifierAdapter.isSafeHttpsWebhook(agg.getEndpointUrl())) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Bridge peer endpoint must be a public HTTPS URL");
        }
        agg.markConnected();
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public BridgePeerView disconnectPeer(String id) {
        BridgePeerAggregate agg = mustOwn(id);
        agg.markDisconnected();
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePeer(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    public FederatedRouteView resolveFederatedTarget(String federatedId) {
        BridgeAgentRef ref = domainService.parseFederatedId(federatedId);
        BridgePeerAggregate peer = repository.findByTenantAndCode(AgentAuthContext.currentTenantId(), ref.peerCode())
                .orElseThrow(() -> new BizException(AgentErrorCode.RUNNER_OFFLINE.getCode(),
                        "Bridge peer not found: " + ref.peerCode()));
        return new FederatedRouteView(ref.federatedId(), peer.getId(), peer.getPeerCode(),
                peer.getEndpointUrl(), peer.getStatus().name(), ref.remoteAgentId());
    }

    private BridgePeerAggregate mustOwn(String id) {
        BridgePeerAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Bridge peer not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }

    private BridgePeerView toMaskedView(BridgePeerAggregate p) {
        boolean hasToken = p.hasToken();
        return new BridgePeerView(p.getId(), p.getPeerCode(), p.getDisplayName(), p.getEndpointUrl(),
                p.getStatus() == null ? null : p.getStatus().name(),
                hasToken, hasToken ? "****** (AES-256-GCM)" : "",
                p.getRemoteAgentsJson(), p.getLastProbeAt(), p.getLastError());
    }
}
