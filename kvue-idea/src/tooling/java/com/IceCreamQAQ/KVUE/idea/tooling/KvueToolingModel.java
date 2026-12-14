package com.IceCreamQAQ.KVUE.idea.tooling;

import java.io.File;
import java.io.Serializable;
import java.util.List;

/** Only JDK values travel from Gradle. Never transfer Project, class loaders, or plugin objects. */
public interface KvueToolingModel extends Serializable {
    List<Compilation> getCompilations();

    interface Compilation extends Serializable {
        String getId();
        List<File> getSourceRoots();
        String getVersion();
        String getDiagnosticsVersion();
        List<File> getClasspath();
        File getPluginJar();
        File getComponentsFile();
        boolean isCompilerEnabled();
        String getProblem();
    }
}
