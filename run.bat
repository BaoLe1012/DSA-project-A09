@echo off
cd /d "%~dp0"
if not exist bin mkdir bin
javac -d bin src\model\*.java src\algorithm\*.java src\simulation\*.java src\ui\*.java
java -cp bin ui.MainFrame
