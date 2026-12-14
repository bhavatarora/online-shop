-- The shop's database, first version. Later changes go into new scripts (V2, V3, ...); a script that has
-- run on a database is never edited, because Flyway checks it.

-- ============================================================================================================
-- Schemas: one per module, named as its Java package. Schemas and enums first, then tables.
-- Runs as shop_owner, which owns everything; shop_app gets its rights in afterMigrate.sql.

CREATE SCHEMA IF NOT EXISTS identity;
CREATE SCHEMA IF NOT EXISTS customer;
CREATE SCHEMA IF NOT EXISTS catalogue;
CREATE SCHEMA IF NOT EXISTS inventory;
CREATE SCHEMA IF NOT EXISTS cart;
CREATE SCHEMA IF NOT EXISTS orders;
CREATE SCHEMA IF NOT EXISTS payments;
CREATE SCHEMA IF NOT EXISTS delivery;
CREATE SCHEMA IF NOT EXISTS notification;
CREATE SCHEMA IF NOT EXISTS settings;

-- Product search uses trigram indexes.
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

-- Enums, each in the schema of the module that owns it.

CREATE TYPE identity.user_role AS ENUM ('CUSTOMER', 'ADMIN');
CREATE TYPE identity.user_status AS ENUM ('ACTIVE', 'BLOCKED', 'DELETED');
CREATE TYPE identity.login_provider AS ENUM ('GOOGLE');
CREATE TYPE identity.user_action AS ENUM ('BLOCKED', 'UNBLOCKED', 'ROLE_CHANGED', 'DELETED');

CREATE TYPE customer.account_source AS ENUM ('WEBSITE', 'ADMIN');
CREATE TYPE customer.indian_state AS ENUM (
  'ANDHRA_PRADESH', 'ARUNACHAL_PRADESH', 'ASSAM', 'BIHAR', 'CHHATTISGARH', 'GOA', 'GUJARAT', 'HARYANA',
  'HIMACHAL_PRADESH', 'JHARKHAND', 'KARNATAKA', 'KERALA', 'MADHYA_PRADESH', 'MAHARASHTRA', 'MANIPUR',
  'MEGHALAYA', 'MIZORAM', 'NAGALAND', 'ODISHA', 'PUNJAB', 'RAJASTHAN', 'SIKKIM', 'TAMIL_NADU', 'TELANGANA',
  'TRIPURA', 'UTTAR_PRADESH', 'UTTARAKHAND', 'WEST_BENGAL',
  'ANDAMAN_AND_NICOBAR_ISLANDS', 'CHANDIGARH', 'DADRA_AND_NAGAR_HAVELI_AND_DAMAN_AND_DIU', 'DELHI',
  'JAMMU_AND_KASHMIR', 'LADAKH', 'LAKSHADWEEP', 'PUDUCHERRY'
);

CREATE TYPE catalogue.product_status AS ENUM ('DRAFT', 'PUBLISHED', 'ARCHIVED');
CREATE TYPE catalogue.option_kind AS ENUM ('SIZE', 'COLOUR');

CREATE TYPE inventory.reservation_status AS ENUM ('HELD', 'CONFIRMED', 'PACKED', 'RELEASED');
CREATE TYPE inventory.movement_type AS ENUM ('RECEIVED', 'DAMAGED', 'COUNTED', 'PACKED', 'RETURNED');

CREATE TYPE orders.order_source AS ENUM ('WEBSITE', 'WHATSAPP', 'PHONE', 'OTHER');
CREATE TYPE orders.order_status AS ENUM (
  'AWAITING_PAYMENT', 'AWAITING_CONFIRMATION', 'CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED', 'NOT_DELIVERED',
  'CANCELLED'
);
CREATE TYPE orders.cancel_reason AS ENUM ('EXPIRED', 'BY_CUSTOMER', 'BY_ADMIN', 'REPLACED');
CREATE TYPE orders.actor_type AS ENUM ('CUSTOMER', 'ADMIN', 'SYSTEM');
CREATE TYPE orders.return_status AS ENUM ('RECORDED', 'APPROVED', 'RECEIVED', 'ACCEPTED', 'REJECTED');
CREATE TYPE orders.return_reason AS ENUM ('DEFECTIVE', 'DAMAGED', 'WRONG_ITEM');

