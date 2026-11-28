@echo off
echo Baue ToubseCore fuer Paper 26.3 - braucht JDK 25!
java -version
mvn package
 echo Fertig! JAR liegt in target\
pause
