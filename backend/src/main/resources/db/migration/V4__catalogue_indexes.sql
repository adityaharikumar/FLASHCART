CREATE INDEX products_seller_idx ON products(seller_id, id DESC);
CREATE INDEX products_live_idx ON products(category_id, id DESC)
    WHERE status='ACTIVE';
CREATE INDEX variants_product_price_idx ON product_variants(product_id, price_paise);
CREATE INDEX images_product_idx ON product_images(product_id, id);
CREATE INDEX movements_history_idx ON inventory_movements(variant_id, created_at DESC);