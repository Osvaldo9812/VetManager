#!/bin/sh
set -eu
case "${1:-server}" in
  server) exec java -jar /app/app.jar ;;
  migrate) exec java -Dloader.main=com.vetmanager.config.ContainerMigration -cp /app/app.jar org.springframework.boot.loader.launch.PropertiesLauncher ;;
  bootstrap) exec java -Dspring.profiles.active=mysql,auth-bootstrap,container-task -Dserver.port=0 -jar /app/app.jar ;;
  *) echo 'Unsupported container task' >&2; exit 64 ;;
esac
