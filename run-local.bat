@echo off
set PORT=8081
set DB_PATH=data/drainsense.db
mvn -q package
java -jar target\drainsense-ai-1.0.0-jar-with-dependencies.jar
pause
