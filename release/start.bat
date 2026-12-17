@echo off
setlocal

:: ê›íËÉtÉ@ÉCÉãÇì«Ç›çûÇﬁ
for /f "usebackq tokens=1,* delims==" %%a in ("env") do (
    set %%a=%%b
)

set time_tmp=%time: =0%
set now=%date:/=%%time_tmp:~0,2%%time_tmp:~3,2%%time_tmp:~6,2%

set APP_NAME=fundanalyzer
set APP_LOG_PATH=C:\apps\fundanalyzer\logs
set APP_DATA_PATH=C:/apps/fundanalyzer
set GC_LOG=%APP_LOG_PATH%\gc_%now%.log

"C:\java\jdk25.0.5_1\bin\java.exe"^
    -Xms256m  ^
    -Xmx512m  ^
    -XX:+UseG1GC  ^
    -XX:+UseStringDeduplication  ^
    -XX:MaxMetaspaceSize=256m  ^
    -XX:+HeapDumpOnOutOfMemoryError  ^
    -XX:HeapDumpPath=%APP_LOG_PATH%  ^
    -XX:+ExitOnOutOfMemoryError  ^
    -Xlog:gc*=info:file=%GC_LOG%:uptime,level,tags:filecount=5,filesize=10M ^
    -Duser.timezone=Asia/Tokyo  ^
    -jar %APP_NAME%.jar  ^
    --spring.profiles.active=prod  ^
    --logging.path=%APP_LOG_PATH%^
    --app.settings.file.path.company.company=%APP_DATA_PATH%/company^
    --app.settings.file.path.company.zip=%APP_DATA_PATH%/company/zip^
    --app.settings.file.path.edinet=%APP_DATA_PATH%/edinet^
    --app.settings.file.path.decode=%APP_DATA_PATH%/decode

endlocal
