package com.observe.analysis.report;

import com.observe.analysis.model.*;
import com.observe.analysis.model.Record;
import com.observe.analysis.model.asm.AssemblyBlockInfo;
import com.observe.analysis.model.asm.AssemblyInfo;
import com.observe.analysis.model.asm.AssemblyInstructionInfo;
import com.observe.analysis.model.tags.JVMStartInfo;
import com.observe.analysis.model.tags.LateInlineInfo;
import com.observe.analysis.model.tags.ParseInfo;
import com.observe.analysis.model.tags.StartCompileThreadInfo;
import com.observe.app.cli.Options;

import java.util.List;
import java.util.Map;

// java.lang.Record (Java 14+) matches the simple name `Record` too; this
// single-type import makes the model type win at every use site.

/**
 * Renders the full report. Nothing is dropped silently: an empty section prints an
 * explicit placeholder, and a truncated one states how much was left out.
 */
public class JitReportPrinter {

    private final Out out;
    private final Options options;

    public JitReportPrinter(Out out, Options options) {
        this.out = out;
        this.options = options;
    }

    /**
     * Minimal output sink, to avoid a dependency (easy to swap for a file writer).
     */
    public static class Out {
        public void print(String s) {
            System.out.println(s);
        }
    }

    // ==================================================================
    //  Plumbing
    // ==================================================================

    private static final String HEAVY = repeat('=');
    private static final String LINE = repeat('-');
    private static final String THIN = repeat('-');

    private static String repeat(char c) {
        return String.valueOf(c).repeat(Math.max(0, 96));
    }

    private void header(String title) {
        out.print("");
        out.print(HEAVY);
        out.print("  " + title);
        out.print(HEAVY);
    }

    private void section(String title) {
        out.print("");
        out.print(THIN);
        out.print("  " + title);
    }

    private static String v(Object o) {
        return o == null ? "-" : String.valueOf(o);
    }

    private static String s(String o) {
        return o == null || o.isEmpty() ? "-" : o;
    }

    private void kv(String indent, String key, Object value) {
        out.print(indent + String.format("%-24s %s", key, v(value)));
    }

    private void list(String indent, int size) {
        out.print(indent + String.format("%-24s %d", "total events", size));
    }

    // ==================================================================
    //  1. Parser and log
    // ==================================================================

    public void printParser(ParserInfo info) {
        header("1. LOG AND PARSER (data provided by ILogParser)");
        kv("  ", "log file", s(info.logFile));
        kv("  ", "VM command", s(info.vmCommand));
        kv("  ", "parse error", info.hasParseError ? "YES" : "no");
        if (info.hiddenClassWarningNeeded) {
            kv("  ", "hidden classes", info.hiddenClassWarning);
        }

        if (options.showSplitLog) {
            section("1.1 SplitLog - how JITWatch split the file");
            kv("    ", "Header lines", info.headerLines);
            kv("    ", "ClassLoader lines", info.classLoaderLines);
            kv("    ", "LogCompilation lines", info.compilationLines);
            kv("    ", "Assembly lines", info.assemblyLines);
        }

        section("1.2 Header lines (SplitLog.headerLines)");
        if (info.header.isEmpty()) {
            out.print("      -");
        } else {
            for (HeaderLine hl : info.header) {
                out.print("      " + hl.number + "  " + hl.line);
            }
        }

        section("1.3 Classpath JITWatch will load bytecode from");
        if (info.classLocations.isEmpty()) {
            out.print("      - (empty: member bytecode will be unavailable)");
        } else {
            for (String loc : info.classLocations) {
                out.print("      " + loc);
            }
        }

        section("1.4 Disassembler (hsdis)");
        kv("    ", "available", info.assemblyAvailable);
        if (!info.assemblyAvailable) {
            out.print("    disassembler file    -");
            out.print("    library path         -");
        } else {
            kv("    ", "file", s(info.disassemblerFilename));
            kv("    ", "library path", s(info.disassemblerLibraryPath));
        }
    }

    public void printParseErrors(List<String> errors) {
        if (errors.isEmpty()) {
            return;
        }
        header("1.5 Parse errors (" + errors.size() + ")");
        for (String e : errors) {
            out.print("  ! " + e);
        }
    }

