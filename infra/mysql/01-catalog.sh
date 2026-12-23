#!/bin/bash
# One database and one user per service. This user cannot see any other service's database.
mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE DATABASE catalog_db;
CREATE USER 'catalog'@'%' IDENTIFIED BY '$CATALOG_DB_PASSWORD';
GRANT ALL PRIVILEGES ON catalog_db.* TO 'catalog'@'%';
SQL
