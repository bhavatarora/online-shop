-- Each shop can choose its own admins and where new-order emails go. Empty values use the deployment defaults.

ALTER TABLE tenant.tenant ADD COLUMN admin_emails text NOT NULL DEFAULT '';
ALTER TABLE tenant.tenant ADD COLUMN admin_notify_email varchar(254);

DROP FUNCTION tenant.resolve_host(text);
CREATE FUNCTION tenant.resolve_host(p_host text) RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text, hostname varchar, admin_emails text, admin_notify_email varchar
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url, d.hostname, t.admin_emails, t.admin_notify_email
  FROM tenant.tenant_domain d
  JOIN tenant.tenant t ON t.id = d.tenant_id
  WHERE d.hostname = lower(p_host) AND t.active
$$;

DROP FUNCTION tenant.find_tenant(uuid);
CREATE FUNCTION tenant.find_tenant(p_id uuid) RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text, admin_emails text, admin_notify_email varchar
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url, t.admin_emails, t.admin_notify_email
  FROM tenant.tenant t
  WHERE t.id = p_id AND t.active
$$;

DROP FUNCTION tenant.active_tenants();
CREATE FUNCTION tenant.active_tenants() RETURNS TABLE (
  tenant_id uuid, tenant_name varchar, public_url text, admin_emails text, admin_notify_email varchar
)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = pg_catalog, tenant AS $$
  SELECT t.id, t.name, t.public_url, t.admin_emails, t.admin_notify_email
  FROM tenant.tenant t
  WHERE t.active
  ORDER BY t.created_at, t.id
$$;
