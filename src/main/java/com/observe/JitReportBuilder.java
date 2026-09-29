package com.observe;

import com.chrisnewland.jitwatch.compilation.CompilationUtil;
import com.chrisnewland.jitwatch.compilation.ICompilationVisitable;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.assembly.AssemblyMethod;
import com.chrisnewland.jitwatch.util.ParseUtil;
import com.observe.JitReport.*;

import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;

public class JitReportBuilder {

    private final IReadOnlyJITDataModel model;

    public JitReportBuilder(IReadOnlyJITDataModel model) {
        this.model = model;
    }

    public List<MethodProfile> buildAll() {
        List<MethodProfile> out = new ArrayList<>();
        Set<IMetaMember> members = new LinkedHashSet<>();

        for (MetaPackage rootPackage : model.getPackageManager().getRootPackages()) {
            collectMembers(rootPackage, members);
        }

        for (IMetaMember member : members) {
            MethodProfile profile = buildForMember(member);
            if (profile != null) out.add(profile);
        }

        out.sort((a, b) -> {
            int byDeopt = Integer.compare(b.deoptimizations.size(), a.deoptimizations.size());
            if (byDeopt != 0) return byDeopt;
            return Integer.compare(b.totalCompilations, a.totalCompilations);
        });

        return out;
    }

    private void collectMembers(MetaPackage metaPackage, Set<IMetaMember> out) {
        for (MetaClass metaClass : metaPackage.getPackageClasses()) {
            out.addAll(metaClass.getMetaMembers());
        }
        for (MetaPackage childPackage : metaPackage.getChildPackages()) {
            collectMembers(childPackage, out);
        }
    }

    public MethodProfile buildForMember(IMetaMember member) {
        MethodProfile p = new MethodProfile();
        p.fullyQualifiedName = member.getFullyQualifiedMemberName();
        p.shortName = JitReport.shortName(p.fullyQualifiedName);
        p.isCompiled = member.isCompiled();

        List<Compilation> compilations = member.getCompilations();
        if (compilations == null || compilations.isEmpty()) return p;

        p.totalCompilations = compilations.size();

        for (Compilation compilation : compilations) {
            CompilationInfo ci = buildCompilation(member, compilation);
            if (ci == null) continue;

            p.compilations.add(ci);

            String compiler = ci.compiler != null ? ci.compiler.toLowerCase(Locale.ROOT) : "";
            if (compiler.startsWith("c1")) p.c1Count++;
            if (compiler.startsWith("c2")) p.c2Count++;

            p.totalCompileTimeMs += ci.durationMs;
            p.maxCompileTimeMs = Math.max(p.maxCompileTimeMs, ci.durationMs);

            if (p.firstCompileStamp == 0 || ci.stamp < p.firstCompileStamp) {
                p.firstCompileStamp = ci.stamp;
            }
            if (ci.stamp > p.lastCompileStamp) {
                p.lastCompileStamp = ci.stamp;
            }

            p.inliningDecisions.addAll(ci.inlines);
            p.virtualCallSites.addAll(ci.virtualCalls);

            collectDeopts(member, compilation, p.deoptimizations);
        }

        return p;
    }

    private CompilationInfo buildCompilation(IMetaMember member, Compilation c) {
        CompilationInfo ci = new CompilationInfo();

        ci.compileId = c.getCompileID();
        ci.compiler = c.getCompiler();
        ci.level = c.getLevel();
        ci.durationMs = c.getCompilationDuration();

        // Правильні методи для timestamp у JITWatch 1.7.0
        ci.stamp = c.getStampTaskQueued();
        if (ci.stamp == 0) ci.stamp = c.getStampTaskCompilationStart();
        if (ci.stamp == 0) ci.stamp = c.getStampNMethodEmitted();

        ci.osr = c.isOSR();
        ci.nmethodSize = c.getNativeSize();
        ci.bytecodeSize = c.getBytecodeSize();

        AssemblyMethod assembly = c.getAssembly();
        ci.assembly = assembly;

        Tag nmethod = c.getTagNMethod();
        if (nmethod != null) ci.success = true;

        Tag taskDone = c.getTagTaskDone();
        if (taskDone != null) {
            Map<String, String> attrs = taskDone.getAttributes();
            String success = attrs.get("success");
            if (success != null) ci.success = "1".equals(success);
            ci.inlinedBytes = parseInt(attrs.get("inlined_bytes"));
            if (!ci.success) ci.failureReason = findFailureReason(c.getTagTask());
        }

        Task task = c.getTagTask();
        if (task != null) {
            collectParseInformation(member, c, ci, task);
        }

        return ci;
    }

    private void collectParseInformation(IMetaMember member, Compilation compilation,
                                         CompilationInfo ci, Task task) {
        // Використовуємо офіційний API 1.7.0 для обходу TagParse
        try {
            CompilationUtil.visitParseTagsOfCompilation(compilation, new ICompilationVisitable() {
                @Override
                public void visitTag(Tag tag, IParseDictionary iParseDictionary) throws LogParseException {

                }
            });
        } catch (Exception e) {
            System.err.println("Error visiting parse tags for " + member.getFullyQualifiedMemberName());
            e.printStackTrace();
        }
    }

