#!/bin/sh
# Runs every test with coverage. Needs Python 3.9+, a JDK 11+ and, on the first
# run, internet access to fetch the two coverage tools. No camera is used.
set -e
cd "$(dirname "$0")/.."
W=.test-work
mkdir -p "$W/lib"

echo '== Python'
[ -x "$W/venv/bin/python" ] || python3 -m venv "$W/venv"
"$W/venv/bin/python" -m pip install -q --disable-pip-version-check coverage==7.10.7
COVERAGE_FILE="$W/coverage-python" "$W/venv/bin/python" -m coverage run --branch \
    --source=. --omit='tests/*,.test-work/*,Sony-PMCA-RE/*,fwtool.py,venv/*,deps/*,backup/*' \
    -m unittest discover -s tests/python
COVERAGE_FILE="$W/coverage-python" "$W/venv/bin/python" -m coverage report -m
COVERAGE_FILE="$W/coverage-python" "$W/venv/bin/python" -m coverage html -q -d "$W/report/python"

echo '== Java'
fetch() {  # name, path on Maven Central, sha256
    [ -f "$W/lib/$1" ] || curl -fsS -o "$W/lib/$1" "https://repo1.maven.org/maven2/org/jacoco/$2"
    python3 -I -c 'import hashlib,sys; sys.exit(hashlib.sha256(open(sys.argv[1],"rb").read()).hexdigest()!=sys.argv[2])' \
        "$W/lib/$1" "$3" || { echo "bad checksum: $1"; rm "$W/lib/$1"; exit 1; }
}
fetch agent.jar org.jacoco.agent/0.8.16/org.jacoco.agent-0.8.16-runtime.jar \
    37ae2f374ad77e85c59c6e5b46565226c3ac3cb460ac19de0bcb844ac2f43e33
fetch cli.jar org.jacoco.cli/0.8.16/org.jacoco.cli-0.8.16-nodeps.jar \
    1f2a806225623fbd9f53d1ee0e42a6975323de0adebe01c12fc464ed147d756a
rm -rf "$W/classes" "$W/coverage-java"
mkdir -p "$W/classes/fake" "$W/classes/app" "$W/classes/test"
javac -nowarn -Xlint:-options --release 8 -d "$W/classes/fake" $(find tests/java/fake -name '*.java')
javac -nowarn -Xlint:-options --release 8 -cp "$W/classes/fake" -d "$W/classes/app" testapp/src/home/cctv/test/*.java
javac -nowarn -Xlint:-options --release 8 -cp "$W/classes/fake:$W/classes/app" -d "$W/classes/test" \
    $(find tests/java/test -name '*.java')
java -javaagent:"$W/lib/agent.jar=destfile=$W/coverage-java,includes=home.cctv.test.*" \
    -cp "$W/classes/fake:$W/classes/app:$W/classes/test" home.cctv.test.RunTests
java -jar "$W/lib/cli.jar" report "$W/coverage-java" --classfiles "$W/classes/app" \
    --sourcefiles testapp/src --html "$W/report/java" --csv "$W/java.csv" --quiet
python3 -I - "$W/java.csv" <<'PY'
import csv, sys
total = [0, 0, 0, 0]
by_file = {}
for r in csv.DictReader(open(sys.argv[1])):
    name = r['CLASS'].split('.')[0]
    row = by_file.setdefault(name, [0, 0, 0, 0])
    for i, key in enumerate(('LINE_COVERED', 'LINE_MISSED', 'BRANCH_COVERED', 'BRANCH_MISSED')):
        row[i] += int(r[key])
        total[i] += int(r[key])
for name, (lc, lm, bc, bm) in sorted(by_file.items()) + [('TOTAL', total)]:
    branches = '%3d%%' % (100 * bc // (bc + bm)) if bc + bm else '   -'
    print('%-14s lines %3d%% (%d of %d)  branches %s' % (name, 100 * lc // (lc + lm), lc, lc + lm, branches))
PY
echo "HTML reports: $W/report/python/index.html and $W/report/java/index.html"
