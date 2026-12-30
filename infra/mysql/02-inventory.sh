#!/bin/bash
# One database and one user per service. This user cannot see any other service's database.
mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE DATABASE inventory_db;
CREATE USER 'inventory'@'%' IDENTIFIED BY '$INVENTORY_DB_PASSWORD';
GRANT ALL PRIVILEGES ON inventory_db.* TO 'inventory'@'%';
SQL
