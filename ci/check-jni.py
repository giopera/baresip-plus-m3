#!/usr/bin/env python3
"""Check that prebuilt native libraries match the Kotlin sources they will be packaged with.

1. Every `external fun` in the Kotlin sources must have a matching exported
   `Java_<package>_<Class>_<method>` symbol in libbaresip.so (llvm-nm -D --defined-only),
   or be registered at runtime with RegisterNatives (its name then appears in the C
   sources' JNINativeMethod table and as a string in the .so).
2. With --apk, every Java method the native code calls back by name
   (GetMethodID / GetStaticMethodID in the C sources) must exist with the same
   signature in the built APK's dex files, i.e. it survived R8.

Usage: ci/check-jni.py [--apk app-release.apk]   (run from the repository root)
"""
import argparse
import glob
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

PKG = "com.tutpro.baresip.plus"
KOTLIN_DIR = "app/src/main/kotlin/" + PKG.replace(".", "/")
CPP_DIR = "app/src/main/cpp"
LIB_DIR = "prebuilt-jni"


def jni_mangle(s):
    out = []
    for ch in s:
        if ch == "_":
            out.append("_1")
        elif ch == ";":
            out.append("_2")
        elif ch == "[":
            out.append("_3")
        elif ch == ".":
            out.append("_")
        elif ch.isascii() and ch.isalnum():
            out.append(ch)
        else:
            out.append("_0%04x" % ord(ch))
    return "".join(out)


DECL = re.compile(r"\b(?:companion\s+object|object|class|interface)\s*([A-Za-z_][A-Za-z0-9_]*)?")
EXTERNAL = re.compile(r"\bexternal\s+fun\s+(?:`([^`]+)`|([A-Za-z_][A-Za-z0-9_]*))\s*\(")


def strip_comments_and_strings(text):
    """Blank out comments, char literals and string literals (including `${...}`
    templates with nested strings), keeping newlines so line numbers stay right."""
    out = []
    n = len(text)

    def blank(s):
        out.append(re.sub(r"[^\n]", " ", s))

    def code(i, stop_at_brace):
        depth = 0
        while i < n:
            if text.startswith("//", i):
                j = text.find("\n", i)
                j = n if j < 0 else j
                blank(text[i:j])
                i = j
            elif text.startswith("/*", i):
                j, level = i + 2, 1          # Kotlin block comments nest
                while j < n and level:
                    if text.startswith("/*", j):
                        level, j = level + 1, j + 2
                    elif text.startswith("*/", j):
                        level, j = level - 1, j + 2
                    else:
                        j += 1
                blank(text[i:j])
                i = j
            elif text.startswith('"""', i):
                i = string(i + 3, raw=True)
            elif text[i] == '"':
                i = string(i + 1, raw=False)
            elif text[i] == "'" and re.match(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\\n])'", text[i:i + 8]):
                m = re.match(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\\n])'", text[i:i + 8])
                blank(m.group(0))
                i += len(m.group(0))
            else:
                ch = text[i]
                if stop_at_brace:
                    if ch == "{":
                        depth += 1
                    elif ch == "}":
                        if depth == 0:
                            blank(ch)
                            return i + 1
                        depth -= 1
                    blank(ch)     # template code must not affect the outer brace count
                else:
                    out.append(ch)
                i += 1
        return i

    def string(i, raw):
        out.append('""')
        while i < n:
            if raw and text.startswith('"""', i):
                while text.startswith('""""', i):   # trailing quotes belong to the string
                    i += 1
                return i + 3
            if not raw and text[i] == '"':
                return i + 1
            if not raw and text[i] == "\\":
                blank(text[i:i + 2])
                i += 2
            elif text.startswith("${", i):
                blank("${")
                i = code(i + 2, stop_at_brace=True)
            else:
                blank(text[i])
                i += 1
        return i

    code(0, stop_at_brace=False)
    return "".join(out)


def kotlin_externals():
    """Return list of (jvm_class_name, method, file:line)."""
    result = []
    for path in sorted(glob.glob(os.path.join(KOTLIN_DIR, "**/*.kt"), recursive=True)):
        rel = os.path.relpath(path, KOTLIN_DIR)
        pkg = PKG + "." + os.path.dirname(rel).replace(os.sep, ".") if os.path.dirname(rel) else PKG
        file_class = os.path.splitext(os.path.basename(path))[0] + "Kt"
        text = strip_comments_and_strings(open(path, encoding="utf-8").read())
        stack = []          # (name or None, depth at which its body opened)
        pending = None      # declaration seen, waiting for its "{"
        depth = 0
        i = 0
        line = 1
        while i < len(text):
            ch = text[i]
            if ch == "\n":
                line += 1
            m = DECL.match(text, i) if (i == 0 or not (text[i - 1].isalnum() or text[i - 1] == "_")) else None
            if m:
                kw = m.group(0)
                name = m.group(1)
                if kw.startswith("companion"):
                    name = name or "Companion"
                pending = name
                i = m.end()
                continue
            m = EXTERNAL.match(text, i)
            if m:
                method = m.group(1) or m.group(2)
                names = [n for n, _ in stack if n]
                cls = pkg + "." + ("$".join(names) if names else file_class)
                result.append((cls, method, "%s:%d" % (os.path.relpath(path), line)))
                i = m.end()
                continue
            if ch == "{":
                depth += 1
                stack.append((pending, depth))
                pending = None
            elif ch == "}":
                if stack and stack[-1][1] == depth:
                    stack.pop()
                depth -= 1
            i += 1
    return result