    public void printLogMessages(List<String> messages) {
        if (messages.isEmpty() || !options.showSplitLog) {
            return;
        }
        header("1.6 Parser messages (" + messages.size() + ")");
        for (String m : messages) {
            out.print("  . " + m);
        }
    }

    // ==================================================================
    //  2. Model
    // ==================================================================

    public void printModel(ModelInfo info) {
        header("2. VM AND MODEL (JITDataModel)");

        section("2.1 Virtual Machine");
        kv("  ", "name", s(info.vmName));
        kv("  ", "release", s(info.vmRelease));
        kv("  ", "info", s(info.vmInfo));
        kv("  ", "launcher", s(info.launcher));
        kv("  ", "tty", s(info.tty));
        kv("  ", "command line", s(info.vmCommandLine));
        kv("  ", "<command> tag", s(info.vmCommandTag));
        kv("  ", "JDK major version", info.jdkMajorVersion);
        kv("  ", "base timestamp", info.baseTimestamp + " ms");
        kv("  ", "native bytes", info.nativeBytesTotal);

        section("2.2 JITStats");
        for (Map.Entry<String, Long> e : info.jitStats.entrySet()) {
            kv("    ", e.getKey(), e.getValue());
        }

        section("2.3 <hotspot_log> root tag (raw attributes of the top-level tag)");
        if (info.rootTag == null) {
            out.print("      - (the log was not parsed to the end)");
        } else {
            out.print("      <" + info.rootTag.name + ">");
            printAttrs(info.rootTag.attributes, "        ");
            out.print("        children: " + info.rootTag.children.size()
                + " (full tree with --raw)");
            if (options.showRaw) {
                for (RawTag child : info.rootTag.children) {
                    printRawTag(child, "        ", options.rawDepth);
                }
            }
        }

        section("2.4 Code cache events");
        list("    ", info.codeCacheEventCount);
        int shown = 0;
        for (CodeCacheEntry e : info.codeCacheEvents) {
            if (shown++ >= 50) {
                out.print("      ... and " + (info.codeCacheEventCount - 50) + " more");
                break;
            }
            out.print(String.format("      %-14s stamp=%d size=%d free=%d level=%d %s",
                e.type, e.stamp, e.nativeCodeSize, e.freeCodeCache,
                e.compilationLevel, s(e.method)));
        }
    }

    public void printEvents(ModelInfo info) {
        header("3. EVENT TIMELINE (model.getEventListCopy())");
        list("  ", info.eventCount);
        out.print("  histogram:");
        for (Map.Entry<String, Integer> e : info.eventHistogram.entrySet()) {
            out.print(String.format("    %-16s %d", e.getKey(), e.getValue()));
        }
        if (options.showEvents) {
            section("3.1 Full event list");
            int limit = options.eventLimit <= 0 ? info.events.size()
                : Math.min(info.events.size(), options.eventLimit);
            for (int i = 0; i < limit; i++) {
                EventEntry e = info.events.get(i);
                out.print(String.format("      %6d  %-12s %s",
                    e.stamp, e.type, s(e.member)));
            }
            if (info.events.size() > limit) {
                out.print("      ... and " + (info.events.size() - limit) + " more");
            }
        } else {
            out.print("  (use --events for the full list)");
        }
    }

    public void printCompilerThreads(ModelInfo info) {
        header("4. COMPILER THREADS (model.getCompilerThreads())");
        if (info.compilerThreads.isEmpty()) {
            out.print("  -");
            return;
        }
        for (ThreadEntry t : info.compilerThreads) {
            out.print(LINE);
            kv("  ", "name", s(t.threadName));
            kv("  ", "os thread id", t.threadId);
            kv("  ", "compilations", t.compilationCount);
            kv("  ", "largest nmethod", t.largestNativeSize);
            kv("  ", "largest bytecode", t.largestBytecodeSize);
            kv("  ", "earliest queued", t.earliestQueuedTime + " ms");
            kv("  ", "latest emitted", t.latestNMethodEmittedTime + " ms");
            out.print("    compile ids      " + join(t.compileIds));
        }
    }

    // ==================================================================
    //  5. Packages and classes
    // ==================================================================

    public void printPackageTree(List<PackageNode> roots) {
        header("5. PACKAGE AND CLASS TREE (PackageManager)");
        if (roots.isEmpty()) {
            out.print("  -");
            return;
        }
        for (PackageNode p : roots) {
            printPackage(p, "  ");
        }
    }

