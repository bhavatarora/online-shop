-- LLD section 4: notification and settings.

-- notification ---------------------------------------------------------------------------------------------

-- account_id exists only for CUSTOMER notifications. The order foreign key applies when both
-- order_id and account_id exist (MATCH SIMPLE skips rows with a NULL).
CREATE TABLE notification.notification (
  id         uuid PRIMARY KEY,
  audience   notification.notification_audience NOT NULL,
  account_id uuid REFERENCES customer.account,
  order_id   uuid,
  type       notification.notification_type NOT NULL,
  title      varchar(100) NOT NULL,
  body       varchar(500) NOT NULL,
  link       varchar(200) NOT NULL,
  event_key  varchar(100) NOT NULL UNIQUE,
  read_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CHECK ((audience = 'CUSTOMER') = (account_id IS NOT NULL)),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id)
);
CREATE INDEX notification_account_idx ON notification.notification (account_id, id DESC);
CREATE INDEX notification_admin_idx ON notification.notification (id DESC) WHERE audience = 'ADMIN';

CREATE TABLE notification.message_delivery (
  id              uuid PRIMARY KEY,
  notification_id uuid NOT NULL REFERENCES notification.notification,
  channel         notification.message_channel NOT NULL,
  recipient       varchar(254) NOT NULL,
  content         text NOT NULL,
  status          notification.message_status NOT NULL,
  attempts        smallint NOT NULL DEFAULT 0,
  next_attempt_at timestamptz,
  last_error      varchar(300),
  sent_at         timestamptz,
  created_at      timestamptz NOT NULL DEFAULT now(),
  updated_at      timestamptz NOT NULL DEFAULT now(),
  UNIQUE (notification_id, channel)
);
CREATE INDEX message_delivery_due_idx ON notification.message_delivery (next_attempt_at) WHERE status = 'PENDING';

CREATE TABLE notification.stock_alert (
  id          uuid PRIMARY KEY,
  account_id  uuid NOT NULL REFERENCES customer.account,
  variant_id  uuid NOT NULL REFERENCES catalogue.product_variant,
  status      notification.stock_alert_status NOT NULL,
  check_after timestamptz,
  expires_at  timestamptz NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX stock_alert_one_waiting_idx ON notification.stock_alert (account_id, variant_id) WHERE status = 'WAITING';
CREATE INDEX stock_alert_variant_idx ON notification.stock_alert (variant_id) WHERE status = 'WAITING';

-- settings -------------------------------------------------------------------------------------------------

CREATE TABLE settings.setting (
  key        varchar(60) PRIMARY KEY,
  value      text NOT NULL,
  updated_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

-- PIN code changes use the key delivery.pin.<code>.
CREATE TABLE settings.setting_change (
  id         uuid PRIMARY KEY,
  key        varchar(60) NOT NULL,
  old_value  text,
  new_value  text,
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX setting_change_key_idx ON settings.setting_change (key, id);
