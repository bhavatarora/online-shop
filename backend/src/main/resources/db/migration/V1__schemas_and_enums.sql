-- LLD section 2: one schema per module, named as its package. Schemas and enums first, then tables.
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

-- Product search (LLD section 5) uses trigram indexes.
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

-- LLD section 3: enums, each in the owning module's schema.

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
