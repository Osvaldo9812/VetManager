FROM nginxinc/nginx-unprivileged:stable-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03
COPY --chown=101:101 nginx.conf /etc/nginx/nginx.conf
USER 101:101
EXPOSE 8443
HEALTHCHECK --interval=15s --timeout=3s --start-period=10s --retries=3 CMD wget -q -O /dev/null --no-check-certificate https://127.0.0.1:8443/healthz || exit 1
ENTRYPOINT ["nginx","-g","daemon off;"]
