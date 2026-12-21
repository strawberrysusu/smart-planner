-- 한도에 걸린 지급은 0일 수 있지만 구매는 항상 가격만큼 차감한다.
ALTER TABLE spoon_entries
    ADD CONSTRAINT ck_spoon_amount CHECK (requested_amount > 0 AND (
        (kind = 'EARN' AND amount BETWEEN 0 AND requested_amount)
        OR (kind = 'SPEND' AND amount = -requested_amount)
    )),
    ADD UNIQUE KEY uk_spoon_payment (id, user_id, month_key);

ALTER TABLE spoon_items
    ADD CONSTRAINT fk_spoon_payment FOREIGN KEY (entry_id, user_id, month_key)
        REFERENCES spoon_entries (id, user_id, month_key),
    ADD CONSTRAINT fk_spoon_product FOREIGN KEY (item) REFERENCES spoon_products (item),
    ADD CONSTRAINT ck_spoon_color CHECK (color IS NULL OR (item = 'NUTRIENT' AND used_at IS NOT NULL));
