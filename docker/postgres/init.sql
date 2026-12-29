\getenv auth_user AUTH_DB_USERNAME
\getenv auth_pass AUTH_DB_PASSWORD
\getenv order_user ORDER_DB_USERNAME
\getenv order_pass ORDER_DB_PASSWORD
\getenv portfolio_user PORTFOLIO_DB_USERNAME
\getenv portfolio_pass PORTFOLIO_DB_PASSWORD
\getenv execution_user EXECUTION_DB_USERNAME
\getenv execution_pass EXECUTION_DB_PASSWORD

CREATE TEMP TABLE accounts (
    db_name text PRIMARY KEY,
    login text UNIQUE CHECK (login <> '' AND octet_length(login) <= 63),
    secret text CHECK (secret <> '')
);
INSERT INTO accounts VALUES
    ('tradebrim_auth', :'auth_user', :'auth_pass'),
    ('tradebrim_order', :'order_user', :'order_pass'),
    ('tradebrim_portfolio', :'portfolio_user', :'portfolio_pass'),
    ('tradebrim_execution', :'execution_user', :'execution_pass');

\getenv debezium_password DEBEZIUM_DB_PASSWORD

DO $$
BEGIN
    IF EXISTS (SELECT FROM accounts WHERE login = 'debezium')
       OR EXISTS (SELECT FROM pg_roles WHERE rolname = 'debezium'
                  AND (rolsuper OR rolcreatedb OR rolcreaterole OR rolbypassrls
                       OR EXISTS (SELECT FROM pg_auth_members WHERE member = pg_roles.oid))) THEN
        RAISE EXCEPTION 'debezium must be a dedicated replication role';
    END IF;
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'debezium') THEN
        CREATE ROLE debezium;
    END IF;
END $$;
ALTER ROLE debezium LOGIN REPLICATION PASSWORD :'debezium_password';

DO $$
BEGIN
    IF EXISTS (
        SELECT FROM accounts JOIN pg_roles ON rolname = login
        WHERE rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls
           OR EXISTS (SELECT FROM pg_auth_members WHERE member = pg_roles.oid)
    ) THEN
        RAISE EXCEPTION 'Service accounts must be dedicated unprivileged roles';
    END IF;
END $$;

SELECT format('CREATE ROLE %I', login)
FROM accounts WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = login)
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', login, secret) FROM accounts
\gexec
SELECT format('CREATE DATABASE %I', db_name)
FROM accounts WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = db_name)
\gexec
SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC, %I, %I, %I, %I',
              db_name, :'auth_user', :'order_user', :'portfolio_user', :'execution_user')
FROM accounts
\gexec
SELECT format('GRANT CONNECT, TEMPORARY ON DATABASE %I TO %I', db_name, login)
FROM accounts
\gexec

GRANT CONNECT ON DATABASE tradebrim_order, tradebrim_portfolio, tradebrim_execution TO debezium;

\connect tradebrim_auth
\set service_user :auth_user
\ir permissions.sql
\connect tradebrim_order
\set service_user :order_user
\ir permissions.sql
\ir debezium.sql
\connect tradebrim_portfolio
\set service_user :portfolio_user
\ir permissions.sql
\ir debezium.sql
\connect tradebrim_execution
\set service_user :execution_user
\ir permissions.sql
\ir debezium.sql