CREATE TYPE payments.payment_method AS ENUM ('ONLINE', 'COD', 'DIRECT');
CREATE TYPE payments.payment_status AS ENUM ('PENDING', 'PAID', 'NOT_COMPLETED', 'COLLECTED', 'RECEIVED', 'NOT_COLLECTED');
CREATE TYPE payments.payment_provider AS ENUM ('SIMULATOR');
CREATE TYPE payments.provider_event AS ENUM ('PAYMENT_SUCCEEDED', 'PAYMENT_FAILED', 'REFUND_SENT', 'REFUND_FAILED', 'OTHER');
CREATE TYPE payments.refund_reason AS ENUM ('CANCELLED', 'LATE_PAYMENT', 'DUPLICATE_PAYMENT', 'RETURN', 'FAILED_DELIVERY');
CREATE TYPE payments.refund_method AS ENUM ('PROVIDER', 'MANUAL');
CREATE TYPE payments.refund_status AS ENUM ('REQUESTED', 'PROCESSING', 'SENT', 'FAILED');

CREATE TYPE delivery.shipment_status AS ENUM ('BOOKED', 'PICKED_UP', 'ATTEMPT_FAILED', 'DELIVERED', 'RETURNED', 'LOST', 'CANCELLED');
CREATE TYPE delivery.update_source AS ENUM ('ADMIN');

CREATE TYPE notification.notification_audience AS ENUM ('CUSTOMER', 'ADMIN');
CREATE TYPE notification.notification_type AS ENUM (
  'ORDER_PLACED', 'ORDER_CONFIRMED', 'ORDER_SHIPPED', 'ORDER_DELIVERED', 'ORDER_CANCELLED', 'REFUND_SENT',
  'BACK_IN_STOCK', 'NEW_ORDER'
);
CREATE TYPE notification.message_channel AS ENUM ('EMAIL');
CREATE TYPE notification.message_status AS ENUM ('PENDING', 'SENT', 'FAILED');
CREATE TYPE notification.stock_alert_status AS ENUM ('WAITING', 'SENT', 'CANCELLED', 'EXPIRED');

-- ============================================================================================================
-- Tables. Every table has created_at, and updated_at where rows change. IDs are UUID version 7, made by
-- the application. History tables only receive new rows; an empty actor_id means the system.

