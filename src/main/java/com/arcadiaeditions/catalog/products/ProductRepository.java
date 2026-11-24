package com.arcadiaeditions.catalog.products;

import com.arcadiaeditions.catalog.products.domain.*;
import java.util.List;

/**
 * Outbound repository port for the Product entity.
 */
public interface ProductRepository {

    Product save(Product entity);

    List<Product> saveAll(List<Product> entities);

    Product findById(Long id);

    void deleteById(Long id);

    void delete(Product entity);

    List<Product> findAll();

    List<Product> findAll(int page, int size);
}
