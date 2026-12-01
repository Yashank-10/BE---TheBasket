-- Runs only on the first start, when the database volume is empty.
\getenv order_password ORDER_DB_PASSWORD
\getenv inventory_password INVENTORY_DB_PASSWORD

CREATE USER order_user WITH PASSWORD :'order_password';
CREATE USER inventory_user WITH PASSWORD :'inventory_password';

CREATE DATABASE order_db OWNER order_user;
CREATE DATABASE inventory_db OWNER inventory_user;

-- Each service can connect only to its own database.
REVOKE CONNECT ON DATABASE order_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE inventory_db FROM PUBLIC;
