-- Runs after every Flyway migration (Flyway SQL callback), as shop_owner.
-- shop_app can only read and change rows; it cannot create, alter or drop anything.
-- Re-granting every time covers tables added by later migrations.

DO $$
DECLARE
  s text;
BEGIN
  FOREACH s IN ARRAY ARRAY['public', 'tenant', 'identity', 'customer', 'catalogue', 'inventory', 'cart', 'orders',
                           'payments', 'delivery', 'notification', 'settings']
  LOOP
    EXECUTE format('REVOKE CREATE ON SCHEMA %I FROM PUBLIC', s);
    EXECUTE format('GRANT USAGE ON SCHEMA %I TO ${appUser}', s);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA %I TO ${appUser}', s);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA %I TO ${appUser}', s);
  END LOOP;
END
$$;

-- Host resolution and background jobs run before a tenant is known and use the owner's rights inside the functions.
GRANT EXECUTE ON FUNCTION tenant.resolve_host(text) TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.find_tenant(uuid) TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.active_tenants() TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.admin_tenants() TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.admin_domains() TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.admin_create_tenant(uuid, varchar, text, text, varchar, text) TO ${appUser};
GRANT EXECUTE ON FUNCTION tenant.admin_update_tenant(uuid, varchar, text, boolean, text, varchar, text) TO ${appUser};

-- Flyway's own history table stays read-only for the application.
REVOKE INSERT, UPDATE, DELETE ON public.flyway_schema_history FROM ${appUser};
