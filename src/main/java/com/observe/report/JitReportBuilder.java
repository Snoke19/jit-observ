package com.observe.report;

import com.chrisnewland.jitwatch.compilation.CompilationUtil;
import com.chrisnewland.jitwatch.compilation.ICompilationVisitable;
import com.chrisnewland.jitwatch.model.*;
import com.chrisnewland.jitwatch.model.assembly.AssemblyBlock;
import com.chrisnewland.jitwatch.model.assembly.AssemblyInstruction;
import com.chrisnewland.jitwatch.model.assembly.AssemblyMethod;
import com.chrisnewland.jitwatch.model.bytecode.BytecodeInstruction;
import com.chrisnewland.jitwatch.model.bytecode.Opcode;
import com.chrisnewland.jitwatch.parser.ILogParser;
import com.chrisnewland.jitwatch.util.DisassemblyUtil;
import com.chrisnewland.jitwatch.util.ParseUtil;
import com.observe.model.*;
import com.observe.model.asm.AssemblyBlockInfo;
import com.observe.model.asm.AssemblyInfo;
import com.observe.model.asm.AssemblyInstructionInfo;
import com.observe.model.tags.*;

import java.lang.reflect.Modifier;
import java.util.*;

import static com.chrisnewland.jitwatch.core.JITWatchConstants.*;
import static com.observe.util.Attrs.*;

// java.lang.Record (Java 14+) matches the simple name `Record` too; this
// single-type import makes the model type win at every use site.

/**
 * Extracts <b>all</b> of the information JITWatch obtained while parsing.
 *
 * <p>The strategy is "lose nothing":
 * <ol>
 *   <li>a {@link RawTag} is built from the raw {@code <task>} tree - literally all of the XML;</li>
 *   <li>the same tree is then walked and every known tag is turned into a typed record;</li>
 *   <li>every typed record keeps a full copy of the source attributes in {@code attrs},
 *       so even attributes we do not model explicitly are preserved;</li>
 *   <li>when an id cannot be resolved, the raw id is shown rather than nothing at all.</li>
 * </ol>
 */
public class JitReportBuilder {

    private final IReadOnlyJITDataModel model;
    private final ILogParser parser;

    /**
     * JITWatch 1.7.0 has no constants for the C2 loop tags; these are the raw names.
     */
    private static final String TAG_LOOP_TREE_NAME = "loop_tree";
    private static final String TAG_LOOP_NAME = "loop";

    /**
     * Tags that have a dedicated typed record.
     */
    private static final Set<String> MODELLED_TAGS = new LinkedHashSet<>(Arrays.asList(
        TAG_TASK, TAG_TASK_QUEUED, TAG_NMETHOD, TAG_PRINT_NMETHOD, TAG_TASK_DONE,
        TAG_PARSE, TAG_PARSE_DONE, TAG_BC, TAG_CALL, TAG_DIRECT_CALL,
        TAG_PREDICTED_CALL, TAG_VIRTUAL_CALL, TAG_INLINE_SUCCESS, TAG_INLINE_FAIL,
        TAG_INTRINSIC, TAG_BRANCH, TAG_UNCOMMON_TRAP, TAG_DEPENDENCY, TAG_CAST_UP,
        TAG_ELIMINATE_ALLOCATION, TAG_ELIMINATE_LOCK, TAG_ASSERT_NULL, TAG_HOT_THROW,
        TAG_INLINE_LEVEL_DISCOUNT, TAG_OBSERVE, TAG_FAILURE, TAG_LATE_INLINE,
        TAG_JVMS, TAG_TYPE, TAG_KLASS, TAG_METHOD, TAG_CODE_CACHE,
        TAG_START_COMPILE_THREAD, TAG_PHASE, TAG_PHASE_DONE,
        "regalloc", "make_not_entrant", "deoptimized",
        TAG_LOOP_TREE_NAME, TAG_LOOP_NAME));

    /**
     * How many tags of each type were encountered while walking.
     */
    private final Map<String, Integer> tagCensus = new LinkedHashMap<>();

    /**
     * Tag names the walker had no case for. They are still preserved in RawTag, this
     * just makes it obvious which ones would benefit from a typed record next.
     */
    private final Set<String> unknownTags = new LinkedHashSet<>();

    /**
     * Runtime deoptimizations recovered from the raw log, keyed by member name.
     */
    private Map<String, List<TrapInfo>> runtimeTrapIndex;

    public JitReportBuilder(ILogParser parser) {
        this.parser = parser;
        this.model = parser.getModel();
    }

    public IReadOnlyJITDataModel getModel() {
        return model;
    }

    // ==================================================================
    //  Walk context
    // ==================================================================

    /**
     * Walk state for a single {@code <task>} tree.
     * {@code bci} - the latest bytecode index seen in a {@code <bc>} tag,
     * {@code lastCallMethod} - the callee id of the most recent {@code <call>} (this is
     * where the callee of {@code inline_success}/{@code inline_fail} comes from, because
     * in a HotSpot log those tags carry no method attribute of their own),
     * {@code scope} - the method we are currently in the context of.
     */
    private static class Ctx {
        final CompilationInfo ci;
        final IParseDictionary dict;
        String scope;

        Ctx(CompilationInfo ci, IParseDictionary dict, String scope) {
            this.ci = ci;
            this.dict = dict;
            this.scope = scope;
        }

        Integer bci;
        /**
         * id of the latest {@code <call method='..'>} - the callee of inline_success/fail.
         */
        String lastCallMethod;
        /**
         * id of the latest {@code <method id='..'>} declaration - fallback.
         */
        String lastDeclaredMethod;
        int depth;

        /**
         * {@code idx} of the enclosing {@code <loop_tree>} while inside a loop body.
         */
        final Deque<Integer> loopStack = new ArrayDeque<>();
        /**
         * Index into {@code ci.inlines} of the inline decision whose {@code <parse>}
         * scope we are inside, or null at the top level of the compilation.
         */
        final Deque<Integer> inlineStack = new ArrayDeque<>();
        /**
         * Index of the most recent inline decision at this nesting level, or null.
         */
        Integer lastInlineIndex;

        Ctx child(String newScope) {
            Ctx c = new Ctx(ci, dict, newScope);
            c.depth = depth + 1;
            return c;
        }
    }

    // ==================================================================
    //  Parser data
    // ==================================================================

    public ParserInfo buildParserInfo(String logFilePath) {
        ParserInfo info = new ParserInfo();
        info.logFile = logFilePath;
        info.vmCommand = parser.getVMCommand();
        info.hasParseError = parser.hasParseError();
        try {
            info.hiddenClassWarningNeeded = parser.isHiddenClassWarningNeeded();
            info.hiddenClassWarning = parser.getHiddenClassWarningMessage();
        } catch (Throwable ignored) {
            // optional information
        }
        try {
            info.assemblyAvailable = DisassemblyUtil.isDisassemblerAvailable();
            info.disassemblerFilename = DisassemblyUtil.getDisassemblerFilename();
            info.disassemblerLibraryPath = DisassemblyUtil.getDynamicLibraryPath();
        } catch (Throwable ignored) {
            // optional information
        }

        ParsedClasspath classpath = parser.getParsedClasspath();
        if (classpath != null && classpath.getClassLocations() != null) {
            info.classLocations.addAll(classpath.getClassLocations());
        }

        SplitLog splitLog = parser.getSplitLog();
        if (splitLog != null) {
            info.headerLines = size(splitLog.getHeaderLines());
            info.classLoaderLines = size(splitLog.getClassLoaderLines());
            info.compilationLines = size(splitLog.getCompilationLines());
            info.assemblyLines = size(splitLog.getAssemblyLines());
            copyNumbered(info.header, splitLog.getHeaderLines());
        }

        // locatedClasses / modelParseErrors stay empty: IReadOnlyJITDataModel in 1.7.0
        // has no accessor for either (checked the interface, JITDataModel and
        // PackageManager - only getClassLocations on the parser's ParsedClasspath, which
        // is already collected into ParserInfo.classLocations above). The fields exist so
        // a later JITWatch that does expose them needs no API change here.
        return info;
    }

