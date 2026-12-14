package com.IceCreamQAQ.KVUE.codegen.ide;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/** Independent implementation packaged only in the temporary project JARs used by tests. */
public final class IdeDiagnosticBridge {
    public static int protocolVersion() {
        return IdeDiagnosticBridge.class.getResource("/incompatible-protocol") == null ? 1 : 99;
    }

    public static List<?> diagnose(Map<String, Object> facts) {
        if ("cancel".equals(facts.get("name"))) throw new CancellationException();
        int anchor = "broken".equals(facts.get("name")) ? 42 : 0;
        return List.of(Map.of("code", "FIXTURE", "severity", "WARNING", "anchor", anchor,
            "message", "Project rule for " + facts.get("kind")));
    }
}
