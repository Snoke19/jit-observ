package com.observe.analysis.model;

import com.observe.analysis.model.asm.AssemblyInfo;
import com.observe.analysis.model.tags.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MethodProfile implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    // --- identity ---
    public String fullyQualifiedName;
    public String shortName;
    public String memberName;
    public String abbreviatedName;
    public String metaClassName;
    public String packageName;
    public boolean isConstructor;

    // --- declaration ---
    public int modifier;
    public String modifierString;
    /**
     * Individual modifier flags, decomposed for consumers that need booleans.
     */
    public boolean isPublic;
    public boolean isPrivate;
    public boolean isProtected;
    public boolean isStatic;
    public boolean isFinal;
    public boolean isSynchronized;
    public boolean isNative;
    public boolean isAbstract;
    public boolean isStrictfp;
    /**
     * {@code ACC_SYNTHETIC} (0x1000); java.lang.reflect.Modifier has no constant for it.
     */
    public boolean isSynthetic;
    /**
     * {@code ACC_BRIDGE} (0x0040), likewise not exposed by Modifier.
     */
    public boolean isBridge;
    /**
     * {@code ACC_VARARGS} (0x0080), likewise not exposed by Modifier.
     */
    public boolean isVarArgs;
    public String returnTypeName;
    public String[] paramTypeNames = new String[0];
    public String sourceMethodSignatureRegEx;
    public boolean isCompiled;
    public final List<String> treePath = new ArrayList<>();

    /**
     * Attributes JITWatch collected from all {@code task_queued} tags of this member.
     */
    public final Map<String, String> queuedAttributes = new LinkedHashMap<>();
    /**
     * Attributes collected from all {@code nmethod} tags of this member.
     */
    public final Map<String, String> compiledAttributes = new LinkedHashMap<>();

    // --- bytecode (only if the class is resolvable on the classpath) ---
    public boolean bytecodeAvailable;
    public String bytecodeError;
    public final List<BytecodeInfo> bytecode = new ArrayList<>();

    // --- aggregates ---
    public int totalCompilations;
    public int c1Count;
    public int c2Count;
    public int c2nCount;
    public int osrCount;
    public int failedCount;
    public double totalCompileTimeMs;
    public double maxCompileTimeMs;
    public long firstCompileStamp = Long.MAX_VALUE;
    public long lastCompileStamp = Long.MIN_VALUE;

    // --- compilations ---
    public final List<CompilationInfo> compilations = new ArrayList<>();

    // --- aggregated lists (same as before, but now complete) ---
    public final List<InlineInfo> inliningDecisions = new ArrayList<>();
    public final List<CallInfo> callSites = new ArrayList<>();
    public final List<VirtualCallInfo> virtualCallSites = new ArrayList<>();
    public final List<DirectCallInfo> directCallSites = new ArrayList<>();
    public final List<PredictedCallInfo> predictedCallSites = new ArrayList<>();
    public final List<BranchInfo> branches = new ArrayList<>();
    /**
     * C2 loop optimization decisions across all compilations of this member.
     */
    public final List<LoopInfo> loops = new ArrayList<>();
    /**
     * Runtime deoptimizations (uncommon_trap carrying compile_id/thread).
     */
    public final List<TrapInfo> deoptimizations = new ArrayList<>();
    /**
     * Traps installed by the compiler while parsing.
     */
    public final List<TrapInfo> compileTimeTraps = new ArrayList<>();
    public final List<DependencyInfo> dependencies = new ArrayList<>();
    public final List<CastUpInfo> castUps = new ArrayList<>();
    public final List<EliminateAllocationInfo> eliminateAllocations = new ArrayList<>();
    public final List<EliminateLockInfo> eliminateLocks = new ArrayList<>();
    public final List<IntrinsicInfo> intrinsics = new ArrayList<>();
    public final List<ObserveInfo> observes = new ArrayList<>();
    public final List<HotThrowInfo> hotThrows = new ArrayList<>();
    public final List<AssertNullInfo> assertNulls = new ArrayList<>();
    public final List<InlineLevelDiscountInfo> inlineLevelDiscounts = new ArrayList<>();
    public final List<JVMStartInfo> jvmStarts = new ArrayList<>();
    public final List<FailureInfo> failures = new ArrayList<>();
    public final List<LateInlineInfo> lateInlines = new ArrayList<>();
    public final List<MakeNotEntrantInfo> makeNotEntrants = new ArrayList<>();
    public final List<DeoptimizedInfo> deoptimizedEvents = new ArrayList<>();
    public final List<DictionaryEntryInfo> dictionaryEntries = new ArrayList<>();
    public final List<BytecodeOpInfo> bytecodeOps = new ArrayList<>();
    public final List<StartCompileThreadInfo> compileThreads = new ArrayList<>();
    public final List<RegallocInfo> regallocs = new ArrayList<>();
    public final List<PhaseInfo> phases = new ArrayList<>();
    public final List<CodeCacheInfo> codeCacheSnapshots = new ArrayList<>();
    public final List<ParseInfo> parseTrees = new ArrayList<>();
    public final List<StampInfo> parseDone = new ArrayList<>();
    public final List<TaskDoneInfo> taskDone = new ArrayList<>();
    public final List<AssemblyInfo> assemblies = new ArrayList<>();

    public long getFirstCompileStamp() {
        return firstCompileStamp == Long.MAX_VALUE ? 0 : firstCompileStamp;
    }

    public long getLastCompileStamp() {
        return lastCompileStamp == Long.MIN_VALUE ? 0 : lastCompileStamp;
    }

    @Override
    public String toString() {
        return String.format("%s  compilations=%d (C1=%d, C2=%d)  time=%.2fms  deopts=%d",
            shortName, totalCompilations, c1Count, c2Count,
            totalCompileTimeMs, deoptimizations.size());
    }
}
