@echo off
node "%~dp0meter.mjs" %1
if errorlevel 1 pause
