@echo off
setlocal
cd /d "%~dp0"
python -I owner-sign.py "1162\app-debug.apk" 2db93cd80c88466d4eff31072ac798a0c35f7f5f82c1addb8a2e2dc9353b2289
if errorlevel 1 goto failed
python -I owner-sign.py "1164\app-debug.apk" 31def00043300a31deb8379c5217e36f19486f2a685366408aac8db9d062c048
if errorlevel 1 goto failed
echo Compare the certificate field in both JSON receipts. Do not install yet.
pause
exit /b 0
:failed
echo Stop. Do not delete any key, data, receipt or APK.
pause
exit /b 1
