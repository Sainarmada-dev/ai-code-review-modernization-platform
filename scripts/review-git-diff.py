"""Review changed Java files from a local Git checkout, without executing the code."""
import argparse
import json
import pathlib
import subprocess
import urllib.request

parser = argparse.ArgumentParser()
parser.add_argument("base", help="Base Git ref or commit")
parser.add_argument("--ai", action="store_true")
args = parser.parse_args()
root = pathlib.Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip()).resolve()
base = subprocess.check_output(["git", "rev-parse", "--verify", "--end-of-options", args.base + "^{commit}"], cwd=root, text=True).strip()
diff = subprocess.check_output(["git", "diff", "--name-only", "-z", "--diff-filter=ACMR", base, "HEAD", "--", "*.java"], cwd=root)
files = {}
total = 0
for name_bytes in diff.split(b"\0"):
    if not name_bytes:
        continue
    name = name_bytes.decode("utf-8")
    path = root / name
    if not path.resolve().is_relative_to(root) or path.is_symlink():
        raise ValueError("Unsafe path")
    # Read committed HEAD blob, not working tree content.
    kind = subprocess.check_output(["git", "cat-file", "-t", f"HEAD:{name}"], cwd=root, text=True).strip()
    size = int(subprocess.check_output(["git", "cat-file", "-s", f"HEAD:{name}"], cwd=root, text=True))
    total += size
    if kind != "blob" or len(files) >= 100 or size > 250_000 or total > 2_000_000:
        raise ValueError("Scan limit or unsupported object")
    files[name] = subprocess.check_output(["git", "show", f"HEAD:{name}"], cwd=root).decode("utf-8")
if not files:
    print("No changed Java files.")
    raise SystemExit(0)
data = json.dumps({"files": files, "ai": args.ai}).encode()
req = urllib.request.Request("http://127.0.0.1:8080/api/v1/review", data=data, headers={"Content-Type":"application/json"})
with urllib.request.urlopen(req, timeout=60) as response:
    report = json.load(response)
print(json.dumps(report, indent=2))
if report["review"]["parseErrors"] or any(f["severity"] == "HIGH" for f in report["review"]["findings"]):
    raise SystemExit(1)
