-- Multi-tenant foundation: tenants are resolved from the website address, every shop row belongs to one
-- tenant, and PostgreSQL row-level security hides the rows of other tenants from the application role.

CREATE SCHEMA IF NOT EXISTS tenant;

CREATE TABLE tenant.tenant (
  id         uuid PRIMARY KEY,
  name       varchar(100) NOT NULL,
  public_url text NOT NULL,
  active     boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE tenant.tenant_domain (
  hostname   varchar(253) PRIMARY KEY,
  tenant_id  uuid NOT NULL REFERENCES tenant.tenant (id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX tenant_domain_tenant_idx ON tenant.tenant_domain (tenant_id);

INSERT INTO tenant.tenant (id, name, public_url)
VALUES ('00000000-0000-0000-0000-000000000001', 'HappyBag', 'http://localhost:3000');

INSERT INTO tenant.tenant_domain (hostname, tenant_id) VALUES
  ('localhost', '00000000-0000-0000-0000-000000000001'),
  ('127.0.0.1', '00000000-0000-0000-0000-000000000001'),
  ('::1', '00000000-0000-0000-0000-000000000001');

-- The application sets app.tenant_id on each connection it borrows. An unset value matches no tenant.
CREATE FUNCTION tenant.current_tenant_id() RETURNS uuid
LANGUAGE sql STABLE AS $$
  SELECT nullif(current_setting('app.tenant_id', true), '')::uuid
$$;

-- Host lookup happens before a tenant is known, so it runs with the owner's rights and returns only the
-- fields needed for routing.
CREATE FUNCTION tenant.resolve_host(p_host text) RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text, hostname varchar
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url, d.hostname
  FROM tenant.tenant_domain d
  JOIN tenant.tenant t ON t.id = d.tenant_id
  WHERE d.hostname = lower(p_host) AND t.active
$$;

CREATE FUNCTION tenant.find_tenant(p_id uuid) RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url
  FROM tenant.tenant t
  WHERE t.id = p_id AND t.active
$$;

CREATE FUNCTION tenant.active_tenants() RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url
  FROM tenant.tenant t
  WHERE t.active
  ORDER BY t.created_at, t.id
$$;

ALTER TABLE tenant.tenant ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON tenant.tenant
  USING (id = tenant.current_tenant_id()) WITH CHECK (id = tenant.current_tenant_id());

ALTER TABLE tenant.tenant_domain ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON tenant.tenant_domain
  USING (tenant_id = tenant.current_tenant_id()) WITH CHECK (tenant_id = tenant.current_tenant_id());

-- Add tenant_id to every shop-owned table and assign existing rows to the default tenant.
DO $$
DECLARE
  t text;
  tables text[] := ARRAY[
    'identity.app_user', 'identity.login_method', 'identity.user_history',
    'customer.account', 'customer.address',
    'catalogue.product', 'catalogue.product_option', 'catalogue.product_variant', 'catalogue.product_image',
    'inventory.stock_level', 'inventory.stock_reservation', 'inventory.stock_movement',
    'cart.cart_item',
    'orders.customer_order', 'orders.order_item', 'orders.order_history',
    'orders.return_case', 'orders.return_item', 'orders.return_history',
    'payments.payment', 'payments.payment_history', 'payments.provider_message',
    'payments.refund', 'payments.refund_history',
    'delivery.service_area', 'delivery.shipment', 'delivery.shipment_history',
    'notification.notification', 'notification.message_delivery', 'notification.stock_alert',
    'settings.setting', 'settings.setting_change'
  ];
BEGIN
  FOREACH t IN ARRAY tables LOOP
    EXECUTE format('ALTER TABLE %s ADD COLUMN tenant_id uuid', t);
    EXECUTE format('UPDATE %s SET tenant_id = %L WHERE tenant_id IS NULL', t,
        '00000000-0000-0000-0000-000000000001');
    EXECUTE format('ALTER TABLE %s ALTER COLUMN tenant_id SET DEFAULT tenant.current_tenant_id()', t);
    EXECUTE format('ALTER TABLE %s ALTER COLUMN tenant_id SET NOT NULL', t);
    EXECUTE format('ALTER TABLE %s ADD CONSTRAINT %s_tenant_fk FOREIGN KEY (tenant_id) REFERENCES tenant.tenant (id)',
        t, replace(t, '.', '_'));
    EXECUTE format('CREATE INDEX %s_tenant_idx ON %s (tenant_id)', replace(t, '.', '_'), t);
    EXECUTE format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', t);
    EXECUTE format('CREATE POLICY tenant_isolation ON %s USING (tenant_id = tenant.current_tenant_id())'
        || ' WITH CHECK (tenant_id = tenant.current_tenant_id())', t);
  END LOOP;
END
$$;

-- Natural keys that used to be global are unique within a tenant instead.
ALTER TABLE identity.login_method DROP CONSTRAINT login_method_provider_provider_subject_key;
ALTER TABLE identity.login_method ADD CONSTRAINT login_method_tenant_provider_subject_key
  UNIQUE (tenant_id, provider, provider_subject);

ALTER TABLE catalogue.product DROP CONSTRAINT product_slug_key;
ALTER TABLE catalogue.product ADD CONSTRAINT product_tenant_slug_key UNIQUE (tenant_id, slug);

ALTER TABLE catalogue.product_variant DROP CONSTRAINT product_variant_sku_key;
ALTER TABLE catalogue.product_variant ADD CONSTRAINT product_variant_tenant_sku_key UNIQUE (tenant_id, sku);

ALTER TABLE catalogue.product_image DROP CONSTRAINT product_image_storage_key_key;
ALTER TABLE catalogue.product_image ADD CONSTRAINT product_image_tenant_storage_key_key UNIQUE (tenant_id, storage_key);

ALTER TABLE inventory.stock_movement DROP CONSTRAINT stock_movement_request_id_key;
ALTER TABLE inventory.stock_movement ADD CONSTRAINT stock_movement_tenant_request_key UNIQUE (tenant_id, request_id);

ALTER TABLE orders.customer_order DROP CONSTRAINT customer_order_order_number_key;
ALTER TABLE orders.customer_order ADD CONSTRAINT customer_order_tenant_number_key UNIQUE (tenant_id, order_number);
ALTER TABLE orders.customer_order DROP CONSTRAINT customer_order_checkout_key_key;
ALTER TABLE orders.customer_order ADD CONSTRAINT customer_order_tenant_checkout_key_key UNIQUE (tenant_id, checkout_key);

ALTER TABLE payments.payment DROP CONSTRAINT payment_provider_provider_payment_ref_key;
ALTER TABLE payments.payment ADD CONSTRAINT payment_tenant_provider_ref_key
  UNIQUE (tenant_id, provider, provider_payment_ref);

ALTER TABLE payments.provider_message DROP CONSTRAINT provider_message_provider_provider_event_id_key;
ALTER TABLE payments.provider_message ADD CONSTRAINT provider_message_tenant_provider_event_key
  UNIQUE (tenant_id, provider, provider_event_id);

ALTER TABLE payments.refund DROP CONSTRAINT refund_request_key_key;
ALTER TABLE payments.refund ADD CONSTRAINT refund_tenant_request_key_key UNIQUE (tenant_id, request_key);

ALTER TABLE notification.notification DROP CONSTRAINT notification_event_key_key;
ALTER TABLE notification.notification ADD CONSTRAINT notification_tenant_event_key_key UNIQUE (tenant_id, event_key);

-- Settings keep a surrogate ID so the same key can exist for every tenant.
ALTER TABLE settings.setting DROP CONSTRAINT setting_pkey;
ALTER TABLE settings.setting ADD COLUMN id uuid;
UPDATE settings.setting SET id = gen_random_uuid();
ALTER TABLE settings.setting ALTER COLUMN id SET NOT NULL;
ALTER TABLE settings.setting ALTER COLUMN id SET DEFAULT gen_random_uuid();
ALTER TABLE settings.setting ADD CONSTRAINT setting_pkey PRIMARY KEY (id);
ALTER TABLE settings.setting ADD CONSTRAINT setting_tenant_key_key UNIQUE (tenant_id, key);

-- PIN codes are unique within a tenant, not across all shops.
ALTER TABLE delivery.service_area DROP CONSTRAINT service_area_pkey;
ALTER TABLE delivery.service_area ADD CONSTRAINT service_area_pkey PRIMARY KEY (tenant_id, pin_code);

-- Stored events belong to the tenant whose change caused them; listeners receive the tenant in the event and set
-- the context before touching tenant data. The framework table itself stays readable across tenants so the registry
-- can find events before their tenant is known.
ALTER TABLE event_publication ADD COLUMN tenant_id uuid;
UPDATE event_publication SET tenant_id = '00000000-0000-0000-0000-000000000001' WHERE tenant_id IS NULL;
ALTER TABLE event_publication ALTER COLUMN tenant_id SET DEFAULT tenant.current_tenant_id();
ALTER TABLE event_publication ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE event_publication ADD CONSTRAINT event_publication_tenant_fk FOREIGN KEY (tenant_id) REFERENCES tenant.tenant (id);
CREATE INDEX event_publication_tenant_idx ON event_publication (tenant_id);

-- Simulator tables may already exist in a database that used the simulator before this migration.
DO $$
BEGIN
  IF to_regclass('payments.simulator_payment') IS NOT NULL THEN
    ALTER TABLE payments.simulator_payment ADD COLUMN IF NOT EXISTS tenant_id uuid;
    UPDATE payments.simulator_payment SET tenant_id = '00000000-0000-0000-0000-000000000001'
      WHERE tenant_id IS NULL;
    ALTER TABLE payments.simulator_payment ALTER COLUMN tenant_id SET DEFAULT tenant.current_tenant_id();
    ALTER TABLE payments.simulator_payment ALTER COLUMN tenant_id SET NOT NULL;
    ALTER TABLE payments.simulator_payment DROP CONSTRAINT IF EXISTS simulator_payment_pkey;
    ALTER TABLE payments.simulator_payment ADD PRIMARY KEY (tenant_id, ref);
    ALTER TABLE payments.simulator_payment ADD CONSTRAINT simulator_payment_tenant_fk
      FOREIGN KEY (tenant_id) REFERENCES tenant.tenant (id);
    ALTER TABLE payments.simulator_payment ENABLE ROW LEVEL SECURITY;
    DROP POLICY IF EXISTS tenant_isolation ON payments.simulator_payment;
    CREATE POLICY tenant_isolation ON payments.simulator_payment
      USING (tenant_id = tenant.current_tenant_id()) WITH CHECK (tenant_id = tenant.current_tenant_id());
  END IF;
  IF to_regclass('payments.simulator_refund') IS NOT NULL THEN
    ALTER TABLE payments.simulator_refund ADD COLUMN IF NOT EXISTS tenant_id uuid;
    UPDATE payments.simulator_refund SET tenant_id = '00000000-0000-0000-0000-000000000001'
      WHERE tenant_id IS NULL;
    ALTER TABLE payments.simulator_refund ALTER COLUMN tenant_id SET DEFAULT tenant.current_tenant_id();
    ALTER TABLE payments.simulator_refund ALTER COLUMN tenant_id SET NOT NULL;
    ALTER TABLE payments.simulator_refund DROP CONSTRAINT IF EXISTS simulator_refund_pkey;
    ALTER TABLE payments.simulator_refund ADD PRIMARY KEY (tenant_id, ref);
    ALTER TABLE payments.simulator_refund ADD CONSTRAINT simulator_refund_tenant_fk
      FOREIGN KEY (tenant_id) REFERENCES tenant.tenant (id);
    ALTER TABLE payments.simulator_refund ENABLE ROW LEVEL SECURITY;
    DROP POLICY IF EXISTS tenant_isolation ON payments.simulator_refund;
    CREATE POLICY tenant_isolation ON payments.simulator_refund
      USING (tenant_id = tenant.current_tenant_id()) WITH CHECK (tenant_id = tenant.current_tenant_id());
  END IF;
END
$$;
