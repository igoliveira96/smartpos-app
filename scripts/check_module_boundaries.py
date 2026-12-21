"""Check direct Gradle project dependencies against the SmartPOS module graph."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
allowed = {
    ":core:model": set(),
    ":core:data": {":core:model"},
    ":core:ui": {":core:model"},
    ":feature:auth": {":core:model", ":core:ui"},
    ":feature:home": {":core:model", ":core:ui"},
    ":feature:commerce": {":core:model", ":core:ui"},
    ":feature:sales": {":core:model", ":core:ui"},
    ":feature:assistant": {":core:model", ":core:ui"},
}
pattern = re.compile(r'\b(?:api|implementation|compileOnly|runtimeOnly)\s*\(\s*project\s*\(\s*"(:[^"]+)"')
violations = []
for module, permitted in allowed.items():
    path = root.joinpath(*module.strip(":").split(":"), "build.gradle.kts")
    if not path.is_file():
        violations.append(f"Missing module: {module}")
        continue
    for dependency in pattern.findall(path.read_text()):
        if dependency not in permitted:
            violations.append(f"{module} cannot depend on {dependency}")
if violations:
    raise SystemExit("\n".join(violations))
print("Module boundaries valid")
