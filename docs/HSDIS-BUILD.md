# Building `hsdis-amd64.dll` (Windows)

`hsdis` is the HotSpot disassembler plugin. Without it, `-XX:+PrintAssembly` prints raw hex bytes in
`[MachCode]` sections and `hotspot.log` contains no readable assembly for JITWatch:

```
Loading hsdis library failed, undisassembled code is shown in MachCode section
```

This page documents building the DLL from source on Windows with Cygwin + MinGW.

## Why not just download one

The widely copied `hsdis-1.1.1-win32-amd64` / `hsdis-amd64_64-bit` archives are JDK 8-era builds. They export
only `decode_instructions`, while HotSpot (JDK 9+) looks up `decode_instructions_virtual`
(`src/hotspot/share/compiler/disassembler.cpp`). Result: `Loading hsdis library failed` on every modern JDK,
no matter where the file is placed.

A build from JDK 9+ source exports `decode_instructions_virtual` and works with all later JDKs (the plugin ABI is
stable; the DLL does not have to match the exact JDK version).

## Prerequisites

64-bit Cygwin (`C:\cygwin64`) with these packages — run the installer's `setup-x86_64.exe` and pick them in *Devel*:

| Package                   | Needed for                          |
|---------------------------|-------------------------------------|
| `gcc-core`                | host compiler for binutils          |
| `make`                    | build driver                        |
| `mingw64-x86_64-gcc-core` | `hsdis-amd64.dll`                   |
| `mingw64-i686-gcc-core`   | `hsdis-i386.dll` (32-bit, optional) |

You also need `tar`/`xz` (installed by default). No MSVC and no `patch` are required.

Verify from the Cygwin terminal (`C:\cygwin64\bin\bash.exe`):

```bash
gcc --version | head -1
x86_64-w64-mingw32-gcc --version | head -1
```

## Get the sources

Everything goes into the Cygwin home directory (`C:\cygwin64\home\<user>`).

GNU binutils — the disassembler backend:

```bash
cd ~
curl -LO https://ftp.gnu.org/gnu/binutils/binutils-2.35.1.tar.xz
tar xf binutils-2.35.1.tar.xz
```

`hsdis` sources — from a JDK source tree that still ships the standalone `Makefile` (JDK 21+ moved hsdis into the
JDK build system and needs a full JDK tree). JDK 17u is the last branch with the self-contained Makefile:

```bash
mkdir -p ~/hsdis-src && cd ~/hsdis-src
for f in Makefile hsdis.c hsdis.h README; do
  curl -LO "https://raw.githubusercontent.com/openjdk/jdk17u/master/src/utils/hsdis/$f"
done
```

(Equivalent to downloading a full `jdk15u`/`jdk17u` source tarball and using its `src/utils/hsdis` directory.)

## Build

```bash
cd ~/hsdis-src
make OS=Linux MINGW=x86_64-w64-mingw32 BINUTILS=$HOME/binutils-2.35.1
```

32-bit variant:

```bash
make OS=Linux MINGW=i686-w64-mingw32 BINUTILS=$HOME/binutils-2.35.1 \
     DLDFLAGS='-shared -static-libgcc'
```

Notes:

- `OS=Linux` is not a typo — the Makefile uses that switch to select the MinGW cross-build path and then sets
  `OS=windows` internally.
- The first run configures and compiles `bfd`, `opcodes`, `libiberty` and `zlib` for the MinGW target, which
  takes several minutes under Cygwin. `make` is incremental; re-running after a failure does not redo configure.
- Because `OS=Linux` comes from the command line, it wins over the Makefile's internal `OS=windows`, so the output
  directory is `build/Linux-amd64/hsdis-amd64.dll` (i586 for the 32-bit build) — a `.dll`, despite the path.

## Install

Copy the DLL next to `jvm.dll` of the JDK that will *generate* the log:

| JDK layout                        | Target path                                      |
|-----------------------------------|--------------------------------------------------|
| JDK 24+ on Windows (`bin\server`) | `<JDK_HOME>\bin\server\hsdis-amd64.dll`          |
| JDK 9–23 on Windows               | `<JDK_HOME>\lib\server\hsdis-amd64.dll`          |
| any JDK                           | `<JDK_HOME>\bin\hsdis-amd64.dll` (also searched) |

Example:

```powershell
copy C:\cygwin64\home\Alex\hsdis-src\build\Linux-amd64\hsdis-amd64.dll `
     C:\Users\Alex\.jdks\openjdk-27.0.1.0.3\bin\server\
```

HotSpot searches, in order: the directory of `jvm.dll`, its parent directory, then `PATH`.

## Verify

Generate a log from a program that JIT-compiles something:

```powershell
java -XX:+UnlockDiagnosticVMOptions -XX:+PrintAssembly -XX:LogFile=hotspot.log -cp <classes> <Main>
```

Look for real mnemonics in the log instead of only hex byte groups — this is the proof the plugin loaded:

```
  0x0000022f5dd10107:   mov    (%rdx),%r10
  0x0000022f5dd1010e:   cmp    0x8(%rax),%r10d
  0x0000022f5dd10112:   jne    0x0000022f5d7bbe60           ;   {runtime_call ic_miss_blob (shared runtime)}
```

The `Loading hsdis library failed, undisassembled code is shown in MachCode section` line must be gone, and the
assembly blocks must no longer contain only hex bytes (`[Disassembly]` on newer JDKs, `[MachCode]` on older ones).
A successful build of this recipe produced ~1,900 disassembled lines for a trivial loop on JDK 27.0.1.0.3.

`Loaded disassembler from ...` is only printed when the VM passes an output stream to the loader, which a normal
`-XX:+PrintAssembly` run does not, so its absence means nothing. `-XX:+Verbose` is a develop-only flag and does not
exist in product builds, so it cannot be used here; to see the exact path and failure reason, check the candidate
paths listed above and confirm the file is beside `jvm.dll`.

## Usage notes

- `-XX:+PrintAssembly` implies `-XX:+UnlockDiagnosticVMOptions` is required.
- The VM prints `PrintAssembly is enabled; turning on DebugNonSafepoints to gain additional output`. This is
  expected, not an error, and it makes the log more useful for JITWatch.
- Disassembler options are passed through to `objdump`, e.g. Intel syntax:
  `-XX:PrintAssemblyOptions=intel-mnemonic`
- The same options must be used when generating the log that JIT Observatory / JITWatch parses; without hsdis the
  report has no assembly data.
- Alternative to building: prebuilt binaries from <https://chriswhocodes.com/hsdis/> (JDK 17-based, works with
  11–27). Browser download only; the site rejects scripted requests.
