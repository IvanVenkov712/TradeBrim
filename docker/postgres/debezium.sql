GRANT USAGE ON SCHEMA public TO debezium;

-- Liquibase may create the outbox after postgres-init has finished.
BEGIN;
CREATE SCHEMA IF NOT EXISTS cdc_admin AUTHORIZATION CURRENT_USER;
REVOKE ALL ON SCHEMA cdc_admin FROM PUBLIC;

CREATE OR REPLACE FUNCTION cdc_admin.configure_outbox() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
DECLARE
    publication_name text := substr(current_database(), length('tradebrim_') + 1) || '_outbox_pub';
BEGIN
    IF to_regclass('public.outbox') IS NULL THEN
        RETURN;
    END IF;
    GRANT SELECT ON TABLE public.outbox TO debezium;
    IF NOT EXISTS (SELECT FROM pg_publication WHERE pubname = publication_name) THEN
        EXECUTE format('CREATE PUBLICATION %I FOR TABLE public.outbox', publication_name);
    ELSIF NOT EXISTS (
        SELECT FROM pg_publication_tables
        WHERE pubname = publication_name AND schemaname = 'public' AND tablename = 'outbox'
    ) THEN
        EXECUTE format('ALTER PUBLICATION %I ADD TABLE public.outbox', publication_name);
    END IF;
END $$;
REVOKE ALL ON FUNCTION cdc_admin.configure_outbox() FROM PUBLIC;

CREATE OR REPLACE FUNCTION cdc_admin.on_table_created() RETURNS event_trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
BEGIN
    IF EXISTS (SELECT FROM pg_event_trigger_ddl_commands()
               WHERE classid = 'pg_class'::regclass AND objid = to_regclass('public.outbox')) THEN
        PERFORM cdc_admin.configure_outbox();
    END IF;
END $$;
DROP EVENT TRIGGER IF EXISTS tradebrim_outbox_created;
CREATE EVENT TRIGGER tradebrim_outbox_created ON ddl_command_end
    WHEN TAG IN ('CREATE TABLE', 'CREATE TABLE AS')
    EXECUTE FUNCTION cdc_admin.on_table_created();

SELECT cdc_admin.configure_outbox();
COMMIT;
