package com.IceCreamQAQ.KVUE.idea.tooling;

import java.io.File;
import java.net.URL;
import java.util.*;
import org.gradle.api.NamedDomainObjectCollection;
import org.gradle.api.NamedDomainObjectProvider;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.component.ComponentIdentifier;
import org.gradle.api.artifacts.result.*;
import org.gradle.api.file.RegularFile;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.provider.Provider;
import org.jetbrains.plugins.gradle.tooling.ModelBuilderService;

/** Loaded by the Gradle daemon during model import, not during ordinary builds or editor reads. */
public final class KvueModelBuilder implements ModelBuilderService {
    private static final String ID = "com.icecreamqaq.kvue";

    public boolean canBuild(String name) { return KvueToolingModel.class.getName().equals(name); }

    public Object buildAll(String name, Project project) {
        if (!canBuild(name) || !project.getPluginManager().hasPlugin(ID)) return null;
        Model model = new Model();
        try {
            Object kvue = project.getExtensions().getByName("kvue");
            String target = (String) option(kvue, "TargetName");
            Object kotlin = project.getExtensions().getByName("kotlin");
            Object js = named(kotlin, "Targets", target);
            for (String compilation : Arrays.asList("main", "test")) {
                boolean test = compilation.equals("test");
                if (test && !Boolean.TRUE.equals(option(kvue, "ProcessTests"))) continue;
                Entry entry = new Entry(project.getPath() + " " + target + "/" + compilation);
                model.entries.add(entry);
                try {
                    Object unit = named(js, "Compilations", compilation);
                    Object sourceSet = get(unit, "DefaultSourceSet");
                    entry.roots.addAll(((SourceDirectorySet) get(sourceSet, "Kotlin")).getSrcDirs());
                    entry.compiler = Boolean.TRUE.equals(option(kvue, "CompilerPluginEnabled"));
                    RegularFile file = (RegularFile) option(kvue, test ? "TestComponentsFile" : "ComponentsFile");
                    entry.components = file == null ? null : file.getAsFile();
                    entry.plugin = pluginJar(project);
                    String task = ((NamedDomainObjectProvider<?>) get(unit, "CompileTaskProvider")).getName();
                    String ksp = task.replaceFirst("^compile", "ksp") + "ProcessorClasspath";
                    resolve(project.getConfigurations().findByName(ksp), entry);
                } catch (Exception | LinkageError ex) {
                    entry.problem = ex.toString();
                }
            }
        } catch (Exception | LinkageError ex) {
            Entry failure = new Entry(project.getPath());
            failure.problem = ex.toString();
            model.entries.add(failure);
        }
        return model;
    }

    // KGP and KVUE are owned by the build's plugin loader, not this tooling extension.
    private static Object get(Object o, String key) throws ReflectiveOperationException {
        return o.getClass().getMethod("get" + key).invoke(o);
    }
    private static Object option(Object o, String key) throws ReflectiveOperationException {
        return ((Provider<?>) get(o, key)).getOrNull();
    }
    private static Object named(Object o, String key, String name) throws ReflectiveOperationException {
        return ((NamedDomainObjectCollection<?>) get(o, key)).getByName(name);
    }
    private static File pluginJar(Project project) throws Exception {
        Class<?> plugin = project.getPlugins().getPlugin(ID).getClass();
        URL url = plugin.getProtectionDomain().getCodeSource().getLocation();
        return "file".equals(url.getProtocol()) ? new File(url.toURI()) : null;
    }

    private static boolean matches(ResolvedComponentResult c, String name) {
        return c.getModuleVersion() != null && ID.equals(c.getModuleVersion().getGroup())
            && name.equals(c.getModuleVersion().getName());
    }

    private static void resolve(Configuration configuration, Entry entry) {
        if (configuration == null || !configuration.isCanBeResolved()) {
            entry.problem = "KSP processor configuration unavailable";
            return;
        }
        Set<ResolvedComponentResult> cores = new LinkedHashSet<>();
        for (ResolvedComponentResult processor : configuration.getIncoming().getResolutionResult().getAllComponents()) {
            if (!matches(processor, "kvue-ksp")) continue;
            for (DependencyResult d : processor.getDependencies()) {
                if (!(d instanceof ResolvedDependencyResult) || d.isConstraint()) continue;
                ResolvedComponentResult c = ((ResolvedDependencyResult) d).getSelected();
                if (matches(c, "kvue-codegen-core")) cores.add(c);
            }
        }
        if (cores.size() != 1) {
            entry.problem = "Expected one resolved kvue-ksp -> kvue-codegen-core dependency, found " + cores.size();
            return;
        }
        ResolvedComponentResult core = cores.iterator().next();
        entry.version = core.getModuleVersion().getVersion();
        Set<ComponentIdentifier> ids = new LinkedHashSet<>();
        collect(core, ids, entry);
        // Only the selected generator and its dependencies. No other processors, user
        // outputs, Kotlin compiler plugins or the whole buildscript classpath.
        Set<ResolvedArtifactResult> artifacts = configuration.getIncoming()
            .artifactView(view -> view.componentFilter(ids::contains)).getArtifacts().getArtifacts();
        List<File> path = new ArrayList<>();
        File generator = null;
        for (ResolvedArtifactResult artifact : artifacts) {
            if (artifact.getId().getComponentIdentifier().equals(core.getId())) {
                if (generator != null) throw new IllegalStateException("Ambiguous generator artifact");
                generator = artifact.getFile();
            } else path.add(artifact.getFile());
        }
        if (generator == null) throw new IllegalStateException("Missing generator JAR");
        path.add(0, generator);
        entry.classpath.addAll(path);
    }

    private static void collect(ResolvedComponentResult component, Set<ComponentIdentifier> ids, Entry entry) {
        if (!ids.add(component.getId())) return;
        // Older versions have no separate rules artifact. Follow the selected dependency
        // rather than assuming its version matches the generator's.
        if (matches(component, "kvue-diagnostics-core") || matches(component, "kvue-diagnostics-core-jvm")) {
            entry.diagnosticsVersion = component.getModuleVersion().getVersion();
        }
        for (DependencyResult d : component.getDependencies()) {
            if (d instanceof ResolvedDependencyResult && !d.isConstraint()) {
                collect(((ResolvedDependencyResult)d).getSelected(), ids, entry);
            }
        }
    }

    public static final class Model implements KvueToolingModel {
        final List<Compilation> entries = new ArrayList<>();
        public List<Compilation> getCompilations() { return entries; }
    }

    public static final class Entry implements KvueToolingModel.Compilation {
        final String id;
        final List<File> roots = new ArrayList<>(), classpath = new ArrayList<>();
        String version = "", diagnosticsVersion = "", problem = "";
        File plugin, components;
        boolean compiler;
        Entry(String id) { this.id = id; }
        public String getId() { return id; }
        public List<File> getSourceRoots() { return roots; }
        public String getVersion() { return version; }
        public String getDiagnosticsVersion() { return diagnosticsVersion; }
        public List<File> getClasspath() { return classpath; }
        public File getPluginJar() { return plugin; }
        public File getComponentsFile() { return components; }
        public boolean isCompilerEnabled() { return compiler; }
        public String getProblem() { return problem; }
    }
}
