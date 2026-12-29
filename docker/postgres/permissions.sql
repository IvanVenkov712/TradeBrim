GRANT USAGE, CREATE ON SCHEMA public TO :"service_user";

-- Liquibase needs ownership to alter objects created by the original admin.
SELECT format('ALTER %s %s OWNER TO %I',
              CASE relkind WHEN 'S' THEN 'SEQUENCE' ELSE 'TABLE' END,
              oid::regclass, :'service_user')
FROM pg_class
WHERE relnamespace = 'public'::regnamespace
  AND relkind IN ('r', 'p', 'S')
  AND relowner = current_user::regrole
ORDER BY relkind = 'S'
\gexec
