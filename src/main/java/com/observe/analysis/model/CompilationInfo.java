package com.observe.analysis.model;

import com.chrisnewland.jitwatch.model.assembly.AssemblyMethod;
import com.observe.analysis.model.tags.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class CompilationInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    // --- identity / status ---
    public String compileId;
    public int index;
    public String compiler;
    public String compileKind;
    public int level = -1;
    public boolean osr;
    public int osrBci = -1;
    public boolean c2n;
    public boolean failed;
    public boolean success;
    public String failureReason;
    public String signature;
    public String verbose;

    // --- sizes ---
    public int bytecodeSize;
    public int nmethodSize;

    // --- time (milliseconds, as JITWatch reports it) ---
    public long stampQueued;
    public long stampCompilationStart;
    public long stampNMethodEmitted;
    public long durationMs;

    // --- addresses ---
    public String nativeAddress;
    public String entryAddress;

    // --- compiler thread ---
    public String compilerThreadId;
    public String compilerThreadName;

    // --- attributes ---
    public final Map<String, String> taskAttributes = new LinkedHashMap<>();
    public final Map<String, String> nmethodAttributes = new LinkedHashMap<>();
    public final Map<String, String> taskDoneAttributes = new LinkedHashMap<>();
    public int inlinedBytes;
    public long count;
    public long iicount;
    public long backedgeCount;
    public long hotCount;
    public String comment;

    // --- typed events inside the compilation ---
    public final List<InlineInfo> inlines = new ArrayList<>();
    public final List<CallInfo> calls = new ArrayList<>();
    public final List<VirtualCallInfo> virtualCalls = new ArrayList<>();
    public final List<DirectCallInfo> directCalls = new ArrayList<>();
    public final List<PredictedCallInfo> predictedCalls = new ArrayList<>();
    public final List<IntrinsicInfo> intrinsics = new ArrayList<>();
    /**
     * C2 loop optimization decisions: {@code <loop_tree>} and {@code <loop>}.
     */
    public final List<LoopInfo> loops = new ArrayList<>();
    public final List<BranchInfo> branches = new ArrayList<>();
    public final List<TrapInfo> traps = new ArrayList<>();
    public final List<DependencyInfo> dependencies = new ArrayList<>();
    public final List<CastUpInfo> castUps = new ArrayList<>();
    public final List<EliminateAllocationInfo> eliminateAllocations = new ArrayList<>();
    public final List<EliminateLockInfo> eliminateLocks = new ArrayList<>();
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

    // --- raw data ---
    // Third-party JITWatch type, not Serializable. Its content is already
    // snapshotted into the assembly* fields above and MethodProfile.assemblies,
    // so it is excluded from persistence.
    public transient AssemblyMethod assembly;
    public RawTag rawTask;
    public int rawTaskSize;
    public String assemblyArchitecture;
    public String assemblyHeader;
    public String assemblySignature;
    public int assemblyBlocks;
    public int assemblyInstructions;
    public int assemblySafepoints;
    public int assemblyOptimizedVCalls;

    @Override
    public String toString() {
        return String.format("#%s %s level=%d %s %.2fms",
            compileId, compiler, level, osr ? "osr" : "  ", durationMs);
    }
}
