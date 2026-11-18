package com.observe.domain.analysis.report.method;

import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.analysis.model.methods.CompiledMethodsInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompiledMethodsExtractor {

    private ILogParser parser;
    private IReadOnlyJITDataModel model;

    public CompiledMethodsExtractor(ILogParser parser) {
        this.parser = Objects.requireNonNull(parser, "parser");
        this.model = parser.getModel();
    }

    public CompiledMethodsInfo buildCompiledMethods() {
        CompiledMethodsInfo info = new CompiledMethodsInfo();

        PackageManager packageManager = model.getPackageManager();

        if (packageManager != null && packageManager.getRootPackages() != null) {
            for (MetaPackage root : packageManager.getRootPackages()) {
                collect(root, info);
            }
        }

        info.getMethods().sort(Comparator
            .comparing(
                (CompiledMethodInfo method) ->
                    Objects.toString(method.getClassSignature(), "")
            )
            .thenComparing(CompiledMethodInfo::getMemberSignature));

        return info;
    }

    private void collect(MetaPackage metaPackage, CompiledMethodsInfo info) {
        if (metaPackage == null) {
            return;
        }

        List<MetaClass> metaClasses = metaPackage.getPackageClasses();

        if (metaClasses != null) {
            for (MetaClass metaClass : metaClasses) {
                if (metaClass == null || metaClass.getMetaMembers() == null) {
                    continue;
                }

                for (IMetaMember member : metaClass.getMetaMembers()) {
                    if (member == null) {
                        continue;
                    }

                    CompiledMethodInfo method = newMethod(member, info);

                    if (method != null) {
                        info.addMethod(method);
                    }
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();

        if (children != null) {
            for (MetaPackage child : children) {
                collect(child, info);
            }
        }
    }

    private CompiledMethodInfo newMethod(
        IMetaMember member,
        CompiledMethodsInfo info
    ) {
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

            method.addCompilation(entry);
            info.addCompilation(entry);
        }

        return method.getCompilations().isEmpty() ? null : method;
    }
}