    private void copyNumbered(List<HeaderLine> target, List<?> lines) {
        if (lines == null) return;
        for (Object o : lines) {
            com.chrisnewland.jitwatch.model.NumberedLine nl =
                (com.chrisnewland.jitwatch.model.NumberedLine) o;
            target.add(new HeaderLine(nl.getLineNumber(), nl.getLine()));
        }
    }

    private int size(List<?> list) {
        return list == null ? 0 : list.size();
    }

    // ==================================================================
    //  Model data
    // ==================================================================

    public ModelInfo buildModelInfo() {
        ModelInfo info = new ModelInfo();
        info.jdkMajorVersion = model.getJDKMajorVersion();
        info.baseTimestamp = model.getBaseTimestamp();

        readRootTag(info);
        readStats(info);
        readEvents(info);
        readCodeCacheEvents(info);
        readCompilerThreads(info);

        info.unhandledTagCount = CompilationUtil.getUnhandledTagCount();
        return info;
    }

    private void readRootTag(ModelInfo info) {
        Tag root = model.getEndOfLogTag();
        if (root == null) return;
        info.rootTag = snapshot(root);

        Map<String, String> rootAttrs = root.getAttributes();
        info.jitStats.put("hotspotLogVersion", asLong(rootAttrs, "version"));
        info.jitStats.put("processId", asLong(rootAttrs, "process"));
        info.jitStats.put("logTimeMs", asLong(rootAttrs, "time_ms"));

        Tag vmVersion = root.getFirstNamedChild(TAG_VM_VERSION);
        if (vmVersion != null) {
            info.vmName = textOf(vmVersion, "name");
            info.vmRelease = textOf(vmVersion, TAG_RELEASE);
            info.vmInfo = textOf(vmVersion, "info");
        }
        Tag vmArgs = root.getFirstNamedChild(TAG_VM_ARGUMENTS);
        if (vmArgs != null) {
            info.vmCommandLine = textOf(vmArgs, "args");
            info.launcher = textOf(vmArgs, "launcher");
            Tag command = vmArgs.getFirstNamedChild(TAG_COMMAND);
            if (command != null) {
                info.vmCommandTag = command.getTextContent();
            }
        }
        Tag tty = root.getFirstNamedChild(TAG_TTY);
        if (tty != null && tty.getTextContent() != null) {
            info.tty = tty.getTextContent().trim();
        }
    }

    private void readStats(ModelInfo info) {
        JITStats stats = model.getJITStats();
        if (stats == null) return;
        info.jitStats.put("classes", stats.getCountClass());
        info.jitStats.put("methods", stats.getCountMethod());
        info.jitStats.put("constructors", stats.getCountConstructor());
        info.jitStats.put("compilerThreads", stats.getCountCompilerThreads());
        info.jitStats.put("compiledByC1", stats.getCountC1());
        info.jitStats.put("compiledByC2", stats.getCountC2());
        info.jitStats.put("compiledByC2N", stats.getCountC2N());
        info.jitStats.put("osrCompilations", stats.getCountOSR());
        info.jitStats.put("public", stats.getCountPublic());
        info.jitStats.put("protected", stats.getCountProtected());
        info.jitStats.put("private", stats.getCountPrivate());
        info.jitStats.put("static", stats.getCountStatic());
        info.jitStats.put("final", stats.getCountFinal());
        info.jitStats.put("synchronized", stats.getCountSynchronized());
        info.jitStats.put("strictfp", stats.getCountStrictfp());
        info.jitStats.put("native", stats.getCountNative());
        info.jitStats.put("abstract", stats.getCountAbstract());
        info.jitStats.put("totalCompileTimeMs", stats.getTotalCompileTime());
        info.jitStats.put("totalCompiledMethods", stats.getTotalCompiledMethods());
        info.nativeBytesTotal = stats.getNativeBytes();
    }

    private void readEvents(ModelInfo info) {
        List<JITEvent> events = model.getEventListCopy();
        if (events == null) return;
        info.eventCount = events.size();
        for (JITEvent e : events) {
            EventEntry entry = new EventEntry();
            entry.stamp = e.getStamp();
            EventType type = e.getEventType();
            String text = type == null ? null : type.getText();
            entry.type = text != null ? text : (type == null ? "?" : type.name());
            IMetaMember member = e.getEventMember();
            if (member != null) {
                entry.member = member.getFullyQualifiedMemberName();
            }
            Integer c = info.eventHistogram.get(entry.type);
            info.eventHistogram.put(entry.type, c == null ? 1 : c + 1);
            info.events.add(entry);
        }
    }

    private void readCodeCacheEvents(ModelInfo info) {
        List<CodeCacheEvent> ccEvents = model.getCodeCacheEvents();
        if (ccEvents == null) return;
        info.codeCacheEventCount = ccEvents.size();
        for (CodeCacheEvent e : ccEvents) {
            CodeCacheEntry entry = new CodeCacheEntry();
            entry.type = e.getEventType() == null ? "?" : e.getEventType().name();
            entry.stamp = e.getStamp();
            entry.nativeCodeSize = e.getNativeCodeSize();
            entry.freeCodeCache = e.getFreeCodeCache();
            entry.nativeAddress = e.getNativeAddress();
            entry.compilationLevel = e.getCompilationLevel();
            Compilation c = e.getCompilation();
            if (c != null) {
                entry.compileId = c.getCompileID();
                IMetaMember m = c.getMember();
                if (m != null) {
                    entry.method = m.getFullyQualifiedMemberName();
                }
            }
            info.codeCacheEvents.add(entry);
        }
    }

    private void readCompilerThreads(ModelInfo info) {
        List<CompilerThread> threads = model.getCompilerThreads();
        if (threads == null) return;
        for (CompilerThread t : threads) {
            ThreadEntry entry = new ThreadEntry();
            entry.threadId = t.getThreadId();
            entry.threadName = t.getThreadName();
            entry.largestNativeSize = t.getLargestNativeSize();
            entry.largestBytecodeSize = t.getLargestBytecodeSize();
            entry.earliestQueuedTime = t.getEarliestQueuedTime();
            entry.latestNMethodEmittedTime = t.getLatestNMethodEmittedTime();
            List<Compilation> comps = t.getCompilations();
            if (comps != null) {
                entry.compilationCount = comps.size();
                for (Compilation c : comps) {
                    entry.compileIds.add(c.getCompileID());
                }
            }
            info.compilerThreads.add(entry);
        }
    }

    private String textOf(Tag parent, String childName) {
        Tag child = parent.getFirstNamedChild(childName);
        if (child == null) return null;
        String s = child.getTextContent();
        return s == null ? null : s.trim();
    }

    // ==================================================================
    //  Packages and classes
    // ==================================================================

    public List<PackageNode> buildPackageTree() {
        List<PackageNode> roots = new ArrayList<>();
        PackageManager pm = model.getPackageManager();
        if (pm == null) return roots;
        List<MetaPackage> rootPackages = pm.getRootPackages();
        if (rootPackages == null) return roots;
        for (MetaPackage p : rootPackages) {
            roots.add(buildPackageNode(p, null));
        }
        return roots;
    }

    private PackageNode buildPackageNode(MetaPackage metaPackage, String parentName) {
        PackageNode node = new PackageNode();
        node.name = metaPackage.getName();
        node.parentName = parentName;
        node.hasCompiledClasses = metaPackage.hasCompiledClasses();

        List<MetaPackage> childPackages = metaPackage.getChildPackages();
        if (childPackages != null) {
            for (MetaPackage child : childPackages) {
                node.children.add(buildPackageNode(child, metaPackage.getName()));
            }
        }
        List<MetaClass> classes = metaPackage.getPackageClasses();
        if (classes != null) {
            for (MetaClass c : classes) {
                node.classes.add(buildClassNode(c));
            }
        }
        return node;
    }

    private ClassNode buildClassNode(MetaClass metaClass) {
        ClassNode node = new ClassNode();
        node.name = metaClass.getName();
        node.fullyQualifiedName = metaClass.getFullyQualifiedName();
        node.isInterface = metaClass.isInterface();
        node.isMissingDef = metaClass.isMissingDef();
        node.hasCompiledMethods = metaClass.hasCompiledMethods();
        MetaPackage pkg = metaClass.getPackage();
        if (pkg != null) {
            node.packageName = pkg.getName();
        }
        List<String> treePath = metaClass.getTreePath();
        if (treePath != null) {
            node.treePath.addAll(treePath);
        }
        List<IMetaMember> members = metaClass.getMetaMembers();
        if (members != null) {
            for (IMetaMember m : members) {
                node.members.add(buildForMember(m));
            }
        }
        return node;
    }

