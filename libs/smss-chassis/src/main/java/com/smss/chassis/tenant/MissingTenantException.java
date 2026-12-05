package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** Thrown by {@link TenantContext#require()} when no tenant is set on the current thread. */
@Api(stability = Stability.STABLE, since = "0.1.0")
public class MissingTenantException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public MissingTenantException() {
        super("No tenant (mfi_id) in the current context");
    }
}
