@echo off
rem Runs a main class with JDK 25. Default: policytorules.Experiment (3 repeats, qwen2.5:7b).
rem Examples:  run.cmd -Dexec.args="1"
rem            run.cmd -Dexec.mainClass=policytorules.AgentGuardCase
set "JAVA_HOME=C:\Program Files\Java\jdk-25"
call "%~dp0mvnw.cmd" -q compile exec:java %*
