package com.observe.domain.analysis.model.methods;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Data
public class CompiledMethodsExtractor implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ILogParser parser;
    private final IReadOnlyJITDataModel model;

    public CompiledMethodsExtractor(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = parser.getModel();
    }

    public CompiledMethodsInfo buildCompiledMethods() {
        CompiledMethodsInfo info = new CompiledMethodsInfo();

        LifecycleSupplement lifecycle = LifecycleSupplement.of(parser.getSplitLog());

        PackageManager packageManager = model.getPackageManager();
        int[] classes = {0};

        if (packageManager != null && packageManager.getRootPackages() != null) {
            List<MetaPackage> roots = packageManager.getRootPackages();
            info.setRootPackageCount(roots.size());
            for (MetaPackage root : roots) {
                collect(root, info, lifecycle, classes);
            }
        }

        info.getMethods().sort(Comparator
            .comparing((CompiledMethodInfo m) -> m.getClassSignature() == null ? "" : m.getClassSignature())
            .thenComparing(CompiledMethodInfo::getMemberSignature));

        info.setModelClassCount(classes[0]);
        info.setNmethodTagsInLog(lifecycle.getNmethodTags());
        info.setLifecycleSummary(lifecycle.getSummary());
        info.setCodeCacheCompilationEvents(countCodeCacheCompilations());

        int dropped = lifecycle.getNmethodTags() - info.getEmittedCount();
        info.setDroppedCompilations(Math.max(0, dropped));

        if (info.getDroppedCompilations() > 0) {
            info.warn("log contains " + lifecycle.getNmethodTags()
                + " nmethods but the model holds " + info.getEmittedCount()
                + " emitted compilations: " + info.getDroppedCompilations()
                + " were dropped because their class did not resolve. Check the configured class"
                + " locations (JITWatch needs the application classes on its classpath).");
        }
        if (info.getUnknownNativeSizeCount() > 0) {
            info.warn(info.getUnknownNativeSizeCount()
                + " compilations have no @nmsize: either a truncated log or a c2n stub."
                + " They are excluded from the native byte total, not counted as 0 B.");
        }
        if (lifecycle.getUntimedDeopts() > 0) {
            info.warn(lifecycle.getUntimedDeopts()
                + " deoptimizations carry no @stamp in this log; they are ordered by file position.");
        }
        if (lifecycle.getTrapsWithoutCompileId() > 0) {
            info.warn(lifecycle.getTrapsWithoutCompileId()
                + " uncommon traps carry no compile id and are not attributed to a compilation.");
        }
        if (info.getUnfinishedCount() > 0) {
            info.warn(info.getUnfinishedCount()
                + " compilations have neither an nmethod nor a completion record.");
        }

        return info;
    }

    private void collect(MetaPackage metaPackage, CompiledMethodsInfo info,
                         LifecycleSupplement lifecycle, int[] classes) {
        if (metaPackage == null) {
            return;
        }

        List<MetaClass> metaClasses = metaPackage.getPackageClasses();
        if (metaClasses != null) {
            for (MetaClass metaClass : metaClasses) {
                if (metaClass == null) {
                    continue;
                }
                classes[0]++;

                List<IMetaMember> members = metaClass.getMetaMembers();
                if (members == null) {
                    continue;
                }
                for (IMetaMember member : members) {
                    if (member == null) {
                        continue;
                    }
                    info.setMemberCount(info.getMemberCount() + 1);

                    CompiledMethodInfo method = newMethod(member, info, lifecycle);
                    if (method != null) {
                        info.addMethod(method);
                    }
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();
        if (children != null) {
            for (MetaPackage child : children) {
                collect(child, info, lifecycle, classes);
            }
        }
    }

    private CompiledMethodInfo newMethod(IMetaMember member, CompiledMethodsInfo info,
                                         LifecycleSupplement lifecycle) {
        List<Compilation> compilations = member.getCompilations();
        if (compilations == null || compilations.isEmpty()) {
            return null;
        }

        CompiledMethodInfo method = new CompiledMethodInfo(member);

        for (Compilation compilation : compilations) {
            if (compilation == null) {
                continue;
            }
            CompilationEntry entry = new CompilationEntry(compilation);
            entry.attachLifecycle(lifecycle.forCompileId(entry.getCompileId()));
            method.addCompilation(entry);

            info.setCompilationCount(info.getCompilationCount() + 1);
            if (entry.isEmitted()) {
                info.setEmittedCount(info.getEmittedCount() + 1);
            }
            if (entry.isUnfinished()) {
                info.setUnfinishedCount(info.getUnfinishedCount() + 1);
            }
            if (entry.isFailed()) {
                info.setFailedCount(info.getFailedCount() + 1);
            }
            info.countCompiler(entry);
            info.addNativeBytes(entry.getNativeSize());
        }

        if (method.isEmitted()) {
            info.setCompiledMemberCount(info.getCompiledMemberCount() + 1);
        }
        return method;
    }

    private int countCodeCacheCompilations() {
        List<CodeCacheEvent> events = model.getCodeCacheEvents();
        if (events == null) {
            return 0;
        }
        int count = 0;
        for (CodeCacheEvent event : events) {
            if (event != null && event.getEventType() == CodeCacheEvent.CodeCacheEventType.COMPILATION) {
                count++;
            }
        }
        return count;
    }
}