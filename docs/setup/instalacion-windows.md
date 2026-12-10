# Instalación manual en Windows 11

Referencia revisada el 4 de noviembre de 2026. Realiza estos pasos cuando decidas preparar el equipo. Abre **Configuración → Sistema → Acerca de** para identificar arquitectura y edición, y ejecuta `winver` para ver compilación. Los ejemplos nativos usan x64. En ARM64 descarga los paquetes que el fabricante ofrezca para esa arquitectura y comprueba especialmente Temurin, MySQL y Docker antes de usar los pasos x64.

## Versiones de referencia

| Herramienta | Elección y compatibilidad |
| --- | --- |
| Java | Eclipse Temurin **JDK 21 LTS**, último parche de 21. Spring Boot 3.5 admite Java 17 a 25 y Maven desde 3.6.3. Mantener la línea Spring Boot 3 del proyecto. [Temurin](https://adoptium.net/temurin/releases/?version=21) · [Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html) |
| Node.js y npm | **Node 24.22.2 LTS**, con **npm 11.19.1** incluido en ese MSI. Node 24 entra en el rango de Angular 21.2. [Archivo oficial](https://nodejs.org/en/download/archive/v24.22.2) · [Matriz Angular](https://angular.dev/reference/versions) |
| Angular | Framework y CLI **21.2.x**, Material y CDK **21.2.x**, TypeScript **5.9.x** y RxJS **7.x desde 7.4**. Consultar los metadatos del registro antes de fijar los parches y conservar el archivo de bloqueo al crear el frontend. [Matriz Angular](https://angular.dev/reference/versions) · [Angular Material](https://material.angular.dev/guide/getting-started) |
| Maven | **3.10.0**, compatible con JDK 21 y superior al mínimo de Spring Boot 3.5. Cuando exista el proyecto, usar su Maven Wrapper para reproducir la versión. [Apache Maven](https://maven.apache.org/download.cgi) |
| MySQL | **Community Server 8.4 LTS**, último parche de la serie, con InnoDB. Conserva los tipos, colación y restricciones MySQL 8 usados en el [diseño físico](../database/modelo-fisico.md). La prueba del DDL y del conjunto Flyway, módulo flyway-mysql y Connector/J queda pendiente. La ficha de Redgate consultada enumera 8.0 entre sus versiones verificadas y omite 8.4. [Oracle](https://dev.mysql.com/doc/refman/8.4/en/mysql-releases.html) · [Redgate](https://documentation.red-gate.com/flyway/reference/database-driver-reference/mysql) |
| Git | **Git for Windows 2.56.0(4)** o parche estable posterior. Funciona independientemente de las versiones del JDK y Node. [Git](https://git-scm.com/install/windows) |
| Docker | Docker Desktop estable con motor Linux sobre WSL 2 y Compose incluido. Elegir la compilación según arquitectura y requisitos oficiales. [Docker](https://docs.docker.com/desktop/setup/install/windows-install/) |
| Editor | Visual Studio Code estable con instalador de usuario. Usa el JDK y Node del entorno para las tareas del proyecto. [Microsoft](https://code.visualstudio.com/docs/setup/windows) |

## 1. Java JDK 21

El JDK compila el backend y ejecuta Java. Descarga el MSI x64 de Temurin 21 con tipo de paquete **JDK**. Ejecuta el asistente, habilita la entrada en PATH y la opción JAVA_HOME. Anota la ruta del JDK para Maven y el editor. Comprueba con `java -version` y `javac -version`. [Instalador Temurin](https://adoptium.net/installation/windows)

## 2 y 3. Node.js y npm

Node ejecuta las herramientas de compilación del frontend. npm descarga y fija dependencias y ejecuta scripts del proyecto. Descarga el MSI de Node 24.22.2 de tu arquitectura. Conserva la instalación de npm y la opción Add to PATH. Abre PowerShell de nuevo y ejecuta `node --version` y `npm.cmd --version`. La instalación de Node suministra npm. [MSI de Node](https://nodejs.org/en/download/archive/v24.22.2)

## 4. Angular CLI

La CLI prepara, compila y prueba aplicaciones Angular. Para disponer del comando global, ejecuta manualmente `npm.cmd install --global @angular/cli@21.2` y verifica con `ng.cmd version`. Cuando exista el frontend, se usará la CLI fijada en sus dependencias. La CLI global es opcional para ese flujo. Material y CDK se incorporarán al frontend cuando se inicialice. [Guía de Angular CLI](https://angular.dev/tools/cli/setup-local)

## 5. Maven

Maven resuelve dependencias, ejecuta pruebas y empaqueta Spring Boot. Descarga el ZIP binario de Apache Maven 3.10.0, compara su SHA-512 con el publicado y extráelo, por ejemplo, en `C:\Tools\apache-maven-3.10.0`. Agrega su subcarpeta `bin` a Path y verifica con `mvn.cmd --version`. [Instalación Apache Maven](https://maven.apache.org/install.html)

## 6. MySQL 8

MySQL almacena la información clínica y comercial. Para una instalación nativa, descarga **MySQL Community Server 8.4 LTS** MSI, instala el servidor y abre **MySQL Configurator**. Usa perfil de desarrollo, configura puerto TCP 3306 si está libre, limita el acceso a la máquina local, define contraseña de administración y registra un servicio de Windows con el nombre que muestre el asistente. Evita abrir el puerto en el firewall para acceso externo. Anota servicio, puerto y carpeta bin. Comprueba cliente y servidor por separado. [Descarga MySQL](https://dev.mysql.com/downloads/mysql/8.4.html) · [Configuración en Windows](https://dev.mysql.com/doc/refman/8.4/en/windows-installation.html)

Si vas a ejecutar MySQL en Docker en una fase posterior, puedes omitir el servidor nativo. Si ambos deben coexistir, asigna puertos de host distintos y limita el puerto publicado por Docker a 127.0.0.1. Usa la misma serie 8.4 en ambos para comparar resultados.

## 7. Git

Git guarda el historial de cambios. Descarga Git for Windows de la arquitectura del equipo, ejecuta el asistente y elige que Git esté disponible desde la línea de comandos y aplicaciones de terceros. Completa la instalación y abre otra terminal. Comprueba con `git --version`. [Git para Windows](https://git-scm.com/install/windows)

## 8. Docker Desktop

Docker ejecuta contenedores y Compose coordina servicios. Revisa la edición y compilación admitidas, virtualización en UEFI, RAM y requisitos de WSL. La documentación consultada indica WSL 2.1.5 o posterior y 8 GB de RAM para el backend WSL. Comprueba la virtualización en **Administrador de tareas → Rendimiento → CPU**.

Si WSL falta, en PowerShell como administrador ejecuta manualmente `wsl --install --no-distribution` y reinicia si se solicita. Si ya existe, comprueba `wsl --version` y actualiza con `wsl --update` si hace falta. Instala Docker Desktop para tu arquitectura con el backend WSL 2, ábrelo, revisa sus términos y confirma que trabaja con contenedores Linux. Verifica con `docker version` y `docker compose version`. [Microsoft WSL](https://learn.microsoft.com/windows/wsl/install) · [Docker Desktop](https://docs.docker.com/desktop/setup/install/windows-install/)

## 9. Visual Studio Code

VS Code sirve para editar Java, TypeScript y documentación. Ejecuta el instalador de usuario, habilita Add to PATH y abre el directorio del proyecto. Desde Extensiones puedes instalar **Extension Pack for Java** de Microsoft y **Angular Language Service** de Angular. Usa `Java: Configure Java Runtime` para seleccionar el JDK 21 del proyecto cuando exista el backend. Comprueba con `code --version`. [VS Code para Windows](https://code.visualstudio.com/docs/setup/windows) · [Java en VS Code](https://code.visualstudio.com/docs/java/java-project)

Continúa con [configuración del entorno](configuracion-entorno.md) y [verificación](comandos-verificacion.md).
