#!/usr/bin/env bash
set -euo pipefail
mvn -DskipTests package
java -XX:StartFlightRecording=filename=tradecore.jfr,duration=120s,settings=profile -jar target/tradecore-1.0.0-SNAPSHOT.jar
