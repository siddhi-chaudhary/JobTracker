#!/usr/bin/env bash
# Dependency-free check of the security-critical pure-Java classes (TOTP, AES-GCM, heuristic classifier).
# Needs only a JDK 21 (javac). Run from the project root: bash scripts/standalone-verify/run.sh
set -euo pipefail
D=scripts/standalone-verify; S=src/main/java/com/jobtracker; OUT=$(mktemp -d)
JAVAC="javac"; command -v javac >/dev/null || JAVAC="java -m jdk.compiler/com.sun.tools.javac.Main"
$JAVAC -proc:none -d "$OUT" $(find $D/stubs -name '*.java') $S/service/TotpService.java $S/service/CryptoService.java $S/config/AppProperties.java \
  $S/ai/Classification.java $S/ai/EmailClassifier.java $S/ai/HeuristicClassifier.java $S/domain/EmailEventType.java $S/domain/InterviewOutcome.java $D/Verify.java
java -cp "$OUT" Verify
