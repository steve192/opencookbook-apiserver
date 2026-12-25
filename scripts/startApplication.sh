#!/bin/sh

# Java needs about 230 MB besides its heap, so in the smallest supported container, 384 MB, the heap gets about a third.
# Out of memory it exits, to be restarted instead of staying up broken. OpenJ9's reports and dumps are off, as they would
# leave passwords in the container; named one by one, because a plain "none" turns the exit off too.
java \
  -XX:MaxRAMPercentage=35 \
  -XX:+ExitOnOutOfMemoryError \
  -Xdump:system+heap+java+snap:none:events=systhrow,filter=java/lang/OutOfMemoryError \
  -jar app.jar \
  --opencookbook.smtpHost="${SMTP_HOST}" \
  --opencookbook.smtpPort="${SMTP_PORT}" \
  --opencookbook.smtpUsername="${SMTP_USERNAME}" \
  --opencookbook.smtpPassword="${SMTP_PASSWORD}" \
  --opencookbook.smtpProtocol="${SMTP_PROTOCOL}" \
  --opencookbook.smtpStartTLS="${SMTP_STARTTLS}" \
  --opencookbook.mailFrom="${MAIL_FROM}" \
  --opencookbook.instanceURL="${INSTANCE_URL}" \
  --spring.datasource.password="${DB_PASSWORD}" \
  --spring.datasource.username="${DB_USERNAME}" \
  --spring.datasource.url="${DB_URI}"
