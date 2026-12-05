#!/bin/sh
# Test double for deploy/scripts/obs-smoke-test.sh (platform-compose#04): a "sample service" answering the
# actuator endpoints every SMSS service exposes, on busybox only.
#   GET /actuator/prometheus         KPI series (smss_receipts_total, smss_postings_pending, smss_exceptions_open)
#                                    for two MFIs, from /www/metrics
#   GET /actuator/health/readiness   200 UP, or 503 OUT_OF_SERVICE while /www/notready exists
#   GET /actuator/health/liveness    200 UP
# Run: nc -lk -p 8080 -e sh sample-service.sh   (one process per connection)
read -r _method path _proto
while read -r h; do h=$(printf '%s' "$h" | tr -d '\r'); [ -z "$h" ] && break; done
path=${path%%\?*}
case "$path" in
  /actuator/prometheus)
    st='200 OK'; ct='text/plain; version=0.0.4; charset=utf-8'; body=$(cat /www/metrics) ;;
  /actuator/health/readiness)
    ct='application/json'
    if [ -f /www/notready ]; then st='503 Service Unavailable'; body='{"status":"OUT_OF_SERVICE"}'
    else st='200 OK'; body='{"status":"UP"}'; fi ;;
  /actuator/health/liveness)
    st='200 OK'; ct='application/json'; body='{"status":"UP"}' ;;
  *) st='404 Not Found'; ct='text/plain'; body='not found' ;;
esac
body="$body
"
printf 'HTTP/1.0 %s\r\nContent-Type: %s\r\nContent-Length: %s\r\nConnection: close\r\n\r\n%s' "$st" "$ct" "${#body}" "$body"