def tool(name, env_var):
    if os.environ.get(env_var):
        return os.environ[env_var]
    found = shutil.which(name)
    if found:
        return found
    sdk = os.environ.get("ANDROID_HOME") or os.path.expanduser("~/Android/Sdk")
    cands = sorted(glob.glob(os.path.join(sdk, "build-tools", "*", name)) +
                   glob.glob(os.path.join(sdk, "ndk", "*", "toolchains", "llvm", "prebuilt", "*", "bin", name)))
    if cands:
        return cands[-1]
    sys.exit("error: %s not found (set %s)" % (name, env_var))


def exported_symbols(so):
    out = subprocess.run([tool("llvm-nm", "LLVM_NM"), "-D", "--defined-only", so],
                         check=True, capture_output=True, text=True).stdout
    return {line.split()[-1] for line in out.splitlines() if line.strip()}


def registered_natives():
    names = set()
    for c in glob.glob(os.path.join(CPP_DIR, "*.c")):
        src = open(c, encoding="utf-8", errors="replace").read()
        for block in re.findall(r"JNINativeMethod\s+\w+\[\]\s*=\s*\{(.*?)\};", src, flags=re.S):
            names.update(re.findall(r'\{\s*"([^"]+)"\s*,', block))
    return names


def callbacks():
    calls = set()
    for c in glob.glob(os.path.join(CPP_DIR, "*.c")):
        src = open(c, encoding="utf-8", errors="replace").read()
        for name, sig in re.findall(r'Get(?:Static)?MethodID\s*\([^"]*?"([^"]+)"\s*,\s*"([^"]+)"', src):
            calls.add((name, sig))
        for name, sig in re.findall(r'GET_S?METHOD_ID\s*\([^,]+,[^,]+,\s*"([^"]+)"\s*,\s*"([^"]+)"', src):
            calls.add((name, sig))
    return calls


def dex_methods(apk):
    dexdump = tool("dexdump", "DEXDUMP")
    found = set()
    with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            if re.fullmatch(r"classes\d*\.dex", n):
                p = z.extract(n, tmp)
                out = subprocess.run([dexdump, p], check=True, capture_output=True, text=True).stdout
                cls = None
                name = None
                for line in out.splitlines():
                    m = re.match(r"\s*Class descriptor\s*:\s*'L([^;]+);'", line)
                    if m:
                        cls = m.group(1)
                        continue
                    m = re.match(r"\s*name\s*:\s*'([^']+)'", line)
                    if m:
                        name = m.group(1)
                        continue
                    m = re.match(r"\s*type\s*:\s*'(\([^']*)'", line)
                    if m and name and cls and cls.startswith(PKG.replace(".", "/")):
                        found.add((name, m.group(1)))
                        name = None
    return found


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", help="built APK to check native->Java callbacks against")
    args = ap.parse_args()

    externals = kotlin_externals()
    dyn = registered_natives()
    libs = sorted(glob.glob(os.path.join(LIB_DIR, "*", "libbaresip.so")))
    if not libs:
        sys.exit("error: no %s/<abi>/libbaresip.so; run ci/fetch-prebuilt-jni.sh first" % LIB_DIR)

    failures = 0
    prefix = "Java_" + jni_mangle(PKG) + "_"
    for so in libs:
        abi = os.path.basename(os.path.dirname(so))
        syms = exported_symbols(so)
        blob = open(so, "rb").read()
        jni_syms = {s for s in syms if s.startswith(prefix)}
        matched = set()
        static_ok = dyn_ok = 0
        for cls, method, where in externals:
            sym = "Java_" + jni_mangle(cls) + "_" + jni_mangle(method)
            hits = {s for s in syms if s == sym or s.startswith(sym + "__")}
            if hits:
                matched |= hits
                static_ok += 1
            elif method in dyn and (method.encode() + b"\0") in blob:
                dyn_ok += 1
            else:
                failures += 1
                print("MISSING [%s] %s.%s (%s): expected symbol %s" % (abi, cls, method, where, sym))
        unused = sorted(jni_syms - matched)
        print("[%s] %d external funs: %d exported JNI symbols, %d via RegisterNatives; "
              "%d %s* symbols in .so, %d without a Kotlin declaration"
              % (abi, len(externals), static_ok, dyn_ok, len(jni_syms), prefix, len(unused)))
        for s in unused:
            print("  note: unused export %s" % s)

    if args.apk:
        have = dex_methods(args.apk)
        need = callbacks()
        missing = sorted(need - have)
        print("[apk] %d native->Java callbacks referenced in C, %d missing from dex" % (len(need), len(missing)))
        for name, sig in missing:
            failures += 1
            print("MISSING callback %s%s in %s" % (name, sig, args.apk))

    if failures:
        print("FAILED: %d problem(s)" % failures)
        sys.exit(1)
    print("OK")


if __name__ == "__main__":
    main()
