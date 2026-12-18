#!/bin/sh
# JVM tests for the pure-logic classes (Flow, Community, Match).
# Needs a JDK and org.json jar (downloaded to /tmp on first run).
set -e
cd "$(dirname "$0")/.."
[ -f /tmp/json.jar ] || curl -sL https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar -o /tmp/json.jar
mkdir -p /tmp/ktest
javac -encoding UTF-8 -cp /tmp/json.jar -d /tmp/ktest \
  src/com/oniryuk/automate/Flow.java src/com/oniryuk/automate/Community.java \
  src/com/oniryuk/automate/Match.java tests/Test.java
java -cp /tmp/ktest:/tmp/json.jar Test
