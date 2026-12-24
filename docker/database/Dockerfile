FROM mysql:8.4

ENV TZ=Asia/Shanghai

WORKDIR /opt/quickbite/database

# Keep reviewable SQL and Flyway migrations inside the database image.
COPY db/schema.sql ./schema.sql
COPY db/seed.sql ./seed.sql
COPY backend/src/main/resources/db/migration ./migrations

EXPOSE 3306

CMD ["mysqld", \
     "--character-set-server=utf8mb4", \
     "--collation-server=utf8mb4_0900_ai_ci", \
     "--default-time-zone=+08:00"]

HEALTHCHECK --interval=5s --timeout=3s --start-period=20s --retries=20 \
    CMD mysqladmin ping -h 127.0.0.1 -uroot -p"${MYSQL_ROOT_PASSWORD}" --silent || exit 1