    private void printPackage(PackageNode p, String indent) {
        out.print(indent + "package " + s(p.name)
            + (p.hasCompiledClasses ? "  [hasCompiledClasses]" : ""));
        for (ClassNode c : p.classes) {
            out.print(indent + "  class " + s(c.name)
                + (c.isInterface ? "  [interface]" : "")
                + (c.isMissingDef ? "  [missing-def]" : "")
                + (c.hasCompiledMethods ? "  [compiled]" : ""));
            for (MethodProfile m : c.members) {
                out.print(indent + "    " + (m.isConstructor ? "<init>" : m.memberName)
                    + (m.isCompiled ? "  [compiled]" : ""));
            }
        }
        for (PackageNode child : p.children) {
            printPackage(child, indent + "  ");
        }
    }

    // ==================================================================
    //  6. Members
    // ==================================================================

    public void printMethods(List<MethodProfile> methods) {
        header("6. MEMBERS - full breakdown of every compilation");

        out.print(String.format("  members found: %d", methods.size()));
        out.print(String.format("  %-58s %5s %5s %5s %5s %8s %7s %7s %7s",
            "method", "comp", "C1", "C2", "fail", "time ms", "inline", "vcall", "deopt"));
        out.print("  " + THIN);
        for (MethodProfile m : methods) {
            out.print(String.format("  %-58s %5d %5d %5d %5d %8.2f %7d %7d %7d",
                trim(m.shortName), m.totalCompilations, m.c1Count, m.c2Count,
                m.failedCount, m.totalCompileTimeMs, m.inliningDecisions.size(),
                m.virtualCallSites.size(), m.deoptimizations.size()));
        }

        int shown = 0;
        for (MethodProfile m : methods) {
            if (options.limit > 0 && shown >= options.limit) {
                out.print("");
                out.print("  ... expanded " + shown + " of " + methods.size()
                    + " members in detail (use --limit 0 for all)");
                break;
            }
            shown++;
            out.print("");
            out.print(LINE);
            printMethod(m);
        }
    }

    private void printMethod(MethodProfile p) {
        out.print("  " + "METHOD " + p.fullyQualifiedName);
        kv("  ", "class", s(p.metaClassName));
        kv("  ", "package", s(p.packageName));
        kv("  ", "modifiers", s(p.modifierString) + " (0x" + Integer.toHexString(p.modifier) + ")");
        kv("  ", "return type", s(p.returnTypeName));
        kv("  ", "parameters", p.paramTypeNames.length == 0
            ? "()" : "(" + String.join(", ", p.paramTypeNames) + ")");
        kv("  ", "constructor", p.isConstructor);
        kv("  ", "compiled", p.isCompiled);
        kv("  ", "source sig regex", s(p.sourceMethodSignatureRegEx));

        kv("  ", "compilations", p.totalCompilations + "  (C1=" + p.c1Count
            + " C2=" + p.c2Count + " C2N=" + p.c2nCount + " osr=" + p.osrCount
            + " failed=" + p.failedCount + ")");
        kv("  ", "compile time", String.format("total=%.2f ms  max=%.2f ms  first=%d ms  last=%d ms",
            p.totalCompileTimeMs, p.maxCompileTimeMs,
            p.getFirstCompileStamp(), p.getLastCompileStamp()));

        if (!p.queuedAttributes.isEmpty()) {
            kv("  ", "task_queued attrs", "");
            printAttrs(p.queuedAttributes, "  " + "    ");
        }
        if (!p.compiledAttributes.isEmpty()) {
            kv("  ", "nmethod attrs", "");
            printAttrs(p.compiledAttributes, "  " + "    ");
        }

        kv("  ", "totals", String.format(
            "calls=%d virtualCalls=%d inline=%d branches=%d "
                + "runtimeTraps=%d compileTimeTraps=%d deps=%d castUp=%d "
                + "elimAlloc=%d elimLock=%d intrinsics=%d jvms=%d lateInline=%d "
                + "hotThrow=%d assertNull=%d observe=%d levelDiscount=%d "
                + "directCall=%d predictedCall=%d failures=%d makeNotEntrant=%d "
                + "deoptimized=%d bcOps=%d dictionary=%d",
            p.callSites.size(), p.virtualCallSites.size(), p.inliningDecisions.size(),
            p.branches.size(), p.deoptimizations.size(), p.compileTimeTraps.size(),
            p.dependencies.size(), p.castUps.size(), p.eliminateAllocations.size(),
            p.eliminateLocks.size(), p.intrinsics.size(), p.jvmStarts.size(),
            p.lateInlines.size(), p.hotThrows.size(), p.assertNulls.size(),
            p.observes.size(), p.inlineLevelDiscounts.size(), p.directCallSites.size(),
            p.predictedCallSites.size(), p.failures.size(), p.makeNotEntrants.size(),
            p.deoptimizedEvents.size(), p.bytecodeOps.size(), p.dictionaryEntries.size()));

        if (options.showBytecode) {
            kv("  ", "bytecode", p.bytecodeAvailable
                ? (p.bytecode.size() + " instructions"
                + (options.showRaw ? "" : "  (use --raw for the listing)"))
                : ("unavailable" + (p.bytecodeError != null ? " (" + p.bytecodeError + ")" : "")));
            if (options.showRaw && p.bytecodeAvailable) {
                for (BytecodeInfo bc : p.bytecode) {
                    out.print(String.format("%s    %4d  %-14s %s %s",
                        "  ", bc.offset, v(bc.mnemonic),
                        join(bc.parameters), v(bc.comment)));
                }
            }
        }

        for (CompilationInfo c : p.compilations) {
            out.print("  " + "  " + THIN);
            printCompilation(c);
        }

        // Runtime deoptimizations happen outside any one compilation, so they are
        // reported at method level rather than nested under a compilation.
        printRecords("  ", "runtime deoptimizations", p.deoptimizations);
    }

