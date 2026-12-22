import re, sys
from pathlib import Path

root = Path(sys.argv[1])
units = {
    "observation-service": "services/observation-service",
    "prediction-service": "services/prediction-service",
    "environment-alert-service": "services/environment-alert-service",
    "ai-inference": "services/ai-inference",
    "api-gateway": "infra/api-gateway",
    "config-server": "infra/config-server",
    "frontend": "frontend",
    "simulator": "tools/simulator",
}
exts = {".java": "//", ".py": "#", ".ts": "//", ".tsx": "//", ".css": None, ".yml": "#", ".yaml": "#", ".sql": "--"}
skip = {"node_modules", "dist", "target", ".mvn", "__pycache__", ".pytest_cache", "build"}
generated = {"ecosense_preprocessing.py", "ecosense_layers.py"}


def is_test(p: Path) -> bool:
    s = p.as_posix()
    return "/src/test/" in s or "/tests/" in s or p.name.startswith("test_") or ".test." in p.name or ".spec." in p.name


def count(p: Path, marker):
    n = 0
    in_block = False
    for line in p.read_text(encoding="utf-8", errors="ignore").splitlines():
        t = line.strip()
        if not t:
            continue
        if marker == "//" or marker is None:
            if in_block:
                if "*/" in t:
                    in_block = False
                continue
            if t.startswith("/*"):
                in_block = "*/" not in t
                continue
        if marker and t.startswith(marker):
            continue
        n += 1
    return n


print("| unit | lang | main | test | files main/test | tests |")
print("|---|---|---|---|---|---|")
tot = {}
for name, rel in units.items():
    base = root / rel
    per = {}
    tests = 0
    for p in base.rglob("*"):
        if not p.is_file() or any(part in skip for part in p.relative_to(base).parts):
            continue
        if p.suffix not in exts or p.name in generated:
            continue
        lang = p.suffix.lstrip(".")
        if lang in ("yml", "yaml", "sql", "css"):
            lang = "config/sql/css"
        key = "test" if is_test(p) else "main"
        d = per.setdefault(lang, {"main": 0, "test": 0, "fm": 0, "ft": 0})
        d[key] += count(p, exts[p.suffix])
        d["fm" if key == "main" else "ft"] += 1
        if is_test(p):
            text = p.read_text(encoding="utf-8", errors="ignore")
            if p.suffix == ".java":
                tests += len(re.findall(r"@(Test|ParameterizedTest|RepeatedTest)\b", text))
            elif p.suffix == ".py":
                tests += len(re.findall(r"^\s*(async\s+)?def test_", text, re.M))
            elif p.suffix in (".ts", ".tsx"):
                tests += len(re.findall(r"^\s*(it|test)\(", text, re.M))
    for lang, d in sorted(per.items()):
        print(f"| {name} | {lang} | {d['main']} | {d['test']} | {d['fm']}/{d['ft']} | |")
    print(f"| {name} | **test methods** | | | | {tests} |")
