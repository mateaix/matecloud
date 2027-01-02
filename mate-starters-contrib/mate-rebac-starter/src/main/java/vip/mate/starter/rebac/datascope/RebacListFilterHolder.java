package vip.mate.starter.rebac.datascope;

public final class RebacListFilterHolder {

    private static final ThreadLocal<RebacListFilterContext> HOLDER = new ThreadLocal<>();

    private RebacListFilterHolder() {
    }

    public static void set(RebacListFilterContext ctx) {
        HOLDER.set(ctx);
    }

    public static RebacListFilterContext get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
