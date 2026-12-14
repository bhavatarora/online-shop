-- LLD section 4: payments and delivery.

-- payments -------------------------------------------------------------------------------------------------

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
