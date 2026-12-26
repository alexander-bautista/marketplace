-- What each kind of database user can do (ADR 0006). The same file runs in development, tests and the cloud.
-- Run it as order_migrator: the default privileges below cover only the tables created by the user that runs it.
-- Safe to run again.

DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'order_writer') THEN
        CREATE ROLE order_writer NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'order_reader') THEN
        CREATE ROLE order_reader NOLOGIN;
    END IF;
END
$$;

GRANT USAGE ON SCHEMA public TO order_writer, order_reader;

-- Tables that already exist.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO order_writer;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO order_reader;

-- Tables that later migrations create.
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO order_writer;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO order_reader;
