#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
mkdir -p bin
javac -d bin $(find src -name "*.java")
java -cp bin ui.MainFrame