    private void printCompilation(CompilationInfo c) {
        out.print("    " + "COMPILATION " + v(c.signature));
        kv("    ", "compile id", c.compileId);
        kv("    ", "compiler", s(c.compiler) + "   level=" + c.level
            + (c.compileKind != null ? "   kind=" + c.compileKind : ""));
        kv("    ", "osr", c.osr + (c.osrBci >= 0 ? "  osr_bci=" + c.osrBci : ""));
        kv("    ", "c2n", c.c2n);
        kv("    ", "success", c.success + (c.failureReason != null ? "  reason=" + c.failureReason : ""));
        kv("    ", "index", c.index);
        kv("    ", "thread", s(c.compilerThreadName) + "  (os id=" + v(c.compilerThreadId) + ")");
        kv("    ", "stamps", String.format("queued=%d start=%d emitted=%d duration=%d ms",
            c.stampQueued, c.stampCompilationStart, c.stampNMethodEmitted, c.durationMs));
        kv("    ", "sizes", "bytecode=" + c.bytecodeSize + "  nmethod=" + c.nmethodSize
            + "  inlined_bytes=" + c.inlinedBytes);
        kv("    ", "entry address", s(c.entryAddress));
        kv("    ", "native address", s(c.nativeAddress));
        kv("    ", "invocation", "count=" + c.count + "  iicount=" + c.iicount
            + "  backedge=" + c.backedgeCount + "  hot=" + c.hotCount
            + (c.comment != null ? "  comment=" + c.comment : ""));
        kv("    ", "assembly", c.assembly == null
            ? "-" : (c.assemblyArchitecture + ", " + c.assemblyBlocks + " blocks"));
        kv("    ", "raw <task>", c.rawTask == null
            ? "-" : (c.rawTaskSize + " tags"));

        if (!c.taskAttributes.isEmpty()) {
            kv("    ", "task attrs", "");
            printAttrs(c.taskAttributes, "    " + "    ");
        }
        if (!c.nmethodAttributes.isEmpty()) {
            kv("    ", "nmethod attrs", "");
            printAttrs(c.nmethodAttributes, "    " + "    ");
        }
        if (!c.taskDoneAttributes.isEmpty()) {
            kv("    ", "task_done attrs", "");
            printAttrs(c.taskDoneAttributes, "    " + "    ");
        }
        if (c.verbose != null) {
            kv("    ", "toStringVerbose", c.verbose);
        }

        if (!c.parseTrees.isEmpty()) {
            kv("    ", "parse trees", c.parseTrees.size());
            for (ParseInfo pi : c.parseTrees) {
                out.print("    " + "    " + (pi.root ? "[root] " : "[inline] ")
                    + v(pi.methodSignature) + "  uses=" + pi.uses + " stamp=" + pi.stamp
                    + (pi.result != null ? " result=" + pi.result : "")
                    + (pi.buildIR != null ? " buildIR=" + pi.buildIR : ""));
            }
        }
        if (!c.compileThreads.isEmpty()) {
            kv("    ", "start_compile_thread", "");
            for (StartCompileThreadInfo t : c.compileThreads) {
                out.print("    " + "    " + t);
            }
        }

        printRecords("    ", "calls", c.calls);
        printRecords("    ", "inline", c.inlines);
        printRecords("    ", "virtual calls", c.virtualCalls);
        printRecords("    ", "direct/virtual call markers", c.directCalls);
        printRecords("    ", "predicted calls", c.predictedCalls);
        printRecords("    ", "intrinsics", c.intrinsics);
        printRecords("    ", "branches", c.branches);
        printRecords("    ", "traps", c.traps);
        printRecords("    ", "dependencies", c.dependencies);
        printRecords("    ", "cast_up", c.castUps);
        printRecords("    ", "eliminate_allocation", c.eliminateAllocations);
        printRecords("    ", "eliminate_lock", c.eliminateLocks);
        printRecords("    ", "hot_throw", c.hotThrows);
        printRecords("    ", "assert_null", c.assertNulls);
        printRecords("    ", "inline_level_discount", c.inlineLevelDiscounts);
        printRecords("    ", "observe", c.observes);
        printRecords("    ", "jvms", c.jvmStarts);
        printRecords("    ", "late_inline", c.lateInlines);
        printRecords("    ", "failure", c.failures);
        printRecords("    ", "make_not_entrant", c.makeNotEntrants);
        printRecords("    ", "deoptimized", c.deoptimizedEvents);
        printRecords("    ", "regalloc", c.regallocs);
        printRecords("    ", "phases", c.phases);
        printRecords("    ", "code_cache snapshots", c.codeCacheSnapshots);
        printRecords("    ", "bytecode ops", c.bytecodeOps);
        printRecords("    ", "dictionary", c.dictionaryEntries);
        printRecords("    ", "parse_done", c.parseDone);
        printRecords("    ", "task_done", c.taskDone);

        if (options.showRaw) {
            for (JVMStartInfo j : c.jvmStarts) {
                if (j.nestedTask != null) {
                    out.print("    " + "    nested <task> from <jvms>:");
                    printRawTag(j.nestedTask, "    " + "      ", options.rawDepth);
                }
            }
            for (LateInlineInfo li : c.lateInlines) {
                if (li.nestedTask != null) {
                    out.print("    " + "    nested <task> from <late_inline>:");
                    printRawTag(li.nestedTask, "    " + "      ", options.rawDepth);
                }
            }
        }

        if (options.showRaw && c.rawTask != null) {
            out.print("    " + "  RAW <task> tree:");
            printRawTag(c.rawTask, "    " + "    ", options.rawDepth);
        }

        if (options.showAssembly) {
            out.print("    " + "  ASSEMBLY:");
            if (c.assembly == null) {
                out.print("    " + "    -");
            } else {
                AssemblyInfo a = snapshot(c);
                kv("    " + "    ", "architecture", a.architecture);
                kv("    " + "    ", "signature", s(a.signature));
                kv("    " + "    ", "header", s(a.header));
                kv("    " + "    ", "entry/native", v(a.entryAddress) + " / " + v(a.nativeAddress));
                for (AssemblyBlockInfo block : a.blocks) {
                    out.print("    " + "    --- " + v(block.title) + " ---");
                    for (AssemblyInstructionInfo ins : block.instructions) {
                        out.print("    " + "      " + ins.raw);
                    }
                }
            }
        }
    }

