-- LLD section 4: catalogue, inventory and cart.

-- catalogue ------------------------------------------------------------------------------------------------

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
