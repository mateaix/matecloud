package vip.mate.starter.rebac.context;

import org.springframework.core.task.TaskDecorator;

/**
 * Propagates {@link RebacContext} across thread-pool boundaries (mirrors {@code TenantContextTaskDecorator}).
 */
public class RebacContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        RebacPrincipal captured = RebacContext.capture();
        return () -> {
            RebacPrincipal prev = RebacContext.get();
            try {
                RebacContext.set(captured);
                runnable.run();
            } finally {
                RebacContext.set(prev);
            }
        };
    }
}
