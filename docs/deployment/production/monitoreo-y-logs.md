# Monitoreo, logs y respuesta operativa

## Señales y límites

Docker healthy describe una prueba puntual. unless-stopped reinicia procesos que salen, no contenedores por estar unhealthy; depends_on solo ordena arranque. Implementar observabilidad en infraestructura aprobada, no un script que reinicie/borre MySQL automáticamente.

| Señal | Propuesta de alerta | Acción inicial |
|---|---|---|
| HTTPS externo/cadena/hostname | Dos fallos consecutivos a un minuto | Revisar DNS, firewall, proxy y certificado; no desactivar validación TLS. |
| Readiness DB | 503/timeout persistente dos minutos | Salud MySQL, disco/inodos, conexiones y conectividad interna. |
| Contenedor/host | Exit/restart loop/unhealthy | Conservar logs/códigos; revisar recursos/configuración antes de reiniciar. |
| TLS | Advertencia a 21 días, crítico a siete; hook fallido inmediato | Revisar Certbot, challenge y certificado realmente servido. |
| Backup | Job fallido/omitido o última copia válida >15 minutos (objetivo propuesto) | Verificar fuente, capacidad, repositorio/claves; activar contingencia si no se cumple RPO. |
| Restore drill | Sin evidencia aprobada en 30 días | Agendar ensayo sintético; no marcarlo correcto desde healthcheck. |
| Disco/inodos | 80% aviso, 90% crítico | Revisar crecimiento, logs y scratch; no prune de volúmenes. |
| Seguridad | SECURITY_AUDIT_WRITE_FAILED, picos 401/403/429 | Revisar pérdida de auditoría/roles/ataques con minimización de datos. |

Umbrales son propuestas y deben ajustarse a carga/responsables. Probar entrega al canal aprobado; no se envían alertas reales en esta fase. Designar guardia y suplente con runbooks y consola de recuperación. Probes externos sin -k, con CA pública/hostname; sondeos espaciados para respetar las cuotas Nginx. Nginx ve IP de conexión; un CDN/VPN cambia su significado y necesita política de proxies confiables.

## Logs

Se mantiene json-file con límite 10 MB ×3 por contenedor y logs estructurados Spring. Nginx registra método/status/duración/IP, sin URI/query/cookies. El nivel crit del proxy reduce diagnóstico: correlacionar con métricas y reproducir con datos sintéticos antes de habilitar más detalle. No activar DEBUG SQL/bind ni imprimir tokens/cuerpos.

Centralizar salidas sanitizadas en un destino privado con acceso/retención aprobados. No montar docker.sock en un agente expuesto; incluso un bind read-only del socket da acceso a la API del daemon. Si se usa un recolector/Node Exporter, limitarlo a red de monitoreo/VPN, sin puertos de métricas públicos ni etiquetas con pacientes. Instalar y verificar ese agente requiere elección de proveedor; no se inventan credenciales ni dashboards conectados.

Logs no equivalen a auditoría de negocio. Mantener tabla de seguridad/historial, exportación a destino inmutable y control AUDIT_READ según política de fase 30. El administrador del host/DB sigue siendo privilegiado. Proteger los propios archivos de configuración/journal y revisar antes de compartir.

## Comandos de diagnóstico autorizables

```bash
prod ps
prod logs --tail 100 backend proxy mysql
sudo journalctl -u vetmanager-backup.service --since today
sudo journalctl -u certbot.service --since today
sudo systemctl list-timers --all
sudo ss -lntp
df -h
df -i
```

prod es la función de la instalación y debe apuntar a la release/env correctos. ps/logs no cambian estado; journalctl inspecciona jobs; ss muestra sockets; df comprueba espacio/inodos. Sus salidas pueden contener datos de infraestructura: acceso administrativo y redacción antes de exportar. Un puerto contenedor EXPOSE no es un puerto de host; validar ambos y probar desde fuera de la red.

Configurar sincronización de hora y registrar UTC. Definir retenciones y confidencialidad de IP conforme a fase 30; no se activa borrado nuevo ni se afirma cumplimiento legal. Actualizaciones de host/imagen deben quedar en el registro de cambios.
