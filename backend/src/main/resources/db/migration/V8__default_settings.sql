-- LLD section 7: default settings. Each module also defines its keys in code with type, default and limits;
-- SettingsDefaultsTest checks that these rows match the code.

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
