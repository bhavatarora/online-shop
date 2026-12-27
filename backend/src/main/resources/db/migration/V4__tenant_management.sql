-- Platform administrators provision and manage shops without relying on the request's tenant context.
-- These functions run as the owner so they can see and change every tenant; the application only exposes
-- them through the platform-admin-only API.

CREATE FUNCTION tenant.admin_tenants() RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text, active boolean, admin_emails text,
  admin_notify_email varchar, created_at timestamptz, updated_at timestamptz
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url, t.active, t.admin_emails, t.admin_notify_email,
         t.created_at, t.updated_at
  FROM tenant.tenant t
  ORDER BY t.created_at, t.id
$$;

CREATE FUNCTION tenant.admin_domains() RETURNS TABLE (tenant_id uuid, hostname varchar)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT d.tenant_id, d.hostname
  FROM tenant.tenant_domain d
  ORDER BY d.hostname
$$;

CREATE FUNCTION tenant.admin_create_tenant(
  p_id uuid, p_name varchar, p_public_url text, p_admin_emails text, p_admin_notify_email varchar,
  p_domains text
) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
BEGIN
  INSERT INTO tenant.tenant (id, name, public_url, admin_emails, admin_notify_email)
  VALUES (p_id, p_name, p_public_url, coalesce(p_admin_emails, ''), p_admin_notify_email);
  INSERT INTO tenant.tenant_domain (hostname, tenant_id)
  SELECT d, p_id FROM unnest(string_to_array(p_domains, ',')) AS d;
  -- The shop name setting is per tenant; other settings fall back to their code defaults.
  INSERT INTO settings.setting (tenant_id, key, value)
  VALUES (p_id, 'notification.shop-name', p_name);
END
$$;

CREATE FUNCTION tenant.admin_update_tenant(
  p_id uuid, p_name varchar, p_public_url text, p_active boolean, p_admin_emails text,
  p_admin_notify_email varchar, p_domains text
) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
DECLARE
  old_name varchar;
BEGIN
  SELECT name INTO old_name FROM tenant.tenant WHERE id = p_id FOR UPDATE;
  IF NOT FOUND THEN
    RETURN false;
  END IF;
  UPDATE tenant.tenant
  SET name = p_name, public_url = p_public_url, active = p_active,
      admin_emails = coalesce(p_admin_emails, ''), admin_notify_email = p_admin_notify_email,
      updated_at = now()
  WHERE id = p_id;
  -- Keep the shop's display name in step unless the tenant's own admin has customised it.
  UPDATE settings.setting
  SET value = p_name, updated_at = now()
  WHERE tenant_id = p_id AND key = 'notification.shop-name' AND value = old_name;
  DELETE FROM tenant.tenant_domain WHERE tenant_id = p_id;
  INSERT INTO tenant.tenant_domain (hostname, tenant_id)
  SELECT d, p_id FROM unnest(string_to_array(p_domains, ',')) AS d;
  RETURN true;
END
$$;
