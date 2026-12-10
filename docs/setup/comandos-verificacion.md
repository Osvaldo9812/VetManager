# Comandos de verificación

Ejecuta manualmente los bloques aplicables en una PowerShell nueva. Los nombres terminados en .cmd seleccionan los lanzadores de Windows y evitan que PowerShell elija scripts .ps1 que la política local podría bloquear.

~~~powershell
java -version
javac -version
$env:JAVA_HOME
node --version
npm.cmd --version
ng.cmd version
mvn.cmd --version
git --version
code --version
~~~

Esperado: Java y javac 21, Node v24.22.2, npm 11.19.1 para ese MSI, CLI 21.2.x si se instaló globalmente, Maven 3.10.0 con Java 21, y versiones válidas de Git y VS Code. Fuera de un proyecto Angular, la CLI puede aparecer sin versión de framework instalada.

Para contrastar versiones y dependencias antes de fijar Angular, estas consultas requieren acceso al registro npm y muestran metadatos sin instalar paquetes.

~~~powershell
npm.cmd view '@angular/cli@21.2' version engines
npm.cmd view '@angular/material@21.2' version peerDependencies
npm.cmd view '@angular/cdk@21.2' version peerDependencies
~~~

## MySQL y Docker

En instalación nativa, verifica cliente, servicio y conectividad. El nombre del servicio puede variar. La última consulta solicita la contraseña de forma interactiva y muestra la versión del servidor.

~~~powershell
mysql.exe --version
Get-Service | Where-Object Name -Like '*mysql*'
Test-NetConnection 127.0.0.1 -Port 3306
mysql.exe --protocol=TCP --host=127.0.0.1 --port=3306 --user=root --password --execute="SELECT VERSION(), @@port, @@default_storage_engine;"
~~~

La consulta debe devolver MySQL 8.4.x e InnoDB. Cambia puerto y usuario si elegiste otros. Si optaste por instalar MySQL después mediante Compose, realiza la comprobación del servidor cuando exista el servicio.

~~~powershell
wsl --version
wsl --status
docker version
docker info --format '{{.OSType}}'
docker compose version
~~~

En Docker, comprueba que aparezcan cliente y servidor, que el tipo sea `linux` y que Compose responda. Una prueba funcional opcional es `docker run --rm hello-world`. Si la imagen falta, Docker la descarga. El contenedor se elimina al finalizar y la imagen queda en caché.

## Fallos frecuentes

| Síntoma | Cómo diagnosticar y corregir |
| --- | --- |
| Comando no reconocido | Ejecuta `Get-Command java,node,npm.cmd,ng.cmd,mvn.cmd,mysql.exe,git,docker,code -All -ErrorAction SilentlyContinue`. Comprueba instalación y Path. Reinicia terminal e IDE tras editarlo. |
| Java antiguo o Maven usa otro JDK | Usa `where.exe java` y revisa JAVA_HOME y la ruta que imprime `mvn.cmd --version`. JAVA_HOME apunta a la raíz del JDK 21. |
| npm.ps1 o ng.ps1 bloqueado | Ejecuta `npm.cmd` o `ng.cmd`. Si el equipo está administrado, conserva la política establecida. |
| Angular avisa de Node incompatible o npm devuelve ERESOLVE | Verifica el ejecutable con `where.exe node` y compara Node, Angular, CLI, Material, CDK y TypeScript con la matriz y los peerDependencies. Resuelve versiones antes de instalar. |
| Git solicita nombre y correo al confirmar | Revisa `git config --get user.name` y `git config --get user.email`. Aplica la identidad documentada en la guía de entorno. |
| MySQL devuelve error 2003 o conexión rechazada | Confirma servicio y puerto con Get-Service y Test-NetConnection. Si el puerto está ocupado, usa `Get-NetTCPConnection -LocalPort 3306 -State Listen` para identificar el PID antes de elegir otro puerto. |
| MySQL devuelve error 1045 | El servidor responde. Revisa la cuenta, contraseña, host permitido y que el puerto corresponda al servidor esperado. |
| Docker muestra solo cliente o error de conexión al motor | Abre Docker Desktop, espera al motor y verifica `docker context ls`. Si WSL falla, revisa virtualización, versión de WSL y requisitos de Windows. |
| VS Code detecta un JDK distinto | Reabre VS Code y verifica su terminal integrada. Revisa `Java: Configure Java Runtime` y el resultado de Maven. |

La verificación local queda completa cuando los comandos aplicables devuelvan las versiones esperadas, Docker confirme el motor Linux y MySQL responda con 8.4 e InnoDB si se instaló. [Instalación](instalacion-windows.md) · [Configuración](configuracion-entorno.md)