    private void walkParseTree(IMetaMember member, Compilation compilation,
                               CompilationInfo ci, Tag parseTag,
                               IParseDictionary dictionary) {
        String methodId = null;
        Map<String, String> methodAttrs = null;
        int currentBci = -1;

        for (Tag child : parseTag.getChildren()) {
            String tagName = child.getName();
            Map<String, String> attrs = child.getAttributes();

            switch (tagName) {
                case TAG_BC:
                    currentBci = parseInt(attrs.get(ATTR_BCI));
                    break;

                case TAG_METHOD:
                    methodId = attrs.get(ATTR_ID);
                    methodAttrs = attrs;
                    break;

                case TAG_CALL:
                    methodId = attrs.get(ATTR_METHOD);
                    if ("1".equals(attrs.get("virtual"))) {
                        addVirtualCall(member, ci, methodId, attrs, currentBci, dictionary);
                    }
                    break;

                case TAG_INLINE_SUCCESS:
                    addInline(member, ci, methodId, methodAttrs, attrs, true, currentBci, dictionary);
                    break;

                case TAG_INLINE_FAIL:
                    addInline(member, ci, methodId, methodAttrs, attrs, false, currentBci, dictionary);
                    break;

                case TAG_VIRTUAL_CALL:
                    addVirtualCall(member, ci, methodId, attrs, currentBci, dictionary);
                    break;

                case TAG_PARSE:
                    walkParseTree(member, compilation, ci, child, dictionary);
                    break;

                case TAG_LATE_INLINE:
                    walkParseTree(member, compilation, ci, child, dictionary);
                    break;

                default:
                    break;
            }
        }
    }

    private void addInline(IMetaMember member, CompilationInfo ci,
                           String methodId, Map<String, String> methodAttrs,
                           Map<String, String> tagAttrs, boolean success,
                           int bci, IParseDictionary dictionary) {
        InlineInfo ii = new InlineInfo();
        ii.compileId = ci.compileId;
        ii.stamp = ci.stamp;
        ii.caller = member.getFullyQualifiedMemberName();
        ii.callee = resolveMethodName(methodId, dictionary);
        ii.success = success;
        String reason = tagAttrs.get(ATTR_REASON);
        ii.reason = reason != null ? reason : (success ? "inline" : "unknown");
        ii.bci = bci;
        ci.inlines.add(ii);
    }

    private void addVirtualCall(IMetaMember member, CompilationInfo ci,
                                String methodId, Map<String, String> attrs,
                                int bci, IParseDictionary dictionary) {
        VirtualCallInfo v = new VirtualCallInfo();
        v.caller = member.getFullyQualifiedMemberName();
        v.callee = resolveMethodName(methodId, dictionary);
        v.receiver1 = attrs.get("receiver");
        v.receiver1Count = parseInt(attrs.get("receiver_count"));
        v.receiver2 = attrs.get("receiver2");
        v.receiver2Count = parseInt(attrs.get("receiver2_count"));
        v.totalReceivers = v.receiver1Count + v.receiver2Count;
        v.compileId = ci.compileId;
        ci.virtualCalls.add(v);
    }

    private String resolveMethodName(String methodId, IParseDictionary dictionary) {
        if (methodId == null) return "?";
        IMetaMember resolved = ParseUtil.lookupMember(methodId, dictionary, model);
        return resolved != null ? resolved.getFullyQualifiedMemberName() : methodId;
    }

    private void collectDeopts(IMetaMember member, Compilation compilation, List<DeoptInfo> out) {
        Task task = compilation.getTagTask();
        if (task != null) {
            collectDeoptsRecursive(member, compilation, task, out);
        }
    }

    private void collectDeoptsRecursive(IMetaMember member, Compilation compilation,
                                        Tag tag, List<DeoptInfo> out) {
        if (TAG_UNCOMMON_TRAP.equals(tag.getName())) {
            Map<String, String> attrs = tag.getAttributes();
            DeoptInfo d = new DeoptInfo();
            d.method = member.getFullyQualifiedMemberName();
            d.reason = attrs.get(ATTR_REASON);
            d.action = attrs.get(ATTR_ACTION);
            d.bci = parseInt(attrs.get(ATTR_BCI));
            String compileId = attrs.get(ATTR_COMPILE_ID);
            d.compileId = compileId != null ? compileId : compilation.getCompileID();
            d.stamp = ParseUtil.getStamp(attrs);
            out.add(d);
        }
        for (Tag child : tag.getChildren()) {
            collectDeoptsRecursive(member, compilation, child, out);
        }
    }

    private String findFailureReason(Task task) {
        if (task == null) return null;
        for (Tag failure : task.getNamedChildren(TAG_FAILURE)) {
            String reason = failure.getAttributes().get(ATTR_REASON);
            if (reason != null) return reason;
        }
        return null;
    }

    private static int parseInt(String value) {
        if (value == null) return 0;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}