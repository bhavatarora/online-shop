-- Runs after every Flyway migration (Flyway SQL callback), as shop_owner.
-- LLD section 7: shop_app can only read and change rows; it cannot create, alter or drop anything.
-- Re-granting every time covers tables added by later migrations.

DO $$
DECLARE
  s text;
BEGIN
  FOREACH s IN ARRAY ARRAY['public', 'identity', 'customer', 'catalogue', 'inventory', 'cart', 'orders',
                           'payments', 'delivery', 'notification', 'settings']
  LOOP
    EXECUTE format('REVOKE CREATE ON SCHEMA %I FROM PUBLIC', s);
    EXECUTE format('GRANT USAGE ON SCHEMA %I TO ${appUser}', s);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA %I TO ${appUser}', s);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA %I TO ${appUser}', s);
  END LOOP;
END
$$;

-- Flyway's own history table stays read-only for the application.
REVOKE INSERT, UPDATE, DELETE ON public.flyway_schema_history FROM ${appUser};