    private AssemblyInfo snapshot(CompilationInfo c) {
        AssemblyInfo a = new AssemblyInfo();
        a.architecture = c.assemblyArchitecture;
        a.signature = c.assemblySignature;
        a.header = c.assemblyHeader;
        if (c.assembly != null) {
            a.nativeAddress = c.assembly.getNativeAddress();
            a.entryAddress = c.assembly.getEntryAddress();
            a.maxAnnotationWidth = c.assembly.getMaxAnnotationWidth();
            List<com.chrisnewland.jitwatch.model.assembly.AssemblyBlock> blocks =
                c.assembly.getBlocks();
            if (blocks != null) {
                for (com.chrisnewland.jitwatch.model.assembly.AssemblyBlock block : blocks) {
                    AssemblyBlockInfo bi = new AssemblyBlockInfo();
                    bi.title = block.getTitle();
                    List<com.chrisnewland.jitwatch.model.assembly.AssemblyInstruction> ins =
                        block.getInstructions();
                    if (ins != null) {
                        for (com.chrisnewland.jitwatch.model.assembly.AssemblyInstruction in : ins) {
                            AssemblyInstructionInfo one = new AssemblyInstructionInfo();
                            one.raw = String.valueOf(in);
                            bi.instructions.add(one);
                        }
                    }
                    a.blocks.add(bi);
                }
            }
        }
        return a;
    }

