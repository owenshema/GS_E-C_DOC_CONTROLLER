#!/bin/sh
# Render provides postgresql://user:password@host/name; Java needs jdbc:postgresql://host/name.
export DB_URL="jdbc:postgresql://${DATABASE_URL#*@}"
# Sized for the free plan: 512 MB of memory and a tenth of a processor.
exec java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=50 -Xss512k \
    -jar portal-0.0.1-SNAPSHOT.jar
