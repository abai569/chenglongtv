@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

REM ===== 版本号：每个新版本递增，不要同名覆盖 =====
set "VERCODE=5"
set "VERNAME=1.4"

REM ===== 工具链（本机实际路径）=====
set "JDK=I:\Program Files (x86)\buildtools\jdk-21"
set "SDK=I:\Program Files (x86)\Android\Sdk"
set "PROJ=%~dp0"
set "BUILD=%PROJ%build"
set "PATH=%JDK%\bin;%PATH%"

REM ===== build-tools：优先 35.0.0，找不到就取最新的 =====
set "BT=%SDK%\build-tools\35.0.0"
if not exist "%BT%\aapt2.exe" (
    set "BT="
    for /d %%D in ("%SDK%\build-tools\*") do set "BT=%%~fD"
)
if not exist "%BT%\aapt2.exe" (
    echo [ERROR] 找不到 build-tools
    exit /b 1
)

REM ===== platform：优先 android-35，找不到就取最新的 =====
set "PLAT=%SDK%\platforms\android-35"
if not exist "%PLAT%\android.jar" (
    set "PLAT="
    for /d %%D in ("%SDK%\platforms\android-*") do set "PLAT=%%~fD"
)
if not exist "%PLAT%\android.jar" (
    echo [ERROR] 找不到 platform android.jar
    exit /b 1
)

echo JDK    = %JDK%
echo BT     = %BT%
echo PLAT   = %PLAT%

if exist "%BUILD%" rmdir /s /q "%BUILD%"
mkdir "%BUILD%\gen" "%BUILD%\classes" "%BUILD%\dex"

echo [1/6] 编译资源...
"%BT%\aapt2.exe" compile --dir "%PROJ%app\src\main\res" -o "%BUILD%\res.zip" || goto :fail

echo [2/6] 链接资源...
"%BT%\aapt2.exe" link -o "%BUILD%\base.apk" -I "%PLAT%\android.jar" ^
 --manifest "%PROJ%app\src\main\AndroidManifest.xml" ^
 --java "%BUILD%\gen" --min-sdk-version 21 --target-sdk-version 33 ^
 --version-code %VERCODE% --version-name %VERNAME% "%BUILD%\res.zip" --auto-add-overlay || goto :fail

echo [3/6] 编译 Java...
"%JDK%\bin\javac" -source 8 -target 8 -bootclasspath "%PLAT%\android.jar" -encoding UTF-8 ^
 -d "%BUILD%\classes" "%BUILD%\gen\com\chenglong\installer\R.java" ^
 "%PROJ%app\src\main\java\com\chenglong\installer\ApkFileProvider.java" ^
 "%PROJ%app\src\main\java\com\chenglong\installer\InstallActivity.java" ^
 "%PROJ%app\src\main\java\com\chenglong\installer\MainActivity.java" || goto :fail

echo [4/6] dex 转换...
"%JDK%\bin\jar" cf "%BUILD%\classes.jar" -C "%BUILD%\classes" . || goto :fail
"%BT%\d8.bat" --release --lib "%PLAT%\android.jar" --min-api 21 --output "%BUILD%\dex" "%BUILD%\classes.jar" || goto :fail

echo [5/6] 组装...
copy /Y "%BUILD%\base.apk" "%BUILD%\work.apk" >nul
"%JDK%\bin\jar" uf "%BUILD%\work.apk" -C "%BUILD%\dex" classes.dex || goto :fail
"%BT%\zipalign.exe" -f 4 "%BUILD%\work.apk" "%BUILD%\aligned.apk" || goto :fail

echo [6/6] 签名...
"%BT%\apksigner.bat" sign --ks "%PROJ%keystore\chenglong.jks" --ks-pass pass:chenglong2026 ^
 --key-pass pass:chenglong2026 --out "%BUILD%\橙龙安装助手-%VERNAME%.apk" "%BUILD%\aligned.apk" || goto :fail

echo.
echo === 构建完成 ===
dir "%BUILD%\橙龙安装助手-%VERNAME%.apk"

REM ===== 产物额外复制一份到网盘，保留历史版本、不覆盖旧包 =====
set "NETDISK=I:\ucpanshare"
if exist "%NETDISK%" (
    copy /Y "%BUILD%\橙龙安装助手-%VERNAME%.apk" "%NETDISK%\橙龙安装助手-%VERNAME%.apk" >nul
    echo 已复制到 %NETDISK%
) else (
    echo [WARN] 网盘目录不存在：%NETDISK%
)
exit /b 0

:fail
echo [FAILED] 构建失败，请看上面的报错
exit /b 1