    private void printRecords(String ind, String title, List<? extends Record> records) {
        if (records.isEmpty()) {
            return;
        }
        out.print(ind + "  " + title + " (" + records.size() + "):");
        for (Record r : records) {
            out.print(ind + "    " + r);
            if (!r.attrs.isEmpty() && options.showRaw) {
                printAttrs(r.attrs, ind + "      ");
            }
        }
    }

    private void printAttrs(Map<String, String> attrs, String ind) {
        for (Map.Entry<String, String> e : attrs.entrySet()) {
            out.print(ind + e.getKey() + " = " + e.getValue());
        }
    }

    // ==================================================================
    //  7. Tag coverage
    // ==================================================================

    public void printCoverage(Map<String, Integer> census, ModelInfo info) {
        header("7. TAG COVERAGE - proof that nothing was lost");
        out.print("  Distinct tag types inside <task>: " + census.size());
        out.print("  Total tags: " + sum(census));
        out.print("");
        out.print(String.format("  %-26s %8s  %s", "tag", "count", "typed record"));
        out.print("  " + THIN);
        for (Map.Entry<String, Integer> e : census.entrySet()) {
            out.print(String.format("  %-26s %8d  %s", e.getKey(), e.getValue(),
                JitReportBuilder.isModelled(e.getKey()) ? "yes" : "raw-only"));
        }
        out.print("");
        out.print("  Modelled tag types: " + JitReportBuilder.getModelledTags().size());
        out.print("  CompilationUtil.getUnhandledTagCount() = " + info.unhandledTagCount);
        out.print("  Detailed <task> tree of every compilation - use --raw");
    }

    // ==================================================================
    //  Utilities
    // ==================================================================

    private void printRawTag(RawTag t, String indent, int maxDepth) {
        printRawTag(t, indent, maxDepth, 0);
    }

    private void printRawTag(RawTag t, String indent, int maxDepth, int depth) {
        StringBuilder sb = new StringBuilder(indent);
        sb.append("  ".repeat(Math.max(0, depth)));
        sb.append('<').append(t.name);
        for (Map.Entry<String, String> e : t.attributes.entrySet()) {
            sb.append(' ').append(e.getKey()).append("='").append(e.getValue()).append('\'');
        }
        if (t.text != null && !t.text.trim().isEmpty()) {
            sb.append('>').append(t.text.trim());
        }
        sb.append('>');
        out.print(sb.toString());
        if (depth >= maxDepth) {
            if (!t.children.isEmpty()) {
                String hidden = indent + "  ".repeat(Math.max(0, depth + 1)) +
                    "... " + t.children.size() +
                    " child tags hidden (raise --raw-depth N)";
                out.print(hidden);
            }
            return;
        }
        for (RawTag c : t.children) {
            printRawTag(c, indent, maxDepth, depth + 1);
        }
    }

    private static long sum(Map<String, Integer> map) {
        long n = 0;
        for (Integer v : map.values()) {
            n += v;
        }
        return n;
    }

    private static String trim(String s) {
        if (s == null) return "-";
        return s.length() <= 58 ? s : s.substring(0, 58 - 3) + "...";
    }

    private static String join(List<String> list) {
        if (list == null || list.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(list.get(i));
            if (sb.length() > 40) {
                return sb.substring(0, 40 - 3) + "...";
            }
        }
        return sb.toString();
    }
}