    /**
     * Flat list of every member of every class, sorted by "interestingness".
     */
    public List<MethodProfile> buildAll() {
        List<MethodProfile> out = new ArrayList<>();
        for (PackageNode root : buildPackageTree()) {
            collectMembers(root, out);
        }
        out.sort((a, b) -> {
            int byDeopt = Integer.compare(b.deoptimizations.size(), a.deoptimizations.size());
            if (byDeopt != 0) return byDeopt;
            int byInline = Integer.compare(b.inliningDecisions.size(), a.inliningDecisions.size());
            if (byInline != 0) return byInline;
            return Integer.compare(b.totalCompilations, a.totalCompilations);
        });
        return out;
    }

    private void collectMembers(PackageNode node, List<MethodProfile> out) {
        for (ClassNode c : node.classes) {
            out.addAll(c.members);
        }
        for (PackageNode child : node.children) {
            collectMembers(child, out);
        }
    }

    // ==================================================================
    //  Method
    // ==================================================================

    public MethodProfile buildForMember(IMetaMember member) {
        MethodProfile p = new MethodProfile();
        p.fullyQualifiedName = member.getFullyQualifiedMemberName();
        p.shortName = shortName(p.fullyQualifiedName);
        p.memberName = member.getMemberName();
        p.abbreviatedName = member.getAbbreviatedFullyQualifiedMemberName();
        p.isCompiled = member.isCompiled();
        p.isConstructor = member.isConstructor();
        p.modifier = member.getModifier();
        p.modifierString = member.getModifierString();
        // Decompose the modifier int once, here. Modifier covers the standard flags;
        // ACC_SYNTHETIC / ACC_BRIDGE / ACC_VARARGS have no Modifier constant, so they are
        // tested by bit (class file access flags, JVM spec 4.1, 4.5, 4.6).
        p.isPublic = Modifier.isPublic(p.modifier);
        p.isPrivate = Modifier.isPrivate(p.modifier);
        p.isProtected = Modifier.isProtected(p.modifier);
        p.isStatic = Modifier.isStatic(p.modifier);
        p.isFinal = Modifier.isFinal(p.modifier);
        p.isSynchronized = Modifier.isSynchronized(p.modifier);
        p.isNative = Modifier.isNative(p.modifier);
        p.isAbstract = Modifier.isAbstract(p.modifier);
        p.isStrictfp = Modifier.isStrict(p.modifier);
        p.isSynthetic = (p.modifier & 0x1000) != 0;
        p.isBridge = (p.modifier & 0x0040) != 0;
        p.isVarArgs = (p.modifier & 0x0080) != 0;
        p.returnTypeName = member.getReturnTypeName();
        p.sourceMethodSignatureRegEx = member.getSourceMethodSignatureRegEx();

        String[] params = member.getParamTypeNames();
        if (params != null) {
            p.paramTypeNames = params;
        }

        MetaClass metaClass = member.getMetaClass();
        if (metaClass != null) {
            p.metaClassName = metaClass.getFullyQualifiedName();
            MetaPackage pkg = metaClass.getPackage();
            if (pkg != null) {
                p.packageName = pkg.getName();
            }
            List<String> treePath = metaClass.getTreePath();
            if (treePath != null) {
                p.treePath.addAll(treePath);
            }
        }

        mergeAttributes(p.queuedAttributes, member.getQueuedAttributes());
        mergeAttributes(p.compiledAttributes, member.getCompiledAttributes());

        collectBytecode(member, p);

        List<Compilation> compilations = member.getCompilations();
        if (compilations == null || compilations.isEmpty()) {
            return p;
        }

        p.totalCompilations = compilations.size();

        for (Compilation compilation : compilations) {
            CompilationInfo ci = buildCompilation(member, compilation);
            p.compilations.add(ci);

            String compiler = ci.compiler != null ? ci.compiler.toLowerCase(Locale.ROOT) : "";
            if (ci.c2n) {
                p.c2nCount++;
            } else if (compiler.startsWith("c1")) {
                p.c1Count++;
            } else if (compiler.startsWith("c2")) {
                p.c2Count++;
            }
            if (ci.osr) p.osrCount++;
            if (ci.failed) p.failedCount++;

            p.totalCompileTimeMs += ci.durationMs;
            p.maxCompileTimeMs = Math.max(p.maxCompileTimeMs, ci.durationMs);

            if (ci.stampQueued > 0 && (p.firstCompileStamp == Long.MAX_VALUE
                || ci.stampQueued < p.firstCompileStamp)) {
                p.firstCompileStamp = ci.stampQueued;
            }
            if (ci.stampNMethodEmitted > p.lastCompileStamp) {
                p.lastCompileStamp = ci.stampNMethodEmitted;
            }

            p.inliningDecisions.addAll(ci.inlines);
            p.callSites.addAll(ci.calls);
            p.virtualCallSites.addAll(ci.virtualCalls);
            p.directCallSites.addAll(ci.directCalls);
            p.predictedCallSites.addAll(ci.predictedCalls);
            p.branches.addAll(ci.branches);
            p.loops.addAll(ci.loops);
            p.dependencies.addAll(ci.dependencies);
            p.castUps.addAll(ci.castUps);
            p.eliminateAllocations.addAll(ci.eliminateAllocations);
            p.eliminateLocks.addAll(ci.eliminateLocks);
            p.intrinsics.addAll(ci.intrinsics);
            p.observes.addAll(ci.observes);
            p.hotThrows.addAll(ci.hotThrows);
            p.assertNulls.addAll(ci.assertNulls);
            p.inlineLevelDiscounts.addAll(ci.inlineLevelDiscounts);
            p.jvmStarts.addAll(ci.jvmStarts);
            p.failures.addAll(ci.failures);
            p.lateInlines.addAll(ci.lateInlines);
            p.makeNotEntrants.addAll(ci.makeNotEntrants);
            p.deoptimizedEvents.addAll(ci.deoptimizedEvents);
            p.dictionaryEntries.addAll(ci.dictionaryEntries);
            p.bytecodeOps.addAll(ci.bytecodeOps);
            p.compileThreads.addAll(ci.compileThreads);
            p.regallocs.addAll(ci.regallocs);
            p.phases.addAll(ci.phases);
            p.codeCacheSnapshots.addAll(ci.codeCacheSnapshots);
            p.parseTrees.addAll(ci.parseTrees);
            p.parseDone.addAll(ci.parseDone);
            p.taskDone.addAll(ci.taskDone);

            for (TrapInfo t : ci.traps) {
                if (t.isRuntime()) {
                    p.deoptimizations.add(t);
                } else {
                    p.compileTimeTraps.add(t);
                }
            }

            if (ci.assembly != null) {
                p.assemblies.add(snapshotAssembly(ci.assembly));
            }
        }

        // Traps found by walking <task> are always compile-time. Runtime deoptimizations
        // live outside every <task> and are collected separately.
        collectRuntimeDeoptimizations(p, member);

        return p;
    }

    /**
     * Runtime deoptimizations for one member.
     *
     * <p>JITWatch 1.7.0 cannot supply these through its model, which is why this method
     * exists at all. Verified by reflection over the shipped jar:
     *
     * <ul>
     *   <li>{@code EventType} has no DEOPTIMIZATION / UNCOMMON_TRAP value - the enum is
     *       QUEUE, NMETHOD_C1, NMETHOD_C2, NMETHOD_C2N, NMETHOD_J9, NMETHOD_ZING,
     *       NMETHOD_FALCON, NMETHOD_JVMCI, TASK - so
     *       {@code model.getEventListCopy()} has no deoptimization events at all;</li>
     *   <li>{@code JITEvent} exposes only stamp, eventType, eventMember and toString,
     *       with no access to the individual trap attributes;</li>
     *   <li>{@code model.getEndOfLogTag()} returns {@code <hotspot_log_done>}, which has
     *       no children and no parent, so the top-level {@code <uncommon_trap>} tags are
     *       not reachable through the tag tree either. A full reflective sweep of the
     *       parser, model, SplitLog, classpath and config found no such tag anywhere -
     *       JITWatch parses them and discards them.</li>
     * </ul>
     *
     * <p>What does survive is the raw text: {@code SplitLog.getCompilationLines()} keeps
     * every line of the compilation section verbatim, and each top-level
     * {@code <uncommon_trap thread='..'>} is immediately followed by a
     * {@code <jvms method='..'>} line naming the method that deoptimized. So the traps
     * are recovered from those two lines together, which is lossless for every
     * attribute they carry.
     *
     * <p>Matching is done on the member name from {@code <jvms>} (falling back to
     * {@code compile_id} against the member's compilations when {@code <jvms>} is
     * absent), because that is the only reliable identity on the line.
     */
    private void collectRuntimeDeoptimizations(MethodProfile p, IMetaMember member) {
        String memberName = member.getFullyQualifiedMemberName();
        if (memberName == null) return;
        List<TrapInfo> traps = runtimeTrapsByMember().get(memberName.replace('/', '.'));
        if (traps == null) return;
        p.deoptimizations.addAll(traps);
    }

