package com.IceCreamQAQ.KVUE.gradle;

/**
 * The IDE loads this entry in isolation, without Gradle, KGP or KSP.
 * Only advertise contracts actually provided by this version of KVUE.
 */
public final class KvueIdeSupport {
    private KvueIdeSupport() {}

    public static int protocolVersion() { return 1; }

    public static String[] capabilities() {
        return new String[] {
            "declarations-v1", "js-importer-v2", "binding-checks", "slot-checks", "prop-checks"
        };
    }
}
