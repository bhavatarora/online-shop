-- One-time database setup for the HappyBag online shop.
-- Run once as the postgres user (you type the postgres password; it is not saved):
--   psql -U postgres -f tools/setup-db.sql
-- You choose the passwords for shop_owner and shop_app now and type the same
-- values into your own .env file (never committed).

\set ON_ERROR_STOP on
\prompt 'Choose a password for shop_owner (runs database changes): ' owner_pw
\prompt 'Choose a password for shop_app (used by the application): ' app_pw

CREATE ROLE shop_owner LOGIN PASSWORD :'owner_pw';
CREATE ROLE shop_app   LOGIN PASSWORD :'app_pw';

CREATE DATABASE shop      OWNER shop_owner ENCODING 'UTF8' TEMPLATE template0;
CREATE DATABASE shop_test OWNER shop_owner ENCODING 'UTF8' TEMPLATE template0;

REVOKE ALL ON DATABASE shop      FROM PUBLIC;
REVOKE ALL ON DATABASE shop_test FROM PUBLIC;
GRANT CONNECT, TEMPORARY ON DATABASE shop      TO shop_app;
GRANT CONNECT, TEMPORARY ON DATABASE shop_test TO shop_app;

-- shop_app only reads and changes rows. Flyway (session 3, run as shop_owner)
-- creates the schemas and tables and gives shop_app its rights on them.

\echo 'Done: users shop_owner and shop_app, databases shop and shop_test.'