    /**
     * Index of every runtime deoptimization in the log, keyed by member name.
     * Built once on first use - scanning the compilation lines once per member would
     * otherwise be 3,685 x 19,382 line comparisons.
     */
    private Map<String, List<TrapInfo>> runtimeTrapsByMember() {
        if (runtimeTrapIndex != null) return runtimeTrapIndex;
        runtimeTrapIndex = new LinkedHashMap<>();
        if (parser == null) return runtimeTrapIndex;

        SplitLog splitLog;
        try {
            splitLog = parser.getSplitLog();
        } catch (Throwable ignored) {
            return runtimeTrapIndex;
        }
        if (splitLog == null) return runtimeTrapIndex;
        List<com.chrisnewland.jitwatch.model.NumberedLine> lines = splitLog.getCompilationLines();
        if (lines == null) return runtimeTrapIndex;

        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i).getLine();
            if (text == null || !text.startsWith("<uncommon_trap")) continue;
            Map<String, String> attrs = parseAttributes(text);
            // Only the top-level form has a thread; a trap inside a <task> never does,
            // and those are already reported as compile-time traps by walk().
            String thread = attrs.get(ATTR_THREAD);
            if (thread == null) continue;

            // the <jvms> line directly below names the method that deoptimized
            String jvmsMethod = null;
            Integer jvmsBci = null;
            for (int j = i + 1; j < Math.min(i + 3, lines.size()); j++) {
                String next = lines.get(j).getLine();
                if (next == null) continue;
                if (next.startsWith("<jvms")) {
                    Map<String, String> ja = parseAttributes(next);
                    jvmsMethod = ja.get(ATTR_METHOD);
                    jvmsBci = parseIntOrNull(ja.get(ATTR_BCI));
                    break;
                }
                if (next.startsWith("<uncommon_trap") || next.startsWith("<task")) break;
            }
            if (jvmsMethod == null) continue;
            if (memberKeyFromJvms(jvmsMethod).isEmpty()) continue;

            TrapInfo t = new TrapInfo();
            t.phase = "RUNTIME";
            // <jvms method='...'> carries the full JVM descriptor
            // ("com.observe.test.PriceCalculator calculate (Lcom/observe/test/Order;)D")
            // while an IMetaMember is named without it, so the index is keyed on the
            // class+method prefix and the untouched value is kept on the record.
            t.methodSignature = jvmsMethod;
            t.method = memberKeyFromJvms(jvmsMethod);
            t.thread = thread;
            t.reason = attrs.get(ATTR_REASON);
            t.action = attrs.get(ATTR_ACTION);
            t.bci = jvmsBci;
            t.compileKind = attrs.get(ATTR_COMPILE_KIND);
            t.compiler = attrs.get(ATTR_COMPILER);
            t.debugId = attrs.get("debug_id");
            t.level = parseIntOrMinusOne(attrs.get(ATTR_LEVEL));
            t.compileId = attrs.get(ATTR_COMPILE_ID);
            t.stampSeconds = parseDoubleOrMinusOne(attrs.get(ATTR_STAMP));
            t.stamp = ParseUtil.getStamp(attrs);
            // every attribute of the source line is kept, so nothing is lost
            t.attrs.putAll(attrs);

