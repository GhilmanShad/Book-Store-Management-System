#!/bin/sh
set -eu

umask 077
if [ "$(id -u)" = 0 ]; then
    # Cloud volumes can replace the directory created when building the image.
    chown 10001:10001 /app/data
    chmod 0700 /app/data
    exec setpriv --reuid=10001 --regid=10001 --clear-groups --no-new-privs \
        java -jar /app/app.jar "$@"
fi

exec java -jar /app/app.jar "$@"
