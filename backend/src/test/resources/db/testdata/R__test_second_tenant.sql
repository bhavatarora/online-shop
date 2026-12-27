INSERT INTO tenant.tenant (id, name, public_url, admin_emails, admin_notify_email)
VALUES ('00000000-0000-0000-0000-000000000002', 'Second Store', 'http://second.test:3000',
        'second-admin@example.com', 'second-owner@example.com');

INSERT INTO tenant.tenant_domain (hostname, tenant_id)
VALUES ('second.test', '00000000-0000-0000-0000-000000000002');

INSERT INTO settings.setting (id, tenant_id, key, value)
VALUES (gen_random_uuid(), '00000000-0000-0000-0000-000000000002', 'notification.shop-name', 'Second Store');