            runtimeTrapIndex
                .computeIfAbsent(t.method, k -> new ArrayList<>())
                .add(t);
        }
        return runtimeTrapIndex;
    }

    /**
     * Parse the attributes out of a single log line such as
     * {@code <uncommon_trap thread='1' reason='x'/>}. ParseUtil in 1.7.0 only offers
     * attribute accessors that take an already-built {@link Tag}, and the lines recovered
     * from SplitLog are plain text, so they are read here.
     */
    private static Map<String, String> parseAttributes(String line) {
        Map<String, String> out = new LinkedHashMap<>();
        if (line == null) return out;
        int i = 0;
        int n = line.length();
        while (i < n) {
            int eq = line.indexOf('=', i);
            if (eq < 0) break;
            int nameEnd = eq;
            while (nameEnd > i && Character.isWhitespace(line.charAt(nameEnd - 1))) {
                nameEnd--;
            }
            int nameStart = nameEnd;
            while (nameStart > 0) {
                char c = line.charAt(nameStart - 1);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == ':') {
                    nameStart--;
                } else {
                    break;
                }
            }
            if (nameEnd <= nameStart) {
                i = eq + 1;
                continue;
            }
            int q = eq + 1;
            while (q < n && Character.isWhitespace(line.charAt(q))) q++;
            if (q >= n) break;
            char quote = line.charAt(q);
            int close = line.indexOf(quote, q + 1);
            if (close < 0) break;
            out.put(line.substring(nameStart, nameEnd), unescape(line.substring(q + 1, close)));
            i = close + 1;
        }
        return out;
    }

    /**
     * Reverse of the entity escaping the HotSpot log writer applies.
     */
    private static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        return s.replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'")
            .replace("&amp;", "&");
    }

    /**
     * Reduce a {@code <jvms method='..'>} value to the class+method prefix that
     * {@code IMetaMember.getFullyQualifiedMemberName()} uses, i.e. strip the trailing
     * JVM descriptor. Type names use '/' in the log and '.' in the model.
     */
    private static String memberKeyFromJvms(String jvmsMethod) {
        String s = jvmsMethod.replace('/', '.');
        int paren = s.indexOf(" (");
        if (paren > 0) s = s.substring(0, paren);
        // <jvms method='pkg.Class method(...)'> separates class from method with a space,
        // whereas IMetaMember.getFullyQualifiedMemberName() joins them with a dot.
        s = s.replace(' ', '.');
        return s.trim();
    }

    private Integer parseIntOrNull(String s) {
        if (s == null) return null;
        try {
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private int parseIntOrMinusOne(String s) {
        if (s == null) return -1;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private double parseDoubleOrMinusOne(String s) {
        if (s == null) return -1;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void collectBytecode(IMetaMember member, MethodProfile p) {
        try {
            List<BytecodeInstruction> instructions = member.getInstructions();
            if (instructions == null) {
                return;
            }
            p.bytecodeAvailable = true;
            for (BytecodeInstruction bi : instructions) {
                BytecodeInfo info = new BytecodeInfo();
                info.offset = bi.getOffset();
                Opcode opcode = bi.getOpcode();
                info.mnemonic = opcode == null ? null : opcode.getMnemonic();
                info.comment = bi.getComment();
                if (bi.hasParameters()) {
                    List<?> params = bi.getParameters();
                    if (params != null) {
                        for (Object param : params) {
                            info.parameters.add(String.valueOf(param));
                        }
                    }
                }
                p.bytecode.add(info);
            }
        } catch (Throwable t) {
            // Bytecode may be unavailable (class not on the classpath); that is not a parse error
            p.bytecodeError = t.getClass().getSimpleName()
                + (t.getMessage() != null ? ": " + t.getMessage() : "");
        }
    }

    // ==================================================================
    //  Compilation
    // ==================================================================

    private CompilationInfo buildCompilation(IMetaMember member, Compilation c) {
        CompilationInfo ci = new CompilationInfo();

        ci.compileId = c.getCompileID();
        ci.index = c.getIndex();
        ci.compiler = c.getCompiler();
        ci.compileKind = c.getCompiledAttribute(ATTR_COMPILE_KIND);
        ci.level = c.getLevel();
        ci.osr = c.isOSR();
        ci.osrBci = c.getOSRBCI();
        ci.c2n = c.isC2N();
        ci.failed = c.isFailed();
        ci.success = !ci.failed;
        ci.signature = c.getSignature();
        ci.bytecodeSize = c.getBytecodeSize();
        ci.nmethodSize = c.getNativeSize();
        ci.nativeAddress = c.getNativeAddress();
        ci.entryAddress = c.getEntryAddress();

        ci.stampQueued = c.getStampTaskQueued();
        ci.stampCompilationStart = c.getStampTaskCompilationStart();
        ci.stampNMethodEmitted = c.getStampNMethodEmitted();
        ci.durationMs = c.getCompilationDuration();

        CompilerThread thread = c.getCompilerThread();
        if (thread != null) {
            ci.compilerThreadId = thread.getThreadId();
            ci.compilerThreadName = thread.getThreadName();
        }

        mergeAttributes(ci.taskAttributes, c.getQueuedAttributes());
        mergeAttributes(ci.nmethodAttributes, c.getCompiledAttributes());

        Tag tagQueued = c.getTagTaskQueued();
        if (tagQueued != null) {
            mergeAttributes(ci.taskAttributes, tagQueued.getAttributes());
        }
        Tag tagNMethod = c.getTagNMethod();
        if (tagNMethod != null) {
            mergeAttributes(ci.nmethodAttributes, tagNMethod.getAttributes());
        }
        Tag tagTaskDone = c.getTagTaskDone();
        if (tagTaskDone != null) {
            mergeAttributes(ci.taskDoneAttributes, tagTaskDone.getAttributes());
            String success = asString(tagTaskDone.getAttributes(), "success");
            if (success != null) {
                ci.success = "1".equals(success);
                ci.failed = !ci.success;
            }
            ci.inlinedBytes = asInt(tagTaskDone.getAttributes(), "inlined_bytes");
        }

        ci.count = asLong(ci.taskAttributes, ATTR_COUNT);
        ci.iicount = asLong(ci.taskAttributes, ATTR_IICOUNT);
        ci.backedgeCount = asLong(ci.taskAttributes, "backedge_count");
        ci.hotCount = asLong(ci.taskAttributes, "hot_count");
        ci.comment = asString(ci.taskAttributes, ATTR_COMMENT);
        if (ci.count == 0) {
            ci.count = asLong(ci.taskDoneAttributes, ATTR_COUNT);
        }

        AssemblyMethod assembly = c.getAssembly();
        ci.assembly = assembly;
        if (assembly != null) {
            ci.assemblyArchitecture = String.valueOf(assembly.getArchitecture());
            ci.assemblyHeader = assembly.getHeader();
            ci.assemblySignature = assembly.getAssemblyMethodSignature();
            List<AssemblyBlock> blocks = assembly.getBlocks();
            ci.assemblyBlocks = blocks == null ? 0 : blocks.size();
        }

        try {
            ci.verbose = c.toStringVerbose();
        } catch (Throwable ignored) {
            ci.verbose = null;
        }

        Task task = c.getTagTask();
        if (task != null) {
            // 1) raw data - nothing can possibly be lost
            ci.rawTask = snapshot(task);
            ci.rawTaskSize = ci.rawTask.size();

            // 2) run JITWatch's own visitors so their internal tag accounting is populated
            runOfficialVisitors(c);

            // 3) full walk of the tree into the typed report
            Ctx ctx = new Ctx(ci, task.getParseDictionary(), member.getFullyQualifiedMemberName());
            walk(task, ctx);
        }

        // failure reason - the first <failure> in the task tree
        if (!ci.failures.isEmpty()) {
            ci.failureReason = ci.failures.get(0).reason;
        }

        return ci;
    }

    private void runOfficialVisitors(Compilation c) {
        ICompilationVisitable noop = new ICompilationVisitable() {
            @Override
            public void visitTag(Tag tag, IParseDictionary iParseDictionary) throws LogParseException {
                // intentionally empty: we do not want to count the same tags twice
            }
        };
        try {
            CompilationUtil.visitParseTagsOfCompilation(c, noop);
        } catch (Throwable ignored) {
            // the visitor is not critical for our own walk
        }
    }

    // ==================================================================
    //  Walking the <task> tree
    // ==================================================================

    private void walk(Tag parent, Ctx ctx) {
        List<Tag> children = parent.getChildren();
        if (children == null) {
            return;
        }
        CompilationInfo ci = ctx.ci;
        IParseDictionary dict = ctx.dict;

        for (Tag child : children) {
            String name = child.getName();
            Map<String, String> attrs = child.getAttributes();
            Integer c = tagCensus.get(name);
            tagCensus.put(name, c == null ? 1 : c + 1);

            switch (name) {
                case TAG_BC: {
                    BytecodeOpInfo op = new BytecodeOpInfo();
                    fill(op, ci, attrs, ctx.depth);
                    op.bci = asIntOrNull(attrs, ATTR_BCI);
                    op.code = asInt(attrs, ATTR_CODE);
                    op.method = ctx.scope;
                    ci.bytecodeOps.add(op);
                    ctx.bci = op.bci;
                    break;
                }

                case TAG_CALL: {
                    CallInfo call = new CallInfo();
                    fill(call, ci, attrs, ctx.depth);
                    call.caller = ctx.scope;
                    String methodId = asString(attrs, ATTR_METHOD);
                    call.callee = describeMethod(methodId, dict);
                    call.methodId = methodId;
                    call.virtualCall = asBoolean(attrs, "virtual");
                    call.inlineAttempted = asBoolean(attrs, "inline");
                    call.recursive = asBoolean(attrs, "recursive");
                    call.count = asLong(attrs, ATTR_COUNT);
                    call.profFactor = asDouble(attrs, ATTR_PROF_FACTOR);
                    call.receiver = resolveKlass(asString(attrs, "receiver"), dict);
                    call.receiverCount = asInt(attrs, "receiver_count");
                    call.receiver2 = resolveKlass(asString(attrs, "receiver2"), dict);
                    call.receiver2Count = asInt(attrs, "receiver2_count");
                    call.bci = ctx.bci;
                    ci.calls.add(call);

                    if (call.virtualCall) {
                        VirtualCallInfo v = new VirtualCallInfo();
                        fill(v, ci, attrs, ctx.depth);
                        v.caller = ctx.scope;
                        v.callee = call.callee;
                        v.receiver1 = call.receiver;
                        v.receiver1Count = call.receiverCount;
                        v.receiver2 = call.receiver2;
                        v.receiver2Count = call.receiver2Count;
                        v.totalReceivers = call.receiverCount + call.receiver2Count;
                        v.bci = ctx.bci;
                        v.callCount = call.count;
                        v.profFactor = call.profFactor;
                        ci.virtualCalls.add(v);
                    }
                    ctx.lastCallMethod = methodId;
                    break;
                }

                case TAG_DIRECT_CALL:
                case TAG_VIRTUAL_CALL: {
                    DirectCallInfo dc = new DirectCallInfo();
                    fill(dc, ci, attrs, ctx.depth);
                    dc.kind = name;
                    dc.caller = ctx.scope;
                    dc.bci = asIntOrNull(attrs, ATTR_BCI);
                    ci.directCalls.add(dc);
                    break;
                }

                case TAG_PREDICTED_CALL: {
                    PredictedCallInfo p = new PredictedCallInfo();
                    fill(p, ci, attrs, ctx.depth);
                    p.caller = ctx.scope;
                    p.bci = asIntOrNull(attrs, ATTR_BCI);
                    p.klassId = asString(attrs, ATTR_KLASS);
                    p.klassName = resolveKlass(p.klassId, dict);
                    ci.predictedCalls.add(p);
                    break;
                }

                case TAG_INLINE_SUCCESS:
                case TAG_INLINE_FAIL: {
                    InlineInfo in = new InlineInfo();
                    fill(in, ci, attrs, ctx.depth);
                    in.success = TAG_INLINE_SUCCESS.equals(name);
                    in.caller = ctx.scope;
                    // the callee comes from the most recent <call method='..'>
                    String calleeId = ctx.lastCallMethod != null
                        ? ctx.lastCallMethod
                        : (ctx.lastDeclaredMethod != null
                        ? ctx.lastDeclaredMethod : asString(attrs, ATTR_METHOD));
                    in.callee = describeMethod(calleeId, dict);
                    in.calleeId = calleeId;
                    in.reason = asString(attrs, ATTR_REASON);
                    in.bci = ctx.bci;
                    in.stamp = asLong(attrs, ATTR_STAMP);
                    in.stampSeconds = asDouble(attrs, ATTR_STAMP);
                    // the inline decision whose <parse> scope we are inside of, if any
                    in.parentInlineIndex = ctx.inlineStack.isEmpty()
                        ? null : ctx.inlineStack.peek();
                    ci.inlines.add(in);
                    // A <parse> nested *below* this tag is the inlined callee's body, so
                    // decisions found in there are children of this decision. Recorded
                    // rather than pushed: the stack itself only changes when we actually
                    // descend into that <parse>, which keeps sibling decisions correct.
                    ctx.lastInlineIndex = ci.inlines.size() - 1;
                    break;
                }

                case TAG_INTRINSIC: {
                    IntrinsicInfo in = new IntrinsicInfo();
                    fill(in, ci, attrs, ctx.depth);
                    in.caller = ctx.scope;
                    in.intrinsicId = asString(attrs, ATTR_ID);
                    in.virtualIntrinsic = asBoolean(attrs, "virtual");
                    in.nodes = asString(attrs, "nodes");
                    in.bci = ctx.bci;
                    ci.intrinsics.add(in);
                    break;
                }

                case TAG_BRANCH: {
                    BranchInfo br = new BranchInfo();
                    fill(br, ci, attrs, ctx.depth);
                    br.bci = ctx.bci;
                    br.targetBci = asInt(attrs, "target_bci");
                    br.taken = asLong(attrs, ATTR_BRANCH_TAKEN);
                    br.notTaken = asLong(attrs, ATTR_BRANCH_NOT_TAKEN);
                    br.count = asDouble(attrs, ATTR_BRANCH_COUNT);
                    br.prob = asString(attrs, ATTR_BRANCH_PROB);
                    if (br.prob != null) {
                        try {
                            br.probValue = Double.valueOf(br.prob);
                        } catch (NumberFormatException ignored) {
                            br.probValue = null;
                        }
                    }
                    ci.branches.add(br);
                    break;
                }

                // JITWatch 1.7.0 defines no TAG_LOOP / TAG_LOOP_TREE constants
                // (verified against JITWatchConstants), so the raw tag names are used.
                // <loop_tree> is a plain marker with no attributes; the <loop> inside it
                // carries idx and inner_loop, so the tree's index is tracked on the
                // context while descending into it.
                case TAG_LOOP_TREE_NAME: {
                    LoopInfo lt = new LoopInfo();
                    fill(lt, ci, attrs, ctx.depth);
                    lt.idx = (int) asLong(attrs, "idx");
                    lt.innerLoop = false;
                    lt.parentIdx = ctx.loopStack.isEmpty() ? null : ctx.loopStack.peek();
                    ci.loops.add(lt);
                    break;
                }

                case TAG_LOOP_NAME: {
                    LoopInfo lp = new LoopInfo();
                    fill(lp, ci, attrs, ctx.depth);
                    lp.idx = (int) asLong(attrs, "idx");
                    lp.innerLoop = true;
                    lp.inner = asBoolean(attrs, "inner_loop");
                    lp.parentIdx = ctx.loopStack.isEmpty() ? null : ctx.loopStack.peek();
                    ci.loops.add(lp);
                    break;
                }

                case TAG_UNCOMMON_TRAP: {
                    TrapInfo t = new TrapInfo();
                    fill(t, ci, attrs, ctx.depth);
                    t.method = ctx.scope;
                    t.reason = asString(attrs, ATTR_REASON);
                    t.action = asString(attrs, ATTR_ACTION);
                    t.kind = asString(attrs, ATTR_KIND);
                    t.bci = asIntOrNull(attrs, ATTR_BCI);
                    t.thread = asString(attrs, ATTR_THREAD);
                    t.compileKind = asString(attrs, ATTR_COMPILE_KIND);
                    t.compiler = asString(attrs, ATTR_COMPILER);
                    t.level = (int) asLong(attrs, ATTR_LEVEL);
                    t.debugId = asString(attrs, "debug_id");
                    t.comment = asString(attrs, ATTR_COMMENT);
                    t.klassId = asString(attrs, ATTR_KLASS);
                    t.klassName = resolveKlass(t.klassId, dict);
                    t.stamp = ParseUtil.getStamp(attrs);
                    t.stampSeconds = asDouble(attrs, ATTR_STAMP);
                    // Traps reached through this walk always live inside a <task>, and a
                    // <task> only ever contains compile-time traps. A runtime
                    // deoptimization appears as a *top level* <uncommon_trap thread='..'>
                    // in the log, which is not part of any <task> tree; those are picked
                    // up separately by collectRuntimeDeoptimizations(). The previous test
                    // ("compileId != null && thread != null") was always true on the first
                    // term, because fill() sets compileId, so it classified using thread
                    // alone - and a tag inside a <task> never carries one, which is why
                    // every trap was COMPILE_TIME and runtime traps were never seen.
                    t.phase = "COMPILE_TIME";
                    ci.traps.add(t);
                    break;
                }

                case TAG_DEPENDENCY: {
                    DependencyInfo dep = new DependencyInfo();
                    fill(dep, ci, attrs, ctx.depth);
                    dep.type = asString(attrs, ATTR_TYPE);
                    dep.ctxkId = asString(attrs, "ctxk");
                    dep.ctxkName = resolveKlass(dep.ctxkId, dict);
                    dep.xId = asString(attrs, "x");
                    dep.xName = resolveMember(dep.xId, dict);
                    ci.dependencies.add(dep);
                    break;
                }

                case TAG_CAST_UP: {
                    CastUpInfo cu = new CastUpInfo();
                    fill(cu, ci, attrs, ctx.depth);
                    cu.reason = asString(attrs, ATTR_REASON);
                    cu.fromId = asString(attrs, "from");
                    cu.fromName = resolveType(cu.fromId, dict);
                    cu.toId = asString(attrs, "to");
                    cu.toName = resolveType(cu.toId, dict);
                    ci.castUps.add(cu);
                    break;
                }

                case TAG_ELIMINATE_ALLOCATION: {
                    EliminateAllocationInfo e = new EliminateAllocationInfo();
                    fill(e, ci, attrs, ctx.depth);
                    e.typeId = asString(attrs, ATTR_TYPE);
                    e.typeName = resolveType(e.typeId, dict);
                    e.bci = asIntOrNull(attrs, ATTR_BCI);
                    e.thread = asString(attrs, ATTR_THREAD);
                    e.stamp = ParseUtil.getStamp(attrs);
                    e.kind = asString(attrs, ATTR_KIND);
                    ci.eliminateAllocations.add(e);
                    break;
                }

                case TAG_ELIMINATE_LOCK: {
                    EliminateLockInfo e = new EliminateLockInfo();
                    fill(e, ci, attrs, ctx.depth);
                    e.kind = asString(attrs, ATTR_KIND);
                    e.bci = asIntOrNull(attrs, ATTR_BCI);
                    e.objectId = asString(attrs, "object");
                    e.objectName = resolveMember(e.objectId, dict);
                    ci.eliminateLocks.add(e);
                    break;
                }

                case TAG_ASSERT_NULL: {
                    AssertNullInfo a = new AssertNullInfo();
                    fill(a, ci, attrs, ctx.depth);
                    a.method = ctx.scope;
                    a.bci = asIntOrNull(attrs, ATTR_BCI);
                    a.reason = asString(attrs, ATTR_REASON);
                    ci.assertNulls.add(a);
                    break;
                }

                case TAG_HOT_THROW: {
                    HotThrowInfo h = new HotThrowInfo();
                    fill(h, ci, attrs, ctx.depth);
                    h.method = ctx.scope;
                    h.bci = asIntOrNull(attrs, ATTR_BCI);
                    h.compileIdRef = asString(attrs, ATTR_COMPILE_ID);
                    h.stamp = ParseUtil.getStamp(attrs);
                    h.kind = asString(attrs, ATTR_KIND);
                    ci.hotThrows.add(h);
                    break;
                }

                case TAG_INLINE_LEVEL_DISCOUNT: {
                    InlineLevelDiscountInfo il = new InlineLevelDiscountInfo();
                    fill(il, ci, attrs, ctx.depth);
                    il.level = (int) asLong(attrs, ATTR_LEVEL);
                    il.callee = describeMethod(asString(attrs, ATTR_METHOD), dict);
                    il.bci = ctx.bci;
                    ci.inlineLevelDiscounts.add(il);
                    break;
                }

                case TAG_OBSERVE: {
                    ObserveInfo o = new ObserveInfo();
                    fill(o, ci, attrs, ctx.depth);
                    o.that = asString(attrs, "that");
                    o.method = describeMethod(asString(attrs, ATTR_METHOD), dict);
                    o.bci = asIntOrNull(attrs, ATTR_BCI);
                    ci.observes.add(o);
                    break;
                }

                case TAG_FAILURE: {
                    FailureInfo f = new FailureInfo();
                    fill(f, ci, attrs, ctx.depth);
                    f.reason = asString(attrs, ATTR_REASON);
                    f.compileIdRef = asString(attrs, ATTR_COMPILE_ID);
                    ci.failures.add(f);
                    break;
                }

                case TAG_PARSE_DONE: {
                    StampInfo st = new StampInfo();
                    fill(st, ci, attrs, ctx.depth);
                    st.tagName = name;
                    st.stamp = ParseUtil.getStamp(attrs);
                    ci.parseDone.add(st);
                    break;
                }

                case TAG_COMMENT:
                    break;

                case TAG_PARSE: {
                    ParseInfo pi = new ParseInfo();
                    fill(pi, ci, attrs, ctx.depth);
                    pi.methodId = asString(attrs, ATTR_METHOD);
                    pi.methodSignature = describeMethod(pi.methodId, dict);
                    pi.uses = asDouble(attrs, "uses");
                    pi.stamp = ParseUtil.getStamp(attrs);
                    pi.result = asString(attrs, "result");
                    pi.buildIR = asString(attrs, ATTR_BUILDIR);
                    pi.root = ci.parseTrees.isEmpty();
                    ci.parseTrees.add(pi);

                    // A nested <parse> is the body of an inlined callee. The inline
                    // decision that introduced it is the most recent one at this level,
                    // so seed the child context with it: any inline tag found below is a
                    // decision made *by the callee* and must point back at it.
                    Ctx nested = ctx.child(
                        pi.methodSignature != null ? pi.methodSignature : ctx.scope);
                    nested.bci = ctx.bci;
                    nested.lastCallMethod = ctx.lastCallMethod;
                    nested.lastDeclaredMethod = ctx.lastDeclaredMethod;
                    if (!pi.root && ctx.lastInlineIndex != null) {
                        nested.inlineStack.addAll(ctx.inlineStack);
                        nested.inlineStack.push(ctx.lastInlineIndex);
                    }
                    walk(child, nested);
                    continue;
                }

                case TAG_JVMS: {
                    JVMStartInfo j = new JVMStartInfo();
                    fill(j, ci, attrs, ctx.depth);
                    j.methodId = asString(attrs, ATTR_METHOD);
                    j.method = j.methodId != null && j.methodId.indexOf(' ') > 0
                        ? j.methodId
                        : describeMethod(j.methodId, dict);
                    j.bci = asIntOrNull(attrs, ATTR_BCI);
                    j.bytes = asInt(attrs, ATTR_BYTES);
                    j.count = asLong(attrs, ATTR_COUNT);
                    j.backedgeCount = asLong(attrs, "backedge_count");
                    j.iicount = asLong(attrs, ATTR_IICOUNT);
                    j.nestedTask = firstTaskChild(child);
                    ci.jvmStarts.add(j);
                    break;
                }

                case TAG_LATE_INLINE: {
                    LateInlineInfo li = new LateInlineInfo();
                    fill(li, ci, attrs, ctx.depth);
                    li.callee = describeMethod(asString(attrs, ATTR_METHOD), dict);
                    li.bci = asIntOrNull(attrs, ATTR_BCI);
                    li.stamp = ParseUtil.getStamp(attrs);
                    li.nestedTask = firstTaskChild(child);
                    ci.lateInlines.add(li);
                    break;
                }

                case TAG_TYPE:
                case TAG_KLASS:
                case TAG_METHOD: {
                    DictionaryEntryInfo e = new DictionaryEntryInfo();
                    fill(e, ci, attrs, ctx.depth);
                    e.category = name;
                    e.id = asString(attrs, ATTR_ID);
                    e.name = asString(attrs, ATTR_NAME);
                    e.description = describeDictionaryEntry(name, attrs, dict);
                    ci.dictionaryEntries.add(e);
                    if (TAG_METHOD.equals(name) && e.id != null) {
                        ctx.lastDeclaredMethod = e.id;
                    }
                    break;
                }

                case "regalloc": {
                    RegallocInfo r = new RegallocInfo();
                    fill(r, ci, attrs, ctx.depth);
                    r.attempts = asInt(attrs, "attempts");
                    r.success = asBoolean(attrs, "success");
                    ci.regallocs.add(r);
                    break;
                }

                case TAG_TASK_DONE: {
                    TaskDoneInfo td = new TaskDoneInfo();
                    fill(td, ci, attrs, ctx.depth);
                    String ok = asString(attrs, "success");
                    td.success = ok == null ? null : "1".equals(ok);
                    td.nmsize = asInt(attrs, ATTR_NMSIZE);
                    td.count = asLong(attrs, ATTR_COUNT);
                    td.stamp = ParseUtil.getStamp(attrs);
                    td.inlinedBytes = asInt(attrs, "inlined_bytes");
                    ci.taskDone.add(td);
                    break;
                }

                case TAG_CODE_CACHE: {
                    CodeCacheInfo cc = new CodeCacheInfo();
                    fill(cc, ci, attrs, ctx.depth);
                    cc.totalBlobs = asLong(attrs, "total_blobs");
                    cc.nmethods = asLong(attrs, "nmethods");
                    cc.adapters = asLong(attrs, "adapters");
                    cc.freeCodeCache = asLong(attrs, ATTR_FREE_CODE_CACHE);
                    ci.codeCacheSnapshots.add(cc);
                    break;
                }

                case TAG_START_COMPILE_THREAD: {
                    StartCompileThreadInfo s = new StartCompileThreadInfo();
                    fill(s, ci, attrs, ctx.depth);
                    s.name = asString(attrs, ATTR_NAME);
                    s.thread = asString(attrs, ATTR_THREAD);
                    s.process = asString(attrs, "process");
                    s.stamp = ParseUtil.getStamp(attrs);
                    ci.compileThreads.add(s);
                    break;
                }

                case TAG_PHASE: {
                    PhaseInfo ph = new PhaseInfo();
                    fill(ph, ci, attrs, ctx.depth);
                    ph.name = asString(attrs, ATTR_NAME);
                    ph.stamp = ParseUtil.getStamp(attrs);
                    ci.phases.add(ph);
                    break;
                }

                case TAG_PHASE_DONE: {
                    PhaseInfo ph = new PhaseInfo();
                    fill(ph, ci, attrs, ctx.depth);
                    ph.name = "phase_done";
                    ph.stamp = ParseUtil.getStamp(attrs);
                    ph.done = true;
                    ci.phases.add(ph);
                    break;
                }

                case "make_not_entrant": {
                    MakeNotEntrantInfo mne = new MakeNotEntrantInfo();
                    fill(mne, ci, attrs, ctx.depth);
                    mne.thread = asString(attrs, ATTR_THREAD);
                    mne.compileIdRef = asString(attrs, ATTR_COMPILE_ID);
                    mne.compiler = asString(attrs, ATTR_COMPILER);
                    mne.level = (int) asLong(attrs, ATTR_LEVEL);
                    mne.stamp = ParseUtil.getStamp(attrs);
                    ci.makeNotEntrants.add(mne);
                    break;
                }

                case "deoptimized": {
                    DeoptimizedInfo deopt = new DeoptimizedInfo();
                    fill(deopt, ci, attrs, ctx.depth);
                    deopt.thread = asString(attrs, ATTR_THREAD);
                    deopt.reason = asString(attrs, ATTR_REASON);
                    deopt.pc = asString(attrs, "pc");
                    deopt.compileIdRef = asString(attrs, ATTR_COMPILE_ID);
                    deopt.compiler = asString(attrs, ATTR_COMPILER);
                    deopt.level = (int) asLong(attrs, ATTR_LEVEL);
                    deopt.method = ctx.scope;
                    ci.deoptimizedEvents.add(deopt);
                    break;
                }

                default:
                    // Tag exists in the log but has no dedicated type - it survives in RawTag.
                    // Recorded so getUnknownTags() shows what is still worth modelling.
                    unknownTags.add(name);
                    break;
            }

            walk(child, ctx);
        }
    }

    private RawTag firstTaskChild(Tag parent) {
        List<Tag> children = parent.getChildren();
        if (children == null) {
            return null;
        }
        for (Tag t : children) {
            if (TAG_TASK.equals(t.getName())) {
                return snapshot(t);
            }
        }
        return null;
    }

    // ==================================================================
    //  Snapshots
    // ==================================================================

    public static RawTag snapshot(Tag tag) {
        RawTag raw = new RawTag(tag.getName());
        Map<String, String> attrs = tag.getAttributes();
        if (attrs != null) {
            raw.attributes.putAll(attrs);
        }
        raw.text = tag.getTextContent();
        List<Tag> children = tag.getChildren();
        if (children != null) {
            for (Tag c : children) {
                raw.children.add(snapshot(c));
            }
        }
        return raw;
    }

    private AssemblyInfo snapshotAssembly(AssemblyMethod assembly) {
        AssemblyInfo info = new AssemblyInfo();
        info.architecture = String.valueOf(assembly.getArchitecture());
        info.signature = assembly.getAssemblyMethodSignature();
        info.header = assembly.getHeader();
        info.nativeAddress = assembly.getNativeAddress();
        info.entryAddress = assembly.getEntryAddress();
        info.maxAnnotationWidth = assembly.getMaxAnnotationWidth();

        List<AssemblyBlock> blocks = assembly.getBlocks();
        if (blocks != null) {
            for (AssemblyBlock block : blocks) {
                AssemblyBlockInfo bi = new AssemblyBlockInfo();
                bi.title = block.getTitle();
                List<AssemblyInstruction> instructions = block.getInstructions();
                if (instructions != null) {
                    for (AssemblyInstruction instruction : instructions) {
                        bi.instructions.add(snapshotInstruction(instruction));
                    }
                }
                info.blocks.add(bi);
            }
        }
        return info;
    }

    // ==================================================================
    //  Resolving ids to readable names (falling back to the raw id)
    // ==================================================================

    /**
     * Structured snapshot of one {@code AssemblyInstruction}. Every accessor used here
     * was verified against the 1.7.0 jar by reflection: getAddress() returns a long,
     * getOperands()/getPrefixes()/getCommentLines() return lists, getAnnotation() a
     * String, and there is no getSuffix(). {@code raw} keeps the original toString() so
     * nothing is lost whatever the shape of a given instruction.
     */
    private AssemblyInstructionInfo snapshotInstruction(AssemblyInstruction ins) {
        AssemblyInstructionInfo out = new AssemblyInstructionInfo();
        out.raw = String.valueOf(ins);
        out.address = ins.getAddress() > 0 ? "0x" + Long.toHexString(ins.getAddress()) : null;
        out.mnemonic = ins.getMnemonic();
        List<String> operands = ins.getOperands();
        if (operands != null && !operands.isEmpty()) {
            out.operands = String.join(", ", operands);
        }
        out.comment = ins.getComment();
        out.safePoint = ins.isSafePoint();
        out.optimizedVCall = ins.isOptimizedVCall();
        if (ins.getPrefixes() != null) {
            out.annotations.addAll(ins.getPrefixes());
        }
        if (ins.getAnnotation() != null) {
            out.annotations.add(ins.getAnnotation());
        }
        if (ins.getCommentLines() != null) {
            out.annotations.addAll(ins.getCommentLines());
        }
        return out;
    }

    private String describeMethod(String methodId, IParseDictionary dict) {
        if (methodId == null) {
            return null;
        }
        if (dict != null) {
            IMetaMember member = ParseUtil.lookupMember(methodId, dict, model);
            if (member != null) {
                return member.getFullyQualifiedMemberName();
            }
            Tag tag = dict.getMethod(methodId);
            if (tag != null) {
                return renderMethodTag(tag, dict);
            }
        }
        return methodId;
    }

    private String renderMethodTag(Tag tag, IParseDictionary dict) {
        Map<String, String> attrs = tag.getAttributes();
        String name = asString(attrs, ATTR_NAME);
        String holder = dict == null ? null : ParseUtil.lookupMetaClassName(asString(attrs, ATTR_ID), dict);
        if (holder == null) {
            holder = asString(attrs, ATTR_HOLDER);
        }
        String returnType = dict == null ? null : ParseUtil.getMethodTagReturn(tag, dict);

        StringBuilder sb = new StringBuilder();
        if (holder != null) {
            sb.append(holder).append(' ');
        }
        sb.append(name == null ? "?" : name).append('(');
        if (dict != null) {
            List<?> args = ParseUtil.getMethodTagArguments(tag, dict);
            if (args != null) {
                for (int i = 0; i < args.size(); i++) {
                    if (i > 0) {
                        sb.append(' ');
                    }
                    sb.append(args.get(i));
                }
            }
        }
        sb.append(')');
        if (returnType != null) {
            sb.append(returnType);
        }
        return sb.toString();
    }

    private String describeDictionaryEntry(String category, Map<String, String> attrs,
                                           IParseDictionary dict) {
        String id = asString(attrs, ATTR_ID);
        if (TAG_METHOD.equals(category)) {
            Tag tag = dict == null ? null : dict.getMethod(id);
            if (tag != null) {
                return renderMethodTag(tag, dict);
            }
        }
        String name = TAG_TYPE.equals(category)
            ? resolveType(id, dict)
            : resolveKlass(id, dict);
        if (name != null) {
            return name;
        }
        String plain = asString(attrs, ATTR_NAME);
        return plain != null ? plain + " (id=" + id + ")" : "id=" + id;
    }

    private String resolveKlass(String id, IParseDictionary dict) {
        if (id == null) return null;
        if (dict != null) {
            String name = ParseUtil.lookupMetaClassName(id, dict);
            if (name != null) {
                return name;
            }
        }
        return id;
    }

    private String resolveMember(String id, IParseDictionary dict) {
        if (id == null) return null;
        if (dict != null) {
            String sig = describeMethod(id, dict);
            if (!id.equals(sig)) {
                return sig;
            }
            String klass = ParseUtil.lookupMetaClassName(id, dict);
            if (klass != null) {
                return klass;
            }
        }
        return id;
    }

    private String resolveType(String id, IParseDictionary dict) {
        if (id == null) return null;
        if (id.startsWith("(") || id.startsWith("[") || id.startsWith("L")) {
            return id;
        }
        if (dict != null) {
            String name = ParseUtil.lookupType(id, dict);
            if (name != null) {
                return name;
            }
        }
        return id;
    }

    // ==================================================================
    //  Odds and ends
    // ==================================================================

    private void fill(Record record, CompilationInfo ci, Map<String, String> attrs, int depth) {
        record.compileId = ci.compileId;
        record.depth = depth;
        if (attrs != null) {
            record.attrs.putAll(attrs);
        }
    }

    private void mergeAttributes(Map<String, String> target, Map<String, String> source) {
        if (source == null) return;
        for (Map.Entry<String, String> e : source.entrySet()) {
            if (e.getValue() != null) {
                target.put(e.getKey(), e.getValue());
            }
        }
    }

    /**
     * Tag statistics: how many were encountered while walking {@code <task>}.
     */
    public Map<String, Integer> getTagCensus() {
        return tagCensus;
    }

    /**
     * Tag names seen during the walk that have no typed record yet.
     */
    public Set<String> getUnknownTags() {
        return unknownTags;
    }

    public static boolean isModelled(String tagName) {
        return MODELLED_TAGS.contains(tagName);
    }

    public static Set<String> getModelledTags() {
        return MODELLED_TAGS;
    }
}
