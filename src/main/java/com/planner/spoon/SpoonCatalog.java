package com.planner.spoon;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class SpoonCatalog {

    private final JdbcTemplate db;

    SpoonCatalog(JdbcTemplate db) {
        this.db = db;
    }

    Map<String, Integer> prices() {
        Map<String, Integer> prices = new HashMap<>();
        db.query("select item, price from spoon_products", row -> {
            prices.put(row.getString("item"), row.getInt("price"));
        });
        return prices;
    }
}
