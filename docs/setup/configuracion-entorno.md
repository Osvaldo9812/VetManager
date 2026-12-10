# Configuración del entorno en Windows 11

## Variables de usuario y Path

Abre Inicio y busca **Editar las variables de entorno de esta cuenta**. En **Variables de usuario**, crea JAVA_HOME con la ruta de la raíz del JDK que instalaste. Edita Path con el botón **Nuevo** para añadir entradas individuales. Si el instalador ya agregó una ruta correcta, reutilízala. Cierra todas las ventanas de terminal y del IDE y vuelve a abrirlas para cargar el entorno.

| Entrada | Valor o forma de encontrarlo |
| --- | --- |
| JAVA_HOME | Raíz real del JDK 21, por ejemplo `C:\Program Files\Eclipse Adoptium\jdk-21.x.x`. Reemplaza la ruta ilustrativa por la existente. |
| Path de Java | `%JAVA_HOME%\bin`. Verifica también que una instalación anterior de Java no se resuelva primero. |
| Path de Maven | `C:\Tools\apache-maven-3.10.0\bin` si usaste esa carpeta. MAVEN_HOME es opcional para esta configuración. |
| Path de Node | Normalmente `C:\Program Files\nodejs`, agregado por el MSI. NODE_HOME es innecesario. |
| Path de npm global | Ejecuta `npm.cmd config get prefix` y agrega la ruta que devuelva si la CLI global no se encuentra. Suele ser `%APPDATA%\npm`. |
| Path de MySQL | Carpeta bin real del servidor nativo, habitualmente `C:\Program Files\MySQL\MySQL Server 8.4\bin`. |
| Git, Docker y VS Code | Usa las entradas que agreguen los instaladores. Si falta una, localiza la instalación real antes de añadir su directorio de comandos. |

JAVA_HOME identifica el JDK que consume Maven. Path indica a Windows dónde buscar ejecutables. Evita reemplazar Path entero y pegar rutas ilustrativas sin comprobarlas. Si hay entradas de Java conflictivas en el Path del sistema, verifica el orden efectivo y coordina cualquier cambio de sistema con quien administre el equipo.

Para comprobar temporalmente un JDK en la terminal actual, reemplaza la ruta del ejemplo y ejecuta manualmente.

~~~powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.x.x'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
javac -version
mvn.cmd --version
~~~

## Git e IDE

Define identidad antes del primer commit. Esta configuración afecta tu cuenta de Windows y se usa como valor predeterminado en tus repositorios.

~~~powershell
git config --global user.name "Tu Nombre"
git config --global user.email "tu-correo@example.com"
~~~

Abre el directorio del proyecto en VS Code. Comprueba que su terminal integrada devuelve las mismas versiones que PowerShell. Cuando exista el frontend, usa la CLI local y `npm.cmd ci` con el archivo de bloqueo. Cuando exista el backend, usa `.\mvnw.cmd --version` desde su carpeta para comprobar el wrapper.

## Convenciones locales de servicios

| Servicio | Valor inicial propuesto |
| --- | --- |
| Angular local | 4200 |
| Spring Boot local | 8080 |
| MySQL nativo | 127.0.0.1:3306 |
| MySQL en contenedor junto al nativo | 127.0.0.1:3307 en el host, 3306 dentro del contenedor |

Comprueba puertos antes de arrancar. En una red Compose, el backend se conectará mediante el nombre del servicio de base de datos y su puerto interno. Desde Windows se usará la dirección y puerto publicados. Los valores de datasource y credenciales del proyecto se definirán al inicializar la aplicación. Guarda credenciales fuera del control de versiones. Reserva la cuenta administradora de MySQL para administración y usa una cuenta de aplicación con permisos limitados cuando exista su esquema. El [modelo físico](../database/modelo-fisico.md) establece UTC para conexiones de la aplicación. La prueba manual de instalación verifica el servidor sin cargar el DDL.
