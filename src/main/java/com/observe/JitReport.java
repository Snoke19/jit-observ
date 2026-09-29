package com.observe;

import com.chrisnewland.jitwatch.model.assembly.AssemblyMethod;

import java.util.ArrayList;
import java.util.List;

public class JitReport {

    public static class MethodProfile {
        public String fullyQualifiedName;
        public String shortName;
        public boolean isCompiled;
        public int totalCompilations;
        public int c1Count;
        public int c2Count;
        public double totalCompileTimeMs;
        public double maxCompileTimeMs;
        public long firstCompileStamp;
        public long lastCompileStamp;

        public List<CompilationInfo> compilations = new ArrayList<>();
        public List<InlineInfo> inliningDecisions = new ArrayList<>();
        public List<DeoptInfo> deoptimizations = new ArrayList<>();
        public List<VirtualCallInfo> virtualCallSites = new ArrayList<>();

        @Override
        public String toString() {
            return String.format("%s  compilations=%d (C1=%d, C2=%d)  time=%.2fms  deopts=%d",
                shortName, totalCompilations, c1Count, c2Count,
                totalCompileTimeMs, deoptimizations.size());
        }
    }

    public static class CompilationInfo {

        public String compileId;
        public String compiler;
        public int level;
        public long durationMs;
        public long stamp;

        public boolean osr;
        public boolean success;

        public int bytecodeSize;
        public int nmethodSize;
        public int inlinedBytes;

        public String failureReason;

        public AssemblyMethod assembly;

        public List<InlineInfo> inlines = new ArrayList<>();
        public List<VirtualCallInfo> virtualCalls = new ArrayList<>();
    }

    public static class InlineInfo {
        public String caller;
        public String callee;
        public boolean success;
        public String reason;
        public int bci;              // -1 якщо невідомо
        public String compileId;
        public long stamp;

        @Override
        public String toString() {
            return String.format("    %s %s → %s  [%s]",
                success ? "✓" : "✗", shortName(caller), shortName(callee), reason);
        }
    }

    public static class DeoptInfo {
        public String method;
        public String reason;        // unstable_if, class_check, null_check, ...
        public String action;        // reinterpret, make_not_entrant, maybe_recompile
        public int bci;
        public String compileId;
        public long stamp;

        @Override
        public String toString() {
            return String.format("    DEOPT %s  reason=%s action=%s bci=%d",
                shortName(method), reason, action, bci);
        }
    }

    public static class VirtualCallInfo {
        public String caller;
        public String callee;
        public String receiver1;
        public int receiver1Count;
        public String receiver2;
        public int receiver2Count;
        public int totalReceivers;
        public String compileId;

        @Override
        public String toString() {
            return String.format("    VCALL %s → %s  %s=%d %s=%d  total=%d",
                shortName(caller), shortName(callee),
                receiver1, receiver1Count,
                receiver2 != null ? receiver2 : "-",
                receiver2Count, totalReceivers);
        }
    }

    public static String shortName(String fqn) {
        if (fqn == null) return "?";
        int paren = fqn.indexOf('(');
        String head = paren >= 0 ? fqn.substring(0, paren) : fqn;
        String sig = paren >= 0 ? fqn.substring(paren) : "";
        int cut = Math.max(head.lastIndexOf('/'), head.lastIndexOf('.'));
        if (cut < 0) return head + sig;
        String before = head.substring(0, cut);
        int prev = Math.max(before.lastIndexOf('/'), before.lastIndexOf('.'));
        String cls = prev >= 0 ? before.substring(prev + 1) : before;
        return cls + "." + head.substring(cut + 1) + sig;
    }
}