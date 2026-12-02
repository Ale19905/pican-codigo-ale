-- Opcional. Ejecutar con psql como administrador de PostgreSQL, una sola vez.
-- No ejecutar desde pgAdmin: \password es un comando exclusivo de psql.
-- El usuario pican_app es técnico; no es un usuario del sistema PICAN.
\set ON_ERROR_STOP on
CREATE ROLE pican_app LOGIN;
\password pican_app
CREATE DATABASE pican_ueb_01 OWNER pican_app;
CREATE DATABASE pican_ueb_02 OWNER pican_app;
CREATE DATABASE pican_central OWNER pican_app;