CREATE TABLE customer.account (
  id            uuid PRIMARY KEY,
  name          varchar(100),
  contact_email varchar(254),
  phone         varchar(15),
  source        customer.account_source NOT NULL,
  created_by    uuid,
  deleted_at    timestamptz,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX account_phone_idx ON customer.account (phone);
CREATE INDEX account_email_idx ON customer.account (lower(contact_email));

CREATE TABLE customer.address (
  id             uuid PRIMARY KEY,
  account_id     uuid NOT NULL REFERENCES customer.account,
  recipient_name varchar(100) NOT NULL,
  phone          varchar(15) NOT NULL,
  line1          varchar(150) NOT NULL,
  line2          varchar(150),
  landmark       varchar(100),
  city           varchar(80) NOT NULL,
  state          customer.indian_state NOT NULL,
  pin_code       char(6) NOT NULL,
  is_default     boolean NOT NULL,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX address_account_idx ON customer.address (account_id);
CREATE UNIQUE INDEX address_one_default_idx ON customer.address (account_id) WHERE is_default;

-- identity -------------------------------------------------------------------------------------------------

CREATE TABLE identity.app_user (
  id            uuid PRIMARY KEY,
  account_id    uuid NOT NULL REFERENCES customer.account,
  role          identity.user_role NOT NULL,
  status        identity.user_status NOT NULL,
  last_login_at timestamptz,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX app_user_account_idx ON identity.app_user (account_id);

CREATE TABLE identity.login_method (
  id               uuid PRIMARY KEY,
  user_id          uuid NOT NULL REFERENCES identity.app_user,
  provider         identity.login_provider NOT NULL,
  provider_subject varchar(255) NOT NULL,
  email            varchar(254) NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, provider_subject)
);

CREATE TABLE identity.user_history (
  id         uuid PRIMARY KEY,
  user_id    uuid NOT NULL REFERENCES identity.app_user,
  action     identity.user_action NOT NULL,
  reason     varchar(200),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX user_history_user_idx ON identity.user_history (user_id, id);

-- ============================================================================================================
CREATE TABLE catalogue.product (
  id                   uuid PRIMARY KEY,
  name                 varchar(150) NOT NULL,
  slug                 varchar(180) NOT NULL UNIQUE,
  description          text NOT NULL,
  keywords             varchar(300) NOT NULL,
  search_text          text NOT NULL,
  mrp_paise            bigint NOT NULL CHECK (mrp_paise BETWEEN 100 AND 100000000),
  discount_percent     smallint NOT NULL CHECK (discount_percent BETWEEN 0 AND 90),
  price_paise          bigint NOT NULL,
  country_of_origin    varchar(60),
  manufacturer_details varchar(300),
  net_quantity         varchar(60),
  status               catalogue.product_status NOT NULL,
  featured_rank        smallint,
  first_published_at   timestamptz,
  version              integer NOT NULL DEFAULT 0,
  updated_by           uuid NOT NULL,
  created_at           timestamptz NOT NULL DEFAULT now(),
  updated_at           timestamptz NOT NULL DEFAULT now(),
  CHECK (price_paise BETWEEN 100 AND mrp_paise)
);
CREATE INDEX product_newest_idx ON catalogue.product (first_published_at DESC, id DESC) WHERE status = 'PUBLISHED';
CREATE INDEX product_price_idx ON catalogue.product (price_paise, id) WHERE status = 'PUBLISHED';
CREATE INDEX product_featured_idx ON catalogue.product (featured_rank, id) WHERE status = 'PUBLISHED';
CREATE INDEX product_search_idx ON catalogue.product USING gin (search_text public.gin_trgm_ops);
CREATE INDEX product_status_idx ON catalogue.product (status, updated_at DESC);

CREATE TABLE catalogue.product_option (
  id         uuid PRIMARY KEY,
  product_id uuid NOT NULL REFERENCES catalogue.product,
  kind       catalogue.option_kind NOT NULL,
  value      varchar(40) NOT NULL,
  sort_order smallint NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (product_id, id)
);
CREATE UNIQUE INDEX product_option_value_idx ON catalogue.product_option (product_id, kind, lower(value));

CREATE TABLE catalogue.product_variant (
  id         uuid PRIMARY KEY,
  product_id uuid NOT NULL REFERENCES catalogue.product,
  size_id    uuid,
  colour_id  uuid,
  sku        varchar(40) UNIQUE,
  active     boolean NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (product_id, size_id) REFERENCES catalogue.product_option (product_id, id),
  FOREIGN KEY (product_id, colour_id) REFERENCES catalogue.product_option (product_id, id),
  UNIQUE NULLS NOT DISTINCT (product_id, size_id, colour_id)
);

CREATE TABLE catalogue.product_image (
  id          uuid PRIMARY KEY,
  product_id  uuid NOT NULL REFERENCES catalogue.product,
  colour_id   uuid,
  storage_key varchar(200) NOT NULL UNIQUE,
  alt_text    varchar(150) NOT NULL,
  width       integer NOT NULL,
  height      integer NOT NULL,
  sort_order  smallint NOT NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (product_id, colour_id) REFERENCES catalogue.product_option (product_id, id)
);
CREATE INDEX product_image_order_idx ON catalogue.product_image (product_id, sort_order);

-- inventory ------------------------------------------------------------------------------------------------

CREATE TABLE inventory.stock_level (
  variant_id uuid PRIMARY KEY REFERENCES catalogue.product_variant,
  on_hand    integer NOT NULL CHECK (on_hand >= 0),
  reserved   integer NOT NULL CHECK (reserved >= 0),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE inventory.stock_reservation (
  reservation_id    uuid NOT NULL,
  variant_id        uuid NOT NULL REFERENCES inventory.stock_level,
  reference_id      uuid NOT NULL,
  replaceable_by    uuid,
  quantity          integer NOT NULL CHECK (quantity > 0),
  returned_quantity integer NOT NULL DEFAULT 0,
  status            inventory.reservation_status NOT NULL,
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (reservation_id, variant_id),
  CHECK (returned_quantity BETWEEN 0 AND quantity),
  CHECK (returned_quantity = 0 OR status = 'PACKED')
);
CREATE INDEX stock_reservation_active_idx ON inventory.stock_reservation (variant_id) WHERE status IN ('HELD', 'CONFIRMED');
CREATE INDEX stock_reservation_replaceable_idx ON inventory.stock_reservation (replaceable_by) WHERE status = 'HELD';

CREATE TABLE inventory.stock_movement (
  id            uuid PRIMARY KEY,
  variant_id    uuid NOT NULL REFERENCES inventory.stock_level,
  type          inventory.movement_type NOT NULL,
  change        integer NOT NULL,
  on_hand_after integer NOT NULL CHECK (on_hand_after >= 0),
  reference_id  uuid,
  note          varchar(200),
  request_id    uuid UNIQUE,
  actor_id      uuid,
  created_at    timestamptz NOT NULL DEFAULT now(),
  CHECK (change <> 0 OR type = 'COUNTED')
);
CREATE INDEX stock_movement_variant_idx ON inventory.stock_movement (variant_id, id);

-- cart -----------------------------------------------------------------------------------------------------

CREATE TABLE cart.cart_item (
  account_id uuid NOT NULL REFERENCES customer.account,
  variant_id uuid NOT NULL REFERENCES catalogue.product_variant,
  quantity   integer NOT NULL CHECK (quantity BETWEEN 1 AND 10),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (account_id, variant_id)
);

-- ============================================================================================================
-- "(order_id, account_id)" foreign keys point to customer_order (id, account_id), so a record cannot
-- belong to a different customer from its order.

CREATE TABLE orders.customer_order (
  id                    uuid PRIMARY KEY,
  order_number          varchar(20) NOT NULL UNIQUE,
  account_id            uuid NOT NULL REFERENCES customer.account,
  source                orders.order_source NOT NULL,
  status                orders.order_status NOT NULL,
  payment_method        payments.payment_method NOT NULL,
  items_total_paise     bigint NOT NULL CHECK (items_total_paise >= 0),
  discount_paise        bigint NOT NULL DEFAULT 0 CHECK (discount_paise >= 0),
  delivery_charge_paise bigint NOT NULL CHECK (delivery_charge_paise >= 0),
  total_paise           bigint NOT NULL CHECK (total_paise >= 0),
  discount_reason       varchar(200),
  ship_name             varchar(100) NOT NULL,
  ship_phone            varchar(15) NOT NULL,
  ship_line1            varchar(150) NOT NULL,
  ship_line2            varchar(150),
  ship_landmark         varchar(100),
  ship_city             varchar(80) NOT NULL,
  ship_state            customer.indian_state NOT NULL,
  ship_pin_code         char(6) NOT NULL,
  returns_accepted      boolean NOT NULL,
  return_days           smallint NOT NULL,
  return_reasons        orders.return_reason[] NOT NULL,
  return_policy_text    text NOT NULL,
  reservation_id        uuid NOT NULL,
  payment_id            uuid,
  restocked             boolean NOT NULL DEFAULT false,
  expires_at            timestamptz,
  cancel_reason         orders.cancel_reason,
  delivered_on          date,
  not_delivered_at      timestamptz,
  campaign_source       varchar(100),
  checkout_key          uuid NOT NULL UNIQUE,
  created_by            uuid,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, account_id),
  CHECK (total_paise = items_total_paise - discount_paise + delivery_charge_paise)
);
CREATE UNIQUE INDEX customer_order_one_unpaid_idx ON orders.customer_order (account_id) WHERE status = 'AWAITING_PAYMENT';
CREATE INDEX customer_order_account_idx ON orders.customer_order (account_id, id DESC);
CREATE INDEX customer_order_status_idx ON orders.customer_order (status, id DESC);
CREATE INDEX customer_order_expiry_idx ON orders.customer_order (expires_at)
  WHERE status IN ('AWAITING_PAYMENT', 'AWAITING_CONFIRMATION');

CREATE TABLE orders.order_item (
  id               uuid PRIMARY KEY,
  order_id         uuid NOT NULL,
  account_id       uuid NOT NULL,
  variant_id       uuid NOT NULL REFERENCES catalogue.product_variant,
  product_name     varchar(150) NOT NULL,
  size             varchar(40),
  colour           varchar(40),
  sku              varchar(40),
  mrp_paise        bigint NOT NULL,
  unit_price_paise bigint NOT NULL,
  quantity         integer NOT NULL CHECK (quantity BETWEEN 1 AND 1000),
  created_at       timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  UNIQUE (order_id, variant_id),
  UNIQUE (id, order_id)
);

-- A note without a status change repeats the status.
CREATE TABLE orders.order_history (
  id         uuid PRIMARY KEY,
  order_id   uuid NOT NULL REFERENCES orders.customer_order,
  old_status orders.order_status,
  new_status orders.order_status NOT NULL,
  note       varchar(500),
  actor_type orders.actor_type NOT NULL,
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX order_history_order_idx ON orders.order_history (order_id, id);

CREATE TABLE orders.return_case (
  id               uuid PRIMARY KEY,
  order_id         uuid NOT NULL,
  account_id       uuid NOT NULL,
  status           orders.return_status NOT NULL,
  reason           orders.return_reason NOT NULL,
  description      varchar(500),
  reported_on      date NOT NULL,
  rejection_reason varchar(300),
  created_by       uuid NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  UNIQUE (id, order_id)
);
CREATE INDEX return_case_order_idx ON orders.return_case (order_id);

-- Both foreign keys include order_id, so the return and the item are always of the same order.
CREATE TABLE orders.return_item (
  return_id     uuid NOT NULL,
  order_item_id uuid NOT NULL,
  order_id      uuid NOT NULL,
  quantity      integer NOT NULL CHECK (quantity > 0),
  created_at    timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (return_id, order_item_id),
  FOREIGN KEY (return_id, order_id) REFERENCES orders.return_case (id, order_id),
  FOREIGN KEY (order_item_id, order_id) REFERENCES orders.order_item (id, order_id)
);

CREATE TABLE orders.return_history (
  id         uuid PRIMARY KEY,
  return_id  uuid NOT NULL REFERENCES orders.return_case,
  old_status orders.return_status,
  new_status orders.return_status NOT NULL,
  note       varchar(500),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX return_history_return_idx ON orders.return_history (return_id, id);

-- ============================================================================================================
CREATE TABLE payments.payment (
  id                   uuid PRIMARY KEY,
  order_id             uuid NOT NULL,
  account_id           uuid NOT NULL,
  order_number         varchar(20) NOT NULL,
  method               payments.payment_method NOT NULL,
  status               payments.payment_status NOT NULL,
  amount_paise         bigint NOT NULL CHECK (amount_paise > 0),
  refunded_paise       bigint NOT NULL DEFAULT 0,
  provider             payments.payment_provider,
  provider_order_ref   varchar(100),
  provider_payment_ref varchar(100),
  checkout_url         text,
  reference            varchar(100),
  paid_at              timestamptz,
  received_at          timestamptz,
  created_at           timestamptz NOT NULL DEFAULT now(),
  updated_at           timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  CHECK (refunded_paise BETWEEN 0 AND amount_paise),
  CHECK ((method = 'ONLINE' AND status IN ('PENDING', 'PAID', 'NOT_COMPLETED'))
      OR (method = 'DIRECT' AND status = 'PAID')
      OR (method = 'COD' AND status IN ('PENDING', 'COLLECTED', 'RECEIVED', 'NOT_COLLECTED'))),
  UNIQUE (id, order_id, account_id),
  UNIQUE (provider, provider_payment_ref)
);
CREATE UNIQUE INDEX payment_one_offline_idx ON payments.payment (order_id) WHERE method <> 'ONLINE';
CREATE UNIQUE INDEX payment_one_pending_online_idx ON payments.payment (order_id) WHERE method = 'ONLINE' AND status = 'PENDING';
CREATE INDEX payment_order_idx ON payments.payment (order_id);

CREATE TABLE payments.payment_history (
  id         uuid PRIMARY KEY,
  payment_id uuid NOT NULL REFERENCES payments.payment,
  old_status payments.payment_status,
  new_status payments.payment_status NOT NULL,
  note       varchar(200),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX payment_history_payment_idx ON payments.payment_history (payment_id, id);

-- payload holds only the fields the shop uses.
CREATE TABLE payments.provider_message (
  id                uuid PRIMARY KEY,
  provider          payments.payment_provider NOT NULL,
  provider_event_id varchar(100) NOT NULL,
  payment_id        uuid REFERENCES payments.payment,
  event_type        payments.provider_event NOT NULL,
  payload           jsonb NOT NULL,
  processed_at      timestamptz,
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, provider_event_id)
);

CREATE TABLE payments.refund (
  id                  uuid PRIMARY KEY,
  payment_id          uuid NOT NULL,
  order_id            uuid NOT NULL,
  account_id          uuid NOT NULL,
  amount_paise        bigint NOT NULL CHECK (amount_paise > 0),
  reason              payments.refund_reason NOT NULL,
  method              payments.refund_method NOT NULL,
  status              payments.refund_status NOT NULL,
  request_key         varchar(100) NOT NULL UNIQUE,
  source_id           uuid,
  provider_refund_ref varchar(100),
  transfer_reference  varchar(100),
  approved_by         uuid,
  attempts            smallint NOT NULL DEFAULT 0,
  next_attempt_at     timestamptz,
  failure_reason      varchar(300),
  sent_at             timestamptz,
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (payment_id, order_id, account_id) REFERENCES payments.payment (id, order_id, account_id)
);
CREATE INDEX refund_order_idx ON payments.refund (order_id);
CREATE INDEX refund_due_idx ON payments.refund (next_attempt_at) WHERE status <> 'SENT';

CREATE TABLE payments.refund_history (
  id         uuid PRIMARY KEY,
  refund_id  uuid NOT NULL REFERENCES payments.refund,
  old_status payments.refund_status,
  new_status payments.refund_status NOT NULL,
  note       varchar(200),
  actor_id   uuid,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refund_history_refund_idx ON payments.refund_history (refund_id, id);

-- delivery -------------------------------------------------------------------------------------------------

CREATE TABLE delivery.service_area (
  pin_code   char(6) PRIMARY KEY,
  area_name  varchar(100),
  active     boolean NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE delivery.shipment (
  id              uuid PRIMARY KEY,
  order_id        uuid NOT NULL,
  account_id      uuid NOT NULL,
  status          delivery.shipment_status NOT NULL,
  courier_name    varchar(80),
  tracking_number varchar(80),
  tracking_url    varchar(500) CHECK (tracking_url LIKE 'https://%'),
  picked_up_at    timestamptz,
  delivered_on    date,
  created_at      timestamptz NOT NULL DEFAULT now(),
  updated_at      timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (order_id, account_id) REFERENCES orders.customer_order (id, account_id),
  CHECK (status IN ('BOOKED', 'CANCELLED') OR (courier_name IS NOT NULL AND tracking_number IS NOT NULL))
);
CREATE UNIQUE INDEX shipment_one_active_idx ON delivery.shipment (order_id) WHERE status IN ('BOOKED', 'PICKED_UP', 'ATTEMPT_FAILED');

CREATE TABLE delivery.shipment_history (
  id          uuid PRIMARY KEY,
  shipment_id uuid NOT NULL REFERENCES delivery.shipment,
  old_status  delivery.shipment_status,
  new_status  delivery.shipment_status NOT NULL,
  source      delivery.update_source NOT NULL,
  reason      varchar(300),
  actor_id    uuid,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX shipment_history_shipment_idx ON delivery.shipment_history (shipment_id, id);

-- ============================================================================================================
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

-- ============================================================================================================
-- Framework tables in the public schema, as shipped by the libraries: Spring Session JDBC
-- (schema-postgresql.sql) and Spring Modulith events (schemas/v2/schema-postgresql.sql).

CREATE TABLE spring_session (
  primary_id            char(36) NOT NULL,
  session_id            char(36) NOT NULL,
  creation_time         bigint NOT NULL,
  last_access_time      bigint NOT NULL,
  max_inactive_interval int NOT NULL,
  expiry_time           bigint NOT NULL,
  principal_name        varchar(100),
  CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
  session_primary_id char(36) NOT NULL,
  attribute_name     varchar(200) NOT NULL,
  attribute_bytes    bytea NOT NULL,
  CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
  CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id) REFERENCES spring_session (primary_id) ON DELETE CASCADE
);

CREATE TABLE event_publication (
  id                     uuid NOT NULL,
  listener_id            text NOT NULL,
  event_type             text NOT NULL,
  serialized_event       text NOT NULL,
  publication_date       timestamptz NOT NULL,
  completion_date        timestamptz,
  status                 text,
  completion_attempts    int,
  last_resubmission_date timestamptz,
  PRIMARY KEY (id)
);
CREATE INDEX event_publication_serialized_event_hash_idx ON event_publication USING hash (serialized_event);
CREATE INDEX event_publication_by_completion_date_idx ON event_publication (completion_date);

-- ============================================================================================================
-- Default settings. Each module also defines its keys in code with type, default and limits;
-- SettingsTest checks that these rows match the code.

INSERT INTO settings.setting (key, value) VALUES
  ('orders.returns-accepted', 'true'),
  ('orders.return-days', '7'),
  ('orders.return-reasons', 'DEFECTIVE,DAMAGED,WRONG_ITEM'),
  ('orders.return-policy-text', 'We accept returns only for items that arrive defective, damaged or wrong. Please contact us within the return period with your order number and photos of the item.'),
  ('orders.unpaid-hold-minutes', '15'),
  ('orders.cod-confirm-hours', '48'),
  ('payments.online-enabled', 'true'),
  ('payments.cod-enabled', 'true'),
  ('payments.cod-max-paise', '500000'),
  ('delivery.charge-paise', '2000'),
  ('delivery.free-from-paise', '50000'),
  ('notification.back-in-stock-wait-minutes', '10'),
  ('notification.alert-expiry-days', '90'),
  ('notification.shop-name', 'HappyBag'),
  ('notification.shop-email', 'shop@example.com'),
  ('notification.shop-phone', '+91 00000 00000'),
  ('notification.shop-address', 'Shop address to be added by the owner